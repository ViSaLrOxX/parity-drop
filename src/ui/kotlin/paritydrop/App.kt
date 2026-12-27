package paritydrop

import java.awt.event.KeyEvent
import java.time.LocalDate

enum class Screen { TITLE, TIERS, PLAY, PAUSE, RESULT, DRAFT, RECORDS, BADGES, GUIDE, SETTINGS, CODE }

enum class Mode { SHIFT, DAILY, GAUNTLET, LESSON, REPLAY, CLASSIC }

enum class MenuItem(val title: String, val blurb: String) {
    START("Start a shift", "Forty turns, about two minutes."),
    LESSONS("Learn to play", "Six tiny boards, about a minute."),
    DAILY("Daily shift", "One shift a day, the same for everyone."),
    GAUNTLET("Gauntlet", "Five shifts on one set of shields."),
    RECORDS("Records", "Every score here has been replayed."),
    BADGES("Achievements", "Forty things worth doing."),
    GUIDE("Field guide", "Every drone, cell and tile."),
    CODE("Enter a code", "Watch a run, or play a friend's shift."),
    CLASSIC("Classic v2.1", "The original prototype, unchanged."),
    SETTINGS("Settings", "Colours, motion and overlays."),
    QUIT("Quit", "Close the game."),
}

/** One key going down. */
data class Press(val code: Int, val shift: Boolean = false, val char: Char = KeyEvent.CHAR_UNDEFINED)

/** A short-lived effect for the painter: what happened, where, and when it started. */
data class Fx(val event: Event, val born: Long)

/**
 * Everything the window shows, with no window. Key presses and clock ticks go in, state comes out. The painter
 * reads this and the tests drive it directly, so whole sessions can be played without a display.
 */
class App(
    val records: Records = Records(),
    val profile: Profile = Profile(),
    private val today: () -> LocalDate = LocalDate::now,
    private val freshSeed: () -> Long = { System.currentTimeMillis() % 1_000_000 },
    /** Runs slow work and then hands the result back on the UI thread. */
    private val background: (work: () -> Int, done: (Int) -> Unit) -> Unit = { work, done -> done(work()) },
    private val copy: (String) -> Unit = {},
    /** Booth mode: no quitting, and an abandoned session goes back to the title by itself. */
    val booth: Boolean = false,
) {
    var screen = Screen.TITLE
        private set
    var mode = Mode.SHIFT
        private set
    var now = 0L
        private set
    var quit = false
        private set

    val menu: List<MenuItem> = MenuItem.entries.filter { !booth || it != MenuItem.QUIT }
    var cursor = 0
        private set
    var tier = Tier.ROOKIE
        private set

    // ---- the current run ----
    var shift: Shift = Shift(ShiftConfig(1, Tier.ROOKIE))
        private set
    var recordKey = ""
        private set
    var assisted = false
        private set
    var dashArmed = false
        private set
    var note = ""
        private set
    var ghost: Ghost? = null
        private set

    /** The house bot's score on this exact shift, once it has been worked out. */
    var botScore: Int? = null
        private set
    var gauntlet: Gauntlet? = null
        private set
    var lesson = Lesson.COLLECT
        private set
    val lessonDone: Boolean get() = mode == Mode.LESSON && lesson.done(shift)
    var classic = Game()
        private set
    private var classicSeed = 7L
    private val classicMoves = mutableListOf<Dir>()

    // ---- what the painter animates ----
    var turnAt = 0L
        private set
    var lastPlayer = shift.player
        private set
    var lastDrones: Map<Int, Vec> = emptyMap()
        private set
    val effects = mutableListOf<Fx>()
    val toasts = mutableListOf<Pair<String, Long>>()

    // ---- result and initials ----
    var finalScore = 0
        private set
    var finalCode = ""
        private set
    var finalWon = false
        private set
    var entering = false
        private set
    var initials = profile.settings.initials.toCharArray()
        private set
    var slot = 0
        private set
    var place: Int? = null
        private set
    private val sessionRuns = mutableMapOf<ShiftConfig, Replay>()

    // ---- browsing ----
    var page = 0
        private set
    var row = 0
        private set
    var typed = ""
        private set
    private var replay: Replay? = null
    var replayAt = 0
        private set
    var playing = true
        private set
    val replayLength: Int get() = replay?.actions?.size ?: 0
    private var replayClock = 0L

    /** The screen the pause menu is covering. */
    var pausedFrom = Screen.PLAY
        private set

    // ---- attract ----
    private var attractSeed = 11L
    var attract = Shift(ShiftConfig(attractSeed, Tier.AGENT))
        private set
    var attractAt = 0L
        private set
    var attractFrom = attract.player
        private set
    var attractDrones: Map<Int, Vec> = attract.drones.associate { it.id to it.pos }
        private set
    private var idleSince = 0L

    val theme: Theme get() = Theme.of(profile.settings.palette)
    val todayText: String get() = today().toString()

    val recordKeys: List<String>
        get() = Tier.entries.map { Records.tierKey(it) } + listOf(Records.dailyKey(todayText), Records.GAUNTLET, Records.CLASSIC)

    // ---- time ----

    fun tick(ms: Long) {
        now += ms
        effects.removeAll { now - it.born > EFFECT_MS }
        // One toast at a time; the next one starts its own clock when it reaches the front.
        if (toasts.isNotEmpty() && now - toasts[0].second > TOAST_MS) {
            toasts.removeAt(0)
            if (toasts.isNotEmpty()) toasts[0] = toasts[0].first to now
        }
        if (screen == Screen.TITLE) tickAttract()
        if (screen == Screen.PLAY && mode == Mode.REPLAY && playing && now - replayClock >= REPLAY_MS) {
            replayClock = now
            if (replayAt < replayLength) stepReplay(1) else playing = false
        }
        if (booth && screen != Screen.TITLE && now - idleSince >= BOOTH_IDLE_MS) toTitle()
    }

    private fun tickAttract() {
        val over = attract.phase != Phase.RUNNING
        if (now - attractAt < if (over) ATTRACT_PAUSE_MS else ATTRACT_MS) return
        attractAt = now
        if (over) {
            attractSeed += 1
            attract = Shift(ShiftConfig(attractSeed, Tier.entries[(attractSeed % Tier.entries.size).toInt()]))
            attractFrom = attract.player
            attractDrones = attract.drones.associate { it.id to it.pos }
            return
        }
        attractFrom = attract.player
        attractDrones = attract.drones.associate { it.id to it.pos }
        attract.act(Bot.choose(attract, depth = 4, width = 12)!!)
    }

    // ---- input ----

    fun press(p: Press) {
        idleSince = now
        when (screen) {
            Screen.TITLE -> title(p)
            Screen.TIERS -> tiers(p)
            Screen.PLAY -> when (mode) {
                Mode.REPLAY -> replayKeys(p)
                Mode.CLASSIC -> classicKeys(p)
                else -> playKeys(p)
            }

            Screen.PAUSE -> pause(p)
            Screen.RESULT -> if (entering) initialsKeys(p) else result(p)
            Screen.DRAFT -> draft(p)
            Screen.RECORDS -> recordsKeys(p)
            Screen.BADGES, Screen.GUIDE -> pages(p)
            Screen.SETTINGS -> settings(p)
            Screen.CODE -> codeKeys(p)
        }
    }

    private fun Press.dir(): Dir? = when (code) {
        KeyEvent.VK_UP, KeyEvent.VK_W -> Dir.UP
        KeyEvent.VK_DOWN, KeyEvent.VK_S -> Dir.DOWN
        KeyEvent.VK_LEFT, KeyEvent.VK_A -> Dir.LEFT
        KeyEvent.VK_RIGHT, KeyEvent.VK_D -> Dir.RIGHT
        else -> null
    }

    private val Press.confirms get() = code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE
    private val Press.backs get() = code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_BACK_SPACE

    private fun wrap(i: Int, size: Int) = ((i % size) + size) % size

    private fun title(p: Press) {
        when (p.dir()) {
            Dir.UP -> cursor = wrap(cursor - 1, menu.size)
            Dir.DOWN -> cursor = wrap(cursor + 1, menu.size)
            else -> Unit
        }
        if (p.confirms) choose(menu[cursor])
    }

    private fun choose(item: MenuItem) {
        page = 0
        row = 0
        note = ""
        when (item) {
            MenuItem.START -> screen = Screen.TIERS
            MenuItem.LESSONS -> startLesson(Lesson.COLLECT)
            MenuItem.DAILY -> start(Daily.config(today()), Mode.DAILY, Records.dailyKey(todayText))
            MenuItem.GAUNTLET -> {
                gauntlet = Gauntlet(freshSeed())
                assisted = false
                start(gauntlet!!.shift, Mode.GAUNTLET, Records.GAUNTLET)
            }

            MenuItem.RECORDS -> screen = Screen.RECORDS
            MenuItem.BADGES -> screen = Screen.BADGES
            MenuItem.GUIDE -> screen = Screen.GUIDE
            MenuItem.SETTINGS -> screen = Screen.SETTINGS
            MenuItem.CODE -> {
                typed = ""
                screen = Screen.CODE
            }

            MenuItem.CLASSIC -> startClassic(freshSeed())
            MenuItem.QUIT -> quit = true
        }
    }

    private fun tiers(p: Press) {
        val i = tier.ordinal
        when (p.dir()) {
            Dir.UP, Dir.LEFT -> tier = Tier.entries[wrap(i - 1, Tier.entries.size)]
            Dir.DOWN, Dir.RIGHT -> tier = Tier.entries[wrap(i + 1, Tier.entries.size)]
            else -> Unit
        }
        if (p.code in KeyEvent.VK_1..KeyEvent.VK_4) tier = Tier.entries[p.code - KeyEvent.VK_1]
        if (p.confirms) startShift(ShiftConfig(freshSeed(), tier))
        if (p.backs) toTitle()
    }

    // ---- starting things ----

    /** Starts a ranked shift. Also the entry point for `--seed` on the command line. */
    fun startShift(config: ShiftConfig) {
        tier = config.tier
        start(config, Mode.SHIFT, Records.tierKey(config.tier))
    }

    private fun start(config: ShiftConfig, mode: Mode, key: String) {
        assisted = false
        start(Shift(config), mode, key)
        if (profile.settings.ghost) {
            val rival = sessionRuns[config] ?: records.board(key).firstNotNullOfOrNull { r -> Codec.decode(r.code)?.takeIf { it.config == config } }
            ghost = rival?.let { Ghost.of(it) }
        }
    }

    private fun start(s: Shift, mode: Mode, key: String) {
        shift = s
        this.mode = mode
        recordKey = key
        ghost = null
        botScore = null
        dashArmed = false
        note = ""
        effects.clear()
        settleAnimation()
        screen = Screen.PLAY
        if (mode != Mode.LESSON) background({ Bot.play(s.config).score }) { if (shift.config == s.config) botScore = it }
    }

    private fun startLesson(l: Lesson) {
        lesson = l
        start(l.board(), Mode.LESSON, "")
    }

    private fun startClassic(seed: Long) {
        classicSeed = seed
        classic = Game(seed = seed)
        classicMoves.clear()
        mode = Mode.CLASSIC
        recordKey = Records.CLASSIC
        note = ""
        assisted = false
        screen = Screen.PLAY
    }

    private fun startReplay(r: Replay) {
        replay = r
        replayAt = 0
        playing = true
        replayClock = now
        shift = Shift(r.config)
        mode = Mode.REPLAY
        ghost = null
        botScore = null
        note = ""
        effects.clear()
        settleAnimation()
        screen = Screen.PLAY
    }

    private fun settleAnimation() {
        lastPlayer = shift.player
        lastDrones = shift.drones.associate { it.id to it.pos }
        turnAt = now - EFFECT_MS
    }

    private fun toTitle() {
        screen = Screen.TITLE
        idleSince = now
        attractAt = now
        entering = false
    }

    // ---- playing ----

    private fun playKeys(p: Press) {
        if (p.code == KeyEvent.VK_ESCAPE || p.code == KeyEvent.VK_P || p.code == KeyEvent.VK_Q) {
            if (dashArmed) dashArmed = false else openPause()
            return
        }
        if (lessonDone) {
            if (p.confirms) nextLesson()
            return
        }
        val dir = p.dir()
        when {
            dir != null -> take(if (p.shift || dashArmed) Action.dash(dir) else Action.walk(dir))
            p.code == KeyEvent.VK_SPACE || p.code == KeyEvent.VK_PERIOD -> take(Action.WAIT)
            p.code == KeyEvent.VK_E || p.code == KeyEvent.VK_X -> take(Action.PULSE)
            p.code == KeyEvent.VK_F -> dashArmed = !dashArmed
            p.code == KeyEvent.VK_T -> toggle { threats = !threats }
            p.code == KeyEvent.VK_H -> {
                assisted = true
                note = "The house bot would ${Bot.choose(shift)!!.title}. This run is now practice."
            }

            p.code == KeyEvent.VK_U -> undo()
            p.code == KeyEvent.VK_R -> restart()
        }
    }

    private fun toggle(change: Settings.() -> Unit) {
        profile.settings.change()
        profile.save()
    }

    private fun undo() {
        if (shift.actions.isEmpty()) return
        if (mode == Mode.GAUNTLET) {
            note = "The gauntlet has no undo."
            return
        }
        assisted = true
        val keep = shift.actions.dropLast(1)
        shift = fresh().also { s -> keep.forEach { s.act(it) } }
        settleAnimation()
        note = "Undone. This run is now practice."
    }

    private fun fresh() = Shift(shift.config)

    private fun restart() {
        when (mode) {
            Mode.GAUNTLET -> note = "The gauntlet has no restarts."
            Mode.LESSON -> startLesson(lesson)
            else -> start(shift.config, mode, recordKey)
        }
    }

    private fun take(action: Action) {
        dashArmed = false
        val from = shift.player
        val drones = shift.drones.associate { it.id to it.pos }
        if (!shift.act(action)) {
            note = when {
                action.kind == ActionKind.PULSE -> "A pulse needs ${shift.rules.pulseCost} charge. Matched shards and grazes fill it."
                shift.charge < shift.rules.dashCost -> "A dash needs ${shift.rules.dashCost} charge. Matched shards and grazes fill it."
                else -> "There is nowhere to land that way."
            }
            return
        }
        note = ""
        animate(from, drones)
        if (shift.phase != Phase.RUNNING && !lessonDone) endOfRun()
        if (lessonDone) profile.recordLesson(lesson).forEach(::toast)
    }

    private fun animate(from: Vec, drones: Map<Int, Vec>) {
        lastPlayer = from
        lastDrones = drones
        turnAt = now
        shift.events.mapTo(effects) { Fx(it, now) }
    }

    private fun toast(a: Achievement) {
        toasts += "${a.title}: ${a.blurb}" to now
    }

    private fun nextLesson() {
        val next = Lesson.entries.getOrNull(lesson.ordinal + 1)
        if (next != null) return startLesson(next)
        toasts += "That is everything. Pick a tier and start a shift." to now
        screen = Screen.TIERS
    }

    private fun endOfRun() {
        if (mode == Mode.LESSON) {
            startLesson(lesson)
            note = "Try that one again."
            return
        }
        val r = Replay.of(shift)
        if (mode != Mode.GAUNTLET) {
            if (!assisted) {
                profile.record(shift, mode == Mode.DAILY, botScore?.let { shift.score > it } ?: false).forEach(::toast)
                val best = sessionRuns[shift.config]?.run()?.score ?: -1
                if (shift.score > best) sessionRuns[shift.config] = r
            }
            return showResult(shift.score, r.code, shift.phase == Phase.WON)
        }
        val g = gauntlet!!
        g.settle()
        if (!assisted) profile.record(g.shift).forEach(::toast)
        if (g.over) {
            if (!assisted) profile.recordGauntlet(g).forEach(::toast)
            showResult(g.total, g.code, g.won)
        } else {
            row = 0
            screen = Screen.DRAFT
        }
    }

    private fun draft(p: Press) {
        if (p.code == KeyEvent.VK_ESCAPE) return openPause()
        val g = gauntlet!!
        when (p.dir()) {
            Dir.UP, Dir.LEFT -> row = wrap(row - 1, g.offer.size)
            Dir.DOWN, Dir.RIGHT -> row = wrap(row + 1, g.offer.size)
            else -> Unit
        }
        val number = p.code - KeyEvent.VK_1
        val choice = if (number in g.offer.indices) number else if (p.confirms) row else return
        g.pick(choice)
        start(g.shift, Mode.GAUNTLET, Records.GAUNTLET)
    }

    // ---- classic ----

    private fun classicKeys(p: Press) {
        when (p.code) {
            KeyEvent.VK_R -> return startClassic(classicSeed + 1)
            KeyEvent.VK_Q, KeyEvent.VK_ESCAPE -> return toTitle()
        }
        val dir = p.dir() ?: if (p.code == KeyEvent.VK_SPACE) Dir.WAIT else return
        classicMoves += dir
        classic.move(dir)
        if (classic.phase != Phase.RUNNING) showResult(classic.score, ClassicCode.encode(classicSeed, classicMoves), classic.phase == Phase.WON)
    }

    // ---- pause, result, initials ----

    private fun openPause() {
        pausedFrom = screen
        row = 0
        screen = Screen.PAUSE
    }

    private fun pause(p: Press) {
        when (p.dir()) {
            Dir.UP -> row = wrap(row - 1, PAUSE.size)
            Dir.DOWN -> row = wrap(row + 1, PAUSE.size)
            else -> Unit
        }
        val picked = row
        if (p.code == KeyEvent.VK_ESCAPE || p.code == KeyEvent.VK_P || p.confirms) {
            screen = pausedFrom
            row = 0
        }
        if (p.confirms) when (picked) {
            1 -> restart()
            2 -> toTitle()
        }
    }

    private fun showResult(score: Int, code: String, won: Boolean) {
        finalScore = score
        finalCode = code
        finalWon = won
        place = null
        slot = 0
        initials = profile.settings.initials.toCharArray()
        entering = !assisted && Records.belongs(recordKey, code) && records.qualifies(recordKey, score)
        note = ""
        screen = Screen.RESULT
    }

    private fun initialsKeys(p: Press) {
        val c = p.char.uppercaseChar()
        when {
            p.code == KeyEvent.VK_UP -> initials[slot] = LETTERS[wrap(LETTERS.indexOf(initials[slot]) - 1, LETTERS.length)]
            p.code == KeyEvent.VK_DOWN -> initials[slot] = LETTERS[wrap(LETTERS.indexOf(initials[slot]) + 1, LETTERS.length)]
            p.code == KeyEvent.VK_LEFT || p.code == KeyEvent.VK_BACK_SPACE -> slot = maxOf(0, slot - 1)
            p.code == KeyEvent.VK_RIGHT -> slot = minOf(2, slot + 1)
            p.code == KeyEvent.VK_ESCAPE -> entering = false
            p.code == KeyEvent.VK_ENTER -> {
                profile.settings.initials = String(initials)
                profile.save()
                place = records.add(recordKey, String(initials), finalCode, todayText)
                entering = false
            }

            c in LETTERS -> {
                initials[slot] = c
                slot = minOf(2, slot + 1)
            }
        }
    }

    private fun result(p: Press) {
        when {
            p.confirms -> when (mode) {
                Mode.SHIFT -> startShift(ShiftConfig(freshSeed(), tier))
                Mode.CLASSIC -> startClassic(classicSeed + 1)
                Mode.GAUNTLET -> choose(MenuItem.GAUNTLET)
                else -> start(shift.config, mode, recordKey)
            }

            p.code == KeyEvent.VK_R && (mode == Mode.SHIFT || mode == Mode.DAILY) -> start(shift.config, mode, recordKey)
            p.code == KeyEvent.VK_C -> {
                copy(finalCode)
                note = "Code copied."
            }

            p.code == KeyEvent.VK_V -> Codec.decode(finalCode)?.let { startReplay(it) }
            p.backs || p.code == KeyEvent.VK_Q -> toTitle()
        }
    }

    // ---- browsing ----

    private fun recordsKeys(p: Press) {
        val rows = records.board(recordKeys[page])
        when (p.dir()) {
            Dir.LEFT -> { page = wrap(page - 1, recordKeys.size); row = 0 }
            Dir.RIGHT -> { page = wrap(page + 1, recordKeys.size); row = 0 }
            Dir.UP -> if (rows.isNotEmpty()) row = wrap(row - 1, rows.size)
            Dir.DOWN -> if (rows.isNotEmpty()) row = wrap(row + 1, rows.size)
            else -> Unit
        }
        if (p.confirms) rows.getOrNull(row)?.let { r -> Codec.decode(r.code)?.let { startReplay(it) } }
        if (p.backs) toTitle()
    }

    private fun pages(p: Press) {
        val count = if (screen == Screen.GUIDE) GUIDE_PAGES else 2
        when (p.dir()) {
            Dir.LEFT, Dir.UP -> page = wrap(page - 1, count)
            Dir.RIGHT, Dir.DOWN -> page = wrap(page + 1, count)
            else -> if (p.confirms) page = wrap(page + 1, count)
        }
        if (p.backs) toTitle()
    }

    private fun settings(p: Press) {
        when (p.dir()) {
            Dir.UP -> row = wrap(row - 1, SETTINGS.size)
            Dir.DOWN -> row = wrap(row + 1, SETTINGS.size)
            Dir.LEFT -> change(-1)
            Dir.RIGHT -> change(1)
            else -> if (p.confirms) change(1)
        }
        if (p.backs) toTitle()
    }

    private fun change(by: Int) = toggle {
        when (row) {
            0 -> palette = Palette.entries[wrap(palette.ordinal + by, Palette.entries.size)]
            1 -> motion = !motion
            2 -> threats = !threats
            3 -> ghost = !ghost
        }
    }

    private fun codeKeys(p: Press) {
        when {
            p.code == KeyEvent.VK_ESCAPE -> toTitle()
            p.code == KeyEvent.VK_BACK_SPACE -> typed = typed.dropLast(1)
            p.code == KeyEvent.VK_ENTER -> openCode(typed)
            p.char != KeyEvent.CHAR_UNDEFINED && p.char > ' ' && typed.length < 400 -> typed += p.char
        }
    }

    /** Text arriving from the clipboard on the code screen. */
    fun paste(text: String) {
        idleSince = now
        if (screen == Screen.CODE) typed = (typed + text.filter { it > ' ' }).take(400)
    }

    private fun openCode(code: String) {
        val r = Codec.decode(code)
        when {
            r == null -> note = "That code is damaged or incomplete. Check the last four characters."
            r.actions.isEmpty() -> start(r.config, Mode.SHIFT, Records.tierKey(r.config.tier))
            Ghost.of(r) == null -> note = "That code does not play back in this version."
            else -> startReplay(r)
        }
    }

    private fun replayKeys(p: Press) {
        when {
            p.code == KeyEvent.VK_SPACE -> if (replayAt == replayLength) startReplay(replay!!) else playing = !playing
            p.dir() == Dir.RIGHT -> { playing = false; stepReplay(1) }
            p.dir() == Dir.LEFT -> { playing = false; stepReplay(-1) }
            // Take over from here: the same shift, from the start, with this run as the ghost.
            p.code == KeyEvent.VK_R -> {
                val r = replay!!
                startShift(r.config)
                ghost = Ghost.of(r)
            }

            p.backs || p.code == KeyEvent.VK_Q -> toTitle()
        }
    }

    private fun stepReplay(by: Int) {
        val to = (replayAt + by).coerceIn(0, replayLength)
        if (to == replayAt) return
        val r = replay!!
        if (by > 0) {
            val from = shift.player
            val drones = shift.drones.associate { it.id to it.pos }
            shift.act(r.actions[replayAt])
            animate(from, drones)
        } else {
            shift = Shift(r.config).also { s -> r.actions.take(to).forEach { s.act(it) } }
            settleAnimation()
        }
        replayAt = to
    }

    companion object {
        const val TURN_MS = 120L
        const val EFFECT_MS = 900L
        const val TOAST_MS = 2600L
        const val REPLAY_MS = 360L
        const val ATTRACT_MS = 380L
        const val ATTRACT_PAUSE_MS = 2600L
        const val BOOTH_IDLE_MS = 45_000L
        const val GUIDE_PAGES = 4
        const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val PAUSE = listOf("Keep playing", "Restart this shift", "Leave")
        val SETTINGS = listOf("Colours", "Motion", "Show threats", "Race ghosts")
    }
}
