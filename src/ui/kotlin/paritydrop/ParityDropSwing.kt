package paritydrop

import java.awt.Cursor
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GraphicsEnvironment
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Point
import java.awt.Robot
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.event.KeyEvent
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.SwingWorker
import javax.swing.Timer
import kotlin.system.exitProcess

class ParityPanel(val app: App) : JPanel() {
    private val painter = Painter(app)

    init {
        preferredSize = Dimension(Painter.W, Painter.H)
        isFocusable = true
        isDoubleBuffered = true
    }

    override fun paintComponent(g: Graphics) = painter.paint(g as Graphics2D, width, height)
}

/** The window: turns Swing events into [App] calls and repaints about sixty times a second. */
class ParityFrame(home: File?, booth: Boolean) : JFrame("PARITY DROP") {
    val app = App(
        records = Records(home?.let { File(it, "records.txt") }),
        profile = Profile(home?.let { File(it, "profile.txt") }),
        background = { work, done ->
            object : SwingWorker<Int, Unit>() {
                override fun doInBackground() = work()
                override fun done() = done(get())
            }.execute()
        },
        copy = { text ->
            // Some desktops refuse clipboard access; the code is on screen either way.
            try { toolkit.systemClipboard.setContents(StringSelection(text), null) } catch (_: IllegalStateException) { }
        },
        booth = booth,
    )
    private val panel = ParityPanel(app)
    private var full = false
    private var last = System.nanoTime()
    var log = false

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        contentPane.add(panel)
        pack()
        minimumSize = Dimension(720, 440)
        setLocationRelativeTo(null)
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(KeyEventDispatcher(::dispatch))
        Timer(16) {
            val t = System.nanoTime()
            app.tick((t - last) / 1_000_000)
            last = t
            if (app.quit) exitProcess(0)
            panel.repaint()
        }.start()
        if (booth) toggleFullScreen()
    }

    private fun dispatch(e: KeyEvent): Boolean {
        if (e.id != KeyEvent.KEY_PRESSED) return false
        when {
            e.keyCode == KeyEvent.VK_F11 -> toggleFullScreen()
            e.keyCode == KeyEvent.VK_V && (e.isControlDown || e.isMetaDown) -> paste()
            e.isControlDown || e.isAltDown || e.isMetaDown -> return false
            else -> {
                app.press(Press(e.keyCode, e.isShiftDown, e.keyChar))
                if (log) println("KEY ${KeyEvent.getKeyText(e.keyCode)}${if (e.isShiftDown) "+shift" else ""} screen=${app.screen} turn=${app.shift.turn} score=${app.shift.score} cargo=${app.shift.cargo} shield=${app.shift.shield}")
            }
        }
        return true
    }

    private fun paste() {
        val text = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as String }
        app.paste(text.getOrDefault(""))
    }

    private fun toggleFullScreen() {
        full = !full
        dispose()
        isUndecorated = full
        // Sized directly: not every desktop honours a request to maximise.
        if (full) bounds = graphicsConfiguration.bounds else {
            pack()
            setLocationRelativeTo(null)
        }
        cursor = if (full) toolkit.createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(), "none") else Cursor.getDefaultCursor()
        isVisible = true
    }
}

fun capture(path: String) {
    val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds
    val shot: BufferedImage = Robot().createScreenCapture(screen)
    File(path).absoluteFile.parentFile.mkdirs()
    ImageIO.write(shot, "png", File(path))
    println("CAPTURED $path ${shot.width}x${shot.height}")
}

/**
 * Plays a whole shift through the real window with operating-system key events, the way v2.1 was verified.
 * The bot picks the moves, so the run is a full forty turns and the final score must match the engine's own.
 */
fun verifyDrive(frame: ParityFrame, seed: Long, shotDir: String) {
    Thread {
        val robot = Robot()
        fun tap(code: Int, shift: Boolean = false) {
            if (shift) robot.keyPress(KeyEvent.VK_SHIFT)
            robot.keyPress(code)
            robot.keyRelease(code)
            if (shift) robot.keyRelease(KeyEvent.VK_SHIFT)
            robot.waitForIdle()
            Thread.sleep(170)
        }
        frame.log = true
        Thread.sleep(1800)
        capture("$shotDir/window-title.png")
        val config = ShiftConfig(seed, Tier.VETERAN)
        val plan = Bot.play(config)
        SwingUtilities.invokeAndWait { frame.app.startShift(config) }
        val keys = mapOf(Dir.UP to KeyEvent.VK_UP, Dir.DOWN to KeyEvent.VK_DOWN, Dir.LEFT to KeyEvent.VK_LEFT, Dir.RIGHT to KeyEvent.VK_RIGHT, Dir.WAIT to KeyEvent.VK_SPACE)
        plan.actions.forEachIndexed { i, a ->
            if (a.kind == ActionKind.PULSE) tap(KeyEvent.VK_E) else tap(keys.getValue(a.dir), a.kind == ActionKind.DASH)
            if (i == plan.actions.size / 2) capture("$shotDir/window-mid.png")
        }
        Thread.sleep(400)
        capture("$shotDir/window-result.png")
        val ok = frame.app.screen == Screen.RESULT && frame.app.finalScore == plan.score && frame.app.finalCode == Replay.of(plan).code
        println("VERIFY ${if (ok) "OK" else "FAILED"} keys=${plan.actions.size} window=${frame.app.finalScore} engine=${plan.score}")
        exitProcess(if (ok) 0 else 1)
    }.start()
}

fun main(args: Array<String>) {
    // One jar for everything: terminal commands work here too, and so does a machine with no display.
    if ("--terminal" in args || GraphicsEnvironment.isHeadless()) {
        return runTerminal(args.filter { it != "--terminal" }.toTypedArray())
    }
    val verify = "--verify" in args
    val seed = args.firstNotNullOfOrNull { it.toLongOrNull() }
    val shots = args.getOrNull(args.indexOf("--shots") + 1).takeIf { "--shots" in args } ?: "build"
    SwingUtilities.invokeLater {
        val frame = ParityFrame(if (verify) null else Store.home(args.toList()), "--booth" in args)
        frame.isVisible = true
        if (verify) verifyDrive(frame, seed ?: 7, shots)
        else if (seed != null) frame.app.startShift(ShiftConfig(seed, Tier.AGENT))
    }
}
