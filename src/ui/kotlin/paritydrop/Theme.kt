package paritydrop

import java.awt.Color

/** Colours by job, not by name, so a palette can change without the painter noticing. */
class Theme(
    val bg: Color, val panel: Color, val grid: Color, val wall: Color,
    /** The two bits. Everything on 0 is [zero] and round; everything on 1 is [one] and straight. */
    val zero: Color, val one: Color,
    val danger: Color, val good: Color, val special: Color,
    val text: Color, val dim: Color, val ink: Color,
) {
    fun of(p: Parity) = if (p == Parity.ZERO) zero else one

    companion object {
        private fun c(hex: Int) = Color(hex)

        fun of(p: Palette): Theme = when (p) {
            // v2.1's colours. Its courier blue and shard gold became the two bits.
            Palette.NIGHT -> Theme(
                Color(12, 12, 24), c(0x15152A), Color(40, 40, 60), c(0x4A4A70), Color(90, 220, 255), Color(255, 210, 80),
                Color(255, 90, 90), Color(120, 220, 120), Color(170, 150, 255), Color(225, 225, 235), c(0x9494AE), Color(12, 12, 24)
            )

            Palette.CLOUD -> Theme(
                c(0xE6EEF6), c(0xF6FAFD), c(0xBFCEDC), c(0x7F93A8), c(0x0062A8), c(0x9A5200),
                c(0xC2203A), c(0x1B7340), c(0x6A3FB5), c(0x13202E), c(0x47586A), c(0xFFFFFF)
            )

            Palette.CONTRAST -> Theme(
                c(0x000000), c(0x1E1E1E), c(0x5A5A5A), c(0xA0A0A0), c(0x4DF0FF), c(0xFFF04D),
                c(0xFF6B6B), c(0x7CFF7C), c(0xE0B0FF), c(0xFFFFFF), c(0xD8D8D8), c(0x000000)
            )

            Palette.DEUTAN -> Theme(
                c(0x0E1020), c(0x171A30), c(0x30354F), c(0x565D82), c(0x56B4E9), c(0xF0E442),
                c(0xFF7A33), c(0xE6E6F5), c(0xD89BC4), c(0xECECF4), c(0x9AA0BC), c(0x0E1020)
            )

            Palette.AMBER -> Theme(
                c(0x140C02), c(0x1E1303), c(0x3F2A08), c(0x7A5414), c(0xFF9D1E), c(0xFFE9B8),
                c(0xFF6138), c(0xE8C547), c(0xD9A066), c(0xFFD58A), c(0xB98A3E), c(0x140C02)
            )
        }

        /** WCAG contrast ratio, used by the tests to keep every palette readable. */
        fun contrast(a: Color, b: Color): Double {
            fun lum(c: Color): Double {
                fun ch(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
                return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
            }
            val (hi, lo) = listOf(lum(a), lum(b)).sortedDescending()
            return (hi + 0.05) / (lo + 0.05)
        }
    }
}

/** A 5x7 pixel face for the logo and the score, drawn from code so it looks the same on every machine. */
object PixelFont {
    private val glyphs: Map<Char, List<String>> = mapOf(
        'P' to "####.|#...#|#...#|####.|#....|#....|#....", 'A' to ".###.|#...#|#...#|#####|#...#|#...#|#...#",
        'R' to "####.|#...#|#...#|####.|#.#..|#..#.|#...#", 'I' to "#####|..#..|..#..|..#..|..#..|..#..|#####",
        'T' to "#####|..#..|..#..|..#..|..#..|..#..|..#..", 'Y' to "#...#|#...#|.#.#.|..#..|..#..|..#..|..#..",
        'D' to "####.|#...#|#...#|#...#|#...#|#...#|####.", 'O' to ".###.|#...#|#...#|#...#|#...#|#...#|.###.",
        'B' to "####.|#...#|#...#|####.|#...#|#...#|####.", 'C' to ".###.|#...#|#....|#....|#....|#...#|.###.",
        'S' to ".####|#....|#....|.###.|....#|....#|####.", 'x' to ".....|.....|#...#|.#.#.|..#..|.#.#.|#...#",
        '0' to ".###.|#...#|#..##|#.#.#|##..#|#...#|.###.", '1' to "..#..|.##..|..#..|..#..|..#..|..#..|.###.",
        '2' to ".###.|#...#|....#|...#.|..#..|.#...|#####", '3' to "####.|....#|....#|.###.|....#|....#|####.",
        '4' to "...#.|..##.|.#.#.|#..#.|#####|...#.|...#.", '5' to "#####|#....|####.|....#|....#|#...#|.###.",
        '6' to ".###.|#....|#....|####.|#...#|#...#|.###.", '7' to "#####|....#|...#.|..#..|..#..|..#..|..#..",
        '8' to ".###.|#...#|#...#|.###.|#...#|#...#|.###.", '9' to ".###.|#...#|#...#|.####|....#|....#|.###.",
        '+' to ".....|..#..|..#..|#####|..#..|..#..|.....", ' ' to ".....|.....|.....|.....|.....|.....|.....",
        '-' to ".....|.....|.....|#####|.....|.....|.....",
    ).mapValues { it.value.split('|') }

    val supported: Set<Char> get() = glyphs.keys
    fun rows(c: Char): List<String> = glyphs[c] ?: glyphs.getValue(' ')
    fun width(text: String, px: Int): Int = if (text.isEmpty()) 0 else (text.length * 6 - 1) * px

    fun draw(g: java.awt.Graphics2D, text: String, x: Int, y: Int, px: Int, colour: (Int) -> Color) {
        // Antialiasing leaves hairlines between the pixels whenever the window is scaled.
        val smooth = g.getRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING)
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_OFF)
        text.forEachIndexed { i, c ->
            g.color = colour(i)
            rows(c).forEachIndexed { r, row ->
                row.forEachIndexed { k, on -> if (on == '#') g.fillRect(x + (i * 6 + k) * px, y + r * px, px, px) }
            }
        }
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, smooth)
    }
}
