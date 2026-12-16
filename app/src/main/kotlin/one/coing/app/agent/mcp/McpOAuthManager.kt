package one.coing.app.agent.mcp

import one.coing.app.R
import one.coing.app.agent.runtime.AgentRunController
import one.coing.app.core.AndroidAgentLogger
import one.coing.app.core.AppStrings
import one.coing.app.data.model.McpAuthorizationType
import one.coing.app.data.model.McpOAuthCredential
import one.coing.app.data.model.McpServerSetting
import one.coing.app.data.repository.McpServerRepository
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * 协调 MCP OAuth 凭据的单飞静默刷新与撤销，防止并发工具调用重复消耗一次性轮换的 refresh_token。
 */
internal object McpOAuthManager {
    private val locks = ConcurrentHashMap<String, ReentrantLock>()
    private val client = McpOAuthClient()

    fun resolveAccessToken(
        server: McpServerSetting,
        controller: AgentRunController = AgentRunController(),
    ): String? = when (server.authorizationType) {
        McpAuthorizationType.BEARER -> McpServerRepository.bearerToken(server.id)
        McpAuthorizationType.OAUTH -> resolveOAuthToken(server.id, rejectedToken = null, controller = controller)
        else -> null
    }

    fun refreshOnUnauthorized(
        server: McpServerSetting,
        rejectedToken: String,
        controller: AgentRunController = AgentRunController(),
    ): String? {
        if (server.authorizationType != McpAuthorizationType.OAUTH) return null
        return runCatching {
            resolveOAuthToken(server.id, rejectedToken = rejectedToken, controller = controller)
        }.getOrNull()
    }

    fun authorize(
        serverUrl: String,
        overrides: McpOAuthClientOverrides = McpOAuthClientOverrides(),
        initialChallenge: McpBearerChallenge? = null,
        controller: AgentRunController,
        onAuthorizationUrl: (String) -> Unit,
    ): McpOAuthCredential = client.authorize(
        serverUrl = serverUrl,
        overrides = overrides,
        initialChallenge = initialChallenge,
        controller = controller,
        onAuthorizationUrl = onAuthorizationUrl,
    )

    fun revokeBestEffort(credential: McpOAuthCredential?) {
        if (credential == null || credential.revocationEndpoint.isNullOrBlank()) return
        runCatching { client.revoke(credential) }
    }

    private fun resolveOAuthToken(
        serverId: String,
        rejectedToken: String?,
        controller: AgentRunController,
    ): String {
        val lock = locks.computeIfAbsent(serverId) { ReentrantLock() }
        return lock.withLock {
            controller.throwIfCancelled()
            val credential = McpServerRepository.oauthCredential(serverId)
                ?: throw McpOAuthException(
                    "mcp_oauth_reauth_required",
                    AppStrings.get(R.string.mcp_oauth_err_reauth_required, "MCP OAuth 授权已失效，请重新授权"),
                    requiresReauthorization = true,
                )
            val now = System.currentTimeMillis()
            val rejected = rejectedToken != null && rejectedToken == credential.accessToken
            if (credential.isAuthorized && !rejected && !credential.isExpiredOrExpiring(now)) {
                return@withLock credential.accessToken
            }
            if (credential.refreshToken.isBlank()) {
                if (credential.isAuthorized || !credential.needsReauthorization) {
                    runCatching { McpServerRepository.saveOAuthCredential(serverId, credential.withoutTokens()) }
                }
                throw McpOAuthException(
                    "mcp_oauth_reauth_required",
                    AppStrings.get(R.string.mcp_oauth_err_reauth_required, "MCP OAuth 授权已失效，请重新授权"),
                    requiresReauthorization = true,
                )
            }
            val refreshed = try {
                client.refresh(credential, controller)
            } catch (error: McpOAuthException) {
                if (error.requiresReauthorization) {
                    runCatching { McpServerRepository.saveOAuthCredential(serverId, credential.withoutTokens()) }
                }
                AndroidAgentLogger.warn("MCP OAuth token refresh failed: serverId=$serverId code=${error.code}")
                throw error
            }
            McpServerRepository.saveOAuthCredential(serverId, refreshed)
            refreshed.accessToken
        }
    }
}
