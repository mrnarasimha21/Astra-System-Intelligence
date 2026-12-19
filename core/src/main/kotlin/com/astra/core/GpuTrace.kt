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

    fun parse(bytes:ByteArray):List<Event> {
        require(bytes.size<=MAX_BYTES)
        val events=mutableListOf<Event>()
        Reader(bytes,0,bytes.size).fields { tag,packet ->
            if(tag==1) packet.fields { field,bundle ->
                if(field==1) bundle.fields { type,event ->
                    if(type==2) {
                        var time=0L
                        var gpu=-1L
                        var khz=0L
                        event.fields({ k,v -> if(k==1) time=v }) { k,clock ->
                            if(k==332) clock.fields(value={ n,v ->
                                if(n==1) gpu=v
                                if(n==2) khz=v
                            })
                        }
                        if(time>0 && gpu in 0..63 && khz in 1000..2_000_000) {
                            require(events.size<65536)
                            events.add(Event(time,gpu.toInt(),khz.toInt()))
                        }
                    }
                }
            }
        }
        return events.sortedBy { it.timeNs }
    }

    // Keep raw traces inside the shell process. Send only numeric summaries and a short series.
    fun summary(bytes:ByteArray):String = parse(bytes).groupBy { it.gpu }.map { (id,events) ->
        val values=events.map { it.khz }
        listOf(id,values.size,values.min(),values.max(),values.last()).joinToString(",")+
            ","+values.takeLast(48).joinToString(",")
    }.joinToString("\n")
}
