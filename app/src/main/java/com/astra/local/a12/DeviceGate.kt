package com.astra.local.a12

import android.os.Build
import android.os.Process
import com.astra.core.DeviceProfile

object DeviceGate {
    val profile = DeviceProfile(Build.MANUFACTURER,Build.MODEL,Build.VERSION.SDK_INT,
        Build.TYPE == "user" && Build.TAGS.orEmpty().contains("release-keys"),
        Process.myUid() in 10000..99999,Build.DISPLAY,Build.VERSION.INCREMENTAL)
    val compatible get() = profile.compatible
    val canConnect get() = profile.eligible
    val f25 get() = profile.f25
}
