package com.solusikoding.appupdate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

/** Reads an [AppRelease] as JSON from [address]. A relative `url` in the answer starts from that address. */
class JsonReleaseSource(private val address: String, private val headers: Map<String, String> = emptyMap()) : ReleaseSource {
    override suspend fun latest(): AppRelease = withContext(Dispatchers.IO) {
        val http = (URI(address).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            useCaches = false
            headers.forEach(::setRequestProperty)
        }
        try {
            if (http.responseCode != HttpURLConnection.HTTP_OK) throw ReleaseHttpException(http.responseCode)
            val release = ReleaseJson.decodeFromString<AppRelease>(http.inputStream.use { it.readBytes().decodeToString() })
            release.copy(url = URI(address).resolve(release.url).toString())
        } finally {
            http.disconnect()
        }
    }
}
