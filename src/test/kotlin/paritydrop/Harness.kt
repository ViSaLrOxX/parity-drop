package paritydrop

/**
 * A test framework in one page, so the project still builds with nothing but kotlinc.
 *
 * [feature] is a behaviour a player or judge could check for themselves; it also becomes a line in the README
 * checklist. [guard] is everything else: regressions, golden transcripts and fuzzing.
 */
object Tests {
    class Area(val code: String, val title: String, val source: String, val test: String)
    class Case(val area: Area, val id: String, val says: String, val feature: Boolean, val error: String?)

    val cases = mutableListOf<Case>()
    private lateinit var area: Area
    private var number = 0

    fun area(code: String, title: String, source: String, test: String, body: () -> Unit) {
        require(cases.none { it.area.code == code }) { "area $code is used twice" }
        area = Area(code, title, source, test)
        number = 0
        body()
    }

    fun feature(says: String, body: () -> Unit) = run(says, true, body)
    fun guard(says: String, body: () -> Unit) = run(says, false, body)

    private fun run(says: String, feature: Boolean, body: () -> Unit) {
        number += 1
        val error = try {
            body()
            null
        } catch (e: Throwable) {
            e.message ?: e.toString()
        }
        val id = "${area.code}-${number.toString().padStart(3, '0')}"
        cases += Case(area, id, says, feature, error)
        println("${if (error == null) "PASS" else "FAIL"}  $id  $says${error?.let { "\n      $it" } ?: ""}")
    }

    /** Prints totals and returns the number of failures. */
    fun report(): Int {
        val failed = cases.filter { it.error != null }
        val repeated = cases.groupBy { it.says }.filter { it.value.size > 1 }.keys
        repeated.forEach { println("DUPLICATE  $it") }
        println("\n${cases.size} tests, ${cases.count { it.feature }} of them features. ${cases.size - failed.size} passed, ${failed.size} failed.")
        return failed.size + repeated.size
    }
}

fun yes(ok: Boolean, why: String = "expected true") {
    if (!ok) throw AssertionError(why)
}

fun <T> eq(actual: T, expected: T) {
    if (actual != expected) throw AssertionError("expected $expected but got $actual")
}

fun Shift.did(kind: EventKind) = events.any { it.kind == kind }
fun Shift.play(code: String): Shift = apply { code.forEach { c -> yes(act(Action.ofCode(c)!!), "illegal action $c on turn $turn") } }

/** A staged board: see [Scenario.parse] for the glyphs. */
fun stage(
    art: String, charge: Int = 0, cargo: Int = 0, shield: Int = 3, chain: Int = 0, restock: Boolean = false,
    tier: Tier = Tier.ROOKIE, mutators: Set<Mutator> = emptySet(), modules: Set<Module> = emptySet(), turns: Int = 40,
) = Shift(ShiftConfig(1, tier, mutators = mutators, modules = modules, turnLimit = turns, scenario = Scenario.parse(art, charge, cargo, shield, chain, restock)))

/** Plays random legal moves, calling [each] before and after every turn. */
fun wander(config: ShiftConfig, salt: Long = 0, each: (before: Shift, after: Shift) -> Unit = { _, _ -> }): Shift {
    val s = Shift(config)
    val r = Rng(Shift.mix(config.seed + salt, 77))
    while (s.phase == Phase.RUNNING) {
        val legal = s.legalActions()
        val before = s.copy()
        s.act(legal[r.next(legal.size)])
        each(before, s)
    }
    return s
}
