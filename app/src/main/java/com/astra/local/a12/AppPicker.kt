package com.astra.local.a12

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.app.admin.DevicePolicyManager
import android.view.inputmethod.InputMethodManager

data class InstalledApp(val label: String, val pkg: String, val canStop: Boolean, val isGame: Boolean, val preloaded: Boolean)
class AppPicker(private val context: Context) {
    private val pm = context.packageManager
    fun state(p: String): String? = runCatching {
        require(p in CommandPolicy.optionalApps)
        pm.getApplicationInfo(p, PackageManager.MATCH_DISABLED_COMPONENTS)
        when(pm.getApplicationEnabledSetting(p)) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> "default-state"
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> "enable"
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER -> "disable-user"
            else -> null
        }
    }.getOrNull()
    fun list(): List<InstalledApp> {
        val protected = runCatching {
            val homes = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0)
                .map { it.activityInfo.packageName }
            val keyboards = context.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList.orEmpty().map { it.packageName }
            val admins = context.getSystemService(DevicePolicyManager::class.java)?.activeAdmins.orEmpty().map { it.packageName }
            val ime = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
            (homes + keyboards + admins + listOfNotNull(ime)).toSet()
        }.getOrNull()
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
            .distinctBy { it.activityInfo.packageName }.mapNotNull { r ->
                val a = r.activityInfo.applicationInfo
                val p = a.packageName
                val system = a.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                if(!CommandPolicy.pkg(p)) null else InstalledApp(
                    a.loadLabel(pm).toString().take(90), p,
                    protected != null && p !in protected && !system && CommandPolicy.forcePkg(p),
                    a.category == ApplicationInfo.CATEGORY_GAME || p in setOf("com.krafton.bgmilite","com.pubg.imobile"),
                    system
                )
            }.sortedWith(compareByDescending<InstalledApp> { it.isGame }.thenBy { it.label.lowercase() })
    }
}
