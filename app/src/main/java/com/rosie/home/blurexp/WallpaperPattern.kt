package com.rosie.home.blurexp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * W1 — the calibration wallpaper (experiment plan §2.2).
 *
 * 2160 x 2424 px (two panes wide, so the mode-A scroll test can translate
 * it by up to half a pane and the measurement features stay on screen).
 *
 * Layout (px, origin top-left):
 * - y 0..700: mid-grey field. The log panel and mode controls live here;
 *   nothing is measured in this band.
 * - y 700..2424: vertical black/white stripes alternating every 270 px.
 *   Every 270 px boundary is a step edge. At scroll offset 0 the edge at
 *   x=540 sits behind the dock centre; at offset 0.5 (540 px shift) the
 *   edge at x=1080 sits there. The same edge is measured twice: once on a
 *   scanline through the dock centre (blurred?) and once on a scanline
 *   above the dock at y=1900 (the unblurred control — same edge, no glass).
 * - y 1300..1650: saturated colour blocks (red / green / blue / yellow),
 *   270 px wide, two sets across the 2160 px width. Tint/desaturation test.
 * - y 2050..2424: 4 px checkerboard patches, x = [60..480] + k*540.
 *   Each patch straddles the dock's top edge, so the script compares the
 *   same patch behind the dock vs above it. Real blur collapses the
 *   contrast; a translucent scrim does not.
 */
object WallpaperPattern {
    const val WIDTH = 2160
    const val HEIGHT = 2424
    const val STRIPE_TOP = 700
    const val BLOCK_TOP = 1300
    const val BLOCK_BOTTOM = 1650
    const val CHECKER_TOP = 2050
    const val CHECKER_SIZE = 4

    fun generateW1(): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { style = Paint.Style.FILL }

        // Base mid-grey field.
        paint.color = AColor.rgb(128, 128, 128)
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)

        // Black/white stripes, y 700..2424, alternating every 270 px.
        var x = 0
        var black = true
        while (x < WIDTH) {
            paint.color = if (black) AColor.BLACK else AColor.WHITE
            canvas.drawRect(
                x.toFloat(), STRIPE_TOP.toFloat(),
                min(x + 270, WIDTH).toFloat(), HEIGHT.toFloat(), paint,
            )
            black = !black
            x += 270
        }

        // Saturated colour blocks, y 1300..1650.
        val blockColors = intArrayOf(
            AColor.rgb(255, 0, 0),
            AColor.rgb(0, 255, 0),
            AColor.rgb(0, 0, 255),
            AColor.rgb(255, 255, 0),
        )
        for (tile in 0 until 2) {
            for (i in blockColors.indices) {
                paint.color = blockColors[i]
                val x0 = tile * 1080 + i * 270
                canvas.drawRect(
                    x0.toFloat(), BLOCK_TOP.toFloat(),
                    (x0 + 270).toFloat(), BLOCK_BOTTOM.toFloat(), paint,
                )
            }
        }

        // 4 px checkerboard patches, y 2050..2424, x [60..480] + k*540.
        for (k in 0 until 4) {
            val patchX0 = 60 + k * 540
            var cy = CHECKER_TOP
            var row = 0
            while (cy < HEIGHT) {
                var cx = patchX0
                var col = 0
                while (cx < patchX0 + 420) {
                    paint.color = if ((row + col) % 2 == 0) AColor.BLACK else AColor.WHITE
                    canvas.drawRect(
                        cx.toFloat(), cy.toFloat(),
                        (cx + CHECKER_SIZE).toFloat(), (cy + CHECKER_SIZE).toFloat(), paint,
                    )
                    col++
                    cx += CHECKER_SIZE
                }
                row++
                cy += CHECKER_SIZE
            }
        }
        return bmp
    }
}

/**
 * Case C3 drawable: draws a capsule filled with translucent white at one
 * fixed window rect, regardless of the bounds the window gives it. A plain
 * GradientDrawable would be stretched to the full window by the decor view,
 * which would defeat the "confine the blur to the dock" question — that is
 * exactly what C3 is testing, so the rect must be honoured here.
 */
class DockShapeDrawable(
    private val dockRect: RectF,
    private val argb: Int,
) : Drawable() {
    private val paint = Paint().apply {
        color = argb
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    override fun draw(canvas: Canvas) {
        val radius = dockRect.height() / 2f
        canvas.drawRoundRect(dockRect, radius, radius, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
    }
}
