package com.example.camera

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import androidx.core.util.Consumer
import com.example.imaging.WatermarkRenderer
import com.example.model.AutoLightBalanceState
import com.example.model.ColorPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor

/**
 * OpenGL ES 2.0 CameraX SurfaceProcessor that applies real-time Auto Scene Light Balance,
 * Color Preset grading, and permanently burns the "Taklish Smart 9 pro" Bold Serif watermark
 * into every video frame before H.264 encoding.
 */
class ProVideoEffectsProcessor(
    private val context: Context
) : SurfaceProcessor, SurfaceTexture.OnFrameAvailableListener {

    private val glThread = HandlerThread("LuminaGLVideoProcessor").apply { start() }
    val glHandler = Handler(glThread.looper)
    val glExecutor = Executor { runnable -> glHandler.post(runnable) }

    @Volatile
    var lightBalance: AutoLightBalanceState = AutoLightBalanceState()

    @Volatile
    var colorPreset: ColorPreset = ColorPreset.NATURAL

    @Volatile
    var autoBalanceEnabled: Boolean = true

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var programId = 0
    private var wmProgramId = 0
    private var oesTextureId = 0
    private var watermarkTextureId = 0
    private var watermarkAspect = 5.4f

    private var inputSurfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null
    private val outputSurfaces = LinkedHashMap<SurfaceOutput, EGLSurface>()
    private val texMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private var isReleased = false

    private val quadVertices: FloatBuffer = ByteBuffer
        .allocateDirect(4 * 4 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f, -1f, 0f, 0f,
                     1f, -1f, 1f, 0f,
                    -1f,  1f, 0f, 1f,
                     1f,  1f, 1f, 1f
                )
            )
            position(0)
        }

    private var eglInitialized = false

    fun createCameraEffect(onError: Consumer<Throwable>): CameraEffect {
        return object : CameraEffect(
            VIDEO_CAPTURE,
            glExecutor,
            this,
            onError
        ) {}
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (isReleased) {
            request.willNotProvideSurface()
            return
        }
        glHandler.post {
            ensureEglInitialized()
            if (isReleased || oesTextureId == 0) {
                request.willNotProvideSurface()
                return@post
            }
            val res: Size = request.resolution
            val st = SurfaceTexture(oesTextureId).apply {
                setDefaultBufferSize(res.width, res.height)
                setOnFrameAvailableListener(this@ProVideoEffectsProcessor, glHandler)
            }
            val surface = Surface(st)
            inputSurfaceTexture = st
            inputSurface = surface
            request.provideSurface(surface, glExecutor) {
                glHandler.post {
                    st.setOnFrameAvailableListener(null)
                    st.release()
                    surface.release()
                    if (inputSurfaceTexture === st) {
                        inputSurfaceTexture = null
                        inputSurface = null
                    }
                }
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (isReleased) {
            surfaceOutput.close()
            return
        }
        glHandler.post {
            ensureEglInitialized()
            if (isReleased || eglDisplay == EGL14.EGL_NO_DISPLAY || eglConfig == null) {
                surfaceOutput.close()
                return@post
            }
            val surface = surfaceOutput.getSurface(glExecutor) {
                glHandler.post {
                    outputSurfaces.remove(surfaceOutput)?.let { eglSurf ->
                        EGL14.eglDestroySurface(eglDisplay, eglSurf)
                    }
                    surfaceOutput.close()
                }
            }
            val attribList = intArrayOf(EGL14.EGL_NONE)
            val eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, attribList, 0)
            if (eglSurface != null && eglSurface != EGL14.EGL_NO_SURFACE) {
                outputSurfaces[surfaceOutput] = eglSurface
            } else {
                surfaceOutput.close()
            }
        }
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture) {
        if (isReleased) return
        runCatching {
            surfaceTexture.updateTexImage()
            surfaceTexture.getTransformMatrix(texMatrix)
        }.onFailure { return }

        val timestampNs = surfaceTexture.timestamp
        for ((surfaceOutput, eglSurf) in outputSurfaces.entries.toList()) {
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurf, eglSurf, eglContext)) continue
            val outSize = surfaceOutput.size
            GLES20.glViewport(0, 0, outSize.width, outSize.height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            val outputMatrix = FloatArray(16)
            surfaceOutput.updateTransformMatrix(outputMatrix, texMatrix)
            drawVideoQuad(outputMatrix)
            drawPermanentWatermark(outSize.width, outSize.height)

            runCatching { android.opengl.EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurf, timestampNs) }
            EGL14.eglSwapBuffers(eglDisplay, eglSurf)
        }
        EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)
    }

    private fun drawVideoQuad(texMtx: FloatArray) {
        GLES20.glUseProgram(programId)
        val aPos = GLES20.glGetAttribLocation(programId, "aPosition")
        val aTex = GLES20.glGetAttribLocation(programId, "aTexCoord")
        val uTexMtx = GLES20.glGetUniformLocation(programId, "uTexMatrix")
        val uShadowLift = GLES20.glGetUniformLocation(programId, "uShadowLift")
        val uHighlightComp = GLES20.glGetUniformLocation(programId, "uHighlightComp")
        val uWarmth = GLES20.glGetUniformLocation(programId, "uWarmth")
        val uSat = GLES20.glGetUniformLocation(programId, "uSaturation")
        val uContrast = GLES20.glGetUniformLocation(programId, "uContrast")
        val uMono = GLES20.glGetUniformLocation(programId, "uMonochrome")

        quadVertices.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quadVertices)
        GLES20.glEnableVertexAttribArray(aPos)
        quadVertices.position(2)
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, quadVertices)
        GLES20.glEnableVertexAttribArray(aTex)

        GLES20.glUniformMatrix4fv(uTexMtx, 1, false, texMtx, 0)

        val alb = lightBalance
        val shadow = if (autoBalanceEnabled) alb.shadowLift else 0f
        val hl = if (autoBalanceEnabled) alb.highlightCompress else 0f
        var warmth = if (autoBalanceEnabled) alb.warmthOffset else 0f
        var sat = if (autoBalanceEnabled) alb.saturationBoost else 1f
        var contrast = if (autoBalanceEnabled) alb.contrastBoost else 1f
        var mono = 0f

        when (colorPreset) {
            ColorPreset.NATURAL -> Unit
            ColorPreset.VIVID -> { sat *= 1.24f; contrast *= 1.06f }
            ColorPreset.WARM, ColorPreset.GOLDEN_HOUR -> { warmth += 0.08f; sat *= 1.12f }
            ColorPreset.CINEMA -> { warmth -= 0.04f; contrast *= 1.12f; sat *= 0.94f }
            ColorPreset.SOFT_PORTRAIT -> { sat *= 0.96f; contrast *= 0.94f }
            ColorPreset.CRISP_BW -> { mono = 1f; contrast *= 1.16f }
        }

        GLES20.glUniform1f(uShadowLift, shadow)
        GLES20.glUniform1f(uHighlightComp, hl)
        GLES20.glUniform1f(uWarmth, warmth)
        GLES20.glUniform1f(uSat, sat)
        GLES20.glUniform1f(uContrast, contrast)
        GLES20.glUniform1f(uMono, mono)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(programId, "sTexture"), 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawPermanentWatermark(viewW: Int, viewH: Int) {
        if (watermarkTextureId == 0) return
        val wmWidthPx = (viewW * 0.56f).coerceIn(220f, viewW * 0.72f)
        val wmHeightPx = wmWidthPx / watermarkAspect
        val marginPx = minOf(viewW, viewH) * 0.032f

        val leftNdc = ((viewW - marginPx - wmWidthPx) / viewW) * 2f - 1f
        val rightNdc = ((viewW - marginPx) / viewW) * 2f - 1f
        val bottomNdc = (marginPx / viewH) * 2f - 1f
        val topNdc = ((marginPx + wmHeightPx) / viewH) * 2f - 1f

        val wmBuf = ByteBuffer.allocateDirect(4 * 4 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(
                floatArrayOf(
                    leftNdc, bottomNdc, 0f, 1f,
                    rightNdc, bottomNdc, 1f, 1f,
                    leftNdc, topNdc, 0f, 0f,
                    rightNdc, topNdc, 1f, 0f
                )
            )
            position(0)
        }

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(wmProgramId)

        val aPos = GLES20.glGetAttribLocation(wmProgramId, "aPosition")
        val aTex = GLES20.glGetAttribLocation(wmProgramId, "aTexCoord")
        wmBuf.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, wmBuf)
        GLES20.glEnableVertexAttribArray(aPos)
        wmBuf.position(2)
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, wmBuf)
        GLES20.glEnableVertexAttribArray(aTex)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, watermarkTextureId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(wmProgramId, "sWatermark"), 1)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun ensureEglInitialized() {
        if (eglInitialized || isReleased) return
        eglInitialized = true
        runCatching {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return

            val recordableAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142, 1, // EGL_RECORDABLE_ANDROID
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(eglDisplay, recordableAttribs, 0, configs, 0, 1, numConfigs, 0)
            if (numConfigs[0] == 0 || configs[0] == null) {
                val standardAttribs = intArrayOf(
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_NONE
                )
                EGL14.eglChooseConfig(eglDisplay, standardAttribs, 0, configs, 0, 1, numConfigs, 0)
            }
            eglConfig = configs[0] ?: return

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) return

            val pbAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            pbufferSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbAttribs, 0)
            EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)

            val texIds = IntArray(2)
            GLES20.glGenTextures(2, texIds, 0)
            oesTextureId = texIds[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            watermarkTextureId = texIds[1]
            val stampBmp = WatermarkRenderer.createVideoWatermarkStamp(context, 520, 96)
            watermarkAspect = stampBmp.width.toFloat() / stampBmp.height.toFloat()
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, watermarkTextureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, stampBmp, 0)
            stampBmp.recycle()

            programId = createProgram(VIDEO_VS, VIDEO_FS)
            wmProgramId = createProgram(WM_VS, WM_FS)
        }
    }

    private fun createProgram(vsSource: String, fsSource: String): Int {
        val vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER).also {
            GLES20.glShaderSource(it, vsSource)
            GLES20.glCompileShader(it)
        }
        val fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER).also {
            GLES20.glShaderSource(it, fsSource)
            GLES20.glCompileShader(it)
        }
        return GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
    }

    fun release() {
        isReleased = true
        glHandler.post {
            outputSurfaces.values.forEach { runCatching { EGL14.eglDestroySurface(eglDisplay, it) } }
            outputSurfaces.clear()
            runCatching { inputSurfaceTexture?.release() }
            runCatching { inputSurface?.release() }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (pbufferSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, pbufferSurface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
            }
            eglDisplay = EGL14.EGL_NO_DISPLAY
            eglContext = EGL14.EGL_NO_CONTEXT
            glThread.quitSafely()
        }
    }

    companion object {
        private const val VIDEO_VS = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = (uTexMatrix * aTexCoord).xy;
            }
        """

        private const val VIDEO_FS = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES sTexture;
            uniform float uShadowLift;
            uniform float uHighlightComp;
            uniform float uWarmth;
            uniform float uSaturation;
            uniform float uContrast;
            uniform float uMonochrome;
            varying vec2 vTexCoord;

            void main() {
                vec4 col = texture2D(sTexture, vTexCoord);
                vec3 rgb = col.rgb;

                // Scene-aware Shadow Lift & Highlight Protection
                float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
                float shadowMask = clamp(1.0 - lum * 2.2, 0.0, 1.0);
                rgb += rgb * (uShadowLift * shadowMask);

                float hlMask = clamp((lum - 0.72) * 3.2, 0.0, 1.0);
                rgb -= (rgb - vec3(0.86)) * (uHighlightComp * hlMask);

                // Warmth / Auto Color Temp
                rgb.r = clamp(rgb.r + uWarmth, 0.0, 1.0);
                rgb.b = clamp(rgb.b - uWarmth * 0.8, 0.0, 1.0);

                // Contrast around midtone
                rgb = clamp((rgb - 0.5) * uContrast + 0.5, 0.0, 1.0);

                // Saturation / Monochrome
                float l2 = dot(rgb, vec3(0.299, 0.587, 0.114));
                vec3 gray = vec3(l2);
                rgb = mix(gray, rgb, uSaturation);
                rgb = mix(rgb, gray, uMonochrome);

                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), col.a);
            }
        """

        private const val WM_VS = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = aTexCoord;
            }
        """

        private const val WM_FS = """
            precision mediump float;
            uniform sampler2D sWatermark;
            varying vec2 vTexCoord;
            void main() {
                gl_FragColor = texture2D(sWatermark, vTexCoord);
            }
        """
    }
}
