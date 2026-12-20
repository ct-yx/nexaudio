package com.freebuds.controller.adapter.qcy

import android.bluetooth.BluetoothDevice
import android.content.Context
import com.freebuds.controller.adapter.qcy.protocol.QcyAncMode
import com.freebuds.controller.adapter.qcy.protocol.QcyCodec
import com.freebuds.controller.adapter.qcy.protocol.QcyCommands
import com.freebuds.controller.adapter.qcy.protocol.QcyFrame
import com.freebuds.controller.adapter.qcy.protocol.QcyFrameDecoder
import com.freebuds.controller.core.capability.EarbudCapability
import com.freebuds.controller.core.session.EarbudSession
import com.freebuds.controller.core.state.EarbudAncState
import com.freebuds.controller.core.state.EarbudAudioState
import com.freebuds.controller.core.state.EarbudBatteryState
import com.freebuds.controller.core.state.EarbudDeviceInfo
import com.freebuds.controller.core.state.EarbudDualConnectState
import com.freebuds.controller.core.state.EarbudGestureState
import com.freebuds.controller.core.state.EarbudState
import com.freebuds.controller.core.state.EarbudWearingState
import com.freebuds.controller.core.transport.BleGattTransport
import com.freebuds.controller.core.transport.EndpointSource
import com.freebuds.controller.data.DeviceProps
import com.freebuds.controller.util.LogBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID

/** Native QCY BLE session. Raw GATT packets stay inside this adapter. */
class QcySession(
    context: Context,
    private val device: BluetoothDevice,
    private val profile: QcyAdapter.Profile,
    private val connectionAttemptId: String? = null,
) : EarbudSession {
    private val transport = BleGattTransport(
        context = context.applicationContext,
        device = device,
        serviceUuid = UUID.fromString(QcyCodec.SERVICE_UUID),
        commandUuid = UUID.fromString(QcyCodec.COMMAND_UUID),
        notifyUuid = UUID.fromString(QcyCodec.NOTIFY_UUID),
        connectionAttemptId = connectionAttemptId,
    )
    private val decoder = QcyFrameDecoder()
    private val frames = Channel<QcyFrame>(capacity = 64)
    private val exchangeLock = Mutex()
    private val stateLock = Any()
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private var snapshot = Snapshot(deviceName = device.name ?: profile.displayName)
    private var propertyChangedListener: (() -> Unit)? = null
    private var disconnectedListener: (() -> Unit)? = null
    private var discoveryListener: ((Boolean) -> Unit)? = null

    init {
        transport.setPacketListener { chunk ->
            decoder.append(chunk).forEach { frame ->
                applyFrame(frame)
                frames.trySend(frame)
            }
        }
        transport.setDisconnectListener { disconnectedListener?.invoke() }
    }

    override val id: String = QcyAdapter.id
    override val displayName: String = profile.displayName
    override val isConnected: Boolean get() = transport.isConnected
    override val failedHandlerIds: Set<String> get() = failed.toSet()
    override val handlerIds: List<String> = buildList {
        add("battery")
        add("firmware")
        if (profile.anc) add("anc_mode")
        if (profile.ancLevel) add("anc_level")
        add("low_latency")
        if (profile.dualConnect) add("dual_connect")
        add("in_ear")
    }
    override val capabilities: Set<EarbudCapability> = QcyAdapter.capabilities(device.name.orEmpty())
    override val endpointDescription: String get() = transport.endpointDescription
    override val endpointSource: EndpointSource = EndpointSource.VerifiedModelConfig

    override fun setPropertyChangedListener(listener: (() -> Unit)?) { propertyChangedListener = listener }
    override fun setDisconnectedListener(listener: (() -> Unit)?) { disconnectedListener = listener }
    override fun setDiscoveryListener(listener: ((Boolean) -> Unit)?) { discoveryListener = listener }
    override fun registerHandler(handler: com.freebuds.controller.bluetooth.HuaweiDeviceHandler) = Unit
    override fun getHandlerById(id: String): com.freebuds.controller.bluetooth.HuaweiDeviceHandler? = null

    override suspend fun connect(): Boolean {
        return try {
            transport.connect().also { connected ->
                if (connected) LogBuffer.i("QCY", "BLE GATT control channel ready " + endpointDescription)
            }
        } catch (e: CancellationException) {
            transport.disconnect()
            throw e
        } catch (e: Exception) {
            LogBuffer.w("QCY", "connect failed: " + e.message)
            false
        }
    }

    override suspend fun initializeCoreHandlers(timeoutMs: Long, maxAttempts: Int) {
        read("battery", QcyCommands.BATTERY, timeoutMs, maxAttempts)
        if (profile.anc) read("anc_mode", QcyCommands.ANC_SETTING, timeoutMs, maxAttempts)
        read("low_latency", QcyCommands.LOW_LATENCY, timeoutMs, maxAttempts)
    }

    override suspend fun initializeDeferredHandlers() {
        read("firmware", QcyCommands.FIRMWARE)
        if (profile.dualConnect) read("dual_connect", QcyCommands.DUAL_CONNECT)
        read("in_ear", QcyCommands.IN_EAR)
    }

    override fun disconnect() {
        frames.close()
        transport.disconnect()
    }

    override suspend fun setProperty(group: String, prop: String, value: String) {
        when {
            group == "anc" && prop == "mode" && profile.anc -> {
                val mode = modeFor(value) ?: return unsupported("anc.mode=" + value)
                writeAndRead("qcy.anc_mode", QcyCodec.ancSet(mode), QcyCommands.ANC_SETTING)
            }
            group == "anc" && prop == "level" && profile.ancLevel -> {
                val level = value.toIntOrNull() ?: levelFor(value) ?: return unsupported("anc.level=" + value)
                val mode = synchronized(stateLock) { snapshot.ancMode } ?: QcyAncMode.ANC
                writeAndRead("qcy.anc_level", QcyCodec.ancSet(mode, level), QcyCommands.ANC_SETTING)
            }
            group == "config" && prop == "low_latency" -> {
                val enabled = value.toBooleanStrictOrNull() ?: false
                writeAndRead("qcy.low_latency", QcyCodec.lowLatencySet(enabled), QcyCommands.LOW_LATENCY)
            }
            group == "config" && prop == "auto_pause" -> {
                val enabled = value.toBooleanStrictOrNull() ?: false
                writeAndRead("qcy.in_ear", QcyCodec.inEarSet(enabled), QcyCommands.IN_EAR)
            }
            group == "dual_connect" && prop == "enabled" && profile.dualConnect -> {
                val enabled = value.toBooleanStrictOrNull() ?: false
                writeAndRead("qcy.dual_connect", QcyCodec.dualConnectSet(enabled), QcyCommands.DUAL_CONNECT)
            }
            group == "sound" && prop == "equalizer_preset" && profile.equalizer -> {
                val preset = value.toIntOrNull()?.coerceIn(0, 6) ?: EQ_PRESETS.indexOf(value.lowercase())
                if (preset < 0) return unsupported("sound.equalizer_preset=" + value)
                writeAndRead("qcy.equalizer", QcyCodec.encode(0x22, byteArrayOf(preset.toByte(), 0, 0)), 0x22)
            }
            else -> unsupported(group + "." + prop)
        }
    }

    override suspend fun mapState(pendingHandlers: Collection<String>, connectedSince: Long?): DeviceProps =
        toDeviceProps(pendingHandlers, connectedSince)

    override suspend fun mapEarbudState(pendingHandlers: Collection<String>, connectedSince: Long?): EarbudState =
        toEarbudState(pendingHandlers, connectedSince)

    private suspend fun read(id: String, opcode: Int, timeoutMs: Long = 1_500L, maxAttempts: Int = 2) {
        val result = exchangeLock.withLock {
            repeat(maxAttempts.coerceAtLeast(1)) {
                drainFrames()
                try {
                    transport.send(QcyCodec.request(opcode))
                    await(opcode, timeoutMs)?.let { return@withLock it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Read-only request; bounded retry is safe.
                }
            }
            null
        }
        if (result == null) {
            failed += id
            LogBuffer.w("QCY", "read failed id=" + id)
        } else {
            failed -= id
            propertyChangedListener?.invoke()
        }
    }

    private suspend fun writeAndRead(operation: String, setPacket: ByteArray, readOpcode: Int) {
        val result = exchangeLock.withLock {
            drainFrames()
            try {
                transport.send(setPacket)
                delay(180L)
                transport.send(QcyCodec.request(readOpcode))
                await(readOpcode, 1_500L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogBuffer.w("QCY", operation + " failed: " + e.message)
                null
            }
        }
        if (result == null) LogBuffer.w("QCY", operation + " readback unavailable")
        else propertyChangedListener?.invoke()
    }

    private suspend fun await(opcode: Int, timeoutMs: Long): QcyFrame? = withTimeoutOrNull(timeoutMs) {
        while (true) {
            val frame = frames.receiveCatching().getOrNull() ?: return@withTimeoutOrNull null
            if (frame.opcode == opcode) return@withTimeoutOrNull frame
        }
        null
    }

    private fun drainFrames() { while (frames.tryReceive().isSuccess) Unit }

    private fun applyFrame(frame: QcyFrame) {
        val params = frame.params.map { it.toInt() and 0xFF }
        when (frame.opcode) {
            QcyCommands.BATTERY -> if (params.size >= 3) update { it.copy(batteryLeft = params[0], batteryRight = params[1], batteryCase = params[2]) }
            QcyCommands.FIRMWARE -> if (params.isNotEmpty()) update { it.copy(firmware = params.joinToString(".") { value -> value.toString() }) }
            QcyCommands.ANC_SETTING -> if (params.size >= 3) {
                QcyAncMode.decode(params[0], params[1], params[2])?.let { mode -> update { it.copy(ancMode = mode, ancLevel = params[2]) } }
            }
            QcyCommands.ANC_MODE -> params.firstOrNull()?.let { simple -> update { it.copy(ancMode = simpleMode(simple)) } }
            QcyCommands.LOW_LATENCY -> params.firstOrNull()?.let { value -> update { state -> state.copy(lowLatency = value == 1) } }
            QcyCommands.DUAL_CONNECT -> params.firstOrNull()?.let { value -> update { state -> state.copy(dualConnect = value == 1) } }
            QcyCommands.IN_EAR -> params.firstOrNull()?.let { value -> update { state -> state.copy(autoPause = value == 1) } }
        }
    }

    private fun update(block: (Snapshot) -> Snapshot) { synchronized(stateLock) { snapshot = block(snapshot) } }
    private fun unsupported(property: String) { LogBuffer.w("QCY", "capability not exposed: " + property) }

    private fun toEarbudState(pending: Collection<String>, connectedSince: Long?): EarbudState {
        val s = synchronized(stateLock) { snapshot }
        return EarbudState(
            battery = EarbudBatteryState(
                global = listOfNotNull(s.batteryLeft, s.batteryRight).minOrNull(),
                left = s.batteryLeft,
                right = s.batteryRight,
                case = s.batteryCase,
            ),
            anc = EarbudAncState(
                mode = s.ancMode?.label,
                modeOptions = if (profile.anc) ANC_MODE_OPTIONS else emptyList(),
                level = s.ancLevel?.toString(),
                levelOptions = if (profile.ancLevel) ANC_LEVEL_OPTIONS else emptyList(),
            ),
            audio = EarbudAudioState(
                autoPause = s.autoPause,
                lowLatency = s.lowLatency,
                equalizerPreset = s.equalizerPreset?.toString(),
                equalizerPresetOptions = if (profile.equalizer) EQ_PRESETS else emptyList(),
            ),
            dualConnect = EarbudDualConnectState(enabled = s.dualConnect),
            gestures = EarbudGestureState(),
            wearing = EarbudWearingState(inEar = s.inEar),
            deviceInfo = EarbudDeviceInfo(model = s.deviceName.ifBlank { profile.displayName }, firmwareVersion = s.firmware),
            pendingInitHandlers = pending.toSet(),
            connectedSince = connectedSince,
        )
    }

    private fun toDeviceProps(pending: Collection<String>, connectedSince: Long?): DeviceProps {
        val state = toEarbudState(pending, connectedSince)
        return DeviceProps(
            batteryGlobal = state.battery.global,
            batteryLeft = state.battery.left,
            batteryRight = state.battery.right,
            batteryCase = state.battery.case,
            ancMode = state.anc.mode,
            ancModeOptions = state.anc.modeOptions,
            ancLevel = state.anc.level,
            ancLevelOptions = state.anc.levelOptions,
            autoPause = state.audio.autoPause,
            lowLatency = state.audio.lowLatency,
            equalizerPreset = state.audio.equalizerPreset,
            equalizerPresetOptions = state.audio.equalizerPresetOptions,
            dualConnectEnabled = state.dualConnect.enabled,
            inEar = state.wearing.inEar,
            deviceModel = state.deviceInfo.model,
            firmwareVersion = state.deviceInfo.firmwareVersion,
            pendingInitHandlers = pending.toList().sorted(),
            connectedSince = connectedSince,
        )
    }

    private data class Snapshot(
        val deviceName: String,
        val batteryLeft: Int? = null,
        val batteryRight: Int? = null,
        val batteryCase: Int? = null,
        val ancMode: QcyAncMode? = null,
        val ancLevel: Int? = null,
        val autoPause: Boolean? = null,
        val lowLatency: Boolean? = null,
        val dualConnect: Boolean? = null,
        val equalizerPreset: Int? = null,
        val firmware: String = "",
    )

    companion object {
        private val ANC_MODE_OPTIONS = listOf("normal", "cancellation", "outdoor", "noisy", "wind", "adaptive", "awareness")
        private val ANC_LEVEL_OPTIONS = listOf("0", "1", "2", "3", "4", "5", "6")
        private val EQ_PRESETS = listOf("default", "pop", "bass", "rock", "soft", "classical", "spatial")

        private fun modeFor(value: String): QcyAncMode? = when (value.lowercase()) {
            "normal", "off" -> QcyAncMode.OFF
            "cancellation", "anc" -> QcyAncMode.ANC
            "outdoor" -> QcyAncMode.OUTDOOR
            "noisy" -> QcyAncMode.NOISY
            "wind" -> QcyAncMode.WIND
            "adaptive" -> QcyAncMode.ADAPTIVE
            "awareness", "transparency", "ambient" -> QcyAncMode.TRANSPARENCY
            else -> null
        }

        private fun levelFor(value: String): Int? = when (value.lowercase()) {
            "indoor" -> 0
            "outdoor" -> 1
            "noisy" -> 2
            "wind" -> 3
            "adaptive" -> 4
            "awareness" -> 4
            else -> null
        }

        private fun simpleMode(value: Int): QcyAncMode = when (value) {
            1 -> QcyAncMode.ANC
            2 -> QcyAncMode.TRANSPARENCY
            else -> QcyAncMode.OFF
        }
    }
}
