package one.coing.app.agent.roleplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldbookImportTest {

    private fun success(text: String): WorldbookImportResult.Success {
        val result = WorldbookImportParser.parse(text)
        assertTrue(result is WorldbookImportResult.Success)
        return result as WorldbookImportResult.Success
    }

    @Test
    fun sillyTavernObjectMap() {
        val result = success(
            """
            {"name":"ST书","entries":{
              "0":{"key":["龙"],"keysecondary":["火"],"comment":"龙条目","content":"龙的内容",
                   "constant":false,"selective":true,"order":5,"position":0,"disable":false},
              "1":{"key":["城"],"comment":"城条目","content":"城的内容","order":6,
                   "position":4,"disable":true}
            }}
            """,
        )
        assertEquals(WorldbookImportFormat.SillyTavern, result.format)
        assertEquals("ST书", result.draft.name)
        assertEquals(2, result.draft.entries.size)
        val first = result.draft.entries[0]
        assertEquals(listOf("龙"), first.keys)
        assertEquals(listOf("火"), first.secondaryKeys)
        assertEquals("龙条目", first.name)
        assertEquals("before_char", first.position)
        assertEquals(5, first.insertionOrder)
        assertTrue(first.enabled)
        assertTrue(first.selective)
        val second = result.draft.entries[1]
        assertEquals(false, second.enabled)
        // 其他 position 映射 after_char，原始数字保留在 extensions。
        assertEquals("after_char", second.position)
        val extensions = second.raw["extensions"] as kotlinx.serialization.json.JsonObject
        assertEquals(
            4,
            (extensions["position"] as kotlinx.serialization.json.JsonPrimitive)
                .content.toInt(),
        )
    }

    @Test
    fun embeddedCharacterBookOnlyExtractsBook() {
        val result = success(
            """
            {"spec":"chara_card_v2","data":{"name":"小满","description":"角色描述",
              "character_book":{"name":"内嵌书","scan_depth":4,"token_budget":512,
                "recursive_scanning":true,
                "entries":[{"keys":["茶"],"secondary_keys":[],"content":"茶的内容",
                  "enabled":true,"constant":false,"selective":false,
                  "position":"before_char","insertion_order":0}]}}}
            """,
        )
        assertEquals(WorldbookImportFormat.EmbeddedCharacterBook, result.format)
        assertEquals("内嵌书", result.draft.name)
        assertEquals(4, result.draft.scanDepth)
        assertEquals(512, result.draft.tokenBudget)
        assertEquals(true, result.draft.recursiveScanning)
        assertEquals("before_char", result.draft.entries.single().position)
    }

    @Test
    fun standaloneCharacterBook() {
        val result = success(
            """
            {"name":"独立书","scan_depth":2,"entries":[
              {"keys":["剑"],"secondary_keys":["锋"],"content":"剑的内容","enabled":true,
               "constant":true,"selective":false,"position":"after_char","insertion_order":3}
            ]}
            """,
        )
        assertEquals(WorldbookImportFormat.CharacterBook, result.format)
        assertEquals(2, result.draft.scanDepth)
        val entry = result.draft.entries.single()
        assertEquals(listOf("锋"), entry.secondaryKeys)
        assertTrue(entry.constant)
        assertEquals(3, entry.insertionOrder)
    }

    @Test
    fun novelAiLorebook() {
        val result = success(
            """
            {"lorebookVersion":1,"entries":[
              {"text":"星舰内容","keys":["星舰"],"displayName":"星舰条目","enabled":true}
            ]}
            """,
        )
        assertEquals(WorldbookImportFormat.NovelAi, result.format)
        val entry = result.draft.entries.single()
        assertEquals("星舰内容", entry.content)
        assertEquals("星舰条目", entry.name)
        assertEquals(listOf("星舰"), entry.keys)
    }

    @Test
    fun genericFallbackAndBadFiles() {
        val generic = success(
            """{"entries":[{"key":"月","content":"月的内容"}]}""",
        )
        assertEquals(WorldbookImportFormat.Generic, generic.format)
        assertEquals(listOf("月"), generic.draft.entries.single().keys)

        assertEquals(
            WorldbookImportResult.Reason.InvalidJson,
            (WorldbookImportParser.parse("not json") as WorldbookImportResult.Failure).reason,
        )
        assertEquals(
            WorldbookImportResult.Reason.EmptyEntries,
            (WorldbookImportParser.parse("""{"entries":[]}""")
                as WorldbookImportResult.Failure).reason,
        )
        assertEquals(
            WorldbookImportResult.Reason.Unsupported,
            (WorldbookImportParser.parse("""{"foo":1}""")
                as WorldbookImportResult.Failure).reason,
        )
    }

    @Test
    fun appendShiftsOrderAndReplaceKeepsMissingSettings() {
        val current = CharacterBookDraft(
            name = "现有书",
            scanDepth = 3,
            tokenBudget = 100,
            entries = listOf(
                CharacterBookEntryDraft(name = "旧", insertionOrder = 10),
            ),
        )
        val imported = CharacterBookDraft(
            name = "导入书",
            entries = listOf(
                CharacterBookEntryDraft(name = "新1", insertionOrder = 0),
                CharacterBookEntryDraft(name = "新2", insertionOrder = 2),
            ),
        )
        val appended = WorldbookImportParser.append(current, imported)
        assertEquals("现有书", appended.name)
        assertEquals(3, appended.scanDepth)
        assertEquals(listOf(10, 11, 13), appended.entries.map { it.insertionOrder })

        val replaced = WorldbookImportParser.replace(current, imported)
        assertEquals("导入书", replaced.name)
        // 导入缺失的设置保留现有值。
        assertEquals(3, replaced.scanDepth)
        assertEquals(100, replaced.tokenBudget)
        assertEquals(2, replaced.entries.size)
    }
}
