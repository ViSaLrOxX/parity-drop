package paritydrop

import java.time.LocalDate

/** The terminal front end. Takes its input and output as functions so tests can play it line by line. */
class Terminal(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val records: Records = Records(),
    private val profile: Profile = Profile(),
    private val colour: Boolean = false,
    private val clear: Boolean = false,
    private val today: LocalDate = LocalDate.now(),
    private val freshSeed: () -> Long = { System.currentTimeMillis() % 1_000_000 },
) {
    /** Runs one command. Returns a process exit code: 0 for success, 1 for a bad request, 2 for a code that failed to verify. */
    fun run(args: List<String>): Int {
        val rest = args.drop(1)
        when (val command = args.firstOrNull()) {
            null, "play" -> return play(rest)
            "classic" -> classic(rest.firstOrNull()?.toLongOrNull() ?: freshSeed())
            "daily" -> finishShift(playShift(Daily.config(today)) ?: return 0, Records.dailyKey(today.toString()), daily = true)
            "gauntlet" -> gauntlet(rest.firstOrNull()?.toLongOrNull() ?: freshSeed())
            "lessons" -> lessons()
            "demo" -> demo(rest.firstOrNull()?.toLongOrNull() ?: 7, Tier.parse(rest.getOrElse(1) { "agent" }) ?: Tier.AGENT)
            "watch" -> return watch(rest.firstOrNull().orEmpty())
            "verify" -> return verify(rest.firstOrNull().orEmpty())
            "scores" -> scores()
            "guide" -> guide()
            "help", "--help" -> say(HELP)
            "version", "--version" -> say("PARITY DROP $VERSION")
            else -> {
                // v2.1 took a bare seed, so a bare seed still works.
                if (command.toLongOrNull() != null) return play(listOf("--seed") + args)
                say("Unknown command \"$command\". Try: help")
                return 1
            }
        }
        return 0
    }

    private fun play(args: List<String>): Int {
        fun option(name: String) = args.indexOf(name).takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
        option("--code")?.let { code ->
            val replay = Codec.decode(code)
            if (replay == null) {
                say("That code is damaged or incomplete. Codes look like PD3.A.-.0.0.-.16..86c1")
                return 2
            }
            finishShift(playShift(replay.config) ?: return 0, Records.tierKey(replay.config.tier))
            return 0
        }
        val tier = option("--tier")?.let { Tier.parse(it) ?: return bad("tier", it, Tier.entries.map { t -> t.name.lowercase() }) } ?: Tier.AGENT
        val sector = option("--board")?.let { b ->
            Sector.entries.firstOrNull { it.name.equals(b.replace('-', '_'), true) }
                ?: return bad("board", b, Sector.entries.map { it.name.lowercase().replace('_', '-') })
        }
        val seed = option("--seed")?.let { it.toLongOrNull() ?: return bad("seed", it, listOf("any whole number")) } ?: freshSeed()
        finishShift(playShift(ShiftConfig(seed, tier, sector)) ?: return 0, Records.tierKey(tier))
        return 0
    }

    private fun bad(what: String, value: String, valid: List<String>): Int {
        say("There is no $what \"$value\". Choose from: ${valid.joinToString(", ")}")
        return 1
    }

    private class Run(val shift: Shift, val assisted: Boolean)

    /** Plays until the shift ends. Null if the player quit. */
    private fun playShift(config: ShiftConfig): Run? {
        var shift = Shift(config)
        var assisted = false
        var threats = false
        show(frame(shift, threats))
        while (shift.phase == Phase.RUNNING) {
            val line = read() ?: return null
            val keys = line.trim().ifEmpty { "." }
            var note = ""
            for (key in keys) {
                if (shift.phase != Phase.RUNNING) break
                val action = ACTIONS[key]
                when {
                    action != null -> if (!shift.act(action)) note = refusal(shift, action)
                    key == 'h' -> {
                        assisted = true
                        note = "The house bot would ${Bot.choose(shift)!!.title}. This run is now practice."
                    }

                    key == 'u' -> {
                        assisted = true
                        val earlier = shift.actions.dropLast(1)
                        shift = Shift(config).also { s -> earlier.forEach { s.act(it) } }
                        note = "Undone. This run is now practice."
                    }

                    key == 't' -> threats = !threats
                    key == '?' -> note = KEYS
                    key == 'q' -> return null
                }
                if (note.isNotEmpty()) break
            }
            show(frame(shift, threats))
            if (note.isNotEmpty()) say(note)
        }
        return Run(shift, assisted)
    }

    private fun refusal(s: Shift, a: Action) = when {
        a.kind == ActionKind.PULSE -> "A pulse needs ${s.rules.pulseCost} charge. You have ${s.charge}."
        s.charge < s.rules.dashCost -> "A dash needs ${s.rules.dashCost} charge. You have ${s.charge}."
        else -> "There is nowhere to land that way."
    }

    private fun finishShift(run: Run, key: String, daily: Boolean = false) {
        val s = run.shift
        say(if (s.phase == Phase.WON) "Shift over. You scored ${s.score}, rank ${s.rank}." else "Signal lost on turn ${s.turn}. You kept ${s.score}, rank ${s.rank}.")
        for (c in s.contracts) say("  ${if (c in s.completed) "[done]" else "[    ]"} ${c.title}")
        val code = Replay.of(s).code
        say("Replay: $code")
        if (run.assisted) return say("Practice runs are not ranked.")
        profile.record(s, daily = daily).forEach { say("Achievement: ${it.title}. ${it.blurb}") }
        if (Records.belongs(key, code)) enter(key, code, s.score)
    }

    private fun enter(key: String, code: String, score: Int) {
        if (!records.qualifies(key, score)) return
        say("That makes the board. Three initials?")
        val typed = read()?.trim().orEmpty()
        if (typed.isNotEmpty()) profile.settings.initials = Records.cleanInitials(typed)
        records.add(key, profile.settings.initials, code, today.toString())?.let { say("Saved in place ${it + 1}.") }
        profile.save()
    }

    private fun classic(seed: Long) {
        val game = Game(seed = seed)
        val moves = mutableListOf<Dir>()
        show(game.render())
        while (game.phase == Phase.RUNNING) {
            val dir = when ((read() ?: return).trim().lowercase()) {
                "w" -> Dir.UP
                "s" -> Dir.DOWN
                "a" -> Dir.LEFT
                "d" -> Dir.RIGHT
                ".", "" -> Dir.WAIT
                "q" -> return
                else -> continue
            }
            moves += dir
            game.move(dir)
            show(game.render())
        }
        enter(Records.CLASSIC, ClassicCode.encode(seed, moves), game.score)
    }

    private fun gauntlet(seed: Long) {
        val g = Gauntlet(seed)
        var ranked = true
        while (!g.over) {
            say("Gauntlet shift ${g.stage + 1} of ${Gauntlet.STAGES.size}: ${g.shift.config.tier.title}, ${g.shift.sector.title}. Total ${g.total}.")
            val run = playShift(g.shift.config) ?: return
            if (run.assisted) ranked = false
            run.shift.actions.forEach { g.shift.act(it) }
            g.settle()
            profile.record(g.shift)
            while (g.offer.isNotEmpty()) {
                g.offer.forEachIndexed { i, m -> say("  ${i + 1}. ${m.title}: ${m.blurb}") }
                say("Pick a module, 1 to ${g.offer.size}:")
                g.pick(((read() ?: return).trim().toIntOrNull() ?: 0) - 1)
            }
        }
        say(if (g.won) "Gauntlet complete. Total ${g.total}." else "The gauntlet ends on shift ${g.stage + 1}. Total ${g.total}.")
        say("Replay: ${g.code}")
        profile.recordGauntlet(g).forEach { say("Achievement: ${it.title}. ${it.blurb}") }
        if (ranked) enter(Records.GAUNTLET, g.code, g.total) else say("Practice runs are not ranked.")
    }

    private fun lessons() {
        for (l in Lesson.entries) {
            var s = l.board()
            say("Lesson ${l.ordinal + 1} of ${Lesson.entries.size}: ${l.title}. ${l.text}")
            show(frame(s, false))
            while (!l.done(s)) {
                for (key in (read() ?: return).trim().ifEmpty { "." }) {
                    if (key == 'q') return
                    if (key == 'r') s = l.board()
                    ACTIONS[key]?.let { if (!s.act(it)) say(refusal(s, it)) }
                }
                if (s.phase != Phase.RUNNING && !l.done(s)) {
                    say("Try that one again.")
                    s = l.board()
                }
                show(frame(s, false))
            }
            profile.recordLesson(l).forEach { say("Achievement: ${it.title}. ${it.blurb}") }
        }
        say("That is everything. Start a shift with: play --tier rookie")
    }

    private fun demo(seed: Long, tier: Tier) {
        val s = Shift(seed, tier)
        show(frame(s, false))
        while (true) {
            s.act(Bot.choose(s) ?: break)
            show(frame(s, false))
        }
        say("The house bot scored ${s.score}, rank ${s.rank}.")
        say("Replay: ${Replay.of(s).code}")
    }

    private fun watch(code: String): Int {
        val replay = Codec.decode(code)
        val s = replay?.let { Shift(it.config) } ?: return unreadable()
        show(frame(s, false))
        for (a in replay.actions) {
            if (!s.act(a)) return unreadable()
            show(frame(s, false))
        }
        say("Final score ${s.score}.")
        return 0
    }

    private fun verify(code: String): Int {
        val (score, won) = Records.verify(code) ?: return unreadable()
        say("Verified: $score points, ${if (won) "survived" else "signal lost"}.")
        return 0
    }

    private fun unreadable(): Int {
        say("That code does not play back. It may be damaged, unfinished or from another version.")
        return 2
    }

    private fun scores() {
        if (records.keys.all { records.board(it).isEmpty() }) return say("No records yet. Finish a shift to set the first one.")
        for (key in records.keys) {
            say(key)
            records.board(key).forEachIndexed { i, r -> say("  ${(i + 1).toString().padStart(2)}. ${r.initials}  ${r.score.toString().padStart(6)}  ${if (r.won) "        " else "lost    "}${r.date}") }
        }
        if (records.rejected > 0) say("${records.rejected} saved line(s) did not replay and were left out.")
    }

    private fun guide() {
        say("Walking keeps your bit. Anything else flips it. Match the pad's bit when you drop and the drop pays double or more.\n")
        say("Keys\n$KEYS\n")
        fun section(name: String, rows: List<Triple<Char, String, String>>) {
            say(name)
            rows.forEach { (g, t, b) -> say("  ${paint(g, g.toString())}  ${t.padEnd(12)} $b") }
            say("")
        }
        section("Drones", DroneKind.entries.map { Triple(it.glyph, it.title, it.blurb) })
        section("Cells", Powerup.entries.map { Triple(it.glyph, it.title, it.blurb) })
        section("Tiles", Tile.entries.map { Triple(it.glyph, it.title, it.blurb) })
    }

    // ---- drawing ----

    /** The board on the left, everything you need to decide on the right. */
    fun frame(s: Shift, threats: Boolean): String {
        val danger = if (threats) s.dangerCells() else emptySet()
        val side = buildList {
            add("turn ${s.turn}/${s.rules.turnLimit}   ${s.sector.title}".takeIf { s.config.scenario == null } ?: "turn ${s.turn}")
            add("bit ${s.parity.bit}${if (s.jammed) "  JAMMED" else ""}${s.pad?.let { "   pad wants ${it.parity.bit}" } ?: ""}")
            add("score ${s.score}   next drop ${s.dropValue(s.cargo, s.padMatched)}")
            add("cargo ${bar(s.cargo, s.rules.cargoCap)}${if (s.loud) " LOUD" else ""}")
            add("charge ${bar(s.charge, s.rules.chargeCap)}")
            add("shield ${bar(s.shield, s.rules.shieldCap)}   chain x${s.chain + 1}")
            val fx = listOf("frozen" to s.frozenTurns, "magnet" to s.magnetTurns, "ghost" to s.ghostTurns, "wild" to s.wildTurns, "bait" to s.baitTurns, "safe" to s.graceTurns)
                .filter { it.second > 0 }.map { "${it.first} ${it.second}" } + if (s.doubled) listOf("double") else emptyList()
            add(fx.joinToString("  "))
            s.contracts.forEach { c -> add("${if (c in s.completed) "done" else "${minOf(c.progress(s), c.goal).takeIf { !c.atEnd } ?: 0}/${c.goal}"} ${c.title}") }
        }
        val sb = StringBuilder()
        for (y in 0 until maxOf(s.height, side.size)) {
            val row = if (y < s.height) (0 until s.width).joinToString("") { x ->
                val v = Vec(x, y)
                val g = s.glyphAt(v)
                paint(g, g.toString()) + if (v in danger) paint('!', "!") else " "
            } else " ".repeat(s.width * 2)
            sb.append("  ").append(row).append("   ").append(side.getOrElse(y) { "" }.trimEnd()).append('\n')
        }
        return sb.toString()
    }

    private fun bar(n: Int, cap: Int) = "|".repeat(n) + ".".repeat(maxOf(0, cap - n)) + " $n/$cap"

    private fun paint(glyph: Char, text: String): String {
        if (!colour) return text
        val c = when (glyph) {
            '@' -> 231
            '*', '0', 'o' -> 81
            '$', '1', 'i' -> 221
            'X' -> 60
            '.', '~' -> 239
            '&', '<', '>', '^', 'v' -> 140
            in DroneKind.entries.map { it.glyph }, '!' -> 203
            in Powerup.entries.map { it.glyph } -> 114
            else -> 250
        }
        return "\u001B[38;5;${c}m$text\u001B[0m"
    }

    private fun show(frame: String) = write((if (clear) "\u001B[2J\u001B[H" else "") + frame)
    private fun say(text: String) = write(text + "\n")

    companion object {
        const val VERSION = "3.0"

        val ACTIONS: Map<Char, Action> = mapOf(
            'w' to Action.UP, 's' to Action.DOWN, 'a' to Action.LEFT, 'd' to Action.RIGHT, '.' to Action.WAIT,
            'W' to Action.DASH_UP, 'S' to Action.DASH_DOWN, 'A' to Action.DASH_LEFT, 'D' to Action.DASH_RIGHT,
            'e' to Action.PULSE,
        )

        const val KEYS = "  w a s d  walk      W A S D  dash      .  wait      e  pulse\n" +
                "  t  show threats    h  hint    u  undo    ?  keys    q  quit\n" +
                "  Several keys can go on one line, like: ddsW"

        const val HELP = """PARITY DROP in the terminal

  play [--tier rookie|agent|veteran|elite] [--seed N] [--board NAME] [--code CODE]
  daily               today's shift, the same for everyone
  gauntlet [seed]     five shifts on one set of shields
  classic [seed]      the original v2.1 game
  lessons             learn it in a minute
  demo [seed] [tier]  watch the house bot
  watch CODE          play back a replay code
  verify CODE         replay a code and print its true score
  scores              the leaderboards
  guide               every drone, cell and tile
  --data DIR          keep records and settings somewhere else

A bare number is a seed, as it was in v2.1."""
    }
}
