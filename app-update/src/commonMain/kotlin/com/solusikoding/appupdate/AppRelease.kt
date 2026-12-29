package com.solusikoding.appupdate

import kotlinx.serialization.Serializable

/** The newest release as the server describes it. Everything except [versionCode], [sha256] and [url] may be missing. */
@Serializable
data class AppRelease(
    val available: Boolean = true,
    val version: String = "",
    val versionCode: Int = 0,
    val minVersionCode: Int = 0,
    val forceUpdate: Boolean = false,
    val notes: String = "",
    val size: Long = 0,
    val sha256: String = "",
    val url: String = "",
) {
    fun requiredFor(installed: Int) = installed < versionCode && (forceUpdate || installed < minVersionCode)
}

/** Asks the server for the newest release. [AppRelease.url] has to be a complete address. */
fun interface ReleaseSource {
    suspend fun latest(): AppRelease
}

/** The server answered, but not with a release. */
class ReleaseHttpException(val status: Int) : Exception("HTTP $status")
