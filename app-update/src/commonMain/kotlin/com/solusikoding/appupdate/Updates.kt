package com.solusikoding.appupdate

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/** A release the user closed without starting it, and when, in milliseconds since 1970. */
data class SkippedRelease(val versionCode: Int, val at: Long)

/** Remembers the last skipped release after the app was closed. */
interface SkipStore {
    fun read(): SkippedRelease?
    fun write(skipped: SkippedRelease)
}

/** Decides when to look for a release and whether to bother the user with it. */
class Updates(
    val updater: Updater,
    private val source: ReleaseSource,
    private val skips: SkipStore,
    private val readable: (Throwable) -> String = updater.strings::readable,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()
    private var checkedAt = 0L

    /** Returns what to tell the user, or null when the update itself is shown. */
    suspend fun check(): String? {
        try {
            look()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return readable(e)
        }
        _visible.value = updater.state.value.release != null
        return if (_visible.value) null else updater.strings.upToDate(updater.appName, updater.versionName)
    }

    /** For every time the app comes to the front. The network is often not up yet at that moment, so it tries again. */
    suspend fun checkQuietly() {
        if (now() - checkedAt in 0 until CHECK_EVERY) return
        for (wait in RETRY_AFTER) {
            delay(wait)
            try {
                look()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            val release = updater.state.value.release
            val skipped = skips.read()
            val postponed = skipped != null && release?.versionCode == skipped.versionCode && now() - skipped.at in 0 until ASK_AGAIN
            if (release == null) _visible.value = false else if (!postponed) _visible.value = true
            return
        }
    }

    private suspend fun look() {
        val release = source.latest()
        updater.offer(release.takeIf { it.available && it.versionCode > updater.versionCode })
        checkedAt = now()
    }

    fun show() { _visible.value = true }

    /** A download goes on in the background. Closing a release that was not started keeps it quiet for a day. */
    fun hide() {
        val state = updater.state.value
        if (state.step == UpdateStep.Available || state.step == UpdateStep.Failed) {
            state.release?.let { skips.write(SkippedRelease(it.versionCode, now())) }
        }
        _visible.value = false
    }

    private companion object {
        const val CHECK_EVERY = 60_000L
        const val ASK_AGAIN = 24 * 3_600_000L
        val RETRY_AFTER = listOf(0L, 3_000L, 10_000L, 30_000L)
    }
}
