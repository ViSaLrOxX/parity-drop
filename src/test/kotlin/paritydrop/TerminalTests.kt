package paritydrop

import java.time.LocalDate

private class Session(val out: String, val exit: Int, val records: Records, val profile: Profile)

private fun terminal(vararg args: String, typed: List<String> = emptyList(), records: Records = Records(), profile: Profile = Profile(), colour: Boolean = false): Session {
    val lines = ArrayDeque(typed)
    val out = StringBuilder()
    val t = Terminal({ lines.removeFirstOrNull() }, { out.append(it) }, records, profile, colour, today = LocalDate.of(2027, 1, 12), freshSeed = { 77 })
    val exit = t.run(args.toList())
    return Session(out.toString(), exit, records, profile)
}

private infix fun String.has(s: String) = yes(s in this, "no \"$s\" in:\n${takeLast(600)}")

fun terminalTests() {
    Tests.area("TER", "Terminal", "Terminal.kt, Main.kt", "TerminalTests.kt") {
        val keys = mapOf('U' to "w", 'D' to "s", 'L' to "a", 'R' to "d", '-' to ".", 'u' to "W", 'd' to "S", 'l' to "A", 'r' to "D", 'P' to "e")
        for ((k, a) in Terminal.ACTIONS) Tests.feature("Typing $k will ${a.title}") {
            val s = terminal("play", "--seed", "3", "--tier", "rookie", typed = listOf(k.toString(), "q"))
            if (a.kind == ActionKind.DASH || a.kind == ActionKind.PULSE) s.out has "charge. You have 0" else { val e = Shift(3, Tier.ROOKIE).apply { act(a) }; s.out has "bit ${e.parity.bit}   pad wants ${e.pad!!.parity.bit}"; s.out has "turn 1/40" }
        }
        Tests.feature("An empty line waits, as it did in v2.1") { terminal("play", "--seed", "3", typed = listOf("", "q")).out has "turn 1/40" }
        Tests.feature("Several moves can be typed on one line") { terminal("play", "--seed", "3", typed = listOf("wa.", "q")).out has "turn 3/40" }
        Tests.feature("Typing q leaves without saving anything") { val s = terminal("play", typed = listOf("w", "q")); eq(s.records.keys.size, 0); eq(s.profile.career.shifts, 0) }
        Tests.feature("The end of input ends the game cleanly") { eq(terminal("play", typed = listOf("w")).exit, 0) }
        Tests.feature("A bare number is still a seed, as in v2.1") { terminal("3", typed = listOf("q")).out has terminal("play", "--seed", "3", typed = listOf("q")).out.trim() }
        for (t in Tier.entries) Tests.feature("play --tier ${t.name.lowercase()} starts on a ${t.title} board") { val s = terminal("play", "--tier", t.name.lowercase(), "--seed", "5", typed = listOf("q")); yes(t.sectors.any { it.title in s.out }) }
        for (b in Sector.entries) Tests.feature("play --board ${b.name.lowercase().replace('_', '-')} starts on ${b.title}") { terminal("play", "--board", b.name.lowercase().replace('_', '-'), typed = listOf("q")).out has b.title }
        Tests.feature("An unknown tier lists the real ones") { val s = terminal("play", "--tier", "legend"); eq(s.exit, 1); s.out has "rookie, agent, veteran, elite" }
        Tests.feature("An unknown board lists the real ones") { val s = terminal("play", "--board", "moon"); eq(s.exit, 1); s.out has "gatehouse" }
        Tests.feature("A seed that is not a number is refused") { eq(terminal("play", "--seed", "seven").exit, 1) }
        Tests.feature("An unknown command points to help") { val s = terminal("dance"); eq(s.exit, 1); s.out has "Try: help" }
        for (c in listOf("play", "daily", "gauntlet", "classic", "lessons", "demo", "watch", "verify", "scores", "guide", "--data")) Tests.feature("Help covers $c") { terminal("help").out has "\n  $c" }
        Tests.guard("the version is 3.0") { terminal("--version").out has "3.0" }
        Tests.feature("h asks the house bot, and makes the run practice") { terminal("play", "--seed", "3", typed = listOf("h", "q")).out has "This run is now practice." }
        Tests.feature("u takes back the last move") { val s = terminal("play", "--seed", "3", typed = listOf("ww", "u", "q")).out; s has "Undone"; eq(Regex("turn 1/40").findAll(s).count(), 1) }
        Tests.feature("t marks the threatened cells with !") { val a = terminal("play", "--seed", "3", typed = listOf("t", "q")).out; yes(a.count { it == '!' } > 3) }
        Tests.feature("? lists the keys") { terminal("play", typed = listOf("?", "q")).out has "pulse" }
        Tests.feature("A refused dash says how much charge it needs") { terminal("play", typed = listOf("D", "q")).out has "A dash needs 2 charge. You have 0." }
        val plan = Bot.play(ShiftConfig(5, Tier.ROOKIE), 4, 10)
        val typed = plan.actions.map { keys.getValue(it.code) }
        Tests.feature("A finished shift shows its score, rank and replay code") { val s = terminal("play", "--tier", "rookie", "--seed", "5", typed = typed + "vsh").out; s has "You scored ${plan.score}, rank ${plan.rank}"; s has Replay.of(plan).code }
        Tests.feature("A finished shift ticks off its contracts") { val s = terminal("play", "--tier", "rookie", "--seed", "5", typed = typed + "vsh").out; for (c in plan.contracts) s has "${if (c in plan.completed) "[done]" else "[    ]"} ${c.title}" }
        Tests.feature("A board-worthy shift asks for initials and saves them") { val s = terminal("play", "--tier", "rookie", "--seed", "5", typed = typed + "vsh"); s.out has "Saved in place 1."; eq(s.records.best("tier-rookie")!!.initials, "VSH") }
        Tests.feature("Practice runs are not ranked") { val s = terminal("play", "--tier", "rookie", "--seed", "5", typed = listOf("h") + typed); s.out has "Practice runs are not ranked."; eq(s.records.keys.size, 0); eq(s.profile.career.shifts, 0) }
        Tests.feature("play --code starts exactly the shift in a challenge code") { val c = ShiftConfig(5, Tier.ELITE, Sector.FOUNDRY); terminal("play", "--code", Codec.challenge(c), typed = listOf("q")).out has "Foundry" }
        Tests.feature("play --code refuses a damaged code") { eq(terminal("play", "--code", "PD3.A").exit, 2) }
        Tests.feature("watch plays a replay to its end") { val s = terminal("watch", Replay.of(plan).code); eq(s.exit, 0); s.out has "Final score ${plan.score}."; eq(Regex("turn \\d+/40").findAll(s.out).count(), 41) }
        Tests.feature("watch refuses a damaged code") { eq(terminal("watch", "nope").exit, 2) }
        Tests.feature("verify prints the true score of a code") { val s = terminal("verify", Replay.of(plan).code); eq(s.exit, 0); s.out has "Verified: ${plan.score} points" }
        Tests.feature("verify fails a code that does not replay") { eq(terminal("verify", Replay.of(plan).code.dropLast(1) + "x").exit, 2) }
        Tests.feature("scores shows every board with its records") { val r = Records(); r.add("tier-rookie", "VSH", Replay.of(plan).code, "2027-01-12"); val s = terminal("scores", records = r).out; s has "VSH"; s has plan.score.toString() }
        Tests.feature("An empty leaderboard says how to fill it") { terminal("scores").out has "Finish a shift to set the first one" }
        Tests.feature("daily starts today's shift") { terminal("daily", typed = listOf("q")).out has Shift(Daily.config(LocalDate.of(2027, 1, 12))).sector.title }
        Tests.feature("demo lets the house bot play a whole shift") { val s = terminal("demo", "7", "rookie").out; s has "The house bot scored"; s has "Replay: PD3.R" }
        Tests.feature("classic plays the v2.1 game") { val s = terminal("classic", "7", typed = List(40) { "a" } + "vsh").out; val g = Game(seed = 7); s has g.render(); g.move(Dir.LEFT); s has g.render() }
        Tests.feature("The lessons can be finished from the terminal") {
            val s = terminal("lessons", typed = Lesson.entries.map { l -> l.par.map { keys.getValue(it) }.joinToString("") }); s.out has "That is everything."; eq(s.profile.career.lessons, 63)
        }
        Tests.feature("A whole gauntlet can be played from the terminal") {
            val g = botGauntlet(1); val lines = g.finished.flatMapIndexed { i, s -> s.actions.map { keys.getValue(it.code) } + if (i < g.picks.size) listOf("1") else emptyList() }
            val s = terminal("gauntlet", "1", typed = lines + "vsh"); s.out has "Total ${g.total}."; s.out has g.code; eq(s.records.best(Records.GAUNTLET)!!.score, g.total)
        }
        Tests.feature("A bad module number asks again") { val g = Gauntlet(1); val first = Bot.play(g.shift.config, 4, 10).actions.map { keys.getValue(it.code) }; val s = terminal("gauntlet", "1", typed = first + listOf("7", "x", "1", "q")).out; eq(Regex("Pick a module").findAll(s).count(), 3) }
        for (k in DroneKind.entries) Tests.feature("The terminal guide lists the ${k.title}") { terminal("guide").out has "  ${k.glyph}  ${k.title}" }
        for (k in Powerup.entries) Tests.feature("The terminal guide lists the ${k.title}") { terminal("guide").out has "  ${k.glyph}  ${k.title}" }
        Tests.feature("Colour is off unless asked for") { yes('\u001B' !in terminal("guide").out) }
        Tests.feature("In colour, the two bits get different colours") { val s = terminal("play", "--seed", "3", typed = listOf("q"), colour = true).out; s has "\u001B[38;5;81m*"; s has "\u001B[38;5;221m$" }
        Tests.guard("the plain frame and the coloured frame are the same once colour is removed") { val a = terminal("play", "--seed", "3", typed = listOf("w", "q")).out; val b = terminal("play", "--seed", "3", typed = listOf("w", "q"), colour = true).out; eq(b.replace(Regex("\u001B\\[[0-9;]*m"), ""), a) }
        Tests.feature("The frame quotes what your next drop would pay") { terminal("play", "--seed", "3", typed = listOf("q")).out has "next drop 0" }
        Tests.guard("under fog, the terminal prints nothing it should not") { val s = Shift(ShiftConfig(4, mutators = setOf(Mutator.FOG))); val f = Terminal({ null }, {}).frame(s, false); yes(s.drones.none { !s.visible(it.pos) && f.lines()[it.pos.y].getOrNull(2 + it.pos.x * 2) != ' ' }) }
    }
}
