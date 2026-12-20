package com.freebuds.controller.adapter.soundpeats

import android.bluetooth.BluetoothDevice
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

/** First non-Huawei adapter in the new vendor-neutral session boundary. */
object SoundPeatsH3Adapter : EarbudAdapter, RfcommTransportConfigProvider {
    const val RFCOMM_CHANNEL = 11
    override val id: String = "soundpeats_h3"
    override val displayName: String = "SOUNDPEATS H3"

    override fun canHandle(device: BluetoothDevice): Boolean = isH3Name(device.name)

    override fun createSession(device: BluetoothDevice, connectionAttemptId: String?): EarbudSession =
        SoundPeatsH3Session(device, connectionAttemptId)

    override fun capabilities(deviceName: String): Set<EarbudCapability> =
        if (isH3Name(deviceName)) setOf(
            EarbudCapability.DEVICE_INFO,
            EarbudCapability.BATTERY,
            EarbudCapability.ANC,
            EarbudCapability.ANC_LEVEL,
            EarbudCapability.LOW_LATENCY,
            EarbudCapability.DUAL_CONNECT,
        ) else emptySet()

    // SoundPEATS uses its native session and does not register Huawei handlers.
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
            channel = RFCOMM_CHANNEL,
            source = EndpointSource.VerifiedModelConfig,
        )

    fun isH3Name(name: String?): Boolean {
        val normalized = name.orEmpty().trim().uppercase()
        return normalized == "H3" ||
            (normalized.contains("SOUNDPEATS") && normalized.contains("H3"))
    }

}
