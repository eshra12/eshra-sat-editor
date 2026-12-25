package com.sunplus.editor

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.CharBuffer

// Sunplus DK DB15/DB15S database parser. Records are parsed by their declared
// counts and fixed record sizes; text scanning is deliberately not used.
data class ChannelItem(
    val id: Int,
    val offset: Int,
    val slotSize: Int,
    var name: String,
    var satellite: String,
    var originalBytes: ByteArray,
    var encodingType: String = "ASCII",
    var originalName: String = name,
    var originalSatellite: String = satellite,
    val channelType: String = "TV",
    val editable: Boolean = true
)

object SunplusCodec {
    const val ALL_SATELLITES = "الكل"
    private const val HEADER_SIZE = 24
    private const val SATELLITE_SIZE = 36
    private const val TRANSPONDER_SIZE = 36
    private const val CHANNEL_NAME_SIZE = 42

    // Resolve charsets once rather than performing a registry lookup for every
    // channel while parsing a receiver database.
    private val DVB_ARABIC_CHARSET: Charset = Charset.forName("ISO-8859-6")
    private val DVB_LATIN_CHARSET: Charset = Charsets.ISO_8859_1

    private val commonArabicMap = mapOf(
        "MBC" to "إم بي سي",
        "MBC1" to "إم بي سي 1",
        "MBC2" to "إم بي سي 2",
        "MBC MASR" to "إم بي سي مصر",
        "MBC MASR 2" to "إم بي سي مصر 2",
        "CBC" to "سي بي سي",
        "DMC" to "دي إم سي",
        "ON E" to "أون إي",
        "ON SPORT" to "أون سبورت",
        "ELMEHWAR" to "قناة المحور HD",
        "ALHAYAT" to "قناة الحياة",
        "AL JAZEERA" to "الجزيرة الإخبارية",
        "AL ARABIYA" to "العربية",
        "BEIN SPORT" to "بي إن سبورت 1 HD",
        "BEIN SPORTS" to "بي إن سبورت HD",
        "QURAN" to "قناة القرآن الكريم",
        "AL QAHERA NEWS" to "القاهرة الإخبارية"
    )

    private val noiseWords = setOf(
        "NEW TP", "DB15S", "TEST", "PROMO", "EUTELSAT", "NILESAT", "NOORSAT", "GULFSAT", "HARMONIC"
    )

    data class ScanReport(val total: Int, val tv: Int, val radio: Int, val unknown: Int, val recordSize: Int, val satellites: Int, val transponders: Int)
    var lastScanReport: ScanReport? = null

    private data class SatelliteRecord(val name: String)
    private data class TransponderRecord(val satelliteIndex: Int)

    /** Reads a Sunplus DK DB15/DB15S file using its header and record tables. */
    fun scanChannels(bytes: ByteArray): List<ChannelItem> {
        require(bytes.size >= HEADER_SIZE) { "الملف أقصر من ترويسة DB15" }
        require(String(bytes, 0, 4, Charsets.US_ASCII) == "db15") { "صيغة الملف غير مدعومة: الترويسة ليست db15" }

        val transponderCount = readU32(bytes, 8)
        val tvCount = readU32(bytes, 12)
        val radioCount = readU32(bytes, 16)
        val satelliteCount = readU32(bytes, 20)
        val totalChannelsLong = tvCount.toLong() + radioCount.toLong()
        require(transponderCount in 0..100_000 && satelliteCount in 0..1_000 && totalChannelsLong in 1..200_000) {
            "أعداد السجلات في الترويسة غير منطقية"
        }
        val totalChannels = totalChannelsLong.toInt()
        val satelliteBase = HEADER_SIZE
        val transponderBaseLong = satelliteBase.toLong() + satelliteCount.toLong() * SATELLITE_SIZE
        val channelBaseLong = transponderBaseLong + transponderCount.toLong() * TRANSPONDER_SIZE
        require(channelBaseLong <= bytes.size) { "جداول الأقمار والترددات تتجاوز حجم الملف" }
        val channelBase = channelBaseLong.toInt()
        val channelBytes = bytes.size - channelBase
        require(channelBytes % totalChannels == 0) { "حجم سجلات القنوات لا يتوافق مع أعداد الترويسة" }
        val channelRecordSize = channelBytes / totalChannels
        require(channelRecordSize in setOf(92, 96, 100)) { "حجم سجل القناة غير مدعوم: $channelRecordSize بايت" }

        val satellites = ArrayList<SatelliteRecord>(satelliteCount)
        repeat(satelliteCount) { index ->
            val off = satelliteBase + index * SATELLITE_SIZE
            val name = decodeDvbText(bytes, off + 4, 20).ifBlank { "قمر ${index + 1}" }
            satellites.add(SatelliteRecord(name))
        }

        val transponders = ArrayList<TransponderRecord>(transponderCount)
        repeat(transponderCount) { index ->
            val off = transponderBaseLong.toInt() + index * TRANSPONDER_SIZE
            val satIndex = readU16(bytes, off + 20)
            transponders.add(TransponderRecord(satIndex))
        }

        val result = ArrayList<ChannelItem>(totalChannels)
        var tvSeen = 0
        var radioSeen = 0
        repeat(totalChannels) { index ->
            val recordOff = channelBase + index * channelRecordSize
            val kind = bytes[recordOff + 1].toInt() and 0xFF
            val channelType = when (kind) {
                1 -> { tvSeen++; "TV" }
                2 -> { radioSeen++; "RADIO" }
                else -> "UNKNOWN ($kind)"
            }

            val fieldOff = recordOff + 2
            val decoded = decodeDvbTextWithEncoding(bytes, fieldOff, CHANNEL_NAME_SIZE)
            val name = decoded.first.ifBlank { "قناة بدون اسم ${index + 1}" }
            val tpIndex = readU16(bytes, recordOff + 44)
            val satIndex = transponders.getOrNull(tpIndex)?.satelliteIndex ?: -1
            val satName = satellites.getOrNull(satIndex)?.name ?: "قمر غير معروف"

            result.add(
                ChannelItem(
                    id = index + 1,
                    offset = fieldOff,
                    slotSize = CHANNEL_NAME_SIZE,
                    name = name,
                    satellite = satName,
                    originalBytes = bytes.copyOfRange(fieldOff, fieldOff + CHANNEL_NAME_SIZE),
                    encodingType = if (kind == 1 || kind == 2) decoded.second else "UNKNOWN_KIND_$kind",
                    originalName = name,
                    channelType = channelType,
                    editable = kind == 1 || kind == 2
                )
            )
        }
        val unknown = totalChannels - tvSeen - radioSeen
        lastScanReport = ScanReport(totalChannels, tvSeen, radioSeen, unknown, channelRecordSize, satelliteCount, transponderCount)
        // Keep every declared channel slot visible, even if a firmware variant uses
        // an unfamiliar record-kind byte. Unknown records remain read-only and are
        // copied byte-for-byte during save.
        return result
    }

    /** Retained for callers; satellite names now come only from the satellite table. */
    fun detectSatellites(bytes: ByteArray): List<Pair<Int, String>> {
        if (bytes.size < HEADER_SIZE || String(bytes, 0, 4, Charsets.US_ASCII) != "db15") return emptyList()
        val count = readU32(bytes, 20)
        if (count !in 0..1_000 || HEADER_SIZE + count * SATELLITE_SIZE > bytes.size) return emptyList()
        return (0 until count).map { i ->
            val off = HEADER_SIZE + i * SATELLITE_SIZE
            off to decodeDvbText(bytes, off + 4, 20)
        }
    }

    private fun decodeDvbText(bytes: ByteArray, offset: Int, length: Int): String =
        decodeDvbTextWithEncoding(bytes, offset, length).first

    /** DVB SI text: 0x02 selects ISO-8859-6 Arabic; unprefixed text is Latin. */
    private fun decodeDvbTextWithEncoding(bytes: ByteArray, offset: Int, length: Int): Pair<String, String> {
        val endLimit = offset + length
        var end = offset
        while (end < endLimit && bytes[end].toInt() != 0) end++
        if (end == offset) return "" to "ASCII"
        val first = bytes[offset].toInt() and 0xFF
        val textStart: Int
        val encoding: String
        val charsetName: String
        if (first == 0x02) {
            textStart = offset + 1
            encoding = "DVB_ISO8859_6"
            charsetName = "ISO-8859-6"
        } else {
            textStart = offset
            encoding = "ASCII"
            charsetName = "ISO-8859-1"
        }
        // Decode directly from the original byte array slice: avoid allocating
        // a temporary ByteArray for every channel name.
        val charset = if (first == 0x02) DVB_ARABIC_CHARSET else DVB_LATIN_CHARSET
        val decoded = runCatching {
            charset.decode(ByteBuffer.wrap(bytes, textStart, end - textStart)).toString()
        }.getOrElse {
            DVB_LATIN_CHARSET.decode(ByteBuffer.wrap(bytes, textStart, end - textStart)).toString()
        }
        return ArabicShaper.normalizeAndFixOrder(decoded) to encoding
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readU32(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    /** Display helper used by the RecyclerView adapter. */
    fun formatForUi(name: String): String =
        ArabicShaper.toRtlDisplay(cleanDisplayName(name))

    /** True when a channel name contains at least one Arabic letter. */
    fun hasArabicLetters(name: String): Boolean =
        name.any { it in '\u0621'..'\u064A' || it in '\u066E'..'\u06D3' }

    /** Normalize user-entered names without reversing Arabic text or changing its meaning. */
    fun cleanDisplayName(name: String): String =
        ArabicShaper.normalizeAndFixOrder(name)
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            .trim()

    fun autoArabize(name: String): String {
        val upper = name.uppercase().trim()
        for ((en, ar) in commonArabicMap) {
            if (upper == en) return ar
        }
        var result = upper
        commonArabicMap.entries.sortedByDescending { it.key.length }.forEach { (en, ar) ->
            if (result.contains(en)) result = result.replace(en, ar)
        }
        return if (result == upper) name else result
    }

    fun applyTatweel(text: String, repeat: Int = 1, maxUtf8Bytes: Int = 80): String =
        ArabicShaper.applySmartTatweel(text, repeat, maxUtf8Bytes)


    fun redecodeChannels(channels: List<ChannelItem>, mode: String) {
        for (ch in channels) {
            if (ch.encodingType == "ASCII" && mode == "AUTO") continue
            val raw = if (ch.originalBytes.firstOrNull()?.toInt()?.and(0xFF) == 0x02) ch.originalBytes.copyOfRange(1, ch.originalBytes.size) else ch.originalBytes
            val decoded = ArabicShaper.decodeArabicBytes(raw, mode)
            val fixed = ArabicShaper.normalizeAndFixOrder(decoded)
            if (fixed.isNotBlank()) {
                ch.name = fixed
                ch.originalName = fixed
                ch.encodingType = mode
            }
        }
    }

    fun applyChangesToBytes(sourceBytes: ByteArray, channels: List<ChannelItem>, charset: Charset = Charsets.UTF_8): ByteArray {
        val out = sourceBytes.copyOf()
        require(sourceBytes.size >= HEADER_SIZE && String(sourceBytes, 0, 4, Charsets.US_ASCII) == "db15") {
            "ملف المصدر ليس DB15 صالحاً"
        }
        val transponderCount = readU32(sourceBytes, 8)
        val tvCount = readU32(sourceBytes, 12)
        val radioCount = readU32(sourceBytes, 16)
        val satelliteCount = readU32(sourceBytes, 20)
        val total = tvCount.toLong() + radioCount.toLong()
        require(total == channels.size.toLong() && total > 0) { "عدد القنوات في الذاكرة لا يطابق ترويسة الملف" }
        val channelBase = HEADER_SIZE.toLong() + satelliteCount.toLong() * SATELLITE_SIZE + transponderCount.toLong() * TRANSPONDER_SIZE
        require(channelBase <= sourceBytes.size) { "موضع جدول القنوات خارج الملف" }
        val recordSize = (sourceBytes.size - channelBase.toInt()) / channels.size
        require(recordSize in setOf(92, 96, 100) && channelBase.toInt() + recordSize * channels.size == sourceBytes.size) {
            "تعذر تحديد حجم سجل القناة بأمان"
        }

        // Rebuild the channel table in the current in-memory order. This makes
        // move-up/down and move-to-number persist in the exported receiver file.
        val sourceOffsets = channels.map { it.offset - 2 }
        require(sourceOffsets.distinct().size == channels.size && sourceOffsets.all {
            it >= channelBase.toInt() && it + recordSize <= sourceBytes.size
        }) { "ترتيب القنوات يحتوي على مواضع غير صالحة أو مكررة" }
        channels.forEachIndexed { index, channel ->
            val destination = channelBase.toInt() + index * recordSize
            System.arraycopy(sourceBytes, sourceOffsets[index], out, destination, recordSize)
            if (channel.editable && channel.name != channel.originalName) {
                val encoded = when (channel.encodingType.uppercase()) {
                    "DVB_ISO8859_6" -> byteArrayOf(0x02) + encodeWithCharset(channel.name, "ISO-8859-6")
                    "ASCII" -> if (channel.name.any { it in '\u0600'..'\u06FF' }) {
                        byteArrayOf(0x02) + encodeWithCharset(channel.name, "ISO-8859-6")
                    } else encodeWithCharset(channel.name, "ISO-8859-1")
                    "UTF-16" -> ByteBuffer.allocate(channel.name.length * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
                        channel.name.forEach { putShort(it.code.toShort()) }
                    }.array()
                    "UTF16LE" -> channel.name.toByteArray(Charsets.UTF_16LE)
                    "UTF16BE" -> channel.name.toByteArray(Charsets.UTF_16BE)
                    "UTF-8", "UTF8" -> channel.name.toByteArray(Charsets.UTF_8)
                    else -> byteArrayOf(0x02) + encodeWithCharset(channel.name, "ISO-8859-6")
                }
                require(encoded.size < channel.slotSize) {
                    "اسم القناة «${channel.name}» أطول من المساحة الأصلية (${encoded.size}/${channel.slotSize} بايت). اختصر الاسم لتجنب إتلاف الملف."
                }
                for (j in 0 until channel.slotSize) out[destination + 2 + j] = if (j < encoded.size) encoded[j] else 0.toByte()
            }
        }

        // Update satellite table entries only when a channel carries an explicit rename.
        detectSatellites(sourceBytes).forEach { (recordOffset, oldName) ->
            val renamed = channels.firstOrNull { it.originalSatellite == oldName && it.satellite != oldName }?.satellite
            if (renamed != null) {
                val encodedSat = byteArrayOf(0x02) + encodeWithCharset(renamed, "ISO-8859-6")
                require(encodedSat.size <= 20) { "اسم القمر أطول من المساحة المتاحة (20 بايت)" }
                for (i in 0 until 20) out[recordOffset + 4 + i] = if (i < encodedSat.size) encodedSat[i] else 0
            }
        }
        return out
    }

    private fun encodeWithCharset(value: String, charsetName: String): ByteArray {
        val encoder = Charset.forName(charsetName).newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val buffer = encoder.encode(CharBuffer.wrap(value))
        return ByteArray(buffer.remaining()).also { buffer.get(it) }
    }
}
