package com.freebuds.controller.adapter.edifier.protocol

/**
 * Edifier's AA/BB/CC RFCOMM frame format.
 *
 * The implementation is deliberately independent of EdifierCtrl source code. It keeps only the
 * public frame facts and the fixed protocol vectors needed by the adapter.
 */
data class EdifierFrame(
    val head: Int,
    val body: ByteArray,
) {
    val command: Int get() = body.firstOrNull()?.toInt()?.and(0xFF) ?: -1
    val isResponse: Boolean get() = head == EdifierCodec.RX_RESPONSE
    val isAck: Boolean get() = head == EdifierCodec.RX_ACK

    fun value(index: Int = 1): Int? = body.getOrNull(index)?.toInt()?.and(0xFF)
}

class EdifierFrameDecoder {
    private var buffer = ByteArray(0)

    fun append(chunk: ByteArray): List<EdifierFrame> {
        if (chunk.isEmpty()) return emptyList()
        buffer += chunk
        val decoded = mutableListOf<EdifierFrame>()
        while (true) {
            val start = buffer.indexOfFirst {
                val value = it.toInt() and 0xFF
                value == TX_HEAD || value == RX_RESPONSE || value == RX_ACK
            }
            if (start < 0) {
                buffer = ByteArray(0)
                break
            }
            if (start > 0) buffer = buffer.copyOfRange(start, buffer.size)
            if (buffer.size < 2) break
            val bodyLength = buffer[1].toInt() and 0xFF
            val frameLength = bodyLength + FRAME_OVERHEAD
            if (buffer.size < frameLength) break
            val frame = buffer.copyOfRange(0, frameLength)
            buffer = buffer.copyOfRange(frameLength, buffer.size)
            if (!EdifierCodec.verifyChecksum(frame)) continue
            decoded += EdifierFrame(
                head = frame[0].toInt() and 0xFF,
                body = frame.copyOfRange(2, 2 + bodyLength),
            )
        }
        return decoded
    }

    companion object {
        private const val FRAME_OVERHEAD = 4
        private const val TX_HEAD = 0xAA
        private const val RX_RESPONSE = 0xBB
        private const val RX_ACK = 0xCC
    }
}

object EdifierCodec {
    const val RFCOMM_SERVICE_UUID = "edf00000-edfe-dfed-fedf-edfedfedfedf"
    const val TX_HEAD = 0xAA
    const val RX_RESPONSE = 0xBB
    const val RX_ACK = 0xCC
    private const val CHECKSUM_INIT = 8217

    fun encode(body: ByteArray): ByteArray {
        require(body.size <= 0xFF) { "Edifier payload is limited to 255 bytes" }
        val frame = ByteArray(body.size + 4)
        frame[0] = TX_HEAD.toByte()
        frame[1] = body.size.toByte()
        body.copyInto(frame, destinationOffset = 2)
        val checksum = checksum(frame, frame.size - 2)
        frame[frame.size - 2] = (checksum ushr 8).toByte()
        frame[frame.size - 1] = checksum.toByte()
        return frame
    }

    fun verifyChecksum(frame: ByteArray): Boolean {
        if (frame.size < 4) return false
        val expected = checksum(frame, frame.size - 2)
        val actual = ((frame[frame.size - 2].toInt() and 0xFF) shl 8) or
            (frame[frame.size - 1].toInt() and 0xFF)
        return expected == actual
    }

    private fun checksum(frame: ByteArray, length: Int): Int {
        var value = CHECKSUM_INIT
        repeat(length) { index -> value = (value + (frame[index].toInt() and 0xFF)) and 0xFFFF }
        return value
    }
}

object EdifierCommands {
    val batteryGet = byteArrayOf(0xD0.toByte())
    val firmwareGet = byteArrayOf(0xC6.toByte())
    val noiseGet = byteArrayOf(0xCC.toByte())
    val gameModeGet = byteArrayOf(0x08)
    val soundEffectGet = byteArrayOf(0xD5.toByte())
    val controlSettingsGet = byteArrayOf(0xF0.toByte(), 0x0A)

    fun noiseSet(mode: Int): ByteArray = byteArrayOf(0xC1.toByte(), mode.toByte())
    fun gameModeSet(enabled: Boolean): ByteArray = byteArrayOf(0x09.toByte(), if (enabled) 1 else 0)
    fun soundEffectSet(effect: Int): ByteArray = byteArrayOf(0xC4.toByte(), effect.toByte())
}

internal fun ByteArray.matchesBody(command: ByteArray): Boolean =
    size >= command.size && command.indices.all { this[it] == command[it] }

