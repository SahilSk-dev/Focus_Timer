package com.example.data.model

enum class RoutineMode(val id: String, val label: String, val subtitle: String) {
    SCHOOL_DAY("school", "School Day", "Mon–Sat · 4h 15m self-study"),
    HOLIDAY("holiday", "Holiday", "Non-school day · 6h 45m self-study"),
    SUNDAY("sunday", "Sunday", "Weekly revision & error log");

    companion object {
        fun fromId(id: String?): RoutineMode =
            entries.find { it.id.equals(id, ignoreCase = true) } ?: SCHOOL_DAY
    }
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
        // ==================== SCHOOL DAY (Mon-Sat) ====================
        RoutineSlot("sch_1", RoutineMode.SCHOOL_DAY, 5, 0, "05:20 AM", "Wake up & Fresh", "Cold water · 0 min screen", null, 0, true, 5001),
        RoutineSlot("sch_2", RoutineMode.SCHOOL_DAY, 5, 20, "07:00 AM", "Mathematics", "High Load: 2x 45m sessions (10m break)", "Math", 90, true, 5002),
        RoutineSlot("sch_3", RoutineMode.SCHOOL_DAY, 7, 0, "08:00 AM", "Physical Science", "Medium-High: Concepts & formula derivations", "Physical Science", 60, true, 5003),
        RoutineSlot("sch_4", RoutineMode.SCHOOL_DAY, 8, 0, "09:45 AM", "Bath, Breakfast & 15m Pre-read", "Prep bag & skim today's school chapter headings/formulas", null, 0, true, 5004),
        RoutineSlot("sch_5", RoutineMode.SCHOOL_DAY, 10, 0, "04:30 PM", "Leave for School (10:40 Bell)", "Leave 10:00–10:25 AM · School 10:40 AM–04:30 PM", null, 0, true, 5005),
        RoutineSlot("sch_6", RoutineMode.SCHOOL_DAY, 16, 45, "05:30 PM", "Return & Power Nap (15–20m)", "Wash up & brain reset after school", null, 0, true, 5006),
        RoutineSlot("sch_7", RoutineMode.SCHOOL_DAY, 17, 30, "06:15 PM", "Exercise / Walk & Snack", "Screen-free physical recovery", null, 0, true, 5007),
        RoutineSlot("sch_8", RoutineMode.SCHOOL_DAY, 18, 15, "07:30 PM", "School Revision & Homework", "Active Recall: write key points from memory", null, 75, true, 5008),
        RoutineSlot("sch_9", RoutineMode.SCHOOL_DAY, 19, 40, "09:00 PM", "Light Subject Rotation", "Interleaving: English / Bengali / History / Geo / L.Sc", "English", 80, true, 5009),
        RoutineSlot("sch_10", RoutineMode.SCHOOL_DAY, 21, 0, "09:30 PM", "Dinner", "Family time", null, 0, true, 5010),
        RoutineSlot("sch_11", RoutineMode.SCHOOL_DAY, 21, 30, "09:50 PM", "Self-Check & Tomorrow's Plan", "Write targets, pack bag & Zeigarnik stop", null, 0, true, 5011),
        RoutineSlot("sch_12", RoutineMode.SCHOOL_DAY, 21, 50, "05:00 AM", "Sleep (7 Hours)", "Sleep consolidation · No phone/laptop in bed", null, 0, true, 5012),

        // ==================== HOLIDAY (Non-School Weekday) ====================
        RoutineSlot("hol_1", RoutineMode.HOLIDAY, 5, 0, "05:20 AM", "Wake up & Fresh", "0 min screen", null, 0, true, 5101),
        RoutineSlot("hol_2", RoutineMode.HOLIDAY, 5, 20, "07:20 AM", "Mathematics", "Peak Focus: 2 hrs (45+10+45+20)", "Math", 120, true, 5102),
        RoutineSlot("hol_3", RoutineMode.HOLIDAY, 7, 20, "08:30 AM", "Breakfast & Bath", "Morning break", null, 0, true, 5103),
        RoutineSlot("hol_4", RoutineMode.HOLIDAY, 8, 30, "10:00 AM", "Physical Science", "Deep Concept: 1.5 hrs", "Physical Science", 90, true, 5104),
        RoutineSlot("hol_5", RoutineMode.HOLIDAY, 10, 15, "11:30 AM", "English (Grammar & Writing)", "Skill Switch: 1h 15m", "English", 75, true, 5105),
        RoutineSlot("hol_6", RoutineMode.HOLIDAY, 11, 30, "01:00 PM", "Bengali / History / Geo / L.Sc", "Low-Medium Load: 1.5 hrs", "Bengali", 90, true, 5106),
        RoutineSlot("hol_7", RoutineMode.HOLIDAY, 13, 0, "02:30 PM", "Lunch & Power Nap (20–30m)", "Memory recovery", null, 0, true, 5107),
        RoutineSlot("hol_8", RoutineMode.HOLIDAY, 14, 30, "05:00 PM", "Offline Recovery / Personal Skill", "No Shorts / Reels", null, 0, true, 5108),
        RoutineSlot("hol_9", RoutineMode.HOLIDAY, 17, 0, "06:00 PM", "Exercise / Walk", "Screen-free", null, 0, true, 5109),
        RoutineSlot("hol_10", RoutineMode.HOLIDAY, 18, 0, "07:30 PM", "Active Recall & Practice", "1.5 hrs closed-book verification", null, 90, true, 5110),
        RoutineSlot("hol_11", RoutineMode.HOLIDAY, 20, 30, "09:00 PM", "Dinner", "Family time", null, 0, true, 5111),
        RoutineSlot("hol_12", RoutineMode.HOLIDAY, 21, 0, "09:45 PM", "Error Log & Next Day Plan", "Review mistakes & set tomorrow's targets", null, 45, true, 5112),
        RoutineSlot("hol_13", RoutineMode.HOLIDAY, 21, 50, "05:00 AM", "Sleep (7 Hours)", "No devices in bed", null, 0, true, 5113),

        // ==================== SUNDAY REVISION ====================
        RoutineSlot("sun_1", RoutineMode.SUNDAY, 5, 30, "06:00 AM", "Wake up & Fresh", "Sunday recovery start", null, 0, true, 5201),
        RoutineSlot("sun_2", RoutineMode.SUNDAY, 6, 0, "08:30 AM", "Weekly Math Mock Test & Revision", "No new chapters · test & review", "Math", 150, true, 5202),
        RoutineSlot("sun_3", RoutineMode.SUNDAY, 8, 30, "09:30 AM", "Breakfast & Rest", "Morning break", null, 0, true, 5203),
        RoutineSlot("sun_4", RoutineMode.SUNDAY, 9, 30, "12:00 PM", "P.Sc & English Revision + Errors", "Analyze mistakes from last 6 days", "Physical Science", 150, true, 5204),
        RoutineSlot("sun_5", RoutineMode.SUNDAY, 12, 0, "01:00 PM", "Buffer Slot", "Finish incomplete weak topics", null, 60, true, 5205),
        RoutineSlot("sun_6", RoutineMode.SUNDAY, 13, 0, "05:00 PM", "Lunch & Device-Free Rest", "Deep recovery", null, 0, true, 5206),
        RoutineSlot("sun_7", RoutineMode.SUNDAY, 17, 0, "06:00 PM", "Walk & Refresh", "Light movement", null, 0, true, 5207),
        RoutineSlot("sun_8", RoutineMode.SUNDAY, 18, 0, "08:00 PM", "Weekly Error Fix & Micro-Targets", "Plan next week's study targets", null, 120, true, 5208),
        RoutineSlot("sun_9", RoutineMode.SUNDAY, 21, 45, "05:00 AM", "Sleep (for Monday 5 AM)", "Early rest for Monday morning", null, 0, true, 5209)
    )
}
