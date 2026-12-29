package com.solusikoding.appupdate

import kotlinx.coroutines.flow.StateFlow

enum class UpdateStep { None, Available, Downloading, Ready, NeedsPermission, Installing, Failed }

data class UpdateState(
    val step: UpdateStep = UpdateStep.None,
    val release: AppRelease? = null,
    val downloaded: Long = 0,
    val problem: String = "",
) {
    val fraction: Float get() = release?.size?.takeIf { it > 0 }?.let { (downloaded.toDouble() / it).coerceIn(0.0, 1.0).toFloat() } ?: 0f
}

/** Downloads and installs a release. `ApkUpdater` does it on Android. */
interface Updater {
    val appName: String
    val versionCode: Int
    val versionName: String
    val strings: UpdateStrings
    val state: StateFlow<UpdateState>

    /** Tells which release is the newest, null when the installed one is. Keeps a download that is still good. */
    suspend fun offer(release: AppRelease?)
    fun download()
    fun pause()
    fun install()
    fun openPermission()

    /** The app is in front again, maybe back from the installer or the permission screen. */
    fun resumed()
}
