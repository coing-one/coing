package one.coing.app.agent.model.provider

import one.coing.app.data.model.GeminiEndpointMode
import one.coing.app.data.model.ProviderTypes
import one.coing.app.data.model.OpenAiEndpointMode
import one.coing.app.data.provider.ProviderConnectionProfile
import one.coing.app.agent.model.provider.gemini.GeminiInteractionsProvider
import one.coing.app.agent.model.provider.gemini.VertexGenerateContentProvider
import one.coing.app.agent.model.provider.openai.OpenAiChatCompletionsProvider
import one.coing.app.agent.model.provider.openai.OpenAiResponsesProvider

internal object ProviderClientFactory {

    fun getClient(config: AgentModelClient.ModelConfig): AgentProviderClient {
        ProviderConnectionProfile.forAuthMode(config.authMode)?.let { profile ->
            return when (profile.endpointMode) {
                OpenAiEndpointMode.RESPONSES -> OpenAiResponsesProvider
                else -> OpenAiChatCompletionsProvider
            }
        }
        return when (config.providerType) {
            ProviderTypes.OPENAI_COMPATIBLE -> when (config.openAiEndpointMode) {
                OpenAiEndpointMode.RESPONSES -> OpenAiResponsesProvider
                else -> OpenAiChatCompletionsProvider
            }
            ProviderTypes.ANTHROPIC -> AnthropicMessagesProvider
            ProviderTypes.GEMINI -> when (GeminiEndpointMode.normalize(config.geminiEndpointMode)) {
                GeminiEndpointMode.VERTEX_AI -> VertexGenerateContentProvider
                else -> GeminiInteractionsProvider
            }
            else -> error("不支持的 Provider 协议类型：${config.providerType}")
        }
    }
}
