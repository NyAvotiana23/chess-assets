package io.github.nyavotiana23.chessassets.core.clock

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

enum class TimeControlCategory { BULLET, BLITZ, RAPID, CLASSICAL }

data class TimeControlPreset(val id: String, val category: TimeControlCategory, val control: TimeControl) {
    val name: String get() = control.name
}

/** PRD F1.1. */
object TimeControlPresets {
    val all: List<TimeControlPreset> = listOf(
        preset(TimeControlCategory.BULLET, 1, 0),
        preset(TimeControlCategory.BULLET, 2, 1),
        preset(TimeControlCategory.BLITZ, 3, 0),
        preset(TimeControlCategory.BLITZ, 3, 2),
        preset(TimeControlCategory.BLITZ, 5, 0),
        preset(TimeControlCategory.BLITZ, 5, 3),
        preset(TimeControlCategory.RAPID, 10, 0),
        preset(TimeControlCategory.RAPID, 10, 5),
        preset(TimeControlCategory.RAPID, 15, 10),
        preset(TimeControlCategory.RAPID, 25, 10),
        preset(TimeControlCategory.CLASSICAL, 60, 30),
        preset(TimeControlCategory.CLASSICAL, 90, 30),
        TimeControlPreset(
            id = "90-40-30+30",
            category = TimeControlCategory.CLASSICAL,
            control = TimeControl(
                name = "90/40 + 30 +30s",
                white = listOf(
                    Period(40, 90.minutes, TimeControlMode.Fischer(30.seconds)),
                    Period(null, 30.minutes, TimeControlMode.Fischer(30.seconds)),
                ),
            ),
        ),
    )

    fun byId(id: String): TimeControlPreset? = all.firstOrNull { it.id == id }

    private fun preset(category: TimeControlCategory, minutes: Int, increment: Int): TimeControlPreset {
        val mode = if (increment == 0) TimeControlMode.SuddenDeath else TimeControlMode.Fischer(increment.seconds)
        val name = "$minutes+$increment"
        return TimeControlPreset(name, category, TimeControl(name, listOf(Period(null, minutes.minutes, mode))))
    }
}
