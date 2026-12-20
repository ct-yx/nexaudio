package com.freebuds.controller.adapter.rose

import android.bluetooth.BluetoothDevice
import com.freebuds.controller.adapter.rose.protocol.RoseLinkCodec
import com.freebuds.controller.adapter.rose.protocol.RoseLinkFrame
import com.freebuds.controller.adapter.rose.protocol.RoseLinkFrameDecoder
import com.freebuds.controller.bluetooth.HuaweiDeviceHandler
import com.freebuds.controller.core.capability.EarbudCapability
import com.freebuds.controller.core.session.EarbudSession
import com.freebuds.controller.core.state.EarbudAncState
import com.freebuds.controller.core.state.EarbudAudioState
import com.freebuds.controller.core.state.EarbudBatteryState
import com.freebuds.controller.core.state.EarbudDeviceInfo
import com.freebuds.controller.core.state.EarbudDualConnectState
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

/** Native RoseLink session; raw RS Common V2 bytes never leave this adapter. */
class RoseLinkSession(
    private val device: BluetoothDevice,
    private val profile: RoseLinkAdapter.Profile,
    private val connectionAttemptId: String? = null,
) : EarbudSession {
    private val transportConfig = RfcommTransportConfig(
        channel = RoseLinkCodec.RFCOMM_CHANNEL,
        serviceUuid = UUID.fromString(RoseLinkCodec.SERVICE_UUID),
        source = EndpointSource.VerifiedModelConfig,
        immediateRetryCount = 2,
    )
    private val transport = RfcommSppTransport(
        device = device,
        config = transportConfig,
        onDiscoveryChecked = { wasDiscovering -> discoveryListener?.invoke(wasDiscovering) },
        connectionAttemptId = connectionAttemptId,
    )
    private val decoder = RoseLinkFrameDecoder()
    private val frames = Channel<RoseLinkFrame>(capacity = 64)
    private val exchangeLock = Mutex()
    private val stateLock = Any()
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private var sequence = 1
    private var snapshot = Snapshot(device.name ?: profile.displayName)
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

    override val id: String = RoseLinkAdapter.id
    override val displayName: String = profile.displayName
    override val isConnected: Boolean get() = transport.isConnected
    override val failedHandlerIds: Set<String> get() = failed.toSet()
    override val handlerIds: List<String> = listOf(
        "battery", "firmware", "noise_mode", "noise_level", "transparency_level",
        "game_mode", "dual_device", "auto_pause", "equalizer", "voice_language",
    )
    override val capabilities: Set<EarbudCapability> = RoseLinkAdapter.capabilities(device.name.orEmpty())
    override val endpointDescription: String get() = transportConfig.endpointDescription()
    override val endpointSource: EndpointSource get() = transportConfig.source

    override fun setPropertyChangedListener(listener: (() -> Unit)?) { propertyChangedListener = listener }
    override fun setDisconnectedListener(listener: (() -> Unit)?) { disconnectedListener = listener }
    override fun setDiscoveryListener(listener: ((Boolean) -> Unit)?) { discoveryListener = listener }
    override fun registerHandler(handler: HuaweiDeviceHandler) = Unit
    override fun getHandlerById(id: String): HuaweiDeviceHandler? = null

    override suspend fun connect(): Boolean = try {
        transport.connect().also {
            if (it) {
                delay(250L)
                LogBuffer.i("RoseLink", "RFCOMM control channel ready $endpointDescription")
            }
        }
    } catch (e: CancellationException) {
        transport.disconnect()
        throw e
    } catch (e: Exception) {
        LogBuffer.w("RoseLink", "connect failed: ${e.message}")
        false
    }

    override suspend fun initializeCoreHandlers(timeoutMs: Long, maxAttempts: Int) {
        readState(timeoutMs, maxAttempts)
    }

    override suspend fun initializeDeferredHandlers() = Unit

    override fun disconnect() {
        frames.close()
        transport.disconnect()
    }

    override suspend fun setProperty(group: String, prop: String, value: String) {
        when {
            group == "anc" && prop == "mode" -> {
                val code = RoseLinkCodec.noiseModeCode(value) ?: return unsupported("anc.mode=$value")
                writeAndRead("noise_mode", RoseLinkCodec.KEY_NOISE_MODE, byteArrayOf(code.toByte()))
            }
            group == "anc" && prop == "level" -> {
                val level = value.toIntOrNull()?.coerceIn(1, 5) ?: return unsupported("anc.level=$value")
                val key = synchronized(stateLock) {
                    if (snapshot.ancMode == "awareness") RoseLinkCodec.KEY_TRANSPARENCY_LEVEL
                    else RoseLinkCodec.KEY_ANC_LEVEL
                }
                writeAndRead("noise_level", key, byteArrayOf(level.toByte()))
            }
            group == "config" && prop == "low_latency" ->
                writeAndRead("game_mode", RoseLinkCodec.KEY_GAME_MODE, byteArrayOf((if (value.toBooleanStrictOrNull() == true) 1 else 0).toByte()))
            group == "config" && prop == "auto_pause" ->
                writeAndRead("ear_detection", RoseLinkCodec.KEY_EAR_DETECTION, byteArrayOf(RoseLinkCodec.earDetectionCode(value.toBooleanStrictOrNull() == true)))
            group == "dual_connect" && prop == "enabled" ->
                writeAndRead("dual_device", RoseLinkCodec.KEY_DUAL_DEVICE, byteArrayOf((if (value.toBooleanStrictOrNull() == true) 1 else 0).toByte()))
            group == "sound" && prop == "equalizer_preset" -> {
                val code = RoseLinkCodec.eqCode(value) ?: return unsupported("equalizer_preset=$value")
                writeAndRead("equalizer", RoseLinkCodec.KEY_EQ_MODE, byteArrayOf(code.toByte()))
            }
            group == "service" && prop == "language" -> {
                val code = RoseLinkCodec.languageCode(value) ?: return unsupported("voice_language=$value")
                writeAndRead("voice_language", RoseLinkCodec.KEY_VOICE_LANGUAGE, byteArrayOf(code.toByte()))
            }
            else -> unsupported("$group.$prop")
        }
    }

    override suspend fun mapState(pendingHandlers: Collection<String>, connectedSince: Long?): DeviceProps {
        val state = toEarbudState(pendingHandlers, connectedSince)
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
            deviceModel = state.deviceInfo.model,
            firmwareVersion = state.deviceInfo.firmwareVersion,
            voiceLanguage = state.audio.voiceLanguage,
            voiceLanguageOptions = state.audio.voiceLanguageOptions,
            pendingInitHandlers = pendingHandlers.toList().sorted(),
            connectedSince = connectedSince,
        )
    }

    override suspend fun mapEarbudState(pendingHandlers: Collection<String>, connectedSince: Long?): EarbudState =
        toEarbudState(pendingHandlers, connectedSince)

    private suspend fun readState(timeoutMs: Long, maxAttempts: Int) {
        val result = exchangeLock.withLock {
            repeat(maxAttempts.coerceAtLeast(1)) {
                drainFrames()
                try {
                    val request = RoseLinkCodec.query(sequence = nextSequence())
                    transport.send(request)
                    awaitState(timeoutMs)?.let { return@withLock it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Read-only query; retrying is safe.
                }
            }
            null
        }
        if (result == null) {
            failed += "core_state"
            LogBuffer.w("RoseLink", "core state read failed")
        } else {
            failed -= "core_state"
            propertyChangedListener?.invoke()
        }
    }

    private suspend fun writeAndRead(operation: String, key: Int, value: ByteArray) {
        val result = exchangeLock.withLock {
            drainFrames()
            try {
                transport.send(RoseLinkCodec.write(key, value, nextSequence()))
                delay(220L)
                transport.send(RoseLinkCodec.query(byteArrayOf(key.toByte()), nextSequence()))
                awaitState(1_500L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogBuffer.w("RoseLink", "$operation write/readback failed: ${e.message}")
                null
            }
        }
        if (result == null) LogBuffer.w("RoseLink", "$operation readback unavailable")
        else propertyChangedListener?.invoke()
    }

    private suspend fun awaitState(timeoutMs: Long): RoseLinkFrame? = withTimeoutOrNull(timeoutMs) {
        while (true) {
            val frame = frames.receiveCatching().getOrNull() ?: return@withTimeoutOrNull null
            if (frame.header == 0xDD) return@withTimeoutOrNull frame
        }
        null
    }

    private fun drainFrames() { while (frames.tryReceive().isSuccess) Unit }

    private fun applyFrame(frame: RoseLinkFrame) {
        if (frame.header != 0xDD) return
        frame.block(RoseLinkCodec.KEY_BATTERY)?.let { RoseLinkCodec.battery(it) }?.let { (left, right, box) ->
            update { copy(left = left, right = right, case = box) }
        }
        frame.block(RoseLinkCodec.KEY_FIRMWARE)?.let { update { copy(firmware = RoseLinkCodec.firmware(it)) } }
        frame.block(RoseLinkCodec.KEY_NOISE_MODE)?.let { RoseLinkCodec.noiseMode(it) }?.let { mode -> update { copy(ancMode = mode) } }
        frame.block(RoseLinkCodec.KEY_ANC_LEVEL)?.let { RoseLinkCodec.level(it) }?.let { level -> update { copy(ancLevel = level) } }
        frame.block(RoseLinkCodec.KEY_TRANSPARENCY_LEVEL)?.let { RoseLinkCodec.level(it) }?.let { level -> update { copy(transparencyLevel = level) } }
        frame.block(RoseLinkCodec.KEY_GAME_MODE)?.let { RoseLinkCodec.enabled(it) }?.let { enabled -> update { copy(gameMode = enabled) } }
        frame.block(RoseLinkCodec.KEY_EAR_DETECTION)?.let { RoseLinkCodec.earDetectionEnabled(it) }?.let { enabled -> update { copy(autoPause = enabled) } }
        frame.block(RoseLinkCodec.KEY_DUAL_DEVICE)?.let { RoseLinkCodec.enabled(it) }?.let { enabled -> update { copy(dualDevice = enabled) } }
        frame.block(RoseLinkCodec.KEY_EQ_MODE)?.let { RoseLinkCodec.eqName(it) }?.let { eq -> update { copy(equalizer = eq) } }
        frame.block(RoseLinkCodec.KEY_VOICE_LANGUAGE)?.let { RoseLinkCodec.language(it) }?.let { language -> update { copy(language = language) } }
    }

    private fun update(block: Snapshot.() -> Snapshot) { synchronized(stateLock) { snapshot = snapshot.block() } }
    private fun unsupported(property: String) { LogBuffer.w("RoseLink", "capability not exposed: $property") }
    private fun nextSequence(): Int = synchronized(stateLock) {
        sequence = if (sequence >= 0xFF) 1 else sequence + 1
        sequence
    }

    private fun toEarbudState(pending: Collection<String>, connectedSince: Long?): EarbudState {
        val s = synchronized(stateLock) { snapshot }
        val level = if (s.ancMode == "awareness") s.transparencyLevel else s.ancLevel
        return EarbudState(
            battery = EarbudBatteryState(
                global = listOfNotNull(s.left, s.right).minOrNull(),
                left = s.left,
                right = s.right,
                case = s.case,
            ),
            anc = EarbudAncState(
                mode = s.ancMode,
                modeOptions = ANC_MODE_OPTIONS,
                level = level?.toString(),
                levelOptions = LEVEL_OPTIONS,
            ),
            audio = EarbudAudioState(
                autoPause = s.autoPause,
                lowLatency = s.gameMode,
                equalizerPreset = s.equalizer,
                equalizerPresetOptions = EQ_OPTIONS,
                voiceLanguage = s.language,
                voiceLanguageOptions = LANGUAGE_OPTIONS,
            ),
            dualConnect = EarbudDualConnectState(enabled = s.dualDevice),
            wearing = EarbudWearingState(),
            deviceInfo = EarbudDeviceInfo(
                model = s.deviceName.ifBlank { profile.displayName },
                firmwareVersion = s.firmware,
            ),
            pendingInitHandlers = pending.toSet(),
            connectedSince = connectedSince,
        )
    }

    private data class Snapshot(
        val deviceName: String,
        val firmware: String = "",
        val left: Int? = null,
        val right: Int? = null,
        val case: Int? = null,
        val ancMode: String? = null,
        val ancLevel: Int? = null,
        val transparencyLevel: Int? = null,
        val gameMode: Boolean? = null,
        val autoPause: Boolean? = null,
        val dualDevice: Boolean? = null,
        val equalizer: String? = null,
        val language: String? = null,
    )

    companion object {
        private val ANC_MODE_OPTIONS = listOf("normal", "cancellation", "awareness", "wind")
        private val LEVEL_OPTIONS = listOf("1", "2", "3", "4", "5")
        private val EQ_OPTIONS = listOf("hifi", "pop", "rock", "classic", "custom")
        private val LANGUAGE_OPTIONS = listOf("zh", "en")
    }
}
