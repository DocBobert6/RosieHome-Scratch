package com.rosie.home.spike

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import kotlin.math.min

/**
 * S0 SPIKE — launcher-drawn wallpapers.
 *
 * W1 is the same calibration geometry as the experiment
 * (WallpaperPattern.generateW1: 2160×2424, step edges every 270 px, the
 * edge at x=540 sits behind the dock centre at offset 0 and the edge at
 * x=1080 at offset 0.5, 4 px checkerboard patches y 2050..2424), so the
 * experiment's pixel script (tools/analyze_blur.py) measures the spike's
 * P3 frames with the same thresholds (edge ≥8px, checker ≤40%).
 *
 * W2 is a drawn "photo-like" gradient (sky + hills + sun) — no bundled
 * photo asset, so the spike APK stays small and the wallpaper is still
 * Rosie-drawn (the adopted fallback: system wallpaper NEVER read).
 */
object WallpaperArt {
    const val WIDTH = 2160
    const val HEIGHT = 2424
    const val STRIPE_TOP = 700
    const val CHECKER_TOP = 2050
    const val CHECKER_SIZE = 4

    fun generateW1(): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { style = Paint.Style.FILL }

        paint.color = AColor.rgb(128, 128, 128)
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)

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
                canvas.drawRect(x0.toFloat(), 1300f, (x0 + 270).toFloat(), 1650f, paint)
            }
        }

        // 4 px checkerboard patches, x = [60..480] + k*540, y 2050..2424.
        // Each patch straddles the dock's top edge: same patch measured
        // behind the dock vs above it.
        for (k in 0 until 4) {
            val x0 = 60 + k * 540
            var cy = CHECKER_TOP
            var row = 0
            while (cy < HEIGHT) {
                var cx = x0
                var col = 0
                while (cx < x0 + 420) {
                    paint.color = if ((row + col) % 2 == 0) AColor.BLACK else AColor.WHITE
                    canvas.drawRect(
                        cx.toFloat(), cy.toFloat(),
                        (cx + CHECKER_SIZE).toFloat(), (cy + CHECKER_SIZE).toFloat(), paint,
                    )
                    cx += CHECKER_SIZE
                    col++
                }
                cy += CHECKER_SIZE
                row++
            }
        }
        return bmp
    }

    /** W2: drawn sky / hills / sun — a "real photo" stand-in, Rosie-drawn. */
    fun generateW2(): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { style = Paint.Style.FILL }

        // Sky gradient.
        paint.shader = LinearGradient(
            0f, 0f, 0f, 1500f,
            AColor.rgb(135, 206, 235), AColor.rgb(255, 244, 214),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), 1500f, paint)
        paint.shader = null

        // Sun.
        paint.color = AColor.rgb(255, 214, 64)
        canvas.drawCircle(1620f, 420f, 150f, paint)

        // Hills.
        paint.color = AColor.rgb(61, 158, 80)
        canvas.drawRect(0f, 1500f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        paint.color = AColor.rgb(46, 125, 60)
        // A second ridge, drawn as overlapping circles for a rolling line.
        var hx = -200f
        while (hx < WIDTH + 200) {
            canvas.drawCircle(hx, 1500f, 420f, paint)
            hx += 380f
        }
        // Lake band at the bottom (smooth area for the dock zone).
        paint.color = AColor.rgb(70, 130, 180)
        canvas.drawRect(0f, 2050f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        return bmp
    }
}
