package com.freebuds.controller.adapter.oppo

import android.bluetooth.BluetoothDevice
import com.freebuds.controller.adapter.oppo.protocol.OppoCodec
import com.freebuds.controller.bluetooth.SppDriver
import com.freebuds.controller.core.adapter.EarbudAdapter
import com.freebuds.controller.core.capability.EarbudCapability
import com.freebuds.controller.core.session.EarbudSession
import com.freebuds.controller.core.state.EarbudState
import com.freebuds.controller.core.transport.EndpointSource
import com.freebuds.controller.core.transport.RfcommTransportConfig
import com.freebuds.controller.core.transport.RfcommTransportConfigProvider
import com.freebuds.controller.data.DeviceProps
import java.util.UUID

/**
 * Experimental OnePlus Buds 4 adapter. The profile is intentionally name-specific.
 *
 * QuickBuds documents the OnePlus Buds 4 product id, RFCOMM service and mode masks, but this
 * repository still needs an Android owner to complete connection and read-back validation.
 */
object OppoAdapter : EarbudAdapter, RfcommTransportConfigProvider {
    enum class Profile(
        val displayName: String,
        val ancMasks: Map<String, Int>,
    ) {
        ONEPLUS_BUDS_4(
            displayName = "OnePlus Buds 4",
            ancMasks = mapOf("normal" to 0x01, "cancellation" to 0x08, "awareness" to 0x02),
        ),
    }

    override val id: String = "oppo_rfcomm"
    override val displayName: String = "OPPO / OnePlus / realme (experimental)"

    override fun canHandle(device: BluetoothDevice): Boolean = profileFor(device.name) != null

    override fun createSession(device: BluetoothDevice, connectionAttemptId: String?): EarbudSession? =
        profileFor(device.name)?.let { OppoSession(device, it, connectionAttemptId) }

    override fun capabilities(deviceName: String): Set<EarbudCapability> =
        if (profileFor(deviceName) == null) emptySet() else setOf(
            EarbudCapability.DEVICE_INFO,
            EarbudCapability.BATTERY,
            EarbudCapability.ANC,
            EarbudCapability.LOW_LATENCY,
            EarbudCapability.WEAR_DETECTION,
        )

    override fun registerHandlers(
        driver: SppDriver,
        deviceName: String,
        callbacks: com.freebuds.controller.core.adapter.EarbudAdapterCallbacks,
    ) = Unit

    override suspend fun mapState(
        driver: SppDriver,
        pendingHandlers: Collection<String>,
        connectedSince: Long?,
    ): DeviceProps = DeviceProps(
        deviceModel = displayName,
        pendingInitHandlers = pendingHandlers.toList().sorted(),
        connectedSince = connectedSince,
    )

    override suspend fun mapEarbudState(
        driver: SppDriver,
        deviceName: String,
        pendingHandlers: Collection<String>,
        connectedSince: Long?,
    ): EarbudState = com.freebuds.controller.data.EarbudStateMapper.fromDeviceProps(
        mapState(driver, pendingHandlers, connectedSince),
        connectedSince,
    )

    override fun rfcommTransportConfig(deviceName: String?): RfcommTransportConfig =
        RfcommTransportConfig(
            channel = OppoCodec.BUDS_4_RFCOMM_CHANNEL,
            serviceUuid = UUID.fromString(OppoCodec.SERVICE_UUID),
            source = EndpointSource.VerifiedModelConfig,
            immediateRetryCount = 2,
        )

    fun profileFor(name: String?): Profile? {
        val normalized = name.orEmpty().trim().uppercase()
        return if (normalized == "ONEPLUS BUDS 4" || normalized.contains("ONEPLUS BUDS 4")) {
            Profile.ONEPLUS_BUDS_4
        } else null
    }
}
