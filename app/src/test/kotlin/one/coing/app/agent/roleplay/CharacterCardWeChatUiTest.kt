package one.coing.app.agent.roleplay

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterCardWeChatUiTest {
    @Test
    fun wechatUiDefaultsOffAndPersistsInExtensions() {
        val card = CharacterCardCodec.create("小满")
        assertFalse(card.wechatUiEnabled)

        val enabled = card.withWeChatUi(true)
        assertTrue(enabled.wechatUiEnabled)
        assertEquals(
            true,
            enabled.extensions[WECHAT_UI_EXTENSION_KEY]?.jsonPrimitive?.booleanOrNull,
        )

        val disabled = enabled.withWeChatUi(false)
        assertFalse(disabled.wechatUiEnabled)
    }

    @Test
    fun wechatUiTogglePreservesOtherExtensionsAndFields() {
        val card = CharacterCardCodec.decodeJson(
            """{"name":"小满","description":"设定","extensions":{"fav":true,"foreign":{"x":1}}}""",
        )
        val enabled = card.withWeChatUi(true)
        assertTrue(enabled.wechatUiEnabled)
        assertTrue(enabled.favorite)
        assertEquals("小满", enabled.name)
        assertEquals("设定", enabled.description)
        assertEquals(card.extensions["foreign"], enabled.extensions["foreign"])
    }

    @Test
    fun snapshotReadsFlagAndCorruptSnapshotFallsBackOff() {
        val enabledCard = CharacterCardCodec.create("小满").withWeChatUi(true)
        val binding = RoleplayBinding(
            characterId = "c1",
            cardSnapshotJson = CharacterCardCodec.encodeJson(enabledCard),
            characterName = "小满",
            avatarPath = null,
            userName = "我",
            userDescription = "",
        )
        assertTrue(binding.wechatUiEnabledInSnapshot())

        val legacy = binding.copy(
            cardSnapshotJson = CharacterCardCodec.encodeJson(CharacterCardCodec.create("小满")),
        )
        assertFalse(legacy.wechatUiEnabledInSnapshot())

        val corrupt = binding.copy(cardSnapshotJson = "not json")
        assertFalse(corrupt.wechatUiEnabledInSnapshot())
    }

    @Test
    fun legacyBindingWithoutUserAvatarPathDecodesWithNullDefault() {
        val legacyJson = """{"characterId":"c1","cardSnapshotJson":"{}","characterName":"小满","userName":"我"}"""
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString<RoleplayBinding>(legacyJson)
        assertEquals(null, decoded.userAvatarPath)
        assertEquals("我", decoded.userName)

        val withAvatar = decoded.copy(userAvatarPath = "/data/avatar.img")
        val roundTrip = Json.decodeFromString<RoleplayBinding>(Json.encodeToString(withAvatar))
        assertEquals("/data/avatar.img", roundTrip.userAvatarPath)
    }
}
