package com.sunplus.editor

object M3uEngine : ReceiverEngine {
    override val id = "M3U"
    override val displayName = "قوائم M3U / M3U8"
    override val supportedExtensions = setOf("m3u", "m3u8")
    override val supportsWrite = true

    private val streamUrls = LinkedHashMap<Int, String>()
    private val extInfAttrs = LinkedHashMap<Int, String>()
    private var nextSyntheticId = 100_000

    override fun canHandle(bytes: ByteArray, fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext in supportedExtensions) return true
        val head = bytes.copyOfRange(0, minOf(bytes.size, 64))
            .toString(Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return head.startsWith("#EXTM3U", ignoreCase = true) ||
            head.startsWith("#EXTINF", ignoreCase = true)
    }

    override fun scan(bytes: ByteArray): List<ChannelItem> {
        streamUrls.clear()
        extInfAttrs.clear()
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val result = mutableListOf<ChannelItem>()

        var pendingName = ""
        var pendingGroup = "عام"
        var pendingAttrs = ""
        var idCounter = 1

        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#EXTM3U", ignoreCase = true)) continue

            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val commaIdx = line.lastIndexOf(',')
                val headerPart = if (commaIdx >= 0) line.substring(0, commaIdx) else line
                pendingName = if (commaIdx >= 0) line.substring(commaIdx + 1).trim() else ""
                pendingAttrs = headerPart
                val groupMatch = Regex("""group-title="([^"]*)"""").find(headerPart)
                pendingGroup = groupMatch?.groupValues?.get(1)?.ifBlank { "عام" } ?: "عام"
            } else if (!line.startsWith("#")) {
                val id = idCounter++
                val name = pendingName.ifBlank { "قناة $id" }
                streamUrls[id] = line
                extInfAttrs[id] = pendingAttrs.ifBlank { "#EXTINF:-1 group-title=\"$pendingGroup\"" }
                result.add(
                    ChannelItem(
                        id = id,
                        offset = id,
                        slotSize = 128,
                        name = name,
                        satellite = pendingGroup,
                        originalBytes = line.toByteArray(Charsets.UTF_8),
                        encodingType = "M3U_URL",
                        originalName = name,
                        originalSatellite = pendingGroup,
                        channelType = "TV",
                        editable = true
                    )
                )
                pendingName = ""
                pendingGroup = "عام"
                pendingAttrs = ""
            }
        }
        nextSyntheticId = idCounter + 100
        return result
    }

    fun getUrl(channelId: Int): String = streamUrls[channelId].orEmpty()

    fun setUrl(channelId: Int, url: String) {
        streamUrls[channelId] = url.trim()
    }

    fun createChannel(name: String, url: String, group: String): ChannelItem {
        val cleanGroup = group.ifBlank { "عام" }
        val cleanName = name.trim()
        val cleanUrl = url.trim()
        val id = nextSyntheticId++
        streamUrls[id] = cleanUrl
        extInfAttrs[id] = "#EXTINF:-1 group-title=\"$cleanGroup\""
        return ChannelItem(
            id = id,
            offset = id,
            slotSize = 128,
            name = cleanName,
            satellite = cleanGroup,
            originalBytes = cleanUrl.toByteArray(Charsets.UTF_8),
            encodingType = "M3U_URL",
            originalName = cleanName,
            originalSatellite = cleanGroup,
            channelType = "TV",
            editable = true
        )
    }

    override fun applyChanges(sourceBytes: ByteArray, channels: List<ChannelItem>): ByteArray {
        val sb = StringBuilder("#EXTM3U\n")
        for (ch in channels) {
            val url = streamUrls[ch.id] ?: String(ch.originalBytes, Charsets.UTF_8).trim()
            val rawAttrs = extInfAttrs[ch.id] ?: "#EXTINF:-1 group-title=\"${ch.satellite}\""
            val updatedAttrs = if (rawAttrs.contains("group-title=")) {
                rawAttrs.replace(Regex("""group-title="[^"]*""""), "group-title=\"${ch.satellite}\"")
            } else {
                "$rawAttrs group-title=\"${ch.satellite}\""
            }
            sb.append(updatedAttrs).append(',').append(ch.name.trim()).append('\n')
            sb.append(url).append('\n')
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }
}
