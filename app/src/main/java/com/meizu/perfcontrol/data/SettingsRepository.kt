package com.meizu.perfcontrol.data

import android.content.Context
import com.meizu.perfcontrol.model.CustomCommand
import com.meizu.perfcontrol.model.PerfProfile
import com.meizu.perfcontrol.model.ThermalGuardConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("meizu_perf_control", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun loadThermalGuardConfig(): ThermalGuardConfig {
        val raw = prefs.getString(KEY_GUARD_CONFIG, null) ?: return ThermalGuardConfig()
        return runCatching { json.decodeFromString<ThermalGuardConfig>(raw) }
            .getOrDefault(ThermalGuardConfig())
    }

    fun saveThermalGuardConfig(config: ThermalGuardConfig) {
        prefs.edit().putString(KEY_GUARD_CONFIG, json.encodeToString(config)).apply()
    }

    fun loadCustomCommands(): List<CustomCommand> {
        val raw = prefs.getString(KEY_CUSTOM_COMMANDS, null) ?: return defaultCommands()
        return runCatching { json.decodeFromString<List<CustomCommand>>(raw) }
            .getOrDefault(defaultCommands())
    }

    fun saveCustomCommands(commands: List<CustomCommand>) {
        prefs.edit().putString(KEY_CUSTOM_COMMANDS, json.encodeToString(commands)).apply()
    }

    fun loadDryRun(): Boolean = prefs.getBoolean(KEY_DRY_RUN, false)
    fun saveDryRun(enabled: Boolean) = prefs.edit().putBoolean(KEY_DRY_RUN, enabled).apply()

    fun loadLastProfile(): PerfProfile {
        val name = prefs.getString(KEY_LAST_PROFILE, PerfProfile.STOCK.name)
        return runCatching { PerfProfile.valueOf(name ?: PerfProfile.STOCK.name) }
            .getOrDefault(PerfProfile.STOCK)
    }

    fun saveLastProfile(profile: PerfProfile) {
        prefs.edit().putString(KEY_LAST_PROFILE, profile.name).apply()
    }

    private fun defaultCommands(): List<CustomCommand> = listOf(
        CustomCommand(
            id = "preset_thermal_status",
            name = "ThermalService 状態確認",
            command = "dumpsys thermalservice | grep -E 'Thermal Status|Hal'",
            attachedProfile = null,
            enabled = true
        ),
        CustomCommand(
            id = "preset_flyme_perf",
            name = "Flyme 固定パフォーマンスモード有効化",
            command = "cmd power set-fixed-performance-mode-enabled true",
            attachedProfile = PerfProfile.EXTREME,
            enabled = true
        ),
        CustomCommand(
            id = "preset_disable_thermal_override",
            name = "Android ThermalService 制限解除",
            command = "cmd thermalservice override-status 0",
            attachedProfile = PerfProfile.EXTREME,
            enabled = true
        )
    )

    companion object {
        private const val KEY_GUARD_CONFIG = "guard_config"
        private const val KEY_CUSTOM_COMMANDS = "custom_commands"
        private const val KEY_DRY_RUN = "dry_run"
        private const val KEY_LAST_PROFILE = "last_profile"
    }
}
