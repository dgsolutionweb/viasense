package com.scanner.obd.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** The shape that shows where the car is on the map. */
enum class MapIcon(val label: String) {
    ARROW("Seta"), CAR("Carro"), MOTORCYCLE("Moto"), DOT("Ponto");

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: ARROW
    }
}

enum class MapIconColor(val label: String, val argb: Int) {
    BLUE("Azul", 0xFF2F7CF6.toInt()),
    RED("Vermelho", 0xFFE5484D.toInt()),
    GREEN("Verde", 0xFF22A35A.toInt()),
    YELLOW("Amarelo", 0xFFF5B301.toInt()),
    WHITE("Branco", 0xFFFFFFFF.toInt());

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: BLUE
    }
}

private const val WHITE = 0xFFFFFFFF.toInt()
private const val DARK = 0xFF1C1D20.toInt()

/** Draws the icon seen from above and pointing up, on a square of [size] pixels. */
fun markerBitmap(icon: MapIcon, color: Int, size: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    // drawn on a 100 x 100 grid
    canvas.scale(size / 100f, size / 100f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val contrast = if (color == WHITE) DARK else WHITE

    fun fill(path: Path, tint: Int) {
        paint.style = Paint.Style.FILL
        paint.color = tint
        canvas.drawPath(path, paint)
    }
    fun outlined(path: Path, tint: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = 8f
        paint.color = contrast
        canvas.drawPath(path, paint)
        fill(path, tint)
    }
    fun box(left: Float, top: Float, right: Float, bottom: Float, radius: Float) =
        Path().apply { addRoundRect(RectF(left, top, right, bottom), radius, radius, Path.Direction.CW) }
    fun circle(radius: Float) = Path().apply { addCircle(50f, 50f, radius, Path.Direction.CW) }
    fun shape(vararg points: Float) = Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    }

    when (icon) {
        MapIcon.ARROW -> {
            fill(circle(40f), contrast)
            fill(shape(50f, 22f, 72f, 70f, 50f, 60f, 28f, 70f), color)
        }
        MapIcon.DOT -> {
            fill(circle(30f), contrast)
            fill(circle(21f), color)
        }
        MapIcon.CAR -> {
            // mirrors first, so the body covers their inner half
            outlined(box(22f, 34f, 34f, 41f, 3f), color)
            outlined(box(66f, 34f, 78f, 41f, 3f), color)
            outlined(box(29f, 8f, 71f, 92f, 17f), color)
            fill(shape(35f, 37f, 65f, 37f, 61f, 49f, 39f, 49f), DARK)
            fill(shape(39f, 68f, 61f, 68f, 64f, 77f, 36f, 77f), DARK)
        }
        MapIcon.MOTORCYCLE -> {
            outlined(box(43f, 6f, 57f, 30f, 7f), DARK)
            outlined(box(42f, 68f, 58f, 94f, 8f), DARK)
            outlined(box(26f, 29f, 74f, 36f, 3.5f), DARK)
            outlined(box(37f, 28f, 63f, 74f, 13f), color)
            fill(box(43f, 50f, 57f, 70f, 7f), DARK)
        }
    }
    return bitmap
}
