package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.remote.SurfiaApi

/**
 * [RemoteClassifier] backed by the Worker's `/v1/classify/text`, `/v1/classify/image` and
 * `/v1/classify/domain`
 * (the DeepSeek LLM behind it). Any failure, including "AI classification not enabled" (503), throws, and
 * [SurfiaContentClassifier] then falls back to the keyword filter.
 */
class WorkerRemoteClassifier(private val api: SurfiaApi) : RemoteClassifier {

    override suspend fun classifyText(text: String, url: String?): RemoteResult =
        call("/v1/classify/text", buildMap { put("text", text); if (url != null) put("url", url) })

    override suspend fun classifyImage(base64: String, format: ImageFormat, url: String?, context: ImageContext): RemoteResult =
        call(
            "/v1/classify/image",
            buildMap {
                put("imageBase64", base64)
                put("format", format.id)
                if (url != null) put("url", url)
                put("context", context.id)
            },
            readTimeoutMs = IMAGE_READ_TIMEOUT_MS,
        )

    override suspend fun classifyDomain(domain: String): RemoteResult =
        call("/v1/classify/domain", mapOf("domain" to domain))

    private suspend fun call(path: String, payload: Map<String, Any?>, readTimeoutMs: Int? = null): RemoteResult {
        val answer = if (readTimeoutMs == null) api.post(path, payload) else api.post(path, payload, readTimeoutMs)
        return parseRemoteResult(SurfiaApi.toKotlin(answer))
    }

    private companion object {
        /**
         * The image upload counts against the socket timeout, so a slow uplink needs more than the
         * default 5 s. Stays under [SurfiaContentClassifier.IMAGE_REMOTE_TIMEOUT_MILLIS] minus the
         * 3 s connect timeout.
         */
        const val IMAGE_READ_TIMEOUT_MS = 12_000
    }
}
