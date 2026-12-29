package com.lord.hoster.stats

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20

/**
 * Identifies the GPU through a temporary EGL pbuffer context and OpenGL ES string queries.
 *
 * This reports identity only (renderer, vendor, version). Android has no public GPU-utilization
 * API, so utilization is never estimated here. The result is cached after the first query.
 * Call [identify] from a background thread: the query blocks briefly and makes a GL context
 * current on the calling thread.
 */
object GpuProbe {

    data class Identity(
        val renderer: String?,
        val vendor: String?,
        val glVersion: String?,
        val api: String?,
        val failure: String?,
    )

    @Volatile
    private var cached: Identity? = null

    fun identify(): Identity {
        cached?.let { return it }
        val result = try {
            query()
        } catch (_: RuntimeException) {
            failure("Graphics query failed on this device")
        }
        cached = result
        return result
    }

    private fun query(): Identity {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return failure("No EGL display is available")

            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return failure("EGL could not be initialised")
            }
            if (!EGL14.eglBindAPI(EGL14.EGL_OPENGL_ES_API)) {
                return failure("OpenGL ES is not available")
            }

            // Prefer an ES 3 context; fall back to ES 2 on devices that lack one.
            for (clientVersion in intArrayOf(3, 2)) {
                val config = chooseConfig(display, clientVersion) ?: continue

                val pbuffer = EGL14.eglCreatePbufferSurface(
                    display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
                )
                if (pbuffer == EGL14.EGL_NO_SURFACE) continue
                surface = pbuffer

                val ctx = EGL14.eglCreateContext(
                    display, config, EGL14.EGL_NO_CONTEXT,
                    intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, clientVersion, EGL14.EGL_NONE), 0,
                )
                if (ctx == EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroySurface(display, surface)
                    surface = EGL14.EGL_NO_SURFACE
                    continue
                }
                context = ctx

                if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                    return failure("OpenGL ES context could not be made current")
                }
                return Identity(
                    renderer = GLES20.glGetString(GLES20.GL_RENDERER),
                    vendor = GLES20.glGetString(GLES20.GL_VENDOR),
                    glVersion = GLES20.glGetString(GLES20.GL_VERSION),
                    api = "OpenGL ES $clientVersion",
                    failure = null,
                )
            }
            return failure("No compatible OpenGL ES configuration was found")
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                EGL14.eglTerminate(display)
            }
        }
    }

    private fun chooseConfig(display: EGLDisplay, clientVersion: Int): EGLConfig? {
        val renderable = if (clientVersion >= 3) EGL_OPENGL_ES3_BIT else EGL14.EGL_OPENGL_ES2_BIT
        val attribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, renderable,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, count, 0)) return null
        return if (count[0] > 0) configs[0] else null
    }

    private fun failure(message: String) = Identity(null, null, null, null, message)

    /** EGL_OPENGL_ES3_BIT (0x0040) from EGL_KHR_create_context, defined here as a literal. */
    private const val EGL_OPENGL_ES3_BIT = 0x0040
}
