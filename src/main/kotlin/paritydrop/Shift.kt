package paritydrop

/** Everything needed to set up a shift. Two equal configs always produce the same shift. */
data class ShiftConfig(
    val seed: Long,
    val tier: Tier = Tier.AGENT,
    /** Null lets the seed choose from the tier's boards. */
    val sector: Sector? = null,
    val mutators: Set<Mutator> = emptySet(),
    val modules: Set<Module> = emptySet(),
    val turnLimit: Int = 40,
    /** Shields to start with, for gauntlet stages that carry damage over. Null starts full. */
    val shield: Int? = null,
    val scenario: Scenario? = null,
)

enum class EventKind {
    BUMP, FLIP, SHARD, MATCHED_SHARD, BAG_FULL, ITEM, DROP, PARITY_DROP, CHAIN_LOST, GRAZE, HIT, SPILL, PULSE, STUN,
    DASH, WARP, BELT, STATIC, WAVE_WARNING, WAVE, BEAM, CONTRACT, FINISHED, LOST,
}

/** Something that happened during the last turn. Front ends animate these; nothing in the rules reads them. */
data class Event(val kind: EventKind, val at: Vec, val amount: Int = 0, val note: String = "")

/**
 * The v3 game. One shift: collect shards, carry them to the drop pad, and arrive on the pad's bit.
 *
 * Deterministic by construction. The only randomness is two [Rng] streams derived from the seed, and the only
 * input is [act]. A config plus a list of actions therefore *is* the run, which is what replay codes, ghosts and
 * the verified leaderboard are built on.
 */
class Shift private constructor(val config: ShiftConfig, deal: Boolean) {
    constructor(config: ShiftConfig) : this(config, true)
    constructor(seed: Long = 7, tier: Tier = Tier.AGENT) : this(ShiftConfig(seed, tier))

    val rules: Rules = Rules.of(config.tier, config.mutators, config.modules, config.turnLimit)
    val sector: Sector = config.sector ?: config.tier.sectors[Rng(mix(config.seed, 3)).next(config.tier.sectors.size)]
    private val tiles: List<List<Tile>> =
        config.scenario?.tiles ?: sector.rows.map { row -> row.map { Tile.ofGlyph(it)!! } }
    val height: Int = tiles.size
    val width: Int = tiles[0].size

    var player: Vec = config.scenario?.start ?: Sector.START
        private set
    var turn = 0
        private set
    var phase = Phase.RUNNING
        private set
    var score = 0
        private set
    var cargo = config.scenario?.cargo ?: 0
        private set
    var chain = config.scenario?.chain ?: 0
        private set
    var shield = minOf(config.shield ?: config.scenario?.shield ?: rules.shieldCap, rules.shieldCap)
        private set
    var charge = maxOf(rules.startCharge, config.scenario?.charge ?: 0)
        private set
    var pad: Pad? = config.scenario?.pad
        private set
    var doubled = false
        private set
    var bait: Vec? = null
        private set
    var heading = Dir.WAIT
        private set
    var stats = Stats()
        private set
    var survivalBonus = 0
        private set

    private var frozen = Countdown()
    private var magnet = Countdown()
    private var ghost = Countdown()
    private var wild = Countdown()
    private var baited = Countdown()
    private var grace = Countdown()
    private var rng = Rng(mix(config.seed, 1))
    private var nextDroneId = 0
    private val shardList = mutableListOf<Shard>()
    private val itemList = mutableListOf<Pair<Vec, Powerup>>()
    private val droneList = mutableListOf<Drone>()
    private val incomingList = mutableListOf<Incoming>()
    private val trailList = mutableListOf(player)
    private val actionList = mutableListOf<Action>()
    private val eventList = mutableListOf<Event>()
    private val doneContracts = linkedSetOf<Contract>()
    private var hitThisTurn = false

    val shards: List<Shard> get() = shardList
    val items: List<Pair<Vec, Powerup>> get() = itemList
    val drones: List<Drone> get() = droneList
    val incoming: List<Incoming> get() = incomingList

    /** Where the courier stood at the end of every turn, starting with turn 0. */
    val trail: List<Vec> get() = trailList
    val actions: List<Action> get() = actionList
    val events: List<Event> get() = eventList
    val contracts: List<Contract> = if (config.scenario != null) emptyList() else dealContracts()
    val completed: Set<Contract> get() = doneContracts

    val frozenTurns get() = frozen.left
    val magnetTurns get() = magnet.left
    val ghostTurns get() = ghost.left
    val wildTurns get() = wild.left
    val baitTurns get() = baited.left
    val graceTurns get() = grace.left

    /** The courier's bit. See [Parity.at]: walking keeps it, anything else flips it. */
    val parity: Parity get() = Parity.at(player, turn)
    val loud: Boolean get() = cargo >= rules.loudAt
    val jammed: Boolean
        get() = !frozen.active && droneList.any { it.kind == DroneKind.JAMMER && it.active && it.pos.distanceTo(player) <= JAM_RANGE }
    val waveTurns: List<Int> = listOf(rules.turnLimit * 3 / 8, rules.turnLimit * 3 / 4)
    val rank: Rank get() = config.tier.rankOf(score)

    init {
        if (deal) if (config.scenario != null) stage(config.scenario) else deal()
    }

    private fun stage(s: Scenario) {
        shardList += s.shards
        itemList += s.items
        s.drones.forEach { (pos, kind) -> addDrone(kind, pos) }
    }

    private fun deal() {
        repeat(SHARDS_ON_GRID) { addShard() }
        placePad()
        val opening = config.tier.opening + List(rules.extraTracers) { DroneKind.TRACER }
        opening.forEach { addDrone(it, spawnCell()) }
    }

    private fun dealContracts(): List<Contract> {
        val r = Rng(mix(config.seed, 2))
        val pool = Contract.entries.filterTo(mutableListOf()) {
            when (it) {
                Contract.ITEMS_2, Contract.ITEMS_4 -> rules.items
                Contract.FULL_CHARGE -> rules.startCharge < rules.chargeCap
                else -> true
            }
        }
        return List(CONTRACTS_PER_SHIFT) { pool.removeAt(r.next(pool.size)) }
    }

    // ---- questions about the board ----

    fun inside(v: Vec) = v.x in 0 until width && v.y in 0 until height
    fun tile(v: Vec): Tile = if (inside(v)) tiles[v.y][v.x] else Tile.WALL

    /** Could the courier end next turn on [cell]? Gates answer for the bit the courier would arrive with. */
    fun enterable(cell: Vec): Boolean {
        val t = tile(cell)
        if (t == Tile.WALL) return false
        val gate = t.gate ?: return true
        return wild.active || gate == Parity.at(cell, turn + 1)
    }

    private fun droneCanEnter(cell: Vec) = tile(cell).let { it != Tile.WALL && it.gate == null }

    /** Waiting and walking always work. Dashing and pulsing need charge, and a dash needs somewhere to land. */
    fun isLegal(action: Action): Boolean = phase == Phase.RUNNING && when (action.kind) {
        ActionKind.WALK, ActionKind.WAIT -> true
        ActionKind.PULSE -> charge >= rules.pulseCost
        ActionKind.DASH -> {
            val over = player + action.dir
            charge >= rules.dashCost && tile(over) != Tile.WALL && enterable(over + action.dir)
        }
    }

    fun legalActions(): List<Action> = Action.entries.filter { isLegal(it) }

    fun visible(cell: Vec): Boolean = rules.sight == null || cell.distanceTo(player) <= rules.sight

    /** The cells a sentry's shot covers, out to the nearest wall each way. */
    fun beamOf(drone: Drone): Set<Vec> {
        val cells = linkedSetOf<Vec>()
        for (d in STEPS) {
            var c = drone.pos + d
            while (tile(c) != Tile.WALL) {
                cells += c
                c += d
            }
        }
        return cells
    }

    /** Every cell something could hurt you on next turn. Never misses one; may include a few that stay safe. */
    fun dangerCells(): Set<Vec> {
        val out = linkedSetOf<Vec>()
        val couldBeLoud = cargo + (if (magnet.active) 8 else 2) >= rules.loudAt
        for (d in droneList.filter { it.active }) {
            out += d.pos
            if (frozen.active) continue
            if (d.armed) out += beamOf(d)
            when (d.kind) {
                DroneKind.SENTRY -> Unit
                DroneKind.ECHO -> out += trailList[minOf(d.cursor + 1, trailList.lastIndex)]
                DroneKind.PATROL -> out += patrolStep(d).first
                else -> if (d.kind == DroneKind.MIRROR || due(d, turn + 1, couldBeLoud)) {
                    STEPS.map { s -> d.pos + s }.filterTo(out) { c -> droneCanEnter(c) }
                }
            }
        }
        return out
    }

    private fun matches(p: Parity) = !jammed && (wild.active || p == parity)

    /** Would a drop right now count as a parity drop? */
    val padMatched: Boolean get() = pad?.let { matches(it.parity) } ?: false

    /** What [n] shards would bank for, given whether the drop is matched. */
    fun dropValue(n: Int, matched: Boolean): Int {
        val base = rules.shardValue * n * (n + 1) / 2
        val multiplier = if (matched) minOf(chain + 1, rules.chainCap) + 1 else 1
        return pay(base * multiplier * if (doubled) 2 else 1)
    }

    private fun pay(points: Int) = points * rules.payout / 100

    // ---- taking a turn ----

    /** v2.1-style entry point: walk, or wait with [Dir.WAIT]. */
    fun move(dir: Dir): Boolean = act(Action.walk(dir))

    /** Plays one turn. Returns false, changing nothing, if the action is not legal. */
    fun act(action: Action): Boolean {
        if (!isLegal(action)) return false
        eventList.clear()
        hitThisTurn = false
        actionList += action
        val from = player
        val before = parity

        val crossed = moveCourier(action)
        turn += 1
        if (parity != before) {
            stats.flips += 1
            emit(EventKind.FLIP, player, parity.bit)
        }
        crossed?.let { collectShardAt(it) }
        collectShardAt(player)
        collectItem()
        if (magnet.active) ring(player).forEach { collectShardAt(it) }
        restock()
        drop(action)

        touchDrones()
        if (phase == Phase.RUNNING) {
            if (!frozen.active) moveDrones(from)
            touchDrones()
        }
        if (phase == Phase.RUNNING) {
            graze()
            spawnArrivals()
        }
        tickTimers()
        trailList += player
        if (loud) stats.loudTurns += 1
        stats.peakCharge = maxOf(stats.peakCharge, charge)
        checkContracts(final = false)
        if (phase == Phase.RUNNING && turn >= rules.turnLimit) finish()
        return true
    }

    /** Moves the courier and returns the cell a dash passed over, if any. */
    private fun moveCourier(action: Action): Vec? {
        when (action.kind) {
            ActionKind.WAIT -> stats.waits += 1
            ActionKind.PULSE -> pulse()
            ActionKind.DASH -> {
                charge -= rules.dashCost
                stats.dashes += 1
                heading = action.dir
                val over = player + action.dir
                emit(EventKind.DASH, player)
                land(over + action.dir)
                return over
            }

            ActionKind.WALK -> {
                val target = player + action.dir
                if (enterable(target)) {
                    heading = action.dir
                    land(target)
                } else {
                    stats.bumps += 1
                    emit(EventKind.BUMP, player)
                }
            }
        }
        return null
    }

    /** Puts the courier on [cell], then applies at most one belt followed by at most one warp. */
    private fun land(cell: Vec) {
        arrive(cell)
        tile(player).belt?.let { dir ->
            val next = player + dir
            if (enterable(next)) {
                stats.belts += 1
                emit(EventKind.BELT, player)
                arrive(next)
            }
        }
        if (tile(player) == Tile.WARP) {
            val exit = warps.firstOrNull { it != player } ?: return
            stats.warps += 1
            emit(EventKind.WARP, player)
            player = exit
        }
    }

    private fun arrive(cell: Vec) {
        player = cell
        val t = tile(cell)
        if (t.gate != null) stats.gates += 1
        if (t == Tile.STATIC) {
            stats.statics += 1
            if (charge > 0) {
                charge -= 1
                emit(EventKind.STATIC, cell)
            }
        }
    }

    private val warps: List<Vec> by lazy { cells { it == Tile.WARP } }

    private fun pulse() {
        charge -= rules.pulseCost
        stats.pulses += 1
        emit(EventKind.PULSE, player, rules.pulseRadius)
        for (d in droneList) if (d.active && d.pos.distanceTo(player) <= rules.pulseRadius) {
            d.stun = STUN_TURNS
            stats.stuns += 1
            emit(EventKind.STUN, d.pos)
        }
    }

    private fun collectShardAt(cell: Vec) {
        val i = shardList.indexOfFirst { it.pos == cell }
        if (i < 0) return
        if (cargo >= rules.cargoCap) {
            if (cell == player) emit(EventKind.BAG_FULL, cell)
            return
        }
        val shard = shardList.removeAt(i)
        cargo += 1
        stats.shards += 1
        if (matches(shard.parity)) {
            stats.matched += 1
            addCharge(1)
            emit(EventKind.MATCHED_SHARD, cell, cargo)
        } else {
            emit(EventKind.SHARD, cell, cargo)
        }
    }

    private fun collectItem() {
        val i = itemList.indexOfFirst { it.first == player }
        if (i < 0) return
        val kind = itemList.removeAt(i).second
        stats.items += 1
        stats.itemKinds = stats.itemKinds or (1 shl kind.ordinal)
        emit(EventKind.ITEM, player, note = kind.title)
        when (kind) {
            Powerup.SHIELD -> shield = minOf(rules.shieldCap, shield + 1)
            Powerup.FREEZE -> frozen.start(3)
            Powerup.MAGNET -> magnet.start(5)
            Powerup.GHOST -> ghost.start(4)
            Powerup.DOUBLE -> doubled = true
            Powerup.WILD -> wild.start(5)
            Powerup.CELL -> addCharge(3)
            Powerup.BAIT -> {
                bait = player
                baited.start(6)
            }
        }
    }

    private fun addCharge(n: Int) {
        charge = minOf(rules.chargeCap, charge + n)
        stats.peakCharge = maxOf(stats.peakCharge, charge)
    }

    private fun drop(action: Action) {
        val here = pad ?: return
        if (here.pos != player || cargo == 0) return
        val matched = matches(here.parity)
        val value = dropValue(cargo, matched)
        stats.drops += 1
        if (stats.firstDropTurn == 0) stats.firstDropTurn = turn
        if (turn > rules.turnLimit - 5) stats.lateDrops += 1
        if (action.kind == ActionKind.DASH) stats.dashDrops += 1
        if (cargo == rules.cargoCap) stats.fullDrops += 1
        stats.bestDrop = maxOf(stats.bestDrop, value)
        if (matched) {
            chain = minOf(chain + 1, rules.chainCap)
            stats.parityDrops += 1
            stats.bestChain = maxOf(stats.bestChain, chain)
            emit(EventKind.PARITY_DROP, player, value, "x${chain + 1}")
        } else {
            emit(EventKind.DROP, player, value)
            if (!rules.chainLock) breakChain()
        }
        score += value
        cargo = 0
        doubled = false
        if (stocked) placePad()
    }

    private fun breakChain() {
        if (chain > 0) emit(EventKind.CHAIN_LOST, player, chain)
        chain = 0
    }

    // ---- drones ----

    private fun target() = bait ?: player

    private fun due(d: Drone, onTurn: Int, loudNow: Boolean = loud) = when (d.kind) {
        DroneKind.TRACER -> loudNow || onTurn % 2 == 0
        DroneKind.INTERCEPTOR -> onTurn % 2 == 0
        DroneKind.HOUND -> onTurn % 3 != 0
        DroneKind.JAMMER -> onTurn % 3 == 0
        else -> true
    }

    private fun moveDrones(from: Vec) {
        for (d in droneList) {
            if (!d.active) continue
            d.age += 1
            if (!due(d, turn)) continue
            when (d.kind) {
                DroneKind.TRACER, DroneKind.JAMMER -> step(d, greedy(d, target()))
                DroneKind.INTERCEPTOR -> step(d, greedy(d, ahead()))
                DroneKind.HOUND -> step(d, shortest(d, target()))
                DroneKind.PATROL -> {
                    val (cell, dir) = patrolStep(d)
                    d.heading = dir
                    if (!taken(cell, d)) d.pos = cell
                }

                DroneKind.MIRROR -> if (player != from) step(d, d.pos + heading.opposite())
                DroneKind.ECHO -> {
                    d.cursor = minOf(d.cursor + 1, trailList.lastIndex)
                    d.pos = trailList[d.cursor]
                }

                DroneKind.SENTRY -> if (d.age % Drone.SENTRY_PERIOD == 0) {
                    emit(EventKind.BEAM, d.pos, d.id)
                    if (player in beamOf(d)) hit(null)
                }
            }
            if (phase != Phase.RUNNING) return
        }
    }

    private fun taken(cell: Vec, by: Drone) =
        droneList.any { it !== by && it.kind != DroneKind.ECHO && it.pos == cell }

    private fun step(d: Drone, to: Vec) {
        if (to != d.pos && droneCanEnter(to) && !taken(to, d)) d.pos = to
    }

    /** v2.1's pursuit: close the longer axis first. New: slide along the other axis when a wall is in the way. */
    private fun greedy(d: Drone, goal: Vec): Vec {
        val dx = goal.x.compareTo(d.pos.x)
        val dy = goal.y.compareTo(d.pos.y)
        val across = Vec(d.pos.x + dx, d.pos.y)
        val along = Vec(d.pos.x, d.pos.y + dy)
        val acrossFirst = kotlin.math.abs(goal.x - d.pos.x) >= kotlin.math.abs(goal.y - d.pos.y)
        val order = if (acrossFirst) listOf(across, along) else listOf(along, across)
        return order.firstOrNull { it != d.pos && droneCanEnter(it) && !taken(it, d) } ?: d.pos
    }

    private fun ahead(): Vec {
        var cell = target()
        if (bait == null) repeat(3) { if (tile(cell + heading) != Tile.WALL) cell += heading }
        return if (cell.distanceTo(player) > 0 && droneList.none { it.kind == DroneKind.INTERCEPTOR && it.pos == cell }) cell else target()
    }

    /** First step of a shortest path, by breadth-first search in fixed direction order. */
    private fun shortest(d: Drone, goal: Vec): Vec {
        val cameFrom = HashMap<Vec, Vec>()
        val queue = ArrayDeque(listOf(d.pos))
        cameFrom[d.pos] = d.pos
        while (queue.isNotEmpty()) {
            val c = queue.removeFirst()
            if (c == goal) break
            for (s in STEPS) {
                val n = c + s
                if (n !in cameFrom && (droneCanEnter(n) || n == goal && inside(n))) {
                    cameFrom[n] = c
                    queue += n
                }
            }
        }
        var c = goal
        while (true) {
            val p = cameFrom[c] ?: return d.pos
            if (p == d.pos) return c
            c = p
        }
    }

    private fun patrolStep(d: Drone): Pair<Vec, Dir> {
        val on = d.pos + d.heading
        if (droneCanEnter(on)) return on to d.heading
        val back = d.pos + d.heading.opposite()
        return (if (droneCanEnter(back)) back else d.pos) to d.heading.opposite()
    }

    private fun touchDrones() {
        val d = droneList.firstOrNull { it.active && it.pos == player } ?: return
        hit(d)
    }

    private fun hit(by: Drone?) {
        if (hitThisTurn || ghost.active || grace.active) return
        hitThisTurn = true
        shield -= 1
        stats.hits += 1
        emit(EventKind.HIT, player, shield)
        grace.start(GRACE_TURNS)
        by?.stun = STUN_TURNS
        breakChain()
        if (rules.spill && cargo > 0) spill()
        if (shield <= 0) {
            phase = Phase.LOST
            emit(EventKind.LOST, player, score)
        }
    }

    /** A hit shakes half the cargo loose. It lands around you if there is room, and you can pick it back up. */
    private fun spill() {
        val lost = (cargo + 1) / 2
        cargo -= lost
        stats.spilled += lost
        emit(EventKind.SPILL, player, lost)
        ring(player).filter { isFree(it) }.take(lost).forEach { shardList += Shard(it, Parity.at(it, 0)) }
    }

    /** Ending a turn right next to an awake drone, unhurt, earns charge. Each drone pays once, then again after you
     * have put more than [GRAZE_REARM] cells between you. */
    private fun graze() {
        val shielded = hitThisTurn || ghost.active || grace.active
        for (d in droneList) {
            val near = d.active && d.pos.distanceTo(player) == 1
            if (near && d.grazeArmed && !shielded) {
                d.grazeArmed = false
                stats.grazes += 1
                addCharge(1)
                score += pay(rules.grazePoints)
                emit(EventKind.GRAZE, d.pos, pay(rules.grazePoints))
            } else if (d.pos.distanceTo(player) > GRAZE_REARM) {
                d.grazeArmed = true
            }
        }
    }

    // ---- arrivals ----

    private val stocked get() = config.scenario == null || config.scenario.restock

    private fun restock() {
        if (stocked) while (shardList.size < SHARDS_ON_GRID) if (!addShard()) return
    }

    private fun addShard(): Boolean {
        shardList += Shard(pick(freeCells()) ?: return false, Parity.of(rng.next(2)))
        return true
    }

    private fun placePad() {
        val old = pad?.pos
        val free = freeCells().filter { it != old }
        pad = null
        val cell = pick(free.filter { it.distanceTo(player) >= 3 }.ifEmpty { free }) ?: return
        pad = Pad(cell, Parity.of(rng.next(2)))
    }

    private fun spawnArrivals() {
        if (config.scenario != null) return
        val wave = waveTurns.indexOf(turn + WARNING_TURNS)
        if (wave >= 0) for (kind in config.tier.waves[wave]) {
            val cell = if (kind == DroneKind.ECHO) trailList[maxOf(0, trailList.size - Drone.ECHO_DELAY + WARNING_TURNS)] else spawnCell()
            incomingList += Incoming(cell, kind, turn + WARNING_TURNS)
            emit(EventKind.WAVE_WARNING, cell, WARNING_TURNS, kind.title)
        }
        for (i in incomingList.filter { it.onTurn == turn }) {
            incomingList -= i
            val blocked = i.kind != DroneKind.ECHO && (i.pos.distanceTo(player) <= 2 || droneList.any { it.pos == i.pos })
            val cell = if (blocked) spawnCell() else i.pos
            addDrone(i.kind, cell)
            emit(EventKind.WAVE, cell, note = i.kind.title)
        }
        if (rules.items && turn % rules.itemEvery == 0 && itemList.isEmpty()) {
            pick(freeCells())?.let { itemList += it to Powerup.entries[rng.next(Powerup.entries.size)] }
        }
    }

    private fun addDrone(kind: DroneKind, cell: Vec) {
        val d = Drone(nextDroneId++, kind, cell)
        when (kind) {
            DroneKind.ECHO -> {
                d.cursor = maxOf(0, trailList.lastIndex - Drone.ECHO_DELAY + 1)
                d.pos = trailList[d.cursor]
                d.stun = if (trailList.size < Drone.ECHO_DELAY) Drone.ECHO_DELAY else 1
            }

            DroneKind.PATROL -> {
                val across = STEPS.map { s -> generateSequence(cell) { it + s }.drop(1).takeWhile { droneCanEnter(it) }.count() }
                d.heading = STEPS[across.indices.maxByOrNull { across[it] }!!]
            }

            else -> Unit
        }
        droneList += d
    }

    private fun cells(which: (Tile) -> Boolean): List<Vec> =
        (0 until height).flatMap { y -> (0 until width).map { x -> Vec(x, y) } }.filter { which(tile(it)) }

    private fun isFree(v: Vec) = tile(v) == Tile.FLOOR && v != player && v != pad?.pos &&
            shardList.none { it.pos == v } && itemList.none { it.first == v } &&
            droneList.none { it.pos == v } && incomingList.none { it.pos == v }

    private fun freeCells() = cells { it == Tile.FLOOR }.filter { isFree(it) }

    private fun spawnCell(): Vec {
        val free = freeCells()
        return pick(free.filter { it.distanceTo(player) > 3 }.ifEmpty { free }) ?: Vec(0, 0)
    }

    private fun pick(from: List<Vec>): Vec? = if (from.isEmpty()) null else from[rng.next(from.size)]

    private fun ring(c: Vec): List<Vec> =
        listOf(Vec(0, -1), Vec(0, 1), Vec(-1, 0), Vec(1, 0), Vec(-1, -1), Vec(1, -1), Vec(-1, 1), Vec(1, 1))
            .map { Vec(c.x + it.x, c.y + it.y) }

    // ---- bookkeeping ----

    private fun tickTimers() {
        listOf(frozen, magnet, ghost, wild, baited, grace).forEach { it.tick() }
        if (!baited.active) bait = null
        // A drone stunned this turn keeps its full count: it sleeps through the next STUN_TURNS turns.
        val justStunned = eventList.filter { it.kind == EventKind.STUN }.map { it.at }.toSet()
        for (d in droneList) {
            val fresh = d.stun == STUN_TURNS && (d.pos in justStunned || hitThisTurn && d.pos == player)
            if (d.stun > 0 && !fresh) d.stun -= 1
        }
    }

    private fun checkContracts(final: Boolean) {
        for (c in contracts) {
            if (c in doneContracts || c.atEnd != final || c.progress(this) < c.goal) continue
            doneContracts += c
            score += pay(c.reward)
            emit(EventKind.CONTRACT, player, pay(c.reward), c.title)
        }
    }

    private fun finish() {
        phase = Phase.WON
        checkContracts(final = true)
        survivalBonus = pay(shield * SHIELD_BONUS)
        score += survivalBonus
        emit(EventKind.FINISHED, player, survivalBonus)
    }

    private fun emit(kind: EventKind, at: Vec, amount: Int = 0, note: String = "") {
        eventList += Event(kind, at, amount, note)
    }

    /**
     * An independent copy. With [blind] set, the copy's future spawns are scrambled, so a planner that looks
     * ahead cannot peek at what the seed is about to deal.
     */
    fun copy(blind: Boolean = false): Shift {
        val o = this
        return Shift(config, false).apply {
            player = o.player; turn = o.turn; phase = o.phase; score = o.score; cargo = o.cargo; chain = o.chain
            shield = o.shield; charge = o.charge; pad = o.pad; doubled = o.doubled; bait = o.bait; heading = o.heading
            stats = o.stats.copy(); survivalBonus = o.survivalBonus
            frozen = o.frozen.copy(); magnet = o.magnet.copy(); ghost = o.ghost.copy(); wild = o.wild.copy()
            baited = o.baited.copy(); grace = o.grace.copy()
            rng = if (blind) Rng(mix(turn.toLong(), 99)) else o.rng.copy()
            nextDroneId = o.nextDroneId; hitThisTurn = o.hitThisTurn
            shardList += o.shardList; itemList += o.itemList; o.droneList.mapTo(droneList) { it.copy() }
            incomingList += o.incomingList; trailList.clear(); trailList += o.trailList; actionList += o.actionList
            eventList += o.eventList; doneContracts += o.doneContracts
        }
    }

    // ---- text form ----

    fun glyphAt(v: Vec): Char = when {
        v == player -> '@'
        !visible(v) -> ' '
        droneList.any { it.pos == v } -> droneList.first { it.pos == v }.let { if (it.active) it.kind.glyph else 'z' }
        incomingList.any { it.pos == v } -> '!'
        itemList.any { it.first == v } -> itemList.first { it.first == v }.second.glyph
        pad?.pos == v -> '0' + pad!!.parity.bit
        shardList.any { it.pos == v } -> if (shardList.first { it.pos == v }.parity == Parity.ZERO) '*' else '$'
        bait == v -> 'B'
        else -> tile(v).glyph
    }

    fun grid(): Array<CharArray> = Array(height) { y -> CharArray(width) { x -> glyphAt(Vec(x, y)) } }

    /** A complete plain-text frame. Two runs are the same run exactly when all their frames are equal. */
    fun render(): String {
        val sb = StringBuilder()
        sb.append("PARITY DROP  turn $turn/${rules.turnLimit}  bit ${parity.bit}${if (jammed) " JAMMED" else ""}  score $score")
        sb.append("  cargo $cargo/${rules.cargoCap}${if (loud) " LOUD" else ""}  chain x${chain + 1}  shield $shield  charge $charge/${rules.chargeCap}")
        val fx = listOf(
            "FROZEN" to frozenTurns, "MAGNET" to magnetTurns, "GHOST" to ghostTurns,
            "WILD" to wildTurns, "BAIT" to baitTurns, "SAFE" to graceTurns
        ).filter { it.second > 0 }.joinToString("") { "  ${it.first} ${it.second}" }
        sb.append(fx).append(if (doubled) "  DOUBLE" else "").append('\n')
        for (row in grid()) sb.append(row.concatToString()).append('\n')
        when (phase) {
            Phase.WON -> sb.append("SHIFT OVER. Final score: $score  rank $rank\n")
            Phase.LOST -> sb.append("SIGNAL LOST. Final score: $score  rank $rank\n")
            Phase.RUNNING -> Unit
        }
        return sb.toString()
    }

    companion object {
        const val SHARDS_ON_GRID = 8
        const val CONTRACTS_PER_SHIFT = 3
        const val WARNING_TURNS = 2
        const val STUN_TURNS = 3
        const val GRACE_TURNS = 2
        const val JAM_RANGE = 2
        const val GRAZE_REARM = 3
        const val SHIELD_BONUS = 25

        /** Derives an unrelated stream from one seed (SplitMix64 finaliser), so streams never disturb each other. */
        fun mix(seed: Long, stream: Int): Long {
            var z = seed + stream * -7046029254386353131L
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            return z xor (z ushr 31)
        }
    }
}
