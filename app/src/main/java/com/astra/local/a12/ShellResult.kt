package com.astra.local.a12

import org.json.JSONObject

data class ShellResult(val code: Int, val stdout: String, val stderr: String, val ms: Long) {
    val output get() = listOf(stderr,stdout).filter { it.isNotBlank() }.joinToString("\n").trim()
    val ok get() = code == 0 && stderr.isBlank() && !problem.containsMatchIn(stdout)
    fun json() = JSONObject().put("code",code).put("stdout",stdout).put("stderr",stderr).put("ms",ms).toString()
    fun checked(): ShellResult {
        check(ok) { "Exit $code · ${output.take(240).ifBlank { "no response" }}" }
        return this
    }
    companion object {
        private val problem = Regex("""(?im)^\s*(?:error\b|failure\b|exception\b|securityexception\b|unknown command|not supported|unsupported|failed\b|cannot\b|can't\b|no game mode|game mode\b.*not (available|supported)|package .*not of game type|permission denied|java\..*exception|\[stream collection incomplete\]|\[output truncated\])""")
        fun parse(s: String): ShellResult {
            val j=JSONObject(s)
            return ShellResult(j.getInt("code"), j.getString("stdout"), j.getString("stderr"), j.getLong("ms"))
        }
    }
}
