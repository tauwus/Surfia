package com.ayomancing.surfia.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Client of the Surfia Cloudflare Worker (worker/, see docs/ARCHITECTURE.md). Calls send the
 * signed-in user's Firebase ID token as `Authorization: Bearer` (except `signedIn = false`).
 *
 * [baseUrl] is e.g. `https://surfia-api.<account>.workers.dev` (from local.properties,
 * `surfia.apiUrl`). [idToken] returns the current token, or null when signed out.
 */
class SurfiaApi(
    private val baseUrl: String,
    private val idToken: suspend () -> String?,
) {
    /**
     * POSTs [body] as JSON and returns the JSON object answer; throws [SurfiaApiException] on API
     * errors. [readTimeoutMs] defaults to the classifier's budget; slower endpoints pass more.
     * [signedIn] false sends no token, for the few endpoints a signed-out user calls.
     */
    suspend fun post(
        path: String,
        body: Map<String, Any?> = emptyMap(),
        readTimeoutMs: Int = READ_TIMEOUT_MS,
        signedIn: Boolean = true,
    ): JsonObject {
        val token = if (signedIn) idToken() ?: throw SurfiaApiException("unauthenticated", "Masuk terlebih dahulu.") else null
        val payload = toJson(body).toString().toByteArray(Charsets.UTF_8)
        return withContext(Dispatchers.IO) {
            val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = readTimeoutMs
                doOutput = true
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setFixedLengthStreamingMode(payload.size)
            }
            try {
                connection.outputStream.use { it.write(payload) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val json = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
                if (status in 200..299) {
                    json ?: throw SurfiaApiException("internal", "Jawaban server tidak bisa dibaca.")
                } else {
                    throw errorFrom(status, json)
                }
            } catch (e: IOException) {
                throw SurfiaApiException("unavailable", NETWORK_MESSAGE, cause = e)
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun errorFrom(status: Int, json: JsonObject?): SurfiaApiException {
        val error = (json?.get("error") as? JsonObject)
        val code = (error?.get("code") as? JsonPrimitive)?.content ?: when (status) {
            401 -> "unauthenticated"
            404 -> "not-found"
            429 -> "resource-exhausted"
            in 500..599 -> "unavailable"
            else -> "internal"
        }
        val message = (error?.get("message") as? JsonPrimitive)?.content ?: "Server Surfia sedang bermasalah (HTTP $status)."
        val details = (error?.get("details") as? JsonObject)?.let { toKotlin(it) as? Map<*, *> }.orEmpty()
        return SurfiaApiException(code, message, details)
    }

    companion object {
        // Blocking I/O isn't interrupted by coroutine cancellation, so connect + read stay under
        // the classifier's 8 s budget (SurfiaContentClassifier.REMOTE_TIMEOUT_MILLIS). Image calls
        // pass a longer read timeout (WorkerRemoteClassifier).
        private const val CONNECT_TIMEOUT_MS = 3_000
        private const val READ_TIMEOUT_MS = 5_000
        const val NETWORK_MESSAGE = "Tidak ada koneksi ke server Surfia. Periksa internet Anda lalu coba lagi."

        /** Kotlin maps/lists/primitives → JSON. */
        fun toJson(value: Any?): JsonElement = when (value) {
            null -> JsonNull
            is JsonElement -> value
            is String -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value)
            is Boolean -> JsonPrimitive(value)
            is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k.toString() to toJson(v) })
            is Iterable<*> -> JsonArray(value.map(::toJson))
            else -> JsonPrimitive(value.toString())
        }

        /** JSON → plain Kotlin values (Map, List, String, Long, Double, Boolean, null). */
        fun toKotlin(element: JsonElement): Any? = when (element) {
            is JsonNull -> null
            is JsonObject -> element.mapValues { toKotlin(it.value) }
            is JsonArray -> element.map(::toKotlin)
            is JsonPrimitive -> when {
                element.isString -> element.content
                element.booleanOrNull != null -> element.booleanOrNull
                element.longOrNull != null -> element.longOrNull
                else -> element.doubleOrNull
            }
        }
    }
}

/** An error answer of the Worker. [code] uses the names in worker/src/errors.ts. */
class SurfiaApiException(
    val code: String,
    message: String,
    val details: Map<*, *> = emptyMap<String, Any>(),
    cause: Throwable? = null,
) : Exception(message, cause)

/** Field of a JSON object as a string, or null. */
internal fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

/** Field of a JSON object as a boolean, or null. */
internal fun JsonObject.bool(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull

/** Field of a JSON object as an int, or null. */
internal fun JsonObject.int(name: String): Int? = (this[name] as? JsonPrimitive)?.longOrNull?.toInt()
