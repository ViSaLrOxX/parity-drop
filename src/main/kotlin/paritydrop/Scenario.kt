package paritydrop

/**
 * A staged board, drawn in ASCII. Lessons use it to set up one idea at a time; tests use it to set up
 * one rule at a time. Staged shifts are never ranked and have no replay code.
 *
 * Tiles and drones use their own glyphs. Also: `@` courier, `*` shard on 0, `$` shard on 1, `0`/`1` pad,
 * and the [Powerup] glyphs.
 */
data class Scenario(
    val tiles: List<List<Tile>>,
    val start: Vec,
    val shards: List<Shard> = emptyList(),
    val pad: Pad? = null,
    val drones: List<Pair<Vec, DroneKind>> = emptyList(),
    val items: List<Pair<Vec, Powerup>> = emptyList(),
    val charge: Int = 0,
    val cargo: Int = 0,
    val shield: Int = 3,
    val chain: Int = 0,
    /** Keep the board stocked the way a real shift does. Off by default so staged boards stay still. */
    val restock: Boolean = false,
) {
    companion object {
        fun parse(art: String, charge: Int = 0, cargo: Int = 0, shield: Int = 3, chain: Int = 0, restock: Boolean = false): Scenario {
            val rows = art.trimIndent().lines().filter { it.isNotBlank() }
            require(rows.isNotEmpty() && rows.all { it.length == rows[0].length }) { "every row must be the same width" }
            var start: Vec? = null
            var pad: Pad? = null
            val shards = mutableListOf<Shard>()
            val drones = mutableListOf<Pair<Vec, DroneKind>>()
            val items = mutableListOf<Pair<Vec, Powerup>>()
            val tiles = rows.mapIndexed { y, row ->
                row.mapIndexed { x, c ->
                    val at = Vec(x, y)
                    val tile = Tile.ofGlyph(c)
                    when {
                        tile != null -> Unit
                        c == '@' -> start = at
                        c == '*' -> shards += Shard(at, Parity.ZERO)
                        c == '$' -> shards += Shard(at, Parity.ONE)
                        c == '0' || c == '1' -> pad = Pad(at, Parity.of(c - '0'))
                        DroneKind.ofGlyph(c) != null -> drones += at to DroneKind.ofGlyph(c)!!
                        Powerup.entries.any { it.glyph == c } -> items += at to Powerup.entries.first { it.glyph == c }
                        else -> throw IllegalArgumentException("unknown glyph '$c' at $x,$y")
                    }
                    tile ?: Tile.FLOOR
                }
            }
            return Scenario(
                tiles, requireNotNull(start) { "a scenario needs an @" }, shards, pad, drones, items,
                charge, cargo, shield, chain, restock
            )
        }
    }
}
