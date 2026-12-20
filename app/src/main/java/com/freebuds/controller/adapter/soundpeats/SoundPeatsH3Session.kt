package com.freebuds.controller.adapter.soundpeats

import android.bluetooth.BluetoothDevice
import com.freebuds.controller.adapter.soundpeats.protocol.SoundPeatsCodec
import com.freebuds.controller.adapter.soundpeats.protocol.SoundPeatsCommands
import com.freebuds.controller.adapter.soundpeats.protocol.SoundPeatsCommand
import com.freebuds.controller.adapter.soundpeats.protocol.SoundPeatsFrame
import com.freebuds.controller.adapter.soundpeats.protocol.SoundPeatsFrameDecoder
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
import java.util.concurrent.ConcurrentHashMap

/**
 * Native SoundPEATS H3 session.
 *
 * OpenPeats documents the H3 protocol as a vendor-neutral RFCOMM frame format. This session owns
 * those frames and exposes only the typed [EarbudSession] contract to DeviceRepository. It does
 * not reuse Huawei handlers or property keys.
 */
class SoundPeatsH3Session(
    private val device: BluetoothDevice,
    private val connectionAttemptId: String? = null,
) : EarbudSession {
    private val transportConfig = RfcommTransportConfig(
        channel = SoundPeatsH3Adapter.RFCOMM_CHANNEL,
        source = EndpointSource.VerifiedModelConfig,
        immediateRetryCount = 3,
    )
    private val transport = RfcommSppTransport(
        device = device,
        config = transportConfig,
        onDiscoveryChecked = { wasDiscovering -> discoveryListener?.invoke(wasDiscovering) },
        connectionAttemptId = connectionAttemptId,
    )
    private val decoder = SoundPeatsFrameDecoder()
    private val frames = Channel<SoundPeatsFrame>(capacity = 64)
    private val exchangeLock = Mutex()
    private val stateLock = Any()
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private var snapshot = Snapshot(deviceName = device.name ?: "SOUNDPEATS H3")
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

    override val id: String = SoundPeatsH3Adapter.id
    override val displayName: String = SoundPeatsH3Adapter.displayName
    override val isConnected: Boolean get() = transport.isConnected
    override val failedHandlerIds: Set<String> get() = failed.toSet()
    override val handlerIds: List<String> = listOf(
        "battery",
        "anc_global",
        "low_latency",
        "anc_level",
        "game_mode",
        "dual_connect",
        "device_info",
    )
    override val capabilities: Set<EarbudCapability> = SoundPeatsH3Adapter.capabilities(device.name.orEmpty())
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
                    // The H3 ignores the first request while its control channel settles.
                    delay(700L)
                    LogBuffer.i("SoundPeats", "H3 RFCOMM control channel ready $endpointDescription")
                }
            }
        } catch (e: CancellationException) {
            transport.disconnect()
            throw e
        } catch (e: Exception) {
            LogBuffer.w("SoundPeats", "H3 connect failed: ${e.message}")
            false
        }
    }

    override suspend fun initializeCoreHandlers(timeoutMs: Long, maxAttempts: Int) {
        read("battery_left", SoundPeatsCommands.batteryLeftGet, timeoutMs, maxAttempts) { frame ->
            update { it.copy(batteryLeft = frame.scalar()) }
        }
        read("battery_right", SoundPeatsCommands.batteryRightGet, timeoutMs, maxAttempts) { frame ->
            update { it.copy(batteryRight = frame.scalar()) }
        }
        read("battery_case", SoundPeatsCommands.batteryCaseGet, timeoutMs, maxAttempts) { frame ->
            update { it.copy(batteryCase = frame.scalar()) }
        }
        read("anc_global", SoundPeatsCommands.ancModeGet, timeoutMs, maxAttempts) { frame ->
            update { it.copy(ancMode = frame.scalar()) }
        }
        read("low_latency", SoundPeatsCommands.gameModeGet, timeoutMs, maxAttempts) { frame ->
            update { it.copy(gameMode = frame.scalar() != 0) }
        }
    }

    override suspend fun initializeDeferredHandlers() {
        read("device_info", SoundPeatsCommands.firmwareGet) { frame ->
            update { it.copy(firmware = frame.firmware()) }
        }
        read("anc_level", SoundPeatsCommands.ancLevelGet) { frame ->
            update { it.copy(ancLevel = frame.activePairCode()) }
        }
        read("dual_connect", SoundPeatsCommands.multipointGet) { frame ->
            update { it.copy(multipoint = frame.scalar() != 0) }
        }
    }

    override fun disconnect() {
        frames.close()
        transport.disconnect()
    }

    override suspend fun setProperty(group: String, prop: String, value: String) {
        when {
            group == "anc" && prop == "mode" -> {
                val code = modeCode(value) ?: return unsupported("anc.mode=$value")
                writeAndRead(
                    operation = "soundpeats.anc_mode",
                    setCommand = SoundPeatsCommands.ancModeSet,
                    getCommand = SoundPeatsCommands.ancModeGet,
                    payload = byteArrayOf(code.toByte()),
                ) { frame -> update { it.copy(ancMode = frame.scalar()) } }
            }
            group == "anc" && prop == "level" -> {
                val code = levelCode(value) ?: return unsupported("anc.level=$value")
                writeAndRead(
                    operation = "soundpeats.anc_level",
                    setCommand = SoundPeatsCommands.ancLevelSet,
                    getCommand = SoundPeatsCommands.ancLevelGet,
                    payload = byteArrayOf(code.toByte()),
                ) { frame -> update { it.copy(ancLevel = frame.activePairCode()) } }
            }
            group == "config" && prop == "low_latency" -> {
                writeAndRead(
                    operation = "soundpeats.game_mode",
                    setCommand = SoundPeatsCommands.gameModeSet,
                    getCommand = SoundPeatsCommands.gameModeGet,
                    payload = byteArrayOf(if (value.toBooleanStrictOrNull() == true) 1 else 0),
                ) { frame -> update { it.copy(gameMode = frame.scalar() != 0) } }
            }
            group == "dual_connect" && prop == "enabled" -> {
                writeAndRead(
                    operation = "soundpeats.multipoint",
                    setCommand = SoundPeatsCommands.multipointSet,
                    getCommand = SoundPeatsCommands.multipointGet,
                    payload = byteArrayOf(if (value.toBooleanStrictOrNull() == true) 1 else 0),
                ) { frame -> update { it.copy(multipoint = frame.scalar() != 0) } }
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
        command: SoundPeatsCommand,
        timeoutMs: Long = 1_500L,
        maxAttempts: Int = 3,
        onSuccess: (SoundPeatsFrame) -> Unit,
    ) {
        val result = exchangeLock.withLock {
            // H3 replies are intermittent. Reads are side-effect free, so always keep the
            // protocol's bounded three-attempt retry even when the repository asks for one pass.
            repeat(maxAttempts.coerceAtLeast(3)) {
                drainFrames()
                try {
                    transport.send(SoundPeatsCodec.encode(command))
                    await(command.response(), timeoutMs)?.let { return@withLock it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A read is side-effect free; the next retry is safe.
                }
            }
            null
        }
        if (result == null) {
            failed += id
            LogBuffer.w("SoundPeats", "H3 read failed id=$id")
        } else {
            failed -= id
            onSuccess(result)
            propertyChangedListener?.invoke()
        }
    }

    private suspend fun writeAndRead(
        operation: String,
        setCommand: SoundPeatsCommand,
        getCommand: SoundPeatsCommand,
        payload: ByteArray,
        onReadBack: (SoundPeatsFrame) -> Unit,
    ) {
        val result = exchangeLock.withLock {
            drainFrames()
            try {
                transport.send(SoundPeatsCodec.encode(setCommand, payload))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogBuffer.w("SoundPeats", "$operation write failed: ${e.message}")
                return@withLock null
            }
            delay(250L)
            drainFrames()
            try {
                transport.send(SoundPeatsCodec.encode(getCommand))
                await(getCommand.response(), 1_500L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogBuffer.w("SoundPeats", "$operation readback failed: ${e.message}")
                null
            }
        }
        if (result == null) {
            LogBuffer.w("SoundPeats", "$operation readback unavailable; write was sent once")
        } else {
            onReadBack(result)
            propertyChangedListener?.invoke()
        }
    }

    private suspend fun await(command: SoundPeatsCommand, timeoutMs: Long): SoundPeatsFrame? =
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                val frame = frames.receiveCatching().getOrNull() ?: return@withTimeoutOrNull null
                if (frame.command == command) return@withTimeoutOrNull frame
            }
            null
        }

    private fun drainFrames() {
        while (frames.tryReceive().isSuccess) Unit
    }

    private fun applyFrame(frame: SoundPeatsFrame) {
        when (frame.command) {
            SoundPeatsCommands.batteryLeftGet.response() -> update { it.copy(batteryLeft = frame.scalar()) }
            SoundPeatsCommands.batteryRightGet.response() -> update { it.copy(batteryRight = frame.scalar()) }
            SoundPeatsCommands.batteryCaseGet.response() -> update { it.copy(batteryCase = frame.scalar()) }
            SoundPeatsCommands.firmwareGet.response() -> update { it.copy(firmware = frame.firmware()) }
            SoundPeatsCommands.ancModeGet.response() -> update { it.copy(ancMode = frame.scalar()) }
            SoundPeatsCommands.ancLevelGet.response() -> update { it.copy(ancLevel = frame.activePairCode()) }
            SoundPeatsCommands.gameModeGet.response() -> update { it.copy(gameMode = frame.scalar() != 0) }
            SoundPeatsCommands.multipointGet.response() -> update { it.copy(multipoint = frame.scalar() != 0) }
        }
    }

    private fun update(block: (Snapshot) -> Snapshot) {
        synchronized(stateLock) { snapshot = block(snapshot) }
    }

    private fun unsupported(property: String) {
        LogBuffer.w("SoundPeats", "H3 capability not exposed: $property")
    }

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
                mode = s.ancMode?.let(::modeName),
                modeOptions = MODE_OPTIONS,
                level = s.ancLevel?.let(::levelName),
                levelOptions = LEVEL_OPTIONS,
            ),
            audio = EarbudAudioState(lowLatency = s.gameMode),
            dualConnect = EarbudDualConnectState(enabled = s.multipoint),
            wearing = EarbudWearingState(),
            deviceInfo = EarbudDeviceInfo(
                model = s.deviceName.ifBlank { "SOUNDPEATS H3" },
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
            batteryLeft = state.battery.left,
            batteryRight = state.battery.right,
            batteryCase = state.battery.case,
            ancMode = state.anc.mode,
            ancModeOptions = state.anc.modeOptions,
            ancLevel = state.anc.level,
            ancLevelOptions = state.anc.levelOptions,
            lowLatency = state.audio.lowLatency,
            dualConnectEnabled = state.dualConnect.enabled,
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
        val ancMode: Int? = null,
        val ancLevel: Int? = null,
        val gameMode: Boolean? = null,
        val multipoint: Boolean? = null,
        val firmware: String = "",
    )

    companion object {
        private val MODE_OPTIONS = listOf("normal", "cancellation", "awareness")
        private val LEVEL_OPTIONS = listOf("adaptive", "indoor", "outdoor", "traffic")

        private fun modeCode(value: String): Int? = when (value.lowercase()) {
            "normal", "off" -> 0x00
            "cancellation", "anc" -> 0x01
            "awareness", "transparency", "ambient" -> 0x02
            "adaptive" -> 0x03
            "weak" -> 0x04
            else -> value.toIntOrNull()?.takeIf { it in 0..4 }
        }

        private fun modeName(code: Int): String = when (code) {
            0x01 -> "cancellation"
            0x02 -> "awareness"
            0x03 -> "adaptive"
            0x04 -> "weak"
            else -> "normal"
        }

        private fun levelCode(value: String): Int? = when (value.lowercase()) {
            "adaptive" -> 0x11
            "indoor" -> 0x12
            "outdoor" -> 0x13
            "traffic" -> 0x14
            else -> value.toIntOrNull()?.takeIf { it in 0x11..0x16 }
        }

        private fun levelName(code: Int): String = when (code) {
            0x11 -> "adaptive"
            0x12 -> "indoor"
            0x13 -> "outdoor"
            0x14 -> "traffic"
            0x15 -> "adaptive"
            0x16 -> "anti_wind"
            else -> code.toString()
        }
    }
}
