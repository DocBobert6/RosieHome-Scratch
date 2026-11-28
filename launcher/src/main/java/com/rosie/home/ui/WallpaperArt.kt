package com.rosie.home.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import kotlin.math.min

/**
 * S3 — launcher-drawn wallpapers (the adopted S0 fallback: Rosie draws
 * its own wallpaper, registers it with `hazeSource`, translates it with
 * the pager offset. The system wallpaper is NEVER read for blur).
 *
 * - W1: the calibration pattern, ported VERBATIM from the spike
 *   (`spike/.../WallpaperArt.generateW1`, itself the experiment's
 *   `WallpaperPattern.generateW1`: 2160x2424, step edges every 270 px,
 *   the edge at x=540 behind the dock centre at offset 0 and the edge
 *   at x=1080 at offset 0.5, 4 px checkerboard patches y 2050..2424),
 *   so the experiment's pixel script (tools/analyze_blur.py) measures
 *   S3's dock frames with the same thresholds (edge >= 8 px, checker
 *   <= 40%).
 * - W2: the real photograph bundled in the repo
 *   (`res/drawable-nodpi/w2_photo.jpg`, 2160x2424, mountain lake) —
 *   decoded from resources, not generated here. It is the DEFAULT
 *   wallpaper: what the launcher should look like.
 * - W3: a plain pearl gradient (Rosie pearl -> slightly deeper pearl),
 *   generated here — the quiet wallpaper for bright-room legibility.
 *   No wallpaper image was fetched from the web for S3.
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

    /** W3: plain pearl gradient — pearl sky at the top, slightly deeper pearl at the bottom. */
    fun generateW3(): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { style = Paint.Style.FILL }
        paint.shader = LinearGradient(
            0f, 0f, 0f, HEIGHT.toFloat(),
            AColor.rgb(244, 247, 250), AColor.rgb(214, 226, 236),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        paint.shader = null
        return bmp
    }
}
