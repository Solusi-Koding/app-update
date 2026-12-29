package com.solusikoding.appupdate

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

internal val ReleaseJson = Json { ignoreUnknownKeys = true }

private class UpdateProblem(message: String) : Exception(message)

/**
 * Lives as long as the process, so a download survives leaving the screen. What was downloaded
 * survives the process too and continues where it stopped.
 *
 * Create it once, in the `Application`, with a [scope] on the main thread.
 */
class ApkUpdater(context: Context, private val scope: CoroutineScope, override val strings: UpdateStrings = UpdateStrings.English) : Updater {
    private val context = context.applicationContext
    private val installed = this.context.packageManager.getPackageInfo(this.context.packageName, 0)
    override val appName = this.context.applicationInfo.loadLabel(this.context.packageManager).toString()
    override val versionCode = PackageInfoCompat.getLongVersionCode(installed).toInt()
    override val versionName = installed.versionName.orEmpty()

    private val _state = MutableStateFlow(UpdateState())
    override val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val folder = File(this.context.filesDir, "updates")
    private val meta = File(folder, "release.json")
    private val part = File(folder, "update.apk.part")
    private val apk = File(folder, "update.apk")

    private val files = Mutex()
    private var job: Job? = null
    private var waitingForPermission = false

    @Volatile
    private var connection: HttpURLConnection? = null

    init {
        scope.launch {
            val saved = withContext(Dispatchers.IO) { savedRelease() }
            if (_state.value.step == UpdateStep.None) offer(saved?.takeIf { it.versionCode > versionCode })
        }
    }

    private fun savedRelease(): AppRelease? = try {
        ReleaseJson.decodeFromString<AppRelease>(meta.readText())
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    override suspend fun offer(release: AppRelease?) {
        if (job?.isCompleted == false) return
        val current = _state.value
        val same = release != null && release.sha256 == current.release?.sha256
        if (same && current.step in setOf(UpdateStep.Ready, UpdateStep.NeedsPermission, UpdateStep.Installing)) {
            _state.value = current.copy(release = release)
            return
        }
        files.withLock {
            _state.value = withContext(Dispatchers.IO) {
                if (release == null) {
                    folder.deleteRecursively()
                    return@withContext UpdateState()
                }
                // The same version can be published again with another file, half of each would never match.
                if (savedRelease()?.sha256 != release.sha256) folder.deleteRecursively()
                when {
                    !apk.exists() -> UpdateState(UpdateStep.Available, release, part.length())
                    verify(release) == null -> UpdateState(UpdateStep.Ready, release, apk.length())
                    else -> {
                        apk.delete()
                        UpdateState(UpdateStep.Available, release)
                    }
                }
            }
        }
    }

    override fun download() {
        val release = _state.value.release ?: return
        if (job?.isCompleted == false) return
        _state.update { it.copy(step = UpdateStep.Downloading, problem = "") }
        job = scope.launch {
            val problem = files.withLock {
                try {
                    withContext(Dispatchers.IO) { fetch(release) }
                    null
                } catch (e: UpdateProblem) {
                    e.message
                } catch (_: IOException) {
                    strings.connectionLost
                } finally {
                    connection = null
                    if (!currentCoroutineContext().isActive) _state.update { it.copy(step = UpdateStep.Available, downloaded = part.length()) }
                }
            }
            ensureActive()
            if (problem != null) {
                _state.update { it.copy(step = UpdateStep.Failed, problem = problem, downloaded = part.length()) }
                return@launch
            }
            _state.update { it.copy(step = UpdateStep.Ready, downloaded = apk.length()) }
            // Android ignores an installer that is opened from the background.
            if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) install()
        }
    }

    override fun pause() {
        job?.cancel()
        // A blocked read does not notice the cancellation, closing the socket ends it.
        scope.launch(Dispatchers.IO) { connection?.disconnect() }
    }

    private suspend fun fetch(release: AppRelease) {
        if (!folder.isDirectory && !folder.mkdirs()) throw UpdateProblem(strings.storageUnusable)
        meta.writeText(ReleaseJson.encodeToString(release))
        if (release.size > 0 && part.length() > release.size) part.delete()
        val needed = (release.size - part.length()).coerceAtLeast(0) + SPARE_BYTES
        if (StatFs(folder.path).availableBytes < needed) throw UpdateProblem(strings.storageFull(strings.size(needed)))

        if (release.size <= 0 || part.length() < release.size) receive(release)
        if (release.size > 0 && part.length() < release.size) throw IOException("short read")
        apk.delete()
        if (!part.renameTo(apk)) throw UpdateProblem(strings.notSaved)
        verify(release)?.let {
            apk.delete()
            throw UpdateProblem(it)
        }
    }

    private suspend fun receive(release: AppRelease) {
        var from = part.length()
        var http = open(release.url, from)
        if (http.responseCode == 416) {
            http.disconnect()
            part.delete()
            from = 0
            http = open(release.url, 0)
        }
        try {
            val append = when (http.responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> http.getHeaderField("Content-Range").orEmpty().startsWith("bytes $from-")
                HttpURLConnection.HTTP_OK -> false
                HttpURLConnection.HTTP_NOT_FOUND -> throw UpdateProblem(strings.fileGone)
                else -> throw UpdateProblem(strings.serverAnswer(http.responseCode))
            }
            if (!append && http.responseCode == HttpURLConnection.HTTP_PARTIAL) {
                part.delete()
                throw IOException("unexpected range")
            }
            if (http.contentType.orEmpty().startsWith("text/html")) throw UpdateProblem(strings.captivePortal)
            var done = if (append) from else 0L
            var shownAt = 0L
            http.inputStream.use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        if (release.size in 1..<done) {
                            output.close()
                            part.delete()
                            throw UpdateProblem(strings.wrongSize)
                        }
                        val now = System.currentTimeMillis()
                        if (now - shownAt > 150) {
                            shownAt = now
                            _state.update { it.copy(downloaded = done) }
                        }
                    }
                }
            }
        } finally {
            http.disconnect()
        }
    }

    private fun open(address: String, from: Long): HttpURLConnection {
        var url = URL(address)
        repeat(5) {
            val http = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                // Transparent gzip would make the received length useless for continuing.
                setRequestProperty("Accept-Encoding", "identity")
                if (from > 0) setRequestProperty("Range", "bytes=$from-")
            }
            connection = http
            if (http.responseCode !in setOf(301, 302, 303, 307, 308)) return http
            val next = URI(url.toString()).resolve(http.getHeaderField("Location").orEmpty()).toURL()
            http.disconnect()
            if (url.protocol == "https" && next.protocol != "https") throw UpdateProblem(strings.insecureRedirect)
            url = next
        }
        throw UpdateProblem(strings.tooManyRedirects)
    }

    /** Returns why the file must not be installed, null when it is good. */
    private fun verify(release: AppRelease): String? {
        if (release.size > 0 && apk.length() != release.size) return strings.incomplete
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            apk.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
        } catch (_: IOException) {
            return strings.unreadable
        }
        if (!hex(digest.digest()).equals(release.sha256, ignoreCase = true)) return strings.wrongContent
        val packages = context.packageManager
        val info = packages.getPackageArchiveInfo(apk.path, SIGNERS) ?: return strings.notAnApk
        if (info.packageName != context.packageName) return strings.wrongApp(appName)
        if (PackageInfoCompat.getLongVersionCode(info) <= versionCode) return strings.notNewer
        val installed = signers(packages.getPackageInfo(context.packageName, SIGNERS))
        val offered = signers(info)
        // Some phones do not read the signature of a file. Android compares it again while installing.
        if (offered.isNotEmpty() && installed.intersect(offered).isEmpty()) {
            return strings.wrongSignature
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }.toSet()
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    override fun install() {
        val release = _state.value.release ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.update { it.copy(step = UpdateStep.NeedsPermission) }
            return
        }
        scope.launch {
            val problem = withContext(Dispatchers.IO) { verify(release)?.also { apk.delete() } } ?: openInstaller()
            _state.update {
                if (problem == null) it.copy(step = UpdateStep.Installing)
                else it.copy(step = UpdateStep.Failed, problem = problem, downloaded = 0)
            }
        }
    }

    private fun openInstaller(): String? = try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.appupdate", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        null
    } catch (_: ActivityNotFoundException) {
        strings.noInstaller
    } catch (_: SecurityException) {
        strings.installForbidden
    }

    override fun openPermission() {
        waitingForPermission = true
        val own = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
        for (intent in listOf(own, Intent(Settings.ACTION_SECURITY_SETTINGS))) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
                continue
            }
        }
    }

    override fun resumed() {
        val step = _state.value.step
        if (step == UpdateStep.NeedsPermission && waitingForPermission) {
            waitingForPermission = false
            if (context.packageManager.canRequestPackageInstalls()) install()
        } else if (step == UpdateStep.Installing) {
            // Still this version, so the installer was closed.
            _state.update { it.copy(step = UpdateStep.Ready) }
        }
    }

    private companion object {
        /** Android needs room for its own copy while installing. */
        const val SPARE_BYTES = 40L * 1024 * 1024

        @Suppress("DEPRECATION")
        val SIGNERS = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    }
}
