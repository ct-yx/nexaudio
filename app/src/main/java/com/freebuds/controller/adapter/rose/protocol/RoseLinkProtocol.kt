package com.freebuds.controller.adapter.rose.protocol

/** One RoseLink RS Common V2 state block. */
data class RoseLinkBlock(
    val key: Int,
    val value: ByteArray,
)

data class RoseLinkFrame(
    val header: Int,
    val sequence: Int,
    val blocks: List<RoseLinkBlock>,
) {
    fun block(key: Int): RoseLinkBlock? = blocks.firstOrNull { it.key == key }
}

/**
 * Independent codec for the public RoseLink RS Common V2 description.
 *
 * Downlink frames are FF SEQ LEN BODY CHECKSUM AA. Uplink state frames are DD SEQ
 * LTV... CHECKSUM AA. No source code from the reference clients is included.
 */
object RoseLinkCodec {
    const val SERVICE_UUID = "0cf12d31-fac3-4553-bd80-d6832e7b3931"
    const val RFCOMM_CHANNEL = 6

    const val KEY_GESTURES = 0x01
    const val KEY_TOUCH_SWITCH = 0x07
    const val KEY_EAR_DETECTION = 0x08
    const val KEY_NOISE_MODE = 0x09
    const val KEY_BATTERY = 0x0C
    const val KEY_FIRMWARE = 0x0D
    const val KEY_GAME_MODE = 0x0E
    const val KEY_EQ_MODE = 0x2A
    const val KEY_ANC_LEVEL = 0x2C
    const val KEY_TRANSPARENCY_LEVEL = 0x2D
    const val KEY_VOICE_LANGUAGE = 0x31
    const val KEY_DUAL_DEVICE = 0x32
    const val KEY_ANC_CYCLE = 0x36
    const val QUERY = 0xFA

    val CORE_QUERY_KEYS = byteArrayOf(
        KEY_FIRMWARE.toByte(),
        KEY_BATTERY.toByte(),
        KEY_NOISE_MODE.toByte(),
        KEY_ANC_LEVEL.toByte(),
        KEY_TRANSPARENCY_LEVEL.toByte(),
        KEY_EQ_MODE.toByte(),
        KEY_GAME_MODE.toByte(),
        KEY_DUAL_DEVICE.toByte(),
        KEY_VOICE_LANGUAGE.toByte(),
        KEY_EAR_DETECTION.toByte(),
    )

    fun query(keys: ByteArray = CORE_QUERY_KEYS, sequence: Int = 1): ByteArray =
        wrap(sequence, byteArrayOf(QUERY.toByte()) + keys)

    fun write(key: Int, value: ByteArray, sequence: Int = 1): ByteArray =
        wrap(sequence, byteArrayOf(key.toByte()) + value)

    fun wrap(sequence: Int, body: ByteArray): ByteArray {
        require(sequence in 0..0xFF)
        require(body.isNotEmpty() && body.size <= 0xFF)
        val frame = byteArrayOf(0xFF.toByte(), sequence.toByte(), body.size.toByte()) + body
        var checksum = 0
        for (byte in frame) checksum = (checksum + (byte.toInt() and 0xFF)) and 0xFF
        return frame + byteArrayOf(checksum.toByte(), 0xAA.toByte())
    }

    fun battery(block: RoseLinkBlock): Triple<Int?, Int?, Int?>? {
        if (block.value.size < 3) return null
        fun level(index: Int): Int? {
            val raw = block.value[index].toInt() and 0xFF
            return if (raw == 0xFF) null else raw and 0x7F
        }
        return Triple(level(0), level(1), level(2))
    }

    fun firmware(block: RoseLinkBlock): String =
        block.value.joinToString(".") { (it.toInt() and 0xFF).toString() }

    fun enabled(block: RoseLinkBlock): Boolean? =
        block.value.firstOrNull()?.toInt()?.and(0xFF)?.let { it != 0 }

    /** RoseLink's ear-detection switch uses inverted wire semantics: 0 means enabled. */
    fun earDetectionEnabled(block: RoseLinkBlock): Boolean? =
        block.value.firstOrNull()?.toInt()?.and(0xFF)?.let { it == 0 }

    fun earDetectionCode(enabled: Boolean): Byte = if (enabled) 0 else 1

    fun noiseMode(block: RoseLinkBlock): String? = when (block.value.firstOrNull()?.toInt()?.and(0xFF)) {
        1 -> "cancellation"
        2 -> "normal"
        3 -> "awareness"
        4 -> "wind"
        5 -> "adaptive"
        6 -> "deep"
        7 -> "dynamic"
        else -> null
    }

    fun noiseModeCode(value: String): Int? = when (value.lowercase()) {
        "cancellation", "anc", "noise_cancellation" -> 1
        "normal", "off" -> 2
        "awareness", "transparency", "ambient" -> 3
        "wind", "wind_noise" -> 4
        "adaptive" -> 5
        "deep" -> 6
        "dynamic" -> 7
        else -> value.toIntOrNull()?.takeIf { it in 1..7 }
    }

    fun level(block: RoseLinkBlock): Int? =
        block.value.firstOrNull()?.toInt()?.and(0xFF)?.takeIf { it in 1..5 }

    fun eqName(block: RoseLinkBlock): String? = when (block.value.firstOrNull()?.toInt()?.and(0xFF)) {
        0 -> "hifi"
        1 -> "pop"
        2 -> "rock"
        3 -> "classic"
        4 -> "custom"
        else -> null
    }

    fun eqCode(value: String): Int? = when (value.lowercase()) {
        "hifi", "default" -> 0
        "pop" -> 1
        "rock" -> 2
        "classic" -> 3
        "custom" -> 4
        else -> value.toIntOrNull()?.takeIf { it in 0..4 }
    }

    fun language(block: RoseLinkBlock): String? = when (block.value.firstOrNull()?.toInt()?.and(0xFF)) {
        0 -> "zh"
        1 -> "en"
        else -> null
    }

    fun languageCode(value: String): Int? = when (value.lowercase()) {
        "zh", "zh-cn", "中文" -> 0
        "en", "en-us", "english" -> 1
        else -> value.toIntOrNull()?.takeIf { it in 0..1 }
    }
}

/** Incremental RS Common V2 decoder. */
class RoseLinkFrameDecoder {
    private var buffer = ByteArray(0)

    fun append(chunk: ByteArray): List<RoseLinkFrame> {
        if (chunk.isEmpty()) return emptyList()
        buffer += chunk
        val result = mutableListOf<RoseLinkFrame>()
        while (true) {
            val start = buffer.indexOfFirst {
                val value = it.toInt() and 0xFF
                value == 0xDD || value == 0xFF
            }
            if (start < 0) {
                buffer = ByteArray(0)
                break
            }
            if (start > 0) buffer = buffer.copyOfRange(start, buffer.size)
            val decoded = decodeOne(buffer) ?: break
            val (frame, consumed) = decoded
            result += frame
            buffer = buffer.copyOfRange(consumed, buffer.size)
        }
        return result
    }

    private fun decodeOne(data: ByteArray): Pair<RoseLinkFrame, Int>? {
        if (data.size < 4) return null
        val header = data[0].toInt() and 0xFF
        val sequence = data[1].toInt() and 0xFF
        if (header == 0xFF) {
            val bodyLength = data[2].toInt() and 0xFF
            val total = bodyLength + 5
            if (data.size < total) return null
            if ((data[total - 1].toInt() and 0xFF) != 0xAA) return invalid(data)
            val checksum = sumBytes(data, 0, total - 2)
            if (checksum != (data[total - 2].toInt() and 0xFF)) return invalid(data)
            return RoseLinkFrame(header, sequence, emptyList()) to total
        }

        // Empty DD acknowledgement/status frame: DD SEQ CHECKSUM AA.
        if ((data[3].toInt() and 0xFF) == 0xAA &&
            checksum(data, 0, 2) == (data[2].toInt() and 0xFF)
        ) {
            return RoseLinkFrame(header, sequence, emptyList()) to 4
        }

        val blocks = ArrayList<RoseLinkBlock>()
        var position = 2
        while (position + 2 < data.size) {
            val length = data[position].toInt() and 0xFF
            val key = data[position + 1].toInt() and 0xFF
            if (length == 0) return invalid(data)
            val valueLength = when (key) {
                // The public Ceramics protocol documents these two malformed length fields.
                0x34 -> if (length == 2) 12 else length - 1
                0x35 -> if (length == 2) 7 else length - 1
                else -> length - 1
            }
            val valueStart = position + 2
            val valueEnd = valueStart + valueLength
            if (valueEnd + 2 > data.size) return null
            blocks += RoseLinkBlock(key, data.copyOfRange(valueStart, valueEnd))
            val checksumPosition = valueEnd
            if ((data[checksumPosition + 1].toInt() and 0xFF) == 0xAA &&
                checksum(data, 0, checksumPosition) == (data[checksumPosition].toInt() and 0xFF)
            ) {
                return RoseLinkFrame(header, sequence, blocks) to (checksumPosition + 2)
            }
            position = valueEnd
        }
        return null
    }

    private fun invalid(data: ByteArray): Pair<RoseLinkFrame, Int>? {
        buffer = if (data.size > 1) data.copyOfRange(1, data.size) else ByteArray(0)
        return null
    }

    private fun checksum(data: ByteArray, start: Int, endExclusive: Int): Int =
        sumBytes(data, start, endExclusive)

    private fun sumBytes(data: ByteArray, start: Int, endExclusive: Int): Int {
        var total = 0
        for (index in start until endExclusive) total = (total + (data[index].toInt() and 0xFF)) and 0xFF
        return total
    }
}
