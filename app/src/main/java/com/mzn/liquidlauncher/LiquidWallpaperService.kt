package com.mzn.liquidlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlin.math.cos
import kotlin.math.sin

/**
 * Live wallpaper do sistema com o gradiente animado Liquid Glass.
 *
 * É o que faz o wallpaper animado valer no Android inteiro (tela de
 * bloqueio, outros launchers), e não só como fundo deste launcher. Lê as
 * mesmas preferências da tela Personalizar (paleta, velocidade e pausa).
 * GIF/vídeo da galeria rodam como fundo do launcher; para o sistema todo,
 * o Android exige um serviço como este, e aqui ele desenha o gradiente
 * embutido, leve e sem arquivo.
 */
class LiquidWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = LiquidEngine()

    private inner class LiquidEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var visible = false
        private var startTimeMs = System.currentTimeMillis()

        private val drawRunnable = Runnable { drawFrame() }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            handler.removeCallbacks(drawRunnable)
            if (visible) {
                startTimeMs = System.currentTimeMillis()
                drawFrame()
            }
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(drawRunnable)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            handler.removeCallbacks(drawRunnable)
            super.onDestroy()
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) drawScene(canvas)
            } catch (_: Exception) {
                // Superfície indisponível no momento; tenta no próximo quadro.
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (_: Exception) {
                        // Ignora: a superfície pode ter sido destruída.
                    }
                }
            }
            handler.removeCallbacks(drawRunnable)
            if (visible && !isPaused()) {
                // ~30 fps: fluido o bastante e econômico para um wallpaper.
                handler.postDelayed(drawRunnable, 33L)
            }
        }

        private fun prefs() = getSharedPreferences("liquid_launcher", Context.MODE_PRIVATE)

        private fun isPaused(): Boolean = prefs().getBoolean("pauseAnimations", false)

        private fun drawScene(canvas: Canvas) {
            val sp = prefs()
            val paletteIndex = sp.getInt("animatedPalette", 0)
            val speed = sp.getFloat("animationSpeed", 1f).coerceIn(0.2f, 3f)
            val paused = sp.getBoolean("pauseAnimations", false)

            // Mesmas paletas do fundo animado do launcher (Background.kt),
            // em ARGB para o Canvas do serviço.
            val palettes = arrayOf(
                intArrayOf(0xFF0B1E4B.toInt(), 0xFF2563EB.toInt(), 0xFF38BDF8.toInt()),
                intArrayOf(0xFF052E2B.toInt(), 0xFF10B981.toInt(), 0xFF8B5CF6.toInt()),
                intArrayOf(0xFF3B0A2A.toInt(), 0xFFEC4899.toInt(), 0xFFF59E0B.toInt()),
                intArrayOf(0xFF1E1040.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt()),
                intArrayOf(0xFF04241F.toInt(), 0xFF2DD4BF.toInt(), 0xFFA7F3D0.toInt()),
                intArrayOf(0xFF111827.toInt(), 0xFF374151.toInt(), 0xFFF59E0B.toInt())
            )
            val colors = palettes[paletteIndex.coerceIn(0, palettes.lastIndex)]

            val width = canvas.width.toFloat()
            val height = canvas.height.toFloat()
            if (width <= 0f || height <= 0f) return

            val elapsedSeconds =
                if (paused) 6f else (System.currentTimeMillis() - startTimeMs) / 1000f
            val angle = elapsedSeconds * speed * (Math.PI * 2 / 24.0).toFloat()

            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(colors[0], colors[1], colors[0]),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, height, paint)

            val blobs = arrayOf(
                floatArrayOf(0.28f, 0.30f, 0.55f),
                floatArrayOf(0.78f, 0.62f, 0.65f),
                floatArrayOf(0.55f, 0.88f, 0.45f),
                floatArrayOf(0.12f, 0.78f, 0.38f)
            )
            blobs.forEachIndexed { index, blob ->
                val drift = 0.07f
                val x = (blob[0] + drift * sin(angle + index * 1.7f)) * width
                val y = (blob[1] + drift * cos(angle * 0.8f + index * 2.3f)) * height
                val radius = blob[2] * minOf(width, height)
                val base = colors[(index + 1) % colors.size]
                val translucent = (base and 0x00FFFFFF) or (0xBF shl 24)
                val transparent = base and 0x00FFFFFF
                paint.shader = RadialGradient(
                    x, y, radius,
                    intArrayOf(translucent, transparent),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(x, y, radius, paint)
            }
        }
    }
}
