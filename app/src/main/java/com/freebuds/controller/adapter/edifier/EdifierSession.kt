package com.freebuds.controller.adapter.edifier

import android.bluetooth.BluetoothDevice
import com.freebuds.controller.adapter.edifier.protocol.EdifierCodec
import com.freebuds.controller.adapter.edifier.protocol.EdifierCommands
import com.freebuds.controller.adapter.edifier.protocol.EdifierFrame
import com.freebuds.controller.adapter.edifier.protocol.EdifierFrameDecoder
import com.freebuds.controller.adapter.edifier.protocol.matchesBody
import com.freebuds.controller.core.capability.EarbudCapability
import com.freebuds.controller.core.session.EarbudSession
import com.freebuds.controller.core.state.EarbudAncState
import com.freebuds.controller.core.state.EarbudAudioState
import com.freebuds.controller.core.state.EarbudBatteryState
import com.freebuds.controller.core.state.EarbudDeviceInfo
import com.freebuds.controller.core.state.EarbudState
import com.freebuds.controller.core.state.EarbudWearingState
import com.freebuds.controller.core.transport.EndpointSource
import com.freebuds.controller.core.transport.RfcommSppTransport
import com.freebuds.controller.core.transport.RfcommTransportConfig
import com.freebuds.controller.data.DeviceProps
import com.freebuds.controller.util.LogBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Native Edifier session. Protocol bytes stay inside this adapter and never reach the UI. */
class EdifierSession(
    private val device: BluetoothDevice,
    private val profile: EdifierAdapter.Profile,
    private val connectionAttemptId: String? = null,
) : EarbudSession {
    private val transportConfig = RfcommTransportConfig(
        serviceUuid = UUID.fromString(EdifierCodec.RFCOMM_SERVICE_UUID),
        source = EndpointSource.ServiceRecord,
        immediateRetryCount = 2,
    )
    private val transport = RfcommSppTransport(
        device = device,
        config = transportConfig,
        onDiscoveryChecked = { wasDiscovering -> discoveryListener?.invoke(wasDiscovering) },
        connectionAttemptId = connectionAttemptId,
    )
    private val decoder = EdifierFrameDecoder()
    private val frames = Channel<EdifierFrame>(capacity = 64)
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

    override val id: String = EdifierAdapter.id
    override val displayName: String = profile.displayName
    override val isConnected: Boolean get() = transport.isConnected
    override val failedHandlerIds: Set<String> get() = failed.toSet()
    override val handlerIds: List<String> = buildList {
        add("battery")
        add("device_info")
        if (profile.noise) add("noise_mode")
        if (profile.gameMode) add("game_mode")
        if (profile.soundEffect) add("sound_effect")
    }
    override val capabilities: Set<EarbudCapability> = EdifierAdapter.capabilities(profile.displayName)
    override val endpointDescription: String get() = transportConfig.endpointDescription()
    override val endpointSource: EndpointSource get() = transportConfig.source

    override fun setPropertyChangedListener(listener: (() -> Unit)?) {
        propertyChangedListener = listener
    }

    override fun setDisconnectedListener(listener: (() -> Unit)?) {
        disconnectedListener = listener
    }

    override fun setDiscoveryListener(listener: ((Boolean) -> Unit)?) {
        discoveryListener = listener
    }

    override fun registerHandler(handler: com.freebuds.controller.bluetooth.HuaweiDeviceHandler) = Unit

    override fun getHandlerById(id: String): com.freebuds.controller.bluetooth.HuaweiDeviceHandler? = null

    override suspend fun connect(): Boolean {
        return try {
            transport.connect().also { connected ->
                if (connected) {
                    delay(250L)
                    LogBuffer.i("Edifier", "RFCOMM control channel ready $endpointDescription")
                }
            }
        } catch (e: CancellationException) {
            transport.disconnect()
            throw e
        } catch (e: Exception) {
            LogBuffer.w("Edifier", "connect failed: ${e.message}")
            false
        }
    }

    override suspend fun initializeCoreHandlers(timeoutMs: Long, maxAttempts: Int) {
        read("battery", EdifierCommands.batteryGet, timeoutMs, maxAttempts) { frame ->
            update { it.copy(battery = frame.value()) }
        }
        if (profile.noise) {
            read("noise_mode", EdifierCommands.noiseGet, timeoutMs, maxAttempts) { frame ->
                update { it.copy(noiseMode = frame.value()) }
            }
        }
        if (profile.gameMode) {
            read("game_mode", EdifierCommands.gameModeGet, timeoutMs, maxAttempts) { frame ->
                update { it.copy(gameMode = frame.value() == 1) }
            }
        }
        if (profile.soundEffect) {
            read("sound_effect", EdifierCommands.soundEffectGet, timeoutMs, maxAttempts) { frame ->
                update { it.copy(soundEffect = frame.value()) }
            }
        }
    }

    override suspend fun initializeDeferredHandlers() {
        read("device_info", EdifierCommands.firmwareGet) { frame ->
            val bytes = frame.body.drop(1).toByteArray()
            update { it.copy(firmware = bytes.joinToString(".") { value -> (value.toInt() and 0xFF).toString() }) }
        }
    }

    override fun disconnect() {
        frames.close()
        transport.disconnect()
    }

    override suspend fun setProperty(group: String, prop: String, value: String) {
        when {
            group == "anc" && prop == "mode" && profile.noise -> {
                val code = noiseModeCode(value) ?: return unsupported("anc.mode=$value")
                writeAndRead(
                    operation = "edifier.noise_mode",
                    setBody = EdifierCommands.noiseSet(code),
                    getBody = EdifierCommands.noiseGet,
                ) { frame -> update { it.copy(noiseMode = frame.value()) } }
            }
            group == "config" && prop == "low_latency" && profile.gameMode -> {
                val enabled = value.toBooleanStrictOrNull() ?: false
                writeAndRead(
                    operation = "edifier.game_mode",
                    setBody = EdifierCommands.gameModeSet(enabled),
                    getBody = EdifierCommands.gameModeGet,
                ) { frame -> update { it.copy(gameMode = frame.value() == 1) } }
            }
            group == "sound" && prop == "equalizer_preset" && profile.soundEffect -> {
                val code = soundEffectCode(value) ?: return unsupported("sound.equalizer_preset=$value")
                writeAndRead(
                    operation = "edifier.sound_effect",
                    setBody = EdifierCommands.soundEffectSet(code),
                    getBody = EdifierCommands.soundEffectGet,
                ) { frame -> update { it.copy(soundEffect = frame.value()) } }
            }
            else -> unsupported("$group.$prop")
        }
    }

    override suspend fun mapState(
        pendingHandlers: Collection<String>,
        connectedSince: Long?,
    ): DeviceProps = toDeviceProps(pendingHandlers, connectedSince)

    override suspend fun mapEarbudState(
        pendingHandlers: Collection<String>,
        connectedSince: Long?,
    ): EarbudState = toEarbudState(pendingHandlers, connectedSince)

    private suspend fun read(
        id: String,
        command: ByteArray,
        timeoutMs: Long = 1_500L,
        maxAttempts: Int = 3,
        onSuccess: (EdifierFrame) -> Unit,
    ) {
        val result = exchangeLock.withLock {
            repeat(maxAttempts.coerceAtLeast(1)) {
                drainFrames()
                try {
                    transport.send(EdifierCodec.encode(command))
                    await(command, timeoutMs)?.let { return@withLock it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Reads are side-effect free; the bounded retry is safe.
                }
            }
            null
        }
        if (result == null) {
            failed += id
            LogBuffer.w("Edifier", "read failed id=$id")
        } else {
            failed -= id
            onSuccess(result)
            propertyChangedListener?.invoke()
        }
    }

    private suspend fun writeAndRead(
        operation: String,
        setBody: ByteArray,
        getBody: ByteArray,
        onReadBack: (EdifierFrame) -> Unit,
    ) {
        val result = exchangeLock.withLock {
            drainFrames()
            try {
                transport.send(EdifierCodec.encode(setBody))
                delay(150L)
                transport.send(EdifierCodec.encode(getBody))
                await(getBody, 1_500L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogBuffer.w("Edifier", "$operation failed: ${e.message}")
                null
            }
        }
        if (result == null) {
            LogBuffer.w("Edifier", "$operation readback unavailable")
        } else {
            onReadBack(result)
            propertyChangedListener?.invoke()
        }
    }

    private suspend fun await(command: ByteArray, timeoutMs: Long): EdifierFrame? =
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                val frame = frames.receiveCatching().getOrNull() ?: return@withTimeoutOrNull null
                if (frame.isResponse && frame.body.matchesBody(command)) return@withTimeoutOrNull frame
            }
            null
        }

    private fun drainFrames() {
        while (frames.tryReceive().isSuccess) Unit
    }

    private fun applyFrame(frame: EdifierFrame) {
        if (!frame.isResponse) return
        when (frame.command) {
            EdifierCommands.batteryGet[0].toInt() and 0xFF -> update { it.copy(battery = frame.value()) }
            EdifierCommands.firmwareGet[0].toInt() and 0xFF -> {
                val bytes = frame.body.drop(1).toByteArray()
                update { it.copy(firmware = bytes.joinToString(".") { value -> (value.toInt() and 0xFF).toString() }) }
            }
            EdifierCommands.noiseGet[0].toInt() and 0xFF -> update { it.copy(noiseMode = frame.value()) }
            EdifierCommands.gameModeGet[0].toInt() and 0xFF -> update { it.copy(gameMode = frame.value() == 1) }
            EdifierCommands.soundEffectGet[0].toInt() and 0xFF -> update { it.copy(soundEffect = frame.value()) }
        }
    }

    private fun update(block: (Snapshot) -> Snapshot) {
        synchronized(stateLock) { snapshot = block(snapshot) }
    }

    private fun unsupported(property: String) {
        LogBuffer.w("Edifier", "capability not exposed: $property")
    }

    private fun toEarbudState(pending: Collection<String>, connectedSince: Long?): EarbudState {
        val s = synchronized(stateLock) { snapshot }
        return EarbudState(
            battery = EarbudBatteryState(global = s.battery),
            anc = EarbudAncState(
                mode = s.noiseMode?.let(::noiseModeName),
                modeOptions = if (profile.noise) NOISE_MODE_OPTIONS else emptyList(),
            ),
            audio = EarbudAudioState(
                lowLatency = if (profile.gameMode) s.gameMode else null,
                equalizerPreset = s.soundEffect?.let(::soundEffectName),
                equalizerPresetOptions = if (profile.soundEffect) SOUND_EFFECT_OPTIONS else emptyList(),
            ),
            wearing = EarbudWearingState(),
            deviceInfo = EarbudDeviceInfo(
                model = s.deviceName.ifBlank { profile.displayName },
                firmwareVersion = s.firmware,
            ),
            pendingInitHandlers = pending.toSet(),
            connectedSince = connectedSince,
        )
    }

    private fun toDeviceProps(pending: Collection<String>, connectedSince: Long?): DeviceProps {
        val state = toEarbudState(pending, connectedSince)
        return DeviceProps(
            batteryGlobal = state.battery.global,
            ancMode = state.anc.mode,
            ancModeOptions = state.anc.modeOptions,
            lowLatency = state.audio.lowLatency,
            equalizerPreset = state.audio.equalizerPreset,
            equalizerPresetOptions = state.audio.equalizerPresetOptions,
            deviceModel = state.deviceInfo.model,
            firmwareVersion = state.deviceInfo.firmwareVersion,
            pendingInitHandlers = pending.toList().sorted(),
            connectedSince = connectedSince,
        )
    }

    private data class Snapshot(
        val deviceName: String,
        val battery: Int? = null,
        val noiseMode: Int? = null,
        val gameMode: Boolean? = null,
        val soundEffect: Int? = null,
        val firmware: String = "",
    )

    companion object {
        private val NOISE_MODE_OPTIONS = listOf("normal", "cancellation", "awareness")
        private val SOUND_EFFECT_OPTIONS = listOf("normal", "pop", "classical", "rock")

        private fun noiseModeCode(value: String): Int? = when (value.lowercase()) {
            "normal", "off" -> 0x01
            "cancellation", "anc", "reduction" -> 0x02
            "awareness", "ambient", "transparency" -> 0x03
            else -> value.toIntOrNull()?.takeIf { it in 1..3 }
        }

        private fun noiseModeName(code: Int): String = when (code) {
            0x02 -> "cancellation"
            0x03 -> "awareness"
            else -> "normal"
        }

        private fun soundEffectCode(value: String): Int? = when (value.lowercase()) {
            "normal" -> 0
            "pop" -> 1
            "classical" -> 2
            "rock" -> 3
            else -> value.toIntOrNull()?.takeIf { it in 0..3 }
        }

        private fun soundEffectName(code: Int): String = when (code) {
            1 -> "pop"
            2 -> "classical"
            3 -> "rock"
            else -> "normal"
        }
    }
}

