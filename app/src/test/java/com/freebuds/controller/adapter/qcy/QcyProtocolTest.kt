package com.freebuds.controller.adapter.qcy

import com.freebuds.controller.adapter.qcy.protocol.QcyAncMode
import com.freebuds.controller.adapter.qcy.protocol.QcyCodec
import com.freebuds.controller.adapter.qcy.protocol.QcyCommands
import com.freebuds.controller.adapter.qcy.protocol.QcyFrameDecoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QcyProtocolTest {
    @Test
    fun encodesAndParsesCommandFrame() {
        val packet = QcyCodec.encode(QcyCommands.LOW_LATENCY, byteArrayOf(1))
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 3, 0x09, 1, 1), packet)
        val frame = QcyCodec.parse(packet).single()
        assertEquals(QcyCommands.LOW_LATENCY, frame.opcode)
        assertArrayEquals(byteArrayOf(1), frame.params)
    }

    @Test
    fun requestUsesRequestDataOpcode() {
        val packet = QcyCodec.batteryRequest()
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 3, 0xFE.toByte(), 1, QcyCommands.BATTERY.toByte()), packet)
    }

    @Test
    fun decoderKeepsPartialPacketAndReadsMultipleFrames() {
        val first = QcyCodec.encode(QcyCommands.BATTERY, byteArrayOf(80, 81, 70))
        val second = QcyCodec.encode(QcyCommands.LOW_LATENCY, byteArrayOf(1))
        val decoder = QcyFrameDecoder()
        assertTrue(decoder.append(first.copyOfRange(0, 3)).isEmpty())
        val frames = decoder.append(first.copyOfRange(3, first.size) + second)
        assertEquals(listOf(QcyCommands.BATTERY, QcyCommands.LOW_LATENCY), frames.map { it.opcode })
        assertArrayEquals(byteArrayOf(80, 81, 70), frames[0].params)
    }

    @Test
    fun melobudsAncFrameKeepsModeAndLevelSeparate() {
        val packet = QcyCodec.ancSet(QcyAncMode.TRANSPARENCY, 5)
        val frame = QcyCodec.parse(packet).single()
        assertEquals(QcyCommands.ANC_SETTING, frame.opcode)
        assertArrayEquals(byteArrayOf(3, 2, 5), frame.params)
        assertEquals(QcyAncMode.TRANSPARENCY, QcyAncMode.decode(3, 2, 5))
    }

    @Test
    fun adapterOnlyMatchesQcyNames() {
        assertEquals(QcyAdapter.Profile.MELOBUDS_PRO, QcyAdapter.profileFor("QCY MeloBuds Pro"))
        assertEquals(QcyAdapter.Profile.MELOBUDS_PRO, QcyAdapter.profileFor("HT08"))
        assertEquals(QcyAdapter.Profile.GENERIC, QcyAdapter.profileFor("QCY H3"))
        assertEquals(null, QcyAdapter.profileFor("HUAWEI FreeBuds 6i"))
    }
}
