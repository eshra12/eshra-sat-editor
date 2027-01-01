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
        require(channelRecordSize in setOf(92, 96, 100, 104)) { "حجم سجل القناة غير مدعوم: $channelRecordSize بايت" }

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
        val raw = bytes.copyOfRange(textStart, end)

        // Some receiver databases store UTF-8 channel names without a DVB
        // selector byte (0x02). Treat only strictly valid, non-ASCII UTF-8 as
        // UTF-8; otherwise preserve the legacy unmarked ISO-8859-1 behaviour.
        // This avoids turning names such as "قران كريم" into "Ù‚Ø±..." while
        // keeping ordinary ASCII and legacy single-byte names unchanged.
        val effectiveEncoding = if (first != 0x02 && raw.any { (it.toInt() and 0xFF) >= 0x80 }) {
            val utf8 = decodeStrictUtf8(raw)
            if (utf8 != null) {
                return ArabicShaper.normalizeAndFixOrder(utf8) to "UTF-8"
            }
            encoding
        } else {
            encoding
        }

        val decoded = runCatching { String(raw, Charset.forName(charsetName)) }
            .getOrElse { String(raw, Charsets.ISO_8859_1) }
        return ArabicShaper.normalizeAndFixOrder(decoded) to effectiveEncoding
    }

    private fun decodeStrictUtf8(raw: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(raw))
            .toString()
    } catch (_: Exception) {
        null
    }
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
        require(recordSize in setOf(92, 96, 100, 104) && channelBase.toInt() + recordSize * channels.size == sourceBytes.size) {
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

    /** Merge selected satellites from another DB15 database into the open database.
     * Satellite, transponder and channel tables are rebuilt together so references remain valid.
     * Existing destination records are preserved; imported channel records are converted
     * between the supported 92/96/100/104-byte layouts using their common 92-byte core.
     */
    fun mergeSatellites(destinationBytes: ByteArray, donorBytes: ByteArray, selectedSatelliteNames: Set<String>): ByteArray {
        data class Layout(val satCount: Int, val tpCount: Int, val tvCount: Int, val radioCount: Int,
                          val satBase: Int, val tpBase: Int, val chBase: Int, val recordSize: Int)
        fun layout(bytes: ByteArray): Layout {
            require(bytes.size >= HEADER_SIZE && String(bytes, 0, 4, Charsets.US_ASCII).startsWith("db15")) { "ملف DB15 غير صالح" }
            val tp = readU32(bytes, 8); val tv = readU32(bytes, 12); val radio = readU32(bytes, 16); val sat = readU32(bytes, 20)
            require(tp in 0..100_000 && sat in 0..1_000 && tv + radio in 1..200_000) { "ترويسة DB15 بها أعداد غير صالحة" }
            val satBase = HEADER_SIZE; val tpBaseLong = satBase.toLong() + sat.toLong() * SATELLITE_SIZE
            val chBaseLong = tpBaseLong + tp.toLong() * TRANSPONDER_SIZE
            require(chBaseLong <= bytes.size) { "جداول الملف تتجاوز حجمه" }
            val total = tv + radio; val rem = bytes.size - chBaseLong.toInt()
            require(rem % total == 0) { "تعذر حساب سجل القناة" }
            val rs = rem / total; require(rs in setOf(92, 96, 100, 104)) { "سجل قناة غير مدعوم: $rs" }
            return Layout(sat,tp,tv,radio,satBase,tpBaseLong.toInt(),chBaseLong.toInt(),rs)
        }
        val dst = layout(destinationBytes); val src = layout(donorBytes)
        // DB15 variants share the first 92 bytes of the channel record used by
        // this editor (kind, name, TP reference and common tuning fields). Some
        // firmware variants append 4 or 8 or 12 bytes. Rebuild each imported
        // record at the destination width instead of rejecting cross-width merges.
        // Bytes beyond the common 92-byte layout are firmware-specific and are
        // not interpreted by this editor; they are zero-filled when the target
        // record is wider and omitted when the target is narrower.
        fun convertChannelRecord(source: ByteArray, targetSize: Int): ByteArray {
            require(source.size in setOf(92, 96, 100, 104)) { "حجم سجل المصدر غير مدعوم: ${source.size}" }
            require(targetSize in setOf(92, 96, 100, 104)) { "حجم سجل الهدف غير مدعوم: $targetSize" }
            return ByteArray(targetSize).also { target ->
                System.arraycopy(source, 0, target, 0, minOf(source.size, targetSize))
            }
        }
        require(selectedSatelliteNames.isNotEmpty()) { "اختر قمرًا واحدًا على الأقل" }
        val dstSatNames = (0 until dst.satCount).map { decodeDvbText(destinationBytes,dst.satBase+it*SATELLITE_SIZE+4,20).trim() }
        val srcSatNames = (0 until src.satCount).map { decodeDvbText(donorBytes,src.satBase+it*SATELLITE_SIZE+4,20).trim() }
        val dstTps = (0 until dst.tpCount).map { destinationBytes.copyOfRange(dst.tpBase+it*TRANSPONDER_SIZE,dst.tpBase+(it+1)*TRANSPONDER_SIZE) }
        val dstSats = (0 until dst.satCount).map { destinationBytes.copyOfRange(dst.satBase+it*SATELLITE_SIZE,dst.satBase+(it+1)*SATELLITE_SIZE) }
        val dstChannels = (0 until dst.tvCount+dst.radioCount).map { destinationBytes.copyOfRange(dst.chBase+it*dst.recordSize,dst.chBase+(it+1)*dst.recordSize) }
        val selectedSrcIndices = srcSatNames.indices.filter { srcSatNames[it] in selectedSatelliteNames }
        require(selectedSrcIndices.isNotEmpty()) { "الأقمار المختارة غير موجودة في ملف المصدر" }

        val satRecords = dstSats.toMutableList()
        val appendedSatelliteNames = HashSet<String>()
        selectedSrcIndices.forEach { si ->
            val name = srcSatNames[si]
            if (dstSatNames.none { it == name } && appendedSatelliteNames.add(name)) {
                satRecords.add(donorBytes.copyOfRange(src.satBase+si*SATELLITE_SIZE,src.satBase+(si+1)*SATELLITE_SIZE))
            }
        }
        // Correct satellite mapping to actual appended record positions (dedupe by name).
        val satIndexByName = dstSatNames.withIndex().associate { it.value to it.index }.toMutableMap()
        satRecords.drop(dst.satCount).forEachIndexed { index, rec ->
            val name = decodeDvbText(rec,4,20).trim(); satIndexByName.putIfAbsent(name,dst.satCount+index)
        }
        val satMap = selectedSrcIndices.associateWith { satIndexByName[srcSatNames[it]] ?: error("تعذر ربط القمر") }

        val tpMap = HashMap<Int,Int>(); val tpRecords = dstTps.toMutableList()
        val selectedTpIndices = (0 until src.tpCount).filter { ti ->
            val sourceSat = readU16(donorBytes,src.tpBase+ti*TRANSPONDER_SIZE+20)
            sourceSat in satMap
        }
        selectedTpIndices.forEach { oldTi ->
            val newRec = donorBytes.copyOfRange(src.tpBase+oldTi*TRANSPONDER_SIZE,src.tpBase+(oldTi+1)*TRANSPONDER_SIZE)
            val oldSat = readU16(newRec,20); val mappedSat = satMap[oldSat] ?: error("فهرس القمر غير معروف")
            require(mappedSat <= 0xFFFF) { "عدد الأقمار تجاوز حد الفهرس" }
            newRec[20] = (mappedSat and 0xFF).toByte(); newRec[21] = ((mappedSat ushr 8) and 0xFF).toByte()
            tpMap[oldTi] = tpRecords.size; tpRecords.add(newRec)
        }
        val newChannelRecords = ArrayList<ByteArray>()
        var addedTv = 0; var addedRadio = 0
        val donorTotal = src.tvCount + src.radioCount
        repeat(donorTotal) { ci ->
            val off = src.chBase + ci*src.recordSize
            val oldTp = readU16(donorBytes,off+44)
            val newTp = tpMap[oldTp] ?: return@repeat
            val sourceRecord = donorBytes.copyOfRange(off,off+src.recordSize)
            val record = convertChannelRecord(sourceRecord, dst.recordSize)
            require(newTp <= 0xFFFF) { "عدد الترددات تجاوز حد الفهرس" }
            record[44] = (newTp and 0xFF).toByte(); record[45] = ((newTp ushr 8) and 0xFF).toByte()
            when (record[1].toInt() and 0xFF) { 1 -> addedTv++; 2 -> addedRadio++ }
            newChannelRecords.add(record)
        }
        require(newChannelRecords.isNotEmpty()) { "الأقمار المختارة لا تحتوي على قنوات مرتبطة بترددات" }
        val allChannels = dstChannels + newChannelRecords
        val totalTv = dst.tvCount + addedTv; val totalRadio = dst.radioCount + addedRadio
        val totalSat = satRecords.size; val totalTp = tpRecords.size
        require(totalSat <= 0xFFFF && totalTp <= 0xFFFF && totalTv + totalRadio <= 200_000) { "الدمج تجاوز حدود صيغة الملف" }
        val out = ByteArray(HEADER_SIZE + totalSat*SATELLITE_SIZE + totalTp*TRANSPONDER_SIZE + allChannels.size*dst.recordSize)
        System.arraycopy(destinationBytes,0,out,0,HEADER_SIZE)
        writeU32(out,8,totalTp); writeU32(out,12,totalTv); writeU32(out,16,totalRadio); writeU32(out,20,totalSat)
        var cursor=HEADER_SIZE
        satRecords.forEach { System.arraycopy(it,0,out,cursor,SATELLITE_SIZE); cursor+=SATELLITE_SIZE }
        tpRecords.forEach { System.arraycopy(it,0,out,cursor,TRANSPONDER_SIZE); cursor+=TRANSPONDER_SIZE }
        allChannels.forEach { rec -> require(rec.size==dst.recordSize) { "اختلاف حجم سجل القناة بين الملفين؛ أوقف الدمج لحماية البيانات" }; System.arraycopy(rec,0,out,cursor,rec.size); cursor+=rec.size }
        return out
    }

    private fun writeU32(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset]=(value and 0xFF).toByte(); bytes[offset+1]=((value ushr 8) and 0xFF).toByte()
        bytes[offset+2]=((value ushr 16) and 0xFF).toByte(); bytes[offset+3]=((value ushr 24) and 0xFF).toByte()
    }

    private fun encodeWithCharset(value: String, charsetName: String): ByteArray {
        val encoder = Charset.forName(charsetName).newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val buffer = encoder.encode(CharBuffer.wrap(value))
        return ByteArray(buffer.remaining()).also { buffer.get(it) }
    }
}
