package com.freebuds.controller.adapter.soundpeats.protocol

/** A two-byte SoundPEATS command. */
data class SoundPeatsCommand(val family: Int, val opcode: Int) {
    init {
        require(family in 0..0xFF)
        require(opcode in 0..0xFF)
    }

    fun response(): SoundPeatsCommand = SoundPeatsCommand(family or 0x80, opcode)
}

data class SoundPeatsFrame(
    val version: Int,
    val flags: Int,
    val vendorHigh: Int,
    val vendorLow: Int,
    val command: SoundPeatsCommand,
    val payload: ByteArray,
) {
    fun scalar(): Int = payload.lastOrNull()?.toInt()?.and(0xFF) ?: 0

    fun firmware(): String = if (payload.size <= 1) "" else {
        payload.copyOfRange(1, payload.size)
            .toString(Charsets.US_ASCII)
            .trimEnd('\u0000', ' ')
    }

    /** ANC level and transparency replies use a header followed by (code, active) pairs. */
    fun activePairCode(): Int? {
        var index = 1
        while (index + 1 < payload.size) {
            if ((payload[index + 1].toInt() and 0xFF) == 1) return payload[index].toInt() and 0xFF
            index += 2
        }
        return null
    }
}

/** Incremental stream decoder. RFCOMM reads do not preserve protocol frame boundaries. */
class SoundPeatsFrameDecoder {
    private var buffer = ByteArray(0)

    fun append(chunk: ByteArray): List<SoundPeatsFrame> {
        if (chunk.isEmpty()) return emptyList()
        buffer += chunk
        val decoded = mutableListOf<SoundPeatsFrame>()
        while (true) {
            val sof = buffer.indexOfFirst { (it.toInt() and 0xFF) == SOF }
            if (sof < 0) {
                buffer = ByteArray(0)
                break
            }
            if (sof > 0) buffer = buffer.copyOfRange(sof, buffer.size)
            if (buffer.size < HEADER_LENGTH) break
            val payloadLength = buffer[3].toInt() and 0xFF
            val frameLength = HEADER_LENGTH + payloadLength
            if (buffer.size < frameLength) break
            decoded += SoundPeatsFrame(
                version = buffer[1].toInt() and 0xFF,
                flags = buffer[2].toInt() and 0xFF,
                vendorHigh = buffer[4].toInt() and 0xFF,
                vendorLow = buffer[5].toInt() and 0xFF,
                command = SoundPeatsCommand(
                    family = buffer[6].toInt() and 0xFF,
                    opcode = buffer[7].toInt() and 0xFF,
                ),
                payload = buffer.copyOfRange(HEADER_LENGTH, frameLength),
            )
            buffer = buffer.copyOfRange(frameLength, buffer.size)
        }
        return decoded
    }

    companion object {
        private const val SOF = 0xFF
        private const val HEADER_LENGTH = 8
    }
}

object SoundPeatsCodec {
    const val VERSION_REQUEST = 0x04
    const val VENDOR_HIGH = 0x00
    const val VENDOR_LOW = 0x0A

    fun encode(command: SoundPeatsCommand, payload: ByteArray = byteArrayOf()): ByteArray {
        require(payload.size <= 0xFF) { "SoundPEATS payload is limited to 255 bytes" }
        return byteArrayOf(
            0xFF.toByte(),
            VERSION_REQUEST.toByte(),
            0,
            payload.size.toByte(),
            VENDOR_HIGH.toByte(),
            VENDOR_LOW.toByte(),
            command.family.toByte(),
            command.opcode.toByte(),
        ) + payload
    }
}

object SoundPeatsCommands {
    val batteryLeftGet = SoundPeatsCommand(0x03, 0x06)
    val batteryRightGet = SoundPeatsCommand(0x03, 0x07)
    val batteryCaseGet = SoundPeatsCommand(0x03, 0x23)
    val firmwareGet = SoundPeatsCommand(0x03, 0x09)
    val ancModeGet = SoundPeatsCommand(0x03, 0x10)
    val ancModeSet = SoundPeatsCommand(0x03, 0x11)
    val ancLevelGet = SoundPeatsCommand(0x03, 0x24)
    val ancLevelSet = SoundPeatsCommand(0x03, 0x25)
    val transparencyLevelGet = SoundPeatsCommand(0x03, 0x4C)
    val transparencyLevelSet = SoundPeatsCommand(0x03, 0x4D)
    val gameModeGet = SoundPeatsCommand(0x03, 0x0E)
    val gameModeSet = SoundPeatsCommand(0x03, 0x0F)
    val multipointGet = SoundPeatsCommand(0x03, 0x14)
    val multipointSet = SoundPeatsCommand(0x03, 0x15)
}
