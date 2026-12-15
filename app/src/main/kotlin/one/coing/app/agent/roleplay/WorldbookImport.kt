package one.coing.app.agent.roleplay

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** 导入文件识别出的世界书格式。 */
internal enum class WorldbookImportFormat {
    SillyTavern,
    EmbeddedCharacterBook,
    CharacterBook,
    NovelAi,
    Generic,
}

internal sealed interface WorldbookImportResult {
    data class Success(
        val format: WorldbookImportFormat,
        val draft: CharacterBookDraft,
    ) : WorldbookImportResult

    data class Failure(val reason: Reason) : WorldbookImportResult

    enum class Reason { InvalidJson, Unsupported, EmptyEntries }
}

/**
 * 外部世界书导入解析：自动识别 SillyTavern World Info、角色卡内嵌
 * character_book、独立 character_book、NovelAI lorebook，并做通用兜底
 * （含 keywords/constantActive/before_system_prompt 等异名字段的格式）。
 * 全部映射到 [CharacterBookDraft]，保存走现有世界书保存链；原始条目字段
 * 保留在 entry.raw（规范化字段覆盖同名项），injectDepth/role 等本软件
 * 不支持的来源字段只作来源信息保留，不触发 unsupported 整条跳过；真正的
 * 不支持特性（正则关键字、特殊插入位置等）仍可被现有机制检出。
 * 解析失败或条目为空明确报错，不部分导入。
 */
internal object WorldbookImportParser {

    /** 导入文件大小上限（字节）。 */
    const val MAX_FILE_BYTES = 5 * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    /** 顶层 entries 之外可容纳世界书的容器字段。 */
    private val containerKeys = listOf("lorebook", "worldbook", "worldBook", "book", "data")

    fun parse(text: String): WorldbookImportResult {
        val root = runCatching { json.parseToJsonElement(text.trim()) }.getOrNull()
            ?: return WorldbookImportResult.Failure(WorldbookImportResult.Reason.InvalidJson)
        return when (root) {
            // 根是条目数组：直接导入，无书名与设置。
            is JsonArray -> entriesResult(
                format = null,
                book = JsonObject(emptyMap()),
                entriesElement = root,
            )
            is JsonObject -> parseObject(root)
            else -> WorldbookImportResult.Failure(WorldbookImportResult.Reason.Unsupported)
        }
    }

    private fun parseObject(root: JsonObject): WorldbookImportResult {
        // 角色卡内嵌：data.character_book 或顶层 character_book，只取世界书。
        val embedded = ((root["data"] as? JsonObject)?.get("character_book") as? JsonObject)
            ?: (root["character_book"] as? JsonObject)
        if (embedded != null) {
            return entriesResult(
                format = WorldbookImportFormat.EmbeddedCharacterBook,
                book = embedded,
                entriesElement = embedded["entries"],
            )
        }
        if (root["entries"] != null) {
            return entriesResult(format = null, book = root, entriesElement = root["entries"])
        }
        // 容器字段：lorebook/worldbook/worldBook/book/data 里的 entries，
        // 容器本身也可以直接是条目数组。
        for (key in containerKeys) {
            when (val container = root[key]) {
                is JsonObject -> if (container["entries"] != null) {
                    return entriesResult(
                        format = null,
                        book = container,
                        entriesElement = container["entries"],
                        fallbackName = root.bookName(),
                    )
                }
                is JsonArray -> return entriesResult(
                    format = null,
                    book = root,
                    entriesElement = container,
                )
                else -> Unit
            }
        }
        // 单条目文件：根对象本身就是一条带内容/关键词的条目。
        if (looksLikeEntry(root)) {
            return entriesResult(
                format = WorldbookImportFormat.Generic,
                book = JsonObject(emptyMap()),
                entriesElement = JsonArray(listOf(root)),
            )
        }
        return WorldbookImportResult.Failure(WorldbookImportResult.Reason.Unsupported)
    }

    private fun entriesResult(
        format: WorldbookImportFormat?,
        book: JsonObject,
        entriesElement: JsonElement?,
        fallbackName: String = "",
    ): WorldbookImportResult {
        val entryObjects: List<JsonObject> = when (entriesElement) {
            is JsonArray -> entriesElement.mapNotNull { it as? JsonObject }
            is JsonObject -> entriesElement.entries
                .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
                .mapNotNull { it.value as? JsonObject }
            else -> return WorldbookImportResult.Failure(
                WorldbookImportResult.Reason.Unsupported,
            )
        }
        if (entryObjects.isEmpty()) {
            return WorldbookImportResult.Failure(WorldbookImportResult.Reason.EmptyEntries)
        }
        val entries = entryObjects.mapIndexedNotNull { index, entry ->
            mapEntry(entry, index)
        }
        if (entries.isEmpty()) {
            return WorldbookImportResult.Failure(WorldbookImportResult.Reason.Unsupported)
        }
        val settings = book.settingsSource()
        return WorldbookImportResult.Success(
            format = format ?: detectFormat(book, entriesElement, entryObjects),
            draft = CharacterBookDraft(
                name = book.bookName().ifBlank { fallbackName },
                scanDepth = settings.firstInt(
                    "scan_depth", "scanDepth", "scan_range", "scanRange", "depth", "maxDepth",
                ),
                recursiveScanning = settings.firstBool(
                    "recursive_scanning", "recursiveScanning", "recursive", "recursion",
                ),
                tokenBudget = settings.firstInt(
                    "token_budget", "tokenBudget", "tokenBudgetSize", "budget", "maxTokens",
                ),
                entries = entries,
                raw = book,
            ),
        )
    }

    /** 设置可能在书对象本身，也可能嵌在 settings/config 子对象里。 */
    private fun JsonObject.settingsSource(): JsonObject {
        val nested = (this["settings"] as? JsonObject) ?: (this["config"] as? JsonObject)
            ?: return this
        // 书对象字段优先，嵌套设置补缺。
        return JsonObject(nested.toMutableMap().apply { putAll(this@settingsSource) })
    }

    private fun JsonObject.bookName(): String = firstText(
        "name", "title", "bookName", "worldbookName", "lorebookName",
    )

    private fun looksLikeEntry(obj: JsonObject): Boolean =
        contentAliases.any { obj.text(it).isNotBlank() } &&
            (keyAliases.any { obj.strings(it).isNotEmpty() } ||
                constantAliases.any { obj.bool(it) == true })

    private fun detectFormat(
        book: JsonObject,
        entriesElement: JsonElement?,
        entries: List<JsonObject>,
    ): WorldbookImportFormat {
        if (book.containsKey("lorebookVersion") ||
            entries.any { it.containsKey("displayName") && it.containsKey("text") }
        ) {
            return WorldbookImportFormat.NovelAi
        }
        if (entriesElement is JsonObject) return WorldbookImportFormat.SillyTavern
        if (entries.any {
                it.containsKey("keysecondary") || it.containsKey("disable") ||
                    (it.containsKey("key") && it.containsKey("comment"))
            }
        ) {
            return WorldbookImportFormat.SillyTavern
        }
        if (entries.any {
                it.containsKey("secondary_keys") || it.containsKey("insertion_order")
            } || book.containsKey("scan_depth") || book.containsKey("token_budget")
        ) {
            return WorldbookImportFormat.CharacterBook
        }
        // keywords/constantActive 等异名格式认不出具体出处，归通用格式。
        return WorldbookImportFormat.Generic
    }

    private val keyAliases = listOf(
        "keys", "key", "keywords", "keyword", "triggers", "trigger",
        "primary_keys", "primaryKeys",
    )
    private val secondaryKeyAliases = listOf(
        "secondary_keys", "secondaryKeys", "keysecondary",
        "secondary_keywords", "secondaryKeywords",
    )
    private val contentAliases = listOf("content", "text", "entry", "value")
    private val nameAliases = listOf("name", "comment", "title", "displayName", "label")
    private val constantAliases = listOf(
        "constant", "constantActive", "alwaysActive", "always_active", "isConstant",
    )

    private fun mapEntry(entry: JsonObject, index: Int): CharacterBookEntryDraft? {
        val content = entry.firstText(*contentAliases.toTypedArray())
        val keys = entry.firstStrings(*keyAliases.toTypedArray())
        // 通用兜底下限：认不出内容且无关键词的条目跳过；全部认不出时上层报错。
        if (content.isBlank() && keys.isEmpty()) return null
        val secondaryKeys = entry.firstStrings(*secondaryKeyAliases.toTypedArray())
        val name = entry.firstText(*nameAliases.toTypedArray())
        val enabled = entry.firstBool("enabled", "enable", "active")
            ?: entry.firstBool("disable", "disabled")?.let { !it }
            ?: true
        val constant = entry.firstBool(*constantAliases.toTypedArray()) ?: false
        val selective = entry.firstBool("selective", "isSelective") ?: false
        val insertionOrder = entry.firstInt(
            "insertion_order", "insertionOrder", "order", "priority",
            "insertorder", "sortOrder",
        ) ?: index
        // position：数字 0→before_char、1→after_char、其他→after_char 且
        // 原始数字保留在 extensions.position（特殊位置仍被 unsupported 检出）；
        // 字符串别名映射到 before/after_char，原始字符串保留在
        // extensions.source_position，不触发特殊位置判定。
        val positionElement = entry["position"] as? JsonPrimitive
        val positionNumber = positionElement?.intOrNull
            ?: positionElement?.contentOrNull?.trim()?.toIntOrNull()
        val positionText = positionElement?.contentOrNull?.trim()?.lowercase().orEmpty()
        val position = when {
            positionNumber == 0 -> "before_char"
            positionNumber != null -> "after_char"
            positionText in beforePositions -> "before_char"
            else -> "after_char"
        }
        val extensions = ((entry["extensions"] as? JsonObject)?.toMutableMap()
            ?: mutableMapOf()).apply {
            if (positionNumber != null) {
                put("position", JsonPrimitive(positionNumber))
            } else if (positionText.isNotEmpty() &&
                positionText !in setOf("before_char", "after_char")
            ) {
                put("source_position", JsonPrimitive(positionText))
            }
            // injectDepth/role 本软件不支持，只作来源信息保留，不影响运行，
            // 也不触发 unsupported 把整条跳过。
            entry["injectDepth"]?.let { put("source_injectDepth", it) }
            entry["role"]?.let { put("source_role", it) }
        }
        val raw = JsonObject(entry.toMutableMap().apply {
            put("name", JsonPrimitive(name))
            put("content", JsonPrimitive(content))
            put("keys", JsonArray(keys.map(::JsonPrimitive)))
            put("secondary_keys", JsonArray(secondaryKeys.map(::JsonPrimitive)))
            put("enabled", JsonPrimitive(enabled))
            put("constant", JsonPrimitive(constant))
            put("selective", JsonPrimitive(selective))
            put("position", JsonPrimitive(position))
            put("insertion_order", JsonPrimitive(insertionOrder))
            put("extensions", JsonObject(extensions))
        })
        return CharacterBookEntryDraft(
            name = name,
            content = content,
            keys = keys,
            secondaryKeys = secondaryKeys,
            enabled = enabled,
            constant = constant,
            selective = selective,
            position = position,
            insertionOrder = insertionOrder,
            raw = raw,
        )
    }

    private val beforePositions = setOf(
        "before_char", "before_character", "before_system_prompt",
        "before_prompt", "before",
    )

    /** 追加：保留现有世界书设置，导入条目 insertionOrder 顺延到现有之后。 */
    fun append(current: CharacterBookDraft, imported: CharacterBookDraft): CharacterBookDraft {
        if (current.entries.isEmpty()) {
            return current.copy(entries = imported.entries)
        }
        val offset = (current.entries.maxOf { it.insertionOrder } + 1) -
            imported.entries.minOf { it.insertionOrder }
        return current.copy(
            entries = current.entries + imported.entries.map {
                it.copy(insertionOrder = it.insertionOrder + offset)
            },
        )
    }

    /** 替换：采用导入设置，导入文件缺失的设置保留现有值。 */
    fun replace(current: CharacterBookDraft, imported: CharacterBookDraft): CharacterBookDraft =
        CharacterBookDraft(
            name = imported.name.ifBlank { current.name },
            scanDepth = imported.scanDepth ?: current.scanDepth,
            recursiveScanning = imported.recursiveScanning ?: current.recursiveScanning,
            tokenBudget = imported.tokenBudget ?: current.tokenBudget,
            entries = imported.entries,
            raw = imported.raw,
        )

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.firstText(vararg keys: String): String =
        keys.firstNotNullOfOrNull { text(it).takeIf(String::isNotBlank) }.orEmpty()

    private fun JsonObject.int(key: String): Int? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.intOrNull
            ?: primitive.doubleOrNull?.toInt()
            ?: primitive.contentOrNull?.trim()?.toIntOrNull()
    }

    private fun JsonObject.firstInt(vararg keys: String): Int? =
        keys.firstNotNullOfOrNull { int(it) }

    private fun JsonObject.bool(key: String): Boolean? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        primitive.booleanOrNull?.let { return it }
        primitive.doubleOrNull?.let { return it != 0.0 }
        return when (primitive.contentOrNull?.trim()?.lowercase()) {
            "true", "yes", "on", "1" -> true
            "false", "no", "off", "0" -> false
            else -> null
        }
    }

    private fun JsonObject.firstBool(vararg keys: String): Boolean? =
        keys.firstNotNullOfOrNull { bool(it) }

    private fun JsonObject.strings(key: String): List<String> = when (val value = this[key]) {
        is JsonArray -> value.flatMap {
            (it as? JsonPrimitive)?.contentOrNull?.let(::splitKeywords).orEmpty()
        }
        is JsonPrimitive -> value.contentOrNull?.let(::splitKeywords).orEmpty()
        else -> emptyList()
    }

    private fun JsonObject.firstStrings(vararg keys: String): List<String> =
        keys.firstNotNullOfOrNull { strings(it).takeIf(List<String>::isNotEmpty) }
            .orEmpty().distinct()

    /**
     * 关键词拆分：逗号/顿号/分号/换行分隔；含「/」的写法如「姿势/动作」
     * 拆成两个关键词，避免整条被当正则关键字跳过。本身是完整正则字面量
     * （/pattern/flags 形式）保持原样，走现有 unsupported 提示，不拆坏。
     */
    private fun splitKeywords(raw: String): List<String> =
        raw.split(',', '，', '、', ';', '；', '\n', '\r')
            .flatMap { token ->
                val trimmed = token.trim()
                when {
                    trimmed.isEmpty() -> emptyList()
                    isRegexLiteral(trimmed) -> listOf(trimmed)
                    '/' in trimmed -> trimmed.split('/').map(String::trim)
                        .filter(String::isNotBlank)
                    else -> listOf(trimmed)
                }
            }

    private fun isRegexLiteral(key: String): Boolean {
        val slash = key.lastIndexOf('/')
        return key.startsWith('/') && slash > 0 &&
            key.substring(slash + 1).all(Char::isLetter)
    }
}
