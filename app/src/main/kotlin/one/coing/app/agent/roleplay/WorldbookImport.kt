package one.coing.app.agent.roleplay

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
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
 * character_book、独立 character_book、NovelAI lorebook，并做通用兜底。
 * 全部映射到 [CharacterBookDraft]，保存走现有世界书保存链；原始条目字段
 * 保留在 entry.raw（规范化字段覆盖同名项），不支持的特性仍可被现有
 * unsupported 机制检出。解析失败或条目为空明确报错，不部分导入。
 */
internal object WorldbookImportParser {

    /** 导入文件大小上限（字节）。 */
    const val MAX_FILE_BYTES = 5 * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): WorldbookImportResult {
        val root = runCatching { json.parseToJsonElement(text.trim()) as? JsonObject }
            .getOrNull() ?: return WorldbookImportResult.Failure(
            WorldbookImportResult.Reason.InvalidJson,
        )
        // 角色卡内嵌：data.character_book 或顶层 character_book，只取世界书。
        val embedded = ((root["data"] as? JsonObject)?.get("character_book") as? JsonObject)
            ?: (root["character_book"] as? JsonObject)
        if (embedded != null) {
            return bookResult(WorldbookImportFormat.EmbeddedCharacterBook, embedded)
        }
        val entriesElement = root["entries"]
            ?: return WorldbookImportResult.Failure(WorldbookImportResult.Reason.Unsupported)
        val entryObjects: List<JsonObject> = when (entriesElement) {
            is JsonArray -> entriesElement.mapNotNull { it as? JsonObject }
            is JsonObject -> entriesElement.entries
                .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
                .mapNotNull { it.value as? JsonObject }
            else -> return WorldbookImportResult.Failure(WorldbookImportResult.Reason.Unsupported)
        }
        if (entryObjects.isEmpty()) {
            return WorldbookImportResult.Failure(WorldbookImportResult.Reason.EmptyEntries)
        }
        val format = detectFormat(root, entriesElement, entryObjects)
        val entries = entryObjects.mapIndexedNotNull { index, entry ->
            mapEntry(entry, index)
        }
        if (entries.isEmpty()) {
            return WorldbookImportResult.Failure(WorldbookImportResult.Reason.Unsupported)
        }
        return WorldbookImportResult.Success(
            format = format,
            draft = CharacterBookDraft(
                name = root.text("name"),
                scanDepth = root.int("scan_depth") ?: root.int("scanDepth")
                    ?: root.int("scanRange"),
                recursiveScanning = root.bool("recursive_scanning")
                    ?: root.bool("recursiveScanning"),
                tokenBudget = root.int("token_budget") ?: root.int("tokenBudget")
                    ?: root.int("tokenBudgetSize"),
                entries = entries,
                raw = root,
            ),
        )
    }

    private fun bookResult(
        format: WorldbookImportFormat,
        book: JsonObject,
    ): WorldbookImportResult {
        val entryObjects = (book["entries"] as? JsonArray)
            ?.mapNotNull { it as? JsonObject }.orEmpty()
        if (entryObjects.isEmpty()) {
            return WorldbookImportResult.Failure(WorldbookImportResult.Reason.EmptyEntries)
        }
        val entries = entryObjects.mapIndexedNotNull { index, entry ->
            mapEntry(entry, index)
        }
        if (entries.isEmpty()) {
            return WorldbookImportResult.Failure(WorldbookImportResult.Reason.Unsupported)
        }
        return WorldbookImportResult.Success(
            format = format,
            draft = CharacterBookDraft(
                name = book.text("name"),
                scanDepth = book.int("scan_depth"),
                recursiveScanning = book.bool("recursive_scanning"),
                tokenBudget = book.int("token_budget"),
                entries = entries,
                raw = book,
            ),
        )
    }

    private fun detectFormat(
        root: JsonObject,
        entriesElement: JsonElement,
        entries: List<JsonObject>,
    ): WorldbookImportFormat {
        if (root.containsKey("lorebookVersion") ||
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
            } || root.containsKey("scan_depth") || root.containsKey("token_budget")
        ) {
            return WorldbookImportFormat.CharacterBook
        }
        return WorldbookImportFormat.Generic
    }

    private fun mapEntry(entry: JsonObject, index: Int): CharacterBookEntryDraft? {
        val content = entry.text("content").ifEmpty { entry.text("text") }
        val keys = entry.strings("keys").ifEmpty { entry.strings("key") }
        // 通用兜底下限：认不出内容且无关键词的条目跳过；全部认不出时上层报错。
        if (content.isBlank() && keys.isEmpty()) return null
        val secondaryKeys = entry.strings("secondary_keys")
            .ifEmpty { entry.strings("secondaryKeys") }
            .ifEmpty { entry.strings("keysecondary") }
        val name = entry.text("name")
            .ifEmpty { entry.text("comment") }
            .ifEmpty { entry.text("displayName") }
            .ifEmpty { entry.text("title") }
        val enabled = entry.bool("enabled")
            ?: entry.bool("disable")?.let { !it }
            ?: true
        val constant = entry.bool("constant") ?: false
        val selective = entry.bool("selective") ?: false
        val insertionOrder = entry.int("insertion_order")
            ?: entry.int("insertionOrder")
            ?: entry.int("order")
            ?: index
        // position：数字 0→before_char、1→after_char、其他→after_char 且
        // 原始数字保留在 extensions.position；字符串原样认 before/after。
        val positionElement = entry["position"] as? JsonPrimitive
        val positionNumber = positionElement?.intOrNull
        val position = when {
            positionNumber == 0 -> "before_char"
            positionNumber != null -> "after_char"
            else -> entry.text("position").takeIf {
                it == "before_char" || it == "after_char"
            } ?: "after_char"
        }
        val extensions = ((entry["extensions"] as? JsonObject)?.toMutableMap()
            ?: mutableMapOf()).apply {
            if (positionNumber != null) put("position", JsonPrimitive(positionNumber))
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

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.strings(key: String): List<String> = when (val value = this[key]) {
        is JsonArray -> value.mapNotNull {
            (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
        }
        is JsonPrimitive -> value.contentOrNull
            ?.split(',', '，', '\n')
            ?.map(String::trim)
            ?.filter(String::isNotBlank)
            .orEmpty()
        else -> emptyList()
    }
}
