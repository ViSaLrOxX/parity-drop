package paritydrop

import kotlin.math.abs

fun main(args: Array<String>) {
    val seed = args.getOrNull(0)?.toLongOrNull() ?: 7
    val game = Game(seed = seed)
    println("FRAME")
    print(game.render())
    while (game.phase == Phase.RUNNING) {
        val target = game.shards.minByOrNull { abs(it.x - game.player.x) + abs(it.y - game.player.y) }!!
        val options = listOf(Dir.LEFT, Dir.RIGHT, Dir.UP, Dir.DOWN, Dir.WAIT)
        fun danger(p: Vec) = game.hazards.count { abs(it.x - p.x) + abs(it.y - p.y) <= 1 }
        val scored = options.map { d ->
            val p = Vec(game.player.x + d.dx, game.player.y + d.dy)
            val inside = p.x in 0 until game.width && p.y in 0 until game.height
            val dist = abs(target.x - p.x) + abs(target.y - p.y)
            Triple(d, if (inside) dist else 99, danger(p))
        }
        val best = scored.sortedWith(compareBy({ it.third }, { it.second })).first().first
        game.move(best)
        println("FRAME")
        print(game.render())
    }
    println("RESULT ${game.phase} score=${game.score} turns=${game.turn}")
}
