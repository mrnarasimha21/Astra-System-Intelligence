package com.astra.core

/**
 * Minimal bounded wire reader for the Perfetto Trace > TracePacket > FtraceEventBundle
 * > FtraceEvent > GpuFrequencyFtraceEvent path. Skip all other messages in place.
 * The Linux power/gpu_frequency tracepoint reports kHz. A static clock may emit no event.
 */
object GpuTrace {
    const val MAX_BYTES = 2 * 1024 * 1024
    const val CONFIG = """buffers { size_kb: 512 fill_policy: RING_BUFFER }
duration_ms: 5000
data_sources {
  config {
    name: "linux.ftrace"
    ftrace_config { ftrace_events: "power/gpu_frequency" }
  }
}
"""
    data class Event(val timeNs:Long,val gpu:Int,val khz:Int)
    private class Reader(val raw:ByteArray,var offset:Int,val end:Int) {
        fun number():Long {
            var value=0L
            for(shift in 0..63 step 7) {
                require(offset<end)
                val b=raw[offset++].toInt() and 255
                require(shift!=63 || b<=1)
                value=value or ((b.toLong() and 127) shl shift)
                if(b<128) return value
            }
            error("Invalid varint")
        }
        fun fields(value:(Int,Long)->Unit={_,_->},nested:(Int,Reader)->Unit={_,_->}) {
            while(offset<end) {
                val key=number()
                require(key in 8..0xffffffffL)
                val field=(key ushr 3).toInt()
                when((key and 7).toInt()) {
                    0 -> value(field,number())
                    1 -> offset+=8
                    2 -> {
                        val size=number()
                        require(size in 0..(end-offset).toLong())
                        val next=offset+size.toInt()
                        nested(field,Reader(raw,offset,next))
                        offset=next
                    }
                    5 -> offset+=4
                    else -> error("Invalid wire type")
                }
                require(offset<=end)
            }
        }
    }

    private data class Capture(val events:List<Event>, val reliable:Boolean)
    private fun decode(bytes:ByteArray):Capture {
        var reliable=true
        require(bytes.size<=MAX_BYTES)
        val events=mutableListOf<Event>()
        Reader(bytes,0,bytes.size).fields { tag,packet ->
            if(tag==1) packet.fields { field,bundle ->
                if(field==1) bundle.fields({ n,v -> if(n==3 && v!=0L) reliable=false }) { type,event ->
                    if(type==2) {
                        var time=0L
                        var gpu=-1L
                        var khz=0L
                        var clockEvent=false
                        event.fields({ k,v -> if(k==1) time=v }) { k,clock ->
                            if(k==332) clock.fields(value={ n,v ->
                                clockEvent=true
                                if(n==1) gpu=v
                                if(n==2) khz=v
                            })
                        }
                        if(time>0 && gpu in 0..63 && khz in 1000..2_000_000) {
                            require(events.size<65536)
                            events.add(Event(time,gpu.toInt(),khz.toInt()))
                        } else if(clockEvent) reliable=false
                    }
                }
            }
        }
        return Capture(events.sortedBy { it.timeNs },reliable)
    }

    fun parse(bytes:ByteArray):List<Event> = decode(bytes).events

    // Each call describes one capture. Boundaries between captures have unknown clock state.
    fun intervals(events:List<Event>):Map<Int,Long> {
        if(events.size<2 || events.last().timeNs-events.first().timeNs>5_500_000_000L) return emptyMap()
        val times=sortedMapOf<Int,Long>()
        for(i in 1 until events.size) {
            val prev=events[i-1]
            val next=events[i]
            if(next.gpu!=prev.gpu || next.timeNs<prev.timeNs) return emptyMap()
            val duration=next.timeNs-prev.timeNs
            if(duration>0) times[prev.khz]=(times[prev.khz] ?: 0L)+duration
        }
        return times.takeIf { it.size<=64 }.orEmpty()
    }

    // Numeric transfer only. No unbounded event lists or raw trace data cross Binder.
    fun summary(bytes:ByteArray):String {
        val capture=decode(bytes)
        return capture.events.groupBy { it.gpu }.map { (id,events) ->
            val values=events.map { it.khz }
            val times=if(capture.reliable) intervals(events) else emptyMap()
            val series=listOf(id,values.size,values.min(),values.max(),values.last())+values.takeLast(48)
            series.joinToString(",")+if(times.isEmpty()) "" else
                times.entries.joinToString(",",prefix="|") { "${it.key}:${it.value}" }
        }.joinToString("\n")
    }
}
