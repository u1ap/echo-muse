package jp.nuits.echomuse.service

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class SwitchBotDevice(
    val deviceId: String,
    val name: String,
    val deviceType: String,
)

data class SwitchBotRoomReading(
    val deviceId: String,
    val name: String,
    val deviceType: String,
    val temperature: Double?,
    val humidity: Int?,
    val co2: Int?,
    val battery: Int?,
)

data class SwitchBotSnapshot(
    val rooms: List<SwitchBotRoomReading>,
    val updatedAt: String,
    val error: String? = null,
)

/**
 * Minimal SwitchBot Open API v1.1 client for reading room temperature/humidity/CO2 sensors.
 */
object SwitchBotClient {
    private const val BASE_URL = "https://api.switch-bot.com/v1.1"
    private const val TIMEOUT_MS = 10_000
    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

    private val SENSOR_TYPES = setOf(
        "meter",
        "meterplus",
        "meter plus",
        "woiosensor",
        "meterpro",
        "meter pro",
        "meterpro(co2)",
        "meter pro(co2)",
        "hub 2",
        "hub2",
        "hub 3",
        "hub3",
    )

    internal fun isTemperatureSensorType(deviceType: String): Boolean {
        val norm = deviceType.trim().lowercase()
        return norm in SENSOR_TYPES || norm.contains("meter")
    }

    internal fun formatRoomName(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("(?:（温湿度計）|\\(温湿度計\\)|防水温湿度計|温湿度計)$"), "")
            .trim()
        return cleaned.ifEmpty { rawName.trim() }
    }

    /**
     * Applies optional `sourceNameOrId:DisplayName,...` configuration from local.properties:
     * matching devices are renamed and ordered first as specified; remaining devices follow
     * with automatic suffix cleanup.
     */
    internal fun applyRoomConfig(
        devices: List<SwitchBotDevice>,
        roomConfigSpec: String,
    ): List<SwitchBotDevice> {
        val entries = roomConfigSpec.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { entry ->
                val idx = entry.indexOf(':')
                if (idx <= 0) null
                else entry.substring(0, idx).trim() to entry.substring(idx + 1).trim()
            }
            .filter { (k, v) -> k.isNotEmpty() && v.isNotEmpty() }

        val remaining = devices.toMutableList()
        val ordered = mutableListOf<SwitchBotDevice>()
        for ((key, displayName) in entries) {
            val matchIdx = remaining.indexOfFirst { it.deviceId == key || it.name == key }
            if (matchIdx >= 0) {
                val dev = remaining.removeAt(matchIdx)
                ordered += dev.copy(name = displayName)
            }
        }
        for (dev in remaining) {
            ordered += dev.copy(name = formatRoomName(dev.name))
        }
        return ordered
    }

    internal fun computeSignature(token: String, secret: String, timestampMs: Long, nonce: String): String {
        val data = "$token$timestampMs$nonce".toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(data)
        return Base64.getEncoder().encodeToString(digest)
    }

    internal fun parseSensorDevices(jsonBody: String): List<SwitchBotDevice> {
        val root = JSONObject(jsonBody)
        val statusCode = root.optInt("statusCode", -1)
        if (statusCode != 100) {
            val msg = root.optString("message", "API error ($statusCode)")
            throw IllegalStateException("SwitchBot API error ($statusCode): $msg")
        }
        val body = root.optJSONObject("body") ?: return emptyList()
        val list = body.optJSONArray("deviceList") ?: return emptyList()
        val result = mutableListOf<SwitchBotDevice>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val id = item.optString("deviceId", "").trim()
            val name = item.optString("deviceName", "").trim()
            val type = item.optString("deviceType", "").trim()
            if (id.isNotEmpty() && isTemperatureSensorType(type)) {
                result += SwitchBotDevice(
                    deviceId = id,
                    name = name.ifEmpty { type },
                    deviceType = type,
                )
            }
        }
        return result
    }

    internal fun parseStatusReading(device: SwitchBotDevice, jsonBody: String): SwitchBotRoomReading {
        val root = JSONObject(jsonBody)
        val statusCode = root.optInt("statusCode", -1)
        if (statusCode != 100) {
            val msg = root.optString("message", "API error ($statusCode)")
            throw IllegalStateException("SwitchBot status error ($statusCode): $msg")
        }
        val body = root.optJSONObject("body") ?: JSONObject()
        val temp = if (body.has("temperature") && !body.isNull("temperature")) {
            body.optDouble("temperature").takeIf { !it.isNaN() }
        } else null
        val hum = if (body.has("humidity") && !body.isNull("humidity")) {
            body.optInt("humidity")
        } else null
        val co2 = if (body.has("CO2") && !body.isNull("CO2")) {
            body.optInt("CO2").takeIf { it > 0 }
        } else null
        val bat = if (body.has("battery") && !body.isNull("battery")) {
            body.optInt("battery").takeIf { it in 0..100 }
        } else null
        return SwitchBotRoomReading(
            deviceId = device.deviceId,
            name = device.name,
            deviceType = device.deviceType,
            temperature = temp,
            humidity = hum,
            co2 = co2,
            battery = bat,
        )
    }

    private fun getJson(path: String, token: String, secret: String): String {
        val t = System.currentTimeMillis()
        val nonce = UUID.randomUUID().toString()
        val sign = computeSignature(token, secret, t, nonce)
        val conn = (URL("$BASE_URL$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Authorization", token)
            setRequestProperty("sign", sign)
            setRequestProperty("t", t.toString())
            setRequestProperty("nonce", nonce)
            setRequestProperty("Content-Type", "application/json; charset=utf8")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: ${body.take(120)}")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    fun fetchSnapshot(
        token: String,
        secret: String,
        cachedDevices: List<SwitchBotDevice>? = null,
        roomConfigSpec: String = "",
    ): Pair<List<SwitchBotDevice>, SwitchBotSnapshot> {
        val rawDevices = cachedDevices?.takeIf { it.isNotEmpty() }
            ?: parseSensorDevices(getJson("/devices", token, secret))
        val configuredDevices = applyRoomConfig(rawDevices, roomConfigSpec)
        val rooms = configuredDevices.mapNotNull { dev ->
            try {
                parseStatusReading(dev, getJson("/devices/${dev.deviceId}/status", token, secret))
            } catch (_: Exception) {
                null
            }
        }
        val now = LocalTime.now().format(TIME_FMT)
        return rawDevices to SwitchBotSnapshot(rooms = rooms, updatedAt = now)
    }
}
