package paritydrop

import kotlin.math.abs

private fun expect(cond: Boolean, name: String) = Tests.guard("v2.1 check: $name") { yes(cond, "v2.1 behaviour changed") }

/** The whole v2.1 suite, unedited. */
private fun originalChecks() {
    val g = Game(seed = 42)

    expect(g.turn == 0 && g.phase == Phase.RUNNING, "starts running at turn 0")
    expect(g.shards.size == 6, "spawns 6 shards")
    expect(g.hazards.size == 3, "spawns 3 hazards")
    expect(g.shards.distinct().size == g.shards.size, "shards do not overlap")
    expect(g.hazards.none { it == g.player }, "no hazard on player start")

    val before = g.player
    g.move(Dir.LEFT)
    expect(g.player == Vec(before.x - 1, before.y), "player moves left")
    expect(g.turn == 1, "turn increments")

    val bounds = Game(seed = 42)
    val walk = Rng(5)
    var inBounds = true
    for (i in 0 until 80) {
        if (bounds.phase != Phase.RUNNING) break
        bounds.move(Dir.values()[walk.next(5)])
        val p = bounds.player
        if (p.x !in 0 until bounds.width || p.y !in 0 until bounds.height) inBounds = false
    }
    expect(inBounds, "player can never leave the grid")

    val chase = Game(seed = 42)
    val distBefore = chase.hazards.minOf { abs(it.x - chase.player.x) + abs(it.y - chase.player.y) }
    chase.move(Dir.WAIT); chase.move(Dir.WAIT)
    val distAfter = chase.hazards.minOf { abs(it.x - chase.player.x) + abs(it.y - chase.player.y) }
    expect(distAfter <= distBefore, "hazards close in on the player")

    val sc = Game(seed = 42)
    var gotShard = false
    for (i in 0 until 80) {
        if (sc.phase != Phase.RUNNING) break
        val target = sc.shards.firstOrNull() ?: break
        val dir = when {
            target.x < sc.player.x -> Dir.LEFT
            target.x > sc.player.x -> Dir.RIGHT
            target.y < sc.player.y -> Dir.UP
            target.y > sc.player.y -> Dir.DOWN
            else -> Dir.WAIT
        }
        val prevScore = sc.score
        sc.move(dir)
        if (sc.score > prevScore) gotShard = true
    }
    expect(gotShard, "collecting a shard scores points")
    expect(sc.shards.isNotEmpty(), "collected shards are replaced")

    val fin = Game(seed = 1, turnLimit = 5)
    var guard = 0
    while (fin.phase == Phase.RUNNING && guard < 200) { fin.move(Dir.WAIT); guard++ }
    expect(fin.phase != Phase.RUNNING, "game always terminates")
    expect(fin.turn <= 5, "turn limit is respected")

    val a = Game(seed = 99); val b = Game(seed = 99)
    repeat(10) { a.move(Dir.RIGHT); b.move(Dir.RIGHT) }
    expect(a.render() == b.render(), "same seed gives identical play")

    val wave = Game(seed = 7, turnLimit = 8)
    var wguard = 0
    while (wave.turn < 4 && wave.phase == Phase.RUNNING && wguard < 100) { wave.move(Dir.WAIT); wguard++ }
    expect(wave.hazards.size >= 4, "first wave adds a drone at the first mark")
    while (wave.turn < 7 && wave.phase == Phase.RUNNING && wguard < 200) { wave.move(Dir.WAIT); wguard++ }
    if (wave.phase == Phase.RUNNING) {
        expect(wave.hazards.size == 5, "second wave caps drones at 5")
    } else {
        expect(wave.dronesDeployed >= 4, "drones escalated before the run ended")
    }

    val frz = Game(seed = 7)
    frz.powerups.add(Vec(frz.player.x + 1, frz.player.y) to Powerup.FREEZE)
    frz.move(Dir.RIGHT)
    expect(frz.frozenTurns == 3, "collecting a freeze cell freezes the drones")
    val held = frz.hazards.toList()
    frz.move(Dir.WAIT); frz.move(Dir.WAIT)
    expect(frz.hazards == held, "drones do not drift while frozen")

    val sh = Game(seed = 7)
    sh.powerups.add(Vec(sh.player.x + 1, sh.player.y) to Powerup.SHIELD)
    sh.move(Dir.RIGHT)
    expect(sh.shield == 3, "shield cell respects the 3-shield cap")
    expect(sh.powerups.isEmpty(), "collected powerups are consumed")

    val spawn = Game(seed = 11)
    var sguard = 0
    while (spawn.turn < 8 && spawn.phase == Phase.RUNNING && sguard < 50) { spawn.move(Dir.WAIT); sguard++ }
    expect(spawn.powerups.size <= 1, "at most one powerup on the grid")
    if (spawn.phase == Phase.RUNNING) expect(spawn.powerups.size == 1, "a powerup appears by turn 8")
}

/** One run of the untouched v2.1 engine: 40 of these were recorded before v3 changed a line. */
private class GoldenRun(val seed: Long, val hash: Long, val phase: Phase, val score: Int, val turn: Int)

private fun hash(s: String, from: Long) = s.fold(from) { h, c -> (h xor c.code.toLong()) * 1099511628211L }

private val GOLDEN = listOf(
    GoldenRun(1, 8421092824033847853L, Phase.LOST, 20, 14),
    GoldenRun(2, 2801521739598306665L, Phase.LOST, 0, 10),
    GoldenRun(3, 1131168868294572208L, Phase.LOST, 10, 14),
    GoldenRun(4, 1095864254204983223L, Phase.LOST, 0, 37),
    GoldenRun(5, -7976263103350153027L, Phase.LOST, 10, 14),
    GoldenRun(6, -8536894225337466437L, Phase.WON, 20, 40),
    GoldenRun(7, 6085188575647227771L, Phase.LOST, 10, 8),
    GoldenRun(8, -5799404049379417675L, Phase.LOST, 10, 17),
    GoldenRun(9, 7310255803976018084L, Phase.WON, 10, 40),
    GoldenRun(10, 2018794223769577757L, Phase.LOST, 30, 40),
    GoldenRun(11, 8725041904849456618L, Phase.LOST, 10, 6),
    GoldenRun(12, 373099419245863755L, Phase.LOST, 0, 8),
    GoldenRun(13, -1568820044613473313L, Phase.LOST, 30, 36),
    GoldenRun(14, -7910580566061033426L, Phase.LOST, 0, 20),
    GoldenRun(15, 4050444811055391545L, Phase.LOST, 0, 38),
    GoldenRun(16, 2261932912020229111L, Phase.LOST, 30, 34),
    GoldenRun(17, -5164646819308834364L, Phase.WON, 10, 40),
    GoldenRun(18, 1008391498436014782L, Phase.LOST, 40, 18),
    GoldenRun(19, 5014718824194389027L, Phase.LOST, 20, 18),
    GoldenRun(20, 4950629660701746868L, Phase.LOST, 0, 6),
    GoldenRun(21, 1662634512453164230L, Phase.LOST, 20, 12),
    GoldenRun(22, 7421726698838938893L, Phase.LOST, 0, 16),
    GoldenRun(23, 6328234105750482493L, Phase.LOST, 0, 16),
    GoldenRun(24, 6765018900238528238L, Phase.LOST, 0, 6),
    GoldenRun(25, 2819684420611384519L, Phase.LOST, 0, 12),
    GoldenRun(26, 2109831754536157266L, Phase.WON, 10, 40),
    GoldenRun(27, -283900299475734167L, Phase.LOST, 30, 10),
    GoldenRun(28, 15613282308853258L, Phase.LOST, 10, 34),
    GoldenRun(29, 8371420533101700159L, Phase.LOST, 0, 6),
    GoldenRun(30, -6322421660954635918L, Phase.LOST, 40, 16),
    GoldenRun(31, 9098454381660944782L, Phase.LOST, 30, 17),
    GoldenRun(32, -8090698491977307961L, Phase.LOST, 0, 24),
    GoldenRun(33, 6888649537753258388L, Phase.LOST, 0, 8),
    GoldenRun(34, -8967996860352634342L, Phase.LOST, 0, 32),
    GoldenRun(35, 7199030051299709654L, Phase.LOST, 0, 9),
    GoldenRun(36, -2889703999511484022L, Phase.LOST, 0, 7),
    GoldenRun(37, -7235091344179074876L, Phase.LOST, 10, 21),
    GoldenRun(38, -7228748937184066384L, Phase.LOST, 0, 22),
    GoldenRun(39, 8306277877445642996L, Phase.LOST, 0, 12),
    GoldenRun(40, -6532816746531240417L, Phase.LOST, 10, 40),
)

private fun stagedClassic(setup: Game.() -> Unit) = Game(seed = 7).apply { shards.clear(); hazards.clear(); powerups.clear(); setup() }

fun classicTests() = Tests.area("CLS", "Classic mode", "Game.kt", "GameTest.kt") {
    originalChecks()
    for (g in GOLDEN) Tests.guard("v2.1 golden transcript, seed ${g.seed}") {
        val game = Game(seed = g.seed)
        val walk = Rng(g.seed * 31 + 5)
        var h = hash(game.render(), -3750763034362895579L)
        while (game.phase == Phase.RUNNING) {
            game.move(Dir.entries[walk.next(5)])
            h = hash(game.render(), h)
        }
        eq(listOf(h, game.phase, game.score, game.turn), listOf(g.hash, g.phase, g.score, g.turn))
    }
    Tests.feature("Classic pays 10, 20, 30 for shards on consecutive turns") {
        val g = stagedClassic { for (x in 5..7) shards += Vec(x, 4) }
        val seen = (1..3).map { g.move(Dir.RIGHT); g.score }
        eq(seen, listOf(10, 30, 60))
    }
    Tests.feature("A Classic combo ends on the first turn without a shard") {
        val g = stagedClassic { shards += Vec(5, 4) }
        g.move(Dir.RIGHT); eq(g.combo, 1); g.shards.clear(); g.move(Dir.LEFT); eq(g.combo, 0)
    }
    Tests.feature("Standing beside a drone in Classic burns a shield each turn") {
        val g = stagedClassic { hazards += Vec(5, 4) }
        g.move(Dir.WAIT); eq(g.shield, 2)
    }
    Tests.feature("Classic shields recover on a turn spent clear of drones") {
        val g = stagedClassic { hazards += Vec(5, 4) }
        g.move(Dir.WAIT); g.hazards.clear(); g.move(Dir.WAIT); eq(g.shield, 3)
    }
    Tests.feature("Touching a Classic drone throws you to a far cell") {
        val g = stagedClassic { hazards += Vec(5, 4) }
        g.move(Dir.RIGHT); eq(g.shield, 2); yes(g.player.distanceTo(Vec(5, 4)) > 3)
    }
    Tests.feature("Classic ends in a loss when the last shield burns") {
        val g = stagedClassic { }
        repeat(3) { g.hazards.clear(); g.hazards += g.player + Dir.RIGHT; g.move(Dir.WAIT); if (g.turn == 2) g.hazards.clear() }
        eq(g.shield, 0); eq(g.phase, Phase.LOST)
    }
    Tests.feature("A Classic game survives to a win at turn 40") {
        val g = stagedClassic { }
        repeat(40) { g.hazards.clear(); g.move(Dir.WAIT) }; eq(g.phase, Phase.WON)
    }
    for (p in Powerup.entries.drop(2)) Tests.guard("a v3 ${p.title} does nothing under Classic rules") {
        val g = stagedClassic { powerups += Vec(5, 4) to p }
        g.move(Dir.RIGHT); eq(listOf(g.shield, g.frozenTurns, g.score, g.powerups.size), listOf(3, 0, 0, 0))
    }
    Tests.feature("Classic never spawns the v3 cells") {
        for (seed in 1L..60L) Game(seed = seed).let { g ->
            while (g.phase == Phase.RUNNING) { g.move(Dir.WAIT); yes(g.powerups.all { it.second.ordinal < 2 }) }
        }
    }
    Tests.guard("tiny Classic boards deal instead of hanging, as v2.1 did") { Game(width = 3, height = 4, seed = 1); Game(width = 4, height = 3, seed = 2) }
    for (dir in STEPS) Tests.feature("Classic stops you at the edge going ${dir.name.lowercase()}") {
        val g = stagedClassic { }
        repeat(9) { g.hazards.clear(); g.move(dir) }
        val (x, y) = g.player
        yes(x in 0..8 && y in 0..8 && (x + dir.dx !in 0..8 || y + dir.dy !in 0..8))
    }
}

/** Engine tests only: needs `src/main` and `src/test`, exactly like v2.1. AllTestsKt adds the window. */
fun engineTests() {
    classicTests()
    ruleTests()
    droneTests()
    contentTests()
    modeTests()
    terminalTests()
}

fun main() {
    engineTests()
    if (Tests.report() > 0) kotlin.system.exitProcess(1)
}
