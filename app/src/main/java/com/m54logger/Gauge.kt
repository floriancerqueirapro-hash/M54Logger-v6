package com.m54logger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/**
 * Compteur a graduation : arc gradue, aiguille, valeur au centre.
 * Aucune dependance externe, tout est dessine a la main.
 */
class Gauge @JvmOverloads constructor(
    ctx: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(ctx, attrs, defStyle) {

    var label: String = ""
    var unit: String = ""
    var min = 0.0
    var max = 100.0

    /** Zones colorees : (debut, fin, couleur). */
    var zones: List<Triple<Double, Double, Int>> = emptyList()

    private var value: Double? = null

    private val fond = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        color = 0xFF1E2429.toInt()
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        color = 0xFFFF6D00.toInt()
    }
    private val aiguille = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }
    private val gris = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        color = 0xFF39404A.toInt()
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = Color.WHITE
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val txtLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = 0xFF8A939E.toInt()
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val txtUnit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = 0xFF5C6672.toInt()
    }
    private val txtGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = 0xFF6C7684.toInt()
    }

    private val START = 150f
    private val SWEEP = 240f

    fun set(v: Double?) { value = v; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f
        val taille = minOf(w, h)
        val rayon = taille * 0.40f
        fond.strokeWidth = taille * 0.062f
        arc.strokeWidth = taille * 0.062f
        gris.strokeWidth = taille * 0.014f
        aiguille.strokeWidth = taille * 0.026f

        val box = RectF(cx - rayon, cy - rayon, cx + rayon, cy + rayon)

        // piste de fond
        canvas.drawArc(box, START, SWEEP, false, fond)

        // zones colorees
        for ((a, b, col) in zones) {
            arc.color = col
            val s = fraction(a) * SWEEP
            val e = fraction(b) * SWEEP
            canvas.drawArc(box, START + s, e - s, false, arc)
        }

        // graduations
        val pas = (max - min) / 10.0
        txtGrad.textSize = taille * 0.062f
        for (i in 0..10) {
            val ang = Math.toRadians((START + SWEEP * i / 10.0).toDouble())
            val rOut = rayon + taille * 0.045f
            val rIn = rayon + taille * 0.012f
            val x1 = cx + (rIn.toDouble() * Math.cos(ang)).toFloat()
            val y1 = cy + (rIn.toDouble() * Math.sin(ang)).toFloat()
            val x2 = cx + (rOut.toDouble() * Math.cos(ang)).toFloat()
            val y2 = cy + (rOut.toDouble() * Math.sin(ang)).toFloat()
            canvas.drawLine(x1, y1, x2, y2, gris)
        }
        val vMin = format(min); val vMax = format(max)
        txtGrad.textSize = taille * 0.070f
        var ang0 = Math.toRadians(START.toDouble())
        val rGrad = (rayon + taille * 0.150f).toDouble()
        canvas.drawText(vMin,
            cx + (rGrad * Math.cos(ang0)).toFloat(),
            cy + (rGrad * Math.sin(ang0)).toFloat() + txtGrad.textSize / 3f, txtGrad)
        var ang1 = Math.toRadians((START + SWEEP).toDouble())
        canvas.drawText(vMax,
            cx + (rGrad * Math.cos(ang1)).toFloat(),
            cy + (rGrad * Math.sin(ang1)).toFloat() + txtGrad.textSize / 3f, txtGrad)

        // valeur courante
        val f = value?.let { fraction(it) } ?: 0.0
        if (value != null) {
            arc.color = 0xFFFF6D00.toInt()
            canvas.drawArc(box, START, (f * SWEEP).toFloat(), false, arc)
            val a = Math.toRadians((START + f * SWEEP).toDouble())
            val rA = (rayon - taille * 0.055f).toDouble()
            canvas.drawLine(cx, cy,
                cx + (rA * Math.cos(a)).toFloat(), cy + (rA * Math.sin(a)).toFloat(), aiguille)
        }

        // valeur chiffree
        txt.textSize = taille * 0.235f
        canvas.drawText(value?.let { format(it) } ?: "--", cx, cy + taille * 0.085f, txt)
        txtUnit.textSize = taille * 0.080f
        canvas.drawText(unit, cx, cy + taille * 0.215f, txtUnit)
        txtLabel.textSize = taille * 0.098f
        canvas.drawText(label.uppercase(), cx, cy - taille * 0.135f, txtLabel)
    }

    private fun fraction(v: Double): Double {
        if (max <= min) return 0.0
        return ((v - min) / (max - min)).coerceIn(0.0, 1.0)
    }

    private fun format(v: Double): String =
        if (Math.abs(v) >= 100) "%.0f".format(v) else "%.0f".format(v)
}

