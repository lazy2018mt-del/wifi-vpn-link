package com.example.wifivpnlink.root

import java.io.BufferedReader
import java.io.InputStreamReader

object RootHelper {

    fun exec(cmd: String, timeoutMs: Long = 5000): Pair<Int, String> {
        return try {
            val process = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()

            val outputHolder = StringBuilder()
            val readerThread = Thread {
                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        outputHolder.appendLine(line)
                        line = reader.readLine()
                    }
                }
            }
            readerThread.start()

            val finished = process.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                readerThread.join(500)
                return -1 to "TIMEOUT"
            }
            readerThread.join(1000)
            process.exitValue() to outputHolder.toString().trim()
        } catch (e: Exception) {
            -1 to (e.message ?: "ROOT_ERR")
        }
    }

    fun isVpnInterfaceUp(): Boolean {
        val (_, out) = exec("ip -o link show up | grep -E 'tun[0-9]+|wg[0-9]+' || true")
        return out.isNotBlank()
    }

    fun clickTileWithOutput(component: String): Pair<Boolean, String> {
        val normalized = component.trim()
        if (normalized.isBlank()) return false to "EMPTY_COMPONENT"
        val (code, out) = exec("cmd statusbar click-tile $normalized")
        val lower = out.lowercase()
        val ok = code == 0 && !lower.contains("error") && !lower.contains("exception") && !lower.contains("unknown")
        val detail = if (out.isBlank()) "exit=$code" else "exit=$code $out"
        return ok to detail
    }

    fun clickTile(component: String): Boolean = clickTileWithOutput(component).first
}
