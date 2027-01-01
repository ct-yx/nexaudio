package com.freebuds.controller.bluetooth

import com.freebuds.controller.adapter.huawei.protocol.HuaweiCommandCatalog
import com.freebuds.controller.protocol.HuaweiCapability
import com.freebuds.controller.protocol.HuaweiSppPackage
import java.nio.charset.Charset

class InfoHandler : HuaweiDeviceHandler {
    private val command = HuaweiCommandCatalog.deviceInfo
    override val id = "device_info"
    override val commandIds = command.incomingCommandIds
    override val capabilities = listOf(HuaweiCapability.INFO)

    private val descriptor = mapOf(
        3 to "hardware_ver",
        7 to "software_ver",
        9 to "serial_number",
        10 to "device_submodel",
        15 to "device_model",
    )

    override suspend fun onInit(driver: SppDriver) {
        driver.sendPackage(command.readRequest(), operation = "device_info.read")?.let { onPackage(it, driver) }
    }

    override suspend fun onDriverPackage(driver: SppDriver, pkg: HuaweiSppPackage) {
        onPackage(pkg, driver)
    }

    private suspend fun onPackage(pkg: HuaweiSppPackage, driver: SppDriver) {
        val out = linkedMapOf<String, String>()
        for ((key, value) in pkg.parameters) {
            if (key == 24 && value.size >= 2 && value[0] == 'L'.code.toByte() && value[1] == '-'.code.toByte()) {
                parsePerEarSerials(out, value.decodeText())
                continue
            }
            out[descriptor[key] ?: "field_$key"] = value.decodeText()
        }
        driver.putProperty("info", null, out.entries.joinToString("\n") { "${it.key}=${it.value}" })
    }

    private fun parsePerEarSerials(out: MutableMap<String, String>, data: String) {
        val parts = data.split(",")
        if (parts.size >= 2) {
            out["left_serial_number"] = parts[0].removePrefix("L-")
            out["right_serial_number"] = parts[1].removePrefix("R-")
        }
    }

    private fun ByteArray.decodeText(): String {
        for (name in listOf("UTF-8", "GBK", "GB2312", "US-ASCII")) {
            runCatching { return String(this, Charset.forName(name)) }
        }
        return hex()
    }
}

class InEarHandler : HuaweiDeviceHandler {
    private val command = HuaweiCommandCatalog.inEar
    override val id = "tws_in_ear"
    override val commandIds = command.incomingCommandIds
    override val capabilities = listOf(HuaweiCapability.IN_EAR, HuaweiCapability.WEAR_DETECT)

    override suspend fun onDriverPackage(driver: SppDriver, pkg: HuaweiSppPackage) {
        if (pkg.commandId.contentEquals(byteArrayOf(0x2b, 0x25))) {
            val left = pkg.findParam(1).wearingValue()
            val right = pkg.findParam(2).wearingValue()
            if (left == null && right == null) return

            val previousLeft = driver.getProperty("state", "in_ear_left")?.toBooleanStrictOrNull()
            val previousRight = driver.getProperty("state", "in_ear_right")?.toBooleanStrictOrNull()
            val wearingLeft = left ?: previousLeft
            val wearingRight = right ?: previousRight
            val wearing = combinedWearing(wearingLeft, wearingRight)
            driver.putProperty(
                "state", null,
                "in_ear=${wearing ?: ""}\nin_ear_left=${wearingLeft ?: ""}\nin_ear_right=${wearingRight ?: ""}",
                extendGroup = true,
            )
            return
        }
        val value = pkg.findParam(8, 9).wearingValue() ?: return
        driver.putProperty(
            "state", null, "in_ear=$value\nin_ear_left=\nin_ear_right=",
            extendGroup = true,
        )
    }

    private fun ByteArray.wearingValue(): Boolean? = when (singleOrNull()?.toInt()) {
        0 -> false
        1 -> true
        else -> null
    }
}

internal fun combinedWearing(left: Boolean?, right: Boolean?): Boolean? = when {
    left == true || right == true -> true
    left == false && right == false -> false
    else -> null
}

class LogsHandler : HuaweiDeviceHandler {
    override val id = "drop_logs"
    override val commandIds = emptyList<ByteArray>()
    override val ignoreCommandIds = listOf(HuaweiCommandCatalog.logs.readCommand)
    override val capabilities = listOf(HuaweiCapability.LOGS)
}
