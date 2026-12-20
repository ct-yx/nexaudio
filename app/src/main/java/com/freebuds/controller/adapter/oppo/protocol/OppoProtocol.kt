package com.freebuds.controller.adapter.oppo.protocol

/** One message inside the OPPO/OnePlus/realme RFCOMM stream. */
data class OppoMessage(
    val command: Int,
    val sequence: Int,
    val payload: ByteArray,
) {
    fun responseCommand(): Int = command or 0x8000
}

/**
 * Conservative codec for the documented OPPO/OnePlus/realme wire format.
 *
 * The implementation uses only the public QuickBuds protocol description; no QuickBuds source
 * is copied. The adapter keeps model selection and capability filtering outside this codec.
 */
object OppoCodec {
    const val SERVICE_UUID = "0000079A-D102-11E1-9B23-00025B00A5A5"
    const val BUDS_4_RFCOMM_CHANNEL = 15
    const val HANDSHAKE = 0x0100
    const val BATTERY = 0x0106
    const val WEARING = 0x0109
    const val ANC = 0x010C
    const val FEATURES = 0x010D
    const val FEATURE_SET = 0x0403
    const val ANC_SET = 0x0404
    const val PUSH = 0x0204

    fun encode(message: OppoMessage): ByteArray {
        require(message.command in 0..0xFFFF)
        require(message.sequence in 0..0xFF)
        require(message.payload.size <= 0xFFFF)
        val data = byteArrayOf(
            (message.command and 0xFF).toByte(),
            (message.command ushr 8).toByte(),
            message.sequence.toByte(),
            (message.payload.size and 0xFF).toByte(),
            (message.payload.size ushr 8).toByte(),
        ) + message.payload
        val length = data.size + 2 // slice and reserved byte
        return byteArrayOf(0xAA.toByte()) + leb128(length) + byteArrayOf(0, 0) + data
    }

    fun handshake(sequence: Int = 1): OppoMessage = OppoMessage(HANDSHAKE, sequence, byteArrayOf())
    fun battery(): OppoMessage = OppoMessage(BATTERY, 0xF0, byteArrayOf())
    fun wearing(): OppoMessage = OppoMessage(WEARING, 0xF2, byteArrayOf())
    fun ancRead(sequence: Int): OppoMessage = OppoMessage(ANC, sequence, byteArrayOf(1, 1))
    fun features(ids: ByteArray, sequence: Int): OppoMessage =
        OppoMessage(FEATURES, sequence, byteArrayOf(ids.size.toByte()) + ids)

    fun ancSet(mask: Int, sequence: Int): OppoMessage =
        OppoMessage(ANC_SET, sequence, byteArrayOf(1, 1, mask.toByte()))

    fun featureSet(id: Int, enabled: Boolean, sequence: Int): OppoMessage =
        OppoMessage(FEATURE_SET, sequence, byteArrayOf(id.toByte(), if (enabled) 1 else 0))

    private fun leb128(value: Int): ByteArray {
        var remaining = value
        val out = ArrayList<Byte>(3)
        do {
            val low = remaining and 0x7F
            remaining = remaining ushr 7
            out += (low or (if (remaining != 0) 0x80 else 0)).toByte()
        } while (remaining != 0)
        return out.toByteArray()
    }
}

/** Incremental decoder for RFCOMM reads, including the documented sliced messages. */
class OppoFrameDecoder {
    private var buffer = ByteArray(0)
    private var sliced = ByteArray(0)

    fun append(chunk: ByteArray): List<OppoMessage> {
        if (chunk.isEmpty()) return emptyList()
        buffer += chunk
        val result = mutableListOf<OppoMessage>()
        while (true) {
            val start = buffer.indexOfFirst { it.toInt() and 0xFF == 0xAA }
            if (start < 0) {
                buffer = ByteArray(0)
                break
            }
            if (start > 0) buffer = buffer.copyOfRange(start, buffer.size)
            val lengthInfo = readLength(buffer) ?: break
            val (length, lengthBytes) = lengthInfo
            if (length !in 2..4096) {
                buffer = buffer.copyOfRange(1, buffer.size)
                continue
            }
            val end = 1 + lengthBytes + length
            if (buffer.size < end) break
            val body = buffer.copyOfRange(1 + lengthBytes, end)
            buffer = buffer.copyOfRange(end, buffer.size)
            parseBody(body)?.let { result += it }
        }
        return result
    }

    private fun parseBody(body: ByteArray): OppoMessage? {
        if (body.size < 2) return null
        return when (body[0].toInt() and 0xFF) {
            0, 8 -> parseMessage(body.copyOfRange(2, body.size))
            1 -> {
                if (body.size < 3) return null
                sliced = body.copyOfRange(3, body.size)
                null
            }
            2, 3 -> {
                if (body.size < 3 || sliced.isEmpty()) return null
                sliced += body.copyOfRange(3, body.size)
                if ((body[0].toInt() and 0xFF) == 3) {
                    val joined = sliced
                    sliced = ByteArray(0)
                    parseMessage(joined)
                } else null
            }
            else -> null
        }
    }

    private fun parseMessage(data: ByteArray): OppoMessage? {
        if (data.size < 5) return null
        val payloadLength = (data[3].toInt() and 0xFF) or ((data[4].toInt() and 0xFF) shl 8)
        val available = (data.size - 5).coerceAtMost(payloadLength)
        return OppoMessage(
            command = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8),
            sequence = data[2].toInt() and 0xFF,
            payload = data.copyOfRange(5, 5 + available),
        )
    }

    private fun readLength(data: ByteArray): Pair<Int, Int>? {
        var value = 0
        for (index in 1 until data.size.coerceAtMost(4)) {
            val byte = data[index].toInt() and 0xFF
            value = value or ((byte and 0x7F) shl (7 * (index - 1)))
            if (byte and 0x80 == 0) return value to index
        }
        return null
    }
}

data class OppoBatterySnapshot(
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null,
)

fun OppoMessage.batterySnapshot(): OppoBatterySnapshot? {
    val data = when {
        command == (OppoCodec.BATTERY or 0x8000) -> payload.dropStatus()
        command == OppoCodec.PUSH && payload.firstOrNull()?.toInt()?.and(0xFF) == 0x01 ->
            payload.copyOfRange(1, payload.size)
        else -> return null
    }
    val pairs = pairs(data) ?: return null
    var left: Int? = null
    var right: Int? = null
    var caseLevel: Int? = null
    pairs.forEach { (part, raw) ->
        val level = raw and 0x7F
        when (part) {
            1 -> left = level
            2 -> right = level
            3 -> caseLevel = level
        }
    }
    return OppoBatterySnapshot(left, right, caseLevel)
}

fun OppoMessage.wearingInEar(): Boolean? {
    val data = when {
        command == (OppoCodec.WEARING or 0x8000) -> payload.dropStatus()
        command == OppoCodec.PUSH && payload.firstOrNull()?.toInt()?.and(0xFF) == 0x02 ->
            payload.copyOfRange(1, payload.size)
        else -> return null
    }
    val pairs = pairs(data) ?: return null
    return pairs.any { (part, state) -> part in 1..2 && (state and 0x07) == 2 }
}

fun OppoMessage.ancModeMask(): Int? {
    val data = when {
        command == (OppoCodec.ANC or 0x8000) -> payload.dropStatus()
        command == OppoCodec.PUSH && payload.firstOrNull()?.toInt()?.and(0xFF) == 0x03 ->
            payload.copyOfRange(1, payload.size)
        else -> return null
    }
    return if (
        data.size >= 3 &&
        (data[0].toInt() and 0xFF) == 1 &&
        (data[1].toInt() and 0xFF) == 1
    ) {
        data[2].toInt() and 0xFF
    } else {
        null
    }
}

fun OppoMessage.featureValues(): Map<Int, Int> {
    val data = when {
        command == (OppoCodec.FEATURES or 0x8000) -> payload.dropStatus()
        command == OppoCodec.PUSH && payload.firstOrNull()?.toInt()?.and(0xFF) == 0x05 ->
            payload.copyOfRange(1, payload.size)
        else -> return emptyMap()
    }
    val entries = if (command == OppoCodec.PUSH) data.pairsOfTwo() else {
        val count = data.firstOrNull()?.toInt()?.and(0xFF) ?: return emptyMap()
        data.copyOfRange(1, data.size).pairsOfTwo().take(count)
    }
    return entries.mapNotNull { pair ->
        if (pair.size == 2) ((pair[0].toInt() and 0xFF) to (pair[1].toInt() and 0xFF)) else null
    }.toMap()
}

private fun pairs(data: ByteArray): List<Pair<Int, Int>>? {
    val count = data.firstOrNull()?.toInt()?.and(0xFF) ?: return null
    val bytes = data.copyOfRange(1, data.size)
    if (bytes.size < count * 2) return null
    return bytes.pairsOfTwo().take(count).mapNotNull { pair ->
        if (pair.size == 2) ((pair[0].toInt() and 0xFF) to (pair[1].toInt() and 0xFF)) else null
    }
}

private fun ByteArray.dropStatus(): ByteArray = if (firstOrNull()?.toInt()?.and(0xFF) == 0) copyOfRange(1, size) else this

private fun ByteArray.pairsOfTwo(): List<ByteArray> {
    val bytes = this
    val byteCount = bytes.size
    return buildList {
    var offset = 0
    while (offset < byteCount) {
        add(bytes.copyOfRange(offset, (offset + 2).coerceAtMost(byteCount)))
        offset += 2
    }
    }
}
