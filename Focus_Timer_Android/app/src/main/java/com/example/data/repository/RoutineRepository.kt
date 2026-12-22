package com.example.data.repository

import android.content.Context
import com.example.alarm.AlarmHelper
import com.example.data.model.RoutineDefaults
import com.example.data.model.RoutineMode
import com.example.data.model.RoutineSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class RoutineRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("focus_routine_prefs", Context.MODE_PRIVATE)

    private val _activeMode = MutableStateFlow(loadMode())
    val activeMode: StateFlow<RoutineMode> = _activeMode.asStateFlow()

    private val _alarmsEnabled = MutableStateFlow(prefs.getBoolean(KEY_ALARMS_ENABLED, true))
    val alarmsEnabled: StateFlow<Boolean> = _alarmsEnabled.asStateFlow()

    private val _slots = MutableStateFlow(loadSlots())
    val slots: StateFlow<List<RoutineSlot>> = _slots.asStateFlow()

    private fun loadMode(): RoutineMode {
        return RoutineMode.fromId(prefs.getString(KEY_ACTIVE_MODE, RoutineMode.SCHOOL_DAY.id))
    }

    private fun loadSlots(): List<RoutineSlot> {
        val raw = prefs.getString(KEY_SLOTS_JSON, null)
        val savedVersion = prefs.getInt(KEY_DEFAULTS_VERSION, 1)
        if (raw.isNullOrBlank()) {
            val defaults = RoutineDefaults.buildDefaultSlots()
            saveSlots(defaults)
            prefs.edit().putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION).apply()
            return defaults
        }
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<RoutineSlot>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    RoutineSlot(
                        id = obj.getString("id"),
                        mode = RoutineMode.fromId(obj.optString("mode")),
                        hour = obj.optInt("hour", 6).coerceIn(0, 23),
                        minute = obj.optInt("minute", 0).coerceIn(0, 59),
                        endTimeLabel = obj.optString("endTimeLabel", ""),
                        title = obj.optString("title", "Study Block"),
                        note = obj.optString("note", ""),
                        subjectTag = obj.optString("subjectTag", "").ifBlank { null },
                        durationMinutes = obj.optInt("durationMinutes", 0).coerceAtLeast(0),
                        enabled = obj.optBoolean("enabled", true),
                        alarmRequestCode = obj.optInt("alarmRequestCode", 5000 + i)
                    )
                )
            }
            if (list.isEmpty()) {
                RoutineDefaults.buildDefaultSlots()
            } else if (savedVersion < CURRENT_DEFAULTS_VERSION) {
                val defaultsById = RoutineDefaults.buildDefaultSlots().associateBy { it.id }
                val migrated = list.map { slot ->
                    if (slot.id in setOf("sch_4", "sch_5", "sch_6")) {
                        defaultsById[slot.id]?.copy(enabled = slot.enabled) ?: slot
                    } else slot
                }.sortedBy { it.totalMinutesOfDay }
                saveSlots(migrated)
                prefs.edit().putInt(KEY_DEFAULTS_VERSION, CURRENT_DEFAULTS_VERSION).apply()
                migrated
            } else {
                list.sortedBy { it.totalMinutesOfDay }
            }
        } catch (_: Exception) {
            RoutineDefaults.buildDefaultSlots()
        }
    }

    private fun saveSlots(list: List<RoutineSlot>) {
        val arr = JSONArray()
        list.forEach { slot ->
            val obj = JSONObject().apply {
                put("id", slot.id)
                put("mode", slot.mode.id)
                put("hour", slot.hour)
                put("minute", slot.minute)
                put("endTimeLabel", slot.endTimeLabel)
                put("title", slot.title)
                put("note", slot.note)
                put("subjectTag", slot.subjectTag ?: "")
                put("durationMinutes", slot.durationMinutes)
                put("enabled", slot.enabled)
                put("alarmRequestCode", slot.alarmRequestCode)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_SLOTS_JSON, arr.toString()).apply()
    }

    fun setActiveMode(mode: RoutineMode) {
        _activeMode.value = mode
        prefs.edit().putString(KEY_ACTIVE_MODE, mode.id).apply()
        syncAlarms()
    }

    fun setAlarmsEnabled(enabled: Boolean) {
        _alarmsEnabled.value = enabled
        prefs.edit().putBoolean(KEY_ALARMS_ENABLED, enabled).apply()
        syncAlarms()
    }

    fun toggleSlotEnabled(slotId: String) {
        val updated = _slots.value.map {
            if (it.id == slotId) it.copy(enabled = !it.enabled) else it
        }
        _slots.value = updated
        saveSlots(updated)
        syncAlarms()
    }

    fun upsertSlot(slot: RoutineSlot) {
        val existing = _slots.value.toMutableList()
        val idx = existing.indexOfFirst { it.id == slot.id }
        if (idx >= 0) {
            existing[idx] = slot
        } else {
            existing.add(slot)
        }
        val sorted = existing.sortedBy { it.totalMinutesOfDay }
        _slots.value = sorted
        saveSlots(sorted)
        syncAlarms()
    }

    fun deleteSlot(slotId: String) {
        val target = _slots.value.find { it.id == slotId }
        if (target != null) {
            AlarmHelper.cancelRoutineAlarm(context, target.alarmRequestCode)
        }
        val updated = _slots.value.filterNot { it.id == slotId }
        _slots.value = updated
        saveSlots(updated)
        syncAlarms()
    }

    fun resetToDefaults() {
        _slots.value.forEach { AlarmHelper.cancelRoutineAlarm(context, it.alarmRequestCode) }
        val defaults = RoutineDefaults.buildDefaultSlots()
        _slots.value = defaults
        saveSlots(defaults)
        syncAlarms()
    }

    fun nextRequestCode(): Int {
        val maxCode = _slots.value.maxOfOrNull { it.alarmRequestCode } ?: 5300
        return (maxCode + 1).coerceAtLeast(5301)
    }

    fun syncAlarms() {
        val all = _slots.value
        // Cancel all first to ensure clean state across mode switches
        all.forEach { AlarmHelper.cancelRoutineAlarm(context, it.alarmRequestCode) }
        if (!_alarmsEnabled.value) return

        val mode = _activeMode.value
        all.filter { it.mode == mode && it.enabled }.forEach { slot ->
            AlarmHelper.scheduleRoutineAlarm(context, slot)
        }
    }

    companion object {
        private const val KEY_ACTIVE_MODE = "active_routine_mode"
        private const val KEY_ALARMS_ENABLED = "routine_alarms_enabled"
        private const val KEY_SLOTS_JSON = "routine_slots_json"
        private const val KEY_DEFAULTS_VERSION = "routine_defaults_version"
        private const val CURRENT_DEFAULTS_VERSION = 2
    }
}
