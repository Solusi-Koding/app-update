package com.solusikoding.appupdate

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdatesTest {
    private class FakeUpdater(override val versionCode: Int = 1) : Updater {
        override val appName = "Demo"
        override val versionName = "1.0.0"
        override val strings = UpdateStrings.Indonesian
        override val state = MutableStateFlow(UpdateState())
        override suspend fun offer(release: AppRelease?) {
            state.value = if (release == null) UpdateState() else UpdateState(UpdateStep.Available, release)
        }
        override fun download() = Unit
        override fun pause() = Unit
        override fun install() = Unit
        override fun openPermission() = Unit
        override fun resumed() = Unit
    }

    private class MemorySkips : SkipStore {
        private var skipped: SkippedRelease? = null
        override fun read() = skipped
        override fun write(skipped: SkippedRelease) { this.skipped = skipped }
    }

    private val newer = AppRelease(version = "1.1.0", versionCode = 2, sha256 = "a", url = "https://contoh.com/a.apk")

    @Test
    fun offersNewerReleasesOnceAndRemembersLater() = runTest {
        var release = newer
        val skips = MemorySkips()
        val first = Updates(FakeUpdater(), { release }, skips)
        first.checkQuietly()
        assertTrue(first.visible.value)
        first.hide()

        val restarted = Updates(FakeUpdater(), { release }, skips)
        restarted.checkQuietly()
        assertFalse(restarted.visible.value)
        assertNull(restarted.check())
        assertTrue(restarted.visible.value)

        release = AppRelease(available = false)
        assertEquals("Demo 1.0.0 sudah versi terbaru", restarted.check())
        assertFalse(restarted.visible.value)
    }

    @Test
    fun asksAgainADayAfterLater() = runTest {
        var now = 1_800_000_000_000L
        val updates = Updates(FakeUpdater(), { newer }, MemorySkips()) { now }
        updates.checkQuietly()
        updates.hide()
        now += 23 * 3_600_000L
        updates.checkQuietly()
        assertFalse(updates.visible.value)
        now += 2 * 3_600_000L
        updates.checkQuietly()
        assertTrue(updates.visible.value)
    }

    @Test
    fun looksAgainWhenTheNetworkWasNotReady() = runTest {
        var tries = 0
        val updates = Updates(FakeUpdater(), { if (++tries < 3) error("offline") else newer }, MemorySkips())
        updates.checkQuietly()
        assertEquals(3, tries)
        assertTrue(updates.visible.value)
    }

    @Test
    fun explainsWhyACheckFailed() = runTest {
        val strings = UpdateStrings.Indonesian
        suspend fun problem(error: Exception) = Updates(FakeUpdater(), { throw error }, MemorySkips()).check()
        assertEquals(strings.noReleases, problem(ReleaseHttpException(404)))
        assertEquals(strings.serverAnswer(503), problem(ReleaseHttpException(503)))
        assertEquals(strings.badAnswer, problem(IllegalArgumentException()))
        assertEquals(strings.offline, problem(Exception()))
    }

    @Test
    fun onlyOldVersionsAreForcedToUpdate() {
        val release = AppRelease(versionCode = 5, minVersionCode = 3)
        assertEquals(listOf(true, false, false), listOf(2, 3, 5).map(release::requiredFor))
        assertEquals(listOf(true, false), listOf(4, 5).map(release.copy(forceUpdate = true)::requiredFor))
    }

    @Test
    fun writesSizes() {
        val mb = 1_048_576L
        assertEquals(listOf("0 MB", "19 MB", "1 GB", "1.5 GB"), listOf(0, 19 * mb, 1024 * mb, 1536 * mb).map(UpdateStrings.English::size))
        assertEquals("1,5 GB", UpdateStrings.Indonesian.size(1536 * mb))
    }
}
