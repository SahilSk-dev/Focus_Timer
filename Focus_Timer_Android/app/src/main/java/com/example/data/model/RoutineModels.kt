package com.example.data.model

import androidx.compose.ui.graphics.Color

enum class RoutineMode(val id: String, val label: String, val subtitle: String) {
    SCHOOL_DAY("school", "School Day", "Mon–Sat · 6h self-study"),
    HOLIDAY("holiday", "Holiday", "8h academic + 1h 15m coding"),
    SUNDAY("sunday", "Sunday", "Weekly mock test & error log");

    companion object {
        fun fromId(id: String?): RoutineMode =
            entries.find { it.id.equals(id, ignoreCase = true) } ?: SCHOOL_DAY
    }
}

enum class RoutineCategory(val badge: String, val accent: Color) {
    CORE_STUDY("CORE STUDY", Color(0xFFF59E0B)),     // Amber-Gold
    LIGHT_STUDY("STUDY", Color(0xFF10B981)),         // Emerald
    CODING("PYTHON / SKILL", Color(0xFF8B5CF6)),     // Violet
    HEALTH_NAP("NAP / HEALTH", Color(0xFF0EA5E9)),   // Sky Blue
    SCHOOL("SCHOOL", Color(0xFFEC4899)),             // Pink-Rose
    SLEEP("SLEEP", Color(0xFF6366F1)),               // Indigo
    ROUTINE("ROUTINE", Color(0xFF94A3B8))            // Slate
}

data class RoutineSlot(
    val id: String,
    val mode: RoutineMode,
    val hour: Int,
    val minute: Int,
    val endTimeLabel: String,
    val title: String,
    val note: String,
    val subjectTag: String? = null,
    val durationMinutes: Int = 0,
    val enabled: Boolean = true,
    val alarmRequestCode: Int
) {
    val totalMinutesOfDay: Int get() = hour * 60 + minute

    fun category(): RoutineCategory {
        val t = title.lowercase()
        return when {
            t.contains("sleep") -> RoutineCategory.SLEEP
            t.contains("python") || t.contains("coding") || t.contains("skill") -> RoutineCategory.CODING
            t.contains("school") && !t.contains("revision") && !t.contains("prep") -> RoutineCategory.SCHOOL
            t.contains("math") || t.contains("physical science") || t.contains("p.sc") || t.contains("mock test") -> RoutineCategory.CORE_STUDY
            durationMinutes > 0 || t.contains("revision") || t.contains("recall") || t.contains("english") || t.contains("bengali") || t.contains("error") || t.contains("buffer") -> RoutineCategory.LIGHT_STUDY
            t.contains("nap") || t.contains("exercise") || t.contains("walk") || t.contains("rest") -> RoutineCategory.HEALTH_NAP
            else -> RoutineCategory.ROUTINE
        }
    }

    fun formattedTime(): String {
        val amPm = if (hour < 12) "AM" else "PM"
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format(java.util.Locale.US, "%02d:%02d %s", h12, minute, amPm)
    }
}

object RoutineDefaults {
    fun buildDefaultSlots(): List<RoutineSlot> = listOf(
        // ==================== SCHOOL DAY (Mon-Sat · 6 hrs self-study) ====================
        RoutineSlot("sch_1", RoutineMode.SCHOOL_DAY, 5, 0, "05:15 AM", "Wake up & Fresh", "Cold water · 0 min screen", null, 0, true, 5001),
        RoutineSlot("sch_2", RoutineMode.SCHOOL_DAY, 5, 15, "07:15 AM", "Mathematics", "2 hrs (55m + 10m break + 55m) · High Load", "Math", 120, true, 5002),
        RoutineSlot("sch_3", RoutineMode.SCHOOL_DAY, 7, 15, "08:30 AM", "Physical Science", "1h 15m · Concepts & formula derivations", "Physical Science", 75, true, 5003),
        RoutineSlot("sch_4", RoutineMode.SCHOOL_DAY, 8, 30, "10:00 AM", "Bath, Breakfast & 15m Pre-read", "Prep bag & skim today's school chapter", null, 0, true, 5004),
        RoutineSlot("sch_5", RoutineMode.SCHOOL_DAY, 10, 0, "04:30 PM", "Leave for School (10:40 Bell)", "Leave 10:00–10:25 AM · School 10:40 AM–04:30 PM", null, 0, true, 5005),
        RoutineSlot("sch_6", RoutineMode.SCHOOL_DAY, 16, 45, "05:15 PM", "Return & Power Nap (20m)", "Wash up & brain reset after school", null, 0, true, 5006),
        RoutineSlot("sch_7", RoutineMode.SCHOOL_DAY, 17, 15, "05:45 PM", "Exercise / Walk & Snack", "Screen-free recovery", null, 0, true, 5007),
        RoutineSlot("sch_8", RoutineMode.SCHOOL_DAY, 17, 45, "07:15 PM", "School Revision & Homework", "1h 30m · Active Recall", null, 90, true, 5008),
        RoutineSlot("sch_9", RoutineMode.SCHOOL_DAY, 19, 30, "08:45 PM", "Light Subject Rotation", "1h 15m · English / Bengali / History / Geo / L.Sc", "English", 75, true, 5009),
        RoutineSlot("sch_10", RoutineMode.SCHOOL_DAY, 20, 45, "09:15 PM", "Dinner", "Family time", null, 0, true, 5010),
        RoutineSlot("sch_11", RoutineMode.SCHOOL_DAY, 21, 15, "09:45 PM", "Self-Check, Error Log & Plan", "Zeigarnik stop & tomorrow's target", null, 0, true, 5011),
        RoutineSlot("sch_12", RoutineMode.SCHOOL_DAY, 21, 45, "05:00 AM", "Sleep (7 Hours)", "Sleep consolidation · No phone/laptop in bed", null, 0, true, 5012),

        // ==================== HOLIDAY (Non-School Weekday · 8h Academic + 1h 15m Coding) ====================
        RoutineSlot("hol_1", RoutineMode.HOLIDAY, 5, 0, "05:15 AM", "Wake up & Fresh", "0 min screen", null, 0, true, 5101),
        RoutineSlot("hol_2", RoutineMode.HOLIDAY, 5, 15, "07:30 AM", "Mathematics", "2h 15m (60m + 15m break + 60m) · Peak Focus", "Math", 135, true, 5102),
        RoutineSlot("hol_3", RoutineMode.HOLIDAY, 7, 30, "08:30 AM", "Breakfast & Bath", "Morning break", null, 0, true, 5103),
        RoutineSlot("hol_4", RoutineMode.HOLIDAY, 8, 30, "10:15 AM", "Physical Science", "1h 45m · Deep Concept", "Physical Science", 105, true, 5104),
        RoutineSlot("hol_5", RoutineMode.HOLIDAY, 10, 30, "12:00 PM", "English (Grammar & Writing)", "1h 30m · Skill Switch", "English", 90, true, 5105),
        RoutineSlot("hol_6", RoutineMode.HOLIDAY, 12, 0, "01:00 PM", "Bengali / History / Geo / L.Sc", "1 hr · Daily rotation", "Bengali", 60, true, 5106),
        RoutineSlot("hol_7", RoutineMode.HOLIDAY, 13, 0, "02:15 PM", "Lunch & Power Nap (20–30m)", "Memory recovery", null, 0, true, 5107),
        RoutineSlot("hol_8", RoutineMode.HOLIDAY, 14, 15, "03:30 PM", "Personal Skill: Python / Coding", "1h 15m · Logic building & practice", null, 75, true, 5108),
        RoutineSlot("hol_9", RoutineMode.HOLIDAY, 15, 30, "05:00 PM", "Offline Rest & Free Time", "No Shorts / Reels", null, 0, false, 5109),
        RoutineSlot("hol_10", RoutineMode.HOLIDAY, 17, 0, "06:00 PM", "Exercise / Outdoor Walk", "Screen-free", null, 0, true, 5110),
        RoutineSlot("hol_11", RoutineMode.HOLIDAY, 18, 0, "07:30 PM", "Active Recall & Problem Solving", "1h 30m · Closed-book verification", null, 90, true, 5111),
        RoutineSlot("hol_12", RoutineMode.HOLIDAY, 20, 30, "09:00 PM", "Dinner", "Family time", null, 0, true, 5112),
        RoutineSlot("hol_13", RoutineMode.HOLIDAY, 21, 0, "09:45 PM", "Error Log & Next Day Plan", "Review mistakes & set tomorrow's targets", null, 45, true, 5113),
        RoutineSlot("hol_14", RoutineMode.HOLIDAY, 21, 50, "05:00 AM", "Sleep (7 Hours)", "No devices in bed", null, 0, true, 5114),

        // ==================== SUNDAY REVISION ====================
        RoutineSlot("sun_1", RoutineMode.SUNDAY, 5, 30, "06:00 AM", "Wake up & Fresh", "Sunday recovery start", null, 0, true, 5201),
        RoutineSlot("sun_2", RoutineMode.SUNDAY, 6, 0, "08:30 AM", "Weekly Math Mock Test & Revision", "No new chapters · test & review", "Math", 150, true, 5202),
        RoutineSlot("sun_3", RoutineMode.SUNDAY, 8, 30, "09:30 AM", "Breakfast & Rest", "Morning break", null, 0, true, 5203),
        RoutineSlot("sun_4", RoutineMode.SUNDAY, 9, 30, "12:00 PM", "P.Sc & English Revision + Errors", "Analyze mistakes from last 6 days", "Physical Science", 150, true, 5204),
        RoutineSlot("sun_5", RoutineMode.SUNDAY, 12, 0, "01:00 PM", "Buffer Slot", "Finish incomplete weak topics", null, 60, true, 5205),
        RoutineSlot("sun_6", RoutineMode.SUNDAY, 13, 0, "05:00 PM", "Lunch & Device-Free Rest", "Deep recovery", null, 0, false, 5206),
        RoutineSlot("sun_7", RoutineMode.SUNDAY, 17, 0, "06:00 PM", "Walk & Refresh", "Light movement", null, 0, false, 5207),
        RoutineSlot("sun_8", RoutineMode.SUNDAY, 18, 0, "08:00 PM", "Weekly Error Fix & Micro-Targets", "Plan next week's study targets", null, 120, true, 5208),
        RoutineSlot("sun_9", RoutineMode.SUNDAY, 21, 45, "05:00 AM", "Sleep (for Monday 5 AM)", "Early rest for Monday morning", null, 0, true, 5209)
    )
}
