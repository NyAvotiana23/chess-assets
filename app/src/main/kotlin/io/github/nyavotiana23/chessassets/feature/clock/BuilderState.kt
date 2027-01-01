package io.github.nyavotiana23.chessassets.feature.clock

import io.github.nyavotiana23.chessassets.core.clock.Period
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlMode
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

enum class ModeKind { SUDDEN_DEATH, FISCHER, BRONSTEIN, DELAY, HOURGLASS }

/** One period being edited. [moves] 0 = rest of the game; [bonus] is the increment or delay in seconds. */
data class PeriodDraft(
    val moves: Int = 0,
    val hours: Int = 0,
    val minutes: Int = 5,
    val seconds: Int = 0,
    val kind: ModeKind = ModeKind.FISCHER,
    val bonus: Int = 3,
) {
    val base: Duration get() = hours.hours + minutes.minutes + seconds.seconds

    val hasBonus: Boolean get() = kind == ModeKind.FISCHER || kind == ModeKind.BRONSTEIN || kind == ModeKind.DELAY

    fun toPeriod(): Period = Period(
        moves = moves.takeIf { it > 0 },
        base = base,
        mode = when (kind) {
            ModeKind.SUDDEN_DEATH -> TimeControlMode.SuddenDeath
            ModeKind.FISCHER -> TimeControlMode.Fischer(bonus.seconds)
            ModeKind.BRONSTEIN -> TimeControlMode.Bronstein(bonus.seconds)
            ModeKind.DELAY -> TimeControlMode.SimpleDelay(bonus.seconds)
            ModeKind.HOURGLASS -> TimeControlMode.Hourglass
        },
    )

    companion object {
        fun from(period: Period): PeriodDraft {
            val (kind, bonus) = when (val mode = period.mode) {
                TimeControlMode.SuddenDeath -> ModeKind.SUDDEN_DEATH to Duration.ZERO
                is TimeControlMode.Fischer -> ModeKind.FISCHER to mode.increment
                is TimeControlMode.Bronstein -> ModeKind.BRONSTEIN to mode.delay
                is TimeControlMode.SimpleDelay -> ModeKind.DELAY to mode.delay
                TimeControlMode.Hourglass -> ModeKind.HOURGLASS to Duration.ZERO
            }
            val total = period.base.inWholeSeconds
            return PeriodDraft(
                moves = period.moves ?: 0,
                hours = (total / 3600).toInt(),
                minutes = (total / 60 % 60).toInt(),
                seconds = (total % 60).toInt(),
                kind = kind,
                bonus = bonus.inWholeSeconds.toInt(),
            )
        }
    }
}

enum class BuilderError { NO_TIME, REST_NOT_LAST }

/** The custom time control builder (PRD F1.2 to F1.4). [black] is used only when [asymmetric]. */
data class BuilderState(
    val editingId: String? = null,
    val name: String = "",
    val asymmetric: Boolean = false,
    val white: List<PeriodDraft> = listOf(PeriodDraft()),
    val black: List<PeriodDraft> = listOf(PeriodDraft()),
) {
    val error: BuilderError?
        get() {
            val sides = if (asymmetric) listOf(white, black) else listOf(white)
            return when {
                sides.any { side -> side.dropLast(1).any { it.moves == 0 } } -> BuilderError.REST_NOT_LAST
                sides.any { side -> side.first().let { it.base == Duration.ZERO && (it.kind != ModeKind.FISCHER || it.bonus == 0) } } ->
                    BuilderError.NO_TIME
                else -> null
            }
        }

    fun toControl(): TimeControl {
        val whitePeriods = white.map { it.toPeriod() }
        val blackPeriods = if (asymmetric) black.map { it.toPeriod() } else whitePeriods
        val auto = if (asymmetric) "${summary(white)} / ${summary(black)}" else summary(white)
        return TimeControl(name.trim().ifEmpty { auto }, whitePeriods, blackPeriods)
    }

    companion object {
        /** Without [id] the result is a new control, which must not keep a name such as "5+3" once its times change. */
        fun from(control: TimeControl, id: String? = null) = BuilderState(
            editingId = id,
            name = if (id == null) "" else control.name,
            asymmetric = control.white != control.black,
            white = control.white.map(PeriodDraft::from),
            black = control.black.map(PeriodDraft::from),
        )

        /** "90/40 + 30 +30" style: minutes per period, then the bonus of the first one. */
        private fun summary(periods: List<PeriodDraft>): String {
            val bases = periods.joinToString(" + ") { period ->
                val time = formatBase(period)
                if (period.moves > 0) "$time/${period.moves}" else time
            }
            val first = periods.first()
            return if (first.hasBonus) "$bases+${first.bonus}" else bases
        }

        private fun formatBase(period: PeriodDraft): String {
            val totalMinutes = period.hours * 60 + period.minutes
            return if (period.seconds == 0) "$totalMinutes" else "$totalMinutes:%02d".format(period.seconds)
        }
    }
}
