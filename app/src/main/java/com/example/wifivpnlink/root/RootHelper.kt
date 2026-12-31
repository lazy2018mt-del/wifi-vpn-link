package com.example.wifivpnlink.root

import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.InputStreamReader

object RootHelper {

    fun exec(cmd: String, timeoutMs: Long = 5000): Pair<Int, String> {
        return try {
            val process = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val out = StringBuilder()
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                while (reader.ready()) {
                    val line = reader.readLine() ?: break
                    out.appendLine(line)
                }
                if (!process.isAlive) break
                Thread.sleep(50)
            }
            if (process.isAlive) {
                process.destroyForcibly()
                return -1 to "TIMEOUT"
            }
            val code = process.waitFor()
            code to out.toString().trim()
        } catch (e: Exception) {
            -1 to (e.message ?: "ROOT_ERR")
        }
    }

    fun isVpnInterfaceUp(): Boolean {
        val (_, out) = exec("ip -o link show | grep -E 'tun[0-9]+|wg[0-9]+' || true")
        return out.isNotBlank()
    }

    fun clickTile(component: String): Boolean {
        if (component.isBlank()) return false
        val (code, _) = exec("cmd statusbar click-tile ${component.trim()}")
        return code == 0
    }
}
