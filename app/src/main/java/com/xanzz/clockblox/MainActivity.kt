package com.xanzz.clockblox

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import java.io.File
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

    private val ink = Color.parseColor("#1f2128")
    private val mut = Color.parseColor("#5d616c")
    private val soft = Color.parseColor("#e8e9ee")
    private val acc = Color.parseColor("#6c3cf0")
    private var tab = "home"
    private var studioTab = "home"
    private var refresh: () -> Unit = {}

    private fun shape(fill: Int, r: Int, line: Int = 0) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(r).toFloat(); if (line != 0) setStroke(dp(2), line) }
    private fun text(s: String, size: Float, c: Int = ink, bold: Boolean = false) = TextView(this).apply { text = s; textSize = size; setTextColor(c); if (bold) setTypeface(null, 1) }
    private fun icon(n: String, c: Int = ink) = getDrawable(resources.getIdentifier("i_$n", "drawable", packageName))!!.mutate().apply { setTint(c); setBounds(0, 0, dp(22), dp(22)) }
    private fun ib(n: String, c: Int = ink, click: () -> Unit) = ImageView(this).apply { setImageDrawable(icon(n, c)); setPadding(dp(8), dp(8), dp(8), dp(8)); setOnClickListener { click() } }
    private fun line(vararg v: View) = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; v.forEach { addView(it) } }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun wide(top: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

    private fun newGame() { editing = ""; world.parts.clear(); world.parts.add(Part("spawn", .5f, .25f, 6.5f, 3f, .5f, 3f, Color.parseColor("#2fbf71"))); studio(true) }

    private fun open(g: JSONObject) {
        val name = g.getString("name")
        AlertDialog.Builder(this).setTitle(name).setItems(arrayOf("Main", "Edit di Studio", "Hapus game")) { _, k ->
            load(g.getJSONArray("parts")); editing = name
            when (k) {
                0 -> { testing = false; studio(true); play() }
                1 -> studio(true)
                else -> { val a = games(); for (i in a.length() - 1 downTo 0) if (a.getJSONObject(i).getString("name") == name) a.remove(i); prefs.edit().putString("games", a.toString()).apply(); home() }
            }
        }.show()
    }

    private fun home() {
        screen = "home"; gl?.onPause(); gl = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val user = prefs.getString("name", "BidzQwerty")!!
        val root = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        val main = column()
        val logo = text("CLOCKBLOX", 22f, ink, true).apply { setPadding(dp(6), 0, 0, 0) }
        val top = line(ib("menu") { drawer(root) }, ImageView(this).apply { setImageResource(R.drawable.clk) }.also { it.layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)) }, logo)
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(ib("search") { toast("Segera hadir") }); top.addView(ib("bell") { toast("Belum ada notifikasi") })
        top.setPadding(dp(8), dp(30), dp(8), dp(6)); main.addView(top)
        val page = column().apply { setPadding(dp(14), 0, dp(14), dp(20)) }
        fun title(s: String) = page.addView(text(s, 19f, ink, true), wide(18))
        val all = games()
        if (tab == "home") {
            val ava = View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xffd9f0d0.toInt(), 0xffe8defa.toInt())).apply { shape = GradientDrawable.OVAL } }
            ava.layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
            page.addView(line(ava, text(user, 20f, ink, true).apply { setPadding(dp(14), 0, 0, 0) }), wide(6))
            title("Teman (0)")
            page.addView(text("+", 32f, mut).apply { gravity = Gravity.CENTER; background = shape(soft, 36); setOnClickListener { toast("Fitur teman butuh server online (segera)") } }, LinearLayout.LayoutParams(dp(72), dp(72)).apply { topMargin = dp(10) })
            page.addView(text("Tambah", 13f, mut), wide(6))
        }
        if (tab == "chat") { title("Chat"); page.addView(empty("Belum ada obrolan. Chat online menyusul kalau sudah ada server.", false), wide(10)) }
        else if (tab == "avatar") { title("Avatar"); page.addView(empty("Kustomisasi avatar segera hadir.", false), wide(10)) }
        else {
            title(if (tab == "top") "Teratas" else if (tab == "mine") "Studio" else "Direkomendasikan untukmu")
            if (tab == "mine") page.addView(pill("+ Game baru", acc) { newGame() }, wide(10))
            if (all.length() == 0) page.addView(empty("Belum ada game. Jadilah yang pertama bikin!", true), wide(10))
            for (i in all.length() - 1 downTo 0) {
                val g = all.getJSONObject(i); val name = g.getString("name")
                val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = shape(soft, 10); clipToOutline = true; setImageBitmap(BitmapFactory.decodeFile(thumb(name).path)) }
                val card = column().apply { addView(img, LinearLayout.LayoutParams(-1, dp(180))); addView(text(name, 14f, ink, true), wide(6)); setOnClickListener { open(g) } }
                page.addView(card, wide(14))
            }
        }
        main.addView(ScrollView(this).apply { addView(page) }, LinearLayout.LayoutParams(-1, 0, 1f))
        main.addView(View(this).apply { setBackgroundColor(soft) }, LinearLayout.LayoutParams(-1, dp(1)))
        val nav = LinearLayout(this)
        for ((k, n, i) in listOf(Triple("home", "Beranda", "home"), Triple("top", "Teratas", "top"), Triple("avatar", "Avatar", "friends"), Triple("chat", "Chat", "chat"))) {
            val c = if (tab == k) ink else mut
            val b = column().apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(10)); setOnClickListener { tab = k; home() } }
            b.addView(ImageView(this).apply { setImageDrawable(icon(i, c)) }); b.addView(text(n, 12f, c, tab == k))
            nav.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
        }
        main.addView(nav); root.addView(main); setContentView(root)
    }

    private fun pill(s: String, fill: Int, click: () -> Unit) = text(s, 14f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = shape(Color.BLACK, 8); setPadding(dp(16), dp(10), dp(16), dp(10)); setOnClickListener { click() } }
    private fun empty(s: String, make: Boolean) = column().apply {
        gravity = Gravity.CENTER; setPadding(dp(16), dp(36), dp(16), dp(36))
        background = shape(Color.WHITE, 14).apply { setStroke(dp(2), 0xffd3d5dd.toInt(), dp(6).toFloat(), dp(4).toFloat()) }
        addView(text(s, 14f, mut).apply { gravity = Gravity.CENTER })
        if (make) addView(pill("Buat game di Studio", acc) { newGame() }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14) })
    }

    private fun drawer(root: FrameLayout) {
        val shade = View(this).apply { setBackgroundColor(0x77000000) }
        val d = column().apply { setBackgroundColor(Color.WHITE); setPadding(dp(16), dp(40), dp(16), dp(20)); isClickable = true }
        fun close() { root.removeView(shade); root.removeView(d.parent as View) }
        shade.setOnClickListener { close() }
        d.addView(text(prefs.getString("name", "BidzQwerty")!!, 20f, ink, true), wide())
        for ((i, n) in listOf("fav" to "Favorit", "recent" to "Lanjutkan Bermain", "studio" to "Studio", "friends" to "Teman", "group" to "Komunitas", "bag" to "Inventaris", "gear" to "Pengaturan", "help" to "Bantuan & Keamanan")) {
            val t = text(n, 16f, ink, true).apply { setCompoundDrawables(icon(i), null, null, null); compoundDrawablePadding = dp(16); setPadding(dp(6), dp(13), dp(6), dp(13)) }
            t.setOnClickListener {
                close()
                when (i) {
                    "studio" -> { tab = "mine"; home() }
                    "gear" -> { val e = EditText(this).apply { setText(prefs.getString("name", "BidzQwerty")) }
                        AlertDialog.Builder(this).setTitle("Nama pemain").setView(e).setPositiveButton("Simpan") { _, _ -> prefs.edit().putString("name", e.text.toString().trim()).apply(); home() }.show() }
                    else -> toast("Segera hadir")
                }
            }
            d.addView(t, wide())
        }
        root.addView(shade)
        root.addView(ScrollView(this).apply { setBackgroundColor(Color.WHITE); isFillViewport = true; addView(d) }, FrameLayout.LayoutParams(dp(300), -1))
    }

    private fun thumb(name: String) = File(filesDir, "t${name.hashCode()}.jpg")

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
        val bar = column().apply { setBackgroundColor(0xff2e2e2e.toInt()); isClickable = true }
        val side = column().apply { setPadding(dp(8), dp(4), dp(8), dp(12)) }
        val panel = ScrollView(this).apply { setBackgroundColor(0xff2e2e2e.toInt()); addView(side) }
        fun key(s: String, on: Boolean = false, click: () -> Unit) = text(s, 12f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = shape(Color.BLACK, 6, if (on) 0xff00a2ff.toInt() else 0xff444444.toInt()); setPadding(dp(8), dp(6), dp(8), dp(6)); setOnClickListener { click(); refresh() }
        }
        fun edit(f: (Part) -> Unit) { val p = world.selected; if (p == null) toast("Pilih part dulu") else { snap(); f(p) } }
        fun head(s: String) = side.addView(text(s, 13f, Color.WHITE, true).apply { setBackgroundColor(0xff1c1c1c.toInt()); setPadding(dp(8), dp(4), dp(8), dp(4)) }, wide(6))
        fun step(label: String, v: Float, f: (Float) -> Unit) {
            val t = text("$label  $v", 12f, Color.WHITE).apply { gravity = Gravity.CENTER }
            val l = line(key("-") { f(-.5f) })
            l.addView(t, LinearLayout.LayoutParams(0, -2, 1f)); l.addView(key("+") { f(.5f) })
            side.addView(l, wide(5))
        }
        fun swatches() {
            var r = LinearLayout(this)
            colors.forEachIndexed { i, hex ->
                if (i % 6 == 0) { r = LinearLayout(this); side.addView(r, wide(4)) }
                val v = View(this).apply { background = shape(Color.parseColor(hex), 8, if (i == color) Color.WHITE else 0); setOnClickListener { color = i; edit { it.c = Color.parseColor(hex) }; refresh() } }
                r.addView(v, LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(6) })
            }
        }
        refresh = {
            bar.removeAllViews(); side.removeAllViews()
            val tabs = line()
            for ((k, n) in listOf("home" to "Home", "model" to "Model")) tabs.addView(text(n, 12f, if (studioTab == k) Color.WHITE else 0xffbbbbbb.toInt(), true).apply { setPadding(dp(14), dp(3), dp(14), dp(3)); if (studioTab == k) paintFlags = paintFlags or 8; setOnClickListener { studioTab = k; refresh() } })
            bar.addView(tabs)
            val rib = line()
            fun rb(n: String, i: String, on: Boolean = false, click: () -> Unit) = rib.addView(key(n, on, click).apply { setCompoundDrawables(null, icon(i, Color.WHITE), null, null); minWidth = dp(52) }, gap())
            rb("Keluar", "x") { confirmExit() }
            if (studioTab == "home") {
                rb("Select", "hand", tool == 1) { tool = 1 }; rb("Move", "move", tool == 3) { tool = 3 }; rb("Scale", "scale", tool == 4) { tool = 4 }
                rb("Rotate", "redo") { edit { val t = it.w; it.w = it.d; it.d = t } }
                rb("Part", "plus", tool == 0) { tool = 0; world.selected = null }
                rb("Duplikat", "dup") { edit { val n = it.copy(x = it.x + it.w); world.parts.add(n); world.selected = n } }
                rb("Hapus", "trash", tool == 2) { tool = 2; world.selected = null }
            } else names.forEachIndexed { i, n -> rb(n, "studio", type == i) { type = i; tool = 0; world.selected = null } }
            rb("Undo", "undo") { undo.removeLastOrNull()?.let { u -> world.selected = null; world.parts.clear(); world.parts.addAll(u) } }
            rb("Play", "play") { testing = true; play() }
            rb("Simpan", "save") { save() }
            rb("Panel", "menu") { panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
            bar.addView(HorizontalScrollView(this).apply { addView(rib) })
            val s = world.selected
            head("Explorer")
            val tree = column()
            world.parts.forEachIndexed { i, p -> tree.addView(text("   ${names[types.indexOf(p.t)]} ${i + 1}", 12f, 0xffdddddd.toInt()).apply { setPadding(0, dp(4), 0, dp(4)); if (p === s) setBackgroundColor(0xff00599c.toInt()); setOnClickListener { world.selected = p; if (tool == 0 || tool == 2) tool = 1; refresh() } }) }
            side.addView(ScrollView(this).apply { addView(tree); setOnTouchListener { v, _ -> v.parent.requestDisallowInterceptTouchEvent(true); false } }, LinearLayout.LayoutParams(-1, dp(100)))
            head("Properties")
            if (s != null) {
                for ((n, v, i) in listOf(Triple("Size X", s.w, 0), Triple("Size Y", s.h, 1), Triple("Size Z", s.d, 2)))
                    step(n, v) { d -> edit { val nv = (v + d * 2).coerceIn(.5f, 30f); if (i == 0) it.w = nv else if (i == 1) it.h = nv else it.d = nv } }
                step("Pos X", s.x) { d -> edit { it.x += d } }; step("Pos Y", s.y) { d -> edit { it.y += d } }; step("Pos Z", s.z) { d -> edit { it.z += d } }
            } else side.addView(text("Pilih sebuah part di layar atau di Explorer.", 12f, 0xffaab0c8.toInt()), wide(6))
            swatches()
        }
        refresh()
        bar.layoutParams = FrameLayout.LayoutParams(-1, dp(84), Gravity.TOP)
        panel.layoutParams = FrameLayout.LayoutParams(dp(250), -1, Gravity.END).apply { topMargin = dp(84) }
        attach(Touch(this, world) { x, y -> tap(x, y); refresh() }, panel, bar)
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
                world.shot = { bmp -> thumb(name).outputStream().use { Bitmap.createScaledBitmap(bmp, 640, 640 * bmp.height / bmp.width, true).compress(Bitmap.CompressFormat.JPEG, 82, it) } }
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
