package one.coing.app.agent.model.provider.openai

import java.io.InputStream
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import one.coing.app.R
import one.coing.app.agent.model.AgentMessage
import one.coing.app.agent.model.AgentToolDefinition
import one.coing.app.agent.model.ProviderReplayOrigin
import one.coing.app.agent.model.format.CitationFormatter
import one.coing.app.agent.model.format.CitationSource
import one.coing.app.agent.model.provider.AgentHttpClient
import one.coing.app.agent.model.provider.AgentModelClient
import one.coing.app.agent.model.provider.AgentModelFailure
import one.coing.app.agent.model.provider.AgentProviderClient
import one.coing.app.agent.model.provider.AssistantBlockKind
import one.coing.app.agent.model.provider.AuthorizedProviderHttp
import one.coing.app.agent.model.provider.EndpointKind
import one.coing.app.agent.model.provider.ProtocolCompat
import one.coing.app.agent.model.provider.ProviderCapabilities
import one.coing.app.agent.model.provider.ProviderEvent
import one.coing.app.agent.model.provider.ProviderRequest
import one.coing.app.agent.model.provider.ProviderRequestHeaders
import one.coing.app.agent.model.provider.ProviderRequestPurpose
import one.coing.app.agent.model.provider.ProviderResponse
import one.coing.app.agent.model.provider.ProviderUrls
import one.coing.app.agent.model.provider.readProviderSse
import one.coing.app.agent.runtime.AgentRunController
import one.coing.app.agent.runtime.AgentTokenUsage
import one.coing.app.core.AppStrings
import one.coing.app.data.model.OpenAiEndpointMode
import org.json.JSONArray
import org.json.JSONObject

internal object OpenAiResponsesProvider : AgentProviderClient {
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    override val id: String = "openai_responses"

    override val capabilities = ProviderCapabilities(
        endpoint = EndpointKind.RESPONSES,
        toolResultImages = true,
    )

    override fun complete(
        request: ProviderRequest,
        runController: AgentRunController,
        onEvent: (ProviderEvent) -> Unit,
    ): ProviderResponse {
        val config = request.effectiveConfig
        val httpRequest = buildHttpRequest(request)
        runController.throwIfCancelled()
        onEvent(ProviderEvent.RequestStarted)
        return AuthorizedProviderHttp.execute(
            client = AgentHttpClient.modelClient(request.purpose),
            providerId = config.providerId,
            authMode = config.authMode,
            request = httpRequest,
            controller = runController,
        ) { response ->
            onEvent(ProviderEvent.ResponseHeaders(response.code))
            if (!response.isSuccessful) {
                throw AgentModelFailure.http(response.code, response.peekBody(16_384).string())
            }
            val assistant = readStreamingResponse(
                stream = response.body.byteStream(),
                runController = runController,
                onEvent = onEvent,
                origin = ProtocolCompat.replayOrigin(EndpointKind.RESPONSES, config),
            )
            onEvent(ProviderEvent.Completed(assistant.rawStopReason.ifBlank { null }))
            ProviderResponse(assistant)
        }
    }

    internal fun buildHttpRequest(request: ProviderRequest): Request {
        val config = request.effectiveConfig
        require(config.openAiEndpointMode == OpenAiEndpointMode.RESPONSES) {
            AppStrings.get(R.string.provider_err_not_responses_api, "当前 Provider 未配置为 Responses API")
        }
        val body = buildRequestJson(
            config = config,
            messages = request.messages,
            tools = request.effectiveTools,
            purpose = request.purpose,
            sessionId = request.sessionId,
            toolResultImages = request.toolResultImages,
        )
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE)
        val headers = Headers.Builder()
            .add("Content-Type", "application/json; charset=utf-8")
            .add("Accept", "text/event-stream")
            .apply {
                if (config.apiKey.isNotBlank()) add("Authorization", "Bearer ${config.apiKey}")
            }
            .also {
                ProviderRequestHeaders.mergeInto(
                    it, config.baseUrl, config.customHeaders, request.sessionId, config.authMode, config.model,
                )
            }
            .build()
        return Request.Builder()
            .url(ProviderUrls.openAiResponsesUrl(config.baseUrl))
            .headers(headers)
            .post(body)
            .build()
    }

    internal fun buildRequestJson(
        config: AgentModelClient.ModelConfig,
        messages: List<AgentMessage>,
        tools: List<AgentToolDefinition> = emptyList(),
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
        sessionId: String = "",
        toolResultImages: Map<String, List<AgentModelClient.ModelImage>> = emptyMap(),
    ): JSONObject = ResponsesRequestBuilder.build(
        config = config,
        messages = messages,
        tools = tools,
        purpose = purpose,
        sessionId = sessionId,
        toolResultImages = toolResultImages,
    )

    internal fun readStreamingResponse(
        stream: InputStream?,
        runController: AgentRunController,
        onEvent: (ProviderEvent) -> Unit,
        origin: ProviderReplayOrigin = ProviderReplayOrigin.of(EndpointKind.RESPONSES),
    ): AgentMessage.Assistant = OpenAiResponsesStream.read(
        stream = stream,
        runController = runController,
        origin = origin,
        onEvent = onEvent,
    )
}
