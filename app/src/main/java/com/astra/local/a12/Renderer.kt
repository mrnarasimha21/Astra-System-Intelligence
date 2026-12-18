package com.astra.local.a12

import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.GLES20.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import android.content.Context
import android.content.pm.PackageManager
import com.astra.core.versionString

/** Query the GL renderer in a temporary context isolated from Compose's rendering thread. */
private fun <T> inContext(size:Int,block:()->T):T? = runCatching {
    val display=eglGetDisplay(EGL_DEFAULT_DISPLAY)
    check(display!=EGL_NO_DISPLAY)
    check(eglInitialize(display,IntArray(1),0,IntArray(1),0))
    var context=EGL_NO_CONTEXT
    var surface=EGL_NO_SURFACE
    try {
        val configs=arrayOfNulls<EGLConfig>(1)
        val count=IntArray(1)
        val attrs=intArrayOf(EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_NONE)
        check(eglChooseConfig(display,attrs,0,configs,0,1,count,0) && count[0]>0)
        val config=requireNotNull(configs[0])
        context=eglCreateContext(display,config,EGL_NO_CONTEXT,intArrayOf(EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE),0)
        check(context!=EGL_NO_CONTEXT)
        surface=eglCreatePbufferSurface(display,config,intArrayOf(EGL_WIDTH,size,EGL_HEIGHT,size,EGL_NONE),0)
        check(surface!=EGL_NO_SURFACE)
        check(eglMakeCurrent(display,surface,surface,context))
        block()
    } finally {
        eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT)
        if(surface!=EGL_NO_SURFACE) eglDestroySurface(display,surface)
        if(context!=EGL_NO_CONTEXT) eglDestroyContext(display,context)
        eglTerminate(display)
        eglReleaseThread()
    }
}.getOrNull()

data class GraphicsInfo(val renderer:String,val vendor:String,val driver:String,val shading:String,
    val texture:Int,val vulkan:String)
fun readGraphics(context:Context):GraphicsInfo? {
    val vulkan=runCatching {
        val version=context.packageManager.systemAvailableFeatures
            .firstOrNull { it.name==PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }?.version
        version?.let(::versionString)
    }.getOrNull() ?: "Not advertised"
    return inContext(1) {
        fun value(key:Int)=glGetString(key)?.take(200)?.takeIf { it.isNotBlank() } ?: "Unavailable"
        val n=IntArray(1)
        glGetIntegerv(GL_MAX_TEXTURE_SIZE,n,0)
        GraphicsInfo(value(GL_RENDERER),value(GL_VENDOR),value(GL_VERSION),
            value(GL_SHADING_LANGUAGE_VERSION),n[0],vulkan)
    }
}

/** Wall time includes the driver, scheduling and waiting for submitted work. */
fun drawSample(continueTest:()->Boolean):List<Double>? = inContext(256) {
    val ok=IntArray(1)
    fun shader(type:Int,source:String):Int {
        val id=glCreateShader(type)
        glShaderSource(id,source)
        glCompileShader(id)
        glGetShaderiv(id,GL_COMPILE_STATUS,ok,0)
        check(ok[0]!=0)
        return id
    }
    val program=glCreateProgram()
    glAttachShader(program,shader(GL_VERTEX_SHADER,"attribute vec2 pos; void main(){ gl_Position=vec4(pos,0.,1.); }"))
    glAttachShader(program,shader(GL_FRAGMENT_SHADER,"""
        precision mediump float;
        uniform float phase;
        void main() {
            vec2 p=gl_FragCoord.xy/256.0;
            for(int i=0;i<12;i++) p=fract(sin(p.yx*2.7+phase)+p*0.7);
            gl_FragColor=vec4(p,phase,1.0);
        }
    """))
    glBindAttribLocation(program,0,"pos")
    glLinkProgram(program)
    glGetProgramiv(program,GL_LINK_STATUS,ok,0)
    check(ok[0]!=0)
    glUseProgram(program)
    val phase=glGetUniformLocation(program,"phase")
    check(phase>=0)
    val coords=ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer()
    coords.put(floatArrayOf(-1f,-1f,3f,-1f,-1f,3f)).position(0)
    glEnableVertexAttribArray(0)
    glVertexAttribPointer(0,2,GL_FLOAT,false,0,coords)
    glViewport(0,0,256,256)
    val samples=mutableListOf<Double>()
    val start=System.nanoTime()
    for(i in 0 until 128) {
        if(!continueTest()) return@inContext emptyList<Double>()
        val t=System.nanoTime()
        glUniform1f(phase,i/128f)
        glDrawArrays(GL_TRIANGLES,0,3)
        glFinish()
        val end=System.nanoTime()
        check(glGetError()==GL_NO_ERROR)
        if(i>=4) samples.add((end-t)/1_000_000.0)
        if(end-start>3_000_000_000L) break
    }
    samples.sorted()
}
