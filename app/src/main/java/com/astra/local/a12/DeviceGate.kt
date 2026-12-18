package com.astra.local.a12

import android.os.Build
import android.os.Process

object DeviceGate {
    val compatible: Boolean get() = Build.VERSION.SDK_INT == 31 &&
        Build.TYPE == "user" && Build.TAGS.orEmpty().contains("release-keys") &&
        Build.MANUFACTURER.equals("realme", true) &&
        Build.MODEL.uppercase() in setOf("RMX2170", "RMX2170L1")
    val canConnect get() = compatible && Process.myUid() in 10000..99999
    val f25 get() = Build.DISPLAY.contains("F.25", ignoreCase = true) ||
        Build.VERSION.INCREMENTAL == "Q.202212131525"
}
