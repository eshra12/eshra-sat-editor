package com.sunplus.editor

interface ReceiverEngine {
    val id: String
    val displayName: String
    val supportedExtensions: Set<String>
    val supportsWrite: Boolean

    fun canHandle(bytes: ByteArray, fileName: String = ""): Boolean
    fun scan(bytes: ByteArray): List<ChannelItem>
    fun applyChanges(sourceBytes: ByteArray, channels: List<ChannelItem>): ByteArray
}

object EngineRegistry {
    val engines: List<ReceiverEngine> = listOf(
        M3uEngine,
        Db15Engine,
        CamexEngine
    )

    fun detect(bytes: ByteArray, fileName: String = ""): ReceiverEngine? =
        engines.firstOrNull { it.canHandle(bytes, fileName) }
}
