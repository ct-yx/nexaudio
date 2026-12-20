package com.freebuds.controller.adapter.baseus

import android.bluetooth.BluetoothDevice
import com.freebuds.controller.adapter.baseus.protocol.BaseusCodec
import com.freebuds.controller.adapter.baseus.protocol.BaseusFrame
import com.freebuds.controller.adapter.baseus.protocol.BaseusFrameDecoder
import com.freebuds.controller.bluetooth.HuaweiDeviceHandler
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

/** Native BP1 Pro session. The UI only receives typed state and semantic properties. */
class BaseusBp1ProSession(
    private val device: BluetoothDevice,
    private val connectionAttemptId: String? = null,
) : EarbudSession {
    private val transportConfig = RfcommTransportConfig(
        channel = BaseusCodec.RFCOMM_CHANNEL,
        serviceUuid = UUID.fromString(BaseusCodec.SPP_SERVICE_UUID),
        source = EndpointSource.VerifiedModelConfig,
        immediateRetryCount = 2,
    )
    private val transport = RfcommSppTransport(
        device = device,
        config = transportConfig,
        onDiscoveryChecked = { wasDiscovering -> discoveryListener?.invoke(wasDiscovering) },
        connectionAttemptId = connectionAttemptId,
    )
    private val decoder = BaseusFrameDecoder()
    private val frames = Channel<BaseusFrame>(capacity = 64)
    private val exchangeLock = Mutex()
    private val stateLock = Any()
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private var snapshot = Snapshot(deviceName = device.name ?: BaseusBp1ProAdapter.displayName)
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

    override val id: String = BaseusBp1ProAdapter.id
    override val displayName: String = BaseusBp1ProAdapter.displayName
    override val isConnected: Boolean get() = transport.isConnected
    override val failedHandlerIds: Set<String> get() = failed.toSet()
    override val handlerIds: List<String> = listOf(
        "battery_push", "anc", "low_latency", "auto_pause", "wearing_push",
    )
    override val capabilities: Set<EarbudCapability> =
        BaseusBp1ProAdapter.capabilities(device.name.orEmpty())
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
                LogBuffer.i("Baseus", "BP1 Pro RFCOMM control channel ready $endpointDescription")
            }
        }
    } catch (e: CancellationException) {
        transport.disconnect()
        throw e
    } catch (e: Exception) {
        LogBuffer.w("Baseus", "connect failed: ${e.message}")
        false
    }

    override suspend fun initializeCoreHandlers(timeoutMs: Long, maxAttempts: Int) {
        read("anc", BaseusCodec.ancQuery(), BaseusCodec.ANC_QUERY, timeoutMs, maxAttempts)
        read("low_latency", BaseusCodec.lowLatencyQuery(), BaseusCodec.LOW_LATENCY_QUERY, timeoutMs, maxAttempts)
        read("auto_pause", BaseusCodec.autoPauseQuery(), BaseusCodec.AUTO_PAUSE_QUERY, timeoutMs, maxAttempts)
    }

    override suspend fun initializeDeferredHandlers() = Unit

    override fun disconnect() {
        frames.close()
        transport.disconnect()
    }

    override suspend fun setProperty(group: String, prop: String, value: String) {
        when {
            group == "anc" && prop == "mode" -> {
                val mode = modeCode(value) ?: return unsupported("anc.mode=$value")
                val level = synchronized(stateLock) { snapshot.ancLevel ?: 0xFF }
                writeAndRead("anc.mode", BaseusCodec.ancSet(mode, level), BaseusCodec.ANC_QUERY)
            }
            group == "anc" && prop == "level" -> {
                val level = levelCode(value) ?: return unsupported("anc.level=$value")
                val mode = synchronized(stateLock) { snapshot.ancMode ?: 0 }
                writeAndRead("anc.level", BaseusCodec.ancSet(mode, level), BaseusCodec.ANC_QUERY)
            }
            group == "config" && prop == "low_latency" -> {
                val enabled = value.toBooleanStrictOrNull() ?: return unsupported("low_latency=$value")
                writeAndRead("low_latency", BaseusCodec.lowLatencySet(enabled), BaseusCodec.LOW_LATENCY_QUERY)
            }
            group == "config" && prop == "auto_pause" -> {
                val enabled = value.toBooleanStrictOrNull() ?: return unsupported("auto_pause=$value")
                writeAndRead("auto_pause", BaseusCodec.autoPauseSet(enabled), BaseusCodec.AUTO_PAUSE_QUERY)
            }
            else -> unsupported("$group.$prop")
        }
    }

    override suspend fun mapState(pendingHandlers: Collection<String>, connectedSince: Long?): DeviceProps =
        toDeviceProps(pendingHandlers, connectedSince)

    override suspend fun mapEarbudState(pendingHandlers: Collection<String>, connectedSince: Long?): EarbudState =
        toEarbudState(pendingHandlers, connectedSince)

    private suspend fun read(
        id: String,
        request: ByteArray,
        responseOpcode: Int,
        timeoutMs: Long,
        maxAttempts: Int,
    ) {
        val result = exchangeLock.withLock {
            repeat(maxAttempts.coerceAtLeast(1)) {
                drainFrames()
                try {
                    transport.send(request)
                    await(responseOpcode, timeoutMs)?.let { return@withLock it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Read-only command; bounded retry is safe.
                }
            }
            null
        }
        if (result == null) {
            failed += id
            LogBuffer.w("Baseus", "read failed id=$id")
        } else {
            failed -= id
            propertyChangedListener?.invoke()
        }
    }

    private suspend fun writeAndRead(operation: String, write: ByteArray, responseOpcode: Int) {
        val result = exchangeLock.withLock {
            drainFrames()
            try {
                transport.send(write)
                delay(180L)
                transport.send(when (responseOpcode) {
                    BaseusCodec.ANC_QUERY -> BaseusCodec.ancQuery()
                    BaseusCodec.LOW_LATENCY_QUERY -> BaseusCodec.lowLatencyQuery()
                    BaseusCodec.AUTO_PAUSE_QUERY -> BaseusCodec.autoPauseQuery()
                    else -> return@withLock null
                })
                await(responseOpcode, 1_500L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogBuffer.w("Baseus", "$operation write/readback failed: ${e.message}")
                null
            }
        }
        if (result == null) LogBuffer.w("Baseus", "$operation readback unavailable")
        else propertyChangedListener?.invoke()
    }

    private suspend fun await(responseOpcode: Int, timeoutMs: Long): BaseusFrame? = withTimeoutOrNull(timeoutMs) {
        while (true) {
            val frame = frames.receiveCatching().getOrNull() ?: return@withTimeoutOrNull null
            if (frame.header == BaseusCodec.RX && frame.opcode == responseOpcode) return@withTimeoutOrNull frame
        }
        null
    }

    private fun drainFrames() { while (frames.tryReceive().isSuccess) Unit }

    private fun applyFrame(frame: BaseusFrame) {
        if (frame.header != BaseusCodec.RX) return
        when (frame.opcode) {
            BaseusCodec.BATTERY_PUSH -> {
                val left = frame.payload.getOrNull(0)?.toInt()?.and(0xFF)
                val right = frame.payload.getOrNull(2)?.toInt()?.and(0xFF)
                update { copy(left = left, right = right) }
            }
            BaseusCodec.CASE_BATTERY_PUSH -> frame.value()?.let { value -> update { copy(case = value) } }
            BaseusCodec.WEARING_PUSH -> frame.value()?.let { value -> update { copy(inEar = value == 1) } }
            BaseusCodec.ANC_QUERY -> if (frame.payload.size >= 2) {
                update { copy(ancMode = frame.value(0), ancLevel = frame.value(1)) }
            }
            BaseusCodec.LOW_LATENCY_QUERY, BaseusCodec.LOW_LATENCY_SET ->
                frame.value()?.let { value -> update { copy(lowLatency = value != 0) } }
            BaseusCodec.AUTO_PAUSE_QUERY, BaseusCodec.AUTO_PAUSE_SET ->
                frame.value()?.let { value -> update { copy(autoPause = value != 0) } }
        }
    }

    private fun update(block: Snapshot.() -> Snapshot) { synchronized(stateLock) { snapshot = snapshot.block() } }
    private fun unsupported(property: String) { LogBuffer.w("Baseus", "capability not exposed: $property") }

    private fun toEarbudState(pending: Collection<String>, connectedSince: Long?): EarbudState {
        val s = synchronized(stateLock) { snapshot }
        return EarbudState(
            battery = EarbudBatteryState(
                global = listOfNotNull(s.left, s.right).minOrNull(),
                left = s.left, right = s.right, case = s.case,
            ),
            anc = EarbudAncState(
                mode = s.ancMode?.let(::modeName),
                modeOptions = ANC_MODE_OPTIONS,
                level = s.ancLevel?.let(::levelName),
                levelOptions = ANC_LEVEL_OPTIONS,
            ),
            audio = EarbudAudioState(autoPause = s.autoPause, lowLatency = s.lowLatency),
            wearing = EarbudWearingState(inEar = s.inEar),
            deviceInfo = EarbudDeviceInfo(model = s.deviceName.ifBlank { BaseusBp1ProAdapter.displayName }),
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
            inEar = state.wearing.inEar,
            deviceModel = state.deviceInfo.model,
            pendingInitHandlers = pending.toList().sorted(),
            connectedSince = connectedSince,
        )
    }

    private data class Snapshot(
        val deviceName: String,
        val left: Int? = null,
        val right: Int? = null,
        val case: Int? = null,
        val ancMode: Int? = null,
        val ancLevel: Int? = null,
        val lowLatency: Boolean? = null,
        val autoPause: Boolean? = null,
        val inEar: Boolean? = null,
    )

    companion object {
        private val ANC_MODE_OPTIONS = listOf("normal", "cancellation", "awareness")
        private val ANC_LEVEL_OPTIONS = listOf("0", "25", "50", "75", "100", "commute", "indoor", "outdoor")

        private fun modeCode(value: String): Int? = when (value.lowercase()) {
            "normal", "off" -> 0
            "cancellation", "anc" -> 1
            "awareness", "transparency", "ambient" -> 2
            else -> value.toIntOrNull()?.takeIf { it in 0..2 }
        }

        private fun modeName(value: Int): String = when (value) {
            1 -> "cancellation"
            2 -> "awareness"
            else -> "normal"
        }

        private fun levelCode(value: String): Int? = when (value.lowercase()) {
            "commute" -> 101
            "indoor" -> 102
            "outdoor" -> 103
            else -> value.toIntOrNull()?.takeIf { it in 0..103 }
        }

        private fun levelName(value: Int): String = when (value) {
            101 -> "commute"
            102 -> "indoor"
            103 -> "outdoor"
            else -> value.toString()
        }
    }
}

