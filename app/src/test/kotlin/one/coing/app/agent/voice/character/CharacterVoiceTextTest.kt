package one.coing.app.agent.voice.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import one.coing.app.data.model.SpeechProtocol

class CharacterVoiceTextTest {
    @Test
    fun stripsCodeBlocksLinksAndMarkdownBeforeSplitting() {
        val markdown = """
            # 标题
            你好 **小满**，这是[链接文字](https://example.com/a)和 https://example.com/b 。
            ```
            val secret = 1
            ```
            第二句！
        """.trimIndent()
        val result = CharacterVoiceText.split(markdown, SpeechProtocol.FISH)
        val spoken = result.segments.joinToString("")
        assertFalse(spoken.contains("val secret"))
        assertFalse(spoken.contains("https://"))
        assertFalse(spoken.contains("**"))
        assertTrue(spoken.contains("链接文字"))
        assertTrue(spoken.contains("第二句"))
        assertFalse(result.excerpt)
    }

    @Test
    fun splitsBySentencePunctuationAndCapsAtSixSegmentsWithExcerpt() {
        val markdown = (1..8).joinToString("") { "第${it}句话。" }
        val result = CharacterVoiceText.split(markdown, SpeechProtocol.MIMO)
        assertEquals(6, result.segments.size)
        assertTrue(result.excerpt)
        assertTrue(result.segments.first().endsWith("。"))
        assertFalse(result.spokenText.contains("第7句话"))
    }

    @Test
    fun exactlySixSegmentsIsNotMarkedExcerpt() {
        val markdown = (1..6).joinToString("") { "第${it}句！" }
        val result = CharacterVoiceText.split(markdown, SpeechProtocol.FISH)
        assertEquals(6, result.segments.size)
        assertFalse(result.excerpt)
    }

    @Test
    fun longSentenceIsChunkedWithinProtocolLimit() {
        val long = "甲".repeat(1_100) + "。"
        val result = CharacterVoiceText.split(long, SpeechProtocol.MIMO)
        assertTrue(result.segments.isNotEmpty())
        assertTrue(result.segments.all { it.length <= CharacterVoiceProtocol.MIMO_MAX_CHARS })
        assertFalse(result.excerpt)
    }

    @Test
    fun blankOrCodeOnlyContentProducesNoSegments() {
        assertTrue(CharacterVoiceText.split("   ", SpeechProtocol.FISH).segments.isEmpty())
        assertTrue(CharacterVoiceText.split("```\ncode only\n```", SpeechProtocol.FISH).segments.isEmpty())
    }

    @Test
    fun concatenatesWavPartsIntoOneWav() {
        val wav1 = CharacterVoiceProtocol.pcm16ToWav(byteArrayOf(1, 2), 24_000)
        val wav2 = CharacterVoiceProtocol.pcm16ToWav(byteArrayOf(3, 4), 24_000)
        val merged = CharacterVoiceText.concatenate(listOf(wav1, wav2), SpeechProtocol.MIMO)
        assertEquals("RIFF", merged.copyOfRange(0, 4).toString(Charsets.US_ASCII))
        assertEquals(44 + 4, merged.size)
        assertEquals(listOf<Byte>(1, 2, 3, 4), merged.copyOfRange(44, merged.size).toList())
        assertEquals("wav", CharacterVoiceText.extensionFor(merged))
        assertEquals("mp3", CharacterVoiceText.extensionFor(byteArrayOf(1, 2, 3, 4, 5)))
    }

    @Test
    fun splitsEnglishPeriodButNotDecimals() {
        val result = CharacterVoiceText.split("Hello world. Version 3.14 is out! Next.", SpeechProtocol.FISH)
        assertEquals(
            listOf("Hello world.", "Version 3.14 is out!", "Next."),
            result.segments,
        )
    }

    @Test
    fun doesNotSplitCommonAbbreviationPeriod() {
        val result = CharacterVoiceText.split("Mr. Smith went home. Next.", SpeechProtocol.FISH)
        assertEquals(listOf("Mr. Smith went home.", "Next."), result.segments)
    }

    @Test
    fun doesNotSplitSingleLetterInitials() {
        val result = CharacterVoiceText.split("J. R. Tolkien wrote it. Next.", SpeechProtocol.FISH)
        assertEquals(listOf("J. R. Tolkien wrote it.", "Next."), result.segments)
    }

    @Test
    fun preservesParagraphBoundaries() {
        val result = CharacterVoiceText.split("第一段。\n\n第二段没有标点", SpeechProtocol.FISH)
        assertEquals(listOf("第一段。", "第二段没有标点"), result.segments)
    }

    @Test
    fun hardCutDoesNotSplitSurrogatePairs() {
        val emoji = "😀"
        val long = "a" + emoji.repeat(300) + "。"
        val result = CharacterVoiceText.split(long, SpeechProtocol.MIMO)
        assertTrue(result.segments.all { it.length <= CharacterVoiceProtocol.MIMO_MAX_CHARS })
        assertTrue(result.segments.none { it.lastOrNull()?.isHighSurrogate() == true })
        assertTrue(result.segments.none { it.firstOrNull()?.isLowSurrogate() == true })
        assertEquals(long.trim(), result.segments.joinToString(""))
    }

    @Test
    fun concatenatesWavWithExtraChunksAndPreservesFormatParams() {
        val wav1 = wavWithExtraChunk(byteArrayOf(1, 2), sampleRate = 16_000, channels = 2)
        val wav2 = wavWithExtraChunk(byteArrayOf(3, 4), sampleRate = 16_000, channels = 2)
        val merged = CharacterVoiceText.concatenateWithInfo(listOf(wav1, wav2), SpeechProtocol.FISH)
        assertFalse(merged.fallbackFirstOnly)
        assertEquals(44 + 4, merged.bytes.size)
        assertEquals(listOf<Byte>(1, 2, 3, 4), merged.bytes.copyOfRange(44, merged.bytes.size).toList())
        // 输出头保留 16k / 2 声道（不是写死 24k 单声道）。
        assertEquals(16_000, le32(merged.bytes, 24))
        assertEquals(2, le16(merged.bytes, 22))
    }

    @Test
    fun inconsistentWavParamsFallBackToFirstSegmentWithFlag() {
        val wav1 = CharacterVoiceProtocol.pcm16ToWav(byteArrayOf(1, 2), 24_000, 1)
        val wav2 = CharacterVoiceProtocol.pcm16ToWav(byteArrayOf(3, 4), 16_000, 1)
        val merged = CharacterVoiceText.concatenateWithInfo(listOf(wav1, wav2), SpeechProtocol.MIMO)
        assertTrue(merged.fallbackFirstOnly)
        assertEquals(wav1.toList(), merged.bytes.toList())
    }

    private fun wavWithExtraChunk(pcm: ByteArray, sampleRate: Int, channels: Int): ByteArray {
        val out = ByteArrayOutputStream()
        fun ascii(value: String) = out.write(value.toByteArray(Charsets.US_ASCII))
        fun le32(value: Int) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
            out.write((value shr 16) and 0xFF)
            out.write((value shr 24) and 0xFF)
        }
        fun le16(value: Int) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
        }
        val byteRate = sampleRate * channels * 2
        ascii("RIFF")
        le32(4 + 24 + 12 + 8 + pcm.size)
        ascii("WAVE")
        ascii("fmt ")
        le32(16)
        le16(1)
        le16(channels)
        le32(sampleRate)
        le32(byteRate)
        le16(channels * 2)
        le16(16)
        ascii("LIST")
        le32(4)
        ascii("abcd")
        ascii("data")
        le32(pcm.size)
        out.write(pcm)
        return out.toByteArray()
    }

    private fun le16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun le32(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}
