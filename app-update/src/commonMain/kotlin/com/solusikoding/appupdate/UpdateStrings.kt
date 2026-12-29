package com.solusikoding.appupdate

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

/** Every text the update shows. */
@Immutable
class UpdateStrings(
    val available: String = "Update available",
    val downloading: String = "Downloading update",
    val ready: String = "Update ready to install",
    val permission: String = "Permission to install",
    val installing: String = "Opening the installer",
    val failed: String = "Update on hold",
    val required: String = "The installed version is no longer supported. Install the new version to continue.",
    val whatsNew: String = "What's new",
    val versions: (from: String, to: String) -> String = { from, to -> "Version $from to $to" },
    val progress: (done: String, total: String) -> String = { done, total -> "$done of $total" },
    val readyDetails: String = "The file was checked and matches. Your data stays on this phone.",
    val permissionDetails: (app: String) -> String = { "Turn on \"Allow from this source\" for $it. The installation continues when you come back." },
    val installingDetails: String = "Follow the Android screens to finish the installation.",
    val partlyDownloaded: (percent: Int) -> String = { "The earlier download was kept, $it% is done." },
    val pause: String = "Pause",
    val install: String = "Install now",
    val openSettings: String = "Open settings",
    val openInstallerAgain: String = "Open the installer again",
    val resume: String = "Continue",
    val retry: String = "Try again",
    val useBrowser: String = "Download in the browser",
    val resumeDownload: String = "Continue download",
    val download: String = "Download and install",
    val upToDate: (app: String, version: String) -> String = { app, version -> "$app $version is the latest version" },
    val noReleases: String = "This server does not offer app updates yet",
    val badAnswer: String = "The answer of the server was not understood.",
    val offline: String = "The server cannot be reached. Check your connection.",
    val serverAnswer: (status: Int) -> String = { "The server answered $it. Try again later." },
    val connectionLost: String = "The connection was lost. What was downloaded is kept.",
    val storageUnusable: String = "The storage of this phone cannot be used.",
    val storageFull: (needed: String) -> String = { "Not enough space on this phone. Free up at least $it." },
    val notSaved: String = "The update could not be saved. Try again.",
    val fileGone: String = "The file of this version is gone. Close this and check for updates again.",
    val captivePortal: String = "This network redirects the download to another page. Sign in to the WiFi first, or use mobile data.",
    val wrongSize: String = "The size of the file does not match. Download it again.",
    val insecureRedirect: String = "The download was redirected to an address without HTTPS, so it was stopped.",
    val tooManyRedirects: String = "The download keeps being redirected. Try again later.",
    val incomplete: String = "The file is not complete. Download it again.",
    val unreadable: String = "The file cannot be read. Download it again.",
    val wrongContent: String = "The file is not the one that was released. Download it again.",
    val notAnApk: String = "The file is not an intact APK. Download it again.",
    val wrongApp: (app: String) -> String = { "This file is not for $it." },
    val notNewer: String = "The version in this file is not newer than the installed one.",
    val wrongSignature: String = "The file is signed differently from the installed app, so it cannot be installed as an update.",
    val noInstaller: String = "The Android installer was not found. Download in the browser.",
    val installForbidden: String = "This phone does not let apps install updates. Download in the browser.",
    val decimalSeparator: Char = '.',
) {
    fun title(step: UpdateStep): String = when (step) {
        UpdateStep.Downloading -> downloading
        UpdateStep.Ready -> ready
        UpdateStep.NeedsPermission -> permission
        UpdateStep.Installing -> installing
        UpdateStep.Failed -> failed
        else -> available
    }

    /** Why a release could not be looked up. */
    fun readable(error: Throwable): String = when {
        error is ReleaseHttpException -> if (error.status == 404) noReleases else serverAnswer(error.status)
        error is IllegalArgumentException -> badAnswer
        else -> offline
    }

    fun size(bytes: Long): String {
        val mb = bytes / 1_048_576.0
        if (mb < 1024) return "${mb.coerceAtLeast(0.0).roundToInt()} MB"
        val tenths = (mb / 102.4).roundToInt()
        return (if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}$decimalSeparator${tenths % 10}") + " GB"
    }

    companion object {
        val English = UpdateStrings()

        val Indonesian = UpdateStrings(
            available = "Pembaruan tersedia",
            downloading = "Mengunduh pembaruan",
            ready = "Pembaruan siap dipasang",
            permission = "Izin pemasangan",
            installing = "Membuka pemasang",
            failed = "Pembaruan tertunda",
            required = "Versi yang terpasang sudah tidak didukung. Pasang versi baru untuk melanjutkan.",
            whatsNew = "Yang baru",
            versions = { from, to -> "Versi $from ke $to" },
            progress = { done, total -> "$done dari $total" },
            readyDetails = "File sudah diperiksa dan cocok. Data dan sesi login kamu tetap tersimpan.",
            permissionDetails = { "Aktifkan \"Izinkan dari sumber ini\" untuk $it. Setelah kembali, pemasangan lanjut otomatis." },
            installingDetails = "Ikuti layar Android untuk menyelesaikan pemasangan.",
            partlyDownloaded = { "Unduhan sebelumnya tersimpan, $it% selesai." },
            pause = "Jeda",
            install = "Pasang sekarang",
            openSettings = "Buka pengaturan",
            openInstallerAgain = "Buka pemasang lagi",
            resume = "Lanjutkan",
            retry = "Coba lagi",
            useBrowser = "Unduh lewat browser",
            resumeDownload = "Lanjutkan unduhan",
            download = "Unduh dan pasang",
            upToDate = { app, version -> "$app $version sudah versi terbaru" },
            noReleases = "Server ini belum menyediakan pembaruan app",
            badAnswer = "Jawaban server tidak dikenali.",
            offline = "Server tidak bisa dihubungi. Cek koneksi internet.",
            serverAnswer = { "Server menjawab $it. Coba lagi nanti." },
            connectionLost = "Koneksi terputus. Yang sudah terunduh tersimpan.",
            storageUnusable = "Penyimpanan HP tidak bisa dipakai.",
            storageFull = { "Ruang HP tidak cukup. Kosongkan minimal $it." },
            notSaved = "File pembaruan gagal disimpan. Coba lagi.",
            fileGone = "File versi ini sudah tidak ada. Tutup lalu cek pembaruan lagi.",
            captivePortal = "Jaringan ini mengalihkan unduhan ke halaman lain. Login dulu ke WiFi-nya, atau pakai data seluler.",
            wrongSize = "Ukuran file tidak cocok. Coba unduh ulang.",
            insecureRedirect = "Unduhan dialihkan ke alamat tanpa HTTPS, jadi dibatalkan.",
            tooManyRedirects = "Unduhan dialihkan terus menerus. Coba lagi nanti.",
            incomplete = "File tidak lengkap. Coba unduh ulang.",
            unreadable = "File tidak bisa dibaca. Coba unduh ulang.",
            wrongContent = "Isi file tidak cocok dengan yang dirilis. Coba unduh ulang.",
            notAnApk = "File bukan APK yang utuh. Coba unduh ulang.",
            wrongApp = { "File ini bukan untuk $it." },
            notNewer = "Versi file ini tidak lebih baru dari yang terpasang.",
            wrongSignature = "Tanda tangan file berbeda dari app yang terpasang, jadi tidak bisa dipasang sebagai pembaruan.",
            noInstaller = "Pemasang Android tidak ditemukan. Unduh lewat browser.",
            installForbidden = "HP ini melarang pemasangan dari app. Unduh lewat browser.",
            decimalSeparator = ',',
        )
    }
}
