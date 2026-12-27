package paritydrop

private fun frames(c: ShiftConfig): List<String> {
    val out = mutableListOf(Shift(c).render())
    wander(c) { _, s -> out += s.render() }
    return out
}

private fun same(c: ShiftConfig) = eq(frames(c), frames(c.copy()))

/** Cells reachable from the start without using a gate, which is how drones see the board. */
private fun flood(b: Sector): Set<Vec> {
    val s = Shift(ShiftConfig(1, Tier.ROOKIE, b))
    val seen = linkedSetOf(Sector.START)
    val queue = ArrayDeque(seen)
    while (queue.isNotEmpty()) {
        val c = queue.removeFirst()
        for (d in STEPS) (c + d).let { if (s.tile(it) != Tile.WALL && s.tile(it).gate == null && seen.add(it)) queue += it }
    }
    return seen
}

fun contentTests() {
    Tests.area("DET", "Determinism", "Shift.kt", "ContentTests.kt") {
        for (t in Tier.entries) Tests.feature("The same seed and moves replay frame for frame on ${t.title}") { for (s in 1L..8L) same(ShiftConfig(s, t)) }
        for (b in Sector.entries) Tests.feature("The same seed and moves replay frame for frame on ${b.title}") { for (s in 1L..4L) same(ShiftConfig(s, Tier.ELITE, b)) }
        for (m in Mutator.entries) Tests.feature("The same seed and moves replay frame for frame under ${m.title}") { for (s in 1L..4L) same(ShiftConfig(s, Tier.VETERAN, mutators = setOf(m))) }
        for (m in Module.entries) Tests.feature("The same seed and moves replay frame for frame with ${m.title} aboard") { for (s in 1L..4L) same(ShiftConfig(s, Tier.VETERAN, modules = setOf(m))) }
        Tests.feature("Different seeds deal different shifts") { yes((1L..200L).map { Shift(it, Tier.ROOKIE).render() }.toSet().size > 195) }
        Tests.guard("a copied shift plays on identically") {
            for (seed in 1L..12L) { var twin: Shift? = null; wander(ShiftConfig(seed, Tier.ELITE)) { _, s -> twin?.let { it.act(s.actions.last()); eq(it.render(), s.render()) }; if (s.turn == 9) twin = s.copy() } }
        }
        Tests.guard("playing a copy leaves the original alone") { val s = Shift(5L).play("UU"); val was = s.render(); s.copy().play("LLDD-"); eq(s.render(), was); eq(s.trail.size, 3) }
        Tests.guard("looking at the board changes nothing") { val s = Shift(5, Tier.ELITE); val was = s.render(); s.dangerCells(); s.legalActions(); s.grid(); s.dropValue(3, true); s.copy(blind = true); eq(s.render(), was) }
        Tests.guard("contracts come from their own stream, so they never disturb the board") { eq(Shift(ShiftConfig(9, Tier.AGENT, mutators = setOf(Mutator.DRY))).shards, Shift(9, Tier.AGENT).shards) }
        Tests.guard("the engine never reads a clock or a global random source") {
            val dir = java.io.File("src/main/kotlin/paritydrop"); if (dir.isDirectory) for (f in listOf("Shift.kt", "Game.kt", "Parts.kt", "Sector.kt", "Tuning.kt", "Scenario.kt", "Bot.kt", "Codec.kt", "Modes.kt"))
                dir.resolve(f).readText().let { src -> for (bad in listOf("currentTimeMillis", "nanoTime", "Math.random", "kotlin.random", "java.util.Random", "LocalDate.now", "hashCode()")) yes(bad !in src, "$f uses $bad") }
        }
    }

    Tests.area("BRD", "Boards", "Sector.kt", "ContentTests.kt") {
        for (b in Sector.entries) {
            Tests.guard("${b.title} is 9 by 9 and drawn only in known tiles") { eq(b.rows.size, 9); yes(b.rows.all { r -> r.length == 9 && r.all { Tile.ofGlyph(it) != null } }) }
            Tests.feature("${b.title} can be crossed without ever using a gate") {
                val open = flood(b); val s = Shift(ShiftConfig(1, Tier.ROOKIE, b))
                for (y in 0..8) for (x in 0..8) Vec(x, y).let { if (s.tile(it) != Tile.WALL && s.tile(it).gate == null) yes(it in open, "$it is cut off") }
            }
            Tests.feature("${b.title} starts you on open floor with a way out on at least two sides") { val s = Shift(ShiftConfig(1, Tier.ROOKIE, b)); eq(s.tile(Sector.START), Tile.FLOOR); yes(STEPS.count { s.tile(Sector.START + it).let { t -> t != Tile.WALL && t.gate == null } } >= 2) }
            Tests.feature("${b.title} is dealt by at least one tier") { yes(Tier.entries.any { b in it.sectors }) }
            Tests.guard("${b.title} has either no warps or exactly two") { yes(b.rows.sumOf { r -> r.count { it == '&' } } in listOf(0, 2)) }
            Tests.feature("The house bot can survive and score on ${b.title}") { val run = Bot.play(ShiftConfig(3, Tier.AGENT, b), 5, 14); eq(run.phase, Phase.WON); yes(run.score > 200, "only ${run.score}") }
        }
        for (t in Tier.entries) Tests.feature("The seed picks among ${t.title}'s ${t.sectors.size} boards, and all of them come up") { eq((1L..120L).map { Shift(it, t).sector }.toSet(), t.sectors.toSet()) }
        Tests.feature("A board can be chosen instead of dealt") { for (b in Sector.entries) eq(Shift(ShiftConfig(1, sector = b)).sector, b) }
    }

    Tests.area("TIE", "Tiers and ranks", "Tuning.kt", "ContentTests.kt") {
        Tests.feature("Harder tiers pay more") { eq(Tier.entries.map { it.payout }, Tier.entries.map { it.payout }.sorted()); eq(Tier.entries.map { it.payout }.toSet().size, 4) }
        for (t in Tier.entries) {
            for ((i, r) in Rank.entries.drop(1).withIndex()) Tests.feature("On ${t.title}, ${t.floors[i]} points earns ${if (r == Rank.A || r == Rank.S) "an" else "a"} $r") {
                eq(t.rankOf(t.floors[i]), r); eq(t.rankOf(t.floors[i] - 1), Rank.entries[i])
            }
            Tests.feature("${t.title} can be chosen by name or by its first letter") { eq(Tier.parse(t.name.lowercase()), t); eq(Tier.parse(t.name.take(1)), t) }
            Tests.feature("A careless courier who never waits for a gap survives ${t.title} less than half the time") { yes((1L..60L).count { careless(ShiftConfig(it, t)).phase == Phase.WON } < 30) }
        }
        Tests.feature("Every drone kind appears on Elite") { eq((Tier.ELITE.opening + Tier.ELITE.waves.flatten()).toSet(), DroneKind.entries.toSet()) }
        Tests.guard("a shift's rank follows its score") { val s = Bot.play(ShiftConfig(3, Tier.ROOKIE), 4, 10); eq(s.rank.ordinal, Tier.ROOKIE.floors.count { s.score >= it }) }
    }

    Tests.area("MUT", "Mutators", "Tuning.kt", "ContentTests.kt") {
        fun with(m: Mutator) = Shift(ShiftConfig(4, Tier.AGENT, mutators = setOf(m)))
        Tests.feature("Rush hour ends the shift at turn 30") { val s = wander(ShiftConfig(4, Tier.ROOKIE, mutators = setOf(Mutator.RUSH))); eq(s.rules.turnLimit, 30); yes(s.turn <= 30) }
        Tests.feature("Rush hour moves the waves up to turns 11 and 22") { eq(with(Mutator.RUSH).waveTurns, listOf(11, 22)) }
        Tests.feature("Swarm adds one tracer at the start") { eq(with(Mutator.SWARM).drones.size, Tier.AGENT.opening.size + 1); eq(with(Mutator.SWARM).drones.last().kind, DroneKind.TRACER) }
        Tests.feature("Glass courier gives you one shield") { eq(with(Mutator.GLASS).shield, 1) }
        Tests.feature("A glass courier is lost on the first hit") { eq(stage("@#", mutators = setOf(Mutator.GLASS)).play("R").phase, Phase.LOST) }
        Tests.feature("Fog hides anything more than three cells away") { val s = with(Mutator.FOG); yes(s.visible(Vec(4, 1))); yes(!s.visible(Vec(4, 0))); eq(s.grid()[0][0], ' ') }
        Tests.feature("Fog moves with you") { val s = with(Mutator.FOG); s.move(Dir.UP); if (s.player.y == 3) yes(s.visible(Vec(4, 0))) }
        Tests.feature("A dry grid never spawns a cell") { wander(ShiftConfig(4, Tier.ROOKIE, mutators = setOf(Mutator.DRY))) { _, s -> eq(s.items.size, 0) } }
        Tests.feature("A dry grid never asks you to collect cells") { for (s in 1L..80L) yes(Shift(ShiftConfig(s, mutators = setOf(Mutator.DRY))).contracts.none { it == Contract.ITEMS_2 || it == Contract.ITEMS_4 }) }
        Tests.feature("Loud cargo starts at 3 shards") { yes(stage("@", cargo = 3, mutators = setOf(Mutator.LOUD)).loud); yes(!stage("@", cargo = 2, mutators = setOf(Mutator.LOUD)).loud) }
        Tests.feature("A small bag holds 4") { eq(stage("@*****", mutators = setOf(Mutator.NARROW)).play("RRRRR").cargo, 4) }
        Tests.feature("Surplus starts you on a full charge bar") { eq(with(Mutator.SURPLUS).charge, 6) }
        Tests.feature("Surplus never asks you to fill the bar it already filled") { for (s in 1L..80L) yes(Contract.FULL_CHARGE !in Shift(ShiftConfig(s, mutators = setOf(Mutator.SURPLUS))).contracts) }
        for (m in Mutator.entries) {
            Tests.feature("${m.title} ${if (m.payoutDelta > 0) "raises" else "lowers"} the payout by ${kotlin.math.abs(m.payoutDelta)} points of percent") { eq(Rules.of(Tier.AGENT, setOf(m)).payout, 125 + m.payoutDelta) }
            Tests.guard("${m.title} changes the rules and only the rules") { yes(Rules.of(Tier.AGENT, setOf(m)) != Rules.of(Tier.AGENT)); yes(m.blurb.endsWith(".")) }
        }
        Tests.feature("Mutators stack") { val r = Rules.of(Tier.AGENT, setOf(Mutator.GLASS, Mutator.NARROW)); eq(listOf(r.shieldCap, r.cargoCap, r.payout), listOf(1, 4, 195)) }
    }

    Tests.area("MOD", "Gauntlet modules", "Tuning.kt", "ContentTests.kt") {
        fun m(x: Module) = setOf(x)
        Tests.feature("Spare cell raises the shield cap to 4") { eq(Shift(ShiftConfig(1, modules = m(Module.SPARE_CELL))).shield, 4) }
        Tests.feature("Hot start begins a shift with 2 charge") { eq(Shift(ShiftConfig(1, modules = m(Module.HOT_START))).charge, 2) }
        Tests.feature("Deep pockets lets you carry 8") { eq(stage("@********", modules = m(Module.DEEP_POCKETS)).play("RRRRRRRR").cargo, 8) }
        Tests.feature("A full load of 8 banks 360 before multipliers") { eq(stage("@1", cargo = 8, modules = m(Module.DEEP_POCKETS)).play("R").score, 360) }
        Tests.feature("Light feet makes a dash cost 1") { eq(stage("@..", charge = 1, modules = m(Module.LIGHT_FEET)).play("r").charge, 0) }
        Tests.feature("Low noise makes a pulse cost 2") { eq(stage("@", charge = 2, modules = m(Module.LOW_NOISE)).play("P").charge, 0) }
        Tests.feature("Quiet soles keeps cargo quiet up to 6 shards") { yes(!stage("@", cargo = 6, modules = m(Module.QUIET_SOLES)).loud) }
        Tests.feature("Long pulse reaches 3 cells") { yes(!stage("@..S", charge = 3, modules = m(Module.LONG_PULSE)).play("P").drones[0].active) }
        Tests.feature("Close shave makes a graze worth 20") { eq(stage("@.S", modules = m(Module.CLOSE_SHAVE)).play("R").score, 20) }
        Tests.feature("Heavy shards are worth 12 each") { eq(stage("@1", cargo = 4, modules = m(Module.HEAVY_SHARDS)).play("R").score, 120) }
        Tests.feature("Chain lock survives a mismatched drop") { eq(stage("@1", cargo = 1, chain = 3, modules = m(Module.CHAIN_LOCK)).play("R").chain, 3) }
        Tests.feature("Chain lock does not survive a hit") { eq(stage("@#", chain = 3, modules = m(Module.CHAIN_LOCK)).play("R").chain, 0) }
        Tests.feature("Scavenger brings the first cell on turn 5") { for (seed in 1L..10L) { val s = Shift(ShiftConfig(seed, Tier.ROOKIE, modules = m(Module.SCAVENGER))).play("-----"); if (s.phase == Phase.RUNNING) eq(s.items.size, 1) } }
        Tests.feature("Zip bag keeps every shard aboard through a hit") { eq(stage("@#", cargo = 5, modules = m(Module.ZIP_BAG)).play("R").cargo, 5) }
        for (x in Module.entries) Tests.feature("${x.title} says what it does in one line on the draft screen") { yes(x.blurb.endsWith(".") && x.blurb.length <= 60) }
    }

    Tests.area("CON", "Contracts", "Tuning.kt", "ContentTests.kt") {
        Tests.feature("Every shift deals three different contracts") { for (s in 1L..200L) eq(Shift(s).contracts.toSet().size, 3) }
        Tests.feature("Every contract turns up") { eq((1L..300L).flatMap { Shift(it).contracts }.toSet(), Contract.entries.toSet()) }
        for (c in Contract.entries) {
            Tests.feature("\"${c.title}\" can be completed, and pays ${c.reward}") {
                var paid = false
                for (seed in 1L..4000L) {
                    if (c !in Shift(seed, Tier.ROOKIE).contracts) continue
                    val s = if (c == Contract.CLEAN_LINES || c == Contract.UNTOUCHED) Bot.play(ShiftConfig(seed, Tier.ROOKIE), 4, 10) else toward(c, seed)
                    if (c in s.completed) { paid = true; break }
                }
                yes(paid, "nobody completed it")
            }
            Tests.guard("\"${c.title}\" is judged ${if (c.atEnd) "only once the shift is survived" else "as you play"} and pays once") {
                for (seed in 1L..400L) if (c in Shift(seed).contracts) {
                    var times = 0
                    wander(ShiftConfig(seed)) { _, s ->
                        val now = s.events.filter { it.kind == EventKind.CONTRACT && it.note == c.title }
                        times += now.size
                        if (now.isNotEmpty()) { eq(now[0].amount, c.reward * 125 / 100); if (c.atEnd) eq(s.phase, Phase.WON) }
                    }
                    yes(times <= 1)
                }
            }
        }
        for (t in Tier.entries) Tests.feature("Contracts on ${t.title} pay ${t.payout}% of their face value") {
            val s = (1L..400L).asSequence().map { Bot.play(ShiftConfig(it, t), 2, 6) }.first { it.completed.isNotEmpty() }
            val replayed = Shift(s.config); var seen = 0
            for (a in s.actions) { replayed.act(a); replayed.events.filter { it.kind == EventKind.CONTRACT }.forEach { e -> seen += 1; eq(e.amount, Contract.entries.first { it.title == e.note }.reward * t.payout / 100) } }
            yes(seen > 0)
        }
    }

    Tests.area("BOT", "The house bot", "Bot.kt", "ContentTests.kt") {
        for (t in Tier.entries) {
            Tests.feature("The house bot survives ${t.title} and averages a B or better") { val runs = (1L..8L).map { Bot.play(ShiftConfig(it, t)) }; yes(runs.count { it.phase == Phase.WON } >= 7); yes(runs.map { it.score }.average() >= t.floors[1]) }
            Tests.feature("The house bot plays the same ${t.title} shift the same way every time") { eq(Bot.play(ShiftConfig(6, t), 4, 10).actions, Bot.play(ShiftConfig(6, t), 4, 10).actions) }
        }
        Tests.feature("The bot never suggests an illegal move") { wander(ShiftConfig(8, Tier.ELITE)) { b, _ -> yes(b.isLegal(Bot.choose(b, 2, 6)!!)) } }
        Tests.feature("The bot has nothing to say about a finished shift") { eq(Bot.choose(stage("@", turns = 1).play("-")), null) }
        Tests.guard("asking the bot leaves the shift untouched") { val s = Shift(8, Tier.ELITE); val was = s.render(); Bot.choose(s); eq(s.render(), was) }
        Tests.feature("The bot cannot see future spawns: its planning copy deals a different future") {
            val s = Shift(3L); val real = s.copy(); val blind = s.copy(blind = true)
            eq(real.render(), blind.render())
            for (a in Bot.play(ShiftConfig(3L), 3, 8).actions) { real.act(a); blind.act(a) }
            yes(real.render() != blind.render())
        }
        Tests.feature("The bot picks up the shard in front of it") { eq(stage("X@$1X").let { Bot.choose(it) }, Action.RIGHT) }
        Tests.feature("The bot banks a full bag when the pad is one step away") { eq(stage("@0.....", cargo = 6, turns = 3).let { Bot.choose(it) }, Action.RIGHT) }
        Tests.feature("The bot waits a turn to match the pad when nothing is chasing it") { val s = stage("X@1X", cargo = 6, turns = 10); while (s.stats.drops == 0) s.act(Bot.choose(s)!!); eq(s.stats.parityDrops, 1) }
        Tests.feature("The bot gets out of a beam") { val s = stage("@...S\n.....").play("---"); s.act(Bot.choose(s)!!); eq(s.shield, 3) }
    }
}

/** Walks straight at the nearest shard, then the pad, and never looks at a drone. */
fun careless(c: ShiftConfig): Shift {
    val s = Shift(c)
    while (s.phase == Phase.RUNNING) s.act(Action.walk(stepTo(s, if (s.cargo >= 3 || s.shards.isEmpty()) s.pad!!.pos else s.shards.minByOrNull { it.pos.distanceTo(s.player) }!!.pos)))
    return s
}

private fun stepTo(s: Shift, goal: Vec): Dir {
    val from = hashMapOf(s.player to s.player)
    val queue = ArrayDeque(listOf(s.player))
    while (queue.isNotEmpty()) {
        val c = queue.removeFirst()
        for (d in STEPS) (c + d).let { if (it !in from && s.tile(it) != Tile.WALL && s.tile(it).gate == null) { from[it] = c; queue += it } }
    }
    var at = goal
    while (from[at] != null && from[at] != s.player) at = from[at]!!
    return STEPS.firstOrNull { s.player + it == at } ?: Dir.WAIT
}

/** A courier who bends every decision toward one contract, to prove it can be done. */
private fun toward(c: Contract, seed: Long): Shift {
    val s = Shift(seed, Tier.ROOKIE)
    while (s.phase == Phase.RUNNING && c !in s.completed) {
        val want = when (c) {
            Contract.DASH_3 -> s.legalActions().firstOrNull { it.kind == ActionKind.DASH && (s.player + it.dir + it.dir) !in s.dangerCells() }
            Contract.PULSE_2, Contract.STUN_3 -> Action.PULSE.takeIf { s.isLegal(it) && (c == Contract.PULSE_2 || s.drones.any { d -> d.active && d.pos.distanceTo(s.player) <= 2 }) }
            Contract.FULL_LOAD -> if (s.cargo < 6) Action.walk(stepTo(s, s.shards.minByOrNull { it.pos.distanceTo(s.player) }!!.pos)) else null
            Contract.DASH_DROP -> s.legalActions().firstOrNull { it.kind == ActionKind.DASH && s.cargo > 0 && s.player + it.dir + it.dir == s.pad?.pos }
            Contract.DROPS_3, Contract.DROPS_5, Contract.EARLY_DROP -> if (s.cargo > 0) Action.walk(stepTo(s, s.pad!!.pos)) else null
            Contract.LATE_DROP -> if (s.cargo > 0 && s.turn < 35 && s.pad!!.pos.distanceTo(s.player) == 1) Action.WAIT else null
            Contract.ITEMS_2, Contract.ITEMS_4 -> s.items.firstOrNull()?.let { Action.walk(stepTo(s, it.first)) }
            Contract.FULL_CHARGE -> s.shards.filter { it.parity == s.parity }.minByOrNull { it.pos.distanceTo(s.player) }?.takeIf { s.cargo < 6 }?.let { Action.walk(stepTo(s, it.pos)) }
            else -> null
        }
        s.act(want?.takeIf { s.isLegal(it) } ?: Bot.choose(s, 3, 8)!!)
    }
    return s
}
