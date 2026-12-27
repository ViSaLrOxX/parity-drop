package paritydrop

import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) = runTerminal(args)

fun runTerminal(args: Array<String>) {
    val home = Store.home(args.toList())
    val words = args.toMutableList()
    words.indexOf("--data").takeIf { it >= 0 }?.let { i -> repeat(2) { if (i < words.size) words.removeAt(i) } }
    val interactive = System.console() != null
    val terminal = Terminal(
        read = { readlnOrNull() },
        write = { print(it) },
        records = Records(File(home, "records.txt")),
        profile = Profile(File(home, "profile.txt")),
        colour = interactive && System.getenv("NO_COLOR") == null,
        clear = interactive,
    )
    val code = terminal.run(words)
    if (code != 0) exitProcess(code)
}
