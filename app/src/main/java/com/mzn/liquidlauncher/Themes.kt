package com.mzn.liquidlauncher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

// ---------------------------------------------------------------------------
// Temas do launcher
//
// O tema troca o visual inteiro (fundo próprio, painéis, tiles dos ícones,
// relógio e cores dos botões) sem mexer no layout, nas pastas, nos widgets
// nem nos apps fixados. O papel de parede continua trocável depois: escolher
// imagem/GIF/vídeo/sistema mantém o tema, e "Do tema" volta ao fundo dele.
// ---------------------------------------------------------------------------

enum class LauncherTheme { LIQUID_GLASS, HARRY_POTTER }

/** Paleta do tema Harry Potter, na linha da referência: marrom, laranja e creme. */
object HpColors {
    val darkBrown = Color(0xFF3E2110)
    val brown = Color(0xFF6B3410)
    val deepBrown = Color(0xFF4A2410)
    val burgundy = Color(0xFF7A2E1F)
    val orange = Color(0xFFF59A23)
    val gold = Color(0xFFC98A2D)
    val cream = Color(0xFFFFF3D9)
    val parchment = Color(0xFFF7DCAC)
    val parchmentLight = Color(0xFFFFF8E7)

    /** Tiles circulares alternados dos ícones, como os botões da referência. */
    val tiles = listOf(brown, orange, cream, deepBrown, burgundy, orange)

    fun tileFor(key: String): Color =
        tiles[Math.floorMod(key.hashCode(), tiles.size)]

    /** Cor legível sobre um tile do tema. */
    fun onTile(tile: Color): Color =
        if (tile == cream || tile == orange) darkBrown else cream
}

/**
 * Aplica o preset visual do tema escolhido. Só mexe em aparência: layout,
 * pastas, widgets, ocultos e nomes customizados ficam intactos.
 */
fun LauncherPrefs.withTheme(theme: LauncherTheme): LauncherPrefs = when (theme) {
    LauncherTheme.HARRY_POTTER -> copy(
        launcherTheme = theme,
        backgroundType = BackgroundType.TEMA,
        backgroundDim = 0f,
        backgroundBlur = 0f,
        tintArgb = HpColors.brown.toArgb(),
        glassAlpha = 0.92f,
        glassIntensity = 0.85f,
        cornerRadius = 32f,
        themeMode = ThemeMode.CLARO,
        iconAnimation = IconAnimation.BRILHO,
        iconAnimationIntensity = 0.6f,
        iconAnimationSpeed = 0.8f
    )
    LauncherTheme.LIQUID_GLASS -> copy(
        launcherTheme = theme,
        backgroundType = BackgroundType.TEMA,
        backgroundDim = 0.15f,
        backgroundBlur = 0f,
        tintArgb = 0xFFFFFFFF.toInt(),
        glassAlpha = 0.35f,
        glassIntensity = 0.6f,
        cornerRadius = 28f,
        themeMode = ThemeMode.AUTOMATICO,
        iconAnimation = IconAnimation.FLUTUAR,
        iconAnimationIntensity = 0.5f,
        iconAnimationSpeed = 1f
    )
}

// ---------------------------------------------------------------------------
// Fundo do tema Harry Potter: pergaminho dourado, velas flutuantes,
// faíscas de magia e a silhueta do castelo sobre a colina.
// Desenho próprio em Canvas (sem imagem de terceiros embutida).
// ---------------------------------------------------------------------------

@Composable
fun HarryPotterBackground(prefs: LauncherPrefs) {
    val phase: Float = if (prefs.pauseAnimations) {
        0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "hpWallpaper")
        val duration = (18_000f / prefs.animationSpeed.coerceIn(0.2f, 3f)).toInt()
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "hpPhase"
        )
        value
    }

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Pergaminho dourado, claro no topo e âmbar embaixo.
        drawRect(
            brush = Brush.verticalGradient(
                listOf(
                    Color(0xFFFFF3D3),
                    Color(0xFFF6CF8E),
                    Color(0xFFE8A856),
                    Color(0xFFC97A35)
                )
            )
        )
        // Brilho quente atrás do relógio.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFBEB).copy(alpha = 0.85f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.16f),
                radius = w * 0.75f
            ),
            radius = w * 0.75f,
            center = Offset(w * 0.5f, h * 0.16f)
        )

        val angle = phase * (2f * PI).toFloat()

        // Faíscas de magia cintilando.
        for (i in 0 until 64) {
            val fx = ((i * 37 + 13) % 100) / 100f
            val fy = ((i * 53 + 7) % 100) / 100f
            val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(angle * 2f + i * 1.93f))
            val center = Offset(fx * w, fy * h)
            val r = (2.2f + (i % 4) * 1.1f) * density
            drawCircle(
                color = Color(0xFFFFE9B8).copy(alpha = 0.55f * twinkle),
                radius = r,
                center = center
            )
            if (i % 3 == 0) {
                val arm = r * 3.2f
                val sparkle = Color(0xFFFFD98A).copy(alpha = 0.7f * twinkle)
                drawLine(sparkle, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), strokeWidth = 1.4f * density)
                drawLine(sparkle, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), strokeWidth = 1.4f * density)
            }
        }

        // Velas flutuantes do salão.
        for (i in 0 until 14) {
            val fx = 0.06f + ((i * 29 + 11) % 88) / 100f
            val fy = 0.08f + ((i * 41 + 5) % 62) / 100f
            val bob = sin(angle + i * 2.17f) * 6f * density
            val cx = fx * w
            val cy = fy * h + bob
            val candleW = 7f * density
            val candleH = (16f + (i % 3) * 5f) * density
            // Halo da chama
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFC95E).copy(alpha = 0.5f), Color.Transparent),
                    center = Offset(cx, cy - candleH * 0.75f),
                    radius = 26f * density
                ),
                radius = 26f * density,
                center = Offset(cx, cy - candleH * 0.75f)
            )
            // Corpo da vela
            drawRoundRect(
                color = HpColors.cream.copy(alpha = 0.92f),
                topLeft = Offset(cx - candleW / 2f, cy - candleH / 2f),
                size = Size(candleW, candleH),
                cornerRadius = CornerRadius(candleW / 2f, candleW / 2f)
            )
            // Chama
            drawOval(
                color = Color(0xFFFF9E2C),
                topLeft = Offset(cx - 3.2f * density, cy - candleH / 2f - 11f * density),
                size = Size(6.4f * density, 12f * density)
            )
            drawOval(
                color = Color(0xFFFFE9A8),
                topLeft = Offset(cx - 1.6f * density, cy - candleH / 2f - 8f * density),
                size = Size(3.2f * density, 7f * density)
            )
        }

        // Colina + castelo em silhueta, atrás do dock.
        val horizon = h * 0.86f
        val hill = Path().apply {
            moveTo(0f, h)
            lineTo(0f, horizon + h * 0.05f)
            quadraticBezierTo(w * 0.3f, horizon - h * 0.035f, w * 0.55f, horizon + h * 0.01f)
            quadraticBezierTo(w * 0.8f, horizon + h * 0.045f, w, horizon + h * 0.015f)
            lineTo(w, h)
            close()
        }
        drawPath(hill, color = HpColors.deepBrown.copy(alpha = 0.34f))

        val castle = HpColors.darkBrown.copy(alpha = 0.42f)
        fun tower(cx: Float, baseY: Float, towerW: Float, towerH: Float) {
            drawRect(
                color = castle,
                topLeft = Offset(cx - towerW / 2f, baseY - towerH),
                size = Size(towerW, towerH)
            )
            val roof = Path().apply {
                moveTo(cx - towerW * 0.72f, baseY - towerH)
                lineTo(cx, baseY - towerH - towerW * 1.15f)
                lineTo(cx + towerW * 0.72f, baseY - towerH)
                close()
            }
            drawPath(roof, color = castle)
            // Janelinha acesa
            drawRect(
                color = Color(0xFFFFD98A).copy(alpha = 0.9f),
                topLeft = Offset(cx - 2f * density, baseY - towerH * 0.62f),
                size = Size(4f * density, 6f * density)
            )
        }
        val base = horizon + h * 0.045f
        tower(w * 0.16f, base, w * 0.075f, h * 0.085f)
        tower(w * 0.30f, base, w * 0.055f, h * 0.06f)
        tower(w * 0.50f, base, w * 0.09f, h * 0.115f)
        tower(w * 0.70f, base, w * 0.055f, h * 0.07f)
        tower(w * 0.85f, base, w * 0.07f, h * 0.09f)
        // Muralha ligando as torres
        drawRect(
            color = castle,
            topLeft = Offset(w * 0.12f, base - h * 0.038f),
            size = Size(w * 0.77f, h * 0.038f)
        )

        // Vinheta marrom nas bordas.
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, HpColors.deepBrown.copy(alpha = 0.28f)),
                center = Offset(w * 0.5f, h * 0.45f),
                radius = maxOf(w, h) * 0.78f
            )
        )
    }
}

// ---------------------------------------------------------------------------
// Cartões de prévia dos temas (tela Personalizar)
// ---------------------------------------------------------------------------

@Composable
fun ThemePreviewCard(
    theme: LauncherTheme,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isHp = theme == LauncherTheme.HARRY_POTTER
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .height(158.dp)
            .clip(shape)
            .background(
                if (isHp) Brush.verticalGradient(
                    listOf(Color(0xFFFFF3D3), Color(0xFFF0BE78), Color(0xFFD98E3B))
                ) else Brush.verticalGradient(
                    listOf(Color(0xFF0B1E4B), Color(0xFF2563EB), Color(0xFF38BDF8))
                )
            )
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) {
                    if (isHp) HpColors.brown else Color.White
                } else Color.White.copy(alpha = 0.45f),
                shape = shape
            )
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isHp) {
                    // Selo da plataforma
                    Box(
                        Modifier.size(34.dp).clip(CircleShape)
                            .background(HpColors.brown)
                            .border(1.5.dp, HpColors.gold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "9¾", color = HpColors.cream, fontSize = 13.sp,
                            fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif
                        )
                    }
                    SortingHatMark(Modifier.size(44.dp))
                } else {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f))
                            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                    )
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            // Fileira de tiles como ficariam os ícones
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (isHp) {
                    listOf(HpColors.brown, HpColors.orange, HpColors.cream, HpColors.deepBrown)
                        .forEach { tile ->
                            Box(
                                Modifier.size(26.dp).clip(CircleShape).background(tile)
                                    .border(1.dp, HpColors.gold.copy(alpha = 0.8f), CircleShape)
                            )
                        }
                } else {
                    repeat(4) {
                        Box(
                            Modifier.size(26.dp).clip(RoundedCornerShape(9.dp))
                                .background(Color.White.copy(alpha = 0.30f))
                                .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (isHp) "Harry Potter" else "Liquid Glass",
                color = if (isHp) HpColors.darkBrown else Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = if (isHp) FontFamily.Serif else FontFamily.Default
            )
            Text(
                when {
                    selected -> "Tema ativo"
                    isHp -> "Marrom, laranja e dourado"
                    else -> "Vidro translúcido"
                },
                color = (if (isHp) HpColors.darkBrown else Color.White).copy(alpha = 0.8f),
                fontSize = 12.sp
            )
        }
    }
}

/** Chapéu de bruxo desenhado em Canvas (marca do tema, sem imagem externa). */
@Composable
fun SortingHatMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val hat = HpColors.deepBrown
        // Copa torta do chapéu
        val crown = Path().apply {
            moveTo(w * 0.28f, h * 0.78f)
            quadraticBezierTo(w * 0.34f, h * 0.34f, w * 0.58f, h * 0.10f)
            quadraticBezierTo(w * 0.66f, h * 0.02f, w * 0.74f, h * 0.10f)
            quadraticBezierTo(w * 0.62f, h * 0.30f, w * 0.70f, h * 0.78f)
            close()
        }
        drawPath(crown, color = hat)
        // Faixa dourada
        drawRect(
            color = HpColors.gold,
            topLeft = Offset(w * 0.30f, h * 0.66f),
            size = Size(w * 0.40f, h * 0.09f)
        )
        // Aba
        drawOval(
            color = hat,
            topLeft = Offset(w * 0.04f, h * 0.72f),
            size = Size(w * 0.92f, h * 0.22f)
        )
        drawOval(
            color = HpColors.brown,
            topLeft = Offset(w * 0.16f, h * 0.75f),
            size = Size(w * 0.68f, h * 0.15f),
            style = Stroke(width = 1.6f * density)
        )
        // Faísca na ponta
        val tip = Offset(w * 0.78f, h * 0.14f)
        val arm = 5f * density
        val sparkle = Color(0xFFFFD98A)
        drawLine(sparkle, Offset(tip.x - arm, tip.y), Offset(tip.x + arm, tip.y), strokeWidth = 1.6f * density)
        drawLine(sparkle, Offset(tip.x, tip.y - arm), Offset(tip.x, tip.y + arm), strokeWidth = 1.6f * density)
        // Lua crescente discreta
        drawCircle(color = HpColors.gold.copy(alpha = 0.9f), radius = 4.5f * density, center = Offset(w * 0.16f, h * 0.22f))
        drawCircle(color = Color(0xFFF6CF8E), radius = 4f * density, center = Offset(w * 0.20f, h * 0.19f))
    }
}
