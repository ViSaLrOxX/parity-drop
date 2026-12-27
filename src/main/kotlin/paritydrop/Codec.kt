package paritydrop

/** A recorded run: how the shift was set up and what the courier did. */
data class Replay(val config: ShiftConfig, val actions: List<Action>) {
    /** Plays the recording through the engine. Null if an action is illegal or the recording runs on past the end. */
    fun run(): Shift? {
        val s = Shift(config)
        return if (actions.all { s.act(it) }) s else null
    }

    val code: String get() = Codec.encode(this)

    companion object {
        fun of(shift: Shift) = Replay(shift.config, shift.actions.toList())
    }
}

/**
 * Text codes for shifts. `PD3.A.4.0.0.-.16.RRD-drP.7f3a` is tier, board, mutators, modules, starting shield,
 * seed (base 36), actions and a checksum. With no actions it is a challenge: "play exactly this shift".
 *
 * A code never carries a score. Whoever receives it replays it and finds out.
 */
object Codec {
    private const val PREFIX = "PD3"

    fun encode(r: Replay): String {
        val c = r.config
        require(c.scenario == null) { "staged shifts have no code" }
        require(c.turnLimit == 40) { "only 40-turn shifts have codes" }
        val body = listOf(
            PREFIX,
            c.tier.name.take(1),
            c.sector?.ordinal?.toString(36) ?: "-",
            bits(c.mutators),
            bits(c.modules),
            c.shield?.toString() ?: "-",
            c.seed.toString(36),
            r.actions.map { it.code }.joinToString(""),
        ).joinToString(".")
        return "$body.${checksum(body)}"
    }

    /** The challenge code for a config: the same shift with nobody's moves in it. */
    fun challenge(config: ShiftConfig) = encode(Replay(config, emptyList()))

    /** Reads a code, or returns null if it is damaged or not a code at all. Never throws. */
    fun decode(text: String): Replay? {
        val parts = text.trim().split('.')
        if (parts.size != 9 || parts[0] != PREFIX) return null
        if (checksum(parts.dropLast(1).joinToString(".")) != parts[8].lowercase()) return null
        val tier = Tier.entries.firstOrNull { it.name.take(1) == parts[1] } ?: return null
        val sector = if (parts[2] == "-") null else Sector.entries.getOrNull(parts[2].toIntOrNull(36) ?: return null) ?: return null
        val mutators = unbits(parts[3], Mutator.entries) ?: return null
        val modules = unbits(parts[4], Module.entries) ?: return null
        val shield = if (parts[5] == "-") null else parts[5].toIntOrNull()?.takeIf { it in 1..4 } ?: return null
        val seed = parts[6].toLongOrNull(36) ?: return null
        val actions = parts[7].map { Action.ofCode(it) ?: return null }
        return Replay(ShiftConfig(seed, tier, sector, mutators, modules, shield = shield), actions)
    }

    private fun bits(set: Set<Enum<*>>) = set.fold(0) { acc, e -> acc or (1 shl e.ordinal) }.toString(36)

    private fun <T : Enum<T>> unbits(text: String, all: List<T>): Set<T>? {
        val n = text.toIntOrNull(36) ?: return null
        if (n < 0 || n >= 1 shl all.size) return null
        return all.filterTo(linkedSetOf()) { n and (1 shl it.ordinal) != 0 }
    }

    /** CRC-16/CCITT. Catches typos; it is not a signature, and the leaderboard does not need one. */
    fun checksum(text: String): String {
        var crc = 0xFFFF
        for (ch in text) {
            crc = crc xor (ch.code shl 8)
            repeat(8) { crc = (if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1) and 0xFFFF }
        }
        return crc.toString(16).padStart(4, '0')
    }
}

/** A finished run to race against, turn for turn, on the same shift. */
class Ghost private constructor(val replay: Replay, private val run: Shift, private val scores: List<Int>) {
    val finalScore: Int get() = scores.last()
    val turns: Int get() = scores.lastIndex

    /** Where the ghost stood after [turn] turns. It waits where it stopped once its run is over. */
    fun positionAt(turn: Int): Vec = run.trail[turn.coerceIn(0, turns)]
    fun scoreAt(turn: Int): Int = scores[turn.coerceIn(0, turns)]

    /** Positive when [shift] is ahead of where the ghost was on the same turn. */
    fun lead(shift: Shift): Int = shift.score - scoreAt(shift.turn)

    fun fits(config: ShiftConfig) = replay.config == config

    companion object {
        /** Null if the replay does not play back. */
        fun of(replay: Replay): Ghost? {
            val s = Shift(replay.config)
            val scores = mutableListOf(0)
            for (a in replay.actions) {
                if (!s.act(a)) return null
                scores += s.score
            }
            return Ghost(replay, s, scores)
        }
    }
}

/** Replay codes for Classic mode: `PDC.seed.moves.checksum`. */
object ClassicCode {
    fun encode(seed: Long, moves: List<Dir>): String {
        val body = "PDC.${seed.toString(36)}.${moves.map { Action.walk(it).code }.joinToString("")}"
        return "$body.${Codec.checksum(body)}"
    }

    /** The finished (or part-finished) game, or null if the code is damaged or has moves after the end. */
    fun replay(text: String): Game? {
        val p = text.trim().split('.')
        if (p.size != 4 || p[0] != "PDC" || Codec.checksum(p.dropLast(1).joinToString(".")) != p[3].lowercase()) return null
        val g = Game(seed = p[1].toLongOrNull(36) ?: return null)
        for (ch in p[2]) {
            val a = Action.ofCode(ch)?.takeIf { it.kind == ActionKind.WALK || it.kind == ActionKind.WAIT } ?: return null
            if (g.phase != Phase.RUNNING) return null
            g.move(a.dir)
        }
        return g
    }
}
