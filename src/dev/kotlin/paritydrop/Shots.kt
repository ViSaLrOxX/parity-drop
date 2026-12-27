package paritydrop

import java.awt.event.KeyEvent
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDate
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageTypeSpecifier
import javax.imageio.metadata.IIOMetadataNode

/** Renders the README and Devpost images from the real app, with no display. Usage: ShotsKt OUT_DIR */
private class Studio(val out: File) {
    val app = App(today = { LocalDate.of(2027, 1, 12) }, freshSeed = { 2027 })
    val painter = Painter(app)

    fun frame(scale: Double = 1.0): BufferedImage {
        val img = BufferedImage((Painter.W * scale).toInt(), (Painter.H * scale).toInt(), BufferedImage.TYPE_INT_RGB)
        painter.paint(img.createGraphics(), img.width, img.height)
        return img
    }

    fun shot(name: String) {
        ImageIO.write(frame(), "png", File(out, "$name.png"))
        println(name)
    }

    fun key(code: Int, shift: Boolean = false, c: Char = KeyEvent.CHAR_UNDEFINED) = app.press(Press(code, shift, c))
    fun act(a: Action) = when (a.kind) {
        ActionKind.PULSE -> key(KeyEvent.VK_E)
        ActionKind.WAIT -> key(KeyEvent.VK_SPACE)
        else -> key(mapOf(Dir.UP to KeyEvent.VK_UP, Dir.DOWN to KeyEvent.VK_DOWN, Dir.LEFT to KeyEvent.VK_LEFT, Dir.RIGHT to KeyEvent.VK_RIGHT).getValue(a.dir), a.kind == ActionKind.DASH)
    }

    fun home() { while (app.screen != Screen.TITLE) key(KeyEvent.VK_ESCAPE).also { if (app.screen == Screen.PAUSE) { key(KeyEvent.VK_UP); key(KeyEvent.VK_ENTER) } } }
    fun open(item: MenuItem) {
        home()
        while (app.menu[app.cursor] != item) key(KeyEvent.VK_DOWN)
        key(KeyEvent.VK_ENTER)
    }
}

private fun gif(frames: List<BufferedImage>, file: File, delayCs: Int) {
    val writer = ImageIO.getImageWritersBySuffix("gif").next()
    ImageIO.createImageOutputStream(file).use { o ->
        writer.output = o
        writer.prepareWriteSequence(null)
        frames.forEachIndexed { i, f ->
            val type = ImageTypeSpecifier.createFromRenderedImage(f)
            val meta = writer.getDefaultImageMetadata(type, null)
            val root = meta.getAsTree(meta.nativeMetadataFormatName) as IIOMetadataNode
            fun node(n: String) = (0 until root.length).map { root.item(it) as IIOMetadataNode }.firstOrNull { it.nodeName == n } ?: IIOMetadataNode(n).also { root.appendChild(it) }
            node("GraphicControlExtension").apply {
                setAttribute("disposalMethod", "none"); setAttribute("userInputFlag", "FALSE"); setAttribute("transparentColorFlag", "FALSE")
                setAttribute("delayTime", delayCs.toString()); setAttribute("transparentColorIndex", "0")
            }
            if (i == 0) node("ApplicationExtensions").appendChild(IIOMetadataNode("ApplicationExtension").apply {
                setAttribute("applicationID", "NETSCAPE"); setAttribute("authenticationCode", "2.0"); userObject = byteArrayOf(1, 0, 0)
            })
            meta.setFromTree(meta.nativeMetadataFormatName, root)
            writer.writeToSequence(IIOImage(f, null, meta), null)
        }
        writer.endWriteSequence()
    }
}

fun main(args: Array<String>) {
    val out = File(args.getOrElse(0) { "docs" }).apply { mkdirs() }
    val s = Studio(out)
    val app = s.app
    repeat(16) { app.tick(400) }
    app.tick(200)
    s.shot("title")
    s.open(MenuItem.START); s.key(KeyEvent.VK_4); s.shot("tiers")
    s.open(MenuItem.LESSONS); s.act(Action.RIGHT); app.tick(60); s.shot("lesson")

    // A full veteran shift, played by the house bot through the same key handling a person uses.
    val config = ShiftConfig(args.getOrNull(1)?.toLong() ?: 5, Tier.VETERAN)
    s.home(); app.startShift(config)
    val plan = Bot.play(config)
    val frames = mutableListOf<BufferedImage>()
    val best = plan.actions.indices.maxByOrNull { i -> Shift(config).also { x -> plan.actions.take(i + 1).forEach { a -> x.act(a) } }.events.sumOf { if (it.kind == EventKind.PARITY_DROP) it.amount else 0 } }!!
    plan.actions.forEachIndexed { i, a ->
        s.act(a)
        repeat(4) { app.tick(60); frames += s.frame(0.5) }
        if (i == 12) s.shot("play")
        if (i == best) s.shot("parity-drop")
    }
    gif(frames, File(out, "run.gif"), 7)
    s.shot("initials")
    for (c in "VSH") s.key(c.code, c = c)
    s.key(KeyEvent.VK_ENTER); app.tick(5000); s.shot("result")
    s.open(MenuItem.RECORDS); repeat(2) { s.key(KeyEvent.VK_RIGHT) }; s.shot("records")
    s.open(MenuItem.BADGES); s.shot("achievements")
    s.open(MenuItem.GUIDE); for (i in 1..4) { s.shot("guide-$i"); s.key(KeyEvent.VK_RIGHT) }
    s.open(MenuItem.SETTINGS); s.shot("settings")
    s.open(MenuItem.CLASSIC); repeat(4) { s.act(Action.RIGHT) }; s.shot("classic")
    s.open(MenuItem.GAUNTLET)
    while (app.screen == Screen.PLAY) s.act(Bot.choose(app.shift)!!)
    if (app.screen == Screen.DRAFT) { app.tick(5000); s.shot("draft") }
    for (p in Palette.entries) {
        app.profile.settings.palette = p
        s.home(); app.startShift(ShiftConfig(9, Tier.ELITE, Sector.BLACKSITE))
        repeat(17) { Bot.choose(app.shift)?.let(s::act) }
        app.tick(300); s.shot("palette-${p.name.lowercase()}")
    }
}
