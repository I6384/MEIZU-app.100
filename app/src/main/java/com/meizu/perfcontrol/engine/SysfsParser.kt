package com.meizu.perfcontrol.engine

import com.meizu.perfcontrol.model.CpuClusterInfo
import com.meizu.perfcontrol.model.GpuInfo
import com.meizu.perfcontrol.model.TelemetrySnapshot
import com.meizu.perfcontrol.model.ThermalCategory
import com.meizu.perfcontrol.model.ThermalZoneReading

object SysfsParser {

    /**
     * Normalizes sysfs thermal temperature values to Celsius.
     * - Linux thermal_zone typically reports millidegrees (e.g. 45200 -> 45.2°C)
     * - Battery power_supply/temp typically reports tenths of a degree (e.g. 365 -> 36.5°C)
     * - Some drivers report raw degrees (e.g. 45 -> 45.0°C)
     */
    fun parseThermalTemp(raw: String, isBatteryTenths: Boolean = false): Float? {
        val value = raw.trim().toFloatOrNull() ?: return null
        if (value <= -100f || value > 200_000f) return null
        return when {
            isBatteryTenths -> if (value > 1000f) value / 1000f else value / 10f
            value >= 1000f -> value / 1000f
            value <= -1000f -> value / 1000f
            else -> value
        }
    }

    fun classifyThermalZone(type: String): ThermalCategory {
        val t = type.lowercase()
        return when {
            t.contains("battery") || t.contains("batt") -> ThermalCategory.BATTERY
            t.contains("gpu") || t.contains("gpuss") -> ThermalCategory.GPU
            t.contains("skin") || t.contains("xo-therm") || t.contains("quiet-therm") ||
                t.contains("shell") || t.contains("case") -> ThermalCategory.SKIN
            t.contains("cpu") || t.contains("apc") || t.contains("cpuss") -> ThermalCategory.CPU
            t.contains("soc") || t.contains("tsens") || t.contains("nsphvx") ||
                t.contains("ddr") -> ThermalCategory.SOC
            else -> ThermalCategory.OTHER
        }
    }

    fun inferClusterLabel(maxFreqKhz: Long, policyName: String): String {
        return when {
            maxFreqKhz >= 3_000_000L -> "Prime (X4) [$policyName]"
            maxFreqKhz >= 2_400_000L -> "Performance (A720) [$policyName]"
            maxFreqKhz > 0L -> "Efficiency (A520) [$policyName]"
            else -> policyName
        }
    }

    fun parseBatchedTelemetry(rawOutput: String, timestampMs: Long = System.currentTimeMillis()): TelemetrySnapshot {
        val sections = mutableMapOf<String, MutableList<String>>()
        var currentSection = ""

        rawOutput.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("===") && trimmed.endsWith("===")) {
                currentSection = trimmed.removePrefix("===").removeSuffix("===").trim()
                sections.putIfAbsent(currentSection, mutableListOf())
            } else if (currentSection.isNotEmpty() && trimmed.isNotEmpty()) {
                sections[currentSection]?.add(trimmed)
            }
        }

        // Parse Battery
        var batteryTempC = 0f
        sections["BATTERY"]?.forEach { line ->
            if (line.startsWith("temp=")) {
                batteryTempC = parseThermalTemp(line.removePrefix("temp="), isBatteryTenths = true) ?: 0f
            }
        }

        // Parse Thermal Zones
        // Format: zoneName|type|temp|mode
        val thermalZones = mutableListOf<ThermalZoneReading>()
        sections["THERMAL"]?.forEach { line ->
            val parts = line.split("|")
            if (parts.size >= 3) {
                val zoneName = parts[0]
                val type = parts[1].ifBlank { zoneName }
                val temp = parseThermalTemp(parts[2])
                val mode = parts.getOrNull(3)?.takeIf { it.isNotBlank() }
                if (temp != null && temp > -40f && temp < 150f) {
                    thermalZones.add(
                        ThermalZoneReading(
                            zoneName = zoneName,
                            type = type,
                            tempC = temp,
                            category = classifyThermalZone(type),
                            mode = mode
                        )
                    )
                }
            }
        }

        if (batteryTempC == 0f) {
            batteryTempC = thermalZones.firstOrNull { it.category == ThermalCategory.BATTERY }?.tempC ?: 0f
        }

        val socCandidates = thermalZones.filter {
            it.category == ThermalCategory.CPU || it.category == ThermalCategory.SOC
        }
        val socPeakTempC = (socCandidates.maxOfOrNull { it.tempC }
            ?: thermalZones.filter { it.category != ThermalCategory.BATTERY }.maxOfOrNull { it.tempC }
            ?: 0f)
        val gpuTempC = thermalZones.filter { it.category == ThermalCategory.GPU }.maxOfOrNull { it.tempC }
        val skinTempC = thermalZones.filter { it.category == ThermalCategory.SKIN }.maxOfOrNull { it.tempC }

        // Parse CPU Clusters
        // Format: policyName|related_cpus|cur|min|max|cpuinfo_min|cpuinfo_max|governor|avail_govs|avail_freqs
        val cpuClusters = mutableListOf<CpuClusterInfo>()
        sections["CPU"]?.forEach { line ->
            val p = line.split("|")
            if (p.size >= 8) {
                val policyName = p[0]
                val related = p[1]
                val cur = p[2].toLongOrNull() ?: 0L
                val min = p[3].toLongOrNull() ?: 0L
                val max = p[4].toLongOrNull() ?: 0L
                val hwMin = p[5].toLongOrNull() ?: min
                val hwMax = p[6].toLongOrNull() ?: max
                val gov = p[7]
                val availGovs = p.getOrNull(8)?.split(" ")?.filter { it.isNotBlank() } ?: emptyList()
                val availFreqs = p.getOrNull(9)?.split(" ")?.mapNotNull { it.toLongOrNull() }?.sorted() ?: emptyList()
                cpuClusters.add(
                    CpuClusterInfo(
                        policyName = policyName,
                        label = inferClusterLabel(hwMax, policyName),
                        relatedCpus = related,
                        curFreqKhz = cur,
                        minFreqKhz = min,
                        maxFreqKhz = max,
                        hardwareMinKhz = hwMin,
                        hardwareMaxKhz = hwMax,
                        governor = gov,
                        availableGovernors = availGovs,
                        availableFreqsKhz = availFreqs
                    )
                )
            }
        }

        // Parse GPU
        // Format: cur|min|max|governor|avail_govs|avail_freqs|throttling
        var gpuInfo: GpuInfo? = null
        sections["GPU"]?.firstOrNull()?.let { line ->
            val p = line.split("|")
            if (p.size >= 4) {
                val cur = p[0].toLongOrNull() ?: 0L
                val min = p[1].toLongOrNull() ?: 0L
                val max = p[2].toLongOrNull() ?: 0L
                val gov = p[3]
                val availGovs = p.getOrNull(4)?.split(" ")?.filter { it.isNotBlank() } ?: emptyList()
                val availFreqs = p.getOrNull(5)?.split(" ")?.mapNotNull { it.toLongOrNull() }?.sorted() ?: emptyList()
                val throttling = p.getOrNull(6)?.trim()?.let {
                    when (it) {
                        "1" -> true
                        "0" -> false
                        else -> null
                    }
                }
                gpuInfo = GpuInfo(
                    curFreqHz = cur,
                    minFreqHz = min,
                    maxFreqHz = max,
                    hardwareMinHz = availFreqs.firstOrNull() ?: min,
                    hardwareMaxHz = availFreqs.lastOrNull() ?: max,
                    governor = gov,
                    availableGovernors = availGovs,
                    availableFreqsHz = availFreqs,
                    throttlingEnabled = throttling
                )
            }
        }

        return TelemetrySnapshot(
            timestampMs = timestampMs,
            batteryTempC = batteryTempC,
            socPeakTempC = socPeakTempC,
            gpuTempC = gpuTempC,
            skinTempC = skinTempC,
            thermalZones = thermalZones.sortedByDescending { it.tempC },
            cpuClusters = cpuClusters.sortedBy { it.hardwareMaxKhz },
            gpu = gpuInfo,
            isSimulated = false
        )
    }
}
