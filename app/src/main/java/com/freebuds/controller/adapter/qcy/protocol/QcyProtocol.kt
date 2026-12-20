package com.freebuds.controller.adapter.qcy.protocol

/** One command block inside a QCY 0xFF packet. */
data class QcyFrame(
    val opcode: Int,
    val params: ByteArray,
)

/**
 * QCY standard BLE command codec.
 *
 * The 0xFF framing and command ids are taken from the MIT-licensed OpenQCY reimplementation and
 * the public Quicky protocol description. No Quicky source code is copied here.
 */
object QcyCodec {
    const val COMPANY_ID = 0x521C
    const val SERVICE_UUID = "0000a001-0000-1000-8000-00805f9b34fb"
    const val COMMAND_UUID = "00001001-0000-1000-8000-00805f9b34fb"
    const val NOTIFY_UUID = "00001002-0000-1000-8000-00805f9b34fb"

    fun encode(opcode: Int, params: ByteArray = byteArrayOf()): ByteArray {
        require(opcode in 0..0xFF)
        require(params.size <= 0xFF - 2)
        return byteArrayOf(0xFF.toByte(), (params.size + 2).toByte(), opcode.toByte(), params.size.toByte()) + params
    }

    fun request(opcode: Int): ByteArray = encode(0xFE, byteArrayOf(opcode.toByte()))

    fun toggle(opcode: Int, enabled: Boolean): ByteArray = encode(opcode, byteArrayOf((if (enabled) 1 else 2).toByte()))

    fun batteryRequest(): ByteArray = request(QcyCommands.BATTERY)
    fun firmwareRequest(): ByteArray = request(QcyCommands.FIRMWARE)
    fun lowLatencyRequest(): ByteArray = request(QcyCommands.LOW_LATENCY)
    fun inEarRequest(): ByteArray = request(QcyCommands.IN_EAR)
    fun dualConnectRequest(): ByteArray = request(QcyCommands.DUAL_CONNECT)
    fun ancRequest(): ByteArray = request(QcyCommands.ANC_SETTING)

    fun lowLatencySet(enabled: Boolean): ByteArray = toggle(QcyCommands.LOW_LATENCY, enabled)
    fun inEarSet(enabled: Boolean): ByteArray = toggle(QcyCommands.IN_EAR, enabled)
    fun dualConnectSet(enabled: Boolean): ByteArray = toggle(QcyCommands.DUAL_CONNECT, enabled)

    /** MeloBuds Pro/HT08 packed ANC scene: [mode, scene, level]. */
    fun ancSet(mode: QcyAncMode, level: Int = mode.defaultLevel): ByteArray {
        val values = mode.valuesAt(level.coerceIn(0, mode.levelCount - 1))
        return encode(QcyCommands.ANC_SETTING, values)
    }

    fun parse(packet: ByteArray): List<QcyFrame> {
        if (packet.size < 4 || packet[0].toInt() and 0xFF != 0xFF) return emptyList()
        val bodyLength = packet[1].toInt() and 0xFF
        if (bodyLength + 2 > packet.size) return emptyList()
        val frames = mutableListOf<QcyFrame>()
        var offset = 2
        val end = bodyLength + 2
        while (offset + 2 <= end) {
            val opcode = packet[offset].toInt() and 0xFF
            val length = packet[offset + 1].toInt() and 0xFF
            offset += 2
            if (offset + length > end) return emptyList()
            frames += QcyFrame(opcode, packet.copyOfRange(offset, offset + length))
            offset += length
        }
        return if (offset == end) frames else emptyList()
    }
}

/** Packed scene model used by the QCY MeloBuds Pro protocol. */
enum class QcyAncMode(
    val wireMode: Int,
    val wireScene: Int,
    val levelCount: Int,
    val defaultLevel: Int,
    val label: String,
) {
    OFF(2, 0, 1, 0, "normal"),
    ANC(1, 1, 3, 2, "cancellation"),
    OUTDOOR(1, 2, 3, 2, "outdoor"),
    NOISY(1, 3, 3, 2, "noisy"),
    WIND(1, 4, 1, 0, "wind"),
    ADAPTIVE(1, 5, 1, 0, "adaptive"),
    TRANSPARENCY(3, 2, 7, 4, "awareness");

    fun valuesAt(level: Int): ByteArray = byteArrayOf(wireMode.toByte(), wireScene.toByte(), level.toByte())

    companion object {
        fun decode(mode: Int, scene: Int, level: Int): QcyAncMode? = values().firstOrNull {
            it.wireMode == mode && it.wireScene == scene && level in 0 until it.levelCount
        }
    }
}

object QcyCommands {
    const val IN_EAR = 0x06
    const val LOW_LATENCY = 0x09
    const val DUAL_CONNECT = 0x24
    const val ANC_MODE = 0x0C
    const val ANC_SETTING = 0x17
    const val BATTERY = 0x2F
    const val FIRMWARE = 0x30
}

/** Handles BLE notification chunks that can contain a partial or several QCY packets. */
class QcyFrameDecoder {
    private var pending = ByteArray(0)

    fun append(chunk: ByteArray): List<QcyFrame> {
        pending += chunk
        val result = mutableListOf<QcyFrame>()
        while (pending.isNotEmpty()) {
            val start = pending.indexOfFirst { it.toInt() and 0xFF == 0xFF }
            if (start < 0) {
                pending = ByteArray(0)
                break
            }
            if (start > 0) pending = pending.copyOfRange(start, pending.size)
            if (pending.size < 2) break
            val length = pending[1].toInt() and 0xFF
            val packetSize = length + 2
            if (pending.size < packetSize) break
            result += QcyCodec.parse(pending.copyOfRange(0, packetSize))
            pending = pending.copyOfRange(packetSize, pending.size)
        }
        return result
    }
}
