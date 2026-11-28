package com.colorhurry.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.colorhurry.runtime.Capabilities
import com.colorhurry.runtime.GameController
import com.colorhurry.runtime.JvmTonePlayer
import com.colorhurry.runtime.SilentTonePlayer
import com.colorhurry.ui.GameScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import java.io.File
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * The board shell's entropy: the same LCG and seed as `crates/shell`, so a
 * script sees the same targets as in the Rust simulator (first target Orange).
 */
class BoardEntropy : Capabilities {
    private var state = 0xA5A5_1234.toInt()

    override suspend fun random(): Int {
        state = state * 1_103_515_245 + 12_345
        return (state ushr 16) and 0xFF
    }
}

private class Args(val lan: Boolean, val headless: Boolean, val script: String?)

private fun parseArgs(argv: Array<String>): Args {
    var lan = false
    var headless = false
    var script: String? = null
    val it = argv.iterator()
    while (it.hasNext()) {
        when (val arg = it.next()) {
            "--lan" -> lan = true
            "--headless" -> headless = true
            "--script" -> script = if (it.hasNext()) it.next() else fail("--script needs a file")
            "-h", "--help" -> {
                println(
                    """
                    usage: color-hurry-kmp-sim [--lan] [--script FILE] [--headless]

                    --lan        also exchange colors with simulators in the LAN (multicast)
                    --script F   press buttons and check the LEDs from file F (crates/sim format)
                    --headless   no window; needs --script, exit code = failed checks
                    """.trimIndent(),
                )
                exitProcess(0)
            }
            else -> fail("unknown argument $arg, see --help")
        }
    }
    if (headless && script == null) fail("--headless needs --script")
    return Args(lan, headless, script)
}

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(2)
}

/**
 * The KMP desktop simulator: the shared controller and Compose screen, the UDP
 * radio of the Rust simulator, and its script mode.
 */
fun main(argv: Array<String>) {
    val args = parseArgs(argv)
    val script = args.script?.let { path ->
        runCatching { parseScript(File(path).readText()) }.getOrElse { fail("$path: ${it.message}") }
    }
    var radio: UdpRadio? = null
    val game = GameController(
        tones = { if (args.headless) SilentTonePlayer else JvmTonePlayer() },
        radio = { UdpRadio(it, args.lan).also { r -> radio = r } },
        platformName = "Desktop",
        capabilities = BoardEntropy(),
        effectDispatcher = if (args.headless) Executors.newSingleThreadExecutor().asCoroutineDispatcher() else Dispatchers.Main,
    )
    val port = radio?.port

    val press = { button: Char -> if (button == 'a') game.skip() else game.activate() }
    if (args.headless) {
        game.boot()
        val outcome = runScript(script.orEmpty(), press) { game.view.value }
        println("${outcome.failures} failed check(s)")
        exitProcess(outcome.failures.coerceAtMost(255))
    }
    if (script != null) {
        thread(name = "script", isDaemon = true) {
            Thread.sleep(500)
            val outcome = runScript(script, press) { game.view.value }
            println("script done, ${outcome.failures} failed check(s)")
            if (outcome.quit) exitProcess(outcome.failures.coerceAtMost(255))
        }
    }
    application {
        Window(
            onCloseRequest = { game.close(); exitApplication() },
            title = "Color Hurry KMP Sim (Port $port)",
            state = rememberWindowState(size = DpSize(440.dp, 640.dp)),
        ) {
            GameScreen(game, subtitle = "KMP desktop simulator · UDP radio of crates/sim · A/← Skip · B/→/Return Apply · Esc Mode")
        }
    }
}
