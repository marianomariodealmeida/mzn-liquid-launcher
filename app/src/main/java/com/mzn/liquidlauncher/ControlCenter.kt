package com.mzn.liquidlauncher

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------
// Central de controle do launcher, no tema ativo (Liquid Glass ou
// Harry Potter, na linha da referência: card de conexões 2x2, card de
// música, sliders verticais de brilho/volume e botões circulares).
//
// O Android não deixa um launcher trocar o visual da cortina do sistema,
// então esta é a central própria do MZN: o que o sistema permite, ela
// alterna direto (lanterna, volume, mídia, brilho/rotação com a permissão
// "modificar configurações", Não Perturbe com acesso concedido); o que é
// protegido (Wi-Fi, Bluetooth, modo avião, dados móveis) abre o painel
// oficial do Android já na tela certa.
// ---------------------------------------------------------------------------

private data class ControlState(
    val airplane: Boolean = false,
    val wifi: Boolean = false,
    val bluetooth: Boolean = false,
    val rotationLocked: Boolean = false,
    val dnd: Boolean = false,
    val battery: Int = -1,
    val brightness: Float = 0.5f,
    val brightnessAuto: Boolean = false,
    val volume: Float = 0.5f,
    val canWriteSettings: Boolean = false,
    val canDnd: Boolean = false
)

private fun readControlState(context: Context): ControlState {
    val resolver = context.contentResolver
    fun globalInt(name: String): Int =
        runCatching { Settings.Global.getInt(resolver, name, 0) }.getOrDefault(0)
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return ControlState(
        airplane = globalInt(Settings.Global.AIRPLANE_MODE_ON) == 1,
        wifi = globalInt("wifi_on") == 1,
        bluetooth = globalInt("bluetooth_on") == 1,
        rotationLocked = runCatching {
            Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0
        }.getOrDefault(false),
        dnd = runCatching {
            notificationManager.currentInterruptionFilter !=
                NotificationManager.INTERRUPTION_FILTER_ALL &&
                notificationManager.currentInterruptionFilter !=
                NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }.getOrDefault(false),
        battery = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),
        brightness = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
        }.getOrDefault(0.5f),
        brightnessAuto = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }.getOrDefault(false),
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol,
        canWriteSettings = Settings.System.canWrite(context),
        canDnd = runCatching { notificationManager.isNotificationPolicyAccessGranted }
            .getOrDefault(false)
    )
}

private fun openIntent(context: Context, intent: Intent) {
    runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun openWriteSettingsGrant(context: Context) {
    openIntent(
        context,
        Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    )
}

@Composable
fun ControlCenterScreen(prefs: LauncherPrefs, onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
    val color = contentColorFor(prefs)

    var state by remember { mutableStateOf(readControlState(context)) }
    var torchOn by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }

    // Lanterna: acompanha o estado real da câmera.
    DisposableEffect(Unit) {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                torchOn = enabled
            }
        }
        runCatching { cameraManager.registerTorchCallback(callback, null) }
        onDispose { runCatching { cameraManager.unregisterTorchCallback(callback) } }
    }
    LaunchedEffect(refreshTick) {
        while (true) {
            state = readControlState(context)
            delay(1_500)
        }
    }
    fun refreshSoon() { refreshTick++ }

    fun toggleTorch() {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = runCatching {
            cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return
        runCatching { cameraManager.setTorchMode(cameraId, !torchOn) }
    }

    fun mediaKey(code: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isHp) {
                SortingHatMark(Modifier.size(44.dp))
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Central de controle",
                    color = color,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = if (isHp) FontFamily.Serif else FontFamily.Default
                )
                Text(
                    if (isHp) "Tema Harry Potter" else "Tema Liquid Glass",
                    color = color.copy(alpha = 0.75f),
                    fontSize = 13.sp
                )
            }
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = color)
            }
        }
        Spacer(Modifier.height(14.dp))

        // --- Conexões + música -------------------------------------------
        Row(
            Modifier.fillMaxWidth().height(172.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card de conexões 2x2 (marrom no HP, vidro no Liquid)
            Box(
                Modifier
                    .weight(1.05f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        if (isHp) Brush.verticalGradient(
                            listOf(HpColors.brown, HpColors.deepBrown)
                        ) else Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.30f),
                                Color.White.copy(alpha = 0.16f)
                            )
                        )
                    )
                    .border(
                        1.5.dp,
                        if (isHp) HpColors.gold.copy(alpha = 0.8f)
                        else Color.White.copy(alpha = 0.55f),
                        RoundedCornerShape(30.dp)
                    )
                    .padding(16.dp)
            ) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ControlToggle(
                            icon = Icons.Filled.Flight,
                            label = "Modo avião",
                            active = state.airplane,
                            isHp = isHp
                        ) {
                            openIntent(context, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
                        }
                        ControlToggle(
                            icon = Icons.Filled.SwapVert,
                            label = "Dados móveis",
                            active = !state.airplane,
                            isHp = isHp
                        ) {
                            openIntent(
                                context,
                                Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ControlToggle(
                            icon = Icons.Filled.Wifi,
                            label = "Wi-Fi",
                            active = state.wifi,
                            isHp = isHp
                        ) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                openIntent(context, Intent(Settings.Panel.ACTION_WIFI))
                            } else {
                                openIntent(context, Intent(Settings.ACTION_WIFI_SETTINGS))
                            }
                            refreshSoon()
                        }
                        ControlToggle(
                            icon = Icons.Filled.Bluetooth,
                            label = "Bluetooth",
                            active = state.bluetooth,
                            isHp = isHp
                        ) {
                            openIntent(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            refreshSoon()
                        }
                    }
                }
            }

            // Card de música
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        if (isHp) Brush.verticalGradient(
                            listOf(Color(0xFF8A4B1F), HpColors.burgundy, HpColors.deepBrown)
                        ) else Brush.verticalGradient(
                            listOf(Color(0xFF312E81), Color(0xFF7C3AED), Color(0xFFEC4899))
                        )
                    )
                    .border(
                        1.5.dp,
                        if (isHp) HpColors.gold.copy(alpha = 0.8f)
                        else Color.White.copy(alpha = 0.45f),
                        RoundedCornerShape(30.dp)
                    )
                    .clickable {
                        openIntent(
                            context,
                            Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_APP_MUSIC)
                        )
                    }
                    .padding(16.dp)
            ) {
                if (isHp) {
                    Canvas(Modifier.fillMaxSize()) {
                        // Lua e faíscas sobre o card, como a rua nevada da referência.
                        drawCircle(
                            color = HpColors.cream.copy(alpha = 0.9f),
                            radius = 13.dp.toPx(),
                            center = Offset(size.width * 0.82f, size.height * 0.2f)
                        )
                        drawCircle(
                            color = Color(0xFF8A4B1F),
                            radius = 11.dp.toPx(),
                            center = Offset(size.width * 0.87f, size.height * 0.16f)
                        )
                        for (i in 0 until 22) {
                            val x = ((i * 37 + 9) % 100) / 100f * size.width
                            val y = ((i * 29 + 5) % 70) / 100f * size.height
                            drawCircle(
                                color = Color.White.copy(alpha = 0.75f),
                                radius = 1.8.dp.toPx(),
                                center = Offset(x, y)
                            )
                        }
                    }
                }
                Column(Modifier.fillMaxSize()) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Música",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (isHp) FontFamily.Serif else FontFamily.Default
                    )
                    Text(
                        "Toque para abrir o player",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }) {
                            Icon(
                                Icons.Filled.SkipPrevious,
                                contentDescription = "Anterior",
                                tint = Color.White
                            )
                        }
                        IconButton(onClick = { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Tocar ou pausar",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        IconButton(onClick = { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }) {
                            Icon(
                                Icons.Filled.SkipNext,
                                contentDescription = "Próxima",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // --- Rotação/silêncio/foco + brilho + volume ----------------------
        Row(
            Modifier.fillMaxWidth().height(196.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                Modifier.weight(1.55f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ControlRoundCard(
                        icon = Icons.Filled.ScreenLockRotation,
                        label = "Rotação",
                        active = state.rotationLocked,
                        isHp = isHp,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        if (!state.canWriteSettings) {
                            openWriteSettingsGrant(context)
                        } else {
                            runCatching {
                                Settings.System.putInt(
                                    context.contentResolver,
                                    Settings.System.ACCELEROMETER_ROTATION,
                                    if (state.rotationLocked) 1 else 0
                                )
                            }
                            refreshSoon()
                        }
                    }
                    ControlRoundCard(
                        icon = Icons.Filled.NotificationsOff,
                        label = "Silêncio",
                        active = state.dnd,
                        isHp = isHp,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        if (!state.canDnd) {
                            openIntent(
                                context,
                                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                            )
                        } else {
                            runCatching {
                                val nm = context.getSystemService(
                                    Context.NOTIFICATION_SERVICE
                                ) as NotificationManager
                                nm.setInterruptionFilter(
                                    if (state.dnd) NotificationManager.INTERRUPTION_FILTER_ALL
                                    else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                                )
                            }
                            refreshSoon()
                        }
                    }
                }
                // Card de foco (lua + nome do tema, como na referência)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(30.dp))
                        .background(
                            if (isHp) Brush.horizontalGradient(
                                listOf(HpColors.deepBrown, HpColors.brown)
                            ) else Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.28f),
                                    Color.White.copy(alpha = 0.14f)
                                )
                            )
                        )
                        .border(
                            1.5.dp,
                            if (isHp) HpColors.gold.copy(alpha = 0.8f)
                            else Color.White.copy(alpha = 0.5f),
                            RoundedCornerShape(30.dp)
                        )
                        .clickable {
                            openIntent(
                                context,
                                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                            )
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape)
                                .background(
                                    if (isHp) HpColors.cream
                                    else Color.White.copy(alpha = 0.85f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.DarkMode,
                                contentDescription = null,
                                tint = if (isHp) HpColors.orange else Color(0xFF4F46E5),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                if (isHp) "Harry Potter" else "Foco",
                                color = if (isHp) HpColors.cream else color,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = if (isHp) FontFamily.Serif
                                else FontFamily.Default
                            )
                            Text(
                                if (state.dnd) "Não Perturbe ligado"
                                else "Não Perturbe desligado",
                                color = (if (isHp) HpColors.cream else color)
                                    .copy(alpha = 0.8f),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            VerticalControlSlider(
                icon = Icons.Filled.LightMode,
                label = if (state.brightnessAuto) "Brilho auto" else "Brilho",
                badge = if (isHp) "9¾" else null,
                fraction = state.brightness,
                isHp = isHp,
                modifier = Modifier.weight(0.72f).fillMaxHeight()
            ) { fraction ->
                if (!state.canWriteSettings) {
                    openWriteSettingsGrant(context)
                } else {
                    runCatching {
                        Settings.System.putInt(
                            context.contentResolver,
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                        )
                        Settings.System.putInt(
                            context.contentResolver,
                            Settings.System.SCREEN_BRIGHTNESS,
                            (fraction * 255).toInt().coerceIn(8, 255)
                        )
                    }
                    refreshSoon()
                }
            }
            VerticalControlSlider(
                icon = Icons.Filled.VolumeUp,
                label = "Volume",
                badge = null,
                fraction = state.volume,
                isHp = isHp,
                modifier = Modifier.weight(0.72f).fillMaxHeight()
            ) { fraction ->
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                runCatching {
                    audio.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        (fraction * maxVol).toInt().coerceIn(0, maxVol),
                        0
                    )
                }
                refreshSoon()
            }
        }
        Spacer(Modifier.height(18.dp))

        // --- Atalhos circulares -------------------------------------------
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ControlShortcut(
                icon = if (torchOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                label = "Lanterna",
                active = torchOn,
                isHp = isHp,
                color = color
            ) { toggleTorch() }
            ControlShortcut(
                icon = Icons.Filled.Calculate,
                label = "Calculadora",
                active = false,
                isHp = isHp,
                color = color
            ) {
                openIntent(
                    context,
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
                )
            }
            ControlShortcut(
                icon = Icons.Filled.PhotoCamera,
                label = "Câmera",
                active = false,
                isHp = isHp,
                color = color
            ) {
                openIntent(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            }
            ControlShortcut(
                icon = Icons.Filled.BatterySaver,
                label = if (state.battery >= 0) "Bateria ${state.battery}%"
                else "Bateria",
                active = false,
                isHp = isHp,
                color = color
            ) {
                openIntent(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ControlShortcut(
                icon = Icons.Filled.LocationOn,
                label = "Localização",
                active = false,
                isHp = isHp,
                color = color
            ) {
                openIntent(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            ControlShortcut(
                icon = Icons.Filled.WifiTethering,
                label = "Hotspot",
                active = false,
                isHp = isHp,
                color = color
            ) {
                openIntent(context, Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
            ControlShortcut(
                icon = Icons.Filled.DarkMode,
                label = "Não Perturbe",
                active = state.dnd,
                isHp = isHp,
                color = color
            ) {
                if (!state.canDnd) {
                    openIntent(
                        context,
                        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    )
                } else {
                    runCatching {
                        val nm = context.getSystemService(
                            Context.NOTIFICATION_SERVICE
                        ) as NotificationManager
                        nm.setInterruptionFilter(
                            if (state.dnd) NotificationManager.INTERRUPTION_FILTER_ALL
                            else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        )
                    }
                    refreshSoon()
                }
            }
            ControlShortcut(
                icon = Icons.Filled.Settings,
                label = "Ajustes",
                active = false,
                isHp = isHp,
                color = color
            ) {
                openIntent(context, Intent(Settings.ACTION_SETTINGS))
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "Wi-Fi, Bluetooth, modo avião e dados móveis abrem o painel oficial " +
                "do Android (o sistema não deixa o launcher alternar direto). " +
                "Brilho e rotação pedem a permissão \"modificar configurações\" " +
                "na primeira vez; o Não Perturbe pede o acesso próprio dele.",
            color = color.copy(alpha = 0.7f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ControlToggle(
    icon: ImageVector,
    label: String,
    active: Boolean,
    isHp: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        active && isHp -> HpColors.orange
        active -> Color(0xFF2563EB)
        isHp -> HpColors.cream
        else -> Color.White.copy(alpha = 0.75f)
    }
    val fg = when {
        active && isHp -> HpColors.cream
        active -> Color.White
        isHp -> HpColors.orange
        else -> Color(0xFF1F2937)
    }
    Box(
        Modifier
            .size(62.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun ControlRoundCard(
    icon: ImageVector,
    label: String,
    active: Boolean,
    isHp: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = when {
        active && isHp -> HpColors.orange
        active -> Color(0xFF2563EB)
        isHp -> HpColors.brown
        else -> Color.White.copy(alpha = 0.22f)
    }
    val fg = if (isHp || active) HpColors.cream else Color.White
    Box(
        modifier
            .clip(CircleShape)
            .background(bg)
            .border(
                1.5.dp,
                if (isHp) HpColors.gold.copy(alpha = 0.7f)
                else Color.White.copy(alpha = 0.45f),
                CircleShape
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(28.dp))
            Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ControlShortcut(
    icon: ImageVector,
    label: String,
    active: Boolean,
    isHp: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    val tile = if (isHp) HpColors.tileFor(label) else null
    val bg = when {
        active && isHp -> HpColors.orange
        active -> Color(0xFF2563EB)
        isHp -> tile!!
        else -> Color.White.copy(alpha = 0.28f)
    }
    val fg = when {
        active -> Color.White
        isHp -> HpColors.onTile(tile!!)
        else -> color
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(78.dp)
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(bg)
                .border(
                    1.5.dp,
                    if (isHp) HpColors.gold.copy(alpha = 0.8f)
                    else Color.White.copy(alpha = 0.5f),
                    CircleShape
                )
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun VerticalControlSlider(
    icon: ImageVector,
    label: String,
    badge: String?,
    fraction: Float,
    isHp: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit
) {
    var localFraction by remember(fraction) { mutableFloatStateOf(fraction.coerceIn(0f, 1f)) }
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier
            .clip(shape)
            .background(
                if (isHp) HpColors.brown.copy(alpha = 0.92f)
                else Color.White.copy(alpha = 0.20f)
            )
            .border(
                1.5.dp,
                if (isHp) HpColors.gold.copy(alpha = 0.8f)
                else Color.White.copy(alpha = 0.5f),
                shape
            )
            .pointerInput(Unit) {
                fun update(y: Float) {
                    val f = (1f - y / size.height).coerceIn(0f, 1f)
                    localFraction = f
                    onChange(f)
                }
                detectDragGestures(
                    onDragStart = { offset -> update(offset.y) },
                    onDrag = { change, _ -> update(change.position.y) }
                )
            }
    ) {
        // Preenchimento de baixo para cima
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(localFraction.coerceIn(0.04f, 1f))
                .align(Alignment.BottomCenter)
                .background(
                    if (isHp) Brush.verticalGradient(
                        listOf(HpColors.orange, Color(0xFFF6B73C))
                    ) else Brush.verticalGradient(
                        listOf(Color(0xFF38BDF8), Color(0xFF2563EB))
                    )
                )
        )
        Column(
            Modifier.fillMaxSize().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (badge != null) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(HpColors.cream)
                        .border(1.5.dp, HpColors.gold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        badge,
                        color = HpColors.darkBrown,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Icon(
                icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
            Text(
                label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
