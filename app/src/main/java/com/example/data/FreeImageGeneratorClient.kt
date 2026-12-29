package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.core.SecretKeyResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.random.Random

private const val TAG = "FreeImageGeneratorClient"
private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

/**
 * Zero-cost, keyless image generation fallback cascade when Firebase AI Logic
 * (gemini-nano-banana-2.1) hits Spark-plan quota or is temporarily unavailable:
 *  1) Pollinations Image (Flux / Turbo) — keyless direct image endpoint with strict image validation.
 *  2) AI Horde / Stable Horde (official anonymous key "0000000000") — open volunteer GPU cluster.
 */
class FreeImageGeneratorClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun generateFreeImage(promptText: String): GeneratedImageResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val cleanPrompt = promptText.trim().take(500)
        val errors = mutableListOf<String>()

        // 0a. Try Cloudflare Workers AI FLUX.1 [schnell] (~200 free images/day on 10,000 Neurons tier)
        val cfToken = SecretKeyResolver.cloudflareApiToken
        val cfAccount = SecretKeyResolver.cloudflareAccountId
        if (!cfToken.isNullOrBlank() && !cfAccount.isNullOrBlank()) {
            currentCoroutineContext().ensureActive()
            val cfBmp = runCatching { generateViaCloudflareFlux(cleanPrompt, cfAccount, cfToken) }.onFailure { err ->
                Log.w(TAG, "Cloudflare FLUX failed: ${err.localizedMessage}")
                errors += "Cloudflare FLUX: ${err.localizedMessage ?: "sin respuesta"}"
            }.getOrNull()
            if (cfBmp != null) {
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                return@withContext GeneratedImageResult(
                    bitmap = cfBmp,
                    caption = "Imagen generada por Enoc (Cloudflare · FLUX.1-schnell)",
                    modelUsed = "Cloudflare · FLUX.1",
                    latencyMs = elapsed,
                )
            }
        }

        // 0b. Try Hugging Face Inference Serverless (free token tier for FLUX.1-schnell)
        val hfToken = SecretKeyResolver.hfApiToken
        if (!hfToken.isNullOrBlank()) {
            currentCoroutineContext().ensureActive()
            val hfBmp = runCatching { generateViaHuggingFaceFlux(cleanPrompt, hfToken) }.onFailure { err ->
                Log.w(TAG, "Hugging Face FLUX failed: ${err.localizedMessage}")
                errors += "HF FLUX: ${err.localizedMessage ?: "sin respuesta"}"
            }.getOrNull()
            if (hfBmp != null) {
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                return@withContext GeneratedImageResult(
                    bitmap = hfBmp,
                    caption = "Imagen generada por Enoc (Hugging Face · FLUX.1-schnell)",
                    modelUsed = "HF · FLUX.1",
                    latencyMs = elapsed,
                )
            }
        }

        // 1. Try Pollinations Image (Flux -> Turbo)
        val pollinationsAttempts = listOf(
            "Pollinations · Flux" to buildPollinationsUrl(cleanPrompt, "flux", 1024, 1024),
            "Pollinations · Turbo" to buildPollinationsUrl(cleanPrompt, "turbo", 768, 768),
        )
        for ((label, url) in pollinationsAttempts) {
            currentCoroutineContext().ensureActive()
            val bmp = runCatching { fetchAndDecodeImage(url) }.onFailure { err ->
                Log.w(TAG, "$label failed: ${err.localizedMessage}")
                errors += "$label: ${err.localizedMessage ?: "sin respuesta"}"
            }.getOrNull()
            if (bmp != null) {
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                return@withContext GeneratedImageResult(
                    bitmap = bmp,
                    caption = "Imagen generada por Enoc ($label)",
                    modelUsed = label,
                    latencyMs = elapsed,
                )
            }
        }

        // 2. Try AI Horde / Stable Horde (100% free open volunteer GPU network with anonymous key)
        currentCoroutineContext().ensureActive()
        val hordeResult = runCatching { generateViaAiHorde(cleanPrompt) }.onFailure { err ->
            Log.w(TAG, "AI Horde failed: ${err.localizedMessage}")
            errors += "AI Horde: ${err.localizedMessage ?: "cola saturada"}"
        }.getOrNull()
        if (hordeResult != null) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            return@withContext GeneratedImageResult(
                bitmap = hordeResult,
                caption = "Imagen generada por Enoc (AI Horde · Gratuito)",
                modelUsed = "AI Horde · Open",
                latencyMs = elapsed,
            )
        }

        throw IllegalStateException(
            "Los motores gratuitos de generación de imágenes estuvieron saturados temporalmente (${errors.joinToString(" | ").take(220)}). Intenta nuevamente en unos segundos."
        )
    }

    private fun generateViaCloudflareFlux(prompt: String, accountId: String, token: String): Bitmap {
        val url = "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/run/@cf/black-forest-labs/flux-1-schnell"
        val body = JSONObject()
            .put("prompt", prompt)
            .put("steps", 4)
            .toString()
            .toRequestBody(JSON_TYPE)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val ct = resp.header("Content-Type").orEmpty().lowercase()
            return if (ct.contains("json")) {
                val json = JSONObject(resp.body?.string().orEmpty())
                val b64 = json.optJSONObject("result")?.optString("image").orEmpty()
                if (b64.isBlank()) throw IllegalStateException("Respuesta JSON sin imagen")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("No se pudo decodificar imagen de Cloudflare")
            } else {
                val bytes = resp.body?.bytes() ?: throw IllegalStateException("Imagen vacía")
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("No se pudo decodificar imagen binaria")
            }
        }
    }

    private fun generateViaHuggingFaceFlux(prompt: String, token: String): Bitmap {
        val url = "https://router.huggingface.co/hf-inference/models/black-forest-labs/FLUX.1-schnell"
        val body = JSONObject()
            .put("inputs", prompt)
            .toString()
            .toRequestBody(JSON_TYPE)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "image/png,image/jpeg")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val bytes = resp.body?.bytes() ?: throw IllegalStateException("Imagen vacía")
            if (bytes.size < 2_500) throw IllegalStateException("Respuesta insuficiente")
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("No se pudo decodificar imagen de Hugging Face")
        }
    }

    private fun buildPollinationsUrl(prompt: String, model: String, width: Int, height: Int): String {
        val encoded = URLEncoder.encode(prompt, StandardCharsets.UTF_8.name()).replace("+", "%20")
        val seed = Random.nextInt(100_000, 999_999)
        return "https://image.pollinations.ai/prompt/$encoded?width=$width&height=$height&model=$model&seed=$seed&nologo=true&enhance=true"
    }

    private fun fetchAndDecodeImage(url: String): Bitmap {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EnocAndroidAssistant/8.1")
            .header("Accept", "image/png,image/jpeg,image/webp,image/*")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val preview = resp.body?.string().orEmpty().take(120)
                throw IllegalStateException("HTTP ${resp.code}: $preview")
            }
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val bytes = resp.body?.bytes() ?: throw IllegalStateException("Respuesta de imagen vacía")
            if (contentType.contains("text/") || contentType.contains("json") || contentType.contains("html")) {
                throw IllegalStateException("El servidor devolvió texto en lugar de una imagen")
            }
            if (bytes.size < 2_500) {
                throw IllegalStateException("Imagen demasiado pequeña o marcador de límite")
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("No se pudo decodificar la imagen recibida")
            if (bmp.width < 128 || bmp.height < 128) {
                throw IllegalStateException("Resolución de imagen insuficiente")
            }
            return bmp
        }
    }

    private suspend fun generateViaAiHorde(prompt: String): Bitmap {
        val payload = JSONObject()
            .put("prompt", prompt)
            .put("nsfw", false)
            .put("censor_nsfw", true)
            .put("r2", true)
            .put(
                "params",
                JSONObject()
                    .put("width", 512)
                    .put("height", 512)
                    .put("steps", 22)
                    .put("n", 1)
                    .put("cfg_scale", 7.0)
                    .put("sampler_name", "k_euler_a")
            )

        val submitReq = Request.Builder()
            .url("https://aihorde.net/api/v2/generate/async")
            .header("apikey", "0000000000")
            .header("Client-Agent", "EnocAndroid:10.3:aistudio")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()

        val jobId = client.newCall(submitReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("AI Horde HTTP ${resp.code}: ${raw.take(120)}")
            }
            JSONObject(raw).optString("id").ifBlank {
                throw IllegalStateException("AI Horde no devolvió ID de trabajo")
            }
        }

        // Poll up to ~54 seconds (18 attempts x 3s)
        val deadline = System.currentTimeMillis() + 54_000L
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            delay(3_000L)

            val checkReq = Request.Builder()
                .url("https://aihorde.net/api/v2/generate/check/$jobId")
                .header("Client-Agent", "EnocAndroid:10.3:aistudio")
                .get()
                .build()

            val done = client.newCall(checkReq).execute().use { resp ->
                if (!resp.isSuccessful) false
                else {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    if (obj.optBoolean("faulted", false) || !obj.optBoolean("is_possible", true)) {
                        throw IllegalStateException("Trabajo cancelado por la cola de AI Horde")
                    }
                    obj.optBoolean("done", false)
                }
            }

            if (done) {
                val statusReq = Request.Builder()
                    .url("https://aihorde.net/api/v2/generate/status/$jobId")
                    .header("Client-Agent", "EnocAndroid:10.3:aistudio")
                    .get()
                    .build()

                val imgStr = client.newCall(statusReq).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("Error leyendo resultado de AI Horde")
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    obj.optJSONArray("generations")
                        ?.optJSONObject(0)
                        ?.optString("img")
                        .orEmpty()
                }

                if (imgStr.startsWith("http://") || imgStr.startsWith("https://")) {
                    return fetchAndDecodeImage(imgStr)
                } else if (imgStr.isNotBlank()) {
                    val bytes = Base64.decode(imgStr, Base64.DEFAULT)
                    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: throw IllegalStateException("No se pudo decodificar la imagen base64 de AI Horde")
                }
            }
        }

        throw IllegalStateException("La cola comunitaria de AI Horde tardó demasiado")
    }
}
