package one.coing.app.agent.voice.character

import java.io.ByteArrayOutputStream
import one.coing.app.agent.voice.tts.SpeechText
import one.coing.app.data.model.SpeechProtocol

internal data class VoiceSegments(
    val segments: List<String>,
    val excerpt: Boolean,
    val spokenText: String,
)

internal data class VoiceConcatenation(
    val bytes: ByteArray,
    /** WAV 参数不一致/混合格式时只保留首段，语音条需要标注节选。 */
    val fallbackFirstOnly: Boolean,
)

/** 角色回复切句与清洗：复用 SpeechText 清洗 Markdown/代码/链接，按句末标点切，最多 6 段。 */
internal object CharacterVoiceText {

    fun split(
        markdown: String,
        protocol: SpeechProtocol,
        maxSegments: Int = CharacterVoiceProtocol.MAX_SEGMENTS,
    ): VoiceSegments {
        val readable = cleanForSpeech(
            SpeechText.readable(markdown)
                // 只压缩行内空白，保留段落换行边界。
                .replace(Regex("[ \\t\\f\\u00A0]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim(),
        )
        if (readable.isBlank() || !hasSpeechContent(readable)) {
            return VoiceSegments(emptyList(), false, "")
        }
        val limit = CharacterVoiceProtocol.segmentCharLimit(protocol)
        // 整条回复在协议字数上限内只发一次请求，不逐句切段放大失败概率；
        // 超限才按上限分段（最多 maxSegments 段，超出标节选）。
        if (readable.length <= limit) {
            return VoiceSegments(listOf(readable), false, readable)
        }
        val pieces = chunkLong(readable, limit).filter { hasSpeechContent(it) }
        val segments = pieces.take(maxSegments)
        return VoiceSegments(
            segments = segments,
            excerpt = pieces.size > maxSegments,
            spokenText = segments.joinToString(""),
        )
    }

    /**
     * 合成前清洗：连续省略号归一为单个「……」（含开头），纯标点段由调用方丢弃。
     * 保留单个省略号的停顿感，避免 Fish 对连续省略号/纯标点瞬时 400。
     */
    internal fun cleanForSpeech(text: String): String {
        var cleaned = text
            .replace(Regex("(?:…{2,}|\\.{3,}|·{3,}|(?:\\.\\s*){3,})"), "……")
            .replace(Regex("^[\\s.…·]+"), "")
            .trim()
        // 开头原本是省略号时保留单个「……」停顿（上面已剥掉，这里按原文补回）。
        if (Regex("^[\\s]*(?:…|\\.\\.\\.)").containsMatchIn(text) && cleaned.isNotEmpty()) {
            cleaned = "……" + cleaned
        }
        return cleaned
    }

    internal fun hasSpeechContent(text: String): Boolean =
        text.any { it.isLetterOrDigit() }

    private fun chunkLong(text: String, limit: Int): List<String> {
        if (text.length <= limit) return listOf(text)
        val result = mutableListOf<String>()
        var remaining = text
        while (remaining.length > limit) {
            val head = remaining.take(limit)
            val boundary = head.indexOfLast { it in "，,、；;。！？!?. " }
            val rawCut = if (boundary >= limit / 3) boundary + 1 else limit
            val cut = safeCut(remaining, rawCut, limit)
            result += remaining.substring(0, cut).trim()
            remaining = remaining.substring(cut).trimStart()
        }
        if (remaining.isNotEmpty()) result += remaining
        return result.filter { it.isNotBlank() }
    }

    private fun safeCut(text: String, rawCut: Int, limit: Int): Int {
        var cut = rawCut.coerceIn(1, text.length)
        if (cut < text.length && text[cut - 1].isHighSurrogate() && text[cut].isLowSurrogate()) cut--
        if (cut <= 0) cut = minOf(limit, text.length)
        if (cut > 1 && cut < text.length && text[cut - 1].isHighSurrogate() && text[cut].isLowSurrogate()) cut--
        return cut.coerceAtLeast(1)
    }

    /**
     * 多段音频合并：WAV 解析 RIFF chunk 找 data 并读取采样率/声道/位深，
     * 参数一致才合并 PCM 重写头；不一致或混合格式只保留首段并标记 fallbackFirstOnly。
     * 纯 mp3 顺序拼接（播放器通常可播，时长由调用方按文本估算）。
     */
    fun concatenateWithInfo(parts: List<ByteArray>, protocol: SpeechProtocol): VoiceConcatenation {
        if (parts.isEmpty()) return VoiceConcatenation(ByteArray(0), false)
        if (parts.size == 1) return VoiceConcatenation(parts[0], false)
        val wavInfos = parts.map(::parseWav)
        if (wavInfos.any { it != null }) {
            if (wavInfos.any { it == null }) return VoiceConcatenation(parts[0], true)
            val infos = wavInfos.filterNotNull()
            val first = infos.first()
            val compatible = first.bitsPerSample == 16 && infos.all {
                it.sampleRate == first.sampleRate &&
                    it.channels == first.channels &&
                    it.bitsPerSample == first.bitsPerSample &&
                    it.audioFormat == first.audioFormat
            }
            if (!compatible) return VoiceConcatenation(parts[0], true)
            val out = ByteArrayOutputStream()
            parts.forEachIndexed { index, part ->
                val info = infos[index]
                out.write(part, info.dataOffset, info.dataSize)
            }
            return VoiceConcatenation(
                CharacterVoiceProtocol.pcm16ToWav(out.toByteArray(), first.sampleRate, first.channels),
                false,
            )
        }
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return VoiceConcatenation(out.toByteArray(), false)
    }

    fun concatenate(parts: List<ByteArray>, protocol: SpeechProtocol): ByteArray =
        concatenateWithInfo(parts, protocol).bytes

    private data class WavInfo(
        val audioFormat: Int,
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int,
        val dataOffset: Int,
        val dataSize: Int,
    )

    private fun parseWav(bytes: ByteArray): WavInfo? {
        if (bytes.size < 44) return null
        if (bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) != "RIFF") return null
        if (bytes.copyOfRange(8, 12).toString(Charsets.US_ASCII) != "WAVE") return null
        var offset = 12
        var audioFormat = 0
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0
        while (offset + 8 <= bytes.size) {
            val id = bytes.copyOfRange(offset, offset + 4).toString(Charsets.US_ASCII)
            val size = readLe32(bytes, offset + 4)
            val body = offset + 8
            if (size < 0 || size > bytes.size - body) {
                // data chunk 可能被截断（流式 WAV 未回填长度），按剩余字节处理。
                if (id == "data" && body < bytes.size) {
                    dataOffset = body
                    dataSize = bytes.size - body
                }
                break
            }
            when (id) {
                "fmt " -> if (size >= 16) {
                    audioFormat = readLe16(bytes, body)
                    channels = readLe16(bytes, body + 2)
                    sampleRate = readLe32(bytes, body + 4)
                    bitsPerSample = readLe16(bytes, body + 14)
                }
                "data" -> {
                    dataOffset = body
                    dataSize = size
                }
            }
            offset = body + size + (size and 1)
        }
        if (audioFormat == 0 || channels <= 0 || sampleRate <= 0 || bitsPerSample <= 0 || dataOffset < 0 || dataSize <= 0) {
            return null
        }
        return WavInfo(audioFormat, channels, sampleRate, bitsPerSample, dataOffset, dataSize)
    }

    private fun readLe16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readLe32(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    fun extensionFor(bytes: ByteArray): String =
        if (bytes.size > 4 && bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RIFF") "wav" else "mp3"
}
