package one.coing.app.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsInventoryTest {
    @Test
    fun allLegacySettingsEntriesAreMappedOnceAndEveryGroupHasEntries() {
        val expected = setOf(
            "ModelProviders", "UsageStats", "NewChatDefaultModel", "NewChatDefaultEffort",
            "DefaultReasoningEffort", "StartupConversationMode", "AutoCompaction", "ConversationTitle",
            "Memory", "Skills", "McpServers", "Subagents", "RemoteAgents", "Characters",
            "ScheduledTasks", "ToolsList", "WebTools", "ImageGen", "VirtualDisplay",
            "LinuxEnvironment", "Terminal", "Appearance", "Language", "KeepScreenOn",
            "DataBackup", "SharedFolders", "Workspace", "SystemAssistant", "AssistantOverlay",
            "PowerKeyAssistant", "AutoDefaultAssistant", "CircleToSearchGestureBar",
            "CircleToSearchTwoFinger", "PermissionHealth", "AccessibilityEnhancement",
            "AccessibilityProtection", "SystemEnhance", "AboutVersion", "AboutUpdate",
            "AboutFeedback", "AboutSource", "SpeechSettings", "SpeechRecognition",
            "SpeechSynthesis", "SpeechOss",
        )
        assertEquals(expected, SettingsEntryId.entries.map { it.name }.toSet())
        assertTrue(SettingsEntryId.entries.all { it.placement.isNotBlank() })
        SettingsGroupId.entries.forEach { group ->
            assertTrue(
                "group ${group.wireValue} has no entries",
                SettingsEntryId.entries.any { it.placement.contains("group:${group.wireValue}") },
            )
        }
        assertEquals(5, SettingsGroupId.entries.size)
        assertEquals(
            SettingsGroupId.entries.map { it.wireValue }.toSet(),
            SettingsGroupId.entries.mapNotNull { SettingsGroupId.fromWire(it.wireValue) }.map { it.wireValue }.toSet(),
        )
    }
}
