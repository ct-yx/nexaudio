package com.freebuds.controller.adapter.baseus

import com.freebuds.controller.adapter.baseus.protocol.BaseusCodec
import com.freebuds.controller.adapter.baseus.protocol.BaseusFrameDecoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaseusProtocolTest {
    @Test
    fun encodesDocumentedQueriesAndSets() {
        assertArrayEquals(byteArrayOf(0xBA.toByte(), 0x33), BaseusCodec.ancQuery())
        assertArrayEquals(byteArrayOf(0xBA.toByte(), 0x34, 1, 0x65), BaseusCodec.ancSet(1, 0x65))
        assertArrayEquals(byteArrayOf(0xBA.toByte(), 0x24, 1), BaseusCodec.lowLatencySet(true))
    }

    @Test
    fun decoderKeepsPartialAndMultipleFrames() {
        val decoder = BaseusFrameDecoder()
        val battery = byteArrayOf(0xAA.toByte(), 0x02, 80, 0, 81, 1)
        val anc = byteArrayOf(0xAA.toByte(), 0x33, 1, 0x65)
        assertTrue(decoder.append(battery.copyOfRange(0, 3)).isEmpty())
        val frames = decoder.append(battery.copyOfRange(3, battery.size) + anc)
        assertEquals(listOf(BaseusCodec.BATTERY_PUSH, BaseusCodec.ANC_QUERY), frames.map { it.opcode })
        assertEquals(80, frames[0].value(0))
        assertEquals(81, frames[0].value(2))
        assertEquals(0x65, frames[1].value(1))
    }

    @Test
    fun adapterOnlyMatchesVerifiedBp1ProNames() {
        assertTrue(BaseusBp1ProAdapter.profileFor("Baseus Bass BP1 Pro"))
        assertTrue(BaseusBp1ProAdapter.profileFor("BP1 Pro"))
        assertTrue(!BaseusBp1ProAdapter.profileFor("Baseus BP1 Ultra"))
        assertTrue(!BaseusBp1ProAdapter.profileFor("HUAWEI FreeBuds 6i"))
    }
}

