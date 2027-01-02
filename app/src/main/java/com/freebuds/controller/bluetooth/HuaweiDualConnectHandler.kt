package com.freebuds.controller.bluetooth

import com.freebuds.controller.adapter.huawei.protocol.HuaweiCommandCatalog
import com.freebuds.controller.protocol.HuaweiCapability
import com.freebuds.controller.protocol.HuaweiSppPackage
import com.freebuds.controller.util.LogBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class DualConnectHandler(
    private val wAutoConnect: Boolean = true,
) : HuaweiDeviceHandler {
    private val enabledCommand = HuaweiCommandCatalog.dualConnectEnabled
    private val enumerationCommand = HuaweiCommandCatalog.dualConnectEnumeration
    private val preferredCommand = HuaweiCommandCatalog.dualConnectPreferred
    private val executeCommand = HuaweiCommandCatalog.dualConnectExecute
    override val id = "dual_connect"
    override val initTimeoutMs = 1_200L
    override val initAttemptMax = 6
    override val commandIds = listOf(
        *enumerationCommand.incomingCommandIds.toTypedArray(),
        *enabledCommand.incomingCommandIds.toTypedArray(),
    )
    override val ignoreCommandIds = listOf(
        enabledCommand.writeCommand!!,
        preferredCommand.writeCommand!!,
        executeCommand.writeCommand!!,
    )
    override val properties = listOf("dual_connect" to "")
    override val capabilities = listOf(HuaweiCapability.DUAL_CONNECT, HuaweiCapability.DUAL_CONNECT_AUTO)

    private val enumerationMutex = Mutex()
    private var refreshJob: Job? = null
    @Volatile private var enumeration: Enumeration? = null

    private class Enumeration {
        val result = CompletableDeferred<List<DualConnectRow>>()
        val rows = sortedMapOf<Int, DualConnectRow>()
    }

    override suspend fun onInit(driver: SppDriver): Unit = enumerationMutex.withLock {
        val request = Enumeration()
        enumeration = request
        try {
            requestEnabledNoWait(driver)
            driver.sendNowait(
                enumerationCommand.writeRequestNoWait(1 to byteArrayOf()),
                operation = "dual_connect.enumerate",
            )
            val rows = withTimeoutOrNull(1_000) { request.result.await() }
            // Keep the previous roster until every row in the new one arrives.
            if (rows != null) publishRows(driver, rows)
        } finally {
            enumeration = null
        }
    }

    override suspend fun onDriverPackage(driver: SppDriver, pkg: HuaweiSppPackage) {
        if (pkg.commandId.contentEquals(enumerationCommand.notificationCommands.first())) {
            if (!enumerationMutex.isLocked && refreshJob?.isActive != true) {
                refreshJob = driver.launchBackground {
                    try {
                        onInit(driver)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        LogBuffer.w("SPP", "Dual-device refresh failed: ${error.message}")
                    }
                }
            }
            return
        }
        onPackage(pkg, driver)
    }

    private suspend fun readEnabled(driver: SppDriver) {
        driver.sendPackage(enabledCommand.readRequest(), timeout = 1000, operation = "dual_connect.enabled.read")
            ?.let { pkg ->
                val enabled = pkg.findParam(1).firstOrNull()?.toInt() == 1
                driver.putProperty("dual_connect", "enabled", enabled.asString())
            }
    }

    private suspend fun requestEnabledNoWait(driver: SppDriver) {
        driver.sendNowait(
            enabledCommand.readRequestNoWait(),
            operation = "dual_connect.enabled.notify",
        )
    }

    private suspend fun onPackage(pkg: HuaweiSppPackage, driver: SppDriver) {
        when {
            pkg.commandId.contentEquals(enabledCommand.readCommand) -> {
                val enabled = pkg.findParam(1).firstOrNull()?.toInt() == 1
                driver.putProperty("dual_connect", "enabled", enabled.asString())
            }
            pkg.commandId.contentEquals(enumerationCommand.readCommand) -> {
                val request = enumeration ?: return
                val count = pkg.findParam(2).toPositiveIntOrNull() ?: return
                if (count == 0) {
                    request.result.complete(emptyList())
                    return
                }
                val row = parseRow(pkg) ?: return
                val index = pkg.findParam(3).toPositiveIntOrNull() ?: return
                request.rows[index] = row
                if (request.rows.size == count) request.result.complete(request.rows.values.toList())
            }
        }
    }

    private suspend fun publishRows(driver: SppDriver, ordered: List<DualConnectRow>) {
        val rows = ordered.joinToString("|") { row ->
            listOf(
                row.address,
                row.name.encodeForList(),
                row.autoConnect?.asString() ?: "",
                row.preferred.asString(),
                row.connected.asString(),
                row.playing.asString(),
            ).joinToString(";")
        }
        val preferred = ordered.firstOrNull { it.preferred }?.address.orEmpty()
        driver.putProperty("dual_connect", null, "devices=$rows\npreferred_device=$preferred", extendGroup = true)
        if (rows.isNotEmpty()) {
            com.freebuds.controller.util.LogBuffer.d("SPP", "dual_connect published ${ordered.size} devices")
        }
    }

    private fun parseRow(pkg: HuaweiSppPackage): DualConnectRow? {
        val address = pkg.findParam(4).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        if (address.length < 12) return null
        val connState = pkg.findParam(5).firstOrNull()?.toInt() ?: 0
        val preferred = pkg.findParam(7).firstOrNull()?.toInt() == 1
        val autoConnect = if (wAutoConnect) pkg.findParam(8).firstOrNull()?.let { it.toInt() == 1 } else null
        val name = String(pkg.findParam(9), Charsets.UTF_8).ifBlank { address }
        return DualConnectRow(
            address = address,
            name = name,
            autoConnect = autoConnect,
            preferred = preferred,
            connected = connState > 0,
            playing = connState == 9,
        )
    }

    override suspend fun setProperty(driver: SppDriver, group: String, prop: String, value: String) {
        when {
            prop == "enabled" -> {
                driver.putProperty(group, prop, value)
                driver.sendPackage(
                    enabledCommand.writeRequest(1 to b(if (value == "true") 1 else 0)),
                    timeout = 1000,
                    operation = "dual_connect.enabled.write",
                )
                readEnabled(driver)
            }
            prop == "preferred_device" -> {
                val address = value.normalizeMacHex() ?: return
                driver.sendNowait(
                    preferredCommand.writeRequestNoWait(1 to address.hexToBytes()),
                    operation = "dual_connect.preferred.write",
                )
                onInit(driver)
            }
            prop.endsWith(":auto_connect") && wAutoConnect -> {
                val address = prop.substringBefore(":").normalizeMacHex() ?: return
                val cmd = if (value == "true") 4 else 5
                driver.sendNowait(
                    executeCommand.writeRequestNoWait(cmd to address.hexToBytes()),
                    operation = "dual_connect.auto_connect.write",
                )
                onInit(driver)
            }
            prop.endsWith(":connected") -> {
                val address = prop.substringBefore(":").normalizeMacHex() ?: return
                val cmd = if (value == "true") 1 else 2
                driver.sendNowait(
                    executeCommand.writeRequestNoWait(cmd to address.hexToBytes()),
                    operation = "dual_connect.connected.write",
                )
                onInit(driver)
            }
            prop.endsWith(":name") && value.isBlank() -> {
                val address = prop.substringBefore(":").normalizeMacHex() ?: return
                driver.sendNowait(
                    executeCommand.writeRequestNoWait(3 to address.hexToBytes()),
                    operation = "dual_connect.name_refresh.write",
                )
                onInit(driver)
            }
            prop == "refresh" -> onInit(driver)
            else -> com.freebuds.controller.util.LogBuffer.w("SPP", "Unknown dual_connect.$prop=$value")
        }
    }

    private data class DualConnectRow(
        val address: String,
        val name: String,
        val autoConnect: Boolean?,
        val preferred: Boolean,
        val connected: Boolean,
        val playing: Boolean,
    )

    private fun ByteArray.toPositiveIntOrNull(): Int? {
        if (isEmpty()) return null
        return fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF) }
    }

    private fun String.encodeForList(): String = replace("%", "%25").replace(";", "%3B").replace("|", "%7C")

    private fun String.normalizeMacHex(): String? {
        val normalized = filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.lowercase()
        return normalized.takeIf { it.length == 12 }
    }

    private fun String.hexToBytes(): ByteArray =
        chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
