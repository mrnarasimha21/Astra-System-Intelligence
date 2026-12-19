package com.astra.local.a12

import android.app.KeyguardManager
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import kotlinx.coroutines.flow.MutableStateFlow

internal fun Context.unlockedScreen():Boolean=runCatching {
    getSystemService(PowerManager::class.java)?.isInteractive==true &&
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked==false
}.getOrDefault(false)

internal enum class BadgeState { OFF, ARMED, VISIBLE, BLOCKED }

/** One noninteractive window. Android can block it over secure content. */
internal class SessionDisplay(private val ctx:Context, private val right:Boolean) {
    private val manager=ctx.getSystemService(WindowManager::class.java)
    private var view:TextView?=null
    private val density=ctx.resources.displayMetrics.density
    private val options=ctx.getSharedPreferences("record_options",0)
    private fun dp(v:Int)=(density*v).toInt()

    fun refresh(text:String) {
        if(astraPresence.state.value || !ctx.unlockedScreen()) { standby(); return }
        try {
            check(manager!=null && Settings.canDrawOverlays(ctx))
            val badge=view ?: TextView(ctx).apply {
                setPadding(dp(10),dp(6),dp(10),dp(6))
                setTextColor(0xff99ffe2.toInt())
                textSize=if(options.getBoolean("large",false)) 15f else 11f
                typeface=Typeface.create(Typeface.SANS_SERIF,Typeface.BOLD)
                importantForAccessibility=TextView.IMPORTANT_FOR_ACCESSIBILITY_NO
                background=GradientDrawable().apply {
                    cornerRadius=dp(14).toFloat()
                    setColor(0xff09151e.toInt())
                    setStroke(dp(1),0xff488d83.toInt())
                }
            }
            badge.text=text
            if(view==null) {
                val lp=WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT)
                lp.gravity=(if(options.getBoolean("bottom",false)) Gravity.BOTTOM else Gravity.TOP) or (if(right) Gravity.END else Gravity.START)
                lp.x=dp(10)
                lp.y=dp(12)
                lp.alpha=if(Build.VERSION.SDK_INT>=31) {
                    val limit=ctx.getSystemService(InputManager::class.java)?.maximumObscuringOpacityForTouch ?: 0.75f
                    minOf(.75f,limit)
                } else .75f
                if(options.getBoolean("dim",false)) lp.alpha*=.65f
                manager.addView(badge,lp)
                view=badge
            }
            state.value=BadgeState.VISIBLE
        } catch(_:Exception) {
            remove()
            state.value=BadgeState.BLOCKED
        }
    }
    fun standby() {
        remove()
        state.value=if(Settings.canDrawOverlays(ctx)) BadgeState.ARMED else BadgeState.BLOCKED
    }

    fun remove() {
        view?.let { runCatching { manager?.removeViewImmediate(it) } }
        view=null
        state.value=BadgeState.OFF
    }
    companion object {
        val state=MutableStateFlow(BadgeState.OFF)
    }
}

internal fun badgeText(point:GamePoint,cpu:Int?,age:Long):String {
    val gpu=point.gpu.clock
    val clock=if(gpu!=null && age<30000L) "${num(gpu.latest/1000.0,0)} MHz" else "—"
    val cpuText=cpu?.let { "$it MHz" } ?: "—"
    return "Astra   ${pct(point.level)}   ${temperature(point.temp)}\nCPU   $cpuText"+
        if(point.gpu.state==GpuState.OFF) "" else "\nGPU last   $clock"
}
