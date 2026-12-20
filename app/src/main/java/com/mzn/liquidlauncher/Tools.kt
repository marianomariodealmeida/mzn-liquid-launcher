package com.mzn.liquidlauncher

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import android.widget.RemoteViews
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.core.content.ContextCompat
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------
// Ferramentas nativas, com os limites reais do Android sem root:
// um app comum NÃO limpa cache de outros apps nem força a parada deles.
// Aqui fazemos o que é permitido de verdade e levamos o usuário, com um
// toque, à tela certa do sistema para o restante.
// ---------------------------------------------------------------------------

fun hasUsageAccess(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        )
    } else {
        @Suppress("DEPRECATION")
        appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        )
    }
    return mode == AppOpsManager.MODE_ALLOWED
}

fun openUsageAccessSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

fun openAppDetails(context: Context, packageName: String) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "%.1f KB".format(bytes / 1e3)
    else -> "$bytes B"
}

private fun dirSize(file: File?): Long {
    if (file == null || !file.exists()) return 0
    return if (file.isFile) file.length()
    else file.listFiles()?.sumOf { dirSize(it) } ?: 0
}

fun ownCacheBytes(context: Context): Long =
    dirSize(context.cacheDir) + dirSize(context.externalCacheDir)

fun clearOwnCache(context: Context): Long {
    val before = ownCacheBytes(context)
    fun wipe(file: File?) {
        file?.listFiles()?.forEach { child ->
            if (child.isDirectory) wipe(child)
            runCatching { child.delete() }
        }
    }
    wipe(context.cacheDir)
    wipe(context.externalCacheDir)
    return (before - ownCacheBytes(context)).coerceAtLeast(0)
}

class CacheCleanWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Só o cache do próprio launcher: é o que o Android permite sem root.
        runCatching { clearOwnCache(applicationContext) }
        return Result.success()
    }
}

fun setAutoClean(context: Context, enabled: Boolean) {
    val workManager = WorkManager.getInstance(context)
    if (enabled) {
        val request = PeriodicWorkRequestBuilder<CacheCleanWorker>(1, TimeUnit.DAYS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            "auto-clean-cache", ExistingPeriodicWorkPolicy.UPDATE, request
        )
    } else {
        workManager.cancelUniqueWork("auto-clean-cache")
    }
}

data class CacheEntry(val app: AppEntry, val cacheBytes: Long, val totalBytes: Long)

fun loadCacheEntries(context: Context, apps: List<AppEntry>): List<CacheEntry> {
    if (!hasUsageAccess(context)) return emptyList()
    val stats = context.getSystemService(Context.STORAGE_STATS_SERVICE)
        as StorageStatsManager
    val uuid = StorageManager.UUID_DEFAULT
    return apps.mapNotNull { app ->
        runCatching {
            val s = stats.queryStatsForPackage(uuid, app.packageName, Process.myUserHandle())
            CacheEntry(app, s.cacheBytes, s.appBytes + s.dataBytes + s.cacheBytes)
        }.getOrNull()
    }.sortedByDescending { it.cacheBytes }
}

fun recentPackages(context: Context): Map<String, Long> {
    if (!hasUsageAccess(context)) return emptyMap()
    val usage = context.getSystemService(Context.USAGE_STATS_SERVICE)
        as UsageStatsManager
    val end = System.currentTimeMillis()
    val begin = end - 24 * 60 * 60 * 1000L
    return runCatching {
        usage.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, begin, end)
            .associate { it.packageName to it.lastTimeUsed }
    }.getOrDefault(emptyMap())
}

private val alwaysProtected = setOf(
    "com.android.dialer", "com.google.android.dialer",
    "com.android.mms", "com.google.android.apps.messaging",
    "com.android.systemui"
)

fun hibernateNow(context: Context, prefs: LauncherPrefs): Int {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE)
        as ActivityManager
    var count = 0
    prefs.hibernateApps.forEach { pkg ->
        if (pkg == context.packageName || pkg in prefs.protectedApps ||
            pkg in alwaysProtected
        ) return@forEach
        runCatching {
            activityManager.killBackgroundProcesses(pkg)
            count++
        }
    }
    return count
}

fun registerScreenOffHibernate(context: Context, prefs: LauncherPrefs): BroadcastReceiver {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                hibernateNow(ctx, prefs)
            }
        }
    }
    ContextCompat.registerReceiver(
        context,
        receiver,
        IntentFilter(Intent.ACTION_SCREEN_OFF),
        ContextCompat.RECEIVER_NOT_EXPORTED
    )
    return receiver
}

// ---------------------------------------------------------------------------
// Tela Ferramentas
// ---------------------------------------------------------------------------

@Composable
fun ToolsScreen(
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    onUpdate: ((LauncherPrefs) -> LauncherPrefs) -> Unit,
    onBack: () -> Unit,
    onOpenLevel: () -> Unit,
    onOpenMonitor: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current
    val color = contentColorFor(prefs)
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var ownCache by remember { mutableStateOf(ownCacheBytes(context)) }
    var usageGranted by remember { mutableStateOf(hasUsageAccess(context)) }
    var cacheEntries by remember { mutableStateOf<List<CacheEntry>>(emptyList()) }
    var recent by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    LaunchedEffect(usageGranted, apps) {
        if (usageGranted && apps.isNotEmpty()) {
            cacheEntries = withContext(Dispatchers.IO) { loadCacheEntries(context, apps) }
            recent = withContext(Dispatchers.IO) { recentPackages(context) }
        }
    }
    // Reconfere a permissão ao voltar das configurações.
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            val now = hasUsageAccess(context)
            if (now != usageGranted) usageGranted = now
        }
    }

    Box(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)
    ) {
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().padding(20.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Ferramentas", color = color, fontSize = 26.sp,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onBack) { Text("Voltar") }
                    }
                    message?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = color.copy(alpha = 0.9f), fontSize = 14.sp)
                    }

                    SectionTitle("Limpador de cache", color)
                    Text(
                        "Cache deste launcher: ${formatBytes(ownCache)}. " +
                            "Sem root, o Android não deixa nenhum app limpar o cache " +
                            "dos outros — abaixo você vê os maiores caches e abre a " +
                            "tela de cada app para limpar com um toque.",
                        color = color.copy(alpha = 0.75f), fontSize = 14.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = {
                        scope.launch {
                            val freed = withContext(Dispatchers.IO) { clearOwnCache(context) }
                            ownCache = ownCacheBytes(context)
                            message = "Cache do launcher limpo: ${formatBytes(freed)} liberados."
                        }
                    }) { Text("Limpar cache do launcher agora") }
                    SwitchRow(
                        "Limpeza automática diária (cache do launcher)",
                        prefs.autoCleanCache, color
                    ) { checked ->
                        onUpdate { it.copy(autoCleanCache = checked) }
                        setAutoClean(context, checked)
                    }
                    if (!usageGranted) {
                        Text(
                            "Para listar o cache dos outros apps, conceda o acesso ao uso: " +
                                "Configurações → Acesso ao uso → MZN Liquid Launcher → permitir.",
                            color = color.copy(alpha = 0.85f), fontSize = 14.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { openUsageAccessSettings(context) }) {
                            Text("Conceder acesso ao uso")
                        }
                    }
                }
                items(cacheEntries.take(15), key = { it.app.key }) { entry ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.app.label, color = color, fontWeight = FontWeight.Medium)
                            Text(
                                "Cache ${formatBytes(entry.cacheBytes)} • " +
                                    "total ${formatBytes(entry.totalBytes)}",
                                color = color.copy(alpha = 0.7f), fontSize = 13.sp
                            )
                        }
                        OutlinedButton(onClick = {
                            openAppDetails(context, entry.app.packageName)
                        }) { Text("Limpar") }
                    }
                }
                item {
                    SectionTitle("Hibernar apps (estilo Greenify)", color)
                    Text(
                        "Marque os apps para encerrar processos em segundo plano. " +
                            "O Android moderno limita esse efeito e alguns apps voltam " +
                            "sozinhos; para forçar a parada de verdade, abra a tela do app. " +
                            "Telefone, mensagens e apps protegidos nunca são fechados.",
                        color = color.copy(alpha = 0.75f), fontSize = 14.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = {
                        val n = hibernateNow(context, prefs)
                        message = "Hibernação pedida para $n app(s) marcado(s)."
                    }) { Text("Hibernar marcados agora") }
                    SwitchRow(
                        "Hibernar marcados ao bloquear a tela",
                        prefs.autoHibernateOnLock, color
                    ) { checked -> onUpdate { it.copy(autoHibernateOnLock = checked) } }
                    if (!usageGranted) {
                        Text(
                            "Conceda o acesso ao uso (acima) para ver os apps recentes.",
                            color = color.copy(alpha = 0.85f), fontSize = 14.sp
                        )
                    }
                }
                val recentApps = apps
                    .filter { recent.containsKey(it.packageName) }
                    .sortedByDescending { recent[it.packageName] ?: 0L }
                    .take(20)
                items(recentApps, key = { "hib-" + it.key }) { app ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(app.label, color = color, fontWeight = FontWeight.Medium)
                            Text(
                                app.packageName,
                                color = color.copy(alpha = 0.6f), fontSize = 12.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Hibernar", color = color, fontSize = 11.sp)
                            Switch(
                                checked = app.packageName in prefs.hibernateApps,
                                onCheckedChange = { checked ->
                                    onUpdate { p ->
                                        p.copy(
                                            hibernateApps = if (checked) {
                                                p.hibernateApps + app.packageName
                                            } else {
                                                p.hibernateApps - app.packageName
                                            }
                                        )
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Proteger", color = color, fontSize = 11.sp)
                            Switch(
                                checked = app.packageName in prefs.protectedApps,
                                onCheckedChange = { checked ->
                                    onUpdate { p ->
                                        p.copy(
                                            protectedApps = if (checked) {
                                                p.protectedApps + app.packageName
                                            } else {
                                                p.protectedApps - app.packageName
                                            }
                                        )
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        OutlinedButton(onClick = {
                            openAppDetails(context, app.packageName)
                        }) { Text("Forçar") }
                    }
                }
                item {
                    SectionTitle("Nível de bolha e monitor", color)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenLevel) { Text("Nível de bolha") }
                        Button(onClick = onOpenMonitor) { Text("Temperatura e desempenho") }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Nível de bolha
// ---------------------------------------------------------------------------

@Composable
fun BubbleLevelScreen(
    prefs: LauncherPrefs,
    onUpdate: ((LauncherPrefs) -> LauncherPrefs) -> Unit,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current
    val color = contentColorFor(prefs)
    var gravity by remember { mutableStateOf(floatArrayOf(0f, 0f, 9.8f)) }
    var zeroX by remember { mutableStateOf(0f) }
    var zeroY by remember { mutableStateOf(0f) }
    var locked by remember { mutableStateOf(false) }
    var lockedAngles by remember { mutableStateOf(0f to 0f) }
    var wasLevel by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE)
            as SensorManager
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val current = gravity
                gravity = floatArrayOf(
                    current[0] + (event.values[0] - current[0]) * 0.15f,
                    current[1] + (event.values[1] - current[1]) * 0.15f,
                    current[2] + (event.values[2] - current[2]) * 0.15f
                )
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) {
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sensorManager.unregisterListener(listener) }
    }

    val angleX = Math.toDegrees(
        atan2(gravity[0].toDouble(), sqrt((gravity[1] * gravity[1] + gravity[2] * gravity[2]).toDouble()))
    ).toFloat() - zeroX
    val angleY = Math.toDegrees(
        atan2(gravity[1].toDouble(), sqrt((gravity[0] * gravity[0] + gravity[2] * gravity[2]).toDouble()))
    ).toFloat() - zeroY
    val shownX = if (locked) lockedAngles.first else angleX
    val shownY = if (locked) lockedAngles.second else angleY
    val isLevel = kotlin.math.abs(shownX) < 0.5f && kotlin.math.abs(shownY) < 0.5f

    LaunchedEffect(isLevel) {
        if (isLevel && !wasLevel) {
            runCatching {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE)
                    as android.os.Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        android.os.VibrationEffect.createOneShot(
                            60, android.os.VibrationEffect.DEFAULT_AMPLITUDE
                        )
                    )
                } else {
                    @Suppress("DEPRECATION") vibrator.vibrate(60)
                }
            }
            if (prefs.bubbleSound) {
                runCatching {
                    ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
                        .startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                }
            }
        }
        wasLevel = isLevel
    }

    Box(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)
    ) {
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Nível de bolha", color = color, fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = onBack) { Text("Voltar") }
                }
                Spacer(Modifier.height(20.dp))
                val bubbleColor = if (isLevel) Color(0xFF22C55E) else Color(0xFF38BDF8)
                Canvas(Modifier.size(280.dp)) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val radius = size.minDimension / 2
                    drawCircle(Color.White.copy(alpha = 0.12f), radius, center)
                    drawCircle(Color.White.copy(alpha = 0.5f), radius, center, style =
                        androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
                    drawCircle(Color.White.copy(alpha = 0.5f), radius * 0.18f, center, style =
                        androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
                    drawLine(Color.White.copy(alpha = 0.35f),
                        Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1.5f)
                    drawLine(Color.White.copy(alpha = 0.35f),
                        Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1.5f)
                    val maxTilt = 25f
                    val bx = center.x + (shownX / maxTilt).coerceIn(-1f, 1f) * radius * 0.82f
                    val by = center.y - (shownY / maxTilt).coerceIn(-1f, 1f) * radius * 0.82f
                    drawCircle(bubbleColor.copy(alpha = 0.85f), radius * 0.16f, Offset(bx, by))
                    drawCircle(Color.White.copy(alpha = 0.7f), radius * 0.05f,
                        Offset(bx - radius * 0.05f, by - radius * 0.05f))
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    if (isLevel) "Nivelado!" else "Incline até a bolha ficar no centro",
                    color = if (isLevel) Color(0xFF22C55E) else color,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "X: ${"%.1f".format(shownX)}°   Y: ${"%.1f".format(shownY)}°",
                    color = color.copy(alpha = 0.85f), fontSize = 16.sp
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { zeroX += angleX; zeroY += angleY }) {
                        Text("Calibrar (zero)")
                    }
                    OutlinedButton(onClick = { zeroX = 0f; zeroY = 0f }) {
                        Text("Limpar calibração")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (!locked) lockedAngles = angleX to angleY
                        locked = !locked
                    }) { Text(if (locked) "Destravar leitura" else "Travar leitura") }
                }
                SwitchRow("Som ao nivelar", prefs.bubbleSound, color) { checked ->
                    onUpdate { it.copy(bubbleSound = checked) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Monitor de temperatura e desempenho
// ---------------------------------------------------------------------------

data class MonitorData(
    val batteryTempC: Float,
    val batteryLevel: Int,
    val charging: Boolean,
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val storageFreeBytes: Long,
    val storageTotalBytes: Long,
    val loadAvg: String,
    val processCpuSeconds: Long
)

fun readMonitorData(context: Context): MonitorData {
    val battery = context.registerReceiver(
        null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    )
    val tempTenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE)
        as ActivityManager
    val memory = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memory)
    val statFs = StatFs(Environment.getDataDirectory().path)
    val load = runCatching {
        File("/proc/loadavg").readText().trim().split(" ").take(3).joinToString(" ")
    }.getOrDefault("indisponível")
    return MonitorData(
        batteryTempC = tempTenths / 10f,
        batteryLevel = if (level >= 0 && scale > 0) level * 100 / scale else -1,
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL,
        ramUsedBytes = memory.totalMem - memory.availMem,
        ramTotalBytes = memory.totalMem,
        storageFreeBytes = statFs.availableBytes,
        storageTotalBytes = statFs.totalBytes,
        loadAvg = load,
        processCpuSeconds = Process.getElapsedCpuTime() / 1000
    )
}

@Composable
fun MonitorScreen(
    prefs: LauncherPrefs,
    onUpdate: ((LauncherPrefs) -> LauncherPrefs) -> Unit,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current
    val color = contentColorFor(prefs)
    var data by remember { mutableStateOf(readMonitorData(context)) }
    LaunchedEffect(prefs.monitorIntervalSec) {
        while (true) {
            data = withContext(Dispatchers.IO) { readMonitorData(context) }
            delay(prefs.monitorIntervalSec.coerceIn(1, 60) * 1000L)
        }
    }
    Box(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)
    ) {
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Temperatura e desempenho", color = color, fontSize = 24.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = onBack) { Text("Voltar") }
                }
                Spacer(Modifier.height(16.dp))
                MonitorRow("Temperatura da bateria", "${"%.1f".format(data.batteryTempC)} °C", color)
                MonitorRow(
                    "Bateria",
                    "${data.batteryLevel}%${if (data.charging) " (carregando)" else ""}",
                    color
                )
                MonitorRow(
                    "RAM em uso",
                    "${formatBytes(data.ramUsedBytes)} de ${formatBytes(data.ramTotalBytes)}",
                    color
                )
                MonitorRow(
                    "Armazenamento livre",
                    "${formatBytes(data.storageFreeBytes)} de ${formatBytes(data.storageTotalBytes)}",
                    color
                )
                MonitorRow("Carga do sistema (1/5/15 min)", data.loadAvg, color)
                MonitorRow(
                    "CPU usada por este launcher",
                    "${data.processCpuSeconds} s desde que abriu",
                    color
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Sem root, o Android não expõe a temperatura da CPU nem o uso " +
                        "total de CPU de forma confiável; mostramos a temperatura da " +
                        "bateria, a carga do sistema e o consumo do próprio launcher, " +
                        "que são os dados reais disponíveis.",
                    color = color.copy(alpha = 0.75f), fontSize = 14.sp
                )
                SliderRow(
                    "Atualizar a cada",
                    "${prefs.monitorIntervalSec} s",
                    prefs.monitorIntervalSec.toFloat(),
                    1f..30f,
                    steps = 28,
                    color = color
                ) { v -> onUpdate { it.copy(monitorIntervalSec = v.toInt().coerceIn(1, 30)) } }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Widget: pressione e segure a tela inicial do Android, toque em " +
                        "Widgets e adicione o \"Monitor Liquid\" para ver temperatura, " +
                        "bateria e RAM sem abrir o launcher.",
                    color = color.copy(alpha = 0.75f), fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun MonitorRow(label: String, value: String, color: Color) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(label, color = color.copy(alpha = 0.8f), modifier = Modifier.weight(1f))
        Text(value, color = color, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(8.dp))
}

// ---------------------------------------------------------------------------
// Widget de monitor para a tela inicial do Android
// ---------------------------------------------------------------------------

class MonitorWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { id ->
            val data = runCatching { readMonitorData(context) }.getOrNull()
            val views = RemoteViews(
                context.packageName, android.R.layout.simple_list_item_2
            )
            if (data != null) {
                views.setTextViewText(
                    android.R.id.text1,
                    "%.1f °C • Bateria %d%%".format(data.batteryTempC, data.batteryLevel)
                )
                views.setTextViewText(
                    android.R.id.text2,
                    "RAM ${formatBytes(data.ramUsedBytes)}/${formatBytes(data.ramTotalBytes)}" +
                        " • Livre ${formatBytes(data.storageFreeBytes)}"
                )
            } else {
                views.setTextViewText(android.R.id.text1, "Monitor Liquid")
                views.setTextViewText(android.R.id.text2, "Toque para abrir")
            }
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pending = android.app.PendingIntent.getActivity(
                context, id, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                    android.app.PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(android.R.id.text1, pending)
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}
