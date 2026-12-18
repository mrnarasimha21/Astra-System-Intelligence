package com.astra.local.a12

enum class ReadStatus(val text:String) {
    VALUE("Readable"), ZERO("Reported zero"), DENIED("Access denied"), MISSING("File missing"),
    INVALID("Invalid reading"), OFFLINE("Shell unavailable"), FAILED("Read failed")
}
data class SensorResult(val path:String,val number:Long?,val status:ReadStatus) {
    val gpu get() = !path.contains("/power_supply/")
    val label get() = when(path) {
        CommandPolicy.gpuReads[0][1] -> "KGSL devfreq"
        CommandPolicy.gpuReads[1][1] -> "KGSL gpuclk"
        CommandPolicy.gpuReads[2][1] -> "Devfreq class"
        CommandPolicy.clockTable[1] -> "Devfreq active row"
        CommandPolicy.currentReads[0][1] -> "Battery sensor"
        else -> "BMS sensor"
    }
    val text get() = when {
        number == null -> status.text
        gpu && number == 0L -> "0 Hz reported"
        gpu -> "${num(number / 1_000_000.0,1)} MHz"
        else -> "${number.toInt().signed()} µA"
    }
    companion object {
        fun parse(args:List<String>,r:ShellResult):SensorResult {
            val gpu = args in CommandPolicy.gpuReads
            require(gpu || args in CommandPolicy.currentReads)
            val n = r.stdout.trim().toLongOrNull()
            val status = when {
                r.output.contains("permission denied",true) || r.output.contains("operation not permitted",true) ||
                    r.output.contains("SecurityException",true) -> ReadStatus.DENIED
                r.code == 125 || r.code == 126 -> ReadStatus.OFFLINE
                r.output.contains("no such file",true) -> ReadStatus.MISSING
                !r.ok -> ReadStatus.FAILED
                n == null -> ReadStatus.INVALID
                n == 0L -> ReadStatus.ZERO
                gpu && n !in 1_000_000L..2_000_000_000L -> ReadStatus.INVALID
                !gpu && n !in -20_000_000L..20_000_000L -> ReadStatus.INVALID
                else -> ReadStatus.VALUE
            }
            return SensorResult(args[1],n?.takeIf { status == ReadStatus.VALUE || status == ReadStatus.ZERO },status)
        }
    }
}

data class SensorReport(val results:List<SensorResult>,val at:Long = System.currentTimeMillis(),val busy:Double?=null,val busyState:String="Unchecked") {
    private val clocks get() = results.filter { it.gpu }
    val best get() = clocks.firstOrNull { it.status==ReadStatus.VALUE }
    val gpuText get() = best?.text ?: when {
        clocks.any { it.status==ReadStatus.ZERO } -> "0 Hz reported"
        clocks.any { it.status==ReadStatus.OFFLINE } -> "Disconnected"
        clocks.any { it.status==ReadStatus.DENIED } -> "Access denied"
        clocks.isNotEmpty() && clocks.all { it.status==ReadStatus.MISSING } -> "No clock file"
        else -> "No valid reading"
    }
    val note get() = when {
        best != null -> "GPU snapshot via ${best?.label} at ${whenLocal(at)}. Refresh to read again."
        clocks.any { it.status==ReadStatus.ZERO } -> "A clock file returned zero. The GPU may be idle. Try a fresh snapshot."
        clocks.any { it.status==ReadStatus.OFFLINE } -> "Reconnect Shizuku before taking a new snapshot."
        clocks.any { it.status==ReadStatus.DENIED } -> "Android denied a GPU read and no other source gave a clock. Astra cannot unlock restricted sensors."
        else -> "The driver did not expose a usable clock at the checked paths."
    }
}

fun sensorReport(current:CurrentReading?,source:String?,charging:String?,report:SensorReport?):String = buildString {
    appendLine("Astra 2.0.0-alpha03 · sensor check")
    appendLine("Power = ${source ?: "unknown"} · ${charging ?: "unknown"}")
    if(current!=null) {
        appendLine("Now (µA) = ${current.nowUa ?: "N/A"} · same for ${current.unchangedSeconds} s")
        appendLine("Average (µA) = ${current.averageUa ?: "N/A"}")
        appendLine("Charge (µAh) = ${current.counterUah ?: "N/A"} · window ${current.windowSeconds} s")
        appendLine("Counter change (µAh) = ${current.deltaUah ?: "N/A"}")
        appendLine("${current.kind.label} = ${current.display()}")
        appendLine(current.detail)
    }
    if(report==null) append("No Shizuku snapshot") else {
        appendLine("Shell snapshot · ${whenLocal(report.at)}")
        appendLine("KGSL busy sample = ${report.busyState}")
        report.results.forEach { appendLine("${it.path} = ${it.text}") }
    }
}
