package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.remote.SurfiaApi

/**
 * [RemoteClassifier] backed by the Worker's `/v1/classify/text` and `/v1/classify/image`
 * (Jev behind it). Any failure, including "Jev not enabled" (503), throws, and
 * [SurfiaContentClassifier] then falls back to the keyword filter.
 */
class WorkerRemoteClassifier(private val api: SurfiaApi) : RemoteClassifier {

    override suspend fun classifyText(text: String, url: String?): RemoteResult =
        call("/v1/classify/text", buildMap { put("text", text); if (url != null) put("url", url) })

    override suspend fun classifyImage(base64: String, format: ImageFormat, url: String?): RemoteResult =
        call(
            "/v1/classify/image",
            buildMap {
                put("imageBase64", base64)
                put("format", format.id)
                if (url != null) put("url", url)
            },
        )

    private suspend fun call(path: String, payload: Map<String, Any?>): RemoteResult =
        parseRemoteResult(SurfiaApi.toKotlin(api.post(path, payload)))
}
