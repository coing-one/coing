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
    fun keywordsConstantActiveFormat() {
        // 用户实际格式：keywords / before_system_prompt / constantActive /
        // injectDepth / role，关键词含「/」分隔写法。
        val result = success(
            """
            {"name":"姿势","entries":[
              {"keywords":["姿势/动作","站立"],"content":"姿势内容",
               "position":"before_system_prompt","constantActive":true,
               "injectDepth":2,"role":"system","order":1},
              {"keywords":"跪坐，盘腿;侧卧","content":"第二条",
               "position":"after_system_prompt","constantActive":false,
               "injectDepth":0,"role":"user","order":2,"enabled":false}
            ]}
            """,
        )
        assertEquals(WorldbookImportFormat.Generic, result.format)
        assertEquals("姿势", result.draft.name)
        val first = result.draft.entries[0]
        assertEquals(listOf("姿势", "动作", "站立"), first.keys)
        assertEquals("before_char", first.position)
        assertTrue(first.constant)
        assertTrue(first.enabled)
        assertEquals(1, first.insertionOrder)
        // injectDepth/role 只作来源信息保留，不触发 unsupported 整条跳过。
        assertTrue(CharacterWorldbookSupport.reasons(first.raw).isEmpty())
        val extensions = first.raw["extensions"] as kotlinx.serialization.json.JsonObject
        assertEquals(
            "before_system_prompt",
            (extensions["source_position"] as kotlinx.serialization.json.JsonPrimitive).content,
        )
        assertEquals(
            "system",
            (extensions["source_role"] as kotlinx.serialization.json.JsonPrimitive).content,
        )
        val second = result.draft.entries[1]
        assertEquals(listOf("跪坐", "盘腿", "侧卧"), second.keys)
        assertEquals("after_char", second.position)
        assertEquals(false, second.constant)
        assertEquals(false, second.enabled)
        assertTrue(CharacterWorldbookSupport.reasons(second.raw).isEmpty())
    }

    @Test
    fun rootArrayAndContainerNesting() {
        val array = success(
            """[{"keywords":["月"],"content":"月的内容","constantActive":true}]""",
        )
        assertEquals(WorldbookImportFormat.Generic, array.format)
        assertEquals(listOf("月"), array.draft.entries.single().keys)
        assertTrue(array.draft.entries.single().constant)

        val container = success(
            """
            {"name":"外层名","worldBook":{"name":"内层书","scanDepth":4,
              "tokenBudget":128000,"recursive":true,
              "entries":[{"triggers":["海"],"value":"海的内容","label":"海条目",
                          "alwaysActive":true,"priority":7,"position":"before_prompt"}]}}
            """,
        )
        assertEquals("内层书", container.draft.name)
        assertEquals(4, container.draft.scanDepth)
        assertEquals(128000, container.draft.tokenBudget)
        assertEquals(true, container.draft.recursiveScanning)
        val entry = container.draft.entries.single()
        assertEquals(listOf("海"), entry.keys)
        assertEquals("海的内容", entry.content)
        assertEquals("海条目", entry.name)
        assertTrue(entry.constant)
        assertEquals(7, entry.insertionOrder)
        assertEquals("before_char", entry.position)

        val lorebookArray = success(
            """{"lorebook":[{"keyword":"山","entry":"山的内容","disabled":true}]}""",
        )
        assertEquals(listOf("山"), lorebookArray.draft.entries.single().keys)
        assertEquals("山的内容", lorebookArray.draft.entries.single().content)
        assertEquals(false, lorebookArray.draft.entries.single().enabled)
    }

    @Test
    fun aliasFieldsAndRegexKeywordNotSplit() {
        val result = success(
            """
            {"entries":[
              {"primaryKeys":["/龙.*火/i","城/堡"],"secondaryKeywords":["焰"],
               "text":"正则条目","title":"标题","isConstant":true,
               "isSelective":true,"sortOrder":3,"position":"after"},
              {"trigger":"单一","content":"单一内容","active":false,
               "secondary_keywords":"次一、次二","insertorder":4}
            ]}
            """,
        )
        val first = result.draft.entries[0]
        // 正则字面量保持原样，普通含 / 关键词拆分。
        assertEquals(listOf("/龙.*火/i", "城", "堡"), first.keys)
        assertEquals(listOf("焰"), first.secondaryKeys)
        assertEquals("标题", first.name)
        assertTrue(first.constant)
        assertTrue(first.selective)
        assertEquals(3, first.insertionOrder)
        assertEquals("after_char", first.position)
        // 正则关键字仍被 unsupported 机制检出。
        assertTrue(
            CharacterWorldbookSupport.reasons(first.raw).contains("正则关键字"),
        )
        val second = result.draft.entries[1]
        assertEquals(listOf("单一"), second.keys)
        assertEquals(listOf("次一", "次二"), second.secondaryKeys)
        assertEquals(false, second.enabled)
        assertEquals(4, second.insertionOrder)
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
