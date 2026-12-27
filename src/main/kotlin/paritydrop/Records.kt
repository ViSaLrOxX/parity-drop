package paritydrop

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate

/** One line on a leaderboard. There is no way to enter a score: it comes from replaying [code]. */
data class Record(val initials: String, val code: String, val date: String, val score: Int, val won: Boolean)

/**
 * The booth leaderboard. A record is stored as initials, date and replay code, and the score is worked out by
 * running the replay when the file is loaded. Editing the file can remove a record but cannot invent one.
 */
class Records(private val file: File? = null) {
    private val boards = linkedMapOf<String, MutableList<Record>>()

    /** Lines in the file that did not replay. Kept only so a booth host can be told. */
    var rejected = 0
        private set

    init {
        file?.takeIf { it.isFile }?.let { f ->
            for (line in runCatching { f.readLines() }.getOrDefault(emptyList())) {
                if (line.isBlank() || line.startsWith("#")) continue
                val p = line.split('\t')
                if (p.size != 4 || verify(p[3]) == null || !insert(p[0], cleanInitials(p[1]), p[3], p[2])) rejected += 1
            }
        }
    }

    fun board(key: String): List<Record> = boards[key].orEmpty()
    fun best(key: String): Record? = board(key).firstOrNull()
    val keys: Set<String> get() = boards.keys

    fun qualifies(key: String, score: Int): Boolean =
        score > 0 && (board(key).size < SIZE || score > board(key).last().score)

    /** Adds a run and saves. Returns its place (0 is first) or null if it did not replay, was unfinished, or did not place. */
    fun add(key: String, initials: String, code: String, date: String): Int? {
        if (!insert(key, cleanInitials(initials), code, date)) return null
        save()
        return board(key).indexOfFirst { it.code == code }.takeIf { it >= 0 }
    }

    private fun insert(key: String, initials: String, code: String, date: String): Boolean {
        if (!belongs(key, code)) return false
        val (score, won) = verify(code) ?: return false
        val list = boards.getOrPut(key) { mutableListOf() }
        if (list.any { it.code == code }) return false
        if (!qualifies(key, score)) return false
        // Ties go below the score that was there first.
        val at = list.indexOfFirst { it.score < score }.let { if (it < 0) list.size else it }
        list.add(at, Record(initials, code, date, score, won))
        while (list.size > SIZE) list.removeAt(list.lastIndex)
        return true
    }

    fun clear() {
        boards.clear()
        save()
    }

    private fun save() {
        val out = StringBuilder("# PARITY DROP records. Board, initials, date, replay. Scores are recomputed on load.\n")
        for ((key, list) in boards) for (r in list) out.append("$key\t${r.initials}\t${r.date}\t${r.code}\n")
        Store.write(file, out.toString())
    }

    companion object {
        const val SIZE = 10

        /** Replays a finished run of any kind and returns its score and whether it was survived. */
        fun verify(code: String): Pair<Int, Boolean>? {
            Codec.decode(code)?.let { r ->
                val s = r.run() ?: return null
                return if (s.phase == Phase.RUNNING) null else s.score to (s.phase == Phase.WON)
            }
            ClassicCode.replay(code)?.let { g -> return if (g.phase == Phase.RUNNING) null else g.score to (g.phase == Phase.WON) }
            return Gauntlet.replay(code)?.takeIf { it.over }?.let { it.total to it.won }
        }

        /** Is this run the kind the board is for? Stops a Rookie run being pasted onto the Elite board. */
        fun belongs(key: String, code: String): Boolean {
            if (key == GAUNTLET) return code.startsWith("PDG.")
            if (key == CLASSIC) return code.startsWith("PDC.")
            val c = Codec.decode(code)?.config ?: return false
            if (key.startsWith("daily-")) {
                val date = runCatching { LocalDate.parse(key.removePrefix("daily-")) }.getOrNull() ?: return false
                return c == Daily.config(date)
            }
            return key == tierKey(c.tier) && c == ShiftConfig(c.seed, c.tier, c.sector)
        }

        /** Three letters or digits, the way arcade cabinets like it. */
        fun cleanInitials(s: String) = s.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(3).padEnd(3, 'A')

        fun tierKey(t: Tier) = "tier-${t.name.lowercase()}"
        fun dailyKey(date: String) = "daily-$date"
        const val GAUNTLET = "gauntlet"
        const val CLASSIC = "classic"
    }
}

/** Small-file saving that cannot leave a half-written file behind. */
object Store {
    fun write(file: File?, text: String): Boolean {
        if (file == null) return false
        return try {
            file.absoluteFile.parentFile?.mkdirs()
            val tmp = File(file.absoluteFile.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (_: IOException) {
            false
        }
    }

    /** `~/.parity-drop`, or wherever `--data` points. */
    fun home(args: List<String> = emptyList()): File {
        val i = args.indexOf("--data")
        return args.getOrNull(i + 1)?.takeIf { i >= 0 }?.let(::File) ?: File(System.getProperty("user.home"), ".parity-drop")
    }
}
