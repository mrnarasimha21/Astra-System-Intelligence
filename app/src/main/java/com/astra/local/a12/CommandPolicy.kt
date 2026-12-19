package com.astra.local.a12

object CommandPolicy {
    const val SELF = "com.astra.local.a12"
    const val BLUR = "disable_window_blurs"
    const val TIMEOUT = "screen_off_timeout"
    val scales = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
    val keys = scales + BLUR
    val optionalApps = setOf("com.realmestore.app", "com.realmecomm.app")
    val blocked = setOf("android", "com.android.systemui", "moe.shizuku.privileged.api", SELF,
        "com.localperf.a12", "com.android.settings", "com.android.phone", "com.android.providers.telephony",
        "com.google.android.gms", "com.google.android.gsf", "com.android.shell", "com.android.permissioncontroller",
        "com.google.android.permissioncontroller", "com.termux", "com.termux.api")
    private val essential = setOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger",
        "com.truecaller", "com.azure.authenticator", "com.digibites.accubattery", "com.cloudflare.onedotonedotonedotone",
        "com.sbi.lotusintouch", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp", "money.super.payments",
        "com.mobikwik_new", "app.olauncher", "in.gov.uidai.pehchaan", "com.digilocker.android")
    private val reserved = listOf("com.android.", "com.google.android.", "com.oppo.", "com.coloros.", "com.realme.",
        "com.heytap.", "com.mediatek.", "com.qualcomm.", "com.qti.", "com.oplus.")
    private val identifier = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    fun pkg(p: String) = p.length <= 255 && p.matches(identifier) && p !in blocked
    fun forcePkg(p: String) = pkg(p) && p !in essential && p !in optionalApps &&
        reserved.none { p.startsWith(it) } && !Regex("bank|wallet|authenticat|launcher|keyboard|vpn|alarm|dialer|messenger|safepay|password|security|\\.upi|parental|familylink", RegexOption.IGNORE_CASE).containsMatchIn(p)
    fun value(ns: String, key: String, v: String): Boolean = when (ns) {
        "global" -> if (key == BLUR) v in listOf("0","1") else key in scales &&
            v.toFloatOrNull()?.let { it.isFinite() && it >= 0f && it <= 100f } == true && v.length <= 24
        "system" -> key == TIMEOUT && v.toIntOrNull() != null
        "game_overlay" -> pkg(key) && v.isNotEmpty() && v.length <= 8192 && v.none { it.isISOControl() } && v != "null"
        else -> false
    }
    val gpuRead = listOf("cat","/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq")
    val gpuReads = listOf(
        gpuRead,
        listOf("cat","/sys/class/kgsl/kgsl-3d0/gpuclk"),
        listOf("cat","/sys/class/devfreq/kgsl-3d0/cur_freq")
    )
    val currentReads = listOf(
        listOf("cat","/sys/class/power_supply/battery/current_now"),
        listOf("cat","/sys/class/power_supply/bms/current_now")
    )
    val clockTable=listOf("cat","/sys/class/kgsl/kgsl-3d0/devfreq/trans_stat")
    val gpuBusy=listOf("cat","/sys/class/kgsl/kgsl-3d0/gpubusy")
    // Fixed diagnostics only. Perfetto config is built into the shell service.
    val frequencyTrace=listOf("perfetto","--txt","-c","-","-o","-")
    val statRead=listOf("cat","/proc/stat")
    val processRead=listOf("top","-b","-n","2","-d","1","-m","100","-s","3","-o","PID,USER,%CPU,RES,NAME")
    val processStates=listOf("dumpsys","activity","oom")
    val powerRead=listOf("dumpsys","batterystats","--charged","-c")
    val diagnosticReads=listOf(frequencyTrace,statRead,processRead,processStates,powerRead)
    val cpuRead = listOf("dumpsys","cpuinfo")
    val historyReads=listOf("CAMERA","RECORD_AUDIO","FINE_LOCATION","COARSE_LOCATION").map { listOf("dumpsys","appops","--op",it,"--include-discrete","25") }
    val auditOps = listOf("CAMERA","RECORD_AUDIO","FINE_LOCATION","COARSE_LOCATION")
    fun auditArgs(packageId:String,op:String) = listOf("cmd","appops","get","--user","0",packageId,op)
    fun auditTarget(p:String) = p.length <= 255 && p.matches(identifier)
    fun allowed(a: List<String>): Boolean = when {
        a.size==7 && a==auditArgs(a[5],a[6]) && auditTarget(a[5]) && a[6] in auditOps -> true
        a in historyReads || a in diagnosticReads -> true
        a==clockTable || a==gpuBusy || a in gpuReads || a in currentReads || a == cpuRead || a == listOf("am","kill-all") -> true
        a.size == 3 && a.take(2) == listOf("am","force-stop") -> forcePkg(a[2])
        a.size == 4 && a.take(3) == listOf("cmd","power","set-fixed-performance-mode-enabled") -> a[3] in setOf("true","false")
        a.size == 5 && a.take(3) == listOf("cmd","game","mode") -> a[3] in setOf("performance","standard","battery") && pkg(a[4])
        a.size == 7 && a.take(4) == listOf("cmd","package","compile","-m") ->
            a[4] in setOf("speed","speed-profile") && a[5] == "-f" && pkg(a[6])
        a.size == 5 && a.first() == "pm" -> a[1] in setOf("disable-user","default-state","enable") &&
            a[2] == "--user" && a[3] == "0" && a[4] in optionalApps
        a.size in 4..5 -> {
            val target = when (a[0]) {
                "settings" -> (a[2] == "global" && a[3] in keys) || (a[2] == "system" && a[3] == TIMEOUT)
                "device_config" -> a[2] == "game_overlay" && pkg(a[3])
                else -> false
            }
            target && if (a.size == 4) a[1] in setOf("get","delete") else a[1] == "put" && value(a[2],a[3],a[4])
        }
        else -> false
    }
    fun timeout(a: List<String>) = if (a.take(3) == listOf("cmd","package","compile")) 120L else 10L
    private fun quote(s: String) = if (s.matches(Regex("[A-Za-z0-9_./=,:+-]+"))) s else "'" + s.replace("'", "'\\''") + "'"
    fun shell(a: List<String>) = a.joinToString(" ") { quote(it) }
    fun adb(a: List<String>) = "adb shell " + if (a.all { quote(it) == it }) shell(a) else quote(shell(a))
}
