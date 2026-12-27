package paritydrop

/** Four difficulty tiers. Everything that differs between them is in this table. */
enum class Tier(
    val title: String,
    val blurb: String,
    val payout: Int,
    val opening: List<DroneKind>,
    val waves: List<List<DroneKind>>,
    val sectors: List<Sector>,
    /** Final scores that earn D-to-S, as C, B, A, S floors. */
    val floors: List<Int>,
) {
    ROOKIE(
        "Rookie", "Two tracers on an easy board. Learn the drop.", 100,
        listOf(DroneKind.TRACER, DroneKind.TRACER),
        listOf(listOf(DroneKind.PATROL), listOf(DroneKind.TRACER)),
        listOf(Sector.OPEN_GRID, Sector.CROSSROADS, Sector.STATIC_SHORE),
        listOf(150, 400, 800, 1400),
    ),
    AGENT(
        "Agent", "The standard shift. Walls, warps and a hound.", 125,
        listOf(DroneKind.TRACER, DroneKind.TRACER, DroneKind.PATROL),
        listOf(listOf(DroneKind.INTERCEPTOR), listOf(DroneKind.HOUND)),
        listOf(Sector.CROSSROADS, Sector.RACKS, Sector.TWIN_WARP, Sector.GATEHOUSE, Sector.THE_SPINE),
        listOf(200, 500, 1000, 1700),
    ),
    VETERAN(
        "Veteran", "Sentries, mirrors and belts.", 160,
        listOf(DroneKind.TRACER, DroneKind.TRACER, DroneKind.INTERCEPTOR, DroneKind.SENTRY),
        listOf(listOf(DroneKind.MIRROR), listOf(DroneKind.HOUND, DroneKind.PATROL)),
        listOf(Sector.GATEHOUSE, Sector.BELT_LINE, Sector.LOOPHOLE, Sector.CROSSFIRE, Sector.FOUNDRY),
        listOf(250, 600, 1200, 2200),
    ),
    ELITE(
        "Elite", "All eight drones. Double pay.", 200,
        listOf(DroneKind.TRACER, DroneKind.HOUND, DroneKind.SENTRY, DroneKind.MIRROR),
        listOf(listOf(DroneKind.ECHO, DroneKind.INTERCEPTOR), listOf(DroneKind.JAMMER, DroneKind.PATROL)),
        listOf(Sector.CROSSFIRE, Sector.FOUNDRY, Sector.BLACKSITE, Sector.LOOPHOLE),
        listOf(300, 700, 1500, 2700),
    );

    fun rankOf(score: Int): Rank = Rank.entries[floors.count { score >= it }]

    companion object {
        fun parse(s: String): Tier? = entries.firstOrNull { it.name.equals(s, true) || it.name.take(1).equals(s, true) }
    }
}

enum class Rank { D, C, B, A, S }

/** Twists for the daily shift and for anyone who wants a harder argument. Each changes [Rules] and nothing else. */
enum class Mutator(val title: String, val blurb: String, val payoutDelta: Int) {
    RUSH("Rush hour", "30 turns instead of 40.", 25),
    SWARM("Swarm", "One extra tracer from the start.", 25),
    GLASS("Glass courier", "One shield. That is all.", 50),
    FOG("Fog", "You see three cells in any direction.", 25),
    DRY("Dry grid", "No cells spawn.", 15),
    LOUD("Loud cargo", "Cargo gets loud at 3 shards.", 25),
    NARROW("Small bag", "Cargo holds 4.", 20),
    SURPLUS("Surplus", "Start with a full charge bar.", -10),
}

/** Upgrades drafted between gauntlet shifts. */
enum class Module(val title: String, val blurb: String) {
    SPARE_CELL("Spare cell", "Shield cap +1, and it arrives charged."),
    HOT_START("Hot start", "Begin each shift with 2 charge."),
    DEEP_POCKETS("Deep pockets", "Cargo holds 2 more."),
    LIGHT_FEET("Light feet", "Dash costs 1 less."),
    LOW_NOISE("Low noise", "Pulse costs 1 less."),
    QUIET_SOLES("Quiet soles", "Cargo gets loud 2 shards later."),
    LONG_PULSE("Long pulse", "Pulse reaches 1 cell further."),
    CLOSE_SHAVE("Close shave", "Grazes pay 15 more."),
    HEAVY_SHARDS("Heavy shards", "Shards are worth 2 more each."),
    CHAIN_LOCK("Chain lock", "A mismatched drop no longer breaks your chain."),
    SCAVENGER("Scavenger", "Cells spawn every 5 turns, not 8."),
    ZIP_BAG("Zip bag", "Getting hit no longer spills cargo."),
}

/** The numbers one shift runs on, worked out once from its tier, mutators and modules. */
data class Rules(
    val turnLimit: Int = 40,
    val shieldCap: Int = 3,
    val cargoCap: Int = 6,
    val loudAt: Int = 5,
    val chargeCap: Int = 6,
    val startCharge: Int = 0,
    val dashCost: Int = 2,
    val pulseCost: Int = 3,
    val pulseRadius: Int = 2,
    val grazePoints: Int = 5,
    val shardValue: Int = 10,
    val chainCap: Int = 4,
    val chainLock: Boolean = false,
    val itemEvery: Int = 8,
    val items: Boolean = true,
    val spill: Boolean = true,
    val sight: Int? = null,
    val extraTracers: Int = 0,
    val payout: Int = 100,
) {
    companion object {
        fun of(tier: Tier, mutators: Set<Mutator> = emptySet(), modules: Set<Module> = emptySet(), turnLimit: Int = 40): Rules {
            fun m(x: Mutator) = x in mutators
            fun u(x: Module) = x in modules
            val cargo = (if (m(Mutator.NARROW)) 4 else 6) + if (u(Module.DEEP_POCKETS)) 2 else 0
            return Rules(
                turnLimit = if (m(Mutator.RUSH)) minOf(turnLimit, 30) else turnLimit,
                shieldCap = (if (m(Mutator.GLASS)) 1 else 3) + if (u(Module.SPARE_CELL)) 1 else 0,
                cargoCap = cargo,
                loudAt = (if (m(Mutator.LOUD)) 3 else 5) + if (u(Module.QUIET_SOLES)) 2 else 0,
                startCharge = if (m(Mutator.SURPLUS)) 6 else if (u(Module.HOT_START)) 2 else 0,
                dashCost = if (u(Module.LIGHT_FEET)) 1 else 2,
                pulseCost = if (u(Module.LOW_NOISE)) 2 else 3,
                pulseRadius = if (u(Module.LONG_PULSE)) 3 else 2,
                grazePoints = if (u(Module.CLOSE_SHAVE)) 20 else 5,
                shardValue = if (u(Module.HEAVY_SHARDS)) 12 else 10,
                chainLock = u(Module.CHAIN_LOCK),
                itemEvery = if (u(Module.SCAVENGER)) 5 else 8,
                items = !m(Mutator.DRY),
                spill = !u(Module.ZIP_BAG),
                sight = if (m(Mutator.FOG)) 3 else null,
                extraTracers = if (m(Mutator.SWARM)) 1 else 0,
                payout = tier.payout + mutators.sumOf { it.payoutDelta },
            )
        }
    }
}

/** Counters for one shift. Contracts and achievements read these; the rules never do. */
data class Stats(
    var shards: Int = 0,
    var matched: Int = 0,
    var drops: Int = 0,
    var parityDrops: Int = 0,
    var bestDrop: Int = 0,
    var bestChain: Int = 0,
    var fullDrops: Int = 0,
    var firstDropTurn: Int = 0,
    var lateDrops: Int = 0,
    var dashDrops: Int = 0,
    var grazes: Int = 0,
    var hits: Int = 0,
    var dashes: Int = 0,
    var pulses: Int = 0,
    var stuns: Int = 0,
    var waits: Int = 0,
    var bumps: Int = 0,
    var flips: Int = 0,
    var items: Int = 0,
    var warps: Int = 0,
    var belts: Int = 0,
    var gates: Int = 0,
    var statics: Int = 0,
    var loudTurns: Int = 0,
    var peakCharge: Int = 0,
    var spilled: Int = 0,
    var itemKinds: Int = 0,
)

/** Side jobs. Three are dealt each shift and pay the moment they are done. */
enum class Contract(
    val title: String,
    val reward: Int,
    val goal: Int,
    /** True if it can only be judged when the shift is survived. */
    val atEnd: Boolean = false,
    val progress: (Shift) -> Int,
) {
    SHARDS_8("Collect 8 shards", 60, 8, progress = { it.stats.shards }),
    SHARDS_14("Collect 14 shards", 120, 14, progress = { it.stats.shards }),
    MATCH_4("Collect 4 matched shards", 60, 4, progress = { it.stats.matched }),
    MATCH_8("Collect 8 matched shards", 120, 8, progress = { it.stats.matched }),
    DROPS_3("Make 3 drops", 60, 3, progress = { it.stats.drops }),
    DROPS_5("Make 5 drops", 120, 5, progress = { it.stats.drops }),
    PARITY_2("Land 2 parity drops", 80, 2, progress = { it.stats.parityDrops }),
    PARITY_4("Land 4 parity drops", 160, 4, progress = { it.stats.parityDrops }),
    CHAIN_3("Chain 3 parity drops", 140, 3, progress = { it.stats.bestChain }),
    FULL_LOAD("Drop a full load", 100, 1, progress = { it.stats.fullDrops }),
    BIG_DROP("Bank 300 in one drop", 120, 300, progress = { it.stats.bestDrop }),
    GRAZE_3("Graze 3 drones", 60, 3, progress = { it.stats.grazes }),
    GRAZE_6("Graze 6 drones", 120, 6, progress = { it.stats.grazes }),
    DASH_3("Dash 3 times", 60, 3, progress = { it.stats.dashes }),
    PULSE_2("Pulse twice", 70, 2, progress = { it.stats.pulses }),
    STUN_3("Stun 3 drones", 80, 3, progress = { it.stats.stuns }),
    ITEMS_2("Collect 2 cells", 60, 2, progress = { it.stats.items }),
    ITEMS_4("Collect 4 cells", 120, 4, progress = { it.stats.items }),
    FULL_CHARGE("Fill the charge bar", 70, 6, progress = { it.stats.peakCharge }),
    EARLY_DROP("Drop by turn 10", 60, 1, progress = { if (it.stats.firstDropTurn in 1..10) 1 else 0 }),
    LATE_DROP("Drop in the last 5 turns", 80, 1, progress = { it.stats.lateDrops }),
    DASH_DROP("Dash onto the pad", 90, 1, progress = { it.stats.dashDrops }),
    UNTOUCHED("Finish without a hit", 150, 1, atEnd = true, progress = { if (it.stats.hits == 0) 1 else 0 }),
    CLEAN_LINES("Finish without a bump", 60, 1, atEnd = true, progress = { if (it.stats.bumps == 0) 1 else 0 });
}
