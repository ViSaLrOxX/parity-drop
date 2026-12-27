package paritydrop

/**
 * The house courier: a beam search over the real engine. It sets the score to beat, plays attract mode and
 * answers hint requests. It plans on [Shift.copy] with `blind = true`, so it knows the rules but not the future.
 */
object Bot {
    const val DEPTH = 6
    const val WIDTH = 24

    private class Plan(val first: Action, val state: Shift, val value: Double)

    /** The best next action from [shift], or null if the shift is over. Same position, same answer. */
    fun choose(shift: Shift, depth: Int = DEPTH, width: Int = WIDTH): Action? {
        if (shift.phase != Phase.RUNNING) return null
        val root = shift.copy(blind = true)
        var beam = root.legalActions().map { a -> root.copy().also { it.act(a) }.let { Plan(a, it, value(it)) } }
        repeat(minOf(depth, shift.rules.turnLimit - shift.turn) - 1) {
            beam = beam.sortedByDescending { it.value }.take(width).flatMap { p ->
                if (p.state.phase != Phase.RUNNING) listOf(p)
                else p.state.legalActions().map { a -> p.state.copy().also { it.act(a) }.let { Plan(p.first, it, value(it)) } }
            }
        }
        return beam.maxByOrNull { it.value }!!.first
    }

    /** Plays a shift to the end. */
    fun play(config: ShiftConfig, depth: Int = DEPTH, width: Int = WIDTH): Shift {
        val s = Shift(config)
        while (true) s.act(choose(s, depth, width) ?: return s)
    }

    // The weights came out of a random search over 56 shifts and were checked on 56 others (see BUILD-LOG).
    private fun value(s: Shift): Double {
        if (s.phase == Phase.LOST) return s.score - 2000.0
        val pay = s.rules.payout / 100.0
        var v = s.score + s.shield * 110 * pay + minOf(s.charge, 4) * 20 * pay
        if (s.phase == Phase.WON) return v
        val pad = s.pad ?: return v
        val toPad = s.player.distanceTo(pad.pos)
        if (s.cargo > 0 && toPad <= s.rules.turnLimit - s.turn) {
            v += s.dropValue(s.cargo, true) * (if (s.parity == pad.parity) 0.6 else 0.8)
            v -= toPad * (2.7 + s.cargo * 0.8) * pay
        }
        if (s.cargo < s.rules.cargoCap) {
            val near = s.shards.minOfOrNull { it.pos.distanceTo(s.player) + if (it.parity == s.parity) 0 else 1 } ?: 9
            v -= near * 1.8 * pay
        }
        s.items.forEach { v += (6 - it.first.distanceTo(s.player)).coerceAtLeast(0) * 4 * pay }
        v -= s.drones.count { it.active && it.pos.distanceTo(s.player) <= 1 } * 35
        return v + s.chain * 14 * pay
    }
}
