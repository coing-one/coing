package one.coing.app.agent.model.provider.gemini

import one.coing.app.agent.runtime.AgentRunController
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import one.coing.app.agent.model.provider.AgentHttpClient
import one.coing.app.agent.model.provider.AgentModelFailure
import one.coing.app.agent.model.provider.AgentProviderClient
import one.coing.app.agent.model.provider.EndpointKind
import one.coing.app.agent.model.provider.ProtocolCompat
import one.coing.app.agent.model.provider.ProviderCapabilities
import one.coing.app.agent.model.provider.ProviderEvent
import one.coing.app.agent.model.provider.ProviderRequest
import one.coing.app.agent.model.provider.ProviderRequestHeaders
import one.coing.app.agent.model.provider.ProviderResponse
import one.coing.app.agent.model.provider.ProviderUrls

internal object GeminiInteractionsProvider : AgentProviderClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override val id: String = "gemini_interactions"
    override val capabilities = ProviderCapabilities(
        endpoint = EndpointKind.GEMINI_INTERACTIONS,
        toolResultImages = false,
    )

    override fun complete(
        request: ProviderRequest,
        runController: AgentRunController,
        onEvent: (ProviderEvent) -> Unit,
    ): ProviderResponse {
        val config = request.effectiveConfig
        val headers = Headers.Builder()
            .apply {
                if (config.apiKey.isNotBlank()) add("x-goog-api-key", config.apiKey)
                ProviderRequestHeaders.mergeInto(this, config.baseUrl, config.customHeaders, request.sessionId)
                set("Content-Type", "application/json; charset=utf-8")
                set("Accept", "text/event-stream")
            }.build()
        val httpRequest = Request.Builder().url(ProviderUrls.geminiInteractionsUrl(config.baseUrl))
            .headers(headers)
            .post(GeminiInteractionsRequest.build(config, request.messages, request.effectiveTools, request.purpose)
                .toString().toRequestBody(jsonMediaType))
            .build()
        val call = AgentHttpClient.modelClient(request.purpose).newCall(httpRequest)
        val binding = runController.register { call.cancel() }
        try {
            runController.throwIfCancelled()
            onEvent(ProviderEvent.RequestStarted)
            call.execute().use { response ->
                onEvent(ProviderEvent.ResponseHeaders(response.code))
                runController.throwIfCancelled()
                if (!response.isSuccessful) throw AgentModelFailure.http(
                    response.code, response.peekBody(16_384).string(), includeParameterDetails = true,
                )
                val assistant = GeminiInteractionsStream(
                    onEvent = onEvent,
                    origin = ProtocolCompat.replayOrigin(EndpointKind.GEMINI_INTERACTIONS, config),
                ).read(response.body.byteStream(), runController)
                onEvent(ProviderEvent.Completed(assistant.rawStopReason.ifBlank { null }))
                return ProviderResponse(assistant)
            }
        } catch (failure: Throwable) {
            runController.throwIfCancelled()
            throw failure
        } finally {
            binding.close()
        }
    }
}
