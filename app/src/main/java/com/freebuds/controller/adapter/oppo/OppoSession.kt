package com.freebuds.controller.adapter.oppo

import android.bluetooth.BluetoothDevice
import com.freebuds.controller.adapter.oppo.protocol.OppoCodec
import com.freebuds.controller.adapter.oppo.protocol.OppoFrameDecoder
import com.freebuds.controller.adapter.oppo.protocol.OppoMessage
import com.freebuds.controller.adapter.oppo.protocol.ancModeMask
import com.freebuds.controller.adapter.oppo.protocol.batterySnapshot
import com.freebuds.controller.adapter.oppo.protocol.featureValues
import com.freebuds.controller.adapter.oppo.protocol.wearingInEar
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
import java.util.concurrent.ConcurrentHashMap

/** Conservative native session for the OnePlus Buds 4 experimental profile. */
class OppoSession(
    private val device: BluetoothDevice,
    private val profile: OppoAdapter.Profile,
    private val connectionAttemptId: String? = null,
) : EarbudSession {
    private val transportConfig = RfcommTransportConfig(
        channel = OppoCodec.BUDS_4_RFCOMM_CHANNEL,
        serviceUuid = java.util.UUID.fromString(OppoCodec.SERVICE_UUID),
        source = EndpointSource.VerifiedModelConfig,
        immediateRetryCount = 2,
    )
    private val transport = RfcommSppTransport(
        device = device,
        config = transportConfig,
        onDiscoveryChecked = { wasDiscovering -> discoveryListener?.invoke(wasDiscovering) },
        connectionAttemptId = connectionAttemptId,
    )
    private val decoder = OppoFrameDecoder()
    private val messages = Channel<OppoMessage>(capacity = 64)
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
            decoder.append(chunk).forEach { message ->
                applyMessage(message)
                messages.trySend(message)
            }
        }
        transport.setDisconnectListener { disconnectedListener?.invoke() }
    }

    override val id: String = OppoAdapter.id
    override val displayName: String = profile.displayName
    override val isConnected: Boolean get() = transport.isConnected
    override val failedHandlerIds: Set<String> get() = failed.toSet()
    override val handlerIds: List<String> = listOf("handshake", "battery", "wearing", "anc_mode", "low_latency")
    override val capabilities: Set<EarbudCapability> = OppoAdapter.capabilities(device.name.orEmpty())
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
                LogBuffer.i("OPPO", "OnePlus Buds 4 RFCOMM control channel ready $endpointDescription")
            }
        }
    } catch (e: CancellationException) {
        transport.disconnect()
        throw e
    } catch (e: Exception) {
        LogBuffer.w("OPPO", "connect failed: ${e.message}")
        false
    }

    override suspend fun initializeCoreHandlers(timeoutMs: Long, maxAttempts: Int) {
        exchange("handshake", OppoCodec.handshake(nextSequence()), timeoutMs, maxAttempts)
        read("battery", OppoCodec.battery(), timeoutMs, maxAttempts)
        read("wearing", OppoCodec.wearing(), timeoutMs, maxAttempts)
        read("anc_mode", OppoCodec.ancRead(nextSequence()), timeoutMs, maxAttempts)
        read("low_latency", OppoCodec.features(byteArrayOf(0x06), nextSequence()), timeoutMs, maxAttempts)
    }

    override suspend fun initializeDeferredHandlers() = Unit

    override fun disconnect() {
        messages.close()
        transport.disconnect()
    }

    override suspend fun setProperty(group: String, prop: String, value: String) {
        when {
            group == "anc" && prop == "mode" -> {
                val mask = profile.ancMasks[value.lowercase()] ?: return unsupported("anc.mode=$value")
                writeAndRead("anc.mode", OppoCodec.ancSet(mask, nextSequence()), OppoCodec.ancRead(nextSequence()))
            }
            group == "config" && prop == "low_latency" -> {
                val enabled = value.toBooleanStrictOrNull() ?: false
                writeAndRead("low_latency", OppoCodec.featureSet(0x06, enabled, nextSequence()), OppoCodec.features(byteArrayOf(0x06), nextSequence()))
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
            lowLatency = state.audio.lowLatency,
            inEar = state.wearing.inEar,
            deviceModel = state.deviceInfo.model,
            pendingInitHandlers = pendingHandlers.toList().sorted(),
            connectedSince = connectedSince,
        )
    }

    override suspend fun mapEarbudState(pendingHandlers: Collection<String>, connectedSince: Long?): EarbudState =
        toEarbudState(pendingHandlers, connectedSince)

    private suspend fun read(id: String, request: OppoMessage, timeoutMs: Long, maxAttempts: Int) {
        exchange(id, request, timeoutMs, maxAttempts)
    }

    private suspend fun exchange(id: String, request: OppoMessage, timeoutMs: Long, maxAttempts: Int): OppoMessage? {
        val result = exchangeLock.withLock {
            repeat(maxAttempts.coerceAtLeast(1)) {
                drainMessages()
                try {
                    transport.send(OppoCodec.encode(request))
                    await(request, timeoutMs)?.let { return@withLock it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Bounded retry; the request remains safe to repeat.
                }
            }
            null
        }
        if (result == null) {
            failed += id
            LogBuffer.w("OPPO", "read failed id=$id")
        } else {
            failed -= id
            propertyChangedListener?.invoke()
        }
        return result
    }

    private suspend fun writeAndRead(id: String, write: OppoMessage, read: OppoMessage) {
        val result = exchangeLock.withLock {
            drainMessages()
            try {
                transport.send(OppoCodec.encode(write))
                delay(250L)
                transport.send(OppoCodec.encode(read))
                await(read, 1_500L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LogBuffer.w("OPPO", "$id write/readback failed: ${e.message}")
                null
            }
        }
        if (result == null) LogBuffer.w("OPPO", "$id readback unavailable")
        else propertyChangedListener?.invoke()
    }

    private suspend fun await(request: OppoMessage, timeoutMs: Long): OppoMessage? = withTimeoutOrNull(timeoutMs) {
        while (true) {
            val message = messages.receiveCatching().getOrNull() ?: return@withTimeoutOrNull null
            if ((message.command and 0x7FFF) == request.command &&
                (message.sequence == request.sequence || message.command == OppoCodec.PUSH)
            ) return@withTimeoutOrNull message
        }
        null
    }

    private fun drainMessages() { while (messages.tryReceive().isSuccess) Unit }

    private fun applyMessage(message: OppoMessage) {
        when (message.command) {
            OppoCodec.BATTERY or 0x8000 -> message.batterySnapshot()?.let { battery ->
                update { copy(left = battery.left ?: left, right = battery.right ?: right, case = battery.case ?: case) }
            }
            OppoCodec.WEARING or 0x8000, OppoCodec.PUSH -> message.wearingInEar()?.let { inEar -> update { copy(inEar = inEar) } }
            OppoCodec.ANC or 0x8000, OppoCodec.PUSH -> message.ancModeMask()?.let { mask -> update { copy(ancMask = mask) } }
            OppoCodec.FEATURES or 0x8000, OppoCodec.PUSH -> message.featureValues()[0x06]?.let { value -> update { copy(lowLatency = value != 0) } }
        }
    }

    private fun update(block: Snapshot.() -> Snapshot) { synchronized(stateLock) { snapshot = snapshot.block() } }
    private fun unsupported(property: String) { LogBuffer.w("OPPO", "capability not exposed: $property") }
    private fun nextSequence(): Int = synchronized(stateLock) {
        sequence = if (sequence >= 0xBF) 1 else sequence + 1
        sequence
    }

    private fun toEarbudState(pending: Collection<String>, connectedSince: Long?): EarbudState {
        val s = synchronized(stateLock) { snapshot }
        val mode = s.ancMask?.let { profile.ancMasks.entries.firstOrNull { entry -> entry.value == it }?.key }
        return EarbudState(
            battery = EarbudBatteryState(global = listOfNotNull(s.left, s.right).minOrNull(), left = s.left, right = s.right, case = s.case),
            anc = EarbudAncState(mode = mode, modeOptions = profile.ancMasks.keys.toList()),
            audio = EarbudAudioState(lowLatency = s.lowLatency),
            wearing = EarbudWearingState(inEar = s.inEar),
            deviceInfo = EarbudDeviceInfo(model = s.deviceName.ifBlank { profile.displayName }),
            pendingInitHandlers = pending.toSet(),
            connectedSince = connectedSince,
        )
    }

    private data class Snapshot(
        val deviceName: String,
        val left: Int? = null,
        val right: Int? = null,
        val case: Int? = null,
        val ancMask: Int? = null,
        val lowLatency: Boolean? = null,
        val inEar: Boolean? = null,
    )
}
