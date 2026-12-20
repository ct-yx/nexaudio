package com.freebuds.controller.adapter.baseus

import android.bluetooth.BluetoothDevice
import com.freebuds.controller.adapter.baseus.protocol.BaseusCodec
import com.freebuds.controller.bluetooth.SppDriver
import com.freebuds.controller.core.adapter.EarbudAdapter
import com.freebuds.controller.core.capability.EarbudCapability
import com.freebuds.controller.core.session.EarbudSession
import com.freebuds.controller.core.state.EarbudState
import com.freebuds.controller.core.transport.EndpointSource
import com.freebuds.controller.core.transport.RfcommTransportConfig
import com.freebuds.controller.core.transport.RfcommTransportConfigProvider
import com.freebuds.controller.data.DeviceProps
import com.freebuds.controller.data.EarbudStateMapper
import java.util.UUID

/** Baseus Bass BP1 Pro adapter. BP1 Ultra BLE is intentionally a separate future profile. */
object BaseusBp1ProAdapter : EarbudAdapter, RfcommTransportConfigProvider {
    override val id: String = "baseus_bp1_pro_spp"
    override val displayName: String = "Baseus Bass BP1 Pro"

    override fun canHandle(device: BluetoothDevice): Boolean = profileFor(device.name)

    override fun createSession(device: BluetoothDevice, connectionAttemptId: String?): EarbudSession? =
        if (profileFor(device.name)) BaseusBp1ProSession(device, connectionAttemptId) else null

    override fun capabilities(deviceName: String): Set<EarbudCapability> = if (profileFor(deviceName)) {
        setOf(
            EarbudCapability.DEVICE_INFO,
            EarbudCapability.BATTERY,
            EarbudCapability.ANC,
            EarbudCapability.ANC_LEVEL,
            EarbudCapability.LOW_LATENCY,
            EarbudCapability.AUTO_PAUSE,
            EarbudCapability.WEAR_DETECTION,
        )
    } else emptySet()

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
    ): EarbudState = EarbudStateMapper.fromDeviceProps(
        mapState(driver, pendingHandlers, connectedSince),
        connectedSince,
    )

    override fun rfcommTransportConfig(deviceName: String?): RfcommTransportConfig =
        RfcommTransportConfig(
            channel = BaseusCodec.RFCOMM_CHANNEL,
            serviceUuid = UUID.fromString(BaseusCodec.SPP_SERVICE_UUID),
            source = EndpointSource.VerifiedModelConfig,
            immediateRetryCount = 2,
        )

    fun profileFor(name: String?): Boolean {
        val normalized = name.orEmpty().trim().uppercase()
        return normalized == "BP1 PRO" ||
            normalized.contains("BASEUS") && normalized.contains("BP1 PRO") ||
            normalized.contains("BASS BP1 PRO")
    }
}

