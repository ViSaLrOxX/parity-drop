package paritydrop

import kotlin.math.abs

enum class Dir(val dx: Int, val dy: Int) { UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0), WAIT(0, 0) }

enum class Phase { RUNNING, WON, LOST }

/** Cells that help the courier. SHIELD and FREEZE are the v2.1 pair; Classic only ever spawns those two. */
enum class Powerup(val glyph: Char, val title: String, val blurb: String) {
    SHIELD('+', "Shield cell", "Restores one shield, up to your cap."),
    FREEZE('F', "Freeze cell", "Every drone holds still for 3 more turns."),
    MAGNET('m', "Magnet", "For 5 turns, shards in the 8 cells around you jump aboard."),
    GHOST('g', "Ghost", "For 4 turns, drones and beams pass through you."),
    DOUBLE('d', "Double", "Your next drop pays twice."),
    BAIT('b', "Bait", "Leaves a decoy here that chasers hunt for 6 turns."),
    WILD('w', "Wild bit", "For 5 turns you match both bits at once."),
    CELL('c', "Power cell", "Adds 3 charge."),
}

data class Vec(val x: Int, val y: Int)

class Rng(seed: Long) {
    private var s = seed
    fun next(bound: Int): Int {
        s = s * 6364136223846793005L + 1442695040888963407L
        return ((s ushr 33) % bound).toInt().let { if (it < 0) it + bound else it }
    }

    /** An independent generator that will produce the same numbers from here on. */
    fun copy(): Rng = Rng(s)
}

/**
 * Classic mode: the v2.1 rules, kept frame-for-frame identical (the test suite holds 40 golden transcripts
 * recorded from the original engine). The v3 game lives in [Shift].
 */
class Game(val width: Int = 9, val height: Int = 9, seed: Long = 7, val turnLimit: Int = 40) {
    var player = Vec(width / 2, height / 2)
        private set
    var turn = 0
        private set
    var score = 0
        private set
    var combo = 0
        private set
    var shield = 3
        private set
    var phase = Phase.RUNNING
        private set
    var frozenTurns = 0
        private set
    var dronesDeployed = 3
        private set
    val shards: MutableList<Vec> = mutableListOf()
    val hazards: MutableList<Vec> = mutableListOf()
    val powerups: MutableList<Pair<Vec, Powerup>> = mutableListOf()
    private val rng = Rng(seed)
    private val maxDrones = 5

    init {
        repeat(6) { shards.add(freeCell()) }
        repeat(3) { hazards.add(freeCellFar()) }
    }

    private fun occupied(v: Vec) = v == player || v in shards || v in hazards || powerups.any { it.first == v }

    private fun allCells() = (0 until height).flatMap { y -> (0 until width).map { x -> Vec(x, y) } }

    // Random probing is what v2.1 did, so it stays. The attempt cap is new: v2.1 looped forever on boards
    // too small or too full to have a legal cell.
    private fun freeCell(): Vec {
        repeat(MAX_PROBES) {
            val v = Vec(rng.next(width), rng.next(height))
            if (!occupied(v)) return v
        }
        return allCells().firstOrNull { !occupied(it) } ?: player
    }

    private fun freeCellFar(): Vec {
        repeat(MAX_PROBES) {
            val v = freeCell()
            if (abs(v.x - player.x) + abs(v.y - player.y) > 3) return v
        }
        return allCells().filter { !occupied(it) }.maxByOrNull { abs(it.x - player.x) + abs(it.y - player.y) } ?: player
    }

    private fun inside(v: Vec) = v.x in 0 until width && v.y in 0 until height

    private fun waveDue(): Boolean {
        val marks = listOf(turnLimit * 3 / 8, turnLimit * 3 / 4)
        return turn in marks && hazards.size < maxDrones
    }

    fun move(dir: Dir) {
        if (phase != Phase.RUNNING) return
        val next = Vec(player.x + dir.dx, player.y + dir.dy)
        if (inside(next)) player = next
        var collected = false
        val it = shards.iterator()
        while (it.hasNext()) {
            if (it.next() == player) {
                it.remove()
                combo += 1
                score += 10 * combo
                collected = true
            }
        }
        if (collected) shards.add(freeCell()) else combo = 0
        turn += 1
        if (waveDue()) {
            hazards.add(freeCellFar())
            dronesDeployed = hazards.size
        }
        if (turn % 8 == 0 && powerups.isEmpty()) {
            val kind = if (rng.next(2) == 0) Powerup.SHIELD else Powerup.FREEZE
            powerups.add(freeCell() to kind)
        }
        if (frozenTurns > 0) {
            frozenTurns -= 1
        } else if (turn % 2 == 0) {
            driftHazards()
        }
        val pu = powerups.indexOfFirst { it.first == player }
        if (pu >= 0) {
            when (powerups.removeAt(pu).second) {
                Powerup.SHIELD -> shield = minOf(3, shield + 1)
                Powerup.FREEZE -> frozenTurns = 3
                else -> Unit // v3 cells have no effect under Classic rules
            }
        }
        resolveContact()
        if (phase == Phase.RUNNING && turn >= turnLimit) phase = Phase.WON
    }

    private fun driftHazards() {
        val moved = mutableListOf<Vec>()
        for (h in hazards) {
            val dx = player.x.compareTo(h.x)
            val dy = player.y.compareTo(h.y)
            val step = if (abs(player.x - h.x) >= abs(player.y - h.y)) Vec(dx, 0) else Vec(0, dy)
            val candidate = Vec(h.x + step.x, h.y + step.y)
            moved.add(if (inside(candidate) && candidate !in moved) candidate else h)
        }
        hazards.clear()
        hazards.addAll(moved)
    }

    private fun resolveContact() {
        if (player in hazards) {
            shield -= 1
            if (shield <= 0) {
                phase = Phase.LOST
            } else {
                val safe = freeCellFar()
                player = safe
            }
            return
        }
        val adjacent = hazards.any { abs(it.x - player.x) + abs(it.y - player.y) == 1 }
        if (adjacent) {
            shield -= 1
            if (shield <= 0) phase = Phase.LOST
        } else if (shield < 3) {
            shield += 1
        }
    }

    fun grid(): Array<CharArray> {
        val g = Array(height) { CharArray(width) { '.' } }
        for (s in shards) g[s.y][s.x] = '*'
        for ((pos, kind) in powerups) g[pos.y][pos.x] = kind.glyph
        for (h in hazards) g[h.y][h.x] = '#'
        g[player.y][player.x] = '@'
        return g
    }

    fun render(): String {
        val sb = StringBuilder()
        val frozen = if (frozenTurns > 0) "  FROZEN x$frozenTurns" else ""
        sb.appendLine("PARITY DROP  turn $turn/$turnLimit  score $score  combo x$combo  shield $shield  drones ${hazards.size}$frozen")
        for (row in grid()) sb.appendLine(row.concatToString())
        when (phase) {
            Phase.WON -> sb.appendLine("SHIFT OVER. Final score: $score")
            Phase.LOST -> sb.appendLine("SIGNAL LOST. Final score: $score")
            Phase.RUNNING -> sb.appendLine("move: w a s d, . to wait, q to quit")
        }
        return sb.toString()
    }

    private companion object {
        const val MAX_PROBES = 400
    }
}
