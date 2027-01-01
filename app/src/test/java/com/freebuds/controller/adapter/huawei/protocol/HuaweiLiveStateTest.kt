package com.freebuds.controller.adapter.huawei.protocol

import com.freebuds.controller.bluetooth.batteryLevel
import com.freebuds.controller.bluetooth.combinedWearing
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HuaweiLiveStateTest {
    @Test
    fun singleEarCountsAsWornAndAnUnreportedEarIsUnknown() {
        assertEquals(true, combinedWearing(true, false))
        assertEquals(true, combinedWearing(null, true))
        assertEquals(false, combinedWearing(false, false))
        assertNull(combinedWearing(false, null))
    }

    @Test
    fun partialBatteryUpdatesPreserveSlotsAndExplicitUnknownClearsOneSlot() = runBlocking {
        val store = HuaweiPropertyStore()
        store.put("battery", null, "left=80\nright=76\ncase=53")
        store.put("battery", null, "global=79", extendGroup = true)
        assertEquals("80", store.get("battery", "left"))
        assertEquals("53", store.get("battery", "case"))

        val unknown = batteryLevel(0, zeroIsUnknown = true)
        store.put("battery", null, "right=$unknown", extendGroup = true)
        assertNull(store.get("battery", "right")?.toIntOrNull())
        assertEquals("79", store.get("battery", "global"))
        assertEquals("0", batteryLevel(0, zeroIsUnknown = false))
    }
}
