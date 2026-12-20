package com.freebuds.controller.adapter.edifier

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
import java.util.UUID

/** Edifier profiles documented by the MIT-licensed EdifierCtrl protocol project. */
object EdifierAdapter : EarbudAdapter, RfcommTransportConfigProvider {
    enum class Profile(
        val displayName: String,
        val noise: Boolean,
        val gameMode: Boolean,
        val soundEffect: Boolean,
    ) {
        W820NB("EDIFIER W820NB", noise = true, gameMode = true, soundEffect = false),
        W820NB_DOUBLE_GOLD("EDIFIER W820NB Double Gold", noise = true, gameMode = true, soundEffect = false),
        W200BT_PLUS("EDIFIER W200BT Plus", noise = false, gameMode = false, soundEffect = true),
    }

    override val id: String = "edifier_classic_bluetooth"
    override val displayName: String = "EDIFIER (EdifierCtrl protocol)"

    override fun canHandle(device: BluetoothDevice): Boolean = profileFor(device.name) != null

    override fun createSession(device: BluetoothDevice, connectionAttemptId: String?): EarbudSession? =
        profileFor(device.name)?.let { EdifierSession(device, it, connectionAttemptId) }

    override fun capabilities(deviceName: String): Set<EarbudCapability> {
        val profile = profileFor(deviceName) ?: return emptySet()
        return buildSet {
            add(EarbudCapability.DEVICE_INFO)
            add(EarbudCapability.BATTERY)
            if (profile.noise) add(EarbudCapability.ANC)
            if (profile.gameMode) add(EarbudCapability.LOW_LATENCY)
            if (profile.soundEffect) add(EarbudCapability.EQUALIZER)
        }
    }

    // Native EdifierSession owns the protocol; no Huawei handlers are registered.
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
            serviceUuid = UUID.fromString(com.freebuds.controller.adapter.edifier.protocol.EdifierCodec.RFCOMM_SERVICE_UUID),
            source = EndpointSource.ServiceRecord,
        )

    fun profileFor(name: String?): Profile? {
        val normalized = name.orEmpty().trim().uppercase()
        return when {
            normalized.contains("W820NB") &&
                (normalized.contains("DOUBLE GOLD") || normalized.contains("DOUBLEGOLD")) ->
                Profile.W820NB_DOUBLE_GOLD
            normalized.contains("W820NB") -> Profile.W820NB
            normalized.contains("W200BT") && normalized.contains("PLUS") -> Profile.W200BT_PLUS
            else -> null
        }
    }
}
