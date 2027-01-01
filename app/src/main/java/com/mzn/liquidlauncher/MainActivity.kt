package com.mzn.liquidlauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.app.WallpaperManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------
// Modelo
// ---------------------------------------------------------------------------

data class AppEntry(
    val label: String,
    val packageName: String,
    val className: String,
    val icon: ImageBitmap?
) {
    val key: String get() = "$packageName/$className"
}

enum class ThemeMode { AUTOMATICO, CLARO, ESCURO }

enum class Screen { HOME, DRAWER, SETTINGS, TOOLS, LEVEL, MONITOR, CONTROL }

enum class BackgroundType { SISTEMA, TEMA, IMAGEM, GIF, VIDEO, ANIMADO }

enum class IconAnimation { NENHUM, FLUTUAR, BALANCO, BRILHO, PULSO }

enum class IconAnimationScope { HOME_E_DOCK, TODOS }

data class LauncherPrefs(
    val launcherTheme: LauncherTheme = LauncherTheme.LIQUID_GLASS,
    val glassAlpha: Float = 0.35f,          // transparência do vidro (0..1)
    val tintArgb: Int = 0xFFFFFFFF.toInt(), // cor/tint do vidro
    val glassIntensity: Float = 0.6f,       // brilho/borda do vidro (blur simulado)
    val cornerRadius: Float = 28f,          // raio dos cantos (dp)
    val iconSize: Float = 58f,              // tamanho dos ícones (dp)
    val columns: Int = 4,                   // colunas da grade
    val showLabels: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.AUTOMATICO,
    val favorites: Set<String> = emptySet(),
    val dock: Set<String> = emptySet(),
    // Papel de parede
    val backgroundType: BackgroundType = BackgroundType.SISTEMA,
    val backgroundUri: String = "",
    val backgroundDim: Float = 0.15f,       // escurecimento sobre o fundo
    val backgroundBlur: Float = 0f,         // blur simulado (API 31+)
    val animatedPalette: Int = 0,           // paleta do fundo animado embutido
    val animationSpeed: Float = 1f,         // velocidade das animações
    val pauseAnimations: Boolean = false,   // economia de bateria
    // Ícones animados
    val iconAnimation: IconAnimation = IconAnimation.FLUTUAR,
    val iconAnimationIntensity: Float = 0.5f,
    val iconAnimationSpeed: Float = 1f,
    val iconAnimationScope: IconAnimationScope = IconAnimationScope.HOME_E_DOCK,
    val tapBounce: Boolean = true,
    val liveIcons: Boolean = true,
    // Profundidade estilo iOS na foto de wallpaper
    val depthEnabled: Boolean = true,
    val depthParallax: Float = 0.5f,
    val depthScale: Float = 1f,
    val depthOffsetY: Float = 0f,
    // Ferramentas
    val autoCleanCache: Boolean = false,
    val hibernateApps: Set<String> = emptySet(),
    val protectedApps: Set<String> = emptySet(),
    val autoHibernateOnLock: Boolean = false,
    val bubbleSound: Boolean = false,
    val monitorIntervalSec: Int = 5,
    // Fase 1: layout livre, pastas, widgets, ocultos, nomes/ícones customizados
    val hiddenApps: Set<String> = emptySet(),
    val customLabelsJson: String = "",
    val customIconsJson: String = "",
    val homeLayoutJson: String = "",
    val dockLayoutJson: String = ""
)

class PrefsStore(context: Context) {
    private val sp = context.getSharedPreferences("liquid_launcher", Context.MODE_PRIVATE)

    fun load(): LauncherPrefs = LauncherPrefs(
        launcherTheme = runCatching {
            LauncherTheme.valueOf(sp.getString("launcherTheme", LauncherTheme.LIQUID_GLASS.name)!!)
        }.getOrDefault(LauncherTheme.LIQUID_GLASS),
        glassAlpha = sp.getFloat("glassAlpha", 0.35f),
        tintArgb = sp.getInt("tintArgb", 0xFFFFFFFF.toInt()),
        glassIntensity = sp.getFloat("glassIntensity", 0.6f),
        cornerRadius = sp.getFloat("cornerRadius", 28f),
        iconSize = sp.getFloat("iconSize", 58f),
        columns = sp.getInt("columns", 4),
        showLabels = sp.getBoolean("showLabels", true),
        themeMode = runCatching {
            ThemeMode.valueOf(sp.getString("themeMode", ThemeMode.AUTOMATICO.name)!!)
        }.getOrDefault(ThemeMode.AUTOMATICO),
        favorites = sp.getStringSet("favorites", emptySet())?.toSet() ?: emptySet(),
        dock = sp.getStringSet("dock", emptySet())?.toSet() ?: emptySet(),
        backgroundType = runCatching {
            BackgroundType.valueOf(sp.getString("backgroundType", BackgroundType.SISTEMA.name)!!)
        }.getOrDefault(BackgroundType.SISTEMA),
        backgroundUri = sp.getString("backgroundUri", "") ?: "",
        backgroundDim = sp.getFloat("backgroundDim", 0.15f),
        backgroundBlur = sp.getFloat("backgroundBlur", 0f),
        animatedPalette = sp.getInt("animatedPalette", 0),
        animationSpeed = sp.getFloat("animationSpeed", 1f),
        pauseAnimations = sp.getBoolean("pauseAnimations", false),
        iconAnimation = runCatching {
            IconAnimation.valueOf(sp.getString("iconAnimation", IconAnimation.FLUTUAR.name)!!)
        }.getOrDefault(IconAnimation.FLUTUAR),
        iconAnimationIntensity = sp.getFloat("iconAnimationIntensity", 0.5f),
        iconAnimationSpeed = sp.getFloat("iconAnimationSpeed", 1f),
        iconAnimationScope = runCatching {
            IconAnimationScope.valueOf(
                sp.getString("iconAnimationScope", IconAnimationScope.HOME_E_DOCK.name)!!
            )
        }.getOrDefault(IconAnimationScope.HOME_E_DOCK),
        tapBounce = sp.getBoolean("tapBounce", true),
        liveIcons = sp.getBoolean("liveIcons", true),
        depthEnabled = sp.getBoolean("depthEnabled", true),
        depthParallax = sp.getFloat("depthParallax", 0.5f),
        depthScale = sp.getFloat("depthScale", 1f),
        depthOffsetY = sp.getFloat("depthOffsetY", 0f),
        autoCleanCache = sp.getBoolean("autoCleanCache", false),
        hibernateApps = sp.getStringSet("hibernateApps", emptySet())?.toSet() ?: emptySet(),
        protectedApps = sp.getStringSet("protectedApps", emptySet())?.toSet() ?: emptySet(),
        autoHibernateOnLock = sp.getBoolean("autoHibernateOnLock", false),
        bubbleSound = sp.getBoolean("bubbleSound", false),
        monitorIntervalSec = sp.getInt("monitorIntervalSec", 5),
        hiddenApps = sp.getStringSet("hiddenApps", emptySet())?.toSet() ?: emptySet(),
        customLabelsJson = sp.getString("customLabelsJson", "") ?: "",
        customIconsJson = sp.getString("customIconsJson", "") ?: "",
        homeLayoutJson = sp.getString("homeLayoutJson", "") ?: "",
        dockLayoutJson = sp.getString("dockLayoutJson", "") ?: ""
    )

    fun save(p: LauncherPrefs) {
        sp.edit()
            .putString("launcherTheme", p.launcherTheme.name)
            .putFloat("glassAlpha", p.glassAlpha)
            .putInt("tintArgb", p.tintArgb)
            .putFloat("glassIntensity", p.glassIntensity)
            .putFloat("cornerRadius", p.cornerRadius)
            .putFloat("iconSize", p.iconSize)
            .putInt("columns", p.columns)
            .putBoolean("showLabels", p.showLabels)
            .putString("themeMode", p.themeMode.name)
            .putStringSet("favorites", p.favorites)
            .putStringSet("dock", p.dock)
            .putString("backgroundType", p.backgroundType.name)
            .putString("backgroundUri", p.backgroundUri)
            .putFloat("backgroundDim", p.backgroundDim)
            .putFloat("backgroundBlur", p.backgroundBlur)
            .putInt("animatedPalette", p.animatedPalette)
            .putFloat("animationSpeed", p.animationSpeed)
            .putBoolean("pauseAnimations", p.pauseAnimations)
            .putString("iconAnimation", p.iconAnimation.name)
            .putFloat("iconAnimationIntensity", p.iconAnimationIntensity)
            .putFloat("iconAnimationSpeed", p.iconAnimationSpeed)
            .putString("iconAnimationScope", p.iconAnimationScope.name)
            .putBoolean("tapBounce", p.tapBounce)
            .putBoolean("liveIcons", p.liveIcons)
            .putBoolean("depthEnabled", p.depthEnabled)
            .putFloat("depthParallax", p.depthParallax)
            .putFloat("depthScale", p.depthScale)
            .putFloat("depthOffsetY", p.depthOffsetY)
            .putBoolean("autoCleanCache", p.autoCleanCache)
            .putStringSet("hibernateApps", p.hibernateApps)
            .putStringSet("protectedApps", p.protectedApps)
            .putBoolean("autoHibernateOnLock", p.autoHibernateOnLock)
            .putBoolean("bubbleSound", p.bubbleSound)
            .putInt("monitorIntervalSec", p.monitorIntervalSec)
            .putStringSet("hiddenApps", p.hiddenApps)
            .putString("customLabelsJson", p.customLabelsJson)
            .putString("customIconsJson", p.customIconsJson)
            .putString("homeLayoutJson", p.homeLayoutJson)
            .putString("dockLayoutJson", p.dockLayoutJson)
            .apply()
    }
}

// ---------------------------------------------------------------------------
// Apps instalados
// ---------------------------------------------------------------------------

private fun Drawable.toImageBitmap(sizePx: Int = 192): ImageBitmap? = runCatching {
    val bitmap = if (this is BitmapDrawable && this.bitmap != null) {
        Bitmap.createScaledBitmap(this.bitmap, sizePx, sizePx, true)
    } else {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        bmp
    }
    bitmap.asImageBitmap()
}.getOrNull()

private fun loadLaunchableApps(context: Context): List<AppEntry> {
    val pm: PackageManager = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved: List<ResolveInfo> = pm.queryIntentActivities(intent, 0)
    return resolved
        .filter { it.activityInfo.packageName != context.packageName }
        .map { info ->
            AppEntry(
                label = info.loadLabel(pm).toString(),
                packageName = info.activityInfo.packageName,
                className = info.activityInfo.name,
                icon = info.loadIcon(pm).toImageBitmap()
            )
        }
        .distinctBy { it.key }
        .sortedBy { it.label.lowercase(Locale("pt", "BR")) }
}

fun launchApp(context: Context, app: AppEntry) {
    val intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
        component = ComponentName(app.packageName, app.className)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
    }
    runCatching { context.startActivity(intent) }
}

fun openAppInfo(context: Context, app: AppEntry) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", app.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

fun uninstallApp(context: Context, app: AppEntry) {
    val intent = Intent(
        Intent.ACTION_DELETE,
        Uri.fromParts("package", app.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

// ---------------------------------------------------------------------------
// Activity
// ---------------------------------------------------------------------------

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LiquidLauncherApp() }
    }
}

// ---------------------------------------------------------------------------
// Visual Liquid Glass
// ---------------------------------------------------------------------------

/**
 * Painel de "vidro": fundo translúcido com tint, borda luminosa em gradiente
 * e sombra suave. O Android não permite desfocar o wallpaper de outro app de
 * forma geral (o blur de fundo depende do fabricante/API), então o efeito é
 * vidro translúcido sobre o papel de parede real, visível pela janela.
 */
@Composable
fun GlassPanel(
    prefs: LauncherPrefs,
    modifier: Modifier = Modifier,
    radiusDp: Float = prefs.cornerRadius,
    tileTint: Color? = null,
    content: @Composable () -> Unit
) {
    val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
    // No tema Harry Potter, tile de ícone é círculo marrom/laranja/creme
    // (como os botões da referência) e painel grande é pergaminho com
    // borda dourada. No Liquid Glass, o vidro translúcido de sempre.
    val shape = if (isHp && tileTint != null) CircleShape else RoundedCornerShape(radiusDp.dp)
    val tint = Color(prefs.tintArgb)
    val borderAlpha = 0.15f + 0.55f * prefs.glassIntensity
    val backgroundBrush: Brush
    val borderBrush: Brush
    val borderWidth = if (isHp) 1.5.dp else 1.dp
    if (isHp && tileTint != null) {
        backgroundBrush = Brush.verticalGradient(
            listOf(tileTint.copy(alpha = 0.92f), tileTint)
        )
        borderBrush = Brush.verticalGradient(
            listOf(HpColors.gold.copy(alpha = 0.95f), HpColors.brown.copy(alpha = 0.75f))
        )
    } else if (isHp) {
        val alpha = prefs.glassAlpha.coerceIn(0.55f, 1f)
        backgroundBrush = Brush.verticalGradient(
            listOf(
                HpColors.parchmentLight.copy(alpha = alpha),
                HpColors.parchment.copy(alpha = alpha)
            )
        )
        borderBrush = Brush.verticalGradient(
            listOf(HpColors.gold.copy(alpha = 0.9f), HpColors.brown.copy(alpha = 0.55f))
        )
    } else {
        backgroundBrush = Brush.verticalGradient(
            listOf(
                tint.copy(alpha = (prefs.glassAlpha + 0.12f).coerceAtMost(1f)),
                tint.copy(alpha = prefs.glassAlpha)
            )
        )
        borderBrush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = borderAlpha),
                Color.White.copy(alpha = borderAlpha * 0.25f)
            )
        )
    }
    Box(
        modifier = modifier
            .shadow(elevation = 12.dp, shape = shape, clip = false)
            .clip(shape)
            .background(backgroundBrush)
            .border(width = borderWidth, brush = borderBrush, shape = shape)
    ) { content() }
}

@Composable
fun contentColorFor(prefs: LauncherPrefs): Color {
    if (prefs.launcherTheme == LauncherTheme.HARRY_POTTER) return HpColors.darkBrown
    val dark = when (prefs.themeMode) {
        ThemeMode.ESCURO -> true
        ThemeMode.CLARO -> false
        ThemeMode.AUTOMATICO -> isSystemInDarkTheme()
    }
    return if (dark) Color.White else Color(0xFF111827)
}

@Composable
fun LiquidLauncherApp() {
    val context = LocalContext.current
    val store = remember { PrefsStore(context) }
    var prefs by remember { mutableStateOf(store.load()) }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var screen by remember { mutableStateOf(Screen.HOME) }
    var menuApp by remember { mutableStateOf<AppEntry?>(null) }

    fun update(transform: (LauncherPrefs) -> LauncherPrefs) {
        prefs = transform(prefs)
        store.save(prefs)
    }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }
    androidx.compose.runtime.DisposableEffect(prefs.autoHibernateOnLock, prefs.hibernateApps, prefs.protectedApps) {
        val receiver = if (prefs.autoHibernateOnLock) registerScreenOffHibernate(context, prefs) else null
        onDispose { receiver?.let { runCatching { context.unregisterReceiver(it) } } }
    }

    val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
    val dark = !isHp && when (prefs.themeMode) {
        ThemeMode.ESCURO -> true
        ThemeMode.CLARO -> false
        ThemeMode.AUTOMATICO -> isSystemInDarkTheme()
    }
    val colorScheme = if (isHp) {
        lightColorScheme(
            primary = HpColors.brown,
            onPrimary = HpColors.cream,
            primaryContainer = HpColors.orange,
            onPrimaryContainer = HpColors.darkBrown,
            secondary = HpColors.burgundy,
            onSecondary = HpColors.cream,
            background = HpColors.parchment,
            onBackground = HpColors.darkBrown,
            surface = HpColors.parchmentLight,
            onSurface = HpColors.darkBrown,
            surfaceVariant = HpColors.parchment,
            onSurfaceVariant = HpColors.deepBrown,
            outline = HpColors.gold
        )
    } else if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = colorScheme) {
        // Fundo: no modo SISTEMA a janela é transparente e o wallpaper do
        // Android aparece atrás; nos outros modos o launcher desenha o
        // próprio papel de parede (imagem, GIF, vídeo ou animado embutido).
        Box(Modifier.fillMaxSize()) {
            LauncherBackground(prefs)
            when (screen) {
                Screen.HOME -> Phase1Home(
                    apps = apps,
                    prefs = prefs,
                    onUpdate = ::update,
                    onOpenDrawer = { screen = Screen.DRAWER },
                    onOpenSettings = { screen = Screen.SETTINGS },
                    onOpenTools = { screen = Screen.TOOLS },
                    onOpenControl = { screen = Screen.CONTROL },
                    onLongPress = { menuApp = it }
                )
                Screen.DRAWER -> Phase1Drawer(
                    apps = apps,
                    prefs = prefs,
                    onBack = { screen = Screen.HOME },
                    onLongPress = { menuApp = it }
                )
                Screen.SETTINGS -> SettingsScreen(
                    apps = apps,
                    prefs = prefs,
                    onUpdate = ::update,
                    onReloadPrefs = { prefs = store.load() },
                    onBack = { screen = Screen.HOME },
                    onOpenTools = { screen = Screen.TOOLS }
                )
                Screen.TOOLS -> ToolsScreen(
                    apps = apps, prefs = prefs, onUpdate = ::update,
                    onBack = { screen = Screen.HOME },
                    onOpenLevel = { screen = Screen.LEVEL },
                    onOpenMonitor = { screen = Screen.MONITOR }
                )
                Screen.LEVEL -> BubbleLevelScreen(prefs, ::update) { screen = Screen.TOOLS }
                Screen.MONITOR -> MonitorScreen(prefs, ::update) { screen = Screen.TOOLS }
                Screen.CONTROL -> ControlCenterScreen(prefs) { screen = Screen.HOME }
            }
        }

        menuApp?.let { app ->
            Phase1AppMenu(
                app = app,
                apps = apps,
                prefs = prefs,
                onDismiss = { menuApp = null },
                onUpdate = ::update
            )
        }
    }
}

@Composable
fun ClockHeader(prefs: LauncherPrefs, compact: Boolean) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(10_000)
        }
    }
    val locale = Locale("pt", "BR")
    val time = SimpleDateFormat("HH:mm", locale).format(now)
    val date = SimpleDateFormat("EEEE, d 'de' MMMM", locale).format(now)
        .replaceFirstChar { it.uppercase(locale) }
    val color = contentColorFor(prefs)
    val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
    Column(horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally) {
        if (isHp) {
            // Selo 9¾ + chapéu, como na referência do tema.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .background(HpColors.brown)
                        .border(1.5.dp, HpColors.gold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "9¾", color = HpColors.cream, fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif
                    )
                }
                SortingHatMark(Modifier.size(46.dp))
            }
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text = if (isHp) date.uppercase(locale) else date,
            color = if (isHp) HpColors.burgundy else color.copy(alpha = 0.85f),
            fontSize = if (compact) 15.sp else 17.sp,
            fontWeight = if (isHp) FontWeight.Bold else FontWeight.Medium,
            fontFamily = if (isHp) FontFamily.Serif else FontFamily.Default,
            letterSpacing = if (isHp) 1.5.sp else 0.sp
        )
        Text(
            text = time,
            color = color,
            fontSize = if (compact) 56.sp else 84.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = if (isHp) FontFamily.Serif else FontFamily.Default,
            style = if (isHp) TextStyle(
                shadow = Shadow(
                    color = HpColors.cream.copy(alpha = 0.8f),
                    offset = Offset(0f, 3f),
                    blurRadius = 6f
                )
            ) else TextStyle.Default
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: AppEntry,
    prefs: LauncherPrefs,
    showLabel: Boolean = prefs.showLabels,
    animate: Boolean = true,
    labelOverride: String? = null,
    iconOverride: ImageBitmap? = null,
    onClickOverride: (() -> Unit)? = null,
    onLongPress: (AppEntry) -> Unit
) {
    val context = LocalContext.current
    val color = contentColorFor(prefs)

    // --- Ícone animado -----------------------------------------------------
    // Uma transição infinita leve por ícone, com fase deslocada por app para
    // não moverem todos juntos. Desligável nas configurações e limitado à
    // home/dock por padrão, para a gaveta não pesar.
    val effect = if (animate && !prefs.pauseAnimations) prefs.iconAnimation
    else IconAnimation.NENHUM
    val intensity = prefs.iconAnimationIntensity.coerceIn(0f, 1f)
    val phase: Float = if (effect == IconAnimation.NENHUM) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "icon-${app.key}")
        val baseDuration = when (effect) {
            IconAnimation.BRILHO -> 2600
            IconAnimation.BALANCO -> 900
            else -> 2200
        }
        val duration = (baseDuration / prefs.iconAnimationSpeed.coerceIn(0.3f, 2.5f)).toInt()
        val offset = (app.key.hashCode() and 0x3FF) % duration.coerceAtLeast(1)
        val value by transition.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = if (effect == IconAnimation.BRILHO) RepeatMode.Restart
                else RepeatMode.Reverse,
                initialStartOffset = StartOffset(offset)
            ),
            label = "iconPhase"
        )
        value
    }

    // Animação ao tocar (bounce de escala).
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val tapScale by animateFloatAsState(
        targetValue = if (prefs.tapBounce && pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "tapBounce"
    )

    val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
    val tileTint = if (isHp) HpColors.tileFor(app.key) else null
    val translationY = if (effect == IconAnimation.FLUTUAR) phase * 5f * intensity else 0f
    val rotation = if (effect == IconAnimation.BALANCO) phase * 5f * intensity else 0f
    val pulseScale = if (effect == IconAnimation.PULSO) 1f + phase * 0.05f * intensity else 1f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onClickOverride?.invoke() ?: launchApp(context, app) },
                onLongClick = { onLongPress(app) }
            )
            .padding(4.dp)
    ) {
        GlassPanel(
            prefs = prefs,
            radiusDp = (prefs.cornerRadius * 0.62f).coerceIn(10f, 34f),
            tileTint = tileTint,
            modifier = Modifier
                .size((prefs.iconSize + 14).dp)
                .graphicsLayer {
                    this.translationY = translationY
                    rotationZ = rotation
                    val scale = pulseScale * tapScale
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if ((iconOverride ?: app.icon) != null) {
                    Image(
                        bitmap = (iconOverride ?: app.icon)!!,
                        contentDescription = labelOverride ?: app.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(if (isHp) (prefs.iconSize * 0.84f).dp else prefs.iconSize.dp)
                            .clip(
                                if (isHp) CircleShape
                                else RoundedCornerShape((prefs.cornerRadius * 0.5f).dp)
                            )
                    )
                } else {
                    Text(
                        text = (labelOverride ?: app.label).take(1).uppercase(),
                        color = tileTint?.let { HpColors.onTile(it) } ?: color,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (isHp) FontFamily.Serif else FontFamily.Default
                    )
                }
                // Brilho varrendo o ícone (efeito shine).
                if (effect == IconAnimation.BRILHO) {
                    Box(
                        Modifier
                            .offset(x = (phase * (prefs.iconSize + 30f)).dp)
                            .width((14f + 22f * intensity).dp)
                            .fillMaxHeight()
                            .graphicsLayer { rotationZ = 18f }
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.18f + 0.4f * intensity),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = labelOverride ?: app.label,
                color = color,
                fontSize = 12.sp,
                fontWeight = if (isHp) FontWeight.SemiBold else FontWeight.Normal,
                style = if (isHp) TextStyle(
                    shadow = Shadow(
                        color = HpColors.cream.copy(alpha = 0.85f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 3f
                    )
                ) else TextStyle.Default,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.width((prefs.iconSize + 22).dp)
            )
        }
    }
}

/** Ícone "vivo" de relógio: hora atual, atualizada a cada segundo. */
@Composable
fun LiveClockTile(prefs: LauncherPrefs) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1_000)
        }
    }
    val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
    val color = if (isHp) HpColors.cream else contentColorFor(prefs)
    val labelColor = contentColorFor(prefs)
    val time = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(now)
    val seconds = SimpleDateFormat("ss", Locale("pt", "BR")).format(now)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
        GlassPanel(
            prefs = prefs,
            radiusDp = (prefs.cornerRadius * 0.62f).coerceIn(10f, 34f),
            tileTint = if (isHp) HpColors.brown else null,
            modifier = Modifier.size((prefs.iconSize + 14).dp)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        time, color = color, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                        fontFamily = if (isHp) FontFamily.Serif else FontFamily.Default
                    )
                    Text(
                        ":$seconds",
                        color = color.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        if (prefs.showLabels) {
            Spacer(Modifier.height(4.dp))
            Text("Relógio", color = labelColor, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

/** Ícone "vivo" de calendário: dia da semana, dia do mês e mês atuais. */
@Composable
fun LiveCalendarTile(prefs: LauncherPrefs) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(60_000)
        }
    }
    val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
    val color = contentColorFor(prefs)
    val locale = Locale("pt", "BR")
    val weekday = SimpleDateFormat("EEE", locale).format(now)
        .replace(".", "").uppercase(locale)
    val day = SimpleDateFormat("d", locale).format(now)
    val month = SimpleDateFormat("MMM", locale).format(now)
        .replace(".", "").uppercase(locale)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
        GlassPanel(
            prefs = prefs,
            radiusDp = (prefs.cornerRadius * 0.62f).coerceIn(10f, 34f),
            tileTint = if (isHp) HpColors.cream else null,
            modifier = Modifier.size((prefs.iconSize + 14).dp)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        weekday,
                        color = if (isHp) HpColors.burgundy else Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(day, color = color, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(
                        month,
                        color = color.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        if (prefs.showLabels) {
            Spacer(Modifier.height(4.dp))
            Text("Calendário", color = color, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun Dock(
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    vertical: Boolean,
    onOpenDrawer: () -> Unit,
    onLongPress: (AppEntry) -> Unit
) {
    val dockApps = apps.filter { it.key in prefs.dock }.take(5)
        .ifEmpty { apps.take(4) }
    GlassPanel(
        prefs = prefs,
        radiusDp = prefs.cornerRadius + 8f,
        modifier = if (vertical) Modifier.fillMaxHeight().padding(10.dp)
        else Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (vertical) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                dockApps.forEach { AppIcon(it, prefs, showLabel = false, onLongPress = onLongPress) }
                DrawerButton(prefs, onOpenDrawer)
            }
        } else {
            Row(
                modifier = Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                dockApps.forEach { AppIcon(it, prefs, showLabel = false, onLongPress = onLongPress) }
                DrawerButton(prefs, onOpenDrawer)
            }
        }
    }
}

@Composable
fun DrawerButton(prefs: LauncherPrefs, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(4.dp)
    ) {
        val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
        GlassPanel(
            prefs = prefs,
            radiusDp = (prefs.cornerRadius * 0.62f).coerceIn(10f, 34f),
            tileTint = if (isHp) HpColors.orange else null,
            modifier = Modifier.size((prefs.iconSize + 14).dp)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Apps,
                    contentDescription = "Todos os apps",
                    tint = if (isHp) HpColors.darkBrown else contentColorFor(prefs),
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
fun HomeScreen(
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTools: () -> Unit,
    onLongPress: (AppEntry) -> Unit
) {
    val favorites = apps.filter { it.key in prefs.favorites }
        .ifEmpty { apps.take(prefs.columns * 3) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val landscape = maxWidth > maxHeight
        val columns = if (landscape) prefs.columns + 3 else prefs.columns

        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(0.34f)
                        .fillMaxHeight()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        ClockHeader(prefs, compact = true)
                        DepthForeground(prefs)
                    }
                    Column {
                        SettingsPill(prefs, onOpenSettings)
                        Spacer(Modifier.height(8.dp))
                        ToolsPill(prefs, onOpenTools)
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(0.66f).fillMaxHeight(),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (prefs.liveIcons) {
                        item(key = "__live_clock") { LiveClockTile(prefs) }
                        item(key = "__live_calendar") { LiveCalendarTile(prefs) }
                    }
                    items(favorites, key = { it.key }) { app ->
                        AppIcon(app, prefs, onLongPress = onLongPress)
                    }
                }
                Dock(apps, prefs, vertical = true, onOpenDrawer, onLongPress)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ToolsPill(prefs, onOpenTools)
                    SettingsPill(prefs, onOpenSettings)
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ClockHeader(prefs, compact = false)
                    DepthForeground(prefs)
                }
                Spacer(Modifier.height(10.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (prefs.liveIcons) {
                        item(key = "__live_clock") { LiveClockTile(prefs) }
                        item(key = "__live_calendar") { LiveCalendarTile(prefs) }
                    }
                    items(favorites, key = { it.key }) { app ->
                        AppIcon(app, prefs, onLongPress = onLongPress)
                    }
                }
                Dock(apps, prefs, vertical = false, onOpenDrawer, onLongPress)
            }
        }
    }
}

@Composable
fun SettingsPill(prefs: LauncherPrefs, onClick: () -> Unit) {
    GlassPanel(prefs = prefs, radiusDp = 999f) {
        Row(
            modifier = Modifier.clickable { onClick() }.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Settings,
                contentDescription = "Configurações do launcher",
                tint = contentColorFor(prefs),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text("Personalizar", color = contentColorFor(prefs), fontSize = 14.sp)
        }
    }
}

@Composable
fun ToolsPill(prefs: LauncherPrefs, onClick: () -> Unit) {
    GlassPanel(prefs = prefs, radiusDp = 999f) {
        Row(
            modifier = Modifier.clickable { onClick() }.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ferramentas", color = contentColorFor(prefs), fontSize = 14.sp)
        }
    }
}

@Composable
fun DrawerScreen(
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    onBack: () -> Unit,
    onLongPress: (AppEntry) -> Unit
) {
    BackHandler { onBack() }
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val color = contentColorFor(prefs)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val landscape = maxWidth > maxHeight
        val columns = if (landscape) prefs.columns + 4 else prefs.columns
        GlassPanel(
            prefs = prefs,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Todos os apps",
                        color = color,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = color)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Buscar app") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                if (filtered.isEmpty()) {
                    Text(
                        if (apps.isEmpty()) "Carregando apps…" else "Nenhum app encontrado.",
                        color = color.copy(alpha = 0.8f)
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(filtered, key = { it.key }) { app ->
                            AppIcon(
                                app,
                                prefs,
                                animate = prefs.iconAnimationScope ==
                                    IconAnimationScope.TODOS,
                                onLongPress = onLongPress
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppMenuDialog(
    app: AppEntry,
    prefs: LauncherPrefs,
    onDismiss: () -> Unit,
    onUpdate: ((LauncherPrefs) -> LauncherPrefs) -> Unit
) {
    val context = LocalContext.current
    val color = contentColorFor(prefs)
    val isFavorite = app.key in prefs.favorites
    val inDock = app.key in prefs.dock

    Dialog(onDismissRequest = onDismiss) {
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (app.icon != null) {
                        Image(
                            bitmap = app.icon,
                            contentDescription = app.label,
                            modifier = Modifier.size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column {
                        Text(app.label, color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(app.packageName, color = color.copy(alpha = 0.7f), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))

                MenuRow("Abrir", Icons.Filled.Apps, color) {
                    onDismiss(); launchApp(context, app)
                }
                MenuRow(
                    if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    color
                ) {
                    onUpdate { p ->
                        p.copy(
                            favorites = if (isFavorite) p.favorites - app.key
                            else p.favorites + app.key
                        )
                    }
                    onDismiss()
                }
                MenuRow(
                    if (inDock) "Remover do dock" else "Adicionar ao dock",
                    Icons.Filled.PushPin,
                    color
                ) {
                    onUpdate { p ->
                        p.copy(dock = if (inDock) p.dock - app.key else p.dock + app.key)
                    }
                    onDismiss()
                }
                MenuRow("Informações do app", Icons.Filled.Info, color) {
                    onDismiss(); openAppInfo(context, app)
                }
                MenuRow("Desinstalar", Icons.Filled.Delete, Color(0xFFEF4444)) {
                    onDismiss(); uninstallApp(context, app)
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Cancelar")
                }
            }
        }
    }
}

@Composable
fun MenuRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = color, fontSize = 16.sp)
    }
}

private val tintPresets: List<Pair<String, Color>> = listOf(
    "Cristal" to Color(0xFFFFFFFF),
    "Grafite" to Color(0xFF1F2937),
    "Azul" to Color(0xFF2563EB),
    "Céu" to Color(0xFF38BDF8),
    "Roxo" to Color(0xFF8B5CF6),
    "Rosa" to Color(0xFFEC4899),
    "Verde" to Color(0xFF10B981),
    "Dourado" to Color(0xFFF59E0B),
    "Vermelho" to Color(0xFFEF4444)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    onUpdate: ((LauncherPrefs) -> LauncherPrefs) -> Unit,
    onBack: () -> Unit,
    onOpenTools: () -> Unit = {},
    onReloadPrefs: () -> Unit = {}
) {
    BackHandler { onBack() }
    val color = contentColorFor(prefs)
    var manageList by remember { mutableStateOf<String?>(null) } // "favorites" | "dock"

    // --- Papel de parede: seletores da galeria e ações do sistema ---
    val settingsContext = LocalContext.current
    val scope = rememberCoroutineScope()
    var wallpaperMessage by remember { mutableStateOf<String?>(null) }
    var confirmApplySystem by remember { mutableStateOf(false) }

    fun onWallpaperPicked(uri: Uri?, video: Boolean) {
        if (uri == null) return
        // Permissão duradoura: o launcher continua lendo o arquivo após
        // reiniciar, sem pedir acesso de novo.
        runCatching {
            settingsContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val mime = runCatching {
            settingsContext.contentResolver.getType(uri)
        }.getOrNull().orEmpty()
        val type = when {
            video -> BackgroundType.VIDEO
            mime.equals("image/gif", ignoreCase = true) -> BackgroundType.GIF
            else -> BackgroundType.IMAGEM
        }
        onUpdate { it.copy(backgroundType = type, backgroundUri = uri.toString()) }
        if (type == BackgroundType.IMAGEM && prefs.depthEnabled) {
            wallpaperMessage = "Processando profundidade da foto no aparelho…"
            scope.launch {
                wallpaperMessage = processDepthPhoto(settingsContext, uri.toString(), force = true)
            }
        }
        wallpaperMessage = when (type) {
            BackgroundType.VIDEO -> "Vídeo definido como fundo do launcher."
            BackgroundType.GIF -> "GIF animado definido como fundo do launcher."
            else -> "Imagem definida como fundo do launcher."
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> onWallpaperPicked(uri, video = false) }
    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> onWallpaperPicked(uri, video = true) }

    fun applyImageAsSystemWallpaper() {
        val uriString = prefs.backgroundUri
        if (uriString.isBlank()) return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(uriString)
                    settingsContext.contentResolver.openInputStream(uri)?.use { input ->
                        WallpaperManager.getInstance(settingsContext).setStream(input)
                    } ?: error("Não foi possível abrir a imagem")
                }.isSuccess
            }
            wallpaperMessage = if (ok) {
                "Imagem aplicada como papel de parede do sistema."
            } else {
                "Não consegui aplicar no sistema. A imagem continua como fundo do launcher."
            }
        }
    }

    fun openLiveWallpaperPicker() {
        val component = ComponentName(
            settingsContext,
            LiquidWallpaperService::class.java
        )
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { settingsContext.startActivity(intent) }.isSuccess
        if (!opened) {
            runCatching {
                settingsContext.startActivity(
                    Intent(Intent.ACTION_SET_WALLPAPER)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Personalizar",
                        color = color,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = color)
                    }
                }
                Text(
                    if (prefs.launcherTheme == LauncherTheme.HARRY_POTTER) {
                        "Tema Harry Potter ativo: pergaminho dourado, velas flutuantes " +
                            "e ícones circulares marrom, laranja e creme. " +
                            "Tudo é salvo automaticamente."
                    } else {
                        "Liquid Glass sobre o seu papel de parede. " +
                            "Tudo é salvo automaticamente."
                    },
                    color = color.copy(alpha = 0.75f),
                    fontSize = 14.sp
                )

                SectionTitle("Temas do launcher", color)
                Text(
                    "O tema troca o visual inteiro (fundo, painéis, ícones e relógio) " +
                        "sem mexer no seu layout, pastas e widgets. Depois dá para " +
                        "trocar só o papel de parede e manter o tema.",
                    color = color.copy(alpha = 0.75f),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ThemePreviewCard(
                        theme = LauncherTheme.LIQUID_GLASS,
                        selected = prefs.launcherTheme == LauncherTheme.LIQUID_GLASS,
                        modifier = Modifier.weight(1f)
                    ) { onUpdate { it.withTheme(LauncherTheme.LIQUID_GLASS) } }
                    ThemePreviewCard(
                        theme = LauncherTheme.HARRY_POTTER,
                        selected = prefs.launcherTheme == LauncherTheme.HARRY_POTTER,
                        modifier = Modifier.weight(1f)
                    ) { onUpdate { it.withTheme(LauncherTheme.HARRY_POTTER) } }
                }

                SectionTitle(
                    if (prefs.launcherTheme == LauncherTheme.HARRY_POTTER) "Painéis do tema"
                    else "Vidro",
                    color
                )
                SliderRow(
                    label = if (prefs.launcherTheme == LauncherTheme.HARRY_POTTER) "Opacidade dos painéis" else "Transparência do vidro",
                    valueText = "${(prefs.glassAlpha * 100).toInt()}% de opacidade",
                    value = prefs.glassAlpha,
                    range = 0.05f..0.95f,
                    color = color
                ) { v -> onUpdate { it.copy(glassAlpha = v) } }
                SliderRow(
                    label = if (prefs.launcherTheme == LauncherTheme.HARRY_POTTER) "Brilho das bordas douradas" else "Brilho e borda do vidro",
                    valueText = "${(prefs.glassIntensity * 100).toInt()}%",
                    value = prefs.glassIntensity,
                    range = 0f..1f,
                    color = color
                ) { v -> onUpdate { it.copy(glassIntensity = v) } }
                SliderRow(
                    label = "Cantos arredondados",
                    valueText = "${prefs.cornerRadius.toInt()} dp",
                    value = prefs.cornerRadius,
                    range = 8f..44f,
                    color = color
                ) { v -> onUpdate { it.copy(cornerRadius = v) } }

                if (prefs.launcherTheme == LauncherTheme.HARRY_POTTER) {
                    Text(
                        "As cores marrom, laranja, creme e dourado são do tema. " +
                            "Volte ao Liquid Glass para escolher a cor do vidro.",
                        color = color.copy(alpha = 0.75f),
                        fontSize = 14.sp
                    )
                } else {
                    Text("Cor do vidro", color = color, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        tintPresets.take(5).forEach { (name, c) ->
                            TintDot(name, c, prefs.tintArgb == c.toArgb(), color) {
                                onUpdate { it.copy(tintArgb = c.toArgb()) }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        tintPresets.drop(5).forEach { (name, c) ->
                            TintDot(name, c, prefs.tintArgb == c.toArgb(), color) {
                                onUpdate { it.copy(tintArgb = c.toArgb()) }
                            }
                        }
                    }
                }

                SectionTitle("Ícones e grade", color)
                SliderRow(
                    label = "Tamanho dos ícones",
                    valueText = "${prefs.iconSize.toInt()} dp",
                    value = prefs.iconSize,
                    range = 42f..76f,
                    color = color
                ) { v -> onUpdate { it.copy(iconSize = v) } }
                SliderRow(
                    label = "Colunas (vertical)",
                    valueText = "${prefs.columns}",
                    value = prefs.columns.toFloat(),
                    range = 3f..6f,
                    steps = 2,
                    color = color
                ) { v -> onUpdate { it.copy(columns = v.toInt().coerceIn(3, 6)) } }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mostrar nomes dos apps", color = color, modifier = Modifier.weight(1f))
                    Switch(
                        checked = prefs.showLabels,
                        onCheckedChange = { checked -> onUpdate { it.copy(showLabels = checked) } }
                    )
                }


                SectionTitle("Papel de parede", color)
                Text(
                    "Escolha o fundo do launcher: o fundo do tema ativo, o papel " +
                        "de parede do sistema, uma imagem, um GIF animado, um " +
                        "vídeo em loop ou o gradiente animado embutido. Trocar o " +
                        "fundo não desfaz o tema.",
                    color = color.copy(alpha = 0.75f),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val typeLabels = listOf(
                        BackgroundType.TEMA to "Do tema",
                        BackgroundType.SISTEMA to "Sistema",
                        BackgroundType.IMAGEM to "Imagem",
                        BackgroundType.GIF to "GIF animado",
                        BackgroundType.VIDEO to "Vídeo",
                        BackgroundType.ANIMADO to "Animado embutido"
                    )
                    typeLabels.forEach { (type, label) ->
                        if (prefs.backgroundType == type) {
                            Button(onClick = { onUpdate { it.copy(backgroundType = type) } }) {
                                Text(label)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onUpdate { it.copy(backgroundType = type) } }
                            ) { Text(label) }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = {
                        imagePicker.launch(arrayOf("image/*"))
                    }) { Text("Escolher imagem ou GIF") }
                    Button(onClick = {
                        videoPicker.launch(arrayOf("video/mp4", "video/webm", "video/*"))
                    }) { Text("Escolher vídeo") }
                }
                if (prefs.backgroundUri.isNotBlank() &&
                    (prefs.backgroundType == BackgroundType.IMAGEM ||
                        prefs.backgroundType == BackgroundType.GIF)
                ) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { confirmApplySystem = true }) {
                        Text("Aplicar também como papel de parede do sistema")
                    }
                }
                wallpaperMessage?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(message, color = color.copy(alpha = 0.85f), fontSize = 14.sp)
                }

                Text(
                    "Cor do fundo animado embutido",
                    color = color,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 14.dp)
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    animatedPalettes.forEachIndexed { index, palette ->
                        if (prefs.animatedPalette == index) {
                            Button(onClick = {
                                onUpdate {
                                    it.copy(
                                        animatedPalette = index,
                                        backgroundType = BackgroundType.ANIMADO
                                    )
                                }
                            }) { Text(palette.name) }
                        } else {
                            OutlinedButton(onClick = {
                                onUpdate {
                                    it.copy(
                                        animatedPalette = index,
                                        backgroundType = BackgroundType.ANIMADO
                                    )
                                }
                            }) { Text(palette.name) }
                        }
                    }
                }
                SliderRow(
                    label = "Escurecimento do fundo",
                    valueText = "${(prefs.backgroundDim * 100).toInt()}%",
                    value = prefs.backgroundDim,
                    range = 0f..0.85f,
                    color = color
                ) { v -> onUpdate { it.copy(backgroundDim = v) } }
                SliderRow(
                    label = "Desfoque do fundo (blur)",
                    valueText = "${(prefs.backgroundBlur * 100).toInt()}%",
                    value = prefs.backgroundBlur,
                    range = 0f..1f,
                    color = color
                ) { v -> onUpdate { it.copy(backgroundBlur = v) } }
                SliderRow(
                    label = "Velocidade da animação do fundo",
                    valueText = "${"%.1f".format(prefs.animationSpeed)}x",
                    value = prefs.animationSpeed,
                    range = 0.2f..2f,
                    color = color
                ) { v -> onUpdate { it.copy(animationSpeed = v) } }
                SwitchRow(
                    label = "Pausar animações (economizar bateria)",
                    checked = prefs.pauseAnimations,
                    color = color
                ) { checked -> onUpdate { it.copy(pauseAnimations = checked) } }
                Spacer(Modifier.height(6.dp))
                Text(
                    "GIF e vídeo animam como fundo deste launcher. Para o " +
                        "papel de parede animado valer no Android inteiro " +
                        "(tela de bloqueio e outros launchers), ative o " +
                        "wallpaper animado do sistema com o gradiente Liquid Glass:",
                    color = color.copy(alpha = 0.75f),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { openLiveWallpaperPicker() }) {
                    Text("Ativar wallpaper animado do sistema")
                }

                SectionTitle("Profundidade da foto (estilo iOS)", color)
                Text(
                    "Recorta o assunto principal da foto no próprio aparelho " +
                        "(ML Kit, sem enviar a foto para servidor) e coloca o recorte " +
                        "na frente do relógio, com parallax ao inclinar o celular.",
                    color = color.copy(alpha = 0.75f), fontSize = 14.sp
                )
                SwitchRow("Ativar efeito de profundidade", prefs.depthEnabled, color) { checked ->
                    onUpdate { it.copy(depthEnabled = checked) }
                    if (checked && prefs.backgroundType == BackgroundType.IMAGEM &&
                        prefs.backgroundUri.isNotBlank()
                    ) {
                        wallpaperMessage = "Processando profundidade da foto no aparelho…"
                        scope.launch {
                            wallpaperMessage = processDepthPhoto(
                                settingsContext, prefs.backgroundUri, force = false
                            )
                        }
                    }
                }
                SliderRow("Intensidade do parallax", "${(prefs.depthParallax * 100).toInt()}%",
                    prefs.depthParallax, 0f..1f, color = color) { v ->
                    onUpdate { it.copy(depthParallax = v) }
                }
                SliderRow("Tamanho do recorte", "${(prefs.depthScale * 100).toInt()}%",
                    prefs.depthScale, 0.7f..1.5f, color = color) { v ->
                    onUpdate { it.copy(depthScale = v) }
                }
                SliderRow("Posição vertical do recorte", "${prefs.depthOffsetY.toInt()} dp",
                    prefs.depthOffsetY, -120f..120f, color = color) { v ->
                    onUpdate { it.copy(depthOffsetY = v) }
                }
                if (prefs.backgroundType == BackgroundType.IMAGEM &&
                    prefs.backgroundUri.isNotBlank()
                ) {
                    OutlinedButton(onClick = {
                        wallpaperMessage = "Reprocessando a foto no aparelho…"
                        scope.launch {
                            wallpaperMessage = processDepthPhoto(
                                settingsContext, prefs.backgroundUri, force = true
                            )
                        }
                    }) { Text("Reprocessar foto para profundidade") }
                }
                Spacer(Modifier.height(10.dp))
                Button(onClick = onOpenTools) { Text("Abrir Ferramentas") }

                SectionTitle("Ícones animados", color)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val effectLabels = listOf(
                        IconAnimation.NENHUM to "Nenhum",
                        IconAnimation.FLUTUAR to "Flutuar",
                        IconAnimation.BALANCO to "Balanço",
                        IconAnimation.BRILHO to "Brilho",
                        IconAnimation.PULSO to "Pulso"
                    )
                    effectLabels.forEach { (effect, label) ->
                        if (prefs.iconAnimation == effect) {
                            Button(onClick = {
                                onUpdate { it.copy(iconAnimation = effect) }
                            }) { Text(label) }
                        } else {
                            OutlinedButton(onClick = {
                                onUpdate { it.copy(iconAnimation = effect) }
                            }) { Text(label) }
                        }
                    }
                }
                SliderRow(
                    label = "Intensidade da animação dos ícones",
                    valueText = "${(prefs.iconAnimationIntensity * 100).toInt()}%",
                    value = prefs.iconAnimationIntensity,
                    range = 0f..1f,
                    color = color
                ) { v -> onUpdate { it.copy(iconAnimationIntensity = v) } }
                SliderRow(
                    label = "Velocidade da animação dos ícones",
                    valueText = "${"%.1f".format(prefs.iconAnimationSpeed)}x",
                    value = prefs.iconAnimationSpeed,
                    range = 0.3f..2.5f,
                    color = color
                ) { v -> onUpdate { it.copy(iconAnimationSpeed = v) } }
                Text(
                    "Onde animar",
                    color = color,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (prefs.iconAnimationScope == IconAnimationScope.HOME_E_DOCK) {
                        Button(onClick = {
                            onUpdate {
                                it.copy(iconAnimationScope = IconAnimationScope.HOME_E_DOCK)
                            }
                        }) { Text("Home e dock") }
                    } else {
                        OutlinedButton(onClick = {
                            onUpdate {
                                it.copy(iconAnimationScope = IconAnimationScope.HOME_E_DOCK)
                            }
                        }) { Text("Home e dock") }
                    }
                    if (prefs.iconAnimationScope == IconAnimationScope.TODOS) {
                        Button(onClick = {
                            onUpdate {
                                it.copy(iconAnimationScope = IconAnimationScope.TODOS)
                            }
                        }) { Text("Todos (inclui gaveta)") }
                    } else {
                        OutlinedButton(onClick = {
                            onUpdate {
                                it.copy(iconAnimationScope = IconAnimationScope.TODOS)
                            }
                        }) { Text("Todos (inclui gaveta)") }
                    }
                }
                SwitchRow(
                    label = "Animação ao tocar no ícone (bounce)",
                    checked = prefs.tapBounce,
                    color = color
                ) { checked -> onUpdate { it.copy(tapBounce = checked) } }
                SwitchRow(
                    label = "Ícones vivos de relógio e calendário na home",
                    checked = prefs.liveIcons,
                    color = color
                ) { checked -> onUpdate { it.copy(liveIcons = checked) } }

                SectionTitle("Modo claro / escuro", color)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.AUTOMATICO -> "Automático"
                            ThemeMode.CLARO -> "Claro"
                            ThemeMode.ESCURO -> "Escuro"
                        }
                        if (prefs.themeMode == mode) {
                            Button(onClick = { onUpdate { it.copy(themeMode = mode) } }) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { onUpdate { it.copy(themeMode = mode) } }) { Text(label) }
                        }
                    }
                }

                SectionTitle("Tela inicial e dock", color)
                Text(
                    "Favoritos aparecem na tela inicial. O dock mostra até 5 apps. " +
                        "Você também pode pressionar e segurar qualquer ícone para favoritar ou fixar no dock.",
                    color = color.copy(alpha = 0.75f),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { manageList = "favorites" }) {
                        Text("Favoritos (${prefs.favorites.size})")
                    }
                    Button(onClick = { manageList = "dock" }) {
                        Text("Dock (${prefs.dock.size})")
                    }
                }

                SectionTitle("Backup", color)
                BackupSection(prefs = prefs, color = color, onReloadPrefs = onReloadPrefs)

                SectionTitle("Launcher padrão", color)
                val context = LocalContext.current
                Text(
                    "Para usar como tela inicial, defina o MZN Liquid Launcher como app inicial padrão nas configurações do Android.",
                    color = color.copy(alpha = 0.75f),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_HOME_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text("Abrir configurações de tela inicial") }

                Spacer(Modifier.height(28.dp))
                Text(
                    "MZN Liquid Launcher 1.6.0 • Temas e central de controle, do seu jeito.",
                    color = color.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
            }
        }
    }

    if (confirmApplySystem) {
        AlertDialog(
            onDismissRequest = { confirmApplySystem = false },
            title = { Text("Papel de parede do sistema") },
            text = {
                Text(
                    "Aplicar a imagem escolhida como papel de parede do " +
                        "Android inteiro? Isso substitui o papel de parede atual do sistema."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmApplySystem = false
                    applyImageAsSystemWallpaper()
                }) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmApplySystem = false }) { Text("Cancelar") }
            }
        )
    }

    manageList?.let { which ->
        ManageAppsDialog(
            title = if (which == "favorites") "Favoritos da tela inicial" else "Apps do dock (até 5)",
            apps = apps,
            prefs = prefs,
            selected = if (which == "favorites") prefs.favorites else prefs.dock,
            onToggle = { app ->
                onUpdate { p ->
                    if (which == "favorites") {
                        p.copy(
                            favorites = if (app.key in p.favorites) p.favorites - app.key
                            else p.favorites + app.key
                        )
                    } else {
                        p.copy(
                            dock = if (app.key in p.dock) p.dock - app.key else p.dock + app.key
                        )
                    }
                }
            },
            onDismiss = { manageList = null }
        )
    }
}

@Composable
fun SectionTitle(text: String, color: Color) {
    Spacer(Modifier.height(24.dp))
    Text(text, color = color, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(10.dp))
}

@Composable
fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    color: Color,
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = color, modifier = Modifier.weight(1f))
            Text(valueText, color = color.copy(alpha = 0.75f))
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    color: Color,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = color, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun TintDot(name: String, tint: Color, selected: Boolean, labelColor: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.75f))
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) labelColor else labelColor.copy(alpha = 0.5f),
                    shape = CircleShape
                )
                .clickable { onClick() }
        )
        Spacer(Modifier.height(4.dp))
        Text(name, fontSize = 11.sp, color = labelColor.copy(alpha = 0.9f))
    }
}

@Composable
fun ManageAppsDialog(
    title: String,
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    selected: Set<String>,
    onToggle: (AppEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val color = contentColorFor(prefs)
    Dialog(onDismissRequest = onDismiss) {
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        color = color,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = color)
                    }
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(apps, key = { it.key }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onToggle(app) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                            }
                            Text(app.label, color = color, modifier = Modifier.weight(1f))
                            Switch(
                                checked = app.key in selected,
                                onCheckedChange = { onToggle(app) }
                            )
                        }
                    }
                }
            }
        }
    }
}
