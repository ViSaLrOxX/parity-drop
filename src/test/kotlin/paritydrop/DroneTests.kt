package paritydrop

/** A board with one awake drone of [kind] standing right next to the courier, and the way to walk into it. */
private class Beside(val shift: Shift, val toward: Dir)

private fun beside(kind: DroneKind, charge: Int = 0, frozen: Boolean = false): Beside {
    // An echo starts where you did and wakes five turns later, so walk out and come back to it.
    if (kind == DroneKind.ECHO) return Beside(stage("X@..${if (frozen) "F" else "."}X\nXXEXXX", charge = charge).play("RRRLL"), Dir.LEFT)
    if (frozen) return Beside(stage("XXXXXX\nX@F${kind.glyph}XX\nXXXXXX", charge = charge).play("R"), Dir.RIGHT)
    return Beside(stage("XXXXX\nX@${kind.glyph}XX\nXXXXX", charge = charge), Dir.RIGHT)
}

private fun Shift.drone(k: DroneKind) = drones.first { it.kind == k }

fun droneTests() {
    Tests.area("DRN", "Drones", "Shift.kt, Parts.kt", "DroneTests.kt") {
        for (k in DroneKind.entries) {
            val name = k.title
            val a = if (name[0] in "AEIOU") "an" else "a"
            Tests.feature("Walking into $a $name costs a shield") { val b = beside(k); b.shift.move(b.toward); eq(b.shift.shield, 2) }
            Tests.feature("A hit stuns the $name that landed it") { val b = beside(k); b.shift.move(b.toward); eq(b.shift.drone(k).stun, 3) }
            Tests.feature("Pulsing beside $a $name stuns it") { val b = beside(k, charge = 3); b.shift.act(Action.PULSE); yes(!b.shift.drone(k).active) }
            Tests.feature("You can walk over a stunned $name unhurt") { val b = beside(k, charge = 3); b.shift.act(Action.PULSE); b.shift.move(b.toward); eq(b.shift.shield, 3) }
            Tests.feature("A stunned $name stays exactly where it is") {
                val b = beside(k, charge = 3); b.shift.act(Action.PULSE); val at = b.shift.drone(k).pos; b.shift.play("--"); eq(b.shift.drone(k).pos, at)
            }
            Tests.feature("A freeze cell holds $a $name still") { val b = beside(k, frozen = true); val at = b.shift.drone(k).pos; b.shift.move(Dir.WAIT); eq(b.shift.drone(k).pos, at) }
            Tests.feature("Walking into a frozen $name still hurts") { val b = beside(k, frozen = true); b.shift.move(b.toward); eq(b.shift.shield, 2) }
            Tests.guard("$name has a glyph nothing else uses") {
                val others = DroneKind.entries.filter { it != k }.map { it.glyph } + Tile.entries.map { it.glyph } + Powerup.entries.map { it.glyph } + listOf('@', '*', '$', '0', '1', '!', 'z', 'B')
                yes(k.glyph !in others)
            }
            Tests.feature("The field guide explains the $name") { yes(k.blurb.endsWith(".") && k.blurb.length in 20..90) }
            Tests.guard("$name never stands in a wall, and only an echo can stand in a gate") {
                val tiers = Tier.entries.filter { t -> k in t.opening || k in t.waves.flatten() }
                for (t in tiers) repeat(12) { seed ->
                    wander(ShiftConfig(seed.toLong(), t)) { _, s -> for (d in s.drones.filter { it.kind == k }) { yes(s.tile(d.pos) != Tile.WALL); if (k != DroneKind.ECHO) yes(s.tile(d.pos).gate == null) } }
                }
            }
        }
        for (k in DroneKind.entries.filter { it != DroneKind.ECHO }) Tests.feature("Dashing over ${if (k == DroneKind.INTERCEPTOR) "an" else "a"} ${k.title} is safe") {
            // Pen the drone in so it cannot follow on the same turn.
            val s = stage("XXXXXX\nX@${k.glyph}..X\nXXXXXX", charge = 2).apply { act(Action.DASH_RIGHT) }
            eq(s.player, Vec(3, 1)); yes(s.events.none { it.kind == EventKind.HIT && it.at != s.player })
            yes(s.shield == 3 || s.drone(k).pos == s.player)
        }
    }

    Tests.area("TRC", "Tracer", "Shift.kt", "DroneTests.kt") {
        Tests.feature("A tracer rests on odd turns") { val s = stage("@......#").play("-"); eq(s.drones[0].pos, Vec(7, 0)) }
        Tests.feature("A tracer steps toward you on even turns") { val s = stage("@......#").play("--"); eq(s.drones[0].pos, Vec(6, 0)) }
        Tests.feature("A tracer closes the longer gap first") { eq(stage("@....\n.....\n....#").play("--").drones[0].pos, Vec(3, 2)); eq(stage("@..\n...\n...\n..#").play("--").drones[0].pos, Vec(2, 2)) }
        Tests.feature("A tracer blocked one way slides the other") { eq(stage("@....\n....X\n...X#\n.....").play("--").drones[0].pos, Vec(4, 2)); eq(stage("@....\n.....\n...X#").play("--").drones[0].pos, Vec(4, 1)) }
        Tests.feature("Loud cargo makes tracers move every turn") { eq(stage("@......#", cargo = 5).play("---").drones[0].pos, Vec(4, 0)) }
        Tests.feature("Quiet cargo lets them rest again") { eq(stage("@......#", cargo = 4).play("---").drones[0].pos, Vec(6, 0)) }
        Tests.feature("A tracer that reaches you hits you") { eq(stage("@#").play("--").shield, 2) }
        Tests.feature("A tracer cannot follow you through a gate") { eq(stage("@.o#").play("--").drones[0].pos, Vec(3, 0)) }
        Tests.feature("A tracer cannot stand where another drone is") { val s = stage("@..S#").play("--"); eq(s.drone(DroneKind.TRACER).pos, Vec(4, 0)) }
    }
    Tests.area("HND", "Hound", "Shift.kt", "DroneTests.kt") {
        Tests.feature("A hound runs two turns and rests the third") { val s = stage("@........H"); val xs = (1..6).map { s.play("-"); s.drones[0].pos.x }; eq(xs, listOf(8, 7, 7, 6, 5, 5)) }
        Tests.feature("A hound goes around walls that would hold a tracer") {
            fun hits(k: Char) = stage("@.X.$k\n..X..\n.....").play("-".repeat(12)).stats.hits
            eq(hits('H'), 1); eq(hits('#'), 0)
        }
        Tests.feature("A hound takes a shortest path") { val s = stage("@.X.H\n..X..\n.....").play("--"); eq(s.drones[0].pos.distanceTo(Vec(4, 0)), 2) }
        Tests.feature("A hound with no way to you stays put") { eq(stage("@XH").play("--").drones[0].pos, Vec(2, 0)) }
        Tests.feature("A hound will not enter a gate to reach you") { eq(stage("@oH").play("--").drones[0].pos, Vec(2, 0)) }
        Tests.feature("Bait draws a hound too") { val s = stage("@b....H\n.......\n.......").play("RDD--"); yes(s.drones[0].pos.y == 0) }
    }
    Tests.area("INT", "Interceptor", "Shift.kt", "DroneTests.kt") {
        Tests.feature("An interceptor moves on even turns") { val s = stage("@......I"); val xs = (1..4).map { s.play("-"); s.drones[0].pos.x }; eq(xs, listOf(7, 6, 6, 5)) }
        Tests.feature("An interceptor aims three steps ahead of you") {
            // Walking right along the top: a tracer below you would close vertically, an interceptor leads to the right.
            val s = stage("@........\n.........\n.........\n..I......").play("RR"); eq(s.drones[0].pos, Vec(3, 3))
        }
        Tests.feature("Standing still from the start, you are its target") { eq(stage("@....I").play("--").drones[0].pos, Vec(4, 0)) }
        Tests.feature("An interceptor's aim stops at walls") { eq(stage("@..X...\n.......\nI......").play("RR").drones[0].pos, Vec(1, 2)) }
        Tests.feature("Bait beats prediction") { val s = stage("@b......\n........\n........\n....I...").play("RRR"); yes(s.drones[0].pos.x < 4 || s.drones[0].pos.y < 3); eq(s.drones[0].pos, Vec(3, 3)) }
    }
    Tests.area("PTR", "Patrol", "Shift.kt", "DroneTests.kt") {
        Tests.feature("A patrol moves every turn") { val s = stage("@....\n.....\nP....", tier = Tier.ROOKIE); val xs = (1..3).map { s.play("-"); s.drones[0].pos.x }; eq(xs, listOf(1, 2, 3)) }
        Tests.feature("A patrol turns back at the end of its line") { val s = stage("@...\n....\nP..."); val xs = (1..6).map { s.play("-"); s.drones[0].pos.x }; eq(xs, listOf(1, 2, 3, 2, 1, 0)) }
        Tests.feature("A patrol turns back at walls") { val s = stage("@.....\nXXXXXX\nP..X.."); val xs = (1..4).map { s.play("-"); s.drones[0].pos.x }; eq(xs, listOf(1, 2, 1, 0)) }
        Tests.feature("A patrol chooses the longer line when it arrives") { eq(stage("@.\n..\n..\n..\n.P").drones[0].heading, Dir.UP) }
        Tests.feature("A patrol ignores where you are") { val a = stage("@....\n.....\nP....").play("---").drones[0].pos; val b = stage("....@\n.....\nP....").play("---").drones[0].pos; eq(a, b) }
        Tests.feature("A patrol boxed in on both sides waits") { eq(stage("@.\nXX\nXP\nXX").play("--").drones[0].pos, Vec(1, 2)) }
    }
    Tests.area("SEN", "Sentry", "Shift.kt", "DroneTests.kt") {
        Tests.feature("A sentry fires every fourth turn") { val s = stage("@\nX\nS"); val shots = (1..12).filter { s.play("-"); s.did(EventKind.BEAM) }; eq(shots, listOf(4, 8, 12)) }
        Tests.feature("A sentry warns you the turn before it fires") { val s = stage("@\nX\nS"); val armed = (1..8).filter { s.play("-"); s.drones[0].armed }; eq(armed, listOf(3, 7)) }
        Tests.feature("Standing in the beam when it fires costs a shield") { eq(stage("@...S").play("----").shield, 2) }
        Tests.feature("Stepping out of line dodges the beam") { eq(stage("@...S\n.....").play("---D").shield, 3) }
        Tests.feature("Firewalls block the beam") { eq(stage("@.X.S").play("----").shield, 3) }
        Tests.feature("The beam passes through gates") { yes(Vec(0, 0) in stage("@.o.S").let { it.beamOf(it.drones[0]) }) }
        Tests.feature("The beam covers the whole row and column") { val s = stage("@....\n..S..\n....."); eq(s.beamOf(s.drones[0]).size, 6) }
        Tests.feature("A sentry never moves") { eq(stage("@......S").play("-----").drones[0].pos, Vec(7, 0)) }
        Tests.feature("Stunning a sentry delays its next shot") { val s = stage("S@\nX.\nX.", charge = 3); s.play("PDD"); val shots = (4..10).filter { s.play("-"); s.did(EventKind.BEAM) }; eq(shots, listOf(8)) }
    }
    Tests.area("MIR", "Mirror", "Shift.kt", "DroneTests.kt") {
        for (d in STEPS) Tests.feature("Walk ${d.name.lowercase()} and a mirror steps ${d.opposite().name.lowercase()}") {
            val s = stage("......\n.@....\n......\n......\n....M.\n......"); val at = s.drones[0].pos; s.move(d); eq(s.drones[0].pos, at + d.opposite())
        }
        Tests.feature("Wait and a mirror waits") { val s = stage("@...\n....\n..M."); s.play("--"); eq(s.drones[0].pos, Vec(2, 2)) }
        Tests.feature("Bump a wall and a mirror does not move") { val s = stage("@...\n....\n..M.").play("L"); eq(s.drones[0].pos, Vec(2, 2)) }
        Tests.feature("A mirror stops at walls") { val s = stage("@...\n....\n..MX"); s.play("R"); eq(s.drones[0].pos, Vec(1, 2)); s.play("L"); s.play("L"); eq(s.drones[0].pos, Vec(2, 2)) }
        Tests.feature("A dash moves a mirror only one cell") { val s = stage("@....\n.....\n....M", charge = 2).play("r"); eq(s.drones[0].pos, Vec(3, 2)) }
    }
    Tests.area("ECH", "Echo", "Shift.kt", "DroneTests.kt") {
        Tests.feature("An echo sleeps for its first five turns") { val s = stage("@.......\nEXXXXXXX"); val awake = (1..6).filter { s.play("R"); s.drones[0].active }; eq(awake, listOf(5, 6)) }
        Tests.feature("An echo walks exactly where you walked, five turns later") {
            val s = stage("@....\n.....\n.....\n....E"); val path = "RRDDRUURD"; for (c in path) s.play(c.toString())
            eq(s.drones[0].pos, s.trail[s.turn - 5])
        }
        Tests.feature("Stand still for five turns and the echo catches you") { eq(stage("@...\n...E").play("RRR------").shield, 2) }
        Tests.feature("Stunning an echo puts it further behind for good") { val s = stage("@........\n........E", charge = 3).play("RRRRRR"); s.play("L"); val c = s.drones[0].pos; yes(c.x <= 2) }
        Tests.feature("An echo follows you through gates") { val s = stage("@.......\n.......E"); s.play("RRRRRRR"); eq(s.drones[0].pos, s.trail[2]) }
    }
    Tests.area("JAM", "Jammer", "Shift.kt", "DroneTests.kt") {
        for (d in 1..2) Tests.feature("A jammer $d ${if (d == 1) "cell" else "cells"} away jams you") { yes(stage("@" + ".".repeat(d - 1) + "J").jammed) }
        Tests.feature("Three cells away you are clear of a jammer") { yes(!stage("@..J").jammed) }
        Tests.feature("Jammed, a matching shard gives no charge") { eq(stage("@*\nX.\nXJ").play("R").stats.matched, 0) }
        Tests.feature("Jammed, a matched pad pays as a plain drop") { val s = stage("@0\nX.\nXJ", cargo = 2).play("R"); eq(s.stats.parityDrops, 0); eq(s.stats.drops, 1) }
        Tests.feature("A jammer beats a wild bit") { eq(stage("@w0.\nXX.X\nXXJX", cargo = 1).play("RR").stats.parityDrops, 0) }
        Tests.feature("A stunned jammer jams nothing") { yes(!stage("@J", charge = 3).play("P").jammed) }
        Tests.feature("A frozen jammer jams nothing") { yes(!stage("@F.J").play("R").jammed) }
        Tests.feature("A jammer creeps toward you every third turn") { val s = stage("@.......J"); val xs = (1..6).map { s.play("-"); s.drones[0].pos.x }; eq(xs, listOf(8, 8, 7, 7, 7, 6)) }
    }
    Tests.area("WAV", "Waves", "Shift.kt, Tuning.kt", "DroneTests.kt") {
        for (t in Tier.entries) {
            Tests.feature("${t.title} opens with ${t.opening.joinToString(", ") { it.title.lowercase() }}") { eq(Shift(3, t).drones.map { it.kind }, t.opening) }
            for ((i, w) in t.waves.withIndex()) Tests.feature("On ${t.title}, turn ${listOf(15, 30)[i]} brings ${w.joinToString(" and ") { "a${if (it.title[0] in "AEIOU") "n" else ""} ${it.title.lowercase()}" }}") {
                val run = generateSequence(1L) { it + 1 }.map { Shift(it, t) }.first { s -> while (s.phase == Phase.RUNNING && s.turn < listOf(15, 30)[i]) s.act(Bot.choose(s, 3, 8)!!); s.turn == listOf(15, 30)[i] }
                eq(run.drones.takeLast(w.size).map { it.kind }, w); yes(run.did(EventKind.WAVE))
            }
        }
        Tests.feature("Every arrival is marked on the grid two turns ahead") {
            repeat(20) { seed -> wander(ShiftConfig(seed.toLong())) { b, a -> if (a.drones.size > b.drones.size) yes(b.incoming.any { it.onTurn == a.turn }); if (a.did(EventKind.WAVE_WARNING)) eq(a.incoming[0].onTurn, a.turn + 2) } }
        }
        Tests.feature("Nothing arrives within two cells of you") {
            repeat(60) { seed -> wander(ShiftConfig(seed.toLong())) { b, a -> for (d in a.drones.drop(b.drones.size)) yes(d.pos.distanceTo(a.player) > 2, "${d.kind} at ${d.pos}, courier ${a.player}") } }
        }
        Tests.feature("Stand two cells from an arrival marker and the drone lands somewhere else") {
            var crowded = 0
            for (seed in 1L..400L) {
                val s = Shift(ShiftConfig(seed, Tier.ROOKIE, Sector.OPEN_GRID))
                while (s.turn < 13 && s.phase == Phase.RUNNING) s.act(Action.walk(STEPS[(seed.toInt() + s.turn) % 4]))
                val mark = s.incoming.firstOrNull()?.pos ?: continue
                repeat(2) { s.move((STEPS + Dir.WAIT).minByOrNull { kotlin.math.abs((s.player + it).distanceTo(mark) - 2) }!!) }
                if (s.phase != Phase.RUNNING || s.player.distanceTo(mark) != 2) continue
                crowded += 1
                yes(s.drones.last().pos.distanceTo(s.player) > 2, "landed ${s.drones.last().pos.distanceTo(s.player)} away")
            }
            yes(crowded > 5, "only $crowded cases")
        }
        Tests.feature("Opening drones start more than three cells away") { for (t in Tier.entries) for (seed in 1L..40L) yes(Shift(seed, t).drones.all { it.pos.distanceTo(Sector.START) > 3 }) }
        Tests.guard("no two drones share a cell unless one is an echo") {
            repeat(60) { seed -> wander(ShiftConfig(seed.toLong(), Tier.entries[seed % 4])) { _, s -> s.drones.filter { it.kind != DroneKind.ECHO }.map { it.pos }.let { eq(it.toSet().size, it.size) } } }
        }
    }
    Tests.area("THR", "Threat markers", "Shift.kt", "DroneTests.kt") {
        for (b in Sector.entries) Tests.feature("On ${b.title}, no hit ever comes from an unmarked cell") {
            repeat(24) { seed ->
                wander(ShiftConfig(seed + 1L, Tier.entries[seed % 4], b)) { before, after ->
                    if (after.did(EventKind.HIT)) yes(after.player in before.dangerCells(), "unmarked hit at ${after.player} on turn ${after.turn}, seed $seed")
                }
            }
        }
        Tests.feature("An armed sentry's whole beam is marked") { val s = stage("@...\n..S.\n....").play("---"); yes(s.dangerCells().containsAll(s.beamOf(s.drones[0]))) }
        Tests.feature("A resting tracer marks only its own cell") { eq(stage("@....#").dangerCells(), setOf(Vec(5, 0))) }
        Tests.feature("A stunned drone marks nothing") { eq(stage("@#", charge = 3).play("P").dangerCells(), emptySet()) }
        Tests.feature("A frozen drone marks only its own cell") { eq(stage("@F...#").play("R").dangerCells(), setOf(Vec(5, 0))) }
        Tests.feature("A patrol marks the cell it is about to take") { yes(Vec(1, 2) in stage("@....\n.....\nP....").dangerCells()) }
    }
}
