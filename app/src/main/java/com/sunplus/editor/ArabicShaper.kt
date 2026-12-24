package com.sunplus.editor

import android.text.BidiFormatter
import android.text.TextDirectionHeuristics
import java.text.Normalizer
import java.nio.charset.Charset

object ArabicShaper {

    private val joinableRight = setOf(
        'ب', 'ت', 'ث', 'ج', 'ح', 'خ', 'س', 'ش', 'ص', 'ض',
        'ط', 'ظ', 'ع', 'غ', 'ف', 'ق', 'ك', 'ل', 'م', 'ن', 'ه', 'ي', 'ئ'
    )

    private val joinableLeft = setOf(
        'ب', 'ت', 'ث', 'ج', 'ح', 'خ', 'س', 'ش', 'ص', 'ض',
        'ط', 'ظ', 'ع', 'غ', 'ف', 'ق', 'ك', 'ل', 'م', 'ن', 'ه', 'ي', 'ئ',
        'ا', 'أ', 'إ', 'آ', 'د', 'ذ', 'ر', 'ز', 'و', 'ؤ', 'ة', 'ى'
    )

    // Windows-1256 Arabic mapping for 0x80..0xFF bytes when files are read as Latin-1/ISO-8859-1
    private val cp1256HighMap = mapOf(
        0x80 to '€', 0x81 to 'پ', 0x82 to '‚', 0x83 to 'ƒ', 0x84 to '„', 0x85 to '…', 0x86 to '†', 0x87 to '‡',
        0x88 to 'ˆ', 0x89 to '‰', 0x8A to 'ٹ', 0x8B to '‹', 0x8C to 'Œ', 0x8D to 'چ', 0x8E to 'ژ', 0x8F to 'ڈ',
        0x90 to 'گ', 0x91 to '‘', 0x92 to '’', 0x93 to '“', 0x94 to '”', 0x95 to '•', 0x96 to '–', 0x97 to '—',
        0x98 to 'ک', 0x99 to '™', 0x9A to 'ڑ', 0x9B to '›', 0x9C to 'œ', 0x9D to '‌', 0x9E to '‍', 0x9F to 'ں',
        0xA0 to ' ', 0xA1 to '،', 0xA2 to '¢', 0xA3 to '£', 0xA4 to '¤', 0xA5 to '¥', 0xA6 to '¦', 0xA7 to '§',
        0xA8 to '¨', 0xA9 to '©', 0xAA to 'ھ', 0xAB to '«', 0xAC to '¬', 0xAD to '­', 0xAE to '®', 0xAF to '¯',
        0xB0 to '°', 0xB1 to '±', 0xB2 to '²', 0xB3 to '³', 0xB4 to '´', 0xB5 to 'µ', 0xB6 to '¶', 0xB7 to '·',
        0xB8 to '¸', 0xB9 to '¹', 0xBA to '؛', 0xBB to '»', 0xBC to '¼', 0xBD to '½', 0xBE to '¾', 0xBF to '؟',
        0xC0 to 'ہ', 0xC1 to 'ء', 0xC2 to 'آ', 0xC3 to 'أ', 0xC4 to 'ؤ', 0xC5 to 'إ', 0xC6 to 'ئ', 0xC7 to 'ا',
        0xC8 to 'ب', 0xC9 to 'ة', 0xCA to 'ت', 0xCB to 'ث', 0xCC to 'ج', 0xCD to 'ح', 0xCE to 'خ', 0xCF to 'د',
        0xD0 to 'ذ', 0xD1 to 'ر', 0xD2 to 'ز', 0xD3 to 'س', 0xD4 to 'ش', 0xD5 to 'ص', 0xD6 to 'ض', 0xD7 to '×',
        0xD8 to 'ط', 0xD9 to 'ظ', 0xDA to 'ع', 0xDB to 'غ', 0xDC to 'ـ', 0xDD to 'ف', 0xDE to 'ق', 0xDF to 'ك',
        0xE0 to 'à', 0xE1 to 'ل', 0xE2 to 'â', 0xE3 to 'م', 0xE4 to 'ن', 0xE5 to 'ه', 0xE6 to 'و', 0xE7 to 'ى',
        0xE8 to 'ي', 0xE9 to 'é', 0xEA to 'ê', 0xEB to 'ë', 0xEC to 'ì', 0xED to 'í', 0xEE to 'î', 0xEF to 'ï',
        0xF0 to 'ً', 0xF1 to 'ٌ', 0xF2 to 'ٍ', 0xF3 to 'َ', 0xF4 to 'ô', 0xF5 to 'ُ', 0xF6 to 'ِ', 0xF7 to '÷',
        0xF8 to 'ّ', 0xF9 to 'ù', 0xFA to 'ْ', 0xFB to 'û', 0xFC to 'ü', 0xFD to '‎', 0xFE to '‏', 0xFF to 'ے'
    )

    fun decodeArabicBytes(raw: ByteArray, mode: String = "AUTO"): String {
        if (raw.isEmpty()) return ""
        return when (mode) {
            "CP1256" -> decodeCp1256(raw)
            "ISO8859_6", "ISO-8859-6" -> decodeIso88596(raw)
            "DVB_ISO8859_6" -> decodeIso88596(if (raw.firstOrNull()?.toInt()?.and(0xFF) == 0x02) raw.copyOfRange(1, raw.size) else raw)
            "DVB_AR" -> decodeDvbArabic(raw)
            "CP864" -> decodeCp864Arabic(raw)
            "SWAP_UTF16" -> decodeSwappedUtf16(raw)
            "UTF16LE" -> decodeUtf16(raw, littleEndian = true)
            "UTF16BE" -> decodeUtf16(raw, littleEndian = false)
            "UTF8" -> runCatching { String(raw, Charsets.UTF_8) }.getOrDefault("")
            else -> autoDecode(raw)
        }
    }

    private fun autoDecode(raw: ByteArray): String {
        val candidates = mutableListOf<String>()
        // Sunplus DB15S sample files use ISO-8859-6 for 8-bit Arabic channel names.
        val iso88596 = decodeIso88596(raw)
        if (iso88596.isNotBlank()) candidates.add(iso88596)
        val cp1256 = decodeCp1256(raw)
        if (cp1256.isNotBlank()) candidates.add(cp1256)
        val dvb = decodeDvbArabic(raw)
        if (dvb.isNotBlank()) candidates.add(dvb)
        val cp864 = decodeCp864Arabic(raw)
        if (cp864.isNotBlank()) candidates.add(cp864)
        val sw = decodeSwappedUtf16(raw)
        if (sw.isNotBlank()) candidates.add(sw)

        val utf8 = runCatching { String(raw, Charsets.UTF_8) }.getOrDefault("")
        if (utf8.isNotBlank() && !utf8.contains('�')) candidates.add(utf8)

        if (raw.size >= 4) {
            val le = decodeUtf16(raw, littleEndian = true)
            if (le.isNotBlank() && !le.contains('�')) candidates.add(le)
            val be = decodeUtf16(raw, littleEndian = false)
            if (be.isNotBlank() && !be.contains('�')) candidates.add(be)
        }

        if (candidates.isEmpty()) return String(raw, Charsets.ISO_8859_1)

        return candidates.maxByOrNull { candidate ->
            val clean = normalizeAndFixOrder(candidate)
            val arCount = clean.count { it in '؀'..'ۿ' }
            val asciiCount = clean.count { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == ' ' }
            val badCount = clean.count { it == '�' || it in 'À'..'ÿ' }
            (arCount * 4) + asciiCount - (badCount * 5)
        } ?: cp1256
    }

    // DVB / Sunplus 8-bit Arabic table (0xC0..0xFF + common high bytes)
    private val dvbArabicMap = mapOf(
        0xC1 to 'ء', 0xC2 to 'آ', 0xC3 to 'أ', 0xC4 to 'ؤ', 0xC5 to 'إ', 0xC6 to 'ئ', 0xC7 to 'ا',
        0xC8 to 'ب', 0xC9 to 'ة', 0xCA to 'ت', 0xCB to 'ث', 0xCC to 'ج', 0xCD to 'ح', 0xCE to 'خ', 0xCF to 'د',
        0xD0 to 'ذ', 0xD1 to 'ر', 0xD2 to 'ز', 0xD3 to 'س', 0xD4 to 'ش', 0xD5 to 'ص', 0xD6 to 'ض', 0xD7 to 'ط',
        0xD8 to 'ظ', 0xD9 to 'ع', 0xDA to 'غ', 0xDB to 'ـ', 0xDC to 'ف', 0xDD to 'ق', 0xDE to 'ك', 0xDF to 'ل',
        0xE0 to 'م', 0xE1 to 'ن', 0xE2 to 'ه', 0xE3 to 'و', 0xE4 to 'ى', 0xE5 to 'ي', 0xE6 to 'ً', 0xE7 to 'ٌ',
        0xE8 to 'ٍ', 0xE9 to 'َ', 0xEA to 'ُ', 0xEB to 'ِ', 0xEC to 'ّ', 0xED to 'ْ', 0xEE to 'پ', 0xEF to 'چ',
        0xF0 to 'ژ', 0xF1 to 'ڈ', 0xF2 to 'گ', 0xF3 to 'ک', 0xF4 to 'ڑ', 0xF5 to 'ں', 0xF6 to 'ھ', 0xF7 to 'ہ',
        0xF8 to 'ی', 0xF9 to 'ے', 0xFA to '،', 0xFB to '؛', 0xFC to '؟'
    )

    fun decodeDvbArabic(raw: ByteArray): String {
        val sb = StringBuilder(raw.size)
        for (b in raw) {
            val v = b.toInt() and 0xFF
            if (v == 0x00) break
            if (v < 0x80) {
                if (v >= 0x20) sb.append(v.toChar())
            } else {
                sb.append(dvbArabicMap[v] ?: cp1256HighMap[v] ?: ' ')
            }
        }
        return sb.toString()
    }

    fun dvbEncodingMap(): Map<Char, Int> = dvbArabicMap.entries.associate { (byte, char) -> char to byte }

    fun cp864EncodingMap(): Map<Char, Int> = cp864HighMap.entries.associate { (byte, char) -> char to byte }

    fun toHexPreview(raw: ByteArray, maxBytes: Int = 12): String {
        val slice = raw.take(maxBytes)
        return slice.joinToString(" ") { String.format("%02X", it.toInt() and 0xFF) }
    }

    // Arabic DOS / CP864 mapping for 0x80..0xFF
    private val cp864HighMap = mapOf(
        0x80 to '°', 0x81 to '·', 0x82 to '٠', 0x83 to '١', 0x84 to '٢', 0x85 to '٣', 0x86 to '٤', 0x87 to '٥',
        0x88 to '٦', 0x89 to '٧', 0x8A to '٨', 0x8B to '٩', 0x8C to '٪', 0x8D to '٫', 0x8E to '٬', 0x8F to '×',
        0x90 to '±', 0x91 to '÷', 0x92 to 'ـ', 0x93 to 'ء', 0x94 to 'آ', 0x95 to 'أ', 0x96 to 'ؤ', 0x97 to 'إ',
        0x98 to 'ئ', 0x99 to 'ا', 0x9A to 'ب', 0x9B to 'ة', 0x9C to 'ت', 0x9D to 'ث', 0x9E to 'ج', 0x9F to 'ح',
        0xA0 to 'خ', 0xA1 to 'د', 0xA2 to 'ذ', 0xA3 to 'ر', 0xA4 to 'ز', 0xA5 to 'س', 0xA6 to 'ش', 0xA7 to 'ص',
        0xA8 to 'ض', 0xA9 to 'ط', 0xAA to 'ظ', 0xAB to 'ع', 0xAC to 'غ', 0xAD to 'ف', 0xAE to 'ق', 0xAF to 'ك',
        0xB0 to 'ل', 0xB1 to 'م', 0xB2 to 'ن', 0xB3 to 'ه', 0xB4 to 'و', 0xB5 to 'ى', 0xB6 to 'ي', 0xB7 to 'ً',
        0xB8 to 'ٌ', 0xB9 to 'ٍ', 0xBA to 'َ', 0xBB to 'ُ', 0xBC to 'ِ', 0xBD to 'ّ', 0xBE to 'ْ', 0xBF to '؟'
    )

    fun decodeCp864Arabic(raw: ByteArray): String {
        val sb = StringBuilder(raw.size)
        for (b in raw) {
            val v = b.toInt() and 0xFF
            if (v == 0x00) break
            if (v < 0x80) {
                if (v >= 0x20) sb.append(v.toChar())
            } else {
                sb.append(cp864HighMap[v] ?: cp1256HighMap[v] ?: ' ')
            }
        }
        return sb.toString()
    }

    fun decodeSwappedUtf16(raw: ByteArray): String {
        if (raw.size < 4) return ""
        val sb = StringBuilder(raw.size / 2)
        var i = 0
        while (i + 1 < raw.size) {
            val b0 = raw[i].toInt() and 0xFF
            val b1 = raw[i + 1].toInt() and 0xFF
            // Try standard LE, BE, and +0x0600 offset (some Sunplus dumps strip 0x06)
            val codeLe = (b1 shl 8) or b0
            if (codeLe == 0x0000) break
            when {
                codeLe in 0x0600..0x06FF || codeLe in 0xFE70..0xFEFF -> sb.append(codeLe.toChar())
                b1 == 0x00 && b0 in 0x20..0x7E -> sb.append(b0.toChar())
                b1 == 0x00 && b0 in 0xC0..0xFF -> sb.append(cp1256HighMap[b0] ?: ' ')
            }
            i += 2
        }
        return sb.toString()
    }

    // Force-repair mojibake where Arabic bytes were double-encoded or read as Latin-1/Windows-1252
    fun forceRepairArabic(text: String): String {
        val unshaped = unshapeForms(text)
        val nfkc = Normalizer.normalize(unshaped, Normalizer.Form.NFKC)
        val hasArabic = nfkc.any { it in '\u0600'..'\u06FF' }
        if (hasArabic) return normalizeAndFixOrder(nfkc)

        // Try UTF-8 repair first (if double-encoded as Latin-1)
        val rawIso = runCatching { nfkc.toByteArray(Charsets.ISO_8859_1) }.getOrNull()
        if (rawIso != null) {
            val utf8Fixed = runCatching { String(rawIso, Charsets.UTF_8) }.getOrNull()
            if (utf8Fixed != null && utf8Fixed.count { it in '\u0600'..'\u06FF' } >= 2) {
                return normalizeAndFixOrder(utf8Fixed)
            }
        }
        // Try re-encoding Latin-1 bytes as CP1256 or CP864
        val bytes = rawIso ?: ByteArray(0)
        val cp1256 = decodeCp1256(bytes)
        val cp864 = decodeCp864Arabic(bytes)
        val best = listOf(nfkc, cp1256, cp864).maxByOrNull { cand ->
            val ar = cand.count { it in '\u0600'..'\u06FF' }
            val bad = cand.count { it in '\u00C0'..'\u024F' || it == '\uFFFD' }
            ar * 5 - bad * 4
        } ?: nfkc
        return normalizeAndFixOrder(best)
    }

    private fun decodeIso88596(raw: ByteArray): String {
        val charset = runCatching { Charset.forName("ISO-8859-6") }.getOrNull()
            ?: return decodeIso88596Fallback(raw)
        val end = raw.indexOf(0.toByte()).let { if (it < 0) raw.size else it }
        return runCatching { String(raw, 0, end, charset) }.getOrElse { decodeIso88596Fallback(raw) }
    }

    private fun decodeIso88596Fallback(raw: ByteArray): String {
        val sb = StringBuilder(raw.size)
        for (byte in raw) {
            val v = byte.toInt() and 0xFF
            if (v == 0) break
            when {
                v < 0x20 -> Unit
                v in 0x20..0x7E -> sb.append(v.toChar())
                v == 0xA0 -> sb.append(' ')
                v == 0xA4 -> sb.append('¤')
                v == 0xAC -> sb.append('،')
                v == 0xAD -> sb.append('­')
                v == 0xBB -> sb.append('؛')
                v == 0xBF -> sb.append('؟')
                v in 0xC1..0xDA -> sb.append("ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي"[v - 0xC1])
                v == 0xE0 -> sb.append('ـ')
                v == 0xE1 -> sb.append('ف')
                v == 0xE2 -> sb.append('ق')
                v == 0xE3 -> sb.append('ك')
                v == 0xE4 -> sb.append('ل')
                v == 0xE5 -> sb.append('م')
                v == 0xE6 -> sb.append('ن')
                v == 0xE7 -> sb.append('ه')
                v == 0xE8 -> sb.append('و')
                v == 0xE9 -> sb.append('ى')
                v == 0xEA -> sb.append('ي')
                v == 0xEB -> sb.append('ً')
                v == 0xEC -> sb.append('ٌ')
                v == 0xED -> sb.append('ٍ')
                v == 0xEE -> sb.append('َ')
                v == 0xEF -> sb.append('ُ')
                v == 0xF0 -> sb.append('ِ')
                v == 0xF1 -> sb.append('ّ')
                v == 0xF2 -> sb.append('ْ')
                else -> sb.append(' ')
            }
        }
        return sb.toString()
    }

    private fun decodeCp1256(raw: ByteArray): String {
        val sb = StringBuilder(raw.size)
        for (b in raw) {
            val v = b.toInt() and 0xFF
            if (v == 0x00) break
            if (v < 0x80) {
                if (v >= 0x20) sb.append(v.toChar())
            } else {
                sb.append(cp1256HighMap[v] ?: v.toChar())
            }
        }
        return sb.toString()
    }

    private fun decodeUtf16(raw: ByteArray, littleEndian: Boolean): String {
        val sb = StringBuilder(raw.size / 2)
        var i = 0
        while (i + 1 < raw.size) {
            val b0 = raw[i].toInt() and 0xFF
            val b1 = raw[i + 1].toInt() and 0xFF
            val code = if (littleEndian) (b1 shl 8) or b0 else (b0 shl 8) or b1
            if (code == 0x0000) break
            if (code in 0x20..0x7E || code in 0x0600..0x06FF || code in 0xFE70..0xFEFF) {
                sb.append(code.toChar())
            }
            i += 2
        }
        return sb.toString()
    }

    fun unshapeForms(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val mapped = when (ch.code) {
                0xFE80 -> 'ء'
                in 0xFE81..0xFE82 -> 'آ'
                in 0xFE83..0xFE84 -> 'أ'
                in 0xFE85..0xFE86 -> 'ؤ'
                in 0xFE87..0xFE88 -> 'إ'
                in 0xFE89..0xFE8C -> 'ئ'
                in 0xFE8D..0xFE8E -> 'ا'
                in 0xFE8F..0xFE92 -> 'ب'
                in 0xFE93..0xFE94 -> 'ة'
                in 0xFE95..0xFE98 -> 'ت'
                in 0xFE99..0xFE9C -> 'ث'
                in 0xFE9D..0xFEA0 -> 'ج'
                in 0xFEA1..0xFEA4 -> 'ح'
                in 0xFEA5..0xFEA8 -> 'خ'
                in 0xFEA9..0xFEAA -> 'د'
                in 0xFEAB..0xFEAC -> 'ذ'
                in 0xFEAD..0xFEAE -> 'ر'
                in 0xFEAF..0xFEB0 -> 'ز'
                in 0xFEB1..0xFEB4 -> 'س'
                in 0xFEB5..0xFEB8 -> 'ش'
                in 0xFEB9..0xFEBC -> 'ص'
                in 0xFEBD..0xFEC0 -> 'ض'
                in 0xFEC1..0xFEC4 -> 'ط'
                in 0xFEC5..0xFEC8 -> 'ظ'
                in 0xFEC9..0xFECC -> 'ع'
                in 0xFECD..0xFED0 -> 'غ'
                in 0xFED1..0xFED4 -> 'ف'
                in 0xFED5..0xFED8 -> 'ق'
                in 0xFED9..0xFEDC -> 'ك'
                in 0xFEDD..0xFEE0 -> 'ل'
                in 0xFEE1..0xFEE4 -> 'م'
                in 0xFEE5..0xFEE8 -> 'ن'
                in 0xFEE9..0xFEEC -> 'ه'
                in 0xFEED..0xFEEE -> 'و'
                in 0xFEEF..0xFEF0 -> 'ى'
                in 0xFEF1..0xFEF4 -> 'ي'
                in 0xFEF5..0xFEF6 -> "لآ"
                in 0xFEF7..0xFEF8 -> "لأ"
                in 0xFEF9..0xFEFA -> "لإ"
                in 0xFEFB..0xFEFC -> "لا"
                else -> null
            }
            if (mapped != null) sb.append(mapped) else sb.append(ch)
        }
        return sb.toString()
    }

    fun normalizeAndFixOrder(raw: String): String {
        val unshaped = unshapeForms(raw)
        val nfkc = Normalizer.normalize(unshaped, Normalizer.Form.NFKC)
        val stripped = nfkc
            .replace(Regex("[\u064B-\u065F\u0670\u06D6-\u06ED]"), "")
            .replace(Regex("\u200E|\u200F|\u202A-\u202E|\u2066-\u2069"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Keep Unicode characters in logical order. Android TextView already applies the
        // Unicode Bidirectional Algorithm; reversing Arabic words here corrupts valid names.
        return stripped
    }

    private fun fixSingleArabicToken(token: String): String {
        if (token.length < 3) return token
        val hasAr = token.any { it in '؀'..'ۿ' }
        val hasLat = token.any { it in 'A'..'Z' || it in 'a'..'z' }
        if (!hasAr || hasLat) return token

        val rev = token.reversed()
        val normalScore = joinScore(token)
        val revScore = joinScore(rev)
        return if (revScore > normalScore + 1) rev else token
    }

    private fun joinScore(word: String): Int {
        var score = 0
        if (word.startsWith("ال")) score += 3
        if (word.endsWith("ة") || word.endsWith("ى") || word.endsWith("ي")) score += 2
        for (i in 0 until word.length - 1) {
            val a = word[i]
            val b = word[i + 1]
            if (a in joinableRight && b in joinableLeft) score += 1
        }
        return score
    }

    fun toRtlDisplay(text: String): String {
        // Return logical Unicode text. Direction is handled by the view, not by reversing bytes.
        return normalizeAndFixOrder(text)
    }

    fun applySmartTatweel(text: String, repeat: Int = 1, maxUtf8Bytes: Int = 80): String {
        val clean = forceRepairArabic(text)
        if (clean.isBlank()) return clean
        // Allow stronger visual stretching while preserving the encoded field limit.
        val kashida = "ـ".repeat(repeat.coerceIn(1, 160))
        val sb = StringBuilder()
        var added = 0
        val maxInsertions = clean.length
        for (i in clean.indices) {
            val c = clean[i]
            sb.append(c)
            if (c in joinableRight && added < maxInsertions && i < clean.lastIndex) {
                val next = clean[i + 1]
                if (next != ' ' && next != 'ـ' && next in joinableLeft) {
                    val candidate = sb.toString() + kashida + clean.substring(i + 1)
                    // Sunplus Arabic names are commonly DVB-marked ISO-8859-6;
                    // counting UTF-8 here used to consume 3 bytes per tatweel
                    // although the receiver stores it as one byte.
                    val encodedSize = try {
                        1 + java.nio.charset.Charset.forName("ISO-8859-6").newEncoder()
                            .encode(java.nio.CharBuffer.wrap(candidate)).remaining()
                    } catch (_: Exception) {
                        candidate.toByteArray(Charsets.UTF_8).size
                    }
                    if (encodedSize <= maxUtf8Bytes) {
                        sb.append(kashida)
                        added++
                    }
                }
            }
        }
        return normalizeAndFixOrder(sb.toString())
    }
}
