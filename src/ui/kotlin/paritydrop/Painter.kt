package paritydrop

import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.Polygon
import java.awt.RenderingHints
import kotlin.math.PI
import kotlin.math.sin

/** Draws an [App] on a 1280x720 stage, scaled to fit whatever it is given. Holds no state of its own. */
class Painter(private val app: App) {
    private lateinit var g: Graphics2D
    private val t: Theme get() = app.theme
    private val motion get() = app.profile.settings.motion

    fun paint(target: Graphics2D, width: Int, height: Int) {
        g = target.create() as Graphics2D
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        g.color = t.bg
        g.fillRect(0, 0, width, height)
        val scale = minOf(width / W.toDouble(), height / H.toDouble())
        g.translate((width - W * scale) / 2, (height - H * scale) / 2)
        g.scale(scale, scale)
        when (app.screen) {
            Screen.TITLE -> title()
            Screen.TIERS -> tiers()
            Screen.PLAY -> play()
            Screen.PAUSE -> { if (app.pausedFrom == Screen.DRAFT) draft() else play(); pause() }
            Screen.RESULT -> result()
            Screen.DRAFT -> draft()
            Screen.RECORDS -> records()
            Screen.BADGES -> badges()
            Screen.GUIDE -> guide()
            Screen.SETTINGS -> settings()
            Screen.CODE -> code()
        }
        toasts()
        g.dispose()
    }

    // ---- type ----

    private fun font(size: Int, bold: Boolean) = Font(Font.MONOSPACED, if (bold) Font.BOLD else Font.PLAIN, size)

    private fun text(s: String, x: Int, y: Int, size: Int = 18, c: Color = t.text, bold: Boolean = false): Int {
        g.font = font(size, bold)
        g.color = c
        g.drawString(s, x, y)
        return x + g.fontMetrics.stringWidth(s)
    }

    private fun textRight(s: String, x: Int, y: Int, size: Int = 18, c: Color = t.text, bold: Boolean = false) {
        g.font = font(size, bold)
        text(s, x - g.fontMetrics.stringWidth(s), y, size, c, bold)
    }

    /** Wraps to [width] and returns the baseline after the last line. */
    private fun para(s: String, x: Int, y: Int, width: Int, size: Int = 18, c: Color = t.text, bold: Boolean = false): Int {
        g.font = font(size, bold)
        val m = g.fontMetrics
        var line = ""
        var at = y
        for (word in s.split(' ')) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (m.stringWidth(next) > width && line.isNotEmpty()) {
                text(line, x, at, size, c, bold)
                at += size * 14 / 10
                line = word
            } else line = next
        }
        if (line.isNotEmpty()) text(line, x, at, size, c, bold)
        return at + size * 14 / 10
    }

    private fun heading(s: String) = text(s, 64, 92, 40, t.text, true)
    private fun keys(s: String, y: Int = 684) = text(s, 64, y, 17, t.dim)

    private fun alpha(a: Double, draw: () -> Unit) {
        val old = g.composite
        g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a.coerceIn(0.0, 1.0).toFloat())
        draw()
        g.composite = old
    }

    private fun stroke(w: Double, vararg dash: Float) {
        g.stroke = if (dash.isEmpty()) BasicStroke(w.toFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        else BasicStroke(w.toFloat(), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, dash, 0f)
    }

    // ---- the two bits ----

    /** A bit as a shape: 0 is a ring, 1 is a bar. Colour is the second cue, never the only one. */
    private fun bit(p: Parity, cx: Double, cy: Double, size: Double, c: Color = t.of(p)) {
        g.color = c
        val w = size * 0.24
        if (p == Parity.ZERO) {
            stroke(w)
            val r = (size - w) / 2
            g.draw(java.awt.geom.Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2))
        } else {
            g.fill(java.awt.geom.RoundRectangle2D.Double(cx - w * 0.75, cy - size / 2, w * 1.5, size, w, w))
        }
    }

    // ---- the board ----

    private fun lerp(a: Vec, b: Vec, k: Double) = (a.x + (b.x - a.x) * k) to (a.y + (b.y - a.y) * k)

    private fun board(
        s: Shift, x0: Int, y0: Int, cell: Int, since: Long, from: Vec, drones: Map<Int, Vec>,
        ghost: Vec? = null, threats: Boolean = false, fx: List<Fx> = emptyList(),
    ) {
        val k = if (motion) (since / App.TURN_MS.toDouble()).coerceIn(0.0, 1.0).let { it * (2 - it) } else 1.0
        fun cx(x: Double) = x0 + (x + 0.5) * cell
        fun cy(y: Double) = y0 + (y + 0.5) * cell
        val mine = t.of(s.parity)

        for (y in 0 until s.height) for (x in 0 until s.width) {
            val v = Vec(x, y)
            val px = x0 + x * cell
            val py = y0 + y * cell
            if (!s.visible(v)) {
                g.color = t.panel
                g.fillRect(px, py, cell, cell)
                continue
            }
            // The floor is the rule: the lit squares are the ones your bit can stand on this turn.
            if (s.tile(v) != Tile.WALL && Parity.at(v, s.turn) == s.parity) alpha(0.09) {
                g.color = mine
                g.fillRect(px, py, cell, cell)
            }
            stroke(1.0)
            g.color = t.grid
            g.drawRect(px, py, cell, cell)
            tile(s, v, px, py, cell)
        }

        if (threats) for (v in s.dangerCells()) if (s.visible(v)) {
            g.color = t.danger
            stroke(cell / 26.0)
            val a = x0 + v.x * cell + cell / 10
            val b = y0 + v.y * cell + cell / 10
            val far = cell * 8 / 10
            val n = cell / 7
            for ((qx, qy) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)) {
                val ax = a + qx * far
                val ay = b + qy * far
                g.drawLine(ax, ay, ax + if (qx == 0) n else -n, ay)
                g.drawLine(ax, ay, ax, ay + if (qy == 0) n else -n)
            }
        }
        for (d in s.drones) if (d.armed && s.frozenTurns == 0) {
            val pulse = if (motion) 0.25 + 0.15 * sin(app.now / 130.0) else 0.3
            alpha(pulse) { g.color = t.danger; s.beamOf(d).filter { s.visible(it) }.forEach { g.fillRect(x0 + it.x * cell + 2, y0 + it.y * cell + cell / 3, cell - 3, cell / 3) } }
        }

        s.pad?.let { if (s.visible(it.pos)) pad(it, s, cx(it.pos.x.toDouble()), cy(it.pos.y.toDouble()), cell) }
        for (sh in s.shards) if (s.visible(sh.pos)) bit(sh.parity, cx(sh.pos.x.toDouble()), cy(sh.pos.y.toDouble()), cell * 0.42)
        for ((v, kind) in s.items) if (s.visible(v)) item(kind, cx(v.x.toDouble()), cy(v.y.toDouble()), cell)
        for (i in s.incoming) if (s.visible(i.pos)) {
            g.color = t.danger
            stroke(cell / 20.0, cell / 9f, cell / 9f)
            g.drawOval(x0 + i.pos.x * cell + cell / 6, y0 + i.pos.y * cell + cell / 6, cell * 2 / 3, cell * 2 / 3)
            centre((i.onTurn - s.turn).toString(), cx(i.pos.x.toDouble()), cy(i.pos.y.toDouble()), cell * 2 / 5, t.danger)
        }
        s.bait?.let { v -> alpha(0.6) { courier(cx(v.x.toDouble()), cy(v.y.toDouble()), cell, t.good, "?") } }
        for (d in s.drones) if (s.visible(d.pos)) {
            val (dx, dy) = lerp(drones[d.id]?.takeIf { it.distanceTo(d.pos) <= 2 } ?: d.pos, d.pos, k)
            if (d.kind == DroneKind.JAMMER && d.active) alpha(0.10) {
                g.color = t.danger
                val r = cell * 2.5
                g.fill(java.awt.geom.Path2D.Double().apply {
                    moveTo(cx(dx), cy(dy) - r); lineTo(cx(dx) + r, cy(dy)); lineTo(cx(dx), cy(dy) + r); lineTo(cx(dx) - r, cy(dy)); closePath()
                })
            }
            alpha(if (d.active && s.frozenTurns == 0) 1.0 else 0.42) { drone(d.kind, d.heading, cx(dx), cy(dy), cell) }
            if (!d.active) centre("z${d.stun}", cx(dx), cy(dy), cell * 3 / 10, t.text)
        }
        if (ghost != null) alpha(0.35) { courier(cx(ghost.x.toDouble()), cy(ghost.y.toDouble()), cell, t.text, "@") }
        val (hx, hy) = lerp(from.takeIf { it.distanceTo(s.player) <= 3 } ?: s.player, s.player, k)
        val blink = motion && s.graceTurns > 0 && (app.now / 90) % 2 == 0L
        alpha(if (s.ghostTurns > 0 || blink) 0.55 else 1.0) { courier(cx(hx), cy(hy), cell, mine, "@") }
        if (s.wildTurns > 0) {
            stroke(cell / 18.0)
            g.color = t.of(s.parity.flipped)
            g.drawRoundRect((cx(hx) - cell * 0.42).toInt(), (cy(hy) - cell * 0.42).toInt(), cell * 84 / 100, cell * 84 / 100, cell / 4, cell / 4)
        }
        for (f in fx) effect(f, s, x0, y0, cell)
    }

    private fun tile(s: Shift, v: Vec, px: Int, py: Int, cell: Int) {
        val tile = s.tile(v)
        val mid = cell / 2
        when {
            tile == Tile.WALL -> {
                g.color = t.wall
                g.fillRect(px + 1, py + 1, cell - 1, cell - 1)
                g.color = t.bg
                alpha(0.35) { for (i in 1..3) g.fillRect(px + cell / 6, py + i * cell / 4 - 1, cell * 2 / 3, 2) }
            }

            tile.gate != null -> {
                val open = s.enterable(v) || s.player == v
                val c = t.of(tile.gate!!)
                g.color = c
                val w = cell / 7
                g.fillRect(px + 2, py + 2, w, cell - 3)
                g.fillRect(px + cell - w - 1, py + 2, w, cell - 3)
                if (!open) alpha(0.4) { g.color = c; g.fillRect(px + 2, py + 2, cell - 3, cell - 3) }
                bit(tile.gate!!, px + mid + 0.5, py + mid + 0.5, cell * 0.34, if (open) c else t.bg)
            }

            tile == Tile.WARP -> {
                g.color = t.special
                for (i in 0..2) { stroke(2.0); g.drawOval(px + cell / 6 + i * cell / 9, py + cell / 6 + i * cell / 9, cell * 2 / 3 - i * cell * 2 / 9, cell * 2 / 3 - i * cell * 2 / 9) }
            }

            tile.belt != null -> {
                val d = tile.belt!!
                g.color = t.special
                stroke(cell / 18.0)
                alpha(0.65) {
                    for (i in -1..1) {
                        val ox = px + mid + d.dx * i * cell / 4
                        val oy = py + mid + d.dy * i * cell / 4
                        val n = cell / 8
                        if (d.dx != 0) { g.drawLine(ox - d.dx * n, oy - n, ox, oy); g.drawLine(ox - d.dx * n, oy + n, ox, oy) }
                        else { g.drawLine(ox - n, oy - d.dy * n, ox, oy); g.drawLine(ox + n, oy - d.dy * n, ox, oy) }
                    }
                }
            }

            tile == Tile.STATIC -> {
                g.color = t.dim
                alpha(0.55) { for (i in 0 until 14) g.fillRect(px + 5 + (i * 37 + v.x * 11) % (cell - 10), py + 5 + (i * 23 + v.y * 17) % (cell - 10), cell / 10, 2) }
            }
        }
    }

    private fun pad(p: Pad, s: Shift, cx: Double, cy: Double, cell: Int) {
        val c = t.of(p.parity)
        val r = (cell * 0.43).toInt()
        val ready = s.cargo > 0 && s.padMatched
        if (ready) alpha(if (motion) 0.28 + 0.12 * sin(app.now / 180.0) else 0.3) { g.color = c; g.fillRect((cx - r).toInt(), (cy - r).toInt(), r * 2, r * 2) }
        g.color = c
        stroke(cell / 14.0)
        g.drawRect((cx - r).toInt(), (cy - r).toInt(), r * 2, r * 2)
        g.color = t.bg
        g.fillRect((cx - r / 2).toInt(), (cy - r * 1.2).toInt(), r, (r * 2.4).toInt())
        g.fillRect((cx - r * 1.2).toInt(), (cy - r / 2).toInt(), (r * 2.4).toInt(), r)
        bit(p.parity, cx, cy, cell * 0.5)
    }

    private fun item(kind: Powerup, cx: Double, cy: Double, cell: Int) {
        val r = cell * 0.32
        g.color = if (kind == Powerup.FREEZE || kind == Powerup.GHOST || kind == Powerup.WILD) t.special else t.good
        g.fill(java.awt.geom.Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2))
        centre(kind.glyph.uppercaseChar().toString(), cx, cy, (cell * 0.42).toInt(), t.ink)
    }

    private fun centre(s: String, cx: Double, cy: Double, size: Int, c: Color) {
        g.font = font(size, true)
        g.color = c
        val m = g.fontMetrics
        g.drawString(s, (cx - m.stringWidth(s) / 2.0).toFloat(), (cy + (m.ascent - m.descent) / 2.0).toFloat())
    }

    private fun courier(cx: Double, cy: Double, cell: Int, c: Color, mark: String) {
        val r = cell * 0.36
        g.color = c
        g.fill(java.awt.geom.RoundRectangle2D.Double(cx - r, cy - r, r * 2, r * 2, cell * 0.25, cell * 0.25))
        centre(mark, cx, cy, (cell * 0.43).toInt(), t.ink)
    }

    /** Eight silhouettes. They stay tellable apart in one colour, because in some palettes that is all they get. */
    private fun drone(kind: DroneKind, heading: Dir, cx: Double, cy: Double, cell: Int) {
        val r = cell * 0.34
        fun poly(vararg p: Double) = Polygon().apply { for (i in p.indices step 2) addPoint((cx + p[i] * r).toInt(), (cy + p[i + 1] * r).toInt()) }
        g.color = t.danger
        when (kind) {
            DroneKind.TRACER -> g.fill(java.awt.geom.RoundRectangle2D.Double(cx - r, cy - r, r * 2, r * 2, r * 0.6, r * 0.6))
            DroneKind.HOUND -> { g.fill(poly(-1.0, -1.0, 1.1, 0.0, -1.0, 1.0, -0.4, 0.0)) }
            DroneKind.INTERCEPTOR -> g.fill(poly(0.0, -1.15, 1.15, 0.0, 0.0, 1.15, -1.15, 0.0))
            DroneKind.PATROL -> if (heading.dx != 0) {
                g.fill(poly(-1.2, -0.4, 0.5, -0.4, 0.5, -0.9, 1.25, 0.0, 0.5, 0.9, 0.5, 0.4, -1.2, 0.4).let { if (heading.dx > 0) it else flip(it, cx) })
            } else {
                g.fill(poly(-0.4, -1.2, -0.4, 0.5, -0.9, 0.5, 0.0, 1.25, 0.9, 0.5, 0.4, 0.5, 0.4, -1.2).let { if (heading.dy > 0) it else flop(it, cy) })
            }

            DroneKind.SENTRY -> { g.fill(poly(-0.35, -1.15, 0.35, -1.15, 0.35, -0.35, 1.15, -0.35, 1.15, 0.35, 0.35, 0.35, 0.35, 1.15, -0.35, 1.15, -0.35, 0.35, -1.15, 0.35, -1.15, -0.35, -0.35, -0.35)) }
            DroneKind.MIRROR -> { g.fill(poly(-1.1, -0.9, -0.12, 0.0, -1.1, 0.9)); g.fill(poly(1.1, -0.9, 0.12, 0.0, 1.1, 0.9)) }
            DroneKind.ECHO -> { stroke(cell / 12.0, cell / 8f, cell / 14f); g.draw(java.awt.geom.Rectangle2D.Double(cx - r, cy - r, r * 2, r * 2)); g.fill(poly(-0.4, -0.4, 0.4, -0.4, 0.4, 0.4, -0.4, 0.4)) }
            DroneKind.JAMMER -> { stroke(cell / 14.0); g.draw(java.awt.geom.Ellipse2D.Double(cx - r * 1.1, cy - r * 1.1, r * 2.2, r * 2.2)); g.fill(java.awt.geom.Ellipse2D.Double(cx - r * 0.6, cy - r * 0.6, r * 1.2, r * 1.2)) }
        }
        val eye = if (kind == DroneKind.ECHO || kind == DroneKind.MIRROR) null else t.ink
        if (eye != null) { g.color = eye; g.fill(java.awt.geom.Ellipse2D.Double(cx - r * 0.22, cy - r * 0.22, r * 0.44, r * 0.44)) }
    }

    private fun flip(p: Polygon, cx: Double) = p.apply { for (i in 0 until npoints) xpoints[i] = (2 * cx - xpoints[i]).toInt() }
    private fun flop(p: Polygon, cy: Double) = p.apply { for (i in 0 until npoints) ypoints[i] = (2 * cy - ypoints[i]).toInt() }

    private fun effect(f: Fx, s: Shift, x0: Int, y0: Int, cell: Int) {
        val age = (app.now - f.born) / App.EFFECT_MS.toDouble()
        val cx = x0 + (f.event.at.x + 0.5) * cell
        val cy = y0 + (f.event.at.y + 0.5) * cell
        val rise = if (motion) age * cell * 0.7 else cell * 0.4
        fun label(text: String, c: Color, size: Int = cell / 3) {
            g.font = font(size, true)
            val w = g.fontMetrics.stringWidth(text) / 2.0
            val x = cx.coerceIn(x0 + w, maxOf(x0 + w, x0 + s.width * cell - w))
            alpha(1.15 - age) {
                for ((ox, oy) in listOf(-2 to 0, 2 to 0, 0 to -2, 0 to 2)) centre(text, x + ox, cy - cell * 0.55 - rise + oy, size, t.bg)
                centre(text, x, cy - cell * 0.55 - rise, size, c)
            }
        }
        fun ring(c: Color, reach: Double) = alpha(0.8 * (1 - age)) {
            g.color = c
            stroke(cell / 14.0)
            val r = cell * (0.3 + reach * if (motion) age else 0.6)
            g.draw(java.awt.geom.Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2))
        }
        when (f.event.kind) {
            EventKind.PARITY_DROP -> { ring(t.good, 2.6); label("PARITY DROP +${f.event.amount}", t.good, cell * 2 / 5) }
            EventKind.DROP -> label("+${f.event.amount}", t.text)
            EventKind.GRAZE -> label("graze +${f.event.amount}", t.special, cell / 4)
            EventKind.HIT -> { ring(t.danger, 1.6); label("hit", t.danger) }
            EventKind.PULSE -> ring(t.special, f.event.amount + 0.4)
            EventKind.ITEM -> label(f.event.note, t.good, cell * 3 / 10)
            EventKind.MATCHED_SHARD -> ring(t.of(s.parity), 0.5)
            EventKind.BAG_FULL -> label("bag full", t.dim, cell / 4)
            EventKind.BEAM -> s.drones.firstOrNull { it.id == f.event.amount }?.let { d ->
                alpha(0.9 * (1 - age)) { g.color = t.danger; s.beamOf(d).forEach { g.fillRect(x0 + it.x * cell, y0 + it.y * cell + cell * 2 / 5, cell, cell / 5) } }
            }

            else -> Unit
        }
    }

    // ---- title ----

    private fun logo(x: Int, y: Int, px: Int) {
        // PARITY on 0, DROP on 1: the name in both bits.
        PixelFont.draw(g, "PARITY", x, y, px) { t.zero }
        PixelFont.draw(g, "DROP", x, y + 9 * px, px) { t.one }
    }

    private fun title() {
        val a = app.attract
        board(a, BX, BY, CELL, app.now - app.attractAt, app.attractFrom, app.attractDrones)
        text("The house bot on ${a.sector.title}, ${a.config.tier.title}. Turn ${a.turn}, ${a.score} points.", BX, 704, 15, t.dim)
        logo(64, 56, 11)
        text("Match the bit. Make the drop.", 64, 282, 22)
        app.menu.forEachIndexed { i, item ->
            val y = 334 + i * 30
            val on = i == app.cursor
            if (on) { g.color = t.one; g.fillRect(56, y - 21, 470, 28) }
            text(item.title, 68, y, 20, if (on) t.ink else t.text, on)
        }
        text(app.menu[app.cursor].blurb, 64, 334 + app.menu.size * 30 + 16, 16, t.dim)
        val y = 704
        val best = Tier.entries.mapNotNull { app.records.best(Records.tierKey(it)) }.maxByOrNull { it.score }
        text(if (best == null) "Arrows to choose, Enter to start." else "Best on this machine: ${best.initials} ${best.score}", 64, y, 15, t.dim)
    }

    // ---- tiers ----

    private fun tiers() {
        heading("Pick a tier")
        Tier.entries.forEachIndexed { i, tier ->
            val y = 136 + i * 128
            val on = tier == app.tier
            g.color = if (on) t.one else t.panel
            g.fillRect(64, y, 620, 112)
            val ink = if (on) t.ink else t.text
            text(tier.title, 88, y + 38, 26, ink, true)
            textRight("pays ${tier.payout}%", 660, y + 36, 18, ink)
            text(tier.blurb, 88, y + 66, 17, ink)
            val best = app.records.best(Records.tierKey(tier))
            text(if (best == null) "No record yet" else "Record ${best.initials} ${best.score}", 88, y + 94, 16, if (on) t.ink else t.dim)
        }
        val tier = app.tier
        text("On the grid from the start", 740, 160, 18, t.dim)
        roster(tier.opening.distinct(), 740, 196)
        val y = 196 + tier.opening.distinct().size * 44 + 24
        text("Reinforcements on turns 15 and 30", 740, y, 18, t.dim)
        roster(tier.waves.flatten().distinct(), 740, y + 36)
        keys("Enter to start. Esc to go back.")
    }

    private fun roster(kinds: List<DroneKind>, x: Int, y: Int) = kinds.forEachIndexed { i, k ->
        drone(k, Dir.RIGHT, x + 18.0, y + i * 44 + 6.0, 44)
        text(k.title, x + 52, y + i * 44 + 12, 19)
    }

    // ---- play ----

    private fun play() {
        if (app.mode == Mode.CLASSIC) return classic()
        val s = app.shift
        val ghost = app.ghost?.positionAt(s.turn)
        val small = s.width < 9
        val cell = if (small) 84 else CELL
        val x0 = BX0 + (9 * CELL - s.width * cell) / 2
        val y0 = BY + (9 * CELL - s.height * cell) / 2
        board(s, x0, y0, cell, app.now - app.turnAt, app.lastPlayer, app.lastDrones, ghost, app.profile.settings.threats, app.effects)
        if (app.mode != Mode.LESSON) track(s)
        side(s)
    }

    /** Forty ticks, one per turn, alternating tall and short the way the turns alternate bits. */
    private fun track(s: Shift) {
        val w = 9.0 * CELL / s.rules.turnLimit
        for (i in 0 until s.rules.turnLimit) {
            val done = i < s.turn
            g.color = if (done) t.of(s.parity) else t.grid
            val h = if (i % 2 == 0) 14 else 8
            g.fillRect((BX0 + i * w).toInt(), 46 - h, maxOf(2, (w - 3).toInt()), h)
        }
        g.color = t.danger
        for (turn in s.waveTurns) if (turn >= s.turn) {
            val x = (BX0 + (turn - 0.5) * w).toInt()
            g.fill(Polygon(intArrayOf(x - 6, x + 6, x), intArrayOf(18, 18, 28), 3))
        }
    }

    private fun pips(x: Int, y: Int, n: Int, cap: Int, c: Color, warnAt: Int = 99) {
        for (i in 0 until cap) {
            val on = i < n
            g.color = if (on) c else t.grid
            if (on) g.fillRect(x + i * 30, y - 15, 24, 18) else { stroke(2.0); g.drawRect(x + i * 30 + 1, y - 14, 22, 16) }
            if (i + 1 == warnAt) { g.color = t.danger; g.fillRect(x + i * 30, y + 7, 24, 3) }
        }
    }

    private fun side(s: Shift) {
        val x = SX
        var y = 84
        if (app.mode == Mode.LESSON) return lessonSide(s)
        PixelFont.draw(g, s.score.toString(), x, 36, 7) { t.text }
        val right = 1232
        val left = s.rules.turnLimit - s.turn
        val urgent = turnsUrgent(s)
        textRight(if (urgent) "turn ${s.turn} of ${s.rules.turnLimit} - final $left" else "turn ${s.turn} of ${s.rules.turnLimit}", right, 50, 18, if (urgent) t.danger else t.text)
        textRight("${s.config.tier.title}, ${s.sector.title}", right, 76, 16, t.dim)
        y = 116
        val bot = app.botScore
        val rival = app.ghost
        if (app.mode == Mode.REPLAY) text("Replay, move ${app.replayAt} of ${app.replayLength}", x, y, 17, t.special)
        else if (rival != null) {
            val lead = rival.lead(s)
            text(if (lead >= 0) "Ahead of the ghost by $lead" else "Behind the ghost by ${-lead}", x, y, 17, if (lead >= 0) t.good else t.danger)
        } else text(if (bot == null) "The house bot is working it out" else "House bot scored $bot here", x, y, 17, t.dim)

        // The one thing a player must read: my bit, the pad's bit, and what to do about it.
        g.color = t.panel
        g.fillRect(x, 136, right - x, 108)
        bit(s.parity, x + 52.0, 190.0, 64.0)
        val pad = s.pad
        if (pad != null) {
            val matched = s.padMatched
            val c = if (matched) t.good else t.text
            text("You are on ${s.parity.bit}. The pad wants ${pad.parity.bit}.", x + 104, 178, 18, t.text, true)
            val advice = when {
                s.jammed -> "Jammed. Get three cells clear."
                matched -> "Walk straight in."
                else -> "Wait once, then walk in."
            }
            text(advice, x + 104, 206, 18, if (s.jammed) t.danger else c)
            if (s.cargo > 0) text("Drop now pays ${s.dropValue(s.cargo, matched)}", x + 104, 232, 16, t.dim) else text("Nothing aboard yet", x + 104, 232, 16, t.dim)
        }

        fun line(name: String, at: Int) = text(name, x, at, 17, t.dim)
        line("Cargo", 284); pips(x + 92, 284, s.cargo, s.rules.cargoCap, t.one, s.rules.loudAt)
        if (s.loud) text("Loud: tracers run", x + 104 + s.rules.cargoCap * 30, 284, 15, t.danger)
        line("Charge", 318); pips(x + 92, 318, s.charge, s.rules.chargeCap, t.special)
        line("Shield", 352); pips(x + 92, 352, s.shield, s.rules.shieldCap, if (s.shield == 1) t.danger else t.good)
        line("Chain", 386); text("x${s.chain + 1}", x + 92, 387, 20, if (s.chain > 0) t.good else t.text, true)
        text(if (s.chain > 0) "Next parity drop pays x${minOf(s.chain + 1, s.rules.chainCap) + 1}" else "Parity drops build it", x + 140, 386, 15, t.dim)

        y = 428
        for (c in s.contracts) {
            val done = c in s.completed
            g.color = if (done) t.good else t.grid
            if (done) g.fillRect(x, y - 13, 14, 14) else { stroke(2.0); g.drawRect(x + 1, y - 12, 12, 12) }
            text(c.title, x + 26, y, 16, if (done) t.good else t.text)
            textRight(if (done) "paid" else if (c.atEnd) "at the end" else "${minOf(c.progress(s), c.goal)}/${c.goal}", right, y, 16, if (done) t.good else t.dim)
            y += 26
        }

        y += 12
        val fx = listOf("Frozen" to s.frozenTurns, "Magnet" to s.magnetTurns, "Ghost" to s.ghostTurns, "Wild bit" to s.wildTurns, "Bait" to s.baitTurns, "Safe" to s.graceTurns)
            .filter { it.second > 0 }.map { "${it.first} ${it.second}" } + (if (s.doubled) listOf("Next drop doubled") else emptyList()) + (if (app.dashArmed) listOf("Dash: pick a direction") else emptyList())
        if (fx.isNotEmpty()) text(fx.joinToString("   "), x, y, 17, t.good, true)
        y += 30
        s.drones.map { it.kind }.distinct().forEachIndexed { i, k ->
            val px = x + (i % 3) * 180
            val py = y + (i / 3) * 36
            drone(k, Dir.RIGHT, px + 14.0, py - 6.0, 34)
            text(k.title, px + 38, py, 15, t.dim)
        }
        when {
            app.note.isNotEmpty() -> para(app.note, x, 622, right - x, 16, t.one)
            app.assisted -> text("Practice run: not ranked.", x, 622, 16, t.dim)
        }
        if (app.mode == Mode.REPLAY) {
            text("Space ${if (app.playing) "pause" else "play"}   Arrows step   R play this shift   Esc leave", x, 692, 15, t.dim)
        } else {
            text("Move WASD/arrows   Wait space   Dash shift+move", x, 670, 15, t.dim)
            text("Pulse E   Threats T   Hint H   Undo U   Pause Esc", x, 692, 15, t.dim)
        }
    }

    private fun lessonSide(s: Shift) {
        val l = app.lesson
        text("Lesson ${l.ordinal + 1} of ${Lesson.entries.size}", SX, 120, 18, t.dim)
        text(l.title, SX, 166, 36, t.text, true)
        val y = para(l.text, SX, 214, 520, 21)
        g.color = t.panel
        g.fillRect(SX, y + 10, 532, 92)
        bit(s.parity, SX + 52.0, y + 56.0, 56.0)
        text("You are on ${s.parity.bit}.", SX + 104, y + 50, 19, t.text, true)
        text(s.pad?.let { "The pad wants ${it.parity.bit}." } ?: "Cargo ${s.cargo}, charge ${s.charge}", SX + 104, y + 78, 18, t.dim)
        if (app.lessonDone) text(if (l == Lesson.entries.last()) "Done. Enter to pick a tier." else "Done. Enter for the next one.", SX, y + 150, 22, t.good, true)
        else if (app.note.isNotEmpty()) para(app.note, SX, y + 150, 520, 18, t.one)
        val need = when (l) {
            Lesson.DASH -> "Dash with Shift and a direction, or F then a direction."
            Lesson.PULSE -> "Pulse with E."
            Lesson.FLIP, Lesson.GATES -> "Wait with Space."
            else -> "Walk with the arrows or WASD."
        }
        text(need, SX, 640, 17, t.text)
        text("R start again   Esc pause", SX, 692, 15, t.dim)
    }

    private fun classic() {
        val game = app.classic
        val c = CELL
        for (y in 0 until game.height) for (x in 0 until game.width) { stroke(1.0); g.color = t.grid; g.drawRect(BX0 + x * c, BY + y * c, c, c) }
        fun at(v: Vec) = (BX0 + (v.x + 0.5) * c) to (BY + (v.y + 0.5) * c)
        for (s in game.shards) { val (x, y) = at(s); g.color = t.one; g.fillOval((x - c / 4).toInt(), (y - c / 4).toInt(), c / 2, c / 2) }
        for ((v, kind) in game.powerups) at(v).let { (x, y) -> item(kind, x, y, c) }
        for (h in game.hazards) at(h).let { (x, y) -> drone(DroneKind.TRACER, Dir.RIGHT, x, y, c) }
        at(game.player).let { (x, y) -> courier(x, y, c, t.zero, "@") }
        PixelFont.draw(g, game.score.toString(), SX, 36, 7) { t.text }
        text("Classic v2.1", SX, 120, 24, t.text, true)
        para("The original prototype, rule for rule. Pick up shards on consecutive turns to build a combo. Standing next to a drone burns shield.", SX, 160, 520, 18, t.dim)
        text("Turn ${game.turn} of ${game.turnLimit}", SX, 300, 20)
        text("Combo x${game.combo}", SX, 332, 20)
        text("Shield", SX, 364, 20); pips(SX + 100, 364, game.shield, 3, t.good)
        text("Drones ${game.hazards.size}", SX, 396, 20)
        if (game.frozenTurns > 0) text("Frozen ${game.frozenTurns}", SX, 428, 20, t.good, true)
        text("Move WASD/arrows   Wait space   New game R   Leave Q", SX, 692, 15, t.dim)
    }

    // ---- between shifts ----

    private fun scrim() = alpha(0.82) { g.color = t.bg; g.fillRect(-W, -H, W * 3, H * 3) }

    private fun pause() {
        scrim()
        text("Paused", 440, 260, 40, t.text, true)
        App.PAUSE.forEachIndexed { i, s ->
            val on = i == app.row
            if (on) { g.color = t.one; g.fillRect(428, 290 + i * 44, 400, 38) }
            text(s, 444, 317 + i * 44, 22, if (on) t.ink else t.text, on)
        }
    }

    private fun result() {
        val won = app.finalWon
        text(
            when {
                app.mode == Mode.GAUNTLET -> if (won) "Gauntlet complete" else "The gauntlet ends on shift ${app.gauntlet!!.stage + 1}"
                won -> "Shift over"
                else -> "Signal lost"
            }, 64, 92, 40, if (won) t.good else t.danger, true
        )
        PixelFont.draw(g, app.finalScore.toString(), 64, 130, 14) { t.text }
        val s = app.shift
        if (app.mode == Mode.SHIFT || app.mode == Mode.DAILY) {
            val w = PixelFont.width(app.finalScore.toString(), 14)
            text("rank", 64 + w + 40, 160, 18, t.dim)
            PixelFont.draw(g, s.rank.name, 64 + w + 40, 172, 8) { if (s.rank >= Rank.A) t.good else t.text }
            val bot = app.botScore
            if (bot != null) text(
                if (s.score > bot) "You beat the house bot by ${s.score - bot}." else "The house bot scored $bot on this shift.",
                64, 276, 20, if (s.score > bot) t.good else t.dim
            )
            val rows = listOf(
                "Shards" to "${s.stats.shards}, ${s.stats.matched} matched", "Drops" to "${s.stats.drops}, ${s.stats.parityDrops} on parity",
                "Best drop" to "${s.stats.bestDrop}", "Longest chain" to "${s.stats.bestChain}", "Grazes" to "${s.stats.grazes}", "Hits" to "${s.stats.hits}",
                "Survival bonus" to "${s.survivalBonus}",
            )
            rows.forEachIndexed { i, (k, v) -> text(k, 64, 324 + i * 30, 18, t.dim); text(v, 260, 324 + i * 30, 18) }
            s.contracts.forEachIndexed { i, c ->
                val done = c in s.completed
                text(if (done) "Paid ${c.reward * s.rules.payout / 100}" else "Missed", 64, 552 + i * 28, 17, if (done) t.good else t.dim)
                text(c.title, 190, 552 + i * 28, 17, if (done) t.text else t.dim)
            }
        } else if (app.mode == Mode.GAUNTLET) {
            app.gauntlet!!.finished.forEachIndexed { i, f ->
                text("${i + 1}. ${f.config.tier.title}, ${f.sector.title}", 64, 300 + i * 34, 19)
                textRight("${f.score}", 560, 300 + i * 34, 19)
            }
        } else para("Classic keeps its own board. Scores there do not compare with v3.", 64, 300, 480, 18, t.dim)

        val x = 680
        if (app.entering) {
            text("That makes the board", x, 160, 24, t.good, true)
            text("Your initials", x, 196, 18, t.dim)
            app.initials.forEachIndexed { i, c ->
                val on = i == app.slot
                g.color = if (on) t.one else t.panel
                g.fillRect(x + i * 108, 216, 96, 110)
                centre(c.toString(), x + i * 108 + 48.0, 271.0, 72, if (on) t.ink else t.text)
            }
            para("Type them, or use the arrows. Enter saves.", x, 366, 520, 18, t.dim)
        } else {
            text("Replay code", x, 160, 18, t.dim)
            var y = 190
            for (part in app.finalCode.chunked(44).take(6)) { text(part, x, y, 17); y += 24 }
            if (app.finalCode.length > 264) { text("...and ${app.finalCode.length - 264} more. Press C for all of it.", x, y, 15, t.dim); y += 24 }
            y = para("Anyone can paste this in and watch the run. Scores are never typed in, only replayed.", x, y + 12, 530, 16, t.dim) + 16
            app.place?.let { text("Saved in place ${it + 1}.", x, y, 22, t.good, true) }
            if (app.assisted) text("Practice run: not ranked.", x, y, 18, t.dim)
            if (app.note.isNotEmpty()) text(app.note, x, y + 34, 18, t.one)
            val race = app.mode == Mode.SHIFT || app.mode == Mode.DAILY
            text("Enter  ${if (app.mode == Mode.DAILY) "play it again" else "play another"}", x, 560, 19, t.text, true)
            if (race) { text("R      same shift, race your ghost", x, 592, 19); text("V      watch the replay", x, 624, 19) }
            text("C      copy the code", x, if (race) 656 else 592, 19)
            text("Esc    title", x, if (race) 688 else 624, 19)
        }
    }

    private fun draft() {
        val g0 = app.gauntlet!!
        heading("Pick a module")
        text("Shift ${g0.stage + 1} of ${Gauntlet.STAGES.size} survived. Total ${g0.total}. Next up: ${Gauntlet.STAGES[g0.stage + 1].title}.", 64, 130, 19, t.dim)
        g0.offer.forEachIndexed { i, m ->
            val on = i == app.row
            val y = 180 + i * 130
            g.color = if (on) t.one else t.panel
            g.fillRect(64, y, 760, 110)
            text("${i + 1}", 88, y + 66, 34, if (on) t.ink else t.dim, true)
            text(m.title, 150, y + 48, 25, if (on) t.ink else t.text, true)
            text(m.blurb, 150, y + 80, 18, if (on) t.ink else t.text)
        }
        text("Aboard", 880, 206, 18, t.dim)
        if (g0.modules.isEmpty()) text("Nothing yet", 880, 238, 18)
        g0.modules.forEachIndexed { i, m -> text(m.title, 880, 238 + i * 30, 18) }
        text("Shield ${g0.shift.shield}, and one repaired next", 880, 420, 17, t.dim)
        keys("Press 1, 2 or 3. Or arrows and Enter.")
    }

    // ---- browsing ----

    private fun records() {
        heading("Records")
        val key = app.recordKeys[app.page]
        val name = when {
            key.startsWith("tier-") -> key.removePrefix("tier-").replaceFirstChar { it.uppercase() }
            key.startsWith("daily-") -> "Daily shift, ${key.removePrefix("daily-")}"
            else -> key.replaceFirstChar { it.uppercase() }
        }
        text(name, 64, 140, 24, t.one, true)
        textRight("${app.page + 1} of ${app.recordKeys.size}", 1216, 140, 18, t.dim)
        val rows = app.records.board(key)
        if (rows.isEmpty()) para("Nobody has set this one yet. Finish a ranked run to be first.", 64, 200, 700, 20, t.text)
        rows.forEachIndexed { i, r ->
            val y = 196 + i * 42
            val on = i == app.row
            if (on) { g.color = t.panel; g.fillRect(52, y - 28, 1176, 40) }
            textRight("${i + 1}", 100, y, 22, t.dim)
            text(r.initials, 130, y, 24, t.text, true)
            textRight("${r.score}", 400, y, 24, if (i == 0) t.good else t.text, true)
            text(if (r.won) "survived" else "signal lost", 450, y, 18, t.dim)
            text(r.date, 640, y, 18, t.dim)
        }
        keys("Left and right change the board. Enter watches a run. Esc to go back.")
    }

    private fun badges() {
        heading("Achievements")
        textRight("${app.profile.achievements.size} of ${Achievement.entries.size}", 1216, 88, 24, t.one, true)
        Achievement.entries.drop(app.page * 20).take(20).forEachIndexed { i, a ->
            val x = 64 + (i / 10) * 590
            val y = 150 + (i % 10) * 51
            val has = a in app.profile.achievements
            g.color = if (has) t.good else t.grid
            if (has) g.fillRect(x, y - 16, 22, 22) else { stroke(2.0); g.drawRect(x + 1, y - 15, 20, 20) }
            text(a.title, x + 40, y - 2, 19, if (has) t.text else t.dim, true)
            text(a.blurb, x + 40, y + 19, 15, t.dim)
        }
        keys("Page ${app.page + 1} of 2. Arrows to turn. Esc to go back.")
    }

    private fun guide() {
        heading(listOf("The one rule", "Drones", "Cells", "Tiles")[app.page])
        when (app.page) {
            0 -> {
                bit(Parity.ZERO, 130.0, 210.0, 92.0)
                bit(Parity.ONE, 270.0, 210.0, 92.0)
                var y = para("You are always a 0 or a 1. So are shards, gates and the pad.", 360, 190, 820, 24, t.text, true)
                y = para("Walking never changes your bit. Waiting, bumping, dashing, belts and some warps flip it.", 360, y + 4, 820, 20)
                y = maxOf(y, 300) + 20
                for ((k, v) in listOf(
                    "Shards" to "A matching shard also gives you 1 charge.",
                    "The pad" to "Carry shards there. Two pay 30, four pay 100, six pay 210.",
                    "Parity drop" to "Land on the pad's bit and it pays x2. Again x3, then x4, then x5.",
                    "Charge" to "2 buys a dash over anything but a wall. 3 buys a pulse that stuns.",
                    "Grazing" to "End a turn right beside a drone, unhurt, for charge and points.",
                    "Loud cargo" to "With 5 or more aboard, tracers move every turn.",
                    "Getting hit" to "Costs a shield, half your cargo and your chain.",
                )) {
                    text(k, 64, y, 20, t.one, true)
                    y = para(v, 250, y, 960, 20) + 10
                }
            }

            1 -> DroneKind.entries.forEachIndexed { i, d -> entry(i, d.title, d.blurb) { x, y -> drone(d, Dir.RIGHT, x, y, 60) } }
            2 -> Powerup.entries.forEachIndexed { i, p -> entry(i, p.title, p.blurb) { x, y -> item(p, x, y, 64) } }
            3 -> {
                val s = Shift(ShiftConfig(1, scenario = Scenario.parse(TILE_ROW)))
                Tile.entries.forEachIndexed { i, tile ->
                    entry(i, tile.title, tile.blurb, 52) { x, y ->
                        g.color = t.grid
                        stroke(1.0)
                        g.drawRect((x - 22).toInt(), (y - 22).toInt(), 44, 44)
                        tile(s, Vec(i, 0), (x - 22).toInt(), (y - 22).toInt(), 44)
                    }
                }
            }
        }
        keys("Page ${app.page + 1} of ${App.GUIDE_PAGES}. Arrows to turn. Esc to go back.")
    }

    private fun entry(i: Int, name: String, blurb: String, step: Int = 64, icon: (Double, Double) -> Unit) {
        val y = 152 + i * step
        icon(94.0, y - 6.0)
        text(name, 150, y, 21, t.text, true)
        text(blurb, 350, y, 18, t.dim)
    }

    private fun settings() {
        heading("Settings")
        val s = app.profile.settings
        fun onOff(b: Boolean) = if (b) "on" else "off"
        val values = listOf(s.palette.title, onOff(s.motion), onOff(s.threats), onOff(s.ghost))
        val help = listOf(
            "Five palettes. The two bits always differ in shape as well as colour.",
            "Off stops sliding, pulsing and floating text.",
            "Marks every cell that could hurt you next turn.",
            "Shows your best run on the same shift as you play.",
        )
        App.SETTINGS.forEachIndexed { i, name ->
            val y = 170 + i * 92
            val on = i == app.row
            if (on) { g.color = t.panel; g.fillRect(52, y - 36, 1176, 80) }
            text(name, 76, y, 24, t.text, on)
            text(values[i], 420, y, 24, t.one, true)
            text(help[i], 76, y + 28, 16, t.dim)
        }
        for ((i, p) in Parity.entries.withIndex()) bit(p, 100.0 + i * 70, 580.0, 48.0)
        drone(DroneKind.TRACER, Dir.RIGHT, 250.0, 580.0, 64)
        item(Powerup.SHIELD, 320.0, 580.0, 64)
        courier(390.0, 580.0, 64, t.zero, "@")
        keys("Left and right change a setting. Esc to go back.")
    }

    private fun code() {
        heading("Enter a code")
        para("Paste or type a replay code to watch the run, or a challenge code to play the same shift.", 64, 140, 1000, 20)
        g.color = t.panel
        g.fillRect(64, 190, 1152, 260)
        val shown = app.typed + if (!motion || (app.now / 500) % 2 == 0L) "_" else ""
        shown.chunked(76).forEachIndexed { i, s -> text(s, 88, 234 + i * 32, 24) }
        if (app.note.isNotEmpty()) para(app.note, 64, 500, 1100, 20, t.danger)
        keys("Ctrl+V pastes. Enter opens it. Esc to go back.")
    }

    private fun toasts() {
        val first = app.toasts.firstOrNull()?.first ?: return
        val s = if (app.toasts.size > 1) "$first  (+${app.toasts.size - 1})" else first
        g.font = font(17, true)
        val w = g.fontMetrics.stringWidth(s) + 40
        g.color = t.good
        g.fillRect(W - w - 24, 20, w, 40)
        text(s, W - w - 4, 46, 17, t.ink, true)
    }

    companion object {
        const val W = 1280
        const val H = 720
        private const val CELL = 68
        private const val BX0 = 40
        private const val BX = 628
        private const val BY = 64
        private const val SX = 700
        private val TILE_ROW = Tile.entries.joinToString("") { it.glyph.toString() } + "@"
    }
}

/** Booth urgency cue: the last five turns of a running shift are called out on the HUD. */
internal fun turnsUrgent(s: Shift): Boolean = s.phase == Phase.RUNNING && s.rules.turnLimit - s.turn <= 5
