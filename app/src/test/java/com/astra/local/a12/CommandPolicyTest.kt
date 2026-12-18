package com.astra.local.a12
import org.junit.Assert.*
import org.junit.Test
class CommandPolicyTest {
    @Test fun knownCommands() {
        val p = "com.pubg.imobile"
        val commands = listOf(listOf("am","kill-all"), listOf("cmd","game","mode","performance",p), listOf("cmd","package","compile","-m","speed","-f",p), listOf("settings","get","global","animator_duration_scale"), listOf("device_config","put","game_overlay",p,"mode=2,downscaleFactor=0.85:mode=3,downscaleFactor=0.75"))
        assertTrue(commands.all(CommandPolicy::allowed))
        assertEquals(120L, CommandPolicy.timeout(commands[2])); assertEquals(10L, CommandPolicy.timeout(commands[0]))
    }
    @Test fun restrictedCommands() {
        assertFalse(CommandPolicy.allowed(listOf("sh","-c","echo x")))
        assertFalse(CommandPolicy.allowed(listOf("am","force-stop","moe.shizuku.privileged.api")))
        assertFalse(CommandPolicy.allowed(listOf("am","force-stop","com.android.systemui")))
        assertFalse(CommandPolicy.allowed(listOf("am","force-stop",CommandPolicy.SELF)))
        assertFalse(CommandPolicy.allowed(listOf("am","force-stop","com.realme.launcher")))
        assertFalse(CommandPolicy.allowed(listOf("am","force-stop","com.test.app;id")))
        assertFalse(CommandPolicy.allowed(listOf("settings","put","global","unknown_key","1")))
        assertFalse(CommandPolicy.allowed(listOf("cmd","game","mode","custom","com.test.app")))
    }
}
