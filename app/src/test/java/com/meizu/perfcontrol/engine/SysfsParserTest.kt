package com.meizu.perfcontrol.engine

import com.meizu.perfcontrol.model.ThermalCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SysfsParserTest {

    @Test
    fun parseThermalTemp_handlesMillidegreesAndTenths() {
        assertEquals(45.2f, SysfsParser.parseThermalTemp("45200")!!, 0.01f)
        assertEquals(36.5f, SysfsParser.parseThermalTemp("365", isBatteryTenths = true)!!, 0.01f)
        assertEquals(38.0f, SysfsParser.parseThermalTemp("38")!!, 0.01f)
        assertNull(SysfsParser.parseThermalTemp("not_a_number"))
    }

    @Test
    fun classifyThermalZone_categorizesCorrectly() {
        assertEquals(ThermalCategory.CPU, SysfsParser.classifyThermalZone("cpu-1-0-usr"))
        assertEquals(ThermalCategory.GPU, SysfsParser.classifyThermalZone("gpuss-0-usr"))
        assertEquals(ThermalCategory.BATTERY, SysfsParser.classifyThermalZone("battery"))
        assertEquals(ThermalCategory.SKIN, SysfsParser.classifyThermalZone("xo-therm-adc"))
        assertEquals(ThermalCategory.SOC, SysfsParser.classifyThermalZone("socd"))
    }

    @Test
    fun parseBatchedTelemetry_parsesFullSnapshot() {
        val sample = """
            ===BATTERY===
            temp=395
            ===THERMAL===
            thermal_zone0|cpu-1-0-usr|78400|enabled
            thermal_zone12|gpuss-0-usr|66200|enabled
            thermal_zone30|xo-therm-adc|41000|enabled
            ===CPU===
            policy0|0 1|1516800|307200|2265600|307200|2265600|schedutil|schedutil performance|307200 1516800 2265600
            policy7|7|3302400|691200|3302400|691200|3302400|performance|schedutil performance|691200 3302400
            ===GPU===
            680000000|220000000|903000000|msm-adreno-tz|msm-adreno-tz performance|220000000 680000000 903000000|0
        """.trimIndent()

        val snap = SysfsParser.parseBatchedTelemetry(sample, timestampMs = 1000L)
        assertEquals(39.5f, snap.batteryTempC, 0.01f)
        assertEquals(78.4f, snap.socPeakTempC, 0.01f)
        assertEquals(66.2f, snap.gpuTempC!!, 0.01f)
        assertEquals(41.0f, snap.skinTempC!!, 0.01f)
        assertEquals(2, snap.cpuClusters.size)
        assertEquals("Prime (X4) [policy7]", snap.cpuClusters[1].label)
        assertNotNull(snap.gpu)
        assertEquals(false, snap.gpu!!.throttlingEnabled)
    }
}
