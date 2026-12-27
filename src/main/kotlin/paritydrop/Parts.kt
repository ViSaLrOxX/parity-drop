package paritydrop

import kotlin.math.abs

/** Manhattan distance, the only distance a courier on foot cares about. */
fun Vec.distanceTo(o: Vec): Int = abs(x - o.x) + abs(y - o.y)

operator fun Vec.plus(d: Dir): Vec = Vec(x + d.dx, y + d.dy)

fun Dir.opposite(): Dir = when (this) {
    Dir.UP -> Dir.DOWN
    Dir.DOWN -> Dir.UP
    Dir.LEFT -> Dir.RIGHT
    Dir.RIGHT -> Dir.LEFT
    Dir.WAIT -> Dir.WAIT
}

/** The four real directions, in the fixed order every tie-break uses. */
val STEPS = listOf(Dir.UP, Dir.DOWN, Dir.LEFT, Dir.RIGHT)

/** One bit. Couriers, shards, pads and gates each carry one. */
enum class Parity(val bit: Int) {
    ZERO(0), ONE(1);

    val flipped: Parity get() = if (this == ZERO) ONE else ZERO

    companion object {
        /** The rule the whole game hangs on: walking changes x+y and turn together, so it never changes your bit. */
        fun at(cell: Vec, turn: Int): Parity = if ((cell.x + cell.y + turn) and 1 == 0) ZERO else ONE
        fun of(bit: Int): Parity = if (bit and 1 == 0) ZERO else ONE
    }
}

enum class ActionKind { WALK, WAIT, DASH, PULSE }

/** Everything a courier can do with a turn. [code] is the one-character form used in replay codes. */
enum class Action(val kind: ActionKind, val dir: Dir, val code: Char, val title: String) {
    UP(ActionKind.WALK, Dir.UP, 'U', "walk up"),
    DOWN(ActionKind.WALK, Dir.DOWN, 'D', "walk down"),
    LEFT(ActionKind.WALK, Dir.LEFT, 'L', "walk left"),
    RIGHT(ActionKind.WALK, Dir.RIGHT, 'R', "walk right"),
    WAIT(ActionKind.WAIT, Dir.WAIT, '-', "wait"),
    DASH_UP(ActionKind.DASH, Dir.UP, 'u', "dash up"),
    DASH_DOWN(ActionKind.DASH, Dir.DOWN, 'd', "dash down"),
    DASH_LEFT(ActionKind.DASH, Dir.LEFT, 'l', "dash left"),
    DASH_RIGHT(ActionKind.DASH, Dir.RIGHT, 'r', "dash right"),
    PULSE(ActionKind.PULSE, Dir.WAIT, 'P', "pulse");

    companion object {
        fun ofCode(c: Char): Action? = entries.firstOrNull { it.code == c }
        fun walk(d: Dir): Action = entries.first { it.kind != ActionKind.DASH && it.kind != ActionKind.PULSE && it.dir == d }
        fun dash(d: Dir): Action = entries.first { it.kind == ActionKind.DASH && it.dir == d }
    }
}

enum class Tile(val glyph: Char, val title: String, val blurb: String) {
    FLOOR('.', "Floor", "Open grid."),
    WALL('X', "Firewall", "Blocks you and drones. Bumping it costs the turn and flips your bit."),
    GATE_ZERO('o', "Zero gate", "Opens only for a courier on 0. Drones never pass."),
    GATE_ONE('i', "One gate", "Opens only for a courier on 1. Drones never pass."),
    WARP('&', "Warp", "Steps you out of the other warp."),
    BELT_UP('^', "Belt up", "Carries you one extra cell up, which flips your bit."),
    BELT_DOWN('v', "Belt down", "Carries you one extra cell down, which flips your bit."),
    BELT_LEFT('<', "Belt left", "Carries you one extra cell left, which flips your bit."),
    BELT_RIGHT('>', "Belt right", "Carries you one extra cell right, which flips your bit."),
    STATIC('~', "Static", "Drains 1 charge when you step in.");

    val gate: Parity? get() = when (this) {
        GATE_ZERO -> Parity.ZERO
        GATE_ONE -> Parity.ONE
        else -> null
    }

    val belt: Dir? get() = when (this) {
        BELT_UP -> Dir.UP
        BELT_DOWN -> Dir.DOWN
        BELT_LEFT -> Dir.LEFT
        BELT_RIGHT -> Dir.RIGHT
        else -> null
    }

    companion object {
        fun ofGlyph(c: Char): Tile? = entries.firstOrNull { it.glyph == c }
    }
}

enum class DroneKind(val glyph: Char, val title: String, val blurb: String) {
    TRACER('#', "Tracer", "Steps toward you every second turn. Every turn if your cargo is loud."),
    HOUND('H', "Hound", "Finds the shortest path around walls. Runs two turns, rests the third."),
    INTERCEPTOR('I', "Interceptor", "Heads for where you will be three steps from now."),
    PATROL('P', "Patrol", "Walks a straight line every turn and turns back at walls."),
    SENTRY('S', "Sentry", "Never moves. Fires along its row and column every fourth turn."),
    MIRROR('M', "Mirror", "Steps the opposite way whenever you move. Still when you are still."),
    ECHO('E', "Echo", "Walks your own trail, five turns behind you."),
    JAMMER('J', "Jammer", "Slow. Within two cells of it, nothing you do counts as matched.");

    companion object {
        fun ofGlyph(c: Char): DroneKind? = entries.firstOrNull { it.glyph == c }
    }
}

/** A drone on the grid. Only [Shift] changes one. */
class Drone internal constructor(val id: Int, val kind: DroneKind, pos: Vec, heading: Dir = Dir.RIGHT) {
    var pos: Vec = pos
        internal set
    var heading: Dir = heading
        internal set

    /** Turns left asleep. A stunned drone cannot hurt you and you can walk over it. */
    var stun: Int = 0
        internal set

    /** Turns this drone has been awake; drives the sentry's firing cycle. */
    var age: Int = 0
        internal set
    internal var cursor: Int = 0
    internal var grazeArmed: Boolean = true

    val active: Boolean get() = stun == 0
    val armed: Boolean get() = kind == DroneKind.SENTRY && active && age % SENTRY_PERIOD == SENTRY_PERIOD - 1

    internal fun copy() = Drone(id, kind, pos, heading).also {
        it.stun = stun; it.age = age; it.cursor = cursor; it.grazeArmed = grazeArmed
    }

    companion object {
        const val SENTRY_PERIOD = 4
        const val ECHO_DELAY = 5
    }
}

data class Shard(val pos: Vec, val parity: Parity)

/** The drop pad. Land on it with cargo to bank; land on it matching its bit to bank big. */
data class Pad(val pos: Vec, val parity: Parity)

/** A drone that has been announced but has not arrived yet. */
data class Incoming(val pos: Vec, val kind: DroneKind, val onTurn: Int)

/** A number of turns an effect still has to run. The turn that starts it is free. */
internal class Countdown(left: Int = 0, private var fresh: Boolean = false) {
    var left: Int = left
        private set
    val active: Boolean get() = left > 0

    fun start(turns: Int) {
        left = turns
        fresh = true
    }

    fun tick() {
        if (fresh) fresh = false else if (left > 0) left -= 1
    }

    fun copy() = Countdown(left, fresh)
}
