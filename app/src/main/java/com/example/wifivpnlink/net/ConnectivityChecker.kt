
package com.example.wifivpnlink.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object ConnectivityChecker {

    private val endpoints = listOf(
        "https://connectivitycheck.gstatic.com/generate_204",
        "https://www.google.com/generate_204"
    )

    suspend fun isGoogleReachable(
        attempts: Int = 2,
        timeoutMs: Int = 2500,
        retryDelayMs: Long = 1200
    ): Boolean = withContext(Dispatchers.IO) {
        repeat(attempts) { idx ->
            if (probeOnce(timeoutMs)) return@withContext true
            if (idx < attempts - 1) delay(retryDelayMs)
        }
        false
    }

    private fun probeOnce(timeoutMs: Int): Boolean {
        for (target in endpoints) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(target).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    instanceFollowRedirects = false
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val code = conn.responseCode
                if (code == 204) return true
            } catch (_: Exception) {
                // 继续尝试下一个 endpoint
            } finally {
                conn?.disconnect()
            }
        }
        return false
    }
}
