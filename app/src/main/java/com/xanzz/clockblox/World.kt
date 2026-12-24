package com.xanzz.clockblox

import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CopyOnWriteArrayList
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

data class Part(var t: String, var x: Float, var y: Float, var z: Float, var w: Float, var h: Float, var d: Float, var c: Int)

class World : GLSurfaceView.Renderer {
    val parts = CopyOnWriteArrayList<Part>()
    val base = Part("base", 0f, -.5f, 0f, 40f, 1f, 40f, 0xff6b6f75.toInt())
    @Volatile var selected: Part? = null
    @Volatile var playing = false
    var yaw = .6f; var pitch = .7f; var dist = 28f
    var cx = 0f; var cy = 0f; var cz = 0f
    var px = 0f; var py = 0f; var pz = 0f; private var vy = 0f; private var face = 3.14f
    private var phase = 0f; private var ground = false
    @Volatile var joyX = 0f; @Volatile var joyY = 0f; @Volatile var jump = false
    var time = 0f; var won = false
    @Volatile var shot: ((android.graphics.Bitmap) -> Unit)? = null
    var onHud: (String) -> Unit = {}
    private var w = 1; private var h = 1; private var last = 0L
    private var aP = 0; private var aN = 0; private var uVP = 0; private var uM = 0; private var uC = 0
    private val vp = FloatArray(16); private val inv = FloatArray(16)
    private lateinit var cube: FloatBuffer
    private lateinit var stud: FloatBuffer

    private fun buffer(a: List<Float>) = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder())
        .asFloatBuffer().apply { put(a.toFloatArray()); position(0) }

    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
        val p = glCreateProgram()
        fun shader(type: Int, src: String) { val s = glCreateShader(type); glShaderSource(s, src); glCompileShader(s); glAttachShader(p, s) }
        shader(GL_VERTEX_SHADER, "attribute vec3 p,n;uniform mat4 vp,m;uniform vec3 c;varying vec3 col;void main(){vec3 nn=normalize((m*vec4(n,0.)).xyz);col=c*(.55+.45*max(dot(nn,normalize(vec3(.4,1.,.6))),0.));gl_Position=vp*m*vec4(p,1.);}")
        shader(GL_FRAGMENT_SHADER, "precision mediump float;varying vec3 col;void main(){gl_FragColor=vec4(col,1.);}")
        glLinkProgram(p); glUseProgram(p)
        aP = glGetAttribLocation(p, "p"); aN = glGetAttribLocation(p, "n")
        uVP = glGetUniformLocation(p, "vp"); uM = glGetUniformLocation(p, "m"); uC = glGetUniformLocation(p, "c")
        val v = ArrayList<Float>()
        for (a in 0..2) for (s in listOf(-1f, 1f)) {
            val n = FloatArray(3).also { it[a] = s }
            for ((i, j) in listOf(-1 to -1, 1 to -1, 1 to 1, -1 to -1, 1 to 1, -1 to 1)) {
                val q = FloatArray(3); q[a] = s * .5f; q[(a + 1) % 3] = i * .5f; q[(a + 2) % 3] = j * .5f
                q.forEach { v.add(it) }; n.forEach { v.add(it) }
            }
        }
        cube = buffer(v)
        val st = ArrayList<Float>()
        for (i in 0 until 10) {
            val a = i * .6283f; val b = a + .6283f
            fun add(x: Float, y: Float, z: Float, up: Boolean) { st.addAll(listOf(x * .3f, y, z * .3f, if (up) 0f else x, if (up) 1f else 0f, if (up) 0f else z)) }
            val x1 = cos(a); val z1 = sin(a); val x2 = cos(b); val z2 = sin(b)
            add(x1, 0f, z1, false); add(x2, 0f, z2, false); add(x2, .13f, z2, false)
            add(x1, 0f, z1, false); add(x2, .13f, z2, false); add(x1, .13f, z1, false)
            add(0f, .13f, 0f, true); add(x1, .13f, z1, true); add(x2, .13f, z2, true)
        }
        stud = buffer(st)
        glEnable(GL_DEPTH_TEST); glClearColor(.55f, .78f, .96f, 1f)
    }

    override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) { w = width; h = height; glViewport(0, 0, w, h) }

    private fun draw(mesh: FloatBuffer, m: FloatArray, c: Int) {
        mesh.position(0); glVertexAttribPointer(aP, 3, GL_FLOAT, false, 24, mesh); glEnableVertexAttribArray(aP)
        mesh.position(3); glVertexAttribPointer(aN, 3, GL_FLOAT, false, 24, mesh); glEnableVertexAttribArray(aN)
        glUniformMatrix4fv(uM, 1, false, m, 0)
        glUniform3f(uC, (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f)
        glDrawArrays(GL_TRIANGLES, 0, mesh.capacity() / 6)
    }

    private fun box(root: FloatArray?, x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, c: Int) {
        val m = FloatArray(16)
        if (root == null) Matrix.setIdentityM(m, 0) else root.copyInto(m)
        Matrix.translateM(m, 0, x, y, z); Matrix.scaleM(m, 0, sx, sy, sz); draw(cube, m, c)
    }

    private fun studs(p: Part) {
        val m = FloatArray(16)
        for (i in 0 until max(1, p.w.roundToInt())) for (j in 0 until max(1, p.d.roundToInt())) {
            Matrix.setIdentityM(m, 0)
            val nx = max(1, p.w.roundToInt()); val nz = max(1, p.d.roundToInt())
            Matrix.translateM(m, 0, p.x - p.w / 2 + (i + .5f) * p.w / nx, p.y + p.h / 2, p.z - p.d / 2 + (j + .5f) * p.d / nz)
            draw(stud, m, p.c)
        }
    }

    override fun onDrawFrame(g: GL10?) {
        val now = System.nanoTime()
        val dt = min((now - last) / 1e9f, .05f); last = now
        if (playing) {
            repeat(4) { step(dt / 4) }
            cx = px; cy = py + 2.3f; cz = pz
        }
        val proj = FloatArray(16); val view = FloatArray(16)
        Matrix.perspectiveM(proj, 0, if (playing) 66f else 60f, w.toFloat() / h, .1f, 300f)
        Matrix.setLookAtM(view, 0, cx + cos(pitch) * sin(yaw) * dist, cy + sin(pitch) * dist, cz + cos(pitch) * cos(yaw) * dist, cx, cy, cz, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        Matrix.invertM(inv, 0, vp, 0)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glUniformMatrix4fv(uVP, 1, false, vp, 0)
        for (p in listOf(base) + parts) {
            val c = if (p === selected) 0xff00a2ff.toInt() else p.c
            box(null, p.x, p.y, p.z, p.w, p.h, p.d, c)
            if (p.t != "finish") studs(p)
        }
        if (playing) character()
        shot?.let { done ->
            shot = null
            val buf = ByteBuffer.allocateDirect(w * h * 4)
            glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, buf)
            val raw = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            raw.copyPixelsFromBuffer(buf)
            val flip = android.graphics.Matrix().apply { postScale(1f, -1f) }
            done(android.graphics.Bitmap.createBitmap(raw, 0, 0, w, h, flip, false))
        }
    }

    private fun character() {
        val root = FloatArray(16); Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, px, py, pz); Matrix.rotateM(root, 0, face * 57.2958f, 0f, 1f, 0f)
        val swing = if (hypot(joyX, joyY) > .1f && ground) sin(phase) * 43f else 0f
        for (s in listOf(-1f, 1f)) {
            fun limb(x: Float, y: Float, angle: Float, ly: Float, c: Int) {
                val m = root.clone(); Matrix.translateM(m, 0, x, y, 0f); Matrix.rotateM(m, 0, angle, 1f, 0f, 0f)
                box(m, 0f, ly, 0f, .49f, 1f, .5f, c)
            }
            limb(s * .25f, 1f, -s * swing, -.5f, 0x23252e)
            limb(s * .75f, 1.98f, if (ground) s * swing else -160f, -.5f, 0x3d4a3f)
            box(root, s * .14f, 2.43f, .41f, .08f, .12f, .02f, 0x111111)
        }
        box(root, 0f, 1.5f, 0f, 1f, 1f, .5f, 0x3d4a3f)
        val head = root.clone(); Matrix.translateM(head, 0, 0f, 2.02f, 0f); Matrix.scaleM(head, 0, 1.35f, 5.4f, 1.35f); draw(stud, head, 0xf2d3b1)
        box(root, 0f, 2.22f, .41f, .24f, .05f, .02f, 0x111111)
        box(root, 0f, 2.73f, -.03f, .9f, .22f, .9f, 0x1c1c22)
        box(root, 0f, 2.45f, -.4f, .88f, .6f, .16f, 0x1c1c22)
        for (s in listOf(-.43f, .43f)) box(root, s, 2.5f, -.08f, .12f, .46f, .6f, 0x1c1c22)
        for (i in 0 until 11) { val g = i * 2.4f; val r = .12f + i % 3 * .12f; box(root, sin(g) * r, 2.9f, cos(g) * r, .2f, .3f, .2f, 0x1c1c22) }
    }

    fun respawn() {
        val s = parts.firstOrNull { it.t == "spawn" }
        px = s?.x ?: 0f; py = s?.let { it.y + it.h / 2 + .05f } ?: 12f; pz = s?.z ?: 0f
        vy = 0f; time = 0f; won = false
    }

    private fun hits() = (listOf(base) + parts).filter {
        abs(px - it.x) < it.w / 2 + .4f && abs(pz - it.z) < it.d / 2 + .4f && py < it.y + it.h / 2 - 1e-4f && py + 2.7f > it.y - it.h / 2 + 1e-4f
    }

    private fun step(dt: Float) {
        var dead = false
        fun touch(p: Part) { if (p.t == "lava") dead = true; if (p.t == "finish") won = true }
        val vx = (-sin(yaw) * joyY + cos(yaw) * joyX) * 7
        val vz = (-cos(yaw) * joyY - sin(yaw) * joyX) * 7
        if (hypot(vx, vz) > .2f) { face = atan2(vx, vz); phase += dt * 11 }
        if (jump && ground) { vy = 11f; ground = false }
        fun move(dx: Float, dz: Float) {
            val ox = px; val oz = pz; px += dx; pz += dz
            val hit = hits(); if (hit.isEmpty()) return
            hit.forEach(::touch)
            val top = hit.maxOf { it.y + it.h / 2 }
            val oy = py
            if (ground && top - py <= .6f) { py = top; if (hits().isEmpty()) return }
            py = oy; px = ox; pz = oz
        }
        move(vx * dt, 0f); move(0f, vz * dt)
        vy = max(vy - 30 * dt, -40f); py += vy * dt; ground = false
        val hit = hits()
        if (hit.isNotEmpty()) {
            hit.forEach(::touch)
            if (vy <= 0) {
                py = hit.maxOf { it.y + it.h / 2 }; ground = true; vy = 0f
                if (hit.any { it.t == "jumppad" }) { vy = 20f; ground = false }
            } else { py = hit.minOf { it.y - it.h / 2 } - 2.7f; vy = 0f }
        }
        if (!won) time += dt
        if (dead || py < -25) respawn()
        onHud(if (won) "FINISH! %.1f detik".format(time) else "%.1f".format(time))
    }

    /** Sinar dari titik layar: mengembalikan part, titik kena, sumbu, arah. */
    fun pick(sx: Float, sy: Float): Hit? {
        fun un(z: Float): FloatArray {
            val o = FloatArray(4)
            Matrix.multiplyMV(o, 0, inv, 0, floatArrayOf(sx / w * 2 - 1, 1 - sy / h * 2, z, 1f), 0)
            return floatArrayOf(o[0] / o[3], o[1] / o[3], o[2] / o[3])
        }
        val e = un(-1f); val f = un(1f); val d = FloatArray(3) { f[it] - e[it] }
        var best: Hit? = null; var bestT = Float.MAX_VALUE
        for (p in listOf(base) + parts) {
            val c = floatArrayOf(p.x, p.y, p.z); val s = floatArrayOf(p.w, p.h, p.d)
            var t0 = 0f; var t1 = Float.MAX_VALUE; var axis = -1
            for (i in 0..2) {
                val a = (c[i] - s[i] / 2 - e[i]) / d[i]; val b = (c[i] + s[i] / 2 - e[i]) / d[i]
                if (min(a, b) > t0) { t0 = min(a, b); axis = i }
                t1 = min(t1, max(a, b))
            }
            if (t0 <= t1 && axis >= 0 && t0 < bestT) {
                bestT = t0
                best = Hit(p, FloatArray(3) { e[it] + d[it] * t0 }, axis, if (d[axis] > 0) -1f else 1f)
            }
        }
        return best
    }
    class Hit(val part: Part, val point: FloatArray, val axis: Int, val sign: Float)
}
