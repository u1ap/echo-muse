package jp.nuits.echomuse.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchBotClientTest {
    @Test fun computesDeterministicHmacSha256Signature() {
        val sig1 = SwitchBotClient.computeSignature("tok", "sec", 1700000000000L, "nonce-1")
        val sig2 = SwitchBotClient.computeSignature("tok", "sec", 1700000000000L, "nonce-1")
        assertEquals(sig1, sig2)
        assertTrue(sig1.isNotBlank())
    }

    @Test fun filtersTemperatureSensorDevices() {
        val json = """
            {
              "statusCode": 100,
              "message": "success",
              "body": {
                "deviceList": [
                  {"deviceId": "d1", "deviceName": "リビング", "deviceType": "Hub 2"},
                  {"deviceId": "d2", "deviceName": "寝室", "deviceType": "MeterPlus"},
                  {"deviceId": "d3", "deviceName": "書斎", "deviceType": "MeterPro(CO2)"},
                  {"deviceId": "d4", "deviceName": "ベランダ", "deviceType": "WoIOSensor"},
                  {"deviceId": "d5", "deviceName": "玄関ロック", "deviceType": "Smart Lock"}
                ]
              }
            }
        """.trimIndent()
        val devices = SwitchBotClient.parseSensorDevices(json)
        assertEquals(listOf("d1", "d2", "d3", "d4"), devices.map { it.deviceId })
        assertEquals(listOf("リビング", "寝室", "書斎", "ベランダ"), devices.map { it.name })
        assertFalse(SwitchBotClient.isTemperatureSensorType("Smart Lock"))
        assertTrue(SwitchBotClient.isTemperatureSensorType("Meter"))
    }

    @Test fun parsesRoomStatusWithAndWithoutOptionalFields() {
        val co2Dev = SwitchBotDevice("d3", "書斎", "MeterPro(CO2)")
        val co2Json = """
            {
              "statusCode": 100,
              "message": "success",
              "body": {
                "temperature": 23.4,
                "humidity": 48,
                "CO2": 720,
                "battery": 92
              }
            }
        """.trimIndent()
        val r1 = SwitchBotClient.parseStatusReading(co2Dev, co2Json)
        assertEquals(23.4, r1.temperature!!, 0.001)
        assertEquals(48, r1.humidity)
        assertEquals(720, r1.co2)
        assertEquals(92, r1.battery)

        val hubDev = SwitchBotDevice("d1", "リビング", "Hub 2")
        val hubJson = """
            {
              "statusCode": 100,
              "message": "success",
              "body": {
                "temperature": 21.0,
                "humidity": 55
              }
            }
        """.trimIndent()
        val r2 = SwitchBotClient.parseStatusReading(hubDev, hubJson)
        assertEquals(21.0, r2.temperature!!, 0.001)
        assertEquals(55, r2.humidity)
        assertNull(r2.co2)
        assertNull(r2.battery)
    }

    @Test fun renamesAndOrdersRoomsAccordingToConfig() {
        val devices = listOf(
            SwitchBotDevice("1", "CO2センサー（温湿度計）", "MeterPro(CO2)"),
            SwitchBotDevice("2", "寝室温湿度計", "Meter"),
            SwitchBotDevice("3", "ランドリー温湿度計", "Meter"),
            SwitchBotDevice("4", "ガレージ温湿度計", "Meter"),
            SwitchBotDevice("5", "リビング温湿度計", "Meter"),
            SwitchBotDevice("6", "玄関温湿度計", "Meter"),
        )
        val spec = "リビング温湿度計:リビング,ランドリー温湿度計:ランドリー,ガレージ温湿度計:ガレージ,CO2センサー（温湿度計）:仕事部屋,寝室温湿度計:寝室"
        val result = SwitchBotClient.applyRoomConfig(devices, spec)
        assertEquals(
            listOf("リビング", "ランドリー", "ガレージ", "仕事部屋", "寝室", "玄関"),
            result.map { it.name },
        )
    }
}
