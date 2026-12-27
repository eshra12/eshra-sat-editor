package com.sunplus.editor

import java.nio.charset.Charset

object CamexEngine : ReceiverEngine {
    override val id = "CAMEX"
    override val displayName = "كامكس Camex (قراءة واستكشاف)"
    override val supportedExtensions = setOf("sdx", "cha", "bin")
    override val supportsWrite = false

    override fun canHandle(bytes: ByteArray, fileName: String): Boolean {
        val lower = fileName.lowercase()
        val hasMagic = bytes.size >= 8 &&
            (String(bytes, 0, 5, Charsets.US_ASCII).equals("camex", ignoreCase = true) ||
                String(bytes, 0, 4, Charsets.US_ASCII).equals("sdx", ignoreCase = true))
        return hasMagic || lower.contains("camex") || lower.endsWith(".sdx") || lower.endsWith(".cha")
    }

    override fun scan(bytes: ByteArray): List<ChannelItem> {
        require(bytes.isNotEmpty()) { "ملف كامكس فارغ" }
        val candidates = extractReadableEntries(bytes)
        if (candidates.isEmpty()) {
            throw IllegalStateException(
                "لم يتم العثور على أسماء قنوات واضحة في ملف كامكس. استخدم فحص الهيدر Hex لنسخ أول 256 بايت."
            )
        }
        return candidates.mapIndexed { idx, (offset, rawName) ->
            val cleaned = ArabicShaper.normalizeAndFixOrder(rawName).trim()
            ChannelItem(
                id = 500_000 + idx,
                offset = offset,
                slotSize = 32,
                name = cleaned,
                satellite = "Camex",
                originalBytes = bytes.copyOfRange(offset, minOf(bytes.size, offset + 32)),
                encodingType = "CAMEX_RO",
                originalName = cleaned,
                originalSatellite = "Camex",
                channelType = "TV",
                editable = false
            )
        }
    }

    override fun applyChanges(sourceBytes: ByteArray, channels: List<ChannelItem>): ByteArray {
        throw IllegalStateException("الحفظ المباشر لملف كامكس متوقف لحماية الرسيفر حتى تأكيد مواضع السجلات.")
    }

    fun buildHeaderInspection(bytes: ByteArray, maxBytes: Int = 256): String {
        val limit = minOf(bytes.size, maxBytes)
        val sb = StringBuilder("Size: ${bytes.size} bytes\n")
        val charset = runCatching { Charset.forName("ISO-8859-6") }.getOrDefault(Charsets.ISO_8859_1)
        var i = 0
        while (i < limit) {
            val end = minOf(limit, i + 16)
            val hex = (i until end).joinToString(" ") { "%02X".format(bytes[it].toInt() and 0xFF) }
            val ascii = (i until end).joinToString("") {
                val b = bytes[it].toInt() and 0xFF
                if (b in 32..126) b.toChar().toString() else if (b in 0xC1..0xFA) String(byteArrayOf(b.toByte()), charset) else "."
            }
            sb.append("%04X: %-47s  %s\n".format(i, hex, ascii))
            i += 16
        }
        return sb.toString()
    }

    private fun extractReadableEntries(bytes: ByteArray): List<Pair<Int, String>> {
        val results = mutableListOf<Pair<Int, String>>()
        val current = StringBuilder()
        var startOffset = -1
        val charset = runCatching { Charset.forName("ISO-8859-6") }.getOrDefault(Charsets.ISO_8859_1)
        var i = 0
        while (i < bytes.size && results.size < 2000) {
            val b = bytes[i].toInt() and 0xFF
            val isPrintable = (b in 0x20..0x7E) || (b in 0xC1..0xFA)
            if (isPrintable) {
                if (startOffset == -1) startOffset = i
                val ch = if (b in 0x20..0x7E) b.toChar() else String(byteArrayOf(b.toByte()), charset).firstOrNull() ?: '?'
                current.append(ch)
            } else {
                if (current.length in 3..40 && current.any { it.isLetter() }) {
                    val text = current.toString().trim()
                    if (!text.all { it == '?' || it == '.' }) results.add(startOffset to text)
                }
                current.clear()
                startOffset = -1
            }
            i++
        }
        return results
    }
}
