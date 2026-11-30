package com.example.blindo.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Lienzo táctil nativo para capturar la firma autógrafa del supervisor.
 * Usa curvas cuadráticas suaves y exporta la firma en tinta oscura con fondo transparente
 * para incrustarla directamente sobre la línea de firma del Permiso de Trabajo en PDF.
 */
class SignaturePadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val strokePath = Path()
    private var lastX = 0f
    private var lastY = 0f
    private var hasDrawing = false

    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 6f
    }

    private val guideLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }

    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textSize = 34f
        textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.WHITE)

        val baseY = height * 0.76f
        canvas.drawLine(width * 0.08f, baseY, width * 0.92f, baseY, guideLinePaint)

        if (!hasDrawing) {
            canvas.drawText("Firma aquí con dedo o mouse", width / 2f, height * 0.48f, hintPaint)
        }

        canvas.drawPath(strokePath, inkPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                strokePath.moveTo(x, y)
                lastX = x
                lastY = y
                hasDrawing = true
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val midX = (lastX + x) / 2f
                val midY = (lastY + y) / 2f
                strokePath.quadTo(lastX, lastY, midX, midY)
                lastX = x
                lastY = y
                hasDrawing = true
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                strokePath.lineTo(lastX, lastY)
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun tieneFirma(): Boolean = hasDrawing

    fun limpiar() {
        strokePath.reset()
        hasDrawing = false
        invalidate()
    }

    // Exporta solo el trazo en fondo transparente para integrarlo limpio sobre el papel del PDF
    fun exportarBitmapTransparente(): Bitmap? {
        if (!hasDrawing || width <= 0 || height <= 0) return null
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        c.drawPath(strokePath, inkPaint)
        return bmp
    }
}
