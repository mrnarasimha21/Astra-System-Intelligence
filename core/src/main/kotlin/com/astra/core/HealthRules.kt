package com.astra.core

import kotlin.math.abs

/** Opt-in measurements, without package names, accounts or personally identifying event details. */
data class Checkpoint(val at:Long,val battery:Int?,val charging:Boolean?,val temp:Double?,
                      val thermal:Int?,val memory:Int?,val disk:Int?,val saver:Boolean) {
    init {
        require(at>0)
        require(listOf(battery,memory,disk).all { it==null || it in 0..100 })
        require(temp==null || temp in -50.0..120.0)
    }
    fun csv()=listOf(at,battery,charging,temp,thermal,memory,disk,saver).joinToString(",") { it?.toString().orEmpty() }
}

data class Limits(val heat:Int=40,val battery:Int=20,val ram:Int=10,val disk:Int=10) {
    init {
        require(heat in 35..45 && battery in 5..50 && ram in 5..35 && disk in 5..30)
    }
    fun pack()="astra-rules-v1,$heat,$battery,$ram,$disk"
    companion object {
        fun parse(text:String):Limits {
            val t=text.trim().split(',')
            require(t.size==5 && t[0]=="astra-rules-v1" && t.drop(1).all { it.matches(Regex("[0-9]{1,2}")) })
            return Limits(t[1].toInt(),t[2].toInt(),t[3].toInt(),t[4].toInt())
        }
    }
    fun check(p:Checkpoint)=buildList {
        if(p.temp!=null && p.temp>=heat) add("Battery at or above $heat °C. Pause demanding tasks and let the phone cool.")
        if((p.thermal ?: -1)>=2) add("Android reports thermal pressure. Avoid benchmarks until it clears.")
        if(p.battery!=null && p.battery<=battery && p.charging==false) add("Battery at or below $battery%. Consider Battery Saver.")
        if(p.memory!=null && p.memory<=ram) add("Available RAM at or below $ram%. Check foreground and background processes.")
        if(p.disk!=null && p.disk<=disk) add("Free space at or below $disk%. Review large files and duplicates.")
    }
}

object HealthRules {
    const val HEADER="time_unix_ms,battery_percent,plugged,battery_c,thermal_level,available_ram_percent,free_storage_percent,battery_saver"
    fun compare(p:Checkpoint,reference:Checkpoint):List<String> = buildList {
        if(p.temp!=null && reference.temp!=null && p.temp-reference.temp>=4.0)
            add("Battery is at least 4 °C warmer than the baseline.")
        if(p.memory!=null && reference.memory!=null && reference.memory-p.memory>=15)
            add("Free RAM fell by ${reference.memory-p.memory} percentage points.")
        if(p.disk!=null && reference.disk!=null && reference.disk-p.disk>=3)
            add("Free storage fell by ${reference.disk-p.disk} percentage points.")
        if(reference.saver!=p.saver) add("Battery Saver changed.")
        if(p.charging!=reference.charging) add("Power state differs. Temperature comparisons may be misleading.")
    }
    fun anomalies(p:Checkpoint,history:List<Checkpoint>):List<String> = buildList {
        val comparable=history.filter { it.at<p.at && it.charging==p.charging && it.saver==p.saver }.takeLast(30)
        fun outlier(value:Double?,series:List<Double>,floor:Double,high:Boolean):Boolean {
            if(series.size<8 || value==null) return false
            val middle=CpuWork.median(series)
            val spread=CpuWork.median(series.map { abs(it-middle) })
            return (if(high) value-middle else middle-value)>=maxOf(floor,4.5*spread)
        }
        if(outlier(p.temp?.takeIf { it>=0 },comparable.mapNotNull { it.temp?.takeIf { v -> v>=0 } },4.0,true))
            add("Warmer than recent checks with similar power settings.")
        if(outlier(p.memory?.toDouble(),comparable.mapNotNull { it.memory?.toDouble() },12.0,false))
            add("Available RAM is unusually low for this device.")
    }
}
