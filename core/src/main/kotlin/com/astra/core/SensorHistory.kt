package com.astra.core

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class SensorEvent(val pkg:String,val op:String,val at:Long,val blocked:Boolean,val rounded:Boolean)
data class HistoryRead(val events:List<SensorEvent>,val partial:Boolean)

object SensorHistory {
    private val stamp=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss.SSS",java.util.Locale.ROOT)
        .withResolverStyle(java.time.format.ResolverStyle.STRICT)
    private val uid=Regex("""Uid:?\s+([a-zA-Z0-9]+):?""")
    private val pkg=Regex("""Package:?\s+([A-Za-z][A-Za-z0-9_.]*):?""")
    private val record=Regex("""(Access|Reject):?\s+\[[^\]]+]\s+(?:at\s+)?(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})(?:\s+.*)?""")
    fun parse(text:String,op:String,now:Long,zone:ZoneId=ZoneId.systemDefault()):HistoryRead {
        require(op in setOf("CAMERA","RECORD_AUDIO","FINE_LOCATION","COARSE_LOCATION"))
        var owner=false
        var name:String?=null
        var current=false
        var discrete=false
        var partial=!text.contains("AppOps Service state",true) || text.contains("[output truncated]")
        val found=mutableListOf<SensorEvent>()
        for(raw in text.lineSequence()) {
            val line=raw.trim()
            if(line.startsWith("Discrete accesses")) { discrete=true; owner=false; name=null; current=false; continue }
            val who=uid.matchEntire(line)?.groupValues?.get(1)
            if(who!=null) {
                owner=who.startsWith("u0a") || who.toIntOrNull()?.let { it in 0..99999 }==true
                name=null
                current=false
                continue
            }
            if(line.startsWith("Package ") || line.startsWith("Package:")) {
                name=if(owner) pkg.matchEntire(line)?.groupValues?.get(1) else null
                current=false
                continue
            }
            val target=name ?: continue
            if(line==op || line.startsWith("$op (") || line.startsWith("$op:")) { current=true; continue }
            if(line.startsWith("Access") || line.startsWith("Reject")) {
                if(!current) continue
                val match=record.matchEntire(line)
                val time=match?.let { runCatching {
                    LocalDateTime.parse(it.groupValues[2],stamp).atZone(zone).toInstant().toEpochMilli()
                }.getOrNull() }
                if(time==null) { partial=true; continue }
                if(time in (now-86_400_000L)..now)
                    found.add(SensorEvent(target,op,time,match.groupValues[1]=="Reject",discrete))
            } else if(line.firstOrNull()?.isUpperCase()==true && !line.startsWith("Attribution:")) {
                current=false
            }
        }
        // The last access can also appear in the rounded discrete history.
        val exact=found.filterNot { it.rounded }.map { Triple(it.pkg,it.blocked,it.at/60000) }.toSet()
        val distinct=found.distinct().filterNot { it.rounded && Triple(it.pkg,it.blocked,it.at/60000) in exact }
        return HistoryRead(distinct.sortedByDescending { it.at },partial)
    }
}
