package com.meizu.perfcontrol.engine

import com.meizu.perfcontrol.model.ThermalCategory
import org.junit.Assert.assertEquals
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
    fun parseProcStatAndGpuBusy_parsesCorrectly() {
        val stat = SysfsParser.parseProcStatCpuLine("cpu  1000 100 300 8000 200 50 50 0 0 0")
        assertEquals(9700L to 8200L, stat)

        assertEquals(25, SysfsParser.parseGpuBusy("  2500   10000 "))
        assertNull(SysfsParser.parseGpuBusy("0 0"))
    }

    @Test
    fun formatGbAndPercent_computesCorrectly() {
        val gb12 = 12L * 1024L * 1024L * 1024L
        val gb6 = 6L * 1024L * 1024L * 1024L
        assertEquals("6.0 GB", SysfsParser.formatGb(gb6))
        assertEquals(50, SysfsParser.formatPercent(gb6, gb12))
        assertEquals("512 B/s", SysfsParser.formatSpeed(512L))
        assertEquals("2.0 KB/s", SysfsParser.formatSpeed(2048L))
        assertEquals("1.50 MB/s", SysfsParser.formatSpeed(1572864L))
    }
}
