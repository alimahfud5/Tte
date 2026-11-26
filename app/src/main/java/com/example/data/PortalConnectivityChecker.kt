package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class PortalConnectivityChecker(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun hasActiveNetwork(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun checkPortalReachability(
        url: String = PortalConstants.LOGIN_URL
    ): PortalConnectivityState = withContext(Dispatchers.IO) {
        val checkedAt = System.currentTimeMillis()
        if (!hasActiveNetwork()) {
            return@withContext PortalConnectivityState.Unreachable(
                reason = "Perangkat tidak terhubung ke internet. Aktifkan Wi-Fi atau data seluler.",
                checkedAtMillis = checkedAt
            )
        }

        val startTime = System.nanoTime()
        val request = Request.Builder()
            .url(url)
            .head()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val elapsedMs = ((System.nanoTime() - startTime) / 1_000_000L).coerceAtLeast(1L)
                if (response.code in 200..499) {
                    PortalConnectivityState.Online(
                        httpCode = response.code,
                        latencyMs = elapsedMs,
                        checkedAtMillis = checkedAt
                    )
                } else {
                    PortalConnectivityState.Unreachable(
                        reason = "Server portal merespons dengan kode ${response.code}.",
                        checkedAtMillis = checkedAt
                    )
                }
            }
        } catch (headError: IOException) {
            // Fallback to GET in case HEAD is rejected by upstream proxy/WAF
            val getRequest = Request.Builder().url(url).get().build()
            try {
                client.newCall(getRequest).execute().use { response ->
                    val elapsedMs = ((System.nanoTime() - startTime) / 1_000_000L).coerceAtLeast(1L)
                    PortalConnectivityState.Online(
                        httpCode = response.code,
                        latencyMs = elapsedMs,
                        checkedAtMillis = checkedAt
                    )
                }
            } catch (e: IOException) {
                PortalConnectivityState.Unreachable(
                    reason = e.localizedMessage ?: "Gagal terhubung ke tte.polri.go.id",
                    checkedAtMillis = checkedAt
                )
            }
        }
    }
}
