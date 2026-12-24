package com.xanzz.clockblox

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/** Lapisan sentuh: kamera + tap di Studio, joystick + loncat saat main. */
class Touch(c: Context, private val world: World, private val onTap: (Float, Float) -> Unit) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88ffffff.toInt() }
    private val d = resources.displayMetrics.density
    private var joy = -1; private var jumper = -1
    private var kx = 0f; private var ky = 0f
    private val last = HashMap<Int, Pair<Float, Float>>()
    private var moved = 0f; private var multi = false

    private fun jx() = 100 * d
    private fun jy() = height - 90 * d
    private fun bx() = width - 90 * d

    override fun onDraw(canvas: Canvas) {
        if (!world.playing) return
        canvas.drawCircle(jx(), jy(), 65 * d, paint)
        canvas.drawCircle(jx() + kx, jy() + ky, 28 * d, paint)
        canvas.drawCircle(bx(), jy(), 44 * d, paint)
        val arrow = android.graphics.Path()
        listOf(0f to -18f, 16f to 0f, 7f to 0f, 7f to 16f, -7f to 16f, -7f to 0f, -16f to 0f).forEachIndexed { i, (x, y) ->
            if (i == 0) arrow.moveTo(bx() + x * d, jy() + y * d) else arrow.lineTo(bx() + x * d, jy() + y * d)
        }
        canvas.drawPath(arrow, paint)
    }

    fun reset() { joy = -1; jumper = -1; kx = 0f; ky = 0f; last.clear(); world.joyX = 0f; world.joyY = 0f; world.jump = false; invalidate() }

    private fun stick(x: Float, y: Float) {
        val m = 48 * d; var dx = x - jx(); var dy = y - jy()
        val l = hypot(dx, dy); if (l > m) { dx *= m / l; dy *= m / l }
        kx = dx; ky = dy; world.joyX = dx / m; world.joyY = -dy / m; invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex; val id = e.getPointerId(i)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) { reset(); moved = 0f; multi = false }
                val x = e.getX(i); val y = e.getY(i)
                if (world.playing && hypot(x - jx(), y - jy()) < 90 * d) { joy = id; stick(x, y) }
                else if (world.playing && hypot(x - bx(), y - jy()) < 60 * d) { jumper = id; world.jump = true }
                else { last[id] = x to y; if (last.size > 1) multi = true }
            }
            MotionEvent.ACTION_MOVE -> for (n in 0 until e.pointerCount) {
                val p = e.getPointerId(n); val x = e.getX(n); val y = e.getY(n)
                if (p == joy) { stick(x, y); continue }
                val o = last[p] ?: continue
                val other = last.entries.firstOrNull { it.key != p }?.value
                if (other == null) {
                    moved += abs(x - o.first) + abs(y - o.second)
                    if (moved > 8 * d) {
                        world.yaw -= (x - o.first) / d * .008f
                        world.pitch = (world.pitch + (y - o.second) / d * .006f).coerceIn(.08f, 1.4f)
                    }
                } else {
                    val before = hypot(o.first - other.first, o.second - other.second)
                    val after = max(hypot(x - other.first, y - other.second), 1f)
                    world.dist = (world.dist * before / after).coerceIn(5f, 70f)
                    if (!world.playing) {
                        val k = world.dist * .0008f / d; val mx = x - o.first; val my = y - o.second
                        world.cx = (world.cx - cos(world.yaw) * mx * k - sin(world.yaw) * my * k).coerceIn(-22f, 22f)
                        world.cz = (world.cz + sin(world.yaw) * mx * k - cos(world.yaw) * my * k).coerceIn(-22f, 22f)
                    }
                }
                last[p] = x to y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (id == joy) { joy = -1; kx = 0f; ky = 0f; world.joyX = 0f; world.joyY = 0f; invalidate() }
                if (id == jumper) { jumper = -1; world.jump = false }
                if (last.remove(id) != null && !world.playing && !multi && moved <= 8 * d && e.actionMasked == MotionEvent.ACTION_UP) onTap(e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_CANCEL -> reset()
        }
        return true
    }
}
