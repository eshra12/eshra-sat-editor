package com.sunplus.editor

object Db15Engine : ReceiverEngine {
    override val id = "DB15"
    override val displayName = "صن بلص DB15"
    override val supportedExtensions = setOf("bin", "abs")
    override val supportsWrite = true

    override fun canHandle(bytes: ByteArray, fileName: String): Boolean =
        bytes.size >= 24 && String(bytes, 0, 4, Charsets.US_ASCII) == "db15"

    override fun scan(bytes: ByteArray): List<ChannelItem> = SunplusCodec.scanChannels(bytes)

    override fun applyChanges(sourceBytes: ByteArray, channels: List<ChannelItem>): ByteArray =
        SunplusCodec.applyChangesToBytes(sourceBytes, channels)
}
