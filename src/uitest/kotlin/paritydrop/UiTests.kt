package paritydrop

import java.awt.Color
import java.awt.event.KeyEvent.*
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

private val DAY = LocalDate.of(2027, 1, 12)
private var copied = ""
private fun app(booth: Boolean = false, records: Records = Records(), profile: Profile = Profile(), seed: Long = 5) =
    App(records, profile, { DAY }, { seed }, copy = { copied = it }, booth = booth)

private fun App.key(code: Int, shift: Boolean = false, c: Char = CHAR_UNDEFINED) = apply { press(Press(code, shift, c)) }
private fun App.type(s: String) = apply { s.forEach { key(VK_UNDEFINED, c = it) } }
private fun App.open(m: MenuItem) = apply { while (menu[cursor] != m) key(VK_DOWN); key(VK_ENTER) }
private fun App.start(t: Tier = Tier.ROOKIE) = apply { open(MenuItem.START); key(VK_1 + t.ordinal); key(VK_ENTER) }
private val DIRS = mapOf(Dir.UP to VK_UP, Dir.DOWN to VK_DOWN, Dir.LEFT to VK_LEFT, Dir.RIGHT to VK_RIGHT, Dir.WAIT to VK_SPACE)
private fun App.play(a: Action) = if (a.kind == ActionKind.PULSE) key(VK_E) else key(DIRS.getValue(a.dir), a.kind == ActionKind.DASH)

/** Plays the current shift to its end with the bot's moves, typed as keys. */
private fun App.finish() = apply { while (screen == Screen.PLAY) play(Bot.choose(shift, 4, 10)!!) }
private fun App.save() = apply { if (entering) key(VK_ENTER) }

private fun App.draw(w: Int = Painter.W, h: Int = Painter.H) = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).also { Painter(this).paint(it.createGraphics(), w, h) }
private fun BufferedImage.colours() = buildMap { for (y in 0 until height step 2) for (x in 0 until width step 2) merge(getRGB(x, y), 1, Int::plus) }
private fun same(a: BufferedImage, b: BufferedImage) = (0 until a.height).all { y -> (0 until a.width).all { x -> a.getRGB(x, y) == b.getRGB(x, y) } }

private fun onScreen(s: Screen, a: App = app()): App = a.apply {
    when (s) {
        Screen.TITLE -> Unit
        Screen.TIERS -> open(MenuItem.START)
        Screen.PLAY -> { start(Tier.ELITE); repeat(6) { play(Bot.choose(shift, 2, 6)!!) } }
        Screen.PAUSE -> { start(); key(VK_ESCAPE) }
        Screen.RESULT -> { start(); finish() }
        Screen.DRAFT -> { open(MenuItem.GAUNTLET); finish() }
        Screen.RECORDS -> open(MenuItem.RECORDS)
        Screen.BADGES -> open(MenuItem.BADGES)
        Screen.GUIDE -> open(MenuItem.GUIDE)
        Screen.SETTINGS -> open(MenuItem.SETTINGS)
        Screen.CODE -> open(MenuItem.CODE)
    }
    eq(screen, s)
}

fun uiTests() {
    Tests.area("MEN", "Menus", "App.kt", "UiTests.kt") {
        for ((m, s) in mapOf(MenuItem.START to Screen.TIERS, MenuItem.LESSONS to Screen.PLAY, MenuItem.DAILY to Screen.PLAY, MenuItem.GAUNTLET to Screen.PLAY, MenuItem.RECORDS to Screen.RECORDS, MenuItem.BADGES to Screen.BADGES, MenuItem.GUIDE to Screen.GUIDE, MenuItem.CODE to Screen.CODE, MenuItem.CLASSIC to Screen.PLAY, MenuItem.SETTINGS to Screen.SETTINGS))
            Tests.feature("\"${m.title}\" on the title opens the right screen") { eq(app().open(m).screen, s) }
        Tests.feature("\"Quit\" on the title closes the game") { yes(app().open(MenuItem.QUIT).quit) }
        for (m in MenuItem.entries) Tests.guard("\"${m.title}\" has a one-line description") { yes(m.blurb.endsWith(".") && m.blurb.length < 48) }
        Tests.feature("The menu wraps round at both ends") { val a = app(); a.key(VK_UP); eq(a.cursor, a.menu.lastIndex); a.key(VK_DOWN); eq(a.cursor, 0) }
        Tests.feature("From the title, pressing Enter twice starts a shift") { val a = app(); a.key(VK_ENTER).key(VK_ENTER); eq(a.screen, Screen.PLAY); eq(a.shift.config.tier, Tier.ROOKIE) }
        for (t in Tier.entries) {
            Tests.feature("Pressing ${t.ordinal + 1} picks ${t.title}") { eq(app().open(MenuItem.START).key(VK_1 + t.ordinal).tier, t) }
            Tests.feature("Starting ${t.title} deals a ${t.title} shift") { eq(app().start(t).shift.config.tier, t) }
        }
        Tests.feature("Arrows move between tiers and wrap") { val a = app().open(MenuItem.START); a.key(VK_UP); eq(a.tier, Tier.ELITE); a.key(VK_DOWN); eq(a.tier, Tier.ROOKIE) }
        for (s in listOf(Screen.TIERS, Screen.RECORDS, Screen.BADGES, Screen.GUIDE, Screen.SETTINGS, Screen.CODE)) Tests.feature("Esc leaves the ${s.name.lowercase()} screen for the title") { eq(onScreen(s).key(VK_ESCAPE).screen, Screen.TITLE) }
        Tests.feature("The house bot plays behind the title") { val a = app(); val t = a.attract.turn; repeat(5) { a.tick(400) }; yes(a.attract.turn > t) }
        Tests.feature("When its shift ends, the bot moves on to another board") { val a = app(); val first = a.attract; repeat(60) { a.tick(3000) }; yes(a.attract !== first) }
        Tests.guard("the title demo stands still while you are playing") { val a = app().start(); val t = a.attract.turn; repeat(10) { a.tick(1000) }; eq(a.attract.turn, t) }
    }

    Tests.area("KEY", "Controls in the window", "App.kt", "UiTests.kt") {
        fun fresh() = app().apply { startShift(ShiftConfig(5, Tier.ROOKIE)) }
        fun charged() = app().apply { startShift(ShiftConfig(5, Tier.ROOKIE, mutators = setOf(Mutator.SURPLUS))) }
        for ((k, d) in listOf(VK_UP to Dir.UP, VK_DOWN to Dir.DOWN, VK_LEFT to Dir.LEFT, VK_RIGHT to Dir.RIGHT, VK_W to Dir.UP, VK_S to Dir.DOWN, VK_A to Dir.LEFT, VK_D to Dir.RIGHT)) {
            val name = getKeyText(k).lowercase().let { if (k in listOf(VK_W, VK_A, VK_S, VK_D)) it.uppercase() else "the ${d.name.lowercase()} arrow" }
            Tests.feature("Pressing $name walks ${d.name.lowercase()}") { eq(fresh().key(k).shift.actions, listOf(Action.walk(d))) }
            Tests.feature("Shift with $name dashes ${d.name.lowercase()}") { eq(charged().key(k, shift = true).shift.actions, listOf(Action.dash(d))) }
            Tests.feature("F then $name dashes ${d.name.lowercase()} with one hand") { eq(charged().key(VK_F).key(k).shift.actions, listOf(Action.dash(d))) }
        }
        for ((k, name) in listOf(VK_SPACE to "Space", VK_PERIOD to "Full stop")) Tests.feature("$name waits") { eq(fresh().key(k).shift.actions, listOf(Action.WAIT)) }
        for ((k, name) in listOf(VK_E to "E", VK_X to "X")) Tests.feature("$name pulses") { eq(charged().key(k).shift.actions, listOf(Action.PULSE)) }
        Tests.feature("Esc cancels an armed dash instead of pausing") { val a = charged().key(VK_F).key(VK_ESCAPE); eq(a.screen, Screen.PLAY); yes(!a.dashArmed) }
        Tests.feature("Without the charge, dashing explains how to earn it") { val a = fresh().key(VK_UP, shift = true); eq(a.shift.turn, 0); yes("Matched shards and grazes" in a.note) }
        Tests.feature("Without the charge, pulsing explains how to earn it") { yes("needs 3 charge" in fresh().key(VK_E).note) }
        for ((k, name) in listOf(VK_ESCAPE to "Esc", VK_P to "P", VK_Q to "Q")) Tests.feature("$name pauses a shift") { eq(fresh().key(k).screen, Screen.PAUSE) }
        Tests.feature("T turns the threat markers off and on") { val a = fresh(); a.key(VK_T); yes(!a.profile.settings.threats); a.key(VK_T); yes(a.profile.settings.threats) }
        Tests.feature("H gives the house bot's move and makes the run practice") { val a = fresh().key(VK_H); yes("house bot would" in a.note && a.assisted) }
        Tests.feature("U undoes one turn and makes the run practice") { val a = fresh().key(VK_UP).key(VK_LEFT).key(VK_U); eq(a.shift.actions, listOf(Action.UP)); yes(a.assisted) }
        Tests.guard("undo at turn 0 does nothing") { val a = fresh().key(VK_U); yes(!a.assisted); eq(a.shift.turn, 0) }
        Tests.feature("R restarts the same shift from turn 0") { val a = fresh().key(VK_UP).key(VK_UP); val c = a.shift.config; a.key(VK_R); eq(a.shift.turn, 0); eq(a.shift.config, c) }
        Tests.feature("A restarted run is ranked again, even after a hint") { yes(!fresh().key(VK_H).key(VK_R).assisted) }
        Tests.guard("keys with no job do nothing") { val a = fresh(); val was = a.shift.render(); for (k in listOf(VK_F5, VK_Z, VK_TAB, VK_SHIFT, VK_CONTROL, VK_7)) a.key(k); eq(a.shift.render(), was); eq(a.screen, Screen.PLAY) }
        Tests.feature("The pause menu goes back, restarts or leaves") {
            eq(fresh().key(VK_ESCAPE).key(VK_ENTER).screen, Screen.PLAY)
            eq(fresh().key(VK_UP).key(VK_ESCAPE).key(VK_DOWN).key(VK_ENTER).shift.turn, 0)
            eq(fresh().key(VK_ESCAPE).key(VK_UP).key(VK_ENTER).screen, Screen.TITLE)
        }
        Tests.feature("Pausing keeps the shift exactly as it was") { val a = fresh().key(VK_UP); val was = a.shift.render(); a.key(VK_P).tick(60_000); a.key(VK_P); eq(a.shift.render(), was) }
    }

    Tests.area("RES", "Results and initials", "App.kt", "UiTests.kt") {
        fun done() = app().start().finish()
        Tests.feature("A finished shift goes straight to its result") { val a = done(); eq(a.screen, Screen.RESULT); eq(a.finalScore, a.shift.score) }
        Tests.feature("A score that makes the board asks for initials") { yes(done().entering) }
        Tests.feature("Initials can be typed") { val a = done().type("vsh"); eq(String(a.initials), "VSH"); a.key(VK_ENTER); eq(a.records.best("tier-rookie")!!.initials, "VSH") }
        Tests.feature("Initials can be dialled in with the arrows alone") { val a = done(); a.key(VK_DOWN).key(VK_DOWN).key(VK_RIGHT).key(VK_UP); eq(String(a.initials), "C9A") }
        Tests.feature("The arrows move between letters without falling off either end") { val a = done(); repeat(5) { a.key(VK_RIGHT) }; eq(a.slot, 2); repeat(5) { a.key(VK_LEFT) }; eq(a.slot, 0) }
        Tests.feature("Your initials are filled in for you next time") { val a = done().type("vsh").key(VK_ENTER).key(VK_ENTER).finish(); eq(String(a.initials), "VSH") }
        Tests.feature("Saving says which place you took") { eq(done().key(VK_ENTER).place, 0) }
        Tests.feature("Esc skips the initials without saving") { val a = done().key(VK_ESCAPE); yes(!a.entering); eq(a.records.board("tier-rookie").size, 0) }
        Tests.feature("Practice runs never ask for initials or count toward achievements") { val a = app().start().key(VK_H).finish(); yes(!a.entering); eq(a.profile.career.shifts, 0) }
        Tests.feature("The result compares you with the house bot on the same shift") { val a = done(); eq(a.botScore, Bot.play(a.shift.config).score) }
        Tests.feature("Beating the house bot is remembered") { val a = (1L..60L).asSequence().map { app(seed = it).start().finish() }.first { it.shift.score > it.botScore!! }; eq(a.profile.career.botsBeaten, 1) }
        Tests.feature("C copies the replay code") { val a = done().save().key(VK_C); eq(copied, a.finalCode); yes(Codec.decode(copied) != null) }
        Tests.feature("V watches the run you just played") { val a = done().save().key(VK_V); eq(a.mode, Mode.REPLAY); eq(a.replayLength, 40) }
        Tests.feature("R replays the same shift against your own ghost") { val a = done().save(); val c = a.shift.config; val score = a.finalScore; a.key(VK_R); eq(a.shift.config, c); eq(a.ghost!!.finalScore, score) }
        Tests.feature("The ghost is your best run, not your last") { val a = done().save(); val best = a.finalScore; a.key(VK_R); repeat(40) { if (a.screen == Screen.PLAY) a.key(VK_SPACE) }; a.save().key(VK_R); eq(a.ghost!!.finalScore, best) }
        Tests.feature("With ghosts switched off there is no ghost") { val p = Profile().apply { settings.ghost = false }; val a = app(profile = p).start().finish().save().key(VK_R); eq(a.ghost, null) }
        Tests.feature("Enter plays another shift on the same tier") { val a = app().start(Tier.AGENT).finish().save().key(VK_ENTER); eq(a.screen, Screen.PLAY); eq(a.shift.config.tier, Tier.AGENT) }
        Tests.feature("Esc on the result goes to the title") { eq(done().save().key(VK_ESCAPE).screen, Screen.TITLE) }
        Tests.feature("New achievements pop up one at a time") { val a = done(); val n = a.toasts.size; yes(n > 1); a.tick(App.TOAST_MS + 1); eq(a.toasts.size, n - 1); a.tick(100); eq(a.toasts.size, n - 1) }
    }

    Tests.area("SCR", "Daily, gauntlet, lessons and Classic in the window", "App.kt", "UiTests.kt") {
        Tests.feature("The daily starts today's shift and ranks on today's board") { val a = app().open(MenuItem.DAILY); eq(a.shift.config, Daily.config(DAY)); a.finish(); if (a.entering) a.key(VK_ENTER); eq(a.records.board("daily-2027-01-12").size, 1); eq(a.profile.career.dailies, 1) }
        Tests.feature("Replaying the daily races your best daily ghost") { val a = app().open(MenuItem.DAILY).finish().save().key(VK_ENTER); eq(a.mode, Mode.DAILY); yes(a.ghost != null) }
        Tests.feature("The daily ghost comes back from the record board after a restart") { val r = Records(); app(records = r).open(MenuItem.DAILY).finish().save(); yes(app(records = r).open(MenuItem.DAILY).ghost != null) }
        for (i in 0..2) Tests.feature("On the draft screen, ${i + 1} takes the ${listOf("first", "second", "third")[i]} module") { val a = onScreen(Screen.DRAFT); val m = a.gauntlet!!.offer[i]; a.key(VK_1 + i); eq(a.gauntlet!!.modules.toList(), listOf(m)); eq(a.screen, Screen.PLAY) }
        Tests.feature("Modules can be picked with arrows and Enter") { val a = onScreen(Screen.DRAFT); val m = a.gauntlet!!.offer[1]; a.key(VK_DOWN).key(VK_ENTER); eq(a.gauntlet!!.modules.toList(), listOf(m)) }
        Tests.feature("Esc on the draft screen opens the pause menu, and back again") { val a = onScreen(Screen.DRAFT).key(VK_ESCAPE); eq(a.screen, Screen.PAUSE); a.key(VK_ESCAPE); eq(a.screen, Screen.DRAFT); eq(a.gauntlet!!.offer.size, 3) }
        Tests.feature("A whole gauntlet can be played and ranked") {
            val a = app().open(MenuItem.GAUNTLET); while (a.screen != Screen.RESULT) if (a.screen == Screen.DRAFT) a.key(VK_1) else a.play(Bot.choose(a.shift, 4, 10)!!)
            eq(a.finalScore, a.gauntlet!!.total); a.key(VK_ENTER); eq(a.records.best(Records.GAUNTLET)!!.score, a.finalScore); eq(a.profile.career.gauntlets, 1)
        }
        Tests.feature("The gauntlet has no undo") { val a = app().open(MenuItem.GAUNTLET).key(VK_UP).key(VK_U); eq(a.shift.turn, 1); yes("no undo" in a.note) }
        Tests.feature("The gauntlet has no restarts") { val a = app().open(MenuItem.GAUNTLET).key(VK_UP).key(VK_R); eq(a.shift.turn, 1); yes("no restarts" in a.note) }
        Tests.feature("A hint in a gauntlet makes the whole gauntlet practice") { val a = app().open(MenuItem.GAUNTLET).key(VK_H).finish(); if (a.screen == Screen.DRAFT) a.key(VK_1); yes(a.assisted) }
        for (l in Lesson.entries) Tests.feature("In the window, lesson ${l.ordinal + 1} can be finished and leads ${if (l == Lesson.entries.last()) "to the tier screen" else "to the next"}") {
            val a = app().open(MenuItem.LESSONS); for (x in Lesson.entries) { for (c in x.par) a.play(Action.ofCode(c)!!); yes(a.lessonDone, "lesson ${x.title} not done"); a.key(VK_ENTER); if (x == l) break }
            if (l == Lesson.entries.last()) eq(a.screen, Screen.TIERS) else eq(a.lesson.ordinal, l.ordinal + 1)
        }
        Tests.feature("A finished lesson waits for Enter and ignores other moves") { val a = app().open(MenuItem.LESSONS); for (c in Lesson.COLLECT.par) a.play(Action.ofCode(c)!!); val t = a.shift.turn; a.key(VK_UP); eq(a.shift.turn, t) }
        Tests.feature("R starts a lesson over") { eq(app().open(MenuItem.LESSONS).key(VK_RIGHT).key(VK_R).shift.turn, 0) }
        Tests.feature("Running out of turns in a lesson starts it again") { val a = app().open(MenuItem.LESSONS); repeat(40) { a.key(VK_SPACE) }; eq(a.shift.turn, 0); yes("again" in a.note) }
        Tests.feature("Classic is playable in the window") { val a = app(seed = 7).open(MenuItem.CLASSIC).key(VK_LEFT); val g = Game(seed = 7).apply { move(Dir.LEFT) }; eq(a.classic.render(), g.render()) }
        Tests.feature("R in Classic deals the next seed, as it did in v2.1") { val a = app(seed = 7).open(MenuItem.CLASSIC).key(VK_R); eq(a.classic.render(), Game(seed = 8).render()) }
        Tests.feature("Q leaves Classic") { eq(app().open(MenuItem.CLASSIC).key(VK_Q).screen, Screen.TITLE) }
        Tests.feature("A finished Classic game can make the Classic board") {
            val seed = (1L..60L).first { s -> Game(seed = s).let { g -> while (g.phase == Phase.RUNNING) g.move(g.shards.minByOrNull { it.distanceTo(g.player) }!!.let { t -> STEPS.minByOrNull { (g.player + it).distanceTo(t) }!! }); g.score > 0 } }
            val a = app(seed = seed).open(MenuItem.CLASSIC); while (a.screen == Screen.PLAY) { val g = a.classic; val t = g.shards.minByOrNull { it.distanceTo(g.player) }!!; a.key(DIRS.getValue(STEPS.minByOrNull { (g.player + it).distanceTo(t) }!!)) }
            yes(a.entering); a.key(VK_ENTER); eq(a.records.board(Records.CLASSIC).size, 1)
        }
    }

    Tests.area("BRO", "Records, codes, replays and settings screens", "App.kt", "UiTests.kt") {
        val recorded = Records().also { r -> app(records = r).start().finish().save() }
        Tests.feature("The records screen has a board for each tier, the daily, the gauntlet and Classic") { eq(app().recordKeys.size, 7) }
        Tests.feature("Left and right turn through the boards and wrap") { val a = app().open(MenuItem.RECORDS).key(VK_LEFT); eq(a.page, 6); a.key(VK_RIGHT); eq(a.page, 0) }
        Tests.feature("Enter on a record plays it back") { val a = app(records = recorded).open(MenuItem.RECORDS).key(VK_ENTER); eq(a.mode, Mode.REPLAY); eq(a.screen, Screen.PLAY) }
        Tests.guard("Enter on an empty board does nothing") { eq(app().open(MenuItem.RECORDS).key(VK_ENTER).screen, Screen.RECORDS) }
        fun watching() = app(records = recorded).open(MenuItem.RECORDS).key(VK_ENTER)
        Tests.feature("A replay plays itself") { val a = watching(); repeat(5) { a.tick(App.REPLAY_MS) }; eq(a.replayAt, 5) }
        Tests.feature("A replay ends on the recorded score") { val a = watching(); repeat(50) { a.tick(App.REPLAY_MS) }; eq(a.shift.score, recorded.best("tier-rookie")!!.score); yes(!a.playing) }
        Tests.feature("Space pauses a replay") { val a = watching().key(VK_SPACE); repeat(5) { a.tick(App.REPLAY_MS) }; eq(a.replayAt, 0) }
        Tests.feature("Right steps a replay forward one turn") { val a = watching().key(VK_RIGHT).key(VK_RIGHT); eq(a.replayAt, 2); eq(a.shift.turn, 2) }
        Tests.feature("Left steps a replay back one turn, exactly") { val a = watching().key(VK_RIGHT).key(VK_RIGHT); val two = a.shift.render(); a.key(VK_RIGHT).key(VK_LEFT); eq(a.shift.render(), two) }
        Tests.feature("Space at the end of a replay starts it again") { val a = watching(); repeat(50) { a.tick(App.REPLAY_MS) }; a.key(VK_SPACE); eq(a.replayAt, 0) }
        Tests.feature("R during a replay lets you play that shift against that run") { val a = watching().key(VK_R); eq(a.mode, Mode.SHIFT); eq(a.ghost!!.finalScore, recorded.best("tier-rookie")!!.score); yes(!a.assisted) }
        Tests.feature("Watching a replay adds nothing to your career") { val a = watching(); repeat(50) { a.tick(App.REPLAY_MS) }; eq(a.profile.career.shifts, 0) }
        Tests.feature("A replay code can be typed in and watched") { val c = recorded.best("tier-rookie")!!.code; eq(app().open(MenuItem.CODE).type(c).key(VK_ENTER).mode, Mode.REPLAY) }
        Tests.feature("A replay code can be pasted, stray line breaks and all") { val c = recorded.best("tier-rookie")!!.code; val a = app().open(MenuItem.CODE); a.paste(c.chunked(20).joinToString("\n")); eq(a.key(VK_ENTER).mode, Mode.REPLAY) }
        Tests.feature("A challenge code starts that exact shift") { val c = ShiftConfig(404, Tier.VETERAN, Sector.FOUNDRY); val a = app().open(MenuItem.CODE).type(Codec.challenge(c)).key(VK_ENTER); eq(a.shift.config, c); eq(a.mode, Mode.SHIFT) }
        Tests.feature("A damaged code says so and stays put") { val a = app().open(MenuItem.CODE).type("PD3.nope").key(VK_ENTER); eq(a.screen, Screen.CODE); yes("damaged" in a.note) }
        Tests.feature("Backspace edits the code rather than leaving") { val a = app().open(MenuItem.CODE).type("ab").key(VK_BACK_SPACE); eq(a.typed, "a"); eq(a.screen, Screen.CODE) }
        Tests.guard("pasting anywhere else does nothing") { val a = app(); a.paste("x"); eq(a.typed, "") }
        Tests.guard("an endless paste is cut off") { val a = app().open(MenuItem.CODE); a.paste("x".repeat(10_000)); eq(a.typed.length, 400) }
        Tests.feature("Left and right step through all five palettes") { val a = app().open(MenuItem.SETTINGS); val seen = (1..5).map { a.key(VK_RIGHT).profile.settings.palette }; eq(seen.toSet().size, 5); a.key(VK_LEFT); eq(a.profile.settings.palette, Palette.AMBER) }
        for ((i, name) in App.SETTINGS.withIndex().drop(1)) Tests.feature("\"$name\" can be switched off on the settings screen") { val a = app().open(MenuItem.SETTINGS); repeat(i) { a.key(VK_DOWN) }; a.key(VK_ENTER); eq(listOf(a.profile.settings.motion, a.profile.settings.threats, a.profile.settings.ghost).map { !it }.indexOf(true), i - 1) }
        Tests.feature("A setting changed in the window is there after a restart") { val f = File(Files.createTempDirectory("parity").toFile(), "p.txt"); app(profile = Profile(f)).open(MenuItem.SETTINGS).key(VK_RIGHT); eq(Profile(f).settings.palette, Palette.CLOUD) }
        Tests.feature("The field guide has four pages and the achievements two") { val g = app().open(MenuItem.GUIDE); eq((1..4).map { g.key(VK_RIGHT).page }, listOf(1, 2, 3, 0)); val b = app().open(MenuItem.BADGES); eq((1..2).map { b.key(VK_RIGHT).page }, listOf(1, 0)) }
    }

    Tests.area("BTH", "Booth mode", "App.kt, ParityDropSwing.kt", "UiTests.kt") {
        Tests.feature("In booth mode there is no Quit") { yes(MenuItem.QUIT !in app(booth = true).menu) }
        Tests.feature("An abandoned booth game returns to the title after 45 seconds") { val a = app(booth = true).start(); a.tick(44_000); eq(a.screen, Screen.PLAY); a.tick(1_000); eq(a.screen, Screen.TITLE) }
        Tests.feature("Any key keeps a booth game alive") { val a = app(booth = true).start(); a.tick(40_000); a.key(VK_UP); a.tick(40_000); eq(a.screen, Screen.PLAY) }
        Tests.feature("At home, an idle game waits for ever") { val a = app().start(); repeat(100) { a.tick(60_000) }; eq(a.screen, Screen.PLAY) }
        Tests.feature("A booth visitor who walks off mid-initials is not saved") { val a = app(booth = true).start().finish(); a.tick(46_000); eq(a.screen, Screen.TITLE); eq(a.records.board("tier-rookie").size, 0); yes(!a.entering) }
        Tests.feature("A full shift takes 40 key presses, so a booth visit stays short") { eq(app().start().finish().shift.actions.size, 40) }
    }

    Tests.area("PNT", "What is drawn", "Painter.kt, Theme.kt", "UiTests.kt") {
        for (p in Palette.entries) for (s in Screen.entries) Tests.feature("The ${s.name.lowercase()} screen draws in ${p.title}") {
            val a = onScreen(s, app(profile = Profile().apply { settings.palette = p })); a.toasts.clear(); a.tick(1000)
            val c = a.draw().colours(); val bg = Theme.of(p).bg.rgb
            yes((c[bg] ?: 0) > 2000, "background missing"); yes(c.size > 4, "only ${c.size} colours"); yes(c.filterKeys { it != bg }.values.sum() > 900, "nearly blank")
            yes(Theme.of(p).panel != Theme.of(p).bg, "panels are invisible")
        }
        for (s in Screen.entries) Tests.feature("Nothing on the ${s.name.lowercase()} screen runs off the edge") {
            val a = onScreen(s); a.toasts.clear(); a.tick(1000); val img = a.draw(); val bg = a.theme.bg.rgb
            for (y in 0 until img.height) for (x in listOf(2, 12, img.width - 13, img.width - 3)) eq(img.getRGB(x, y), bg)
            for (x in 0 until img.width) for (y in listOf(2, img.height - 3)) eq(img.getRGB(x, y), bg)
        }
        for (p in Palette.entries) {
            val t = Theme.of(p)
            for ((name, c, floor) in listOf(Triple("text", t.text, 7.0), Triple("quiet text", t.dim, 4.5), Triple("the 0 colour", t.zero, 4.5), Triple("the 1 colour", t.one, 4.5), Triple("danger", t.danger, 4.5), Triple("good news", t.good, 4.5)))
                Tests.feature("In ${p.title}, $name has at least $floor:1 contrast") { val r = Theme.contrast(c, t.bg); yes(r >= floor, "%.2f:1".format(r)) }
            Tests.feature("In ${p.title}, a highlighted row is readable") { val r = Theme.contrast(t.ink, t.one); yes(r >= 4.5, "%.2f:1".format(r)) }
        }
        fun icons(page: Int, step: Int, n: Int): List<Set<Int>> {
            val a = app().open(MenuItem.GUIDE); repeat(page) { a.key(VK_RIGHT) }; val img = a.draw(); val bg = a.theme.bg.rgb
            return (0 until n).map { i -> val cy = 146 + i * step; (0 until 60 * 60).filter { k -> img.getRGB(64 + k % 60, cy - 30 + k / 60) != bg }.toSet() }
        }
        val shapes = icons(1, 64, 8)
        for (k in DroneKind.entries) Tests.feature("The ${k.title} can be told from every other drone by shape alone") {
            val mine = shapes[k.ordinal]; yes(mine.size > 200)
            for (o in DroneKind.entries) if (o != k) { val other = shapes[o.ordinal]; val differ = (mine - other).size + (other - mine).size; yes(differ > minOf(mine.size, other.size) / 5, "too like ${o.title}: $differ of ${mine.size}") }
        }
        Tests.feature("0 and 1 are told apart by shape, not only colour") {
            val a = app().open(MenuItem.GUIDE).draw(); val bg = Theme.of(Palette.NIGHT).bg.rgb
            yes(a.getRGB(130, 210) == bg, "0 should be hollow"); yes(a.getRGB(270, 210) != bg, "1 should be solid")
        }
        for ((w, h) in listOf(640 to 360, 1920 to 1080, 1024 to 768, 900 to 1200)) Tests.feature("At $w by $h the picture is scaled to fit and centred") {
            val img = app().open(MenuItem.SETTINGS).draw(w, h); val bg = Theme.of(Palette.NIGHT).bg.rgb
            val xs = (0 until w).filter { x -> (0 until h).any { img.getRGB(x, it) != bg } }; val ys = (0 until h).filter { y -> (0 until w).any { img.getRGB(it, y) != bg } }
            val scale = minOf(w / 1280.0, h / 720.0); yes(kotlin.math.abs(xs.first() - ((w - 1280 * scale) / 2 + 52 * scale)) < 3, "left edge at ${xs.first()}"); yes(ys.last() < h)
        }
        Tests.feature("With motion off, a waiting screen does not move at all") { val a = app(profile = Profile().apply { settings.motion = false }).start(Tier.ELITE); repeat(3) { a.play(Bot.choose(a.shift, 2, 6)!!) }; a.tick(1000); val one = a.draw(); a.tick(333); yes(same(one, a.draw())) }
        Tests.feature("With motion off, moves land at once instead of sliding") { val a = app(profile = Profile().apply { settings.motion = false; settings.threats = false }).start(); a.key(VK_LEFT); val b = a.draw(); a.tick(1000); val (x, y) = a.shift.player; eq(b.getRGB(40 + x * 68 + 14, 64 + y * 68 + 34), a.draw().getRGB(40 + x * 68 + 14, 64 + y * 68 + 34)) }
        Tests.feature("The courier is drawn in the colour of its bit") {
            for (wait in 0..1) { val a = app().start(); repeat(wait) { a.key(VK_SPACE) }; a.tick(1000); val (x, y) = a.shift.player; eq(Color(a.draw().getRGB(40 + x * 68 + 14, 64 + y * 68 + 34)), a.theme.of(a.shift.parity)) }
        }
        Tests.feature("A parity drop is celebrated on the grid") { val a = app().start(); while (a.effects.none { it.event.kind == EventKind.PARITY_DROP }) a.play(Bot.choose(a.shift, 4, 10)!!); val now = a.draw(); a.tick(1000); yes(a.effects.isEmpty()); yes(!same(now, a.draw())) }
        Tests.feature("Under fog, hidden cells give nothing away") {
            val a = app().apply { startShift(ShiftConfig(4, Tier.ROOKIE, Sector.OPEN_GRID, setOf(Mutator.FOG))) }; a.tick(1000); val img = a.draw(); var hidden = 0
            for (y in 0..8) for (x in 0..8) if (!a.shift.visible(Vec(x, y))) { hidden += 1; eq(img.getRGB(40 + x * 68 + 34, 64 + y * 68 + 34), a.theme.panel.rgb) }; yes(hidden > 0)
        }
        for (c in "PARITYDROP".toSet().sorted() + ('0'..'9')) Tests.guard("the pixel face has a 5 by 7 '$c'") { val r = PixelFont.rows(c); eq(r.size, 7); yes(r.all { it.length == 5 } && r.any { '#' in it }) }
        Tests.feature("The last five turns are flagged on the HUD, earlier turns are not") {
            val a = app().start()
            while (a.shift.turn < 34 && a.shift.phase == Phase.RUNNING) a.play(Bot.choose(a.shift, 2, 6)!!)
            eq(turnsUrgent(a.shift), false)
            while (a.shift.turn < 35 && a.shift.phase == Phase.RUNNING) a.play(Bot.choose(a.shift, 2, 6)!!)
            if (a.shift.phase == Phase.RUNNING) { eq(turnsUrgent(a.shift), true); eq(a.shift.rules.turnLimit - a.shift.turn <= 5, true) }
        }
        Tests.feature("The urgency cue uses the danger colour on the HUD") {
            val a = app().start()
            while (a.shift.turn < 36 && a.shift.phase == Phase.RUNNING) a.play(Bot.choose(a.shift, 4, 10)!!)
            if (a.shift.phase == Phase.RUNNING) {
                val img = a.draw(); val danger = a.theme.danger.rgb
                var found = false
                for (y in 30 until 70) for (x in 900 until 1232) if (img.getRGB(x, y) == danger) found = true
                yes(found, "no danger-coloured cue near the turn counter")
            }
        }
        Tests.guard("drawing never changes the game") { val a = onScreen(Screen.PLAY); val was = a.shift.render(); repeat(3) { a.draw() }; eq(a.shift.render(), was) }
        Tests.guard("a thousand random key presses never crash the app or the painter") {
            val codes = listOf(VK_UP, VK_DOWN, VK_LEFT, VK_RIGHT, VK_ENTER, VK_SPACE, VK_ESCAPE, VK_E, VK_F, VK_H, VK_U, VK_R, VK_T, VK_P, VK_Q, VK_C, VK_V, VK_1, VK_2, VK_3, VK_BACK_SPACE)
            for (seed in 1L..6L) { val a = app(seed = seed); val r = Rng(seed); repeat(1000) { i -> a.key(codes[r.next(codes.size)], r.next(6) == 0); a.tick(r.next(500).toLong()); if (i % 40 == 0) a.draw(320, 180) } }
        }
    }
}
