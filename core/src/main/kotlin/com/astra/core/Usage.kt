package com.astra.core

data class Tick(val fields:List<Long>) {
    // guest and guest_nice are already included in user and nice.
    fun busySince(before:Tick?):Double? {
        if(before==null || before.fields.size!=fields.size || fields.size !in 4..8) return null
        val changes=fields.zip(before.fields) { a,b -> a-b }
        if(changes.any { it<0 }) return null
        val total=changes.sumOf { it.toDouble() }
        val idle=changes[3].toDouble()+(changes.getOrNull(4) ?: 0)
        return if(total>0) (100.0*(total-idle)/total).coerceIn(0.0,100.0) else null
    }
}
data class LoadPoint(val total:Double,val cores:Map<String,Double>,val source:String,val at:Long)
data class ProcessUse(val pid:Int,val name:String,val cpu:Double,val resident:String,val state:String) {
    val background get()=state in setOf("Service","Important background","Receiver","Cached","Last activity","Backup","Home")
}
data class ProcessReport(val rows:List<ProcessUse>,val load:Double?,val at:Long)
data class Estimate(val uid:Int,val mah:Double)
object Usage {
    private val split=Regex("\\s+")
    fun ticks(input:String):Map<String,Tick> = input.lineSequence().mapNotNull { line ->
        val f=line.trim().split(split)
        if(!f.first().matches(Regex("cpu[0-9]{0,3}")) || f.size<5) return@mapNotNull null
        val values=f.drop(1).take(8).map { it.toLongOrNull()?.takeIf { n -> n>=0 } ?: return@mapNotNull null }
        f.first() to Tick(values)
    }.toMap()
    fun load(previous:Map<String,Tick>,now:Map<String,Tick>,at:Long):LoadPoint? {
        val deltas=now.mapNotNull { (k,v) -> v.busySince(previous[k])?.let { k to it } }.toMap()
        return LoadPoint(deltas["cpu"] ?: return null,deltas-"cpu","CPU time counters",at)
    }

    private val headline=Regex("""(?i)(\d+(?:\.\d+)?)%cpu\s+.*?(\d+(?:\.\d+)?)%idle""")
    private val wait=Regex("""(?i)(\d+(?:\.\d+)?)%(?:iow|wait)""")
    private val ansi=Regex("\u001B\\[[0-9;?]*[A-Za-z]")
    private val oom=Regex("""(?:Proc|PERS)\s*#\s*\d+:\s*.*?/\s*[^/]*?/\s*([A-Za-z0-9+]+)\s+.*?\b(\d+):([^\s/]+)/""")
    private fun category(code:String)=when(code) {
        "TOP","BTOP","TOPS" -> "Top"
        "FGS","BFGS" -> "Foreground service"
        "SVC","SERV" -> "Service"
        "IMPB" -> "Important background"
        "IMPF" -> "Important foreground"
        "RCVR" -> "Receiver"
        "CEM","CACS","CACC","CACT","CEMT","CAC","CRE","CCH","CREC","CACHED" -> "Cached"
        "LAST" -> "Last activity"
        "HOME" -> "Home"
        "BKUP" -> "Backup"
        "PER","PERU" -> "Persistent"
        else -> code
    }
    fun top(input:String,states:String,at:Long):ProcessReport {
        val byProcess=states.lineSequence().mapNotNull { line ->
            val m=oom.find(line) ?: return@mapNotNull null
            val (state,pid,name)=m.destructured
            (pid to name) to category(state)
        }.toMap()
        val rows=mutableListOf<ProcessUse>()
        var samples=0
        var load:Double?=null
        var header=emptyList<String>()
        for(raw in input.lineSequence()) {
            val line=raw.replace(ansi,"").trim().replace(',','.')
            val summary=headline.find(line)
            if(summary!=null) {
                samples++
                rows.clear()
                header=emptyList()
                val total=summary.groupValues[1].toDoubleOrNull() ?: 0.0
                val idle=summary.groupValues[2].toDoubleOrNull() ?: total
                val io=wait.find(line)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                load=if(total>0 && idle+io<=total) (100*(total-idle-io)/total) else null
                continue
            }
            val parts=line.replace("["," ").replace("]"," ").trim().split(split)
            if(parts.firstOrNull()=="PID") {
                header=parts.map { it.trim('[',']').uppercase() }
                continue
            }
            if(header.isEmpty() || parts.size<header.size) continue
            fun col(vararg names:String)=parts.getOrNull(header.indexOfFirst { it in names })
            val pid=col("PID")?.toIntOrNull() ?: continue
            val name=col("NAME","CMD","COMMAND","ARGS","CMDLINE") ?: continue
            val cpu=col("%CPU","CPU%","CPU")?.trimEnd('%')?.toDoubleOrNull()?.takeIf { it in 0.0..6400.0 } ?: continue
            val rss=col("RES","RSS") ?: "—"
            rows+=ProcessUse(pid,name.take(100),cpu,rss,byProcess[pid.toString() to name] ?: "Unclassified")
        }
        // Discard toybox's first window: it can include activity since boot.
        if(samples<2) return ProcessReport(emptyList(),null,at)
        return ProcessReport(rows.distinctBy { it.pid }.sortedByDescending { it.cpu }.take(100),load,at)
    }

    /** Android's current charged-window checkin format. Never add component rows to UID totals. */
    fun power(input:String):List<Estimate> = input.lineSequence().mapNotNull { row ->
        val f=row.trim().split(',',limit=7)
        if(f.size<6 || f[0].toIntOrNull()==null || f[2]!="l" || f[3]!="pwi" || f[4]!="uid") return@mapNotNull null
        val uid=f[1].toIntOrNull()?.takeIf { it in 10000..99999 } ?: return@mapNotNull null
        val amount=f[5].toDoubleOrNull()?.takeIf { it.isFinite() && it>0 } ?: return@mapNotNull null
        Estimate(uid,amount)
    }.distinctBy { it.uid }.sortedByDescending { it.mah }.toList()
}
