package paritydrop

import java.io.File

/** Lifetime totals, kept between sessions. */
data class Career(
    var shifts: Int = 0,
    var wins: Int = 0,
    var shards: Int = 0,
    var drops: Int = 0,
    var parityDrops: Int = 0,
    var grazes: Int = 0,
    var contracts: Int = 0,
    var gauntlets: Int = 0,
    var gauntletWins: Int = 0,
    var dailies: Int = 0,
    var itemKinds: Int = 0,
    var sectors: Int = 0,
    var tiersWon: Int = 0,
    var lessons: Int = 0,
    var botsBeaten: Int = 0,
)

enum class Achievement(val title: String, val blurb: String, val earned: (Shift?, Career) -> Boolean) {
    FIRST_SHIFT("Clocked in", "Finish a shift.", { _, c -> c.shifts >= 1 }),
    SURVIVOR("Signal held", "Survive a shift.", { _, c -> c.wins >= 1 }),
    REGULAR("Regular", "Finish 10 shifts.", { _, c -> c.shifts >= 10 }),
    VETERAN_HAND("Old hand", "Finish 50 shifts.", { _, c -> c.shifts >= 50 }),
    TEN_WINS("Reliable", "Survive 10 shifts.", { _, c -> c.wins >= 10 }),
    FIRST_DROP("Delivered", "Make a drop.", { _, c -> c.drops >= 1 }),
    FIRST_PARITY("In phase", "Land a parity drop.", { _, c -> c.parityDrops >= 1 }),
    PARITY_25("Even odds", "Land 25 parity drops.", { _, c -> c.parityDrops >= 25 }),
    PARITY_100("Error free", "Land 100 parity drops.", { _, c -> c.parityDrops >= 100 }),
    SHARDS_100("Data mule", "Collect 100 shards.", { _, c -> c.shards >= 100 }),
    SHARDS_500("Data centre", "Collect 500 shards.", { _, c -> c.shards >= 500 }),
    CHAIN_2("Linked", "Chain 2 parity drops.", { s, _ -> s != null && s.stats.bestChain >= 2 }),
    CHAIN_4("Unbroken", "Chain 4 parity drops.", { s, _ -> s != null && s.stats.bestChain >= 4 }),
    FULL_BAG("Heavy lifting", "Drop a full load.", { s, _ -> s != null && s.stats.fullDrops >= 1 }),
    BIG_500("Big packet", "Bank 500 in one drop.", { s, _ -> s != null && s.stats.bestDrop >= 500 }),
    BIG_1000("Jumbo frame", "Bank 1,000 in one drop.", { s, _ -> s != null && s.stats.bestDrop >= 1000 }),
    SCORE_1000("Four figures", "Score 1,000 in a shift.", { s, _ -> s != null && s.score >= 1000 }),
    SCORE_2500("Overtime", "Score 2,500 in a shift.", { s, _ -> s != null && s.score >= 2500 }),
    SCORE_4000("Off the chart", "Score 4,000 in a shift.", { s, _ -> s != null && s.score >= 4000 }),
    UNTOUCHED("Clean run", "Survive a shift without a hit.", { s, _ -> s.survived() && s!!.stats.hits == 0 }),
    LAST_SHIELD("By a thread", "Survive with one shield after taking two hits.", { s, _ -> s.survived() && s!!.shield == 1 && s.stats.hits >= 2 }),
    GRAZER("Close call", "Graze 8 drones in a shift.", { s, _ -> s != null && s.stats.grazes >= 8 }),
    GRAZE_100("Daredevil", "Graze 100 drones.", { _, c -> c.grazes >= 100 }),
    DASHER("Quick feet", "Dash 6 times in a shift.", { s, _ -> s != null && s.stats.dashes >= 6 }),
    CROWD("Crowd control", "Stun 5 drones in a shift.", { s, _ -> s != null && s.stats.stuns >= 5 }),
    PACIFIST("Light touch", "Survive without a dash or a pulse.", { s, _ -> s.survived() && s!!.stats.dashes + s.stats.pulses == 0 }),
    BUZZER("On the buzzer", "Make a drop on the last turn.", { s, _ -> s.survived() && s!!.trail.size > 1 && s.events.any { it.kind == EventKind.DROP || it.kind == EventKind.PARITY_DROP } }),
    NO_FLIP("One track mind", "Survive without flipping your bit more than 3 times.", { s, _ -> s.survived() && s!!.stats.flips <= 3 }),
    ALL_CONTRACTS("Paid in full", "Complete all three contracts in a shift.", { s, _ -> s != null && s.contracts.isNotEmpty() && s.completed.size == s.contracts.size }),
    CONTRACTS_25("Contractor", "Complete 25 contracts.", { _, c -> c.contracts >= 25 }),
    COLLECTOR("Full kit", "Use every kind of cell.", { _, c -> c.itemKinds == (1 shl Powerup.entries.size) - 1 }),
    TOURIST("Knows the building", "Play every board.", { _, c -> c.sectors == (1 shl Sector.entries.size) - 1 }),
    WIN_AGENT("Agent", "Survive an Agent shift.", { _, c -> c.tiersWon and 2 != 0 }),
    WIN_VETERAN("Veteran", "Survive a Veteran shift.", { _, c -> c.tiersWon and 4 != 0 }),
    WIN_ELITE("Elite", "Survive an Elite shift.", { _, c -> c.tiersWon and 8 != 0 }),
    RANK_S("S rank", "Earn an S on any tier.", { s, _ -> s != null && s.phase != Phase.RUNNING && s.rank == Rank.S }),
    DAILY("Daily commute", "Finish a daily shift.", { _, c -> c.dailies >= 1 }),
    GAUNTLET("Ran the gauntlet", "Survive all five gauntlet shifts.", { _, c -> c.gauntletWins >= 1 }),
    BEAT_BOT("Beat the house", "Outscore the house bot on the same shift.", { _, c -> c.botsBeaten >= 1 }),
    STUDENT("Trained", "Finish every lesson.", { _, c -> c.lessons == (1 shl Lesson.entries.size) - 1 });
}

private fun Shift?.survived() = this != null && phase == Phase.WON

enum class Palette(val title: String) { NIGHT("Night grid"), CLOUD("Cloud day"), CONTRAST("High contrast"), DEUTAN("Red-green safe"), AMBER("Amber terminal") }

data class Settings(
    var palette: Palette = Palette.NIGHT,
    var motion: Boolean = true,
    var threats: Boolean = true,
    var ghost: Boolean = true,
    var initials: String = "AAA",
)

/** Career totals, achievements and settings, saved as `key=value` lines. Unknown or damaged lines are ignored. */
class Profile(private val file: File? = null) {
    val career = Career()
    val achievements = linkedSetOf<Achievement>()
    val settings = Settings()

    /** Counts a finished shift and returns any achievements it earned. Unfinished shifts count for nothing. */
    fun record(s: Shift, daily: Boolean = false, beatBot: Boolean = false): List<Achievement> {
        if (s.phase == Phase.RUNNING || s.config.scenario != null) return emptyList()
        with(career) {
            shifts += 1
            if (s.phase == Phase.WON) {
                wins += 1
                tiersWon = tiersWon or (1 shl s.config.tier.ordinal)
            }
            shards += s.stats.shards
            drops += s.stats.drops
            parityDrops += s.stats.parityDrops
            grazes += s.stats.grazes
            contracts += s.completed.size
            itemKinds = itemKinds or s.stats.itemKinds
            sectors = sectors or (1 shl s.sector.ordinal)
            if (daily) dailies += 1
            if (beatBot) botsBeaten += 1
        }
        return award(s)
    }

    fun recordGauntlet(g: Gauntlet): List<Achievement> {
        if (!g.over) return emptyList()
        career.gauntlets += 1
        if (g.won) career.gauntletWins += 1
        return award(null)
    }

    fun recordLesson(l: Lesson): List<Achievement> {
        career.lessons = career.lessons or (1 shl l.ordinal)
        return award(null)
    }

    private fun award(s: Shift?): List<Achievement> {
        val new = Achievement.entries.filter { it !in achievements && it.earned(s, career) }
        achievements += new
        save()
        return new
    }

    fun save(): Boolean = Store.write(file, lines().joinToString("\n", postfix = "\n"))

    private val counters = with(career) {
        linkedMapOf(
            "shifts" to ::shifts, "wins" to ::wins, "shards" to ::shards, "drops" to ::drops,
            "parityDrops" to ::parityDrops, "grazes" to ::grazes, "contracts" to ::contracts,
            "gauntlets" to ::gauntlets, "gauntletWins" to ::gauntletWins, "dailies" to ::dailies,
            "itemKinds" to ::itemKinds, "sectors" to ::sectors, "tiersWon" to ::tiersWon,
            "lessons" to ::lessons, "botsBeaten" to ::botsBeaten,
        )
    }

    // Must come after [counters]: reading the file fills them in.
    init {
        file?.takeIf { it.isFile }?.let { f -> runCatching { f.readLines() }.getOrDefault(emptyList()).forEach(::read) }
    }

    fun lines(): List<String> = counters.map { (k, v) -> "$k=${v.get()}" } + listOf(
        "palette=${settings.palette}", "motion=${settings.motion}", "threats=${settings.threats}",
        "ghost=${settings.ghost}", "initials=${settings.initials}",
        "achievements=${achievements.joinToString(",")}",
    )

    private fun read(line: String) {
        val (k, v) = line.split('=', limit = 2).takeIf { it.size == 2 } ?: return
        when (k) {
            "palette" -> Palette.entries.firstOrNull { it.name == v }?.let { settings.palette = it }
            "motion" -> v.toBooleanStrictOrNull()?.let { settings.motion = it }
            "threats" -> v.toBooleanStrictOrNull()?.let { settings.threats = it }
            "ghost" -> v.toBooleanStrictOrNull()?.let { settings.ghost = it }
            "initials" -> settings.initials = Records.cleanInitials(v)
            "achievements" -> v.split(',').forEach { n -> Achievement.entries.firstOrNull { it.name == n }?.let { achievements += it } }
            else -> v.toIntOrNull()?.takeIf { it >= 0 }?.let { counters[k]?.set(it) }
        }
    }
}
