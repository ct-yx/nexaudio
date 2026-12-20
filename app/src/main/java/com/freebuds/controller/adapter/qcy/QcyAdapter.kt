package com.freebuds.controller.adapter.qcy

import android.bluetooth.BluetoothDevice
import android.content.Context
import com.freebuds.controller.adapter.qcy.protocol.QcyCodec
import com.freebuds.controller.bluetooth.SppDriver
import com.freebuds.controller.core.adapter.EarbudAdapter
import com.freebuds.controller.core.capability.EarbudCapability
import com.freebuds.controller.core.session.EarbudSession
import com.freebuds.controller.core.state.EarbudState
import com.freebuds.controller.data.DeviceProps

/**
 * QCY BLE GATT adapter based on the OpenQCY MIT client and the public Quicky protocol description.
 *
 * Model names are intentionally conservative. A matching name is enough to offer the experimental
 * session, but production compatibility still requires a real-device readback report.
 */
object QcyAdapter : EarbudAdapter {
    enum class Profile(
        val displayName: String,
        val anc: Boolean,
        val ancLevel: Boolean,
        val equalizer: Boolean,
        val dualConnect: Boolean,
    ) {
        MELOBUDS_PRO("QCY MeloBuds Pro", anc = true, ancLevel = true, equalizer = true, dualConnect = true),
        GENERIC("QCY (experimental BLE)", anc = true, ancLevel = false, equalizer = false, dualConnect = true),
    }

    override val id: String = "qcy_ble_gatt"
    override val displayName: String = "QCY BLE (experimental)"

    override fun canHandle(device: BluetoothDevice): Boolean = profileFor(device.name) != null

    override fun createSession(device: BluetoothDevice, connectionAttemptId: String?): EarbudSession? = null

    override fun createSession(
        device: BluetoothDevice,
        connectionAttemptId: String?,
        context: Context?,
    ): EarbudSession? = context?.let { QcySession(it, device, profileFor(device.name) ?: return null, connectionAttemptId) }

    override fun capabilities(deviceName: String): Set<EarbudCapability> {
        val profile = profileFor(deviceName) ?: return emptySet()
        return buildSet {
            add(EarbudCapability.DEVICE_INFO)
            add(EarbudCapability.BATTERY)
            if (profile.anc) add(EarbudCapability.ANC)
            if (profile.ancLevel) add(EarbudCapability.ANC_LEVEL)
            add(EarbudCapability.LOW_LATENCY)
            if (profile.equalizer) add(EarbudCapability.EQUALIZER)
            if (profile.dualConnect) add(EarbudCapability.DUAL_CONNECT)
            add(EarbudCapability.AUTO_PAUSE)
        }
    }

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

    fun profileFor(name: String?): Profile? {
        val normalized = name.orEmpty().trim().uppercase()
        if (normalized.isBlank()) return null
        if (normalized.contains("QCY") && (normalized.contains("MELOBUDS PRO") || normalized.contains("HT08"))) {
            return Profile.MELOBUDS_PRO
        }
        return if (
            normalized.contains("QCY") ||
            normalized.contains("MELOBUDS") ||
            normalized.contains("T13") ||
            normalized.contains("HT07") ||
            normalized.contains("HT08")
        ) Profile.GENERIC else null
    }

    fun isQcyManufacturerData(payload: ByteArray): Boolean =
        payload.size >= 2 && (payload[0].toInt() and 0xFF) * 256 + (payload[1].toInt() and 0xFF) == QcyCodec.COMPANY_ID
}
