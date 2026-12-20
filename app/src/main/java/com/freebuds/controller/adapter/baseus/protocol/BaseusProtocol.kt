package com.freebuds.controller.adapter.baseus.protocol

/** One Baseus BP1 control frame. The protocol uses AA replies and BA commands. */
data class BaseusFrame(
    val header: Int,
    val opcode: Int,
    val payload: ByteArray,
) {
    fun value(index: Int = 0): Int? = payload.getOrNull(index)?.toInt()?.and(0xFF)
}

/**
 * Baseus Bass BP1 Pro SPP protocol facts from the MIT bp1pro-linux reference.
 *
 * The control channel has no length or checksum field. The decoder therefore only consumes
 * documented fixed-size frames; unknown frames are left buffered instead of being guessed.
 */
object BaseusCodec {
    const val RFCOMM_CHANNEL = 1
    const val SPP_SERVICE_UUID = "00001101-0000-1000-8000-00805F9B34FB"

    const val TX = 0xBA
    const val RX = 0xAA

    const val ANC_QUERY = 0x33
    const val ANC_SET = 0x34
    const val LOW_LATENCY_QUERY = 0x23
    const val LOW_LATENCY_SET = 0x24
    const val AUTO_PAUSE_QUERY = 0x25
    const val AUTO_PAUSE_SET = 0x26
    const val BATTERY_PUSH = 0x02
    const val CASE_BATTERY_PUSH = 0x27
    const val WEARING_PUSH = 0x35

    fun command(opcode: Int, vararg payload: Int): ByteArray {
        require(opcode in 0..0xFF)
        return byteArrayOf(TX.toByte(), opcode.toByte()) +
            payload.map { value ->
                require(value in 0..0xFF)
                value.toByte()
            }.toByteArray()
    }

    fun ancQuery(): ByteArray = command(ANC_QUERY)
    fun ancSet(mode: Int, level: Int): ByteArray = command(ANC_SET, mode, level)
    fun lowLatencyQuery(): ByteArray = command(LOW_LATENCY_QUERY)
    fun lowLatencySet(enabled: Boolean): ByteArray = command(LOW_LATENCY_SET, if (enabled) 1 else 0)
    fun autoPauseQuery(): ByteArray = command(AUTO_PAUSE_QUERY)
    fun autoPauseSet(enabled: Boolean): ByteArray = command(AUTO_PAUSE_SET, if (enabled) 1 else 0)
}

/** Incremental decoder for the documented fixed-size BP1 frames. */
class BaseusFrameDecoder {
    private var buffer = ByteArray(0)

    fun append(chunk: ByteArray): List<BaseusFrame> {
        if (chunk.isEmpty()) return emptyList()
        buffer += chunk
        val result = mutableListOf<BaseusFrame>()
        while (true) {
            val start = buffer.indexOfFirst {
                val value = it.toInt() and 0xFF
                value == BaseusCodec.RX || value == BaseusCodec.TX
            }
            if (start < 0) {
                buffer = ByteArray(0)
                break
            }
            if (start > 0) buffer = buffer.copyOfRange(start, buffer.size)
            if (buffer.size < 2) break
            val header = buffer[0].toInt() and 0xFF
            val opcode = buffer[1].toInt() and 0xFF
            val length = frameLength(header, opcode) ?: break
            if (buffer.size < length) break
            result += BaseusFrame(
                header = header,
                opcode = opcode,
                payload = buffer.copyOfRange(2, length),
            )
            buffer = buffer.copyOfRange(length, buffer.size)
        }
        return result
    }

    private fun frameLength(header: Int, opcode: Int): Int? = when (header to opcode) {
        BaseusCodec.RX to BaseusCodec.BATTERY_PUSH -> 6 // AA 02 L 00 R 01
        BaseusCodec.RX to BaseusCodec.CASE_BATTERY_PUSH -> 4 // AA 27 case 00
        BaseusCodec.RX to BaseusCodec.WEARING_PUSH -> 3 // AA 35 01/00
        BaseusCodec.RX to BaseusCodec.ANC_QUERY -> 4 // AA 33 mode level
        BaseusCodec.RX to BaseusCodec.LOW_LATENCY_QUERY -> 3
        BaseusCodec.RX to BaseusCodec.LOW_LATENCY_SET -> 3
        BaseusCodec.RX to BaseusCodec.AUTO_PAUSE_QUERY -> 3
        BaseusCodec.RX to BaseusCodec.AUTO_PAUSE_SET -> 3
        BaseusCodec.RX to 0x30 -> 3 // EQ acknowledgement
        BaseusCodec.RX to BaseusCodec.ANC_SET -> 3
        else -> null
    }
}

