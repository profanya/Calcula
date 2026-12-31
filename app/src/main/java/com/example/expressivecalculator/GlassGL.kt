package com.example.expressivecalculator

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

object GlslShaders {
    const val VERT = """
attribute vec4 aPosition;
void main() {
    gl_Position = aPosition;
}
"""
    const val FRAG = """
precision mediump float;
uniform float uTime;
uniform vec2 uResolution;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
void main() {
    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
    vec2 p = uv * vec2(2.0, 3.0) + vec2(uTime * 0.04, uTime * 0.03);
    float n = noise(p) * 0.6 + noise(p * 2.03 + 7.0) * 0.4;
    vec3 deep = vec3(0.02, 0.08, 0.04);
    vec3 green = vec3(0.10, 0.32, 0.15);
    vec3 light = vec3(0.45, 0.80, 0.52);
    vec3 col = mix(deep, green, smoothstep(0.2, 0.8, n));
    col = mix(col, light, smoothstep(0.62, 0.95, n) * 0.5);
    float v = smoothstep(0.95, 0.35, length(uv - 0.5));
    col *= mix(0.55, 1.0, v);
    gl_FragColor = vec4(col, 1.0);
}
"""
}

private fun readAsset(ctx: Context, name: String): String? = try {
    ctx.assets.open(name).bufferedReader().use { it.readText() }
} catch (_: Exception) { null }

class LiquidGlassRenderer(private val vertexSrc: String, private val fragmentSrc: String) : GLSurfaceView.Renderer {
    private var program = 0
    private var uTime = 0
    private var uRes = 0
    private var aPos = 0
    private var viewW = 540f
    private var viewH = 1200f
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(4 * 4 * 2)
        .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }

    private fun compile(type: Int, src: String): Int {
        val sh = GLES20.glCreateShader(type)
        GLES20.glShaderSource(sh, src)
        GLES20.glCompileShader(sh)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(sh)
            Log.e("CalculaGL", "shader compile error: $log")
            GLES20.glDeleteShader(sh)
            return 0
        }
        return sh
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val vs = compile(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vs == 0 || fs == 0) return
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val link = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, link, 0)
        if (link[0] == 0) {
            Log.e("CalculaGL", "link error: " + GLES20.glGetProgramInfoLog(program))
            program = 0
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        uTime = GLES20.glGetUniformLocation(program, "uTime")
        uRes = GLES20.glGetUniformLocation(program, "uResolution")
        aPos = GLES20.glGetAttribLocation(program, "aPosition")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = width.toFloat()
        viewH = height.toFloat()
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (program == 0) return
        GLES20.glClearColor(0.02f, 0.08f, 0.04f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glUniform1f(uTime, (SystemClock.uptimeMillis() % 100000L) / 1000f)
        GLES20.glUniform2f(uRes, viewW, viewH)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPos)
    }
}

@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val vert = remember { readAsset(ctx, "shaders/liquid_glass.vert") ?: GlslShaders.VERT }
    val frag = remember { readAsset(ctx, "shaders/liquid_glass.frag") ?: GlslShaders.FRAG }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val res = runCatching { NativeBridge.checkGlsl(vert, frag) }
                .getOrElse { "ERR: ${it.message}" }
            Log.d("CalculaGL", "Native GLSL check: $res")
        }
    }

    val holder = remember { arrayOfNulls<GLSurfaceView>(1) }

    Box(modifier) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize(0.5f)
                .graphicsLayer {
                    scaleX = 2f
                    scaleY = 2f
                    transformOrigin = TransformOrigin(0f, 0f)
                },
            factory = { c ->
                GLSurfaceView(c).apply {
                    setEGLContextClientVersion(2)
                    preserveEGLContextOnPause = true
                    setRenderer(LiquidGlassRenderer(vert, frag))
                    renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    holder[0] = this
                }
            }
        )
        LaunchedEffect(Unit) {
            while (isActive) {
                holder[0]?.requestRender()
                delay(41)
            }
        }
    }
}