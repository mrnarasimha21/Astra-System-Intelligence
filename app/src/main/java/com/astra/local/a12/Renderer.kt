package com.astra.local.a12

import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.GLES20

/** Query the GL renderer in a temporary context isolated from Compose's rendering thread. */
fun readRenderer():String? = runCatching {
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
        surface=eglCreatePbufferSurface(display,config,intArrayOf(EGL_WIDTH,1,EGL_HEIGHT,1,EGL_NONE),0)
        check(surface!=EGL_NO_SURFACE)
        check(eglMakeCurrent(display,surface,surface,context))
        GLES20.glGetString(GLES20.GL_RENDERER)?.take(128)?.takeIf { it.isNotBlank() }
    } finally {
        eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT)
        if(surface!=EGL_NO_SURFACE) eglDestroySurface(display,surface)
        if(context!=EGL_NO_CONTEXT) eglDestroyContext(display,context)
        eglTerminate(display)
        eglReleaseThread()
    }
}.getOrNull()
