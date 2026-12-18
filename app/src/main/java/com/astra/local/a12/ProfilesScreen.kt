package com.astra.local.a12

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private fun Choice.summary(): String {
    val text = when(blur) { "1" -> "off"; "0" -> "allowed"; else -> "original" }
    val sleep = when {
        profile==Profile.BATTERY -> "up to 30 seconds"
        timeout==null -> "original"
        else -> "$timeout seconds"
    }
    return "Animation scales $scale×\nWindow blurs $text\nScreen timeout $sleep"
}

@Composable fun ProfilesScreen(d:Desk) = Page {
    val vm=d.vm
    val h=vm.hardware.live()
    val saved=vm.saved.live()
    val savedSettings=saved.keys.intersect(PerfCommands.settings.toSet())
    val last=vm.last.live()
    val ready=d.ready()
    val checked=vm.probe.live()?.profiles==true
    val suggested=when {
        h==null -> null
        h.hot || h.saver || (h.percent ?: 100) < 25 -> Profile.BATTERY
        else -> Profile.BALANCED
    }
    var profile by rememberSaveable { mutableStateOf(Profile.BATTERY) }
    var scale by rememberSaveable { mutableIntStateOf(1) }
    var blur by rememberSaveable { mutableIntStateOf(0) }
    var timeout by rememberSaveable { mutableIntStateOf(0) }
    var prompt by remember { mutableStateOf("") }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val choice=if(profile==Profile.CUSTOM) Choice(profile,listOf("0.0","0.5","1.0")[scale],
        listOf(null,"1","0")[blur],listOf(null,15,30,60,120)[timeout]) else Choice(profile)
    Heading("System profiles")
    if(suggested!=null) Note(if(suggested==Profile.BATTERY)
        "Battery is suggested for current conditions. Changes require your approval."
        else "Balanced is suggested for everyday use. Your last changes stay in place until you apply or restore.")
    NeedsAccess(d)
    UnitCard {
        val icons=listOf(R.drawable.ic_leaf,R.drawable.ic_sliders,R.drawable.ic_bolt,R.drawable.ic_tool)
        val copy=listOf("Shorter timeout and fewer effects","Half-length transitions","Skip system transitions","Choose each setting")
        Profile.entries.forEach { p ->
            val selected=profile==p
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if(selected) Mint.copy(.09f) else Panel)
                .border(1.dp,if(selected) Mint.copy(.62f) else Line,RoundedCornerShape(16.dp))
                .clickable { profile=p }.padding(13.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Glyph(icons[p.ordinal],if(selected) Mint else Muted)
                Column(Modifier.weight(1f)) {
                    Text(p.label,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                    Note(copy[p.ordinal])
                }
                if(selected) Glyph(R.drawable.ic_check,Mint,19)
            }
        }
        if(profile==Profile.CUSTOM) {
            Note("Animation scales")
            Options(listOf("Off","0.5×","1×"),scale) {scale=it}
            Note("Window blur effects")
            Options(listOf("Original","Off","Allow"),blur) {blur=it}
            Note("Screen timeout")
            Options(listOf("Orig.","15s","30s","60s","2m"),timeout) {timeout=it}
        }
        HorizontalDivider(color=Line)
        Text(choice.summary(),fontSize=14.sp,lineHeight=22.sp)
        if(last.isNotBlank()) Note("Last applied · $last")
        Note("These profiles change the display and system UI. Battery Saver and processor clocks stay under Android control.")
        if(ready && !checked) Action("Check access to profile settings") { vm.checkAccess() }
        Action("Apply ${choice.profile.label}",ready && checked,true) { prompt="profile" }
        if(savedSettings.isNotEmpty()) Action("Restore original display settings",ready) { prompt="restore" }
    }
    UnitCard {
        Entry(R.drawable.ic_leaf,"Battery Saver",if(h==null) "Review power options" else if(h.saver) "On · Open system settings" else "Off · Open system settings",Lime) {
            d.open(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        }
        Entry(R.drawable.ic_phone,"Display and brightness","Adjust manually in Realme UI",Sky) { d.open(Settings.ACTION_DISPLAY_SETTINGS) }
    }
    UnitCard {
        Entry(R.drawable.ic_bolt,"Fixed performance test",if(advanced) "Hide options" else "Advanced · ROM dependent",Amber) { advanced=!advanced }
        if(advanced || "fixed:power" in saved) {
            Note("This optional benchmark request may increase heat or drain the battery. Realme may ignore it. It cannot guarantee a maximum clock.")
            if("fixed:power" in saved) Note("An on request is saved. Switch it off when you finish.",Amber)
            val allow=h!=null && !h.hot && !h.saver && (h.percent ?: 0)>=20 && h.temp!=null
            if(!allow) Note("Available with a temperature reading, below the heat warning, at 20% battery or more and with Battery Saver off.")
            if(advanced) Action("Request fixed mode on",ready && allow && "fixed:power" !in saved) { prompt="fixed" }
            Action("Request fixed mode off",ready) { vm.setFixed(false) }
        }
    }
    when(prompt) {
        "profile" -> Confirm("Apply ${profile.label}?",choice.summary()+"\n\nAstra saves your original settings first. Changes affect the whole phone and remain until restored.","Apply",ready && checked,{prompt=""}) {
            vm.applyProfile(choice)
        }
        "restore" -> Confirm("Restore original display settings?","Only the settings saved by these profiles will change.","Restore",ready,{prompt=""}) { vm.restore(savedSettings) }
        "fixed" -> Confirm("Start a brief test?","This setting can persist after closing Astra. Watch the temperature and turn it off manually when done. Restore will request off.","Request on",ready,{prompt=""}) {vm.setFixed(true)}
    }
}
