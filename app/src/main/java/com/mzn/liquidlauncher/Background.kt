package com.mzn.liquidlauncher

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.ImageView
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.resume
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------
// Paletas do wallpaper animado embutido (Liquid Glass)
// ---------------------------------------------------------------------------

data class AnimatedPalette(val name: String, val colors: List<Color>)

val animatedPalettes: List<AnimatedPalette> = listOf(
    AnimatedPalette("Oceano", listOf(Color(0xFF0B1E4B), Color(0xFF2563EB), Color(0xFF38BDF8))),
    AnimatedPalette("Aurora", listOf(Color(0xFF052E2B), Color(0xFF10B981), Color(0xFF8B5CF6))),
    AnimatedPalette("Pôr do sol", listOf(Color(0xFF3B0A2A), Color(0xFFEC4899), Color(0xFFF59E0B))),
    AnimatedPalette("Uva", listOf(Color(0xFF1E1040), Color(0xFF8B5CF6), Color(0xFFEC4899))),
    AnimatedPalette("Menta", listOf(Color(0xFF04241F), Color(0xFF2DD4BF), Color(0xFFA7F3D0))),
    AnimatedPalette("Grafite dourado", listOf(Color(0xFF111827), Color(0xFF374151), Color(0xFFF59E0B)))
)

fun paletteFor(index: Int): AnimatedPalette =
    animatedPalettes[index.coerceIn(0, animatedPalettes.lastIndex)]

// ---------------------------------------------------------------------------
// Camada de fundo do launcher
// ---------------------------------------------------------------------------

/**
 * Fundo atrás de todas as telas. No modo SISTEMA nada é desenhado e o
 * wallpaper do Android aparece pela janela transparente. Nos outros modos o
 * launcher desenha o próprio fundo (imagem, GIF, vídeo ou gradiente animado),
 * com escurecimento e blur simulado configuráveis por cima.
 */
@Composable
fun LauncherBackground(prefs: LauncherPrefs) {
    if (prefs.backgroundType == BackgroundType.SISTEMA) return

    var modifier: Modifier = Modifier.fillMaxSize()
    // Blur real do conteúdo desenhado pelo próprio launcher (API 31+).
    // A leve ampliação evita bordas transparentes criadas pelo desfoque.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && prefs.backgroundBlur > 0.01f) {
        modifier = modifier
            .graphicsLayer(scaleX = 1.06f, scaleY = 1.06f)
            .blur((prefs.backgroundBlur * 28f).dp)
    }

    Box(modifier) {
        when (prefs.backgroundType) {
            BackgroundType.SISTEMA -> Unit
            BackgroundType.TEMA -> {
                if (prefs.launcherTheme == LauncherTheme.HARRY_POTTER) {
                    HarryPotterBackground(prefs)
                } else {
                    AnimatedGradientBackground(prefs)
                }
            }
            BackgroundType.ANIMADO -> AnimatedGradientBackground(prefs)
            BackgroundType.IMAGEM, BackgroundType.GIF -> UriImageBackground(prefs)
            BackgroundType.VIDEO -> VideoBackground(prefs)
        }
    }
    if (prefs.backgroundDim > 0.01f) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = prefs.backgroundDim.coerceIn(0f, 0.85f)))
        )
    }
}

/** Gradiente com "bolhas" de vidro se movendo — wallpaper animado embutido. */
@Composable
fun AnimatedGradientBackground(prefs: LauncherPrefs) {
    val palette = paletteFor(prefs.animatedPalette)
    val phase: Float = if (prefs.pauseAnimations) {
        0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "wallpaper")
        val duration = (24_000f / prefs.animationSpeed.coerceIn(0.2f, 3f)).toInt()
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wallpaperPhase"
        )
        value
    }

    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(palette.colors[0], palette.colors[1].copy(alpha = 0.85f), palette.colors[0])
            )
        )
        val angle = phase * (Math.PI * 2).toFloat()
        val blobs = listOf(
            Triple(0.28f, 0.30f, 0.55f),
            Triple(0.78f, 0.62f, 0.65f),
            Triple(0.55f, 0.88f, 0.45f),
            Triple(0.12f, 0.78f, 0.38f)
        )
        blobs.forEachIndexed { index, (cx, cy, radiusFraction) ->
            val drift = 0.07f
            val x = (cx + drift * sin(angle + index * 1.7f)) * size.width
            val y = (cy + drift * cos(angle * 0.8f + index * 2.3f)) * size.height
            val radius = radiusFraction * size.minDimension
            val color = palette.colors[(index + 1) % palette.colors.size]
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.75f), color.copy(alpha = 0f)),
                    center = Offset(x, y),
                    radius = radius
                ),
                radius = radius,
                center = Offset(x, y)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Imagem / GIF da galeria
// ---------------------------------------------------------------------------

private fun loadDrawable(context: Context, uri: Uri): Drawable? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
            // Limita o tamanho decodificado para não estourar a memória com
            // fotos/GIFs enormes; 1600px já cobre a tela com folga.
            val maxSide = 1600
            val w = info.size.width
            val h = info.size.height
            if (w > maxSide || h > maxSide) {
                val scale = maxSide.toFloat() / maxOf(w, h)
                decoder.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1)
                )
            }
        }
    } else {
        context.contentResolver.openInputStream(uri)?.use { input ->
            Drawable.createFromStream(input, uri.toString())
        }
    }
}.getOrNull()

@Composable
fun UriImageBackground(prefs: LauncherPrefs) {
    val context = LocalContext.current
    val uriString = prefs.backgroundUri
    var drawable by remember(uriString) { mutableStateOf<Drawable?>(null) }

    LaunchedEffect(uriString) {
        drawable = if (uriString.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                loadDrawable(context, Uri.parse(uriString))
            }
        }
    }

    val current = drawable
    if (current == null) {
        // Sem arquivo válido, cai para o gradiente animado em vez de tela preta.
        AnimatedGradientBackground(prefs)
        return
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        },
        update = { imageView ->
            if (imageView.drawable !== current) {
                imageView.setImageDrawable(current)
            }
            // GIF animado (AnimatedImageDrawable, API 28+). Em APIs antigas o
            // GIF aparece como imagem estática (primeiro quadro).
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                current is AnimatedImageDrawable
            ) {
                current.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                if (prefs.pauseAnimations) current.stop() else current.start()
            }
        }
    )
}

// ---------------------------------------------------------------------------
// Vídeo da galeria (MP4/WebM) em loop, mudo
// ---------------------------------------------------------------------------

@Composable
fun VideoBackground(prefs: LauncherPrefs) {
    val context = LocalContext.current
    val uriString = prefs.backgroundUri
    if (uriString.isBlank()) {
        AnimatedGradientBackground(prefs)
        return
    }

    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayer by remember(uriString) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(uriString) { mutableStateOf(false) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            // VideoView que preenche a tela inteira (wallpaper), sem letterbox.
            object : VideoView(ctx) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    setMeasuredDimension(
                        MeasureSpec.getSize(widthMeasureSpec),
                        MeasureSpec.getSize(heightMeasureSpec)
                    )
                }
            }.apply {
                setOnPreparedListener { player: MediaPlayer ->
                    player.isLooping = true
                    player.setVolume(0f, 0f)
                    mediaPlayer = player
                    prepared = true
                }
                setOnErrorListener { _, _, _ -> true }
                videoView = this
            }
        },
        update = { view ->
            if (view.tag != uriString) {
                view.tag = uriString
                prepared = false
                runCatching { view.setVideoURI(Uri.parse(uriString)) }
            }
        }
    )

    // Velocidade + pausa (configuração e economia de bateria).
    LaunchedEffect(videoView, prepared, prefs.pauseAnimations, prefs.animationSpeed) {
        val view = videoView ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        runCatching {
            val player = mediaPlayer
            if (player != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val params = player.playbackParams
                params.speed = prefs.animationSpeed.coerceIn(0.25f, 2f)
                player.playbackParams = params
            }
        }
        if (prefs.pauseAnimations) {
            if (view.isPlaying) view.pause()
        } else if (!view.isPlaying) {
            view.start()
        }
    }

    // Pausa o vídeo quando o launcher sai de cena (outro app aberto etc.).
    val activity = context as? ComponentActivity
    DisposableEffect(activity, videoView, prefs.pauseAnimations, prepared) {
        val view = videoView
        if (activity == null || view == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> if (view.isPlaying) view.pause()
                    Lifecycle.Event.ON_RESUME ->
                        if (!prefs.pauseAnimations && prepared && !view.isPlaying) view.start()
                    else -> Unit
                }
            }
            activity.lifecycle.addObserver(observer)
            onDispose { activity.lifecycle.removeObserver(observer) }
        }
    }

}

// ---------------------------------------------------------------------------
// Efeito de profundidade estilo iOS (recorte do assunto sobre o relógio)
// ---------------------------------------------------------------------------

private fun depthFile(context: Context) =
    java.io.File(context.filesDir, "depth_foreground.png")

private fun depthMetaFile(context: Context) =
    java.io.File(context.filesDir, "depth_foreground.meta")

private fun decodePhotoBitmap(context: Context, uri: Uri): android.graphics.Bitmap? =
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val maxSide = 1600
                val w = info.size.width
                val h = info.size.height
                if (w > maxSide || h > maxSide) {
                    val scale = maxSide.toFloat() / maxOf(w, h)
                    decoder.setTargetSize(
                        (w * scale).toInt().coerceAtLeast(1),
                        (h * scale).toInt().coerceAtLeast(1)
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { input ->
                android.graphics.BitmapFactory.decodeStream(input)
            }
        }
    }.getOrNull()

/**
 * Segmenta o assunto principal da foto com o ML Kit Subject Segmentation,
 * tudo no aparelho, e guarda o recorte (PNG com transparência) no
 * armazenamento interno. Retorna uma mensagem amigável para a UI.
 */
suspend fun processDepthPhoto(context: Context, uriString: String, force: Boolean): String {
    if (uriString.isBlank()) return "Escolha uma foto primeiro."
    val meta = depthMetaFile(context)
    if (!force && depthFile(context).exists() &&
        runCatching { meta.readText() }.getOrNull() == uriString
    ) {
        return "Profundidade já processada para esta foto."
    }
    return withContext(Dispatchers.IO) {
        val bitmap = decodePhotoBitmap(context, Uri.parse(uriString))
            ?: return@withContext "Não consegui abrir a foto para o efeito de profundidade."
        val options = com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
        val segmenter =
            com.google.mlkit.vision.segmentation.subject.SubjectSegmentation.getClient(options)
        try {
            val input = com.google.mlkit.vision.common.InputImage.fromBitmap(bitmap, 0)
            val result = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                segmenter.process(input)
                    .addOnSuccessListener { r -> if (cont.isActive) cont.resume(r) }
                    .addOnFailureListener { e ->
                        if (cont.isActive) cont.resumeWith(Result.failure(e))
                    }
            }
            val foreground = result.foregroundBitmap
                ?: return@withContext "Não encontrei um assunto principal nesta foto; " +
                    "o wallpaper continua normal, sem profundidade."
            // Cobertura do recorte: assunto pequeno demais ou foto inteira
            // não geram efeito útil.
            val step = maxOf(1, (foreground.width * foreground.height) / 20000)
            var opaque = 0
            var total = 0
            var i = 0
            val pixels = IntArray(foreground.width * foreground.height)
            foreground.getPixels(
                pixels, 0, foreground.width, 0, 0, foreground.width, foreground.height
            )
            while (i < pixels.size) {
                total++
                if (android.graphics.Color.alpha(pixels[i]) > 40) opaque++
                i += step
            }
            val coverage = if (total == 0) 0f else opaque.toFloat() / total
            if (coverage < 0.01f || coverage > 0.97f) {
                depthFile(context).delete()
                meta.delete()
                return@withContext "Não encontrei um assunto principal claro nesta foto; " +
                    "o wallpaper continua normal, sem profundidade."
            }
            depthFile(context).outputStream().use { out ->
                foreground.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
            meta.writeText(uriString)
            "Profundidade pronta: o assunto da foto fica na frente do relógio."
        } catch (e: Exception) {
            "A segmentação não funcionou agora (o modelo pode estar baixando). " +
                "Tente reprocessar em alguns instantes; o wallpaper continua normal."
        } finally {
            runCatching { segmenter.close() }
        }
    }
}

/**
 * Camada do recorte do assunto, desenhada sobre o relógio da home, com
 * parallax pelo acelerômetro. Não intercepta toques.
 */
@Composable
fun DepthForeground(prefs: LauncherPrefs) {
    if (!prefs.depthEnabled || prefs.backgroundType != BackgroundType.IMAGEM ||
        prefs.backgroundUri.isBlank()
    ) return
    val context = LocalContext.current
    var bitmap by remember(prefs.backgroundUri) {
        mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    LaunchedEffect(prefs.backgroundUri) {
        bitmap = withContext(Dispatchers.IO) {
            val metaOk = runCatching {
                depthMetaFile(context).readText() == prefs.backgroundUri
            }.getOrDefault(false)
            if (!metaOk) {
                processDepthPhoto(context, prefs.backgroundUri, force = false)
            }
            runCatching {
                android.graphics.BitmapFactory.decodeFile(depthFile(context).absolutePath)
                    ?.let { bmp ->
                        // Só mostra se o recorte é da foto atual.
                        val stillOk = runCatching {
                            depthMetaFile(context).readText() == prefs.backgroundUri
                        }.getOrDefault(false)
                        if (stillOk) bmp.asImageBitmap() else null
                    }
            }.getOrNull()
        }
    }
    val image = bitmap ?: return

    var tiltX by remember { mutableStateOf(0f) }
    var tiltY by remember { mutableStateOf(0f) }
    val parallaxOn = !prefs.pauseAnimations && prefs.depthParallax > 0.01f
    DisposableEffect(parallaxOn) {
        if (!parallaxOn) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE)
                as? android.hardware.SensorManager
            val sensor = sensorManager?.getDefaultSensor(
                android.hardware.Sensor.TYPE_ACCELEROMETER
            )
            val listener = object : android.hardware.SensorEventListener {
                override fun onSensorChanged(event: android.hardware.SensorEvent) {
                    // Passa-baixa simples para o movimento ficar suave.
                    tiltX += ((-event.values[0] / 9.8f) - tiltX) * 0.08f
                    tiltY += (((event.values[1] - 9.8f) / 9.8f) - tiltY) * 0.08f
                }
                override fun onAccuracyChanged(
                    sensor: android.hardware.Sensor?, accuracy: Int
                ) = Unit
            }
            if (sensorManager != null && sensor != null) {
                sensorManager.registerListener(
                    listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI
                )
            }
            onDispose { sensorManager?.unregisterListener(listener) }
        }
    }

    val maxShift = 22f * prefs.depthParallax
    androidx.compose.foundation.Image(
        bitmap = image,
        contentDescription = null,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .graphicsLayer {
                translationX = tiltX * maxShift * density
                translationY = (tiltY * maxShift + prefs.depthOffsetY) * density
                scaleX = prefs.depthScale
                scaleY = prefs.depthScale
            }
    )
}
