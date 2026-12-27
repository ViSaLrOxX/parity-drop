package paritydrop

private const val ROOM = """
.....
.....
..@..
.....
.....
"""
private const val BOX = """
XXX
X@X
XXX
"""
private val HOME = Vec(2, 2)
private fun Dir.say() = name.lowercase()

/** `@` beside a pad. Arriving on (1,0) on turn 1 puts the courier on bit 0. */
private fun atPad(
    matched: Boolean, cargo: Int, chain: Int = 0, tier: Tier = Tier.ROOKIE, modules: Set<Module> = emptySet(),
    mutators: Set<Mutator> = emptySet(), shield: Int = 3, restock: Boolean = false,
) = stage("@${if (matched) 0 else 1}......", cargo = cargo, chain = chain, tier = tier, modules = modules, mutators = mutators, shield = shield, restock = restock)

fun ruleTests() {
    Tests.area("MOV", "Moving", "Shift.kt", "RuleTests.kt") {
        for (d in STEPS) Tests.feature("Walking ${d.say()} moves the courier one cell ${d.say()}") { eq(stage(ROOM).apply { move(d) }.player, HOME + d) }
        Tests.feature("Waiting leaves the courier where it is") { eq(stage(ROOM).apply { move(Dir.WAIT) }.player, HOME) }
        for ((name, a) in listOf("walk" to Action.UP, "wait" to Action.WAIT, "dash" to Action.DASH_UP, "pulse" to Action.PULSE))
            Tests.feature("A $name takes exactly one turn") { eq(stage(ROOM, charge = 6).apply { act(a) }.turn, 1) }
        for (d in STEPS) Tests.feature("Walking ${d.say()} off the edge of the board goes nowhere") {
            val s = stage("@").apply { move(d) }; eq(s.player, Vec(0, 0)); eq(s.stats.bumps, 1)
        }
        for (d in STEPS) Tests.feature("A firewall stops a courier walking ${d.say()}") { eq(stage(BOX).apply { move(d) }.player, Vec(1, 1)) }
        Tests.feature("A bump still costs the turn") { eq(stage(BOX).apply { move(Dir.UP) }.turn, 1) }
        for (d in STEPS) Tests.feature("Dashing ${d.say()} moves two cells ${d.say()}") {
            eq(stage(ROOM, charge = 2).apply { act(Action.dash(d)) }.player, HOME + d + d)
        }
        Tests.feature("A dash costs 2 charge") { eq(stage(ROOM, charge = 5).apply { act(Action.DASH_UP) }.charge, 3) }
        Tests.feature("A dash without the charge for it is refused and costs nothing") {
            val s = stage(ROOM, charge = 1); val was = s.render(); yes(!s.act(Action.DASH_UP)); eq(s.render(), was)
        }
        Tests.feature("A dash cannot go through a firewall") { yes(!stage("@X..", charge = 6).isLegal(Action.DASH_RIGHT)) }
        Tests.feature("A dash cannot land in a firewall") { yes(!stage("@.X.", charge = 6).isLegal(Action.DASH_RIGHT)) }
        Tests.feature("A dash cannot land off the board") { yes(!stage("@.", charge = 6).isLegal(Action.DASH_RIGHT)) }
        Tests.feature("A dash can cross a gate that is shut") {
            for (g in "oi") eq(stage("@$g..", charge = 2).apply { act(Action.DASH_RIGHT) }.player, Vec(2, 0))
        }
        Tests.feature("A dash scoops up a shard it passes over") { eq(stage("@*..", charge = 2).apply { act(Action.DASH_RIGHT) }.cargo, 1) }
        Tests.feature("A dash picks up both the shard it crosses and the one it lands on") { eq(stage("@*$.", charge = 2).apply { act(Action.DASH_RIGHT) }.cargo, 2) }
        Tests.guard("a refused action is not recorded") { eq(stage(ROOM).apply { act(Action.PULSE) }.actions.size, 0) }
        Tests.feature("The trail remembers every cell the courier ended a turn on") {
            eq(stage(ROOM).play("UL-").trail, listOf(Vec(2, 2), Vec(2, 1), Vec(1, 1), Vec(1, 1)))
        }
        Tests.feature("Nothing can be played once the shift is over") {
            val s = stage(ROOM, turns = 1).play("-"); yes(!s.act(Action.WAIT)); eq(s.legalActions(), emptyList())
        }
        Tests.feature("Walking and waiting are always allowed, even into a wall") {
            val legal = stage(BOX).legalActions(); for (a in listOf(Action.UP, Action.DOWN, Action.LEFT, Action.RIGHT, Action.WAIT)) yes(a in legal)
        }
        for (d in STEPS) Tests.guard("the courier remembers heading ${d.say()}") { eq(stage(ROOM).apply { move(d) }.heading, d) }
        Tests.guard("a bump does not change heading") { eq(stage("@..").play("RLL").heading, Dir.LEFT); eq(stage("@..").play("L").heading, Dir.WAIT) }
        for (d in Dir.entries) Tests.guard("v2.1's move(Dir.${d.name}) still works and matches act()") {
            val a = stage(ROOM).apply { move(d) }; val b = stage(ROOM).apply { act(Action.walk(d)) }; eq(a.render(), b.render())
        }
    }

    Tests.area("BIT", "The parity rule", "Parts.kt, Shift.kt", "RuleTests.kt") {
        for (d in STEPS) Tests.feature("Walking ${d.say()} keeps your bit") { val s = stage(ROOM); val p = s.parity; s.move(d); eq(s.parity, p) }
        Tests.feature("Waiting flips your bit") { val s = stage(ROOM); val p = s.parity; s.move(Dir.WAIT); eq(s.parity, p.flipped) }
        Tests.feature("Waiting twice puts your bit back") { val s = stage(ROOM); val p = s.parity; s.play("--"); eq(s.parity, p) }
        for (d in STEPS) Tests.feature("Bumping a wall to the ${mapOf(Dir.UP to "north", Dir.DOWN to "south", Dir.LEFT to "west", Dir.RIGHT to "east")[d]} flips your bit") {
            val s = stage(BOX); val p = s.parity; s.move(d); eq(s.parity, p.flipped)
        }
        for (d in STEPS) Tests.feature("Dashing ${d.say()} flips your bit") {
            val s = stage(ROOM, charge = 2); val p = s.parity; s.act(Action.dash(d)); eq(s.parity, p.flipped)
        }
        Tests.feature("Pulsing flips your bit") { val s = stage(ROOM, charge = 3); val p = s.parity; s.act(Action.PULSE); eq(s.parity, p.flipped) }
        for ((g, name, art, code) in listOf(
            listOf("^", "up", ".\n.\n^\n@", "U"), listOf("v", "down", "@\nv\n.\n.", "D"), listOf("<", "left", "..<@", "L"), listOf(">", "right", "@>..", "R")
        )) Tests.feature("A belt running $name flips your bit ($g)") {
            val s = stage(art); val p = s.parity; s.play(code); eq(s.parity, p.flipped)
        }
        Tests.feature("A warp an even distance away keeps your bit") { val s = stage("@&.&"); val p = s.parity; s.play("R"); eq(s.player, Vec(3, 0)); eq(s.parity, p) }
        Tests.feature("A warp an odd number of cells away flips your bit") { val s = stage("@&&"); val p = s.parity; s.play("R"); eq(s.player, Vec(2, 0)); eq(s.parity, p.flipped) }
        for (b in Sector.entries) Tests.feature("On ${b.title}, no walk without a belt or warp ever flips your bit") {
            repeat(6) { seed ->
                wander(ShiftConfig(seed + 1L, Tier.ROOKIE, b)) { before, after ->
                    val walked = after.actions.last().kind == ActionKind.WALK && after.player != before.player
                    if (walked && !after.did(EventKind.BELT) && !after.did(EventKind.WARP)) eq(after.parity, before.parity)
                }
            }
        }
        Tests.feature("Every flip is counted and announced") {
            val s = stage(ROOM).play("-U-"); eq(s.stats.flips, 2); yes(s.did(EventKind.FLIP))
        }
        Tests.feature("A straight walk announces no flip") { yes(!stage(ROOM).play("U").did(EventKind.FLIP)) }
        Tests.guard("the bit is always (x + y + turn) mod 2") {
            repeat(30) { seed -> wander(ShiftConfig(seed.toLong(), Tier.ELITE)) { _, s -> eq(s.parity.bit, (s.player.x + s.player.y + s.turn) % 2) } }
        }
        Tests.guard("Parity.flipped is its own inverse") { for (p in Parity.entries) { eq(p.flipped.flipped, p); yes(p.flipped != p) } }
        Tests.guard("Parity.of reads the low bit") { eq((0..3).map { Parity.of(it).bit }, listOf(0, 1, 0, 1)) }
    }

    Tests.area("SHD", "Shards and cargo", "Shift.kt", "RuleTests.kt") {
        for ((g, p) in listOf('*' to 0, '$' to 1)) Tests.feature("Walking onto a shard on $p puts it aboard") { val s = stage("@$g..").play("R"); eq(s.cargo, 1); eq(s.shards.size, 0) }
        for (p in 0..1) Tests.feature("A shard on $p gives 1 charge to a courier on $p") {
            val s = stage(if (p == 0) "@*" else ".@$").play("R"); eq(s.parity.bit, p); eq(s.charge, 1); eq(s.stats.matched, 1)
        }
        for (p in 0..1) Tests.feature("A shard on $p gives no charge to a courier on ${1 - p}") {
            val s = stage(if (p == 0) ".@*" else "@$").play("R"); eq(s.charge, 0); eq(s.stats.matched, 0); eq(s.cargo, 1)
        }
        Tests.feature("Charge stops at a full bar of 6") { eq(stage("@*", charge = 6).play("R").charge, 6) }
        Tests.feature("The bag holds 6 shards") { val s = stage("@*****$*", charge = 0).play("RRRRRRR"); eq(s.cargo, 6); eq(s.shards.size, 1) }
        Tests.feature("A full bag leaves the shard on the floor and says so") { val s = stage("@*", cargo = 6).play("R"); eq(s.shards.size, 1); yes(s.did(EventKind.BAG_FULL)) }
        Tests.feature("Shards score nothing until they are dropped") { eq(stage("@***").play("RRR").score, 0) }
        Tests.feature("Cargo is loud from 5 shards up") { yes(!stage("@", cargo = 4).loud); yes(stage("@", cargo = 5).loud) }
        Tests.feature("Every turn spent loud is counted") { eq(stage("@..", cargo = 5).play("---").stats.loudTurns, 3) }
        Tests.feature("A shift opens with 8 shards on the grid") { for (s in 1L..20L) eq(Shift(s).shards.size, 8) }
        Tests.feature("A collected shard is replaced the same turn") {
            repeat(10) { seed -> wander(ShiftConfig(seed.toLong(), Tier.ROOKIE)) { _, s -> yes(s.shards.size >= Shift.SHARDS_ON_GRID) } }
        }
        Tests.feature("Both bits turn up among the shards about equally") {
            val ones = (1L..500L).sumOf { Shift(it).shards.count { s -> s.parity == Parity.ONE } }; yes(ones in 1850..2150, "$ones of 4000")
        }
        for (b in Sector.entries) Tests.feature("On ${b.title}, shards only ever lie on open floor, one to a cell") {
            repeat(6) { seed ->
                wander(ShiftConfig(seed + 1L, Tier.ROOKIE, b)) { _, s ->
                    yes(s.shards.map { it.pos }.let { it.size == it.toSet().size }, "two shards share a cell")
                    yes(s.shards.all { s.tile(it.pos) == Tile.FLOOR }, "shard off the floor")
                }
            }
        }
    }

    Tests.area("DRP", "The drop", "Shift.kt", "RuleTests.kt") {
        for (n in 1..6) {
            val base = 10 * n * (n + 1) / 2
            Tests.feature("Dropping $n on the wrong bit banks $base") { eq(atPad(false, n).play("R").score, base) }
            Tests.feature("A parity drop of $n banks ${base * 2}") { eq(atPad(true, n).play("R").score, base * 2) }
        }
        for (c in 1..4) Tests.feature("With a chain of $c, a parity drop pays x${minOf(c + 1, 4) + 1}") {
            val s = atPad(true, 2, chain = c).play("R"); eq(s.score, 30 * (minOf(c + 1, 4) + 1)); eq(s.chain, minOf(c + 1, 4))
        }
        Tests.feature("The chain stops growing at 4, which pays x5") { eq(atPad(true, 1, chain = 4).play("R").chain, 4) }
        Tests.feature("A mismatched drop pays x1 however long the chain was") { eq(atPad(false, 2, chain = 4).play("R").score, 30) }
        Tests.feature("A mismatched drop ends the chain and says so") { val s = atPad(false, 2, chain = 3).play("R"); eq(s.chain, 0); yes(s.did(EventKind.CHAIN_LOST)) }
        for (t in Tier.entries) Tests.feature("${t.title} pays ${t.payout}% for a drop") { eq(atPad(true, 4, tier = t).play("R").score, 200 * t.payout / 100) }
        Tests.feature("Dropping empties the bag") { eq(atPad(true, 3).play("R").cargo, 0) }
        Tests.feature("Standing on the pad with nothing aboard does nothing") { val s = atPad(true, 0).play("R"); eq(s.stats.drops, 0); eq(s.chain, 0) }
        Tests.feature("An empty visit to the pad does not break the chain") { eq(atPad(false, 0, chain = 2).play("R").chain, 2) }
        Tests.feature("Waiting on the pad cannot bank the same cargo twice") { val s = atPad(true, 3).play("R-"); eq(s.stats.drops, 1) }
        Tests.feature("The pad moves after every drop") { for (seed in 1L..20L) { val s = stage("@0.......\n.........\n.........", cargo = 1, restock = true); s.play("R"); yes(s.pad!!.pos != Vec(1, 0)) } }
        Tests.feature("A new pad lands at least 3 cells from you") {
            repeat(20) { seed -> var last: Pad? = null; wander(ShiftConfig(seed.toLong(), Tier.AGENT)) { before, s -> if (s.pad != before.pad) { last = s.pad; yes(last!!.pos.distanceTo(s.player) >= 3) } } }
        }
        Tests.feature("The pad asks for each bit about half the time") { yes((1L..1000L).count { Shift(it).pad!!.parity == Parity.ONE } in 440..560) }
        Tests.feature("A dash onto the pad drops too") { val s = stage("@.1", cargo = 2, charge = 2).play("r"); eq(s.stats.drops, 1); eq(s.stats.dashDrops, 1) }
        Tests.feature("Arriving on the pad by belt drops too") { eq(stage("@>0", cargo = 2).play("R").stats.drops, 1) }
        Tests.feature("The quoted drop value is what you are paid, matched or not") {
            for (n in 1..6) for (m in listOf(true, false)) for (c in 0..4) { val s = atPad(m, n, chain = c); val quote = s.dropValue(n, m); eq(s.play("R").score, quote) }
        }
        Tests.feature("The pad shows as matched only when a walk in would match") {
            yes(atPad(true, 1).padMatched); yes(!atPad(false, 1).padMatched)
        }
        Tests.feature("The shift remembers its biggest drop") { eq(atPad(true, 4).play("R").stats.bestDrop, 200) }
        Tests.feature("Full loads are counted") { eq(atPad(true, 6).play("R").stats.fullDrops, 1); eq(atPad(true, 5).play("R").stats.fullDrops, 0) }
        Tests.feature("The turn of the first drop is remembered") { eq(stage("@..0", cargo = 1).play("RRR").stats.firstDropTurn, 3) }
        Tests.feature("A drop in the last five turns counts as a late drop") {
            eq(stage("@0", cargo = 1, turns = 5).play("R").stats.lateDrops, 1); eq(stage("@0", cargo = 1, turns = 6).play("R").stats.lateDrops, 0)
        }
        Tests.feature("A parity drop and a plain drop are announced differently") {
            yes(atPad(true, 1).play("R").did(EventKind.PARITY_DROP)); yes(atPad(false, 1).play("R").did(EventKind.DROP))
        }
        Tests.guard("a pad can be placed on every board") { for (b in Sector.entries) for (s in 1L..10L) yes(Shift(ShiftConfig(s, Tier.ROOKIE, b)).pad != null) }
    }

    Tests.area("HIT", "Shields, hits and grazing", "Shift.kt", "RuleTests.kt") {
        Tests.feature("A shift starts on 3 shields") { eq(Shift(1L).shield, 3) }
        Tests.feature("Being hit costs one shield") { eq(stage("@#").play("R").shield, 2) }
        Tests.feature("Being hit spills half your cargo, rounded up") { for ((had, kept) in listOf(1 to 0, 2 to 1, 3 to 1, 5 to 2, 6 to 3)) eq(stage("....\n.@#.\n....", cargo = had).play("R").cargo, kept) }
        Tests.feature("Spilled shards land around you and can be picked up again") { val s = stage("....\n.@#.\n....", cargo = 4).play("R"); eq(s.shards.size, 2); yes(s.shards.all { maxOf(kotlin.math.abs(it.pos.x - 2), kotlin.math.abs(it.pos.y - 1)) == 1 }) }
        Tests.feature("Spilled shards with nowhere to land are gone") { val s = stage("X@#X", cargo = 6).play("R"); eq(s.cargo, 3); eq(s.shards.size, 1) }
        Tests.feature("Being hit breaks your chain") { eq(stage("@#", chain = 3).play("R").chain, 0) }
        Tests.feature("You cannot be hit again for the next two turns") {
            val s = stage("@##.").play("R"); eq(s.shield, 2); eq(s.graceTurns, 2); s.play("R"); eq(s.shield, 2); s.play("-"); eq(s.shield, 2)
        }
        Tests.feature("The drone that hit you is stunned for three turns") { val s = stage("@#").play("R"); eq(s.drones[0].stun, 3); s.play("--"); eq(s.drones[0].stun, 1) }
        Tests.feature("Losing the last shield ends the shift") { val s = stage("@#", shield = 1).play("R"); eq(s.phase, Phase.LOST); yes(s.did(EventKind.LOST)) }
        Tests.feature("Score already banked survives a loss") { val s = stage("@0.#", cargo = 2, shield = 1).play("R"); val b = s.score; while (s.phase == Phase.RUNNING) s.act(Action.RIGHT); eq(s.phase, Phase.LOST); yes(s.score >= b && b == 60) }
        Tests.feature("Unbanked cargo is worth nothing at the end") { val s = stage("@", cargo = 6, turns = 1).play("-"); eq(s.score, 75) }
        for (n in 1..3) Tests.feature("Surviving with $n ${if (n == 1) "shield" else "shields"} adds ${n * 25}") { val s = stage("@", shield = n, turns = 2).play("--"); eq(s.phase, Phase.WON); eq(s.survivalBonus, n * 25) }
        Tests.feature("A lost shift earns no survival bonus") { eq(stage("@#", shield = 1).play("R").survivalBonus, 0) }
        Tests.feature("Surviving on the last turn wins the shift") { eq(stage("@", turns = 40).play("-".repeat(40)).phase, Phase.WON) }
        Tests.feature("Grazing a drone gives 1 charge and 5 points") { val s = stage("@.S").play("R"); eq(s.charge, 1); eq(s.score, 5); eq(s.stats.grazes, 1) }
        Tests.feature("Hanging around beside the same drone grazes it only once") { eq(stage("....\n@.S.\n....").play("R--").stats.grazes, 1) }
        Tests.feature("Get more than three cells clear and a drone can be grazed again") { eq(stage("....@.S", shield = 3).play("RLLLRR").stats.grazes, 1); eq(stage(".....@.S").play("RLLLRRR").stats.grazes, 2) }
        Tests.feature("Stepping back three cells is not far enough to graze the same drone again") { val s = stage(".....@..\n......S.").play("RLLRR"); eq(s.stats.hits, 0); eq(s.stats.grazes, 1) }
        Tests.feature("Grazing two drones at once pays for both") { eq(stage(".S.\n@..\n.S.").play("R").stats.grazes, 2) }
        Tests.feature("A diagonal drone is not a graze") { eq(stage("..S\n@..").play("R").stats.grazes, 0) }
        Tests.feature("A stunned drone cannot be grazed") { val s = stage("@.S", charge = 3).play("PR"); eq(s.stats.grazes, 0) }
        Tests.feature("The turn you are hit, nothing counts as a graze") { eq(stage("...\n@#S").play("R").stats.grazes, 0) }
        for (t in Tier.entries) Tests.feature("A graze on ${t.title} pays ${5 * t.payout / 100}") { eq(stage("@.S", tier = t).play("R").score, 5 * t.payout / 100) }
        Tests.guard("only one hit can land in a turn") { repeat(60) { seed -> wander(ShiftConfig(seed.toLong(), Tier.ELITE)) { b, a -> yes(b.shield - a.shield <= 1) } } }
        Tests.guard("shield never leaves 0..cap and the shift ends exactly at 0") { repeat(60) { seed -> wander(ShiftConfig(seed.toLong(), Tier.VETERAN)) { _, s -> yes(s.shield in 0..s.rules.shieldCap); eq(s.shield == 0, s.phase == Phase.LOST) } } }
    }

    Tests.area("PUL", "Pulse", "Shift.kt", "RuleTests.kt") {
        Tests.feature("A pulse costs 3 charge") { eq(stage(ROOM, charge = 5).play("P").charge, 2) }
        Tests.feature("A pulse without the charge for it is refused and costs nothing") { val s = stage(ROOM, charge = 2); val was = s.render(); yes(!s.act(Action.PULSE)); eq(s.render(), was) }
        for (d in 1..2) Tests.feature("A pulse reaches a drone $d ${if (d == 1) "cell" else "cells"} away") { eq(stage("@" + ".".repeat(d - 1) + "S", charge = 3).play("P").drones[0].stun, 3) }
        Tests.feature("A pulse does not reach a drone 3 cells away") { eq(stage("@..S", charge = 3).play("P").drones[0].stun, 0) }
        Tests.feature("A pulse goes through walls") { yes(!stage("@XS", charge = 3).play("P").drones[0].active) }
        Tests.feature("One pulse stuns every drone in reach") { eq(stage("S.S\n.@.\nS.S", charge = 3).play("P").stats.stuns, 4) }
        Tests.feature("A pulsed drone sleeps through your next three turns") { val s = stage("@S", charge = 3).play("P"); val seen = (1..3).map { s.play("-"); s.drones[0].active }; eq(seen, listOf(false, false, true)) }
        Tests.feature("A pulse protects you on the turn you use it") { eq(stage("@#", charge = 3).play("P-").shield, 3) }
        Tests.feature("A pulse with nothing in reach still costs the charge and the turn") { val s = stage("@", charge = 3).play("P"); eq(s.charge, 0); eq(s.turn, 1); eq(s.stats.stuns, 0) }
        Tests.feature("The pulse announces its reach for the ring on screen") { eq(stage("@", charge = 3).play("P").events.first { it.kind == EventKind.PULSE }.amount, 2) }
    }

    Tests.area("CEL", "Cells", "Shift.kt", "RuleTests.kt") {
        for (p in Powerup.entries) {
            Tests.feature("Walking onto a ${p.title} uses it up at once") { val s = stage("@${p.glyph}").play("R"); eq(s.items.size, 0); eq(s.stats.items, 1) }
            Tests.feature("Picking up a ${p.title} announces it by name") { eq(stage("@${p.glyph}").play("R").events.first { it.kind == EventKind.ITEM }.note, p.title) }
            Tests.guard("a ${p.title} is remembered for the Full kit achievement") { eq(stage("@${p.glyph}").play("R").stats.itemKinds, 1 shl p.ordinal) }
            Tests.feature("Real shifts deal the ${p.title}") { yes((1L..200L).any { seed -> var seen = false; wander(ShiftConfig(seed, Tier.ROOKIE)) { _, s -> if (s.items.any { it.second == p }) seen = true }; seen }) }
        }
        Tests.feature("A shield cell restores one shield") { eq(stage("@+", shield = 1).play("R").shield, 2) }
        Tests.feature("A shield cell cannot go past the cap") { eq(stage("@+", shield = 3).play("R").shield, 3) }
        Tests.feature("A freeze cell stops drones that turn and for three more") {
            val s = stage("@F.....#").play("R"); val start = s.drones[0].pos; eq(s.frozenTurns, 3); s.play("---"); eq(s.drones[0].pos, start); eq(s.frozenTurns, 0); s.play("--"); yes(s.drones[0].pos != start)
        }
        Tests.feature("A magnet pulls in all eight neighbours") { eq(stage("***.\n@m*.\n***.").play("R").cargo, 6) }
        Tests.feature("A magnet lasts five more turns") { val s = stage("@m...").play("R"); eq(s.magnetTurns, 5); s.play("-----"); eq(s.magnetTurns, 0) }
        Tests.feature("A magnet cannot overfill the bag") { val s = stage("***\n@m*\n***", cargo = 4).play("R"); eq(s.cargo, 6) }
        Tests.feature("A ghost walks through drones unhurt") { eq(stage("@g#..").play("RRR").shield, 3) }
        Tests.feature("A ghost walks through a beam unhurt") { eq(stage("@g..S").play("R---").stats.hits, 0) }
        Tests.feature("A ghost cannot graze") { eq(stage("@gS").play("R").stats.grazes, 0) }
        Tests.feature("Ghosting lasts four more turns") { val s = stage("@g").play("R"); eq(s.ghostTurns, 4); s.play("----"); eq(s.ghostTurns, 0) }
        Tests.feature("A double cell doubles the next drop") { val s = stage("@d0", cargo = 2).play("RR"); eq(s.score, 120) }
        Tests.feature("A double cell is spent by one drop") { val s = stage("@d0", cargo = 2).play("RR"); yes(!s.doubled) }
        Tests.feature("A double cell waits as long as it takes") { val s = stage("@d...", cargo = 2).play("R" + "-".repeat(20)); yes(s.doubled) }
        Tests.feature("Bait draws tracers away from you") {
            val s = stage("@b....#\n.......").play("R"); eq(s.bait, Vec(1, 0)); s.play("DRRR"); yes(s.drones[0].pos.y == 0, "tracer left the bait's row")
        }
        Tests.feature("Bait lasts six more turns, then is gone") { val s = stage("@b").play("R------"); eq(s.baitTurns, 0); eq(s.bait, null) }
        for (p in 0..1) Tests.feature("On a wild bit, a shard on $p matches from either side") { for (pre in listOf("", ".")) eq(stage("$pre@w${if (p == 0) "*" else "$"}").play("RR").charge, 1) }
        Tests.feature("On a wild bit, any pad is a parity drop") { for (p in 0..1) eq(stage("@w$p", cargo = 1).play("RR").stats.parityDrops, 1) }
        Tests.feature("On a wild bit, both gates are open") { for (g in "oi") eq(stage("@w$g.").play("RR").player, Vec(2, 0)) }
        Tests.feature("A wild bit lasts five more turns") { val s = stage("@w").play("R"); eq(s.wildTurns, 5); s.play("-----"); eq(s.wildTurns, 0) }
        Tests.feature("A power cell adds 3 charge") { eq(stage("@c", charge = 1).play("R").charge, 4) }
        Tests.feature("A power cell cannot overfill the bar") { eq(stage("@c", charge = 5).play("R").charge, 6) }
        Tests.feature("A cell appears every eighth turn if the last one is gone") { for (seed in 1L..20L) { val s = Shift(seed, Tier.ROOKIE); while (s.turn < 8 && s.phase == Phase.RUNNING) s.act(Action.WAIT); if (s.phase == Phase.RUNNING) eq(s.items.size, 1) } }
        Tests.feature("There is never more than one cell on the grid") { repeat(30) { seed -> wander(ShiftConfig(seed.toLong())) { _, s -> yes(s.items.size <= 1) } } }
    }

    Tests.area("TIL", "Tiles", "Shift.kt, Sector.kt", "RuleTests.kt") {
        for ((g, bit) in listOf('o' to 0, 'i' to 1)) {
            val inPhase = if (bit == 0) "@$g." else ".@$g."
            val outOfPhase = if (bit == 0) ".@$g." else "@$g."
            Tests.feature("The ${if (bit == 0) "zero" else "one"} gate opens for a courier on $bit") { val s = stage(inPhase); val at = s.player; eq(s.parity.bit, bit); eq(s.play("R").player, at + Dir.RIGHT) }
            Tests.feature("The ${if (bit == 0) "zero" else "one"} gate stays shut to a courier on ${1 - bit}") { val s = stage(outOfPhase); val at = s.player; eq(s.play("R").player, at); eq(s.stats.bumps, 1) }
            Tests.feature("Wait once and the ${if (bit == 0) "zero" else "one"} gate opens") { val s = stage(outOfPhase); val at = s.player; eq(s.play("-R").player, at + Dir.RIGHT) }
            Tests.feature("Bumping a shut ${if (bit == 0) "zero" else "one"} gate flips you onto its bit") { val s = stage(outOfPhase); val at = s.player; eq(s.play("RR").player, at + Dir.RIGHT) }
            Tests.guard("gate $bit offers no landing to a mistimed dash") { yes(!stage((if (bit == 0) "@.$g." else ".@.$g."), charge = 2).isLegal(Action.DASH_RIGHT)) }
        }
        Tests.feature("Walking out of a gate is never blocked") { for (a in listOf("@o.", ".@i.")) { val s = stage(a).play("R-"); val at = s.player; eq(s.play("R").player, at + Dir.RIGHT) } }
        for ((art, code, to, name) in listOf(
            listOf(".\n.\n^\n@", "U", Vec(0, 1), "up"), listOf("@\nv\n.\n.", "D", Vec(0, 2), "down"),
            listOf("..<@", "L", Vec(1, 0), "left"), listOf("@>..", "R", Vec(2, 0), "right")
        )) Tests.feature("A belt running $name carries you one extra cell") { val s = stage(art as String).play(code as String); eq(s.player, to as Vec); eq(s.stats.belts, 1) }
        Tests.feature("Belts carry you once, even onto another belt") { eq(stage("@>>..").play("R").player, Vec(2, 0)) }
        Tests.feature("Standing still on a belt does not move you again") { eq(stage("@>>..").play("R-").player, Vec(2, 0)) }
        Tests.feature("A belt pushing into a wall leaves you on the belt") { eq(stage("@>X").play("R").player, Vec(1, 0)) }
        Tests.feature("A belt will not push you into a shut gate") { eq(stage("@>o").play("R").player, Vec(1, 0)) }
        Tests.feature("A belt will carry you through a gate that is open for you") { eq(stage("@>i").play("R").player, Vec(2, 0)) }
        Tests.feature("A belt picks nothing up from the belt cell, only where you end") { eq(stage("@>*").play("R").cargo, 1) }
        Tests.feature("Stepping on a warp puts you out of the other one") { eq(stage("@&...&").play("R").player, Vec(5, 0)) }
        Tests.feature("Warps work both ways") { eq(stage("&...&@").play("L").player, Vec(0, 0)) }
        Tests.feature("Waiting on a warp does not send you back") { eq(stage("@&...&").play("R-").player, Vec(5, 0)) }
        Tests.feature("A belt can feed a warp") { val s = stage("@>&..&").play("R"); eq(s.player, Vec(5, 0)); eq(s.stats.warps, 1) }
        Tests.feature("A dash can land on a warp") { eq(stage("@.&..&", charge = 2).play("r").player, Vec(5, 0)) }
        Tests.feature("Static drains 1 charge when you step in") { eq(stage("@~", charge = 3).play("R").charge, 2) }
        Tests.feature("Static drains nothing from an empty bar") { val s = stage("@~").play("R"); eq(s.charge, 0); yes(!s.did(EventKind.STATIC)) }
        Tests.feature("Standing in static does not keep draining") { eq(stage("@~", charge = 3).play("R--").charge, 2) }
        Tests.feature("Dashing clean over static costs no extra charge") { eq(stage("@~.", charge = 3).play("r").charge, 1) }
        for (t in Tile.entries) {
            Tests.guard("${t.title} reads back from its glyph") { eq(Tile.ofGlyph(t.glyph), t) }
            Tests.feature("The field guide explains ${t.title.lowercase()}") { yes(t.blurb.endsWith(".") && t.blurb.length in 8..80) }
        }
    }
}
