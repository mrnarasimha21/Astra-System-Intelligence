package com.astra.core

/** Fixed-size, local numerical workload with a consumed output. No hardware controls. */
object CpuWork {
    const val STEPS=16384
    fun batch(seed:Double):Double {
        var x=seed
        var y=0.5
        repeat(STEPS) {
            x=(x*0.83+y*0.17+0.0123)%1.0
            y=(x*x+y*.91+.023)%1.0
        }
        return x+y
    }
    fun rate(batches:Long,nanos:Long):Double {
        require(nanos>0 && batches>=0)
        return batches*STEPS*1000.0/nanos
    }
    fun median(values:List<Double>):Double {
        require(values.isNotEmpty() && values.all { it.isFinite() && it>=0 })
        val sorted=values.sorted()
        return (sorted[(values.size-1)/2]+sorted[values.size/2])/2
    }
}
