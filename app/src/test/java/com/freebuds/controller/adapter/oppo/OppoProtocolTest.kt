package com.freebuds.controller.adapter.oppo

import com.freebuds.controller.adapter.oppo.protocol.OppoCodec
import com.freebuds.controller.adapter.oppo.protocol.OppoFrameDecoder
import com.freebuds.controller.adapter.oppo.protocol.OppoMessage
import com.freebuds.controller.adapter.oppo.protocol.ancModeMask
import com.freebuds.controller.adapter.oppo.protocol.batterySnapshot
import com.freebuds.controller.adapter.oppo.protocol.featureValues
import com.freebuds.controller.adapter.oppo.protocol.wearingInEar
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OppoProtocolTest {
    @Test
    fun encodesDocumentedHandshakeFrame() {
        assertArrayEquals(
            byteArrayOf(0xAA.toByte(), 7, 0, 0, 0, 1, 1, 0, 0),
            OppoCodec.encode(OppoCodec.handshake()),
        )
    }

    @Test
    fun decoderKeepsPartialAndMultipleFrames() {
        val first = OppoCodec.encode(OppoCodec.battery())
        val second = OppoCodec.encode(OppoCodec.ancRead(2))
        val decoder = OppoFrameDecoder()
        assertTrue(decoder.append(first.copyOfRange(0, 3)).isEmpty())
        val decoded = decoder.append(first.copyOfRange(3, first.size) + second)
        assertEquals(listOf(OppoCodec.BATTERY, OppoCodec.ANC), decoded.map { it.command })
    }

    @Test
    fun parsesBatteryAncAndFeatureReplies() {
        val battery = OppoMessage(0x8106, 0xF0, byteArrayOf(0, 3, 1, 80, 2, 81, 3, 70))
        assertEquals(80, battery.batterySnapshot()?.left)
        assertEquals(70, battery.batterySnapshot()?.case)
        val anc = OppoMessage(0x810C, 1, byteArrayOf(0, 1, 1, 8))
        assertEquals(8, anc.ancModeMask())
        val features = OppoMessage(0x810D, 1, byteArrayOf(0, 1, 6, 1))
        assertEquals(1, features.featureValues()[6])
    }

    @Test
    fun parsesDocumentedPushPayloads() {
        val battery = OppoMessage(0x0204, 0xFF, byteArrayOf(0x01, 3, 1, 80, 2, 81, 3, 70))
        assertEquals(80, battery.batterySnapshot()?.left)
        val wear = OppoMessage(0x0204, 0xFF, byteArrayOf(0x02, 2, 1, 2, 2, 1))
        assertEquals(true, wear.wearingInEar())
        val feature = OppoMessage(0x0204, 0xFF, byteArrayOf(0x05, 0x06, 1))
        assertEquals(1, feature.featureValues()[6])
    }

    @Test
    fun adapterOnlyMatchesDocumentedOnePlusProfile() {
        assertEquals(OppoAdapter.Profile.ONEPLUS_BUDS_4, OppoAdapter.profileFor("OnePlus Buds 4"))
        assertEquals(null, OppoAdapter.profileFor("OPPO Enco X4"))
        assertEquals(null, OppoAdapter.profileFor("HUAWEI FreeBuds 6i"))
    }
}
