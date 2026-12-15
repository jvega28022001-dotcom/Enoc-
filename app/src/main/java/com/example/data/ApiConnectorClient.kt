package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class ConnectorTestResult(
    val success: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val summary: String,
)

class ApiConnectorClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(18, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun testConnector(connector: ApiConnector): ConnectorTestResult =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            try {
                val builder = Request.Builder().url(connector.endpointUrl)
                if (connector.method == "POST") {
                    val body = """{"source":"enoc","event":"health_check"}"""
                        .toRequestBody("application/json; charset=utf-8".toMediaType())
                    builder.post(body)
                } else {
                    builder.get()
                }
                client.newCall(builder.build()).execute().use { resp ->
                    val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    val ok = resp.isSuccessful
                    ConnectorTestResult(
                        success = ok,
                        statusCode = resp.code,
                        latencyMs = elapsed,
                        summary = "HTTP ${resp.code} (${elapsed} ms)",
                    )
                }
            } catch (e: Exception) {
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                ConnectorTestResult(
                    success = false,
                    statusCode = 0,
                    latencyMs = elapsed,
                    summary = "Error: ${e.localizedMessage?.take(120) ?: "Conexión fallida"}",
                )
            }
        }
}
