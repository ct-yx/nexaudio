package com.freebuds.controller.adapter.rose

import android.bluetooth.BluetoothDevice
import com.freebuds.controller.adapter.rose.protocol.RoseLinkCodec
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

/** Rose Technics / RoseLink adapter. Profiles remain name-specific until Android hardware gates pass. */
object RoseLinkAdapter : EarbudAdapter, RfcommTransportConfigProvider {
    enum class Profile(val displayName: String) {
        CERAMICS_U("Rose Technics Ceramics U"),
        CERAMICS_MK2("Rose Technics Ceramics MK2"),
    }

    override val id: String = "rose_link_rfcomm"
    override val displayName: String = "Rose Technics / RoseLink (experimental)"

    override fun canHandle(device: BluetoothDevice): Boolean = profileFor(device.name) != null

    override fun createSession(device: BluetoothDevice, connectionAttemptId: String?): EarbudSession? =
        profileFor(device.name)?.let { RoseLinkSession(device, it, connectionAttemptId) }

    override fun capabilities(deviceName: String): Set<EarbudCapability> =
        if (profileFor(deviceName) == null) emptySet() else setOf(
            EarbudCapability.DEVICE_INFO,
            EarbudCapability.BATTERY,
            EarbudCapability.ANC,
            EarbudCapability.ANC_LEVEL,
            EarbudCapability.AUTO_PAUSE,
            EarbudCapability.LOW_LATENCY,
            EarbudCapability.EQUALIZER,
            EarbudCapability.DUAL_CONNECT,
            EarbudCapability.VOICE_LANGUAGE,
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
    ): EarbudState = EarbudStateMapper.fromDeviceProps(
        mapState(driver, pendingHandlers, connectedSince),
        connectedSince,
    )

    override fun rfcommTransportConfig(deviceName: String?): RfcommTransportConfig =
        RfcommTransportConfig(
            channel = RoseLinkCodec.RFCOMM_CHANNEL,
            serviceUuid = UUID.fromString(RoseLinkCodec.SERVICE_UUID),
            source = EndpointSource.VerifiedModelConfig,
            immediateRetryCount = 2,
        )

    fun profileFor(name: String?): Profile? {
        val normalized = name.orEmpty().trim().uppercase()
        return when {
            normalized.contains("CERAMICS-U") || normalized.contains("琉璃 U") || normalized.contains("琉璃U") ->
                Profile.CERAMICS_U
            normalized.contains("CERAMICS MK2") || normalized.contains("琉璃 MK2") || normalized.contains("琉璃MK2") ->
                Profile.CERAMICS_MK2
            else -> null
        }
    }
}
