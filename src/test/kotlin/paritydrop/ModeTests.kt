package paritydrop

import java.io.File
import java.nio.file.Files
import java.time.LocalDate

private val SOME_RUN by lazy { Bot.play(ShiftConfig(21, Tier.ROOKIE), 3, 8) }
private fun code(c: ShiftConfig, depth: Int = 2) = Replay.of(Bot.play(c, depth, 6)).code
private fun temp(): File = Files.createTempDirectory("parity").toFile().also { it.deleteOnExit() }
private fun roundTrip(c: ShiftConfig) { val r = Replay.of(wander(c)); val back = Codec.decode(r.code); eq(back, r); eq(back!!.run()!!.render(), r.run()!!.render()) }

/** Plays a gauntlet with the bot, taking the first module offered each time. */
fun botGauntlet(seed: Long, depth: Int = 4): Gauntlet {
    val g = Gauntlet(seed)
    while (!g.over) {
        while (g.shift.phase == Phase.RUNNING) g.shift.act(Bot.choose(g.shift, depth, 10)!!)
        g.settle()
        if (g.offer.isNotEmpty()) g.pick(0)
    }
    return g
}

private val GAUNTLET by lazy { (1L..20L).asSequence().map { botGauntlet(it) }.first { it.won } }

fun modeTests() {
    Tests.area("COD", "Replay and challenge codes", "Codec.kt", "ModeTests.kt") {
        for (t in Tier.entries) Tests.feature("A ${t.title} run survives being turned into a code and back") { for (s in 1L..5L) roundTrip(ShiftConfig(s, t)) }
        for (b in Sector.entries) Tests.feature("A code remembers that the board was ${b.title}") { roundTrip(ShiftConfig(5, Tier.VETERAN, b)) }
        for (m in Mutator.entries) Tests.feature("A code remembers ${m.title}") { roundTrip(ShiftConfig(5, mutators = setOf(m))) }
        for (m in Module.entries) Tests.feature("A code remembers the ${m.title} module") { roundTrip(ShiftConfig(5, modules = setOf(m))) }
        for (a in Action.entries) Tests.feature("In a code, '${a.code}' means ${a.title}") { eq(Action.ofCode(a.code), a); eq(Action.entries.count { it.code == a.code }, 1) }
        for (n in 1..4) Tests.guard("a code remembers starting on $n shields") { roundTrip(ShiftConfig(5, modules = setOf(Module.SPARE_CELL), shield = n)) }
        for ((name, seed) in listOf("zero" to 0L, "negative" to -987654321L, "the largest" to Long.MAX_VALUE, "the smallest" to Long.MIN_VALUE)) Tests.guard("a seed that is $name fits in a code") { roundTrip(ShiftConfig(seed)) }
        Tests.feature("A finished 40-turn run fits in under 80 characters") { yes(SOME_RUN.let { Replay.of(it).code.length } < 80) }
        Tests.feature("Changing any one character of a code makes it unreadable") {
            val c = Replay.of(SOME_RUN).code
            for (i in c.indices) { val swap = if (c[i] == 'R') 'L' else 'R'; if (swap != c[i]) eq(Codec.decode(c.replaceRange(i, i + 1, swap.toString())), null) }
        }
        Tests.feature("A code cut short is unreadable") { val c = Replay.of(SOME_RUN).code; for (n in 0 until c.length) eq(Codec.decode(c.take(n)), null) }
        Tests.feature("Spaces around a pasted code are ignored") { val r = Replay.of(SOME_RUN); eq(Codec.decode("  ${r.code}\n"), r) }
        for (junk in listOf("", ".", "........", "hello", "PD3", "PD2.A.-.0.0.-.1..0000", "PD3.A.-.zz.0.-.1.U.0000", "\u0000\uFFFF", "9".repeat(5000)))
            Tests.guard("junk is refused quietly: \"${junk.take(24).filter { it in ' '..'~' }}${if (junk.any { it !in ' '..'~' }) "(control characters)" else ""}\"") { eq(Codec.decode(junk), null); eq(Gauntlet.replay(junk), null); eq(ClassicCode.replay(junk), null); eq(Records.verify(junk), null) }
        Tests.guard("a correct checksum cannot smuggle in an unknown tier, board, mutator, module or move") {
            for (body in listOf("PD3.Z.-.0.0.-.1.", "PD3.A.z.0.0.-.1.", "PD3.A.-.zzz.0.-.1.", "PD3.A.-.0.zzzz.-.1.", "PD3.A.-.0.0.9.1.", "PD3.A.-.0.0.-.1.Q", "PD3.A.-.-1.0.-.1.")) eq(Codec.decode("$body.${Codec.checksum(body)}"), null)
        }
        Tests.feature("A challenge code carries the shift and nobody's moves") { val c = ShiftConfig(99, Tier.ELITE, Sector.FOUNDRY); val r = Codec.decode(Codec.challenge(c))!!; eq(r.config, c); eq(r.actions.size, 0) }
        Tests.feature("A replay with an illegal move does not play") { eq(Replay(ShiftConfig(1), listOf(Action.PULSE)).run(), null) }
        Tests.feature("A replay with moves after the end does not play") { eq(Replay(SOME_RUN.config, SOME_RUN.actions + Action.WAIT).run(), null) }
        Tests.guard("the checksum is CRC-16/CCITT") { eq(Codec.checksum("123456789"), "29b1") }
        Tests.guard("staged boards have no code") { yes(runCatching { Replay.of(stage("@")).code }.isFailure) }
        Tests.feature("Classic runs have codes too") { val moves = List(40) { Dir.entries[it % 5] }; val g = Game(seed = 12); val played = moves.takeWhile { (g.phase == Phase.RUNNING).also { on -> if (on) g.move(moves[g.turn]) } }; eq(ClassicCode.replay(ClassicCode.encode(12, played))!!.render(), g.render()) }
        Tests.guard("a Classic code cannot contain a dash") { val body = "PDC.1.u"; eq(ClassicCode.replay("$body.${Codec.checksum(body)}"), null) }
    }

    Tests.area("GHO", "Ghosts", "Codec.kt", "ModeTests.kt") {
        val ghost = Ghost.of(Replay.of(SOME_RUN))!!
        Tests.feature("A ghost stands where its run stood on every turn") { SOME_RUN.trail.forEachIndexed { i, v -> eq(ghost.positionAt(i), v) } }
        Tests.feature("A ghost knows its score on every turn") { val s = Shift(SOME_RUN.config); for (a in SOME_RUN.actions) { s.act(a); eq(ghost.scoreAt(s.turn), s.score) } }
        Tests.feature("You can see how far ahead of the ghost you are") { val s = Shift(SOME_RUN.config); repeat(10) { s.act(Action.WAIT) }; eq(ghost.lead(s), s.score - ghost.scoreAt(10)) }
        Tests.feature("A ghost whose run ended early waits where it stopped") { eq(ghost.positionAt(999), SOME_RUN.player); eq(ghost.scoreAt(999), SOME_RUN.score) }
        Tests.feature("A ghost only runs on the shift it was recorded on") { yes(ghost.fits(SOME_RUN.config)); yes(!ghost.fits(SOME_RUN.config.copy(seed = 22))) }
        Tests.guard("a broken replay makes no ghost") { eq(Ghost.of(Replay(ShiftConfig(1), listOf(Action.PULSE))), null) }
        Tests.guard("a ghost never touches the shift you are playing") { val s = Shift(SOME_RUN.config); val was = s.render(); ghost.lead(s); ghost.positionAt(3); eq(s.render(), was) }
    }

    Tests.area("DAY", "Daily shift", "Modes.kt", "ModeTests.kt") {
        val monday = LocalDate.of(2027, 1, 11)
        Tests.feature("Everyone gets the same shift on the same day") { eq(Shift(Daily.config(monday)).render(), Shift(Daily.config(monday)).render()) }
        Tests.feature("Every day of a year is a different shift") { eq((0L..364L).map { Daily.config(monday.plusDays(it)).seed }.toSet().size, 365) }
        for ((i, name) in listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").withIndex()) {
            val want = if (i < 3) Tier.AGENT else if (i < 5) Tier.VETERAN else Tier.ELITE
            Tests.feature("$name's daily is ${want.title}") { for (w in 0L..9L) eq(Daily.config(monday.plusDays(i + 7 * w)).tier, want) }
        }
        Tests.feature("Each daily has exactly one mutator, and all eight come round") { val all = (0L..120L).map { Daily.config(monday.plusDays(it)).mutators }; yes(all.all { it.size == 1 }); eq(all.flatten().toSet(), Mutator.entries.toSet()) }
        Tests.feature("The daily for submission day can be played and finished") { eq(Bot.play(Daily.config(LocalDate.of(2027, 1, 12)), 4, 10).phase, Phase.WON) }
    }

    Tests.area("GAU", "Gauntlet", "Modes.kt", "ModeTests.kt") {
        Tests.feature("The gauntlet is five shifts: Rookie, Agent, Agent, Veteran, Elite") { eq(Gauntlet.STAGES, listOf(Tier.ROOKIE, Tier.AGENT, Tier.AGENT, Tier.VETERAN, Tier.ELITE)); eq(GAUNTLET.finished.map { it.config.tier }, Gauntlet.STAGES) }
        Tests.feature("The gauntlet can be won") { yes(GAUNTLET.won) }
        Tests.feature("The gauntlet total is the sum of its shifts") { eq(GAUNTLET.total, GAUNTLET.finished.sumOf { it.score }) }
        Tests.feature("After each survived shift you are offered three different modules") { val g = Gauntlet(1); finish(g); eq(g.offer.toSet().size, 3) }
        Tests.feature("A module you already have is never offered again") { for (seed in 1L..6L) { val g = Gauntlet(seed); while (!g.over) { finish(g); yes(g.offer.none { it in g.modules }); if (g.offer.isNotEmpty()) g.pick(2) } } }
        Tests.feature("The module you pick is aboard for every later shift") { val g = Gauntlet(1); finish(g); val m = g.offer[1]; g.pick(1); yes(m in g.shift.config.modules); finish(g); if (!g.over) { g.pick(0); yes(m in g.shift.config.modules) } }
        Tests.feature("Picking something that is not on offer does nothing") { val g = Gauntlet(1); finish(g); yes(!g.pick(3)); yes(!g.pick(-1)); eq(g.stage, 0) }
        Tests.feature("You cannot pick before the shift is finished") { yes(!Gauntlet(1).pick(0)) }
        Tests.feature("Damage carries over, with one shield repaired between shifts") {
            var checked = 0
            for (seed in 1L..60L) {
                val g = Gauntlet(seed)
                careless(g.shift.config).actions.forEach { g.shift.act(it) }
                val left = g.shift.shield
                g.settle()
                if (g.over) continue
                g.pick(g.offer.indexOfFirst { it != Module.SPARE_CELL })
                eq(g.shift.shield, minOf(3, left + 1))
                if (left < 3) checked += 1
            }
            yes(checked > 0)
        }
        Tests.feature("Losing any shift ends the gauntlet but keeps the total") { val g = (1L..60L).map { seed -> Gauntlet(seed).also { while (it.shift.phase == Phase.RUNNING) it.shift.act(Action.UP); it.settle() } }.first { it.over }; yes(!g.won); eq(g.total, g.finished.sumOf { it.score }) }
        Tests.feature("The same seed and picks give the same gauntlet") { eq(botGauntlet(4, 2).code, botGauntlet(4, 2).code) }
        Tests.feature("A whole gauntlet fits in one code and replays to the same total") { val g = Gauntlet.replay(GAUNTLET.code)!!; eq(g.total, GAUNTLET.total); yes(g.won); eq(g.modules.toList(), GAUNTLET.modules.toList()) }
        Tests.feature("A tampered gauntlet code is refused") { val c = GAUNTLET.code; eq(Gauntlet.replay(c.replaceFirst("U", "D")), null); eq(Gauntlet.replay(c.dropLast(1)), null) }
        Tests.guard("a gauntlet code with an illegal pick is refused even with a good checksum") { val p = GAUNTLET.code.split('.').dropLast(1).toMutableList(); p[2] = "9" + p[2].drop(1); val b = p.joinToString("."); eq(Gauntlet.replay("$b.${Codec.checksum(b)}"), null) }
        Tests.guard("a half-played gauntlet does not verify as a score") { val g = Gauntlet(1); finish(g); eq(Records.verify(g.code), null) }
        Tests.guard("settling twice banks once") { val g = Gauntlet(1); finish(g); val t = g.total; yes(!g.settle()); eq(g.total, t) }
    }

    Tests.area("REC", "Records", "Records.kt", "ModeTests.kt") {
        val key = Records.tierKey(Tier.ROOKIE)
        fun rookie(seed: Long) = code(ShiftConfig(seed, Tier.ROOKIE))
        Tests.feature("A record's score comes from replaying it") { val r = Records(); val c = rookie(1); r.add(key, "VSH", c, "2027-01-12"); eq(r.best(key)!!.score, Codec.decode(c)!!.run()!!.score) }
        Tests.feature("Boards run from highest score to lowest") { val r = Records(); for (s in 1L..9L) r.add(key, "AAA", rookie(s), "d"); val x = r.board(key).map { it.score }; eq(x, x.sortedDescending()) }
        Tests.feature("A board keeps the top ten") { val r = Records(); for (s in 1L..16L) r.add(key, "AAA", rookie(s), "d"); eq(r.board(key).size, 10); eq(r.board(key)[0].score, (1L..16L).maxOf { Records.verify(rookie(it))!!.first }) }
        Tests.feature("You are told which place you took") { val r = Records(); val c = (1L..6L).map(::rookie).sortedByDescending { Records.verify(it)!!.first }; eq(r.add(key, "A", c[0], "d"), 0); eq(r.add(key, "B", c[5], "d"), 1); eq(r.add(key, "C", c[2], "d"), 1) }
        Tests.feature("The same run cannot be entered twice") { val r = Records(); r.add(key, "AAA", rookie(1), "d"); eq(r.add(key, "BBB", rookie(1), "d"), null); eq(r.board(key).size, 1) }
        Tests.feature("Zero points does not make a board") { yes(!Records().qualifies(key, 0)) }
        Tests.feature("Records are still there after a restart") { val f = File(temp(), "r.txt"); Records(f).add(key, "VSH", rookie(1), "2027-01-12"); val r = Records(f); eq(r.best(key)!!.initials, "VSH"); eq(r.best(key)!!.date, "2027-01-12"); eq(r.rejected, 0) }
        Tests.feature("A record file edited by hand loses the edited line and keeps the rest") {
            val f = File(temp(), "r.txt"); val r = Records(f); r.add(key, "AAA", rookie(1), "d"); r.add(key, "BBB", rookie(2), "d")
            f.writeText(f.readText().replaceFirst(Regex("\\.[A-Za-z-]{5}"), ".RRRRR")); val back = Records(f); eq(back.board(key).size, 1); eq(back.rejected, 1)
        }
        Tests.feature("A score typed into the record file is ignored") { val f = File(temp(), "r.txt"); f.writeText("$key\tVSH\t2027-01-12\t999999\n"); val r = Records(f); eq(r.board(key).size, 0); eq(r.rejected, 1) }
        Tests.feature("A run cannot be moved onto another tier's board") { eq(Records().add(Records.tierKey(Tier.ELITE), "AAA", rookie(1), "d"), null) }
        Tests.feature("A mutated run does not count on a tier board") { eq(Records().add(Records.tierKey(Tier.AGENT), "AAA", code(ShiftConfig(1, mutators = setOf(Mutator.SURPLUS))), "d"), null) }
        Tests.feature("The daily board takes only that day's shift") { val day = LocalDate.of(2027, 1, 12); val c = code(Daily.config(day), 4); yes(Records.belongs("daily-2027-01-12", c)); yes(!Records.belongs("daily-2027-01-13", c)); eq(Records().add("daily-2027-01-12", "AAA", c, "d"), 0) }
        Tests.feature("The gauntlet board takes only gauntlets") { eq(Records().add(Records.GAUNTLET, "AAA", GAUNTLET.code, "d"), 0); eq(Records().add(Records.GAUNTLET, "AAA", rookie(1), "d"), null) }
        Tests.feature("The Classic board takes only Classic runs") { eq(Records().add(Records.CLASSIC, "AAA", rookie(1), "d"), null) }
        Tests.feature("An unfinished run is not a record") { eq(Records.verify(Codec.challenge(ShiftConfig(1))), null) }
        Tests.feature("A lost run can still make the board, marked as lost") {
            val r = Records(); val lost = (1L..300L).map { careless(ShiftConfig(it, Tier.ROOKIE)) }.first { it.phase == Phase.LOST && it.score > 0 }
            r.add(key, "AAA", Replay.of(lost).code, "d"); yes(!r.best(key)!!.won)
        }
        for ((typed, kept) in listOf("vsh" to "VSH", "v" to "VAA", "toolong" to "TOO", "a-b" to "ABA", "" to "AAA", "x1!" to "X1A")) Tests.feature("Initials typed as \"$typed\" are kept as $kept") { eq(Records.cleanInitials(typed), kept) }
        Tests.feature("A missing record file is an empty leaderboard, not an error") { eq(Records(File(temp(), "nope/never.txt")).keys.size, 0) }
        Tests.guard("a record file full of noise loads as empty") { val f = File(temp(), "r.txt"); f.writeBytes(ByteArray(4000) { (it * 31).toByte() }); eq(Records(f).keys.size, 0) }
        Tests.guard("saving leaves no temporary file behind") { val d = temp(); Records(File(d, "r.txt")).add(key, "AAA", rookie(1), "d"); eq(d.list()!!.toList(), listOf("r.txt")) }
        Tests.guard("a folder that cannot be written to is survived") { val f = temp(); val blocked = File(f, "file").apply { writeText("x") }; yes(!Store.write(File(blocked, "r.txt"), "x")) }
        Tests.feature("The leaderboards can be wiped") { val f = File(temp(), "r.txt"); val r = Records(f); r.add(key, "AAA", rookie(1), "d"); r.clear(); eq(Records(f).board(key).size, 0) }
        Tests.feature("Ties go to whoever was there first") {
            // Two different shifts with the same score, found by search.
            val (a, b) = (1L..400L).map(::rookie).groupBy { Records.verify(it)!!.first }.filterKeys { it > 0 }.values.first { it.size > 1 }
            val r = Records(); r.add(key, "ONE", a, "d"); r.add(key, "TWO", b, "d"); eq(r.board(key).map { it.initials }, listOf("ONE", "TWO"))
        }
    }

    Tests.area("PRO", "Career and achievements", "Profile.kt", "ModeTests.kt") {
        val run = Bot.play(ShiftConfig(5, Tier.VETERAN), 4, 10)
        val careers = mapOf<Achievement, Career.() -> Unit>(
            Achievement.FIRST_SHIFT to { shifts = 1 }, Achievement.SURVIVOR to { wins = 1 }, Achievement.REGULAR to { shifts = 10 },
            Achievement.VETERAN_HAND to { shifts = 50 }, Achievement.TEN_WINS to { wins = 10 }, Achievement.FIRST_DROP to { drops = 1 },
            Achievement.FIRST_PARITY to { parityDrops = 1 }, Achievement.PARITY_25 to { parityDrops = 25 }, Achievement.PARITY_100 to { parityDrops = 100 },
            Achievement.SHARDS_100 to { shards = 100 }, Achievement.SHARDS_500 to { shards = 500 }, Achievement.GRAZE_100 to { grazes = 100 },
            Achievement.CONTRACTS_25 to { contracts = 25 }, Achievement.COLLECTOR to { itemKinds = 255 }, Achievement.TOURIST to { sectors = 4095 },
            Achievement.WIN_AGENT to { tiersWon = 2 }, Achievement.WIN_VETERAN to { tiersWon = 4 }, Achievement.WIN_ELITE to { tiersWon = 8 },
            Achievement.DAILY to { dailies = 1 }, Achievement.GAUNTLET to { gauntletWins = 1 }, Achievement.BEAT_BOT to { botsBeaten = 1 }, Achievement.STUDENT to { lessons = 63 },
        )
        val shifts = mapOf<Achievement, () -> Shift>(
            Achievement.CHAIN_2 to { stage("@0", cargo = 1, chain = 1).play("R") }, Achievement.CHAIN_4 to { stage("@0", cargo = 1, chain = 3).play("R") },
            Achievement.FULL_BAG to { stage("@1", cargo = 6).play("R") }, Achievement.BIG_500 to { stage("@0", cargo = 6, chain = 2).play("R") },
            Achievement.BIG_1000 to { stage("@0", cargo = 6, chain = 4).play("R") }, Achievement.SCORE_1000 to { stage("@0", cargo = 6, chain = 4).play("R") },
            Achievement.SCORE_2500 to { stage("@d0", cargo = 6, chain = 4, tier = Tier.ELITE).play("RR") }, Achievement.SCORE_4000 to { stage("@d0", cargo = 6, chain = 4, tier = Tier.ELITE).play("RR") },
            Achievement.UNTOUCHED to { stage("@", turns = 1).play("-") }, Achievement.LAST_SHIELD to { stage("@#.#", turns = 5).play("RR").let { s -> while (s.phase == Phase.RUNNING) s.move(Dir.RIGHT); s } },
            Achievement.GRAZER to { stage(".S.S.S.S.\n@........\n.S.S.S.S.").play("RRRRRRRR") }, Achievement.DASHER to { stage("@..", charge = 6).play("rlr").let { s -> s.stats.dashes = 6; s } },
            Achievement.CROWD to { stage("SSS\n.@.\nSSS", charge = 3).play("P") }, Achievement.PACIFIST to { stage("@", turns = 1).play("-") },
            Achievement.BUZZER to { stage("@0", cargo = 1, turns = 1).play("R") }, Achievement.NO_FLIP to { stage("@.", turns = 1).play("R") },
            Achievement.ALL_CONTRACTS to { (1L..400L).asSequence().map { Bot.play(ShiftConfig(it, Tier.ROOKIE), 3, 8) }.first { it.completed.size == 3 } },
            Achievement.RANK_S to { (1L..400L).asSequence().map { Bot.play(ShiftConfig(it, Tier.ROOKIE), 4, 10) }.first { it.rank == Rank.S } },
        )
        for (a in Achievement.entries) {
            Tests.feature("Achievement: ${a.title}. ${a.blurb}") {
                val blank = stage("@.").play("R").apply { stats.flips = 9 }
                yes(!a.earned(blank, Career()), "earned by doing nothing")
                val byCareer = careers[a]; val byShift = shifts[a]
                yes(byCareer != null || byShift != null, "no test for ${a.name}")
                if (byCareer != null) yes(a.earned(null, Career().apply(byCareer)))
                if (byShift != null) yes(a.earned(byShift(), Career()))
            }
        }
        Tests.feature("An achievement is announced once") { val p = Profile(); yes(Achievement.FIRST_SHIFT in p.record(run)); yes(Achievement.FIRST_SHIFT !in p.record(run)) }
        Tests.feature("Finished shifts add up into career totals") { val p = Profile(); p.record(run); p.record(run); eq(listOf(p.career.shifts, p.career.shards, p.career.drops), listOf(2, run.stats.shards * 2, run.stats.drops * 2)) }
        Tests.feature("Unfinished shifts and lessons do not count toward your career") { val p = Profile(); p.record(Shift(1L)); p.record(stage("@", turns = 1).play("-")); eq(p.career.shifts, 0) }
        Tests.feature("Winning on a tier is remembered per tier") { val p = Profile(); p.record(run); eq(p.career.tiersWon, 4) }
        Tests.feature("Your career survives a restart") { val f = File(temp(), "p.txt"); Profile(f).record(run); val p = Profile(f); eq(p.career.shards, run.stats.shards); yes(Achievement.SURVIVOR in p.achievements) }
        for (c in Palette.entries) Tests.feature("The ${c.title} palette is remembered after a restart") { val f = File(temp(), "p.txt"); Profile(f).apply { settings.palette = c; save() }; eq(Profile(f).settings.palette, c) }
        for ((name, set, get) in listOf<Triple<String, Settings.() -> Unit, Settings.() -> Boolean>>(
            Triple("Motion", { motion = false }, { motion }), Triple("Show threats", { threats = false }, { threats }), Triple("Race ghosts", { ghost = false }, { ghost })
        )) Tests.feature("Turning off ${name.lowercase()} is remembered after a restart") { val f = File(temp(), "p.txt"); Profile(f).apply { settings.set(); save() }; eq(Profile(f).settings.get(), false) }
        Tests.feature("Your initials are remembered after a restart") { val f = File(temp(), "p.txt"); Profile(f).apply { settings.initials = "VSH"; save() }; eq(Profile(f).settings.initials, "VSH") }
        Tests.guard("a damaged profile loads what it can") { val f = File(temp(), "p.txt"); f.writeText("shifts=abc\nwins=4\nshards=-9\n???\npalette=MAUVE\nachievements=NOPE,DAILY\n"); val p = Profile(f); eq(listOf(p.career.shifts, p.career.wins, p.career.shards), listOf(0, 4, 0)); eq(p.achievements.toList(), listOf(Achievement.DAILY)) }
        Tests.feature("Using every lesson earns the Trained achievement on the last one") { val p = Profile(); eq(Lesson.entries.map { p.recordLesson(it).size }, listOf(0, 0, 0, 0, 0, 1)) }
        Tests.guard("a finished gauntlet counts once, and a win counts as a win") { val p = Profile(); yes(Achievement.GAUNTLET in p.recordGauntlet(GAUNTLET)); eq(p.career.gauntletWins, 1); p.recordGauntlet(Gauntlet(1)); eq(p.career.gauntlets, 1) }
    }

    Tests.area("LES", "Lessons", "Modes.kt", "ModeTests.kt") {
        for (l in Lesson.entries) {
            Tests.feature("Lesson \"${l.title}\" can be finished in ${l.par.length} moves") { val s = l.board().play(l.par); yes(l.done(s)) }
            Tests.guard("lesson \"${l.title}\" is not finished before you start, or by standing still") { val s = l.board(); yes(!l.done(s)); repeat(10) { s.act(Action.WAIT) }; yes(!l.done(s)) }
            Tests.feature("Lesson \"${l.title}\" explains itself in at most 25 words") { yes(l.text.split(' ').size <= 25, "${l.text.split(' ').size} words") }
        }
        Tests.feature("The flip lesson cannot be passed by just walking in") { yes(!Lesson.FLIP.done(Lesson.FLIP.board().play("RRRR"))) }
        Tests.feature("The gate lesson cannot be passed without flipping") { eq(Lesson.GATES.board().play("RR").player, Vec(2, 2)) }
    }
}

private fun finish(g: Gauntlet) {
    while (g.shift.phase == Phase.RUNNING) g.shift.act(Bot.choose(g.shift, 3, 8)!!)
    g.settle()
}
