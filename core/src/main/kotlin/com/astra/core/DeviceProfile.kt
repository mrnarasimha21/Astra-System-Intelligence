package com.astra.core

/** Evaluated offline. A profile describes the reported build, not proof of authenticity. */
data class DeviceProfile(
    val manufacturer: String, val model: String, val sdk: Int, val releaseBuild: Boolean,
    val ownerApp: Boolean, val display: String, val incremental: String
) {
    val realme7Pro = manufacturer.equals("realme", true) &&
        model.uppercase() in setOf("RMX2170", "RMX2170L1")
    val compatible = realme7Pro && sdk == 31 && releaseBuild
    val eligible = compatible && ownerApp
    val f25 = realme7Pro && ("F.25" in display.uppercase() || incremental == "Q.202212131525")
    val reason get() = when {
        !realme7Pro -> "Standalone diagnostics. System changes are limited to the Realme 7 Pro."
        sdk != 31 -> "System changes require Android 12 API 31 on this model."
        !releaseBuild -> "Only a stock release build can use the system controls."
        !ownerApp -> "System controls require the phone owner profile."
        else -> "Check Realme UI 3.0 in About device before authorizing shell access."
    }
    fun access(confirmed:Boolean, shell:Boolean, readable:Boolean): List<Capability> = listOf(
        Capability("Battery and RAM", "Standalone"),
        Capability("Thermal status", if(sdk >= 29) "API available" else "Needs Android 10"),
        Capability("Thermal headroom", if(sdk >= 30) "Check sensor" else "Needs Android 11"),
        Capability("Permission audit", "Visible apps"),
        Capability("Frame timing", "Astra only"),
        Capability("Process report", when {
            !eligible -> "Restricted"
            !confirmed -> "Confirm firmware"
            !shell -> "Needs Shizuku"
            else -> "On demand"
        }),
        Capability("Display profiles", when {
            !eligible -> "Restricted"
            !confirmed -> "Confirm firmware"
            !shell -> "Needs Shizuku"
            !readable -> "Check settings"
            else -> "Ready"
        })
    )
}
data class Capability(val name:String,val status:String)
