package com.astra.local.a12

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Main-thread lifecycle count. No activity references or access to other apps' activity. */
internal class ActivityPresence {
    private var count=0
    private val visible=MutableStateFlow(false)
    val state=visible.asStateFlow()
    fun started() { count++; visible.value=true }
    fun stopped() { if(count>0) count--; visible.value=count>0 }
}

internal val astraPresence=ActivityPresence()
