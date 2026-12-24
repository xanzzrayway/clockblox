package com.xanzz.clockblox

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val world = World()
    private var gl: GLSurfaceView? = null
    private var screen = "home"
    private var testing = false
    private var tool = 0
    private var type = 0
    private var color = 1
    private var editing = ""
    private val undo = ArrayList<List<Part>>()
    private val types = listOf("block", "floor", "wall", "spawn", "lava", "jumppad", "finish")
    private val names = listOf("Balok", "Lantai", "Tembok", "Spawn", "Lava", "Trampolin", "Finish")
    private val sizes = listOf(floatArrayOf(2f, 2f, 2f), floatArrayOf(4f, .5f, 4f), floatArrayOf(4f, 3f, 1f), floatArrayOf(3f, .5f, 3f), floatArrayOf(4f, .5f, 4f), floatArrayOf(2f, .5f, 2f), floatArrayOf(3f, .5f, 3f))
    private val fixed = mapOf("spawn" to "#2fbf71", "lava" to "#ff4a1c", "jumppad" to "#ffd21f", "finish" to "#22b8ff")
    private val colors = listOf("#a3a7b3", "#e5484d", "#f08c2e", "#f2d33b", "#46b35a", "#2f8ff0", "#7b52e8", "#e86bb5", "#8a5a3b", "#f4f4f4", "#2b2d36")
    private val prefs by lazy { getSharedPreferences("clockblox", MODE_PRIVATE) }

    override fun onCreate(b: Bundle?) { super.onCreate(b); home() }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun button(text: String, click: (Button) -> Unit) = Button(this).apply {
        this.text = text; isAllCaps = false; setTextColor(Color.WHITE); setBackgroundColor(Color.BLACK)
        setOnClickListener { click(this) }
    }
    private fun gap() = LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }

    private fun games() = JSONArray(prefs.getString("games", "[]"))
    private fun encode(list: List<Part>) = JSONArray(list.map { JSONObject().put("t", it.t).put("x", it.x).put("y", it.y).put("z", it.z).put("w", it.w).put("h", it.h).put("d", it.d).put("c", it.c) })
    private fun load(a: JSONArray) {
        world.parts.clear()
        for (i in 0 until a.length()) a.getJSONObject(i).let { o ->
            fun f(k: String) = o.getDouble(k).toFloat()
            world.parts.add(Part(o.getString("t"), f("x"), f("y"), f("z"), f("w"), f("h"), f("d"), o.getInt("c")))
        }
    }

    private fun home() {
        screen = "home"; gl?.onPause(); gl = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(32), dp(16), dp(16)) }
        col.addView(TextView(this).apply { text = "CLOCKBLOX"; textSize = 26f; setTypeface(null, 1); setTextColor(Color.BLACK) })
        col.addView(button("+ Game baru") {
            editing = ""; world.parts.clear(); world.parts.add(Part("spawn", .5f, .25f, 6.5f, 3f, .5f, 3f, Color.parseColor("#2fbf71"))); studio(true)
        }, gap())
        val all = games()
        if (all.length() == 0) col.addView(TextView(this).apply { text = "Belum ada game. Jadilah yang pertama bikin!" })
        for (i in all.length() - 1 downTo 0) {
            val g = all.getJSONObject(i); val name = g.getString("name")
            col.addView(button(name) {
                AlertDialog.Builder(this).setTitle(name).setItems(arrayOf("Main", "Edit di Studio", "Hapus")) { _, k ->
                    load(g.getJSONArray("parts")); editing = name
                    when (k) {
                        0 -> { testing = false; studio(true); play() }
                        1 -> studio(true)
                        else -> AlertDialog.Builder(this).setMessage("Hapus game ini?").setNegativeButton("Batal", null)
                            .setPositiveButton("Ya") { _, _ -> all.remove(i); prefs.edit().putString("games", all.toString()).apply(); home() }.show()
                    }
                }.show()
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.WHITE); addView(col) })
    }

    private fun attach(vararg overlays: View) {
        val root = FrameLayout(this)
        gl?.onPause()
        gl = GLSurfaceView(this).apply { setEGLContextClientVersion(2); setRenderer(world) }
        root.addView(gl)
        overlays.forEach { root.addView(it) }
        setContentView(root)
    }

    private fun studio(fresh: Boolean) {
        screen = "studio"; world.playing = false; world.selected = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        if (fresh) { undo.clear(); tool = 0; world.yaw = .6f; world.pitch = .7f; world.dist = 28f; world.cx = 0f; world.cy = 0f; world.cz = 0f }
        fun row(vararg b: Button) = HorizontalScrollView(this).apply {
            addView(LinearLayout(context).apply { b.forEach { addView(it, gap()) } })
        }
        val tools = listOf("Pasang", "Pilih", "Hapus")
        val top = row(
            button("Keluar") { confirmExit() },
            button("Alat: ${tools[tool]}") { tool = (tool + 1) % 3; world.selected = null; it.text = "Alat: ${tools[tool]}" },
            button(names[type]) { type = (type + 1) % types.size; it.text = names[type]; tool = 0 },
            button("Warna") { color = (color + 1) % colors.size; it.setBackgroundColor(Color.parseColor(colors[color])); world.selected?.let { p -> snap(); p.c = Color.parseColor(colors[color]) } },
            button("Undo") { undo.removeLastOrNull()?.let { u -> world.selected = null; world.parts.clear(); world.parts.addAll(u) } },
            button("Play") { testing = true; play() },
            button("Simpan") { save() })
        fun nudge(label: String, f: (Part) -> Unit) = button(label) {
            val p = world.selected
            if (p == null) toast("Pilih part dulu") else { snap(); f(p) }
        }
        fun size(v: Float, delta: Float) = (v + delta).coerceIn(.5f, 30f)
        val bottom = row(
            nudge("X-") { it.x -= .5f }, nudge("X+") { it.x += .5f }, nudge("Y-") { it.y -= .5f }, nudge("Y+") { it.y += .5f },
            nudge("Z-") { it.z -= .5f }, nudge("Z+") { it.z += .5f },
            nudge("Lebar-") { it.w = size(it.w, -1f) }, nudge("Lebar+") { it.w = size(it.w, 1f) },
            nudge("Tinggi-") { it.h = size(it.h, -1f) }, nudge("Tinggi+") { it.h = size(it.h, 1f) },
            nudge("Panjang-") { it.d = size(it.d, -1f) }, nudge("Panjang+") { it.d = size(it.d, 1f) },
            nudge("Putar") { val t = it.w; it.w = it.d; it.d = t },
            nudge("Duplikat") { if (world.parts.size < 1500) { val n = it.copy(x = it.x + it.w); world.parts.add(n); world.selected = n } })
        bottom.layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        top.layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        attach(Touch(this, world, ::tap), top, bottom)
    }

    private fun snap() { undo.add(world.parts.map { it.copy() }); if (undo.size > 40) undo.removeAt(0) }

    private fun tap(x: Float, y: Float) {
        val hit = world.pick(x, y) ?: return
        if (tool == 0) {
            if (world.parts.size >= 1500) return toast("Batas 1500 benda")
            val s = sizes[type]
            val c = FloatArray(3) { i ->
                val v = hit.point[i]
                if (i == hit.axis) v + hit.sign * s[i] / 2
                else { val step = if (i == 1) 2f else 1f; ((v - s[i] / 2) * step).roundToInt() / step + s[i] / 2 }
            }
            snap()
            world.parts.add(Part(types[type], c[0], c[1], c[2], s[0], s[1], s[2], Color.parseColor(fixed[types[type]] ?: colors[color])))
        } else if (hit.part === world.base) world.selected = null
        else if (tool == 2) { snap(); world.parts.remove(hit.part) }
        else world.selected = hit.part
    }

    private fun save() {
        val input = EditText(this).apply { hint = "Nama game"; setText(editing); maxLines = 1 }
        AlertDialog.Builder(this).setTitle("Simpan game").setView(input).setNegativeButton("Batal", null)
            .setPositiveButton("Simpan") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton toast("Isi nama game dulu")
                val all = games()
                for (i in all.length() - 1 downTo 0) all.getJSONObject(i).getString("name").let { if (it == name || it == editing) all.remove(i) }
                all.put(JSONObject().put("name", name).put("parts", encode(world.parts)))
                prefs.edit().putString("games", all.toString()).apply()
                editing = name; toast("Tersimpan")
            }.show()
    }

    private fun play() {
        screen = "play"; world.selected = null
        world.yaw = 0f; world.pitch = .35f; world.dist = 11f
        world.respawn(); world.playing = true
        val hud = TextView(this).apply { textSize = 20f; setTextColor(Color.WHITE); setBackgroundColor(0x99000000.toInt()); setPadding(dp(12), dp(6), dp(12), dp(6)) }
        world.onHud = { s -> hud.post { if (hud.text.toString() != s) hud.text = s } }
        val bar = LinearLayout(this).apply {
            addView(button("Keluar") { onBackPressed() }, gap())
            addView(button("Reset") { world.respawn() }, gap())
            addView(hud, gap())
            layoutParams = FrameLayout.LayoutParams(-2, -2, Gravity.TOP)
        }
        attach(Touch(this, world) { _, _ -> }, bar)
    }

    private fun confirmExit() {
        AlertDialog.Builder(this).setMessage("Keluar? Perubahan yang belum disimpan hilang.")
            .setNegativeButton("Batal", null).setPositiveButton("Keluar") { _, _ -> home() }.show()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            screen == "play" && testing -> { testing = false; world.playing = false; world.cx = 0f; world.cy = 0f; world.cz = 0f; world.dist = 28f; world.pitch = .7f; studio(false) }
            screen == "play" -> home()
            screen == "studio" -> confirmExit()
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    override fun onPause() { super.onPause(); gl?.onPause() }
    override fun onResume() { super.onResume(); gl?.onResume() }
}
