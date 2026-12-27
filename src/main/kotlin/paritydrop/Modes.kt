package paritydrop

import java.time.LocalDate

/** One shift a day, the same one for everybody. Only the date goes in. */
object Daily {
    fun config(date: LocalDate): ShiftConfig {
        val seed = Shift.mix(date.toEpochDay(), 7)
        val r = Rng(Shift.mix(date.toEpochDay(), 8))
        val tier = when (date.dayOfWeek.value) {
            in 1..3 -> Tier.AGENT
            4, 5 -> Tier.VETERAN
            else -> Tier.ELITE
        }
        return ShiftConfig(seed, tier, mutators = setOf(Mutator.entries[r.next(Mutator.entries.size)]))
    }
}

/**
 * Five shifts, Rookie to Elite, on one set of shields. After each shift you survive, one shield is repaired and
 * you pick one of three modules to keep. Deterministic from the seed and your picks.
 */
class Gauntlet(val seed: Long) {
    var stage = 0
        private set
    var total = 0
        private set
    var over = false
        private set
    var offer: List<Module> = emptyList()
        private set
    val modules = linkedSetOf<Module>()
    val picks = mutableListOf<Int>()
    val finished = mutableListOf<Shift>()
    var shift: Shift = Shift(stageConfig(null))
        private set

    val won: Boolean get() = over && finished.size == STAGES.size && finished.last().phase == Phase.WON

    private fun stageConfig(shield: Int?) =
        ShiftConfig(Shift.mix(seed, 20 + stage), STAGES[stage], modules = modules.toSet(), shield = shield)

    /** Call when the current shift ends. Banks its score, then either offers modules or ends the gauntlet. */
    fun settle(): Boolean {
        if (over || offer.isNotEmpty() || shift.phase == Phase.RUNNING) return false
        finished += shift
        total += shift.score
        if (shift.phase == Phase.LOST || stage == STAGES.lastIndex) {
            over = true
            return true
        }
        val r = Rng(Shift.mix(seed, 40 + stage))
        val pool = Module.entries.filterNotTo(mutableListOf()) { it in modules }
        offer = List(OFFER) { pool.removeAt(r.next(pool.size)) }
        return true
    }

    fun pick(index: Int): Boolean {
        val chosen = offer.getOrNull(index) ?: return false
        modules += chosen
        picks += index
        offer = emptyList()
        stage += 1
        val cap = Rules.of(STAGES[stage], modules = modules).shieldCap
        val repair = 1 + if (chosen == Module.SPARE_CELL) 1 else 0
        shift = Shift(stageConfig(minOf(cap, finished.last().shield + repair)))
        return true
    }

    /** `PDG.seed.picks.run/run/run.checksum`, where each run is that stage's actions. */
    val code: String
        get() {
            val runs = (finished + listOfNotNull(shift.takeIf { it !in finished })).map { s -> s.actions.map { it.code }.joinToString("") }
            val body = "PDG.${seed.toString(36)}.${picks.joinToString("")}.${runs.joinToString("/")}"
            return "$body.${Codec.checksum(body)}"
        }

    companion object {
        val STAGES = listOf(Tier.ROOKIE, Tier.AGENT, Tier.AGENT, Tier.VETERAN, Tier.ELITE)
        const val OFFER = 3

        /** Replays a gauntlet code. Null unless every move and pick in it is legal. */
        fun replay(text: String): Gauntlet? {
            val p = text.trim().split('.')
            if (p.size != 5 || p[0] != "PDG" || Codec.checksum(p.dropLast(1).joinToString(".")) != p[4].lowercase()) return null
            val g = Gauntlet(p[1].toLongOrNull(36) ?: return null)
            val runs = p[3].split('/')
            if (runs.size !in p[2].length..p[2].length + 1) return null
            for ((i, run) in runs.withIndex()) {
                for (ch in run) if (!g.shift.act(Action.ofCode(ch) ?: return null)) return null
                g.settle()
                if (i < p[2].length && !g.pick(p[2][i] - '0')) return null
            }
            return g
        }
    }
}

/** One idea, one tiny board, one thing to do. Six of them take about a minute. */
enum class Lesson(
    val title: String,
    val text: String,
    val art: String,
    val charge: Int = 0,
    val cargo: Int = 0,
    val par: String,
    val done: (Shift) -> Boolean,
) {
    COLLECT(
        "Pick up", "Walk over shards to pick them up.",
        """
        .......
        .......
        .@.*.*.
        .......
        .......
        """, par = "RRRR", done = { it.stats.shards == 2 }
    ),
    BANK(
        "Drop", "Shards only pay when you carry them to the pad. More at once pays far more.",
        """
        .......
        .*.....
        .@.*.0.
        .......
        .......
        """, par = "UDRRRR", done = { it.stats.drops == 1 && it.stats.shards == 2 }
    ),
    FLIP(
        "Flip your bit", "Walking keeps your bit. Waiting flips it. Reach the pad on the pad's bit for double.",
        """
        .......
        .......
        .@...0.
        .......
        .......
        """, cargo = 3, par = "-RRRR", done = { it.stats.parityDrops == 1 }
    ),
    GATES(
        "Gates", "A gate opens when your bit matches it. Wait if it does not.",
        """
        ...X...
        ...X...
        .@.o.*.
        ...X...
        ...X...
        """, par = "-RRRR", done = { it.stats.shards == 1 }
    ),
    DASH(
        "Dash", "Dash two cells, straight over a drone. It costs 2 charge and flips your bit.",
        """
        XXXXXXX
        XXXXXXX
        X@S.*.X
        XXXXXXX
        XXXXXXX
        """, charge = 2, par = "rR", done = { it.stats.dashes > 0 && it.stats.shards == 1 }
    ),
    PULSE(
        "Pulse", "Pulse to stun every drone within two cells, then walk right through.",
        """
        XXXXXXX
        XXXXXXX
        X@.SS*X
        XXXXXXX
        XXXXXXX
        """, charge = 3, par = "PRRRR", done = { it.stats.shards == 1 }
    );

    fun board() = Shift(ShiftConfig(ordinal.toLong(), Tier.ROOKIE, turnLimit = 40, scenario = Scenario.parse(art, charge, cargo)))
}
