package one.coing.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import one.coing.app.agent.browser.AgentBrowserSession

internal val LocalAgentBrowserSession = staticCompositionLocalOf<AgentBrowserSession?> { null }
