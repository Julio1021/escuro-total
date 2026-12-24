package com.meuapp.escurototal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Switch

/** Botão principal: uma lua que vai minguando conforme a tela fica mais escura. */
class LuaView(c: Context) : View(c) {
    var ligado = false
        set(v) { field = v; invalidate() }
    var intensidade = 50
        set(v) { field = v; invalidate() }

    private val d = resources.displayMetrics.density
    private val tinta = Paint(Paint.ANTI_ALIAS_FLAG)
    private val disco = Path()
    private val sombra = Path()

    init { isClickable = true; isFocusable = true }

    override fun onDraw(k: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val r = minOf(width, height) / 2f - 14 * d
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = (if (isFocused) 4 else 2) * d
        tinta.color = if (ligado || isFocused) 0xFF6B5132.toInt() else 0xFF2E2E2E.toInt()
        k.drawCircle(cx, cy, r + 10 * d, tinta)

        // Quanto maior a intensidade, mais a sombra cobre a lua.
        val rl = r * 0.62f
        val afasta = rl * (1.55f - 1.2f * intensidade / 100f)
        disco.reset(); disco.addCircle(cx, cy, rl, Path.Direction.CW)
        sombra.reset(); sombra.addCircle(cx + afasta * 0.86f, cy - afasta * 0.5f, rl * 0.96f, Path.Direction.CW)
        disco.op(sombra, Path.Op.DIFFERENCE)
        tinta.style = Paint.Style.FILL
        tinta.color = if (ligado) 0xFFF2B66D.toInt() else 0xFF5A5A5A.toInt()
        k.drawPath(disco, tinta)
    }

    override fun drawableStateChanged() { super.drawableStateChanged(); alpha = if (isPressed) 0.7f else 1f; invalidate() }

    override fun onInitializeAccessibilityNodeInfo(i: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(i)
        i.className = Switch::class.java.name
        i.isCheckable = true
        i.isChecked = ligado
    }
}
