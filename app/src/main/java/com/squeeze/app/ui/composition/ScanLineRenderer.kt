package com.squeeze.app.ui.composition

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Where the coach stands in the view, in pixels, and what of him the line has read. */
internal class ScanLineFrame(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    /** Where the coach fades out at the foot, as fractions of the clip's height. */
    val fadeFrom: Float,
    val fadeTo: Float,
)

/**
 * How brightly each muscle group is coloured, 0 to 1: shoulders, chest, arms, abs, back width, legs,
 * the order they are in the zones picture (see design/coach/zones.py).
 */
internal class ZoneLight(val strong: FloatArray = FloatArray(6), val build: FloatArray = FloatArray(6))

/**
 * Another body for the coach to wear, in the terms of [com.squeeze.core.motion.StageBody], with where
 * he stands in the clip in its pixels. [covered] is his picture with the muscles' lines smoothed over.
 */
internal class ClipShape(
    val softness: Float, val build: Float, val cover: Float,
    val crown: Float, val tall: Float, val middle: Float,
    @param:DrawableRes val covered: Int?,
)

/**
 * Plays a coach clip through a small shader: a hologram below the line of light, the coach himself
 * above it, his strong and developing muscles in their colours, and nothing at all around him.
 *
 * The clip holds the picture on its left, then the coach's outline, then a small blurred outline,
 * because phone video has no transparency of its own. The player, its callbacks and the drawing all live
 * on one thread, so nothing here needs a lock.
 */
internal class ScanLineRenderer(
    context: Context,
    @param:RawRes private val clip: Int,
    @param:DrawableRes private val zones: Int,
    @param:DrawableRes private val covered: Int?,
    private val onFirstFrame: () -> Unit,
    private val onFailed: () -> Unit,
) : TextureView.SurfaceTextureListener {
    private val app = context.applicationContext
    private val main = Handler(android.os.Looper.getMainLooper())
    private val thread = HandlerThread("scan-line").apply { start() }
    private val gl = Handler(thread.looper)

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var input: SurfaceTexture? = null
    private var inputSurface: Surface? = null
    private var player: MediaPlayer? = null
    private var prepared = false
    private var playing = true
    private var drawn = false
    private var hasFrame = false

    /**
     * True from handing the view a picture until it has shown it, and whether anything changed
     * meanwhile. Only one picture is ever on its way. A view that is off the screen takes none, and
     * handing it more would leave this thread stuck inside the graphics driver, whose lock the rest
     * of the app needs to draw: the whole app would stop answering.
     */
    private var waiting = false
    private var late = false
    private var width = 0
    private var height = 0
    private var shrink = 1f
    private val matrix = FloatArray(16)

    /** One triangle larger than the view, which covers it all. Read again at every draw. */
    private val corners = ByteBuffer.allocateDirect(6 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f))
        position(0)
    }

    @Volatile private var frame: ScanLineFrame? = null
    @Volatile private var line = 0f
    @Volatile private var glow = 0f
    @Volatile private var light = ZoneLight()
    @Volatile private var shape: ClipShape? = null

    /** Moves the line of light: [line] down the clip from 0 to 1, [glow] its brightness. */
    fun show(frame: ScanLineFrame, line: Float, glow: Float, light: ZoneLight, shape: ClipShape? = null) {
        this.frame = frame
        this.line = line
        this.glow = glow
        this.light = light
        this.shape = shape
        gl.removeCallbacks(redraw)
        gl.post(redraw)
    }

    fun play(on: Boolean) {
        gl.post {
            playing = on
            if (prepared) runCatching { if (on) player?.start() else player?.pause() }
        }
    }

    fun release() {
        gl.post { tearDown() }
        thread.quitSafely()
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        sized(texture, width, height)
        gl.post {
            runCatching { setUp(texture) }.onFailure {
                tearDown()
                main.post(onFailed)
            }
        }
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
        sized(texture, width, height)
        gl.post(redraw)
    }

    /** The clip has no detail past [DENSITY], so a sharper screen is drawn at that and scaled up. */
    private fun sized(texture: SurfaceTexture, width: Int, height: Int) {
        val shrink = (DENSITY / app.resources.displayMetrics.density).coerceAtMost(1f)
        val w = (width * shrink).toInt().coerceAtLeast(1)
        val h = (height * shrink).toInt().coerceAtLeast(1)
        texture.setDefaultBufferSize(w, h)
        gl.post {
            this.width = w
            this.height = h
            this.shrink = shrink
        }
    }

    // Kept until the drawing thread has let go of it, then released there.
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        val queued = gl.post {
            tearDown()
            texture.release()
        }
        return !queued
    }

    // Called while the view is being drawn, just before the last picture is taken from the queue.
    // One more turn of the main thread and it has been, so there is room for the next.
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
        main.post { gl.post(shown) }
    }

    private val shown = Runnable {
        waiting = false
        if (late) draw()
    }

    private val redraw = Runnable { draw() }

    private fun setUp(texture: SurfaceTexture) {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val wanted = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE,
        )
        check(EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0) && count[0] > 0) { "eglChooseConfig" }
        eglContext = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
        window = EGL14.eglCreateWindowSurface(display, configs[0], texture, intArrayOf(EGL14.EGL_NONE), 0)
        check(window != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface" }
        check(EGL14.eglMakeCurrent(display, window, window, eglContext)) { "eglMakeCurrent" }

        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, VERTEX))
        GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
        GLES20.glLinkProgram(program)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        check(linked[0] != 0) { GLES20.glGetProgramInfoLog(program) }
        GLES20.glUseProgram(program)
        val q = GLES20.glGetAttribLocation(program, "q")
        GLES20.glEnableVertexAttribArray(q)
        GLES20.glVertexAttribPointer(q, 2, GLES20.GL_FLOAT, false, 0, corners)

        val names = IntArray(1)
        GLES20.glGenTextures(1, names, 0)
        val target = GLES11Ext.GL_TEXTURE_EXTERNAL_OES
        GLES20.glBindTexture(target, names[0])
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        setUpPicture(GLES20.GL_TEXTURE1, zones)
        covered?.let { setUpPicture(GLES20.GL_TEXTURE2, it) }
        GLES20.glUniform1i(at("v"), 0)
        GLES20.glUniform1i(at("zones"), 1)
        GLES20.glUniform1i(at("covered"), if (covered != null) 2 else 1)
        val video = SurfaceTexture(names[0])
        input = video
        video.setOnFrameAvailableListener({
            // A frame can still be queued when the view has just gone.
            if (input === it) {
                runCatching {
                    it.updateTexImage()
                    it.getTransformMatrix(matrix)
                    hasFrame = true
                }
                draw()
            }
        }, gl)
        val surface = Surface(video)
        inputSurface = surface

        // Made on this thread, so its callbacks arrive here too.
        val media = MediaPlayer()
        player = media
        app.resources.openRawResourceFd(clip).use { media.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        media.isLooping = true
        media.setVolume(0f, 0f)
        media.setSurface(surface)
        media.setOnPreparedListener {
            prepared = true
            if (playing) runCatching { it.start() }
        }
        media.setOnErrorListener { _, _, _ ->
            main.post(onFailed)
            true
        }
        media.prepareAsync()
    }

    /** A picture on a texture of its own. The clip stays on the first, which is left active. */
    private fun setUpPicture(unit: Int, @DrawableRes drawable: Int) {
        val picture = checkNotNull(BitmapFactory.decodeResource(app.resources, drawable, BitmapFactory.Options().apply { inScaled = false })) { "picture" }
        val names = IntArray(1)
        GLES20.glGenTextures(1, names, 0)
        GLES20.glActiveTexture(unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, names[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, picture, 0)
        picture.recycle()
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    private fun compile(kind: Int, source: String): Int {
        val shader = GLES20.glCreateShader(kind)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { GLES20.glGetShaderInfoLog(shader) }
        return shader
    }

    private fun at(name: String) = GLES20.glGetUniformLocation(program, name)

    private fun draw() {
        val f = frame ?: return
        if (!hasFrame || window == EGL14.EGL_NO_SURFACE || width == 0 || height == 0) return
        late = waiting
        if (waiting) return
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUniformMatrix4fv(at("m"), 1, false, matrix, 0)
        GLES20.glUniform1f(at("tall"), height.toFloat())
        GLES20.glUniform4f(at("box"), f.left * shrink, f.top * shrink, f.width * shrink, f.height * shrink)
        GLES20.glUniform2f(at("fade"), f.fadeFrom, f.fadeTo)
        GLES20.glUniform1f(at("sy"), line)
        GLES20.glUniform1f(at("glow"), glow)
        val lit = light
        GLES20.glUniform3fv(at("strong"), 2, lit.strong, 0)
        GLES20.glUniform3fv(at("build"), 2, lit.build, 0)
        val worn = shape
        GLES20.glUniform3f(at("body"), worn?.softness ?: 0f, worn?.build ?: 0f, if (covered == null) 0f else worn?.cover ?: 0f)
        GLES20.glUniform3f(at("stands"), worn?.crown ?: 0f, worn?.tall ?: 1f, worn?.middle ?: 0f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        if (!EGL14.eglSwapBuffers(display, window)) return
        waiting = true
        if (!drawn) {
            drawn = true
            main.post(onFirstFrame)
        }
    }

    private fun tearDown() {
        runCatching { player?.release() }
        player = null
        prepared = false
        hasFrame = false
        waiting = false
        late = false
        inputSurface?.release()
        inputSurface = null
        input?.release()
        input = null
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
            // The display is shared with the rest of the app's drawing, so it is left running.
            EGL14.eglReleaseThread()
        }
        window = EGL14.EGL_NO_SURFACE
        eglContext = EGL14.EGL_NO_CONTEXT
        display = EGL14.EGL_NO_DISPLAY
    }

    private companion object {
        const val DENSITY = 2.5f

        const val VERTEX = """attribute vec2 q; void main() { gl_Position = vec4(q, 0.0, 1.0); }"""

        val FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision highp float;
            uniform samplerExternalOES v;
            uniform mat4 m;
            uniform float tall, sy, glow;
            uniform vec2 fade;
            uniform vec4 box;
            uniform sampler2D zones;
            uniform vec3 strong[2];
            uniform vec3 build[2];
            uniform sampler2D covered;
            uniform vec3 body, stands;
            vec3 clip(float x, float y) { return texture2D(v, (m * vec4(x, 1.0 - y, 0.0, 1.0)).xy).rgb; }
            float outline(vec2 p) {
              if (p.x < 0.0 || p.x > 1.0 || p.y < 0.0 || p.y > 1.0) return 0.0;
              return clip((720.0 + clamp(p.x, 0.004, 0.996) * 720.0) / 1632.0, p.y).r;
            }
            // A muscle in its colour: his own light and shade stay, with a brighter edge round it.
            vec3 tint(vec3 o, vec3 colour, float amount, float l) {
              return o * (1.0 - 0.72 * amount) + colour * ((0.24 + l * 0.95) * 0.72 * amount + amount * (1.0 - amount) * 0.64);
            }
            float bell(float y, float at, float wide) { float t = (y - at) / wide; return exp(-t * t); }
            // Where this place is on the coach before he takes the other shape: StageFrame.across
            // turned round, by closing in on it.
            float before(vec2 p) {
              float y = (p.y * 1280.0 - stands.x) / stands.y * 1000.0;
              float x = (p.x * 720.0 - stands.z) / stands.y * 1000.0;
              float to = abs(x);
              float trunk = body.x * (0.13 * bell(y, 470.0, 105.0) + 0.09 * bell(y, 600.0, 120.0) + 0.035)
                + body.y * (0.11 * bell(y, 280.0, 85.0) + 0.05 * smoothstep(600.0, 700.0, y));
              float hangs = smoothstep(230.0, 310.0, y);
              float low = 0.0;
              float high = to * 2.0 + 60.0;
              for (int i = 0; i < 12; i++) {
                float at = (low + high) * 0.5;
                float arm = smoothstep(118.0, 163.0, at) * hangs;
                float moved = body.x * 20.0 + body.y * 15.0 + (at - 165.0) * body.y * 0.2;
                if (at + at * trunk * (1.0 - arm) + moved * arm < to) low = at; else high = at;
              }
              return (sign(x) * (low + high) * 0.5 * stands.y / 1000.0 + stands.z) / 720.0;
            }
            float most(vec3 a, vec3 b) { vec3 m = max(a, b); return max(m.x, max(m.y, m.z)); }
            void main() {
              vec2 p = (vec2(gl_FragCoord.x, tall - gl_FragCoord.y) - box.xy) / box.zw;
              if (abs(body.x) + abs(body.y) > 0.001) p.x = before(p);
              float cut = 1.0 - smoothstep(fade.x, fade.y, p.y);
              float a = outline(p) * cut;
              // The outline blurred: the light round him, and the rim inside his edge. It comes ready
              // made in the clip, 192 by 320 at the top right, so a slow phone reads it once.
              float soft = p.x < -0.09 || p.x > 1.09 ? 0.0
                : clip((1440.0 + (p.x + 0.1) / 1.2 * 192.0) / 1632.0, clamp(p.y, 0.004, 0.996) * 0.25).r * cut;
              vec3 c = p.x < 0.0 || p.x > 1.0 ? vec3(0.0) : clip(clamp(p.x, 0.004, 0.996) * 720.0 / 1632.0, p.y);
              float l = dot(c, vec3(0.3, 0.59, 0.11));
              // The line wraps round the body.
              float bend = 0.22 * (p.x - 0.5) * (p.x - 0.5);
              float d = p.y - sy + bend;
              float done = 1.0 - smoothstep(-0.004, 0.004, d);
              float rim = clamp((1.0 - soft) * 1.7, 0.0, 1.0);
              vec3 real = c * vec3(0.93, 0.98, 1.08);
              real = mix(real, real * real * (3.0 - 2.0 * real), 0.35);
              real += vec3(0.10, 0.34, 0.95) * rim * rim * 0.95;
              if (body.z > 0.0) real = mix(real, texture2D(covered, clamp(p, 0.004, 0.996)).rgb, body.z * step(290.0, p.y * 1280.0) * step(p.y * 1280.0, 716.0));
              float ring = smoothstep(0.62, 1.0, sin((p.y + bend * 0.9 - l * 0.012) * 640.0));
              vec3 holo = vec3(0.010, 0.035, 0.12) + vec3(0.06, 0.26, 0.95) * pow(max(l, 0.0001), 0.75) * 0.75
                + vec3(0.10, 0.40, 1.0) * ring * 0.20 + vec3(0.2, 0.6, 1.0) * rim * 0.75;
              vec2 z = vec2(clamp(p.x, 0.004, 0.996) * 0.5, clamp(p.y, 0.002, 0.998));
              vec3 upper = texture2D(zones, z).rgb;
              vec3 lower = texture2D(zones, z + vec2(0.5, 0.0)).rgb;
              real = tint(real, vec3(0.16, 0.92, 0.52), most(upper * strong[0], lower * strong[1]), l);
              real = tint(real, vec3(1.0, 0.30, 0.20), most(upper * build[0], lower * build[1]), l);
              vec3 o = mix(holo, real, done);
              float h = d / 0.0032;
              o += vec3(0.55, 0.85, 1.0) * exp(-h * h) * 1.35 * glow
                + vec3(0.08, 0.36, 1.0) * exp(-abs(d) * 26.0) * 0.75 * glow * (0.45 + l);
              // The line runs on past the body, thin and fading.
              float ty = (p.y - sy) / 0.0022;
              float tx = (p.x - 0.5) / 0.42;
              vec3 halo = vec3(0.25, 0.6, 1.0) * exp(-ty * ty) * exp(-tx * tx) * glow * 0.8 + vec3(0.04, 0.18, 0.62) * soft * 0.9;
              o = clamp(o, 0.0, 1.0) * a + halo * (1.0 - a);
              gl_FragColor = vec4(o, max(a, max(o.r, max(o.g, o.b))));
            }
        """.trimIndent()
    }
}
