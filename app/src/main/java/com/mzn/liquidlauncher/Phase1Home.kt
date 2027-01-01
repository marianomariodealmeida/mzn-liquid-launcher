package com.mzn.liquidlauncher

import android.app.Activity
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// Fase 1: layout livre com páginas, arrastar e soltar, pastas, widgets,
// menu completo, gaveta agrupada e backup. Visual Liquid Glass preservado.
// ---------------------------------------------------------------------------

fun displayLabel(app: AppEntry, prefs: LauncherPrefs): String =
    MapCodec.decode(prefs.customLabelsJson)[app.key]?.takeIf { it.isNotBlank() } ?: app.label

@Composable
fun customIconFor(app: AppEntry, prefs: LauncherPrefs): ImageBitmap? {
    val context = LocalContext.current
    val uri = MapCodec.decode(prefs.customIconsJson)[app.key] ?: return null
    return remember(uri) { loadCustomIcon(context, uri) }
}

private fun occupiedCells(items: List<HomeItem>, page: Int, columns: Int, excludeId: String? = null): Set<Int> {
    val set = mutableSetOf<Int>()
    items.filter { it.page == page && it.id != excludeId }.forEach { item ->
        for (dy in 0 until item.spanY) for (dx in 0 until item.spanX) {
            set += item.cell + dy * columns + dx
        }
    }
    return set
}

private fun firstFreeCell(items: List<HomeItem>, columns: Int, rows: Int, spanX: Int, spanY: Int): Pair<Int, Int> {
    var page = 0
    while (true) {
        val occ = occupiedCells(items, page, columns)
        for (cell in 0 until columns * rows) {
            val x = cell % columns; val y = cell / columns
            if (x + spanX > columns || y + spanY > rows) continue
            val cells = (0 until spanY).flatMap { dy -> (0 until spanX).map { dx -> cell + dy * columns + dx } }
            if (cells.none { it in occ }) return page to cell
        }
        page++
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Phase1Home(
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    onUpdate: ((LauncherPrefs) -> LauncherPrefs) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenControl: () -> Unit,
    onLongPress: (AppEntry) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val widgetHost = remember { WidgetHost(context) }
    DisposableEffect(Unit) {
        widgetHost.start()
        onDispose { widgetHost.stop() }
    }

    var openFolder by remember { mutableStateOf<HomeItem?>(null) }
    var folderInDock by remember { mutableStateOf(false) }
    var showWidgetPicker by remember { mutableStateOf(false) }
    var widgetMenu by remember { mutableStateOf<HomeItem?>(null) }
    var pendingWidgetId by remember { mutableStateOf(-1) }
    var pendingProvider by remember { mutableStateOf<AppWidgetProviderInfo?>(null) }

    fun homeItems(columns: Int, rows: Int): List<HomeItem> {
        val decoded = LayoutCodec.decode(prefs.homeLayoutJson)
        return if (decoded.isNotEmpty() || apps.isEmpty()) decoded
        else defaultHomeItems(apps, prefs.favorites, columns, rows)
    }
    fun dockItems(): List<HomeItem> {
        val decoded = LayoutCodec.decode(prefs.dockLayoutJson)
        return if (decoded.isNotEmpty() || apps.isEmpty()) decoded
        else defaultDockItems(apps, prefs.dock).ifEmpty {
            apps.take(4).mapIndexed { i, a -> HomeItem("app:${a.key}", "app", a.key, a.label, page = 0, cell = i) }
        }
    }
    fun saveHome(items: List<HomeItem>) =
        onUpdate { it.copy(homeLayoutJson = LayoutCodec.encode(items)) }
    fun saveDock(items: List<HomeItem>) =
        onUpdate { it.copy(dockLayoutJson = LayoutCodec.encode(items.mapIndexed { i, it2 -> it2.copy(cell = i, page = 0) })) }

    fun addWidgetItem(widgetId: Int) {
        val columns = prefs.columns; val rows = 5
        val items = homeItems(columns, rows)
        val (page, cell) = firstFreeCell(items, columns, rows, 2, 2)
        saveHome(items + HomeItem("widget:$widgetId", "widget", page = page, cell = cell, widgetId = widgetId, spanX = 2, spanY = 2))
    }

    val configureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        if (result.resultCode == Activity.RESULT_OK && id >= 0) addWidgetItem(id)
        else if (id >= 0) widgetHost.delete(id)
        pendingWidgetId = -1; pendingProvider = null
    }
    val bindLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId; val provider = pendingProvider
        if (result.resultCode == Activity.RESULT_OK && id >= 0 && provider != null) {
            val configure = provider.configure
            if (configure != null) configureLauncher.launch(configureWidgetIntent(id, configure))
            else { addWidgetItem(id); pendingWidgetId = -1; pendingProvider = null }
        } else {
            if (id >= 0) widgetHost.delete(id)
            pendingWidgetId = -1; pendingProvider = null
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        val landscape = maxWidth > maxHeight
        val columns = if (landscape) prefs.columns + 3 else prefs.columns
        val rows = if (landscape) 3 else 5
        val items = homeItems(columns, rows)
        val pageCount = ((items.maxOfOrNull { it.page } ?: 0) + 2).coerceAtLeast(1)
        val pagerState = rememberPagerState(pageCount = { pageCount })

        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToolsPill(prefs, onOpenTools)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPanel(prefs = prefs, radiusDp = 999f) {
                        Row(
                            modifier = Modifier.clickable { showWidgetPicker = true }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Adicionar widget",
                                tint = contentColorFor(prefs), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Widget", color = contentColorFor(prefs), fontSize = 14.sp)
                        }
                    }
                    SettingsPill(prefs, onOpenSettings)
                }
            }
            if (!landscape) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            var totalY = 0f
                            detectVerticalDragGestures(
                                onDragStart = { totalY = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    totalY += dragAmount
                                    if (totalY > 90f) {
                                        totalY = 0f
                                        onOpenControl()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ClockHeader(prefs, compact = false)
                    DepthForeground(prefs)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    GlassPanel(prefs = prefs, radiusDp = 999f) {
                        Row(
                            modifier = Modifier.clickable { onOpenControl() }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Abrir central de controle",
                                tint = contentColorFor(prefs),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "Central de controle",
                                color = contentColorFor(prefs),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    GlassPanel(prefs = prefs, radiusDp = 999f) {
                        Row(
                            modifier = Modifier.clickable { onOpenControl() }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Abrir central de controle",
                                tint = contentColorFor(prefs),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "Central de controle",
                                color = contentColorFor(prefs),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { page ->
                HomePage(
                    page = page, columns = columns, rows = rows,
                    items = items, apps = apps, prefs = prefs,
                    widgetHost = widgetHost,
                    onSave = { saveHome(it) },
                    onOpenFolder = { openFolder = it; folderInDock = false },
                    onLongPress = onLongPress,
                    onWidgetLongPress = { widgetMenu = it },
                    onDragToPage = { dir ->
                        val target = (pagerState.currentPage + dir).coerceIn(0, pageCount - 1)
                        if (target != pagerState.currentPage) scope.launch { pagerState.animateScrollToPage(target) }
                    },
                    currentPage = pagerState.currentPage
                )
            }
            // Indicador de páginas
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(pageCount) { i ->
                    Box(
                        Modifier.padding(horizontal = 3.dp).size(if (i == pagerState.currentPage) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(contentColorFor(prefs).copy(alpha = if (i == pagerState.currentPage) 0.9f else 0.35f))
                    )
                }
            }
            Phase1Dock(
                items = dockItems(), apps = apps, prefs = prefs,
                onSave = { saveDock(it) },
                onOpenDrawer = onOpenDrawer,
                onOpenFolder = { openFolder = it; folderInDock = true },
                onLongPress = onLongPress
            )
        }
    }

    openFolder?.let { folder ->
        FolderDialog(
            folder = folder, apps = apps, prefs = prefs,
            onDismiss = { openFolder = null },
            onLongPress = { openFolder = null; onLongPress(it) },
            onChange = { updated ->
                if (folderInDock) {
                    val items = dockItems().map { if (it.id == updated.id) updated else it }
                        .filter { it.kind != "folder" || it.appKeys.isNotEmpty() }
                    saveDock(items)
                } else {
                    val items = homeItems(prefs.columns, 5).map { if (it.id == updated.id) updated else it }
                        .filter { it.kind != "folder" || it.appKeys.isNotEmpty() }
                    saveHome(items)
                }
                openFolder = if (updated.appKeys.isEmpty()) null else updated
            }
        )
    }

    if (showWidgetPicker) {
        WidgetPickerDialog(
            providers = remember { widgetHost.providers() },
            labelFor = { widgetLabel(context, it) },
            onPick = { provider ->
                showWidgetPicker = false
                val id = widgetHost.allocate()
                pendingWidgetId = id; pendingProvider = provider
                if (widgetHost.bind(id, provider.provider)) {
                    val configure = provider.configure
                    if (configure != null) configureLauncher.launch(configureWidgetIntent(id, configure))
                    else { addWidgetItem(id); pendingWidgetId = -1; pendingProvider = null }
                } else {
                    bindLauncher.launch(bindWidgetIntent(id, provider.provider))
                }
            },
            onDismiss = { showWidgetPicker = false }
        )
    }

    widgetMenu?.let { item ->
        val color = contentColorFor(prefs)
        Dialog(onDismissRequest = { widgetMenu = null }) {
            GlassPanel(prefs = prefs, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("Widget", color = color, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    listOf(2 to 2, 4 to 2, 2 to 3, 4 to 3, 4 to 4).forEach { (sx, sy) ->
                        MenuRow("Tamanho ${sx}×${sy}", Icons.Filled.Apps, color) {
                            val items = homeItems(prefs.columns, 5).map {
                                if (it.id == item.id) it.copy(spanX = sx.coerceAtMost(prefs.columns), spanY = sy) else it
                            }
                            saveHome(items); widgetMenu = null
                        }
                    }
                    MenuRow("Remover widget", Icons.Filled.Delete, Color(0xFFEF4444)) {
                        widgetHost.delete(item.widgetId)
                        saveHome(homeItems(prefs.columns, 5).filter { it.id != item.id })
                        widgetMenu = null
                    }
                    TextButton(onClick = { widgetMenu = null }, modifier = Modifier.align(Alignment.End)) {
                        Text("Cancelar")
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePage(
    page: Int, columns: Int, rows: Int,
    items: List<HomeItem>, apps: List<AppEntry>, prefs: LauncherPrefs,
    widgetHost: WidgetHost,
    onSave: (List<HomeItem>) -> Unit,
    onOpenFolder: (HomeItem) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onWidgetLongPress: (HomeItem) -> Unit,
    onDragToPage: (Int) -> Unit,
    currentPage: Int
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var edgeTriggered by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val cellW = maxWidth / columns
        val cellH = maxHeight / rows
        val cellWPx = with(density) { cellW.toPx() }
        val cellHPx = with(density) { cellH.toPx() }

        // Ícones vivos ocupam as duas primeiras células livres da página 0
        // apenas quando não há layout salvo ainda (comportamento anterior).
        items.filter { it.page == page }.forEach { item ->
            val x = item.cell % columns; val y = item.cell / columns
            val isDragging = dragId == item.id
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (x * cellWPx + if (isDragging) dragOffset.x else 0f).roundToInt(),
                            (y * cellHPx + if (isDragging) dragOffset.y else 0f).roundToInt()
                        )
                    }
                    .size(cellW * item.spanX, cellH * item.spanY)
                    .zIndex(if (isDragging) 2f else 1f)
                    .pointerInput(item.id, page, currentPage) {
                        detectTapGestures(onTap = {
                            when (item.kind) {
                                "app" -> apps.firstOrNull { it.key == item.appKey }
                                    ?.let { launchApp(context, it) }
                                "folder" -> onOpenFolder(item)
                            }
                        })
                    }
                    .pointerInput(item.id, page, currentPage, items) {
                        var total = Offset.Zero
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragId = item.id; dragOffset = Offset.Zero; total = Offset.Zero; edgeTriggered = false },
                            onDrag = { change, amount ->
                                change.consume()
                                total += amount; dragOffset = total
                                val centerX = (x + 0.5f) * cellWPx + total.x
                                if (!edgeTriggered && centerX > cellWPx * columns - 40f) {
                                    edgeTriggered = true; onDragToPage(1)
                                } else if (!edgeTriggered && centerX < 40f) {
                                    edgeTriggered = true; onDragToPage(-1)
                                }
                            },
                            onDragEnd = {
                                val moved = abs(total.x) + abs(total.y) > 24f
                                dragId = null; dragOffset = Offset.Zero
                                if (!moved) {
                                    when (item.kind) {
                                        "app" -> apps.firstOrNull { it.key == item.appKey }
                                            ?.let(onLongPress)
                                        "folder" -> onOpenFolder(item)
                                        "widget" -> onWidgetLongPress(item)
                                    }
                                    return@detectDragGesturesAfterLongPress
                                }
                                val targetPage = currentPage
                                val cx = ((x + item.spanX / 2f) * cellWPx + total.x) / cellWPx
                                val cy = ((y + item.spanY / 2f) * cellHPx + total.y) / cellHPx
                                val tx = (cx - item.spanX / 2f).roundToInt().coerceIn(0, columns - item.spanX)
                                val ty = (cy - item.spanY / 2f).roundToInt().coerceIn(0, rows - item.spanY)
                                val targetCell = ty * columns + tx
                                val occupant = items.firstOrNull {
                                    it.id != item.id && it.page == targetPage &&
                                        targetCell in occupiedCells(listOf(it), targetPage, columns)
                                }
                                val newItems = when {
                                    occupant == null -> items.map {
                                        if (it.id == item.id) it.copy(page = targetPage, cell = targetCell) else it
                                    }
                                    occupant.kind == "folder" && item.kind == "app" -> items
                                        .filter { it.id != item.id }
                                        .map {
                                            if (it.id == occupant.id)
                                                it.copy(appKeys = (it.appKeys + item.appKey).distinct())
                                            else it
                                        }
                                    occupant.kind == "app" && item.kind == "app" -> items
                                        .filter { it.id != item.id && it.id != occupant.id } +
                                        HomeItem(
                                            id = "folder:${System.currentTimeMillis()}",
                                            kind = "folder", name = "Pasta",
                                            appKeys = listOf(occupant.appKey, item.appKey),
                                            page = targetPage, cell = occupant.cell
                                        )
                                    occupant.kind == "app" && item.kind == "folder" -> items
                                        .filter { it.id != occupant.id }
                                        .map {
                                            if (it.id == item.id) it.copy(
                                                page = targetPage, cell = occupant.cell,
                                                appKeys = (it.appKeys + occupant.appKey).distinct()
                                            ) else it
                                        }
                                    else -> items // widget no caminho: cancela
                                }
                                onSave(newItems)
                            },
                            onDragCancel = { dragId = null; dragOffset = Offset.Zero }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                when (item.kind) {
                    "app" -> apps.firstOrNull { it.key == item.appKey }?.let { app ->
                        AppIcon(
                            app, prefs,
                            labelOverride = displayLabel(app, prefs),
                            iconOverride = customIconFor(app, prefs),
                            onClickOverride = { launchApp(context, app) },
                            onLongPress = {}
                        )
                    }
                    "folder" -> FolderIcon(item, apps, prefs)
                    "widget" -> WidgetView(widgetHost, item.widgetId, Modifier.fillMaxSize().padding(4.dp))
                }
            }
        }
    }
}

@Composable
private fun FolderIcon(folder: HomeItem, apps: List<AppEntry>, prefs: LauncherPrefs) {
    val color = contentColorFor(prefs)
    val isHp = prefs.launcherTheme == LauncherTheme.HARRY_POTTER
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
        GlassPanel(
            prefs = prefs,
            radiusDp = (prefs.cornerRadius * 0.62f).coerceIn(10f, 34f),
            tileTint = if (isHp) HpColors.burgundy else null,
            modifier = Modifier.size((prefs.iconSize + 14).dp)
        ) {
            val inside = folder.appKeys.mapNotNull { key -> apps.firstOrNull { it.key == key } }.take(4)
            Column(
                Modifier.fillMaxSize().padding(8.dp),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                inside.chunked(2).forEach { rowApps ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        rowApps.forEach { app ->
                            val icon = customIconFor(app, prefs) ?: app.icon
                            if (icon != null) {
                                Image(icon, contentDescription = null,
                                    modifier = Modifier.size((prefs.iconSize * 0.38f).dp)
                                        .clip(if (isHp) CircleShape else RoundedCornerShape(6.dp)))
                            } else {
                                Text(
                                    app.label.take(1),
                                    color = if (isHp) HpColors.cream else color,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
        if (prefs.showLabels) {
            Spacer(Modifier.height(4.dp))
            Text(
                folder.name.ifBlank { "Pasta" }, color = color, fontSize = 12.sp,
                fontWeight = if (isHp) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.width((prefs.iconSize + 22).dp))
        }
    }
}

@Composable
private fun FolderDialog(
    folder: HomeItem, apps: List<AppEntry>, prefs: LauncherPrefs,
    onDismiss: () -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onChange: (HomeItem) -> Unit
) {
    val context = LocalContext.current
    val color = contentColorFor(prefs)
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    Dialog(onDismissRequest = onDismiss) {
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Nome da pasta") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                val inside = folder.appKeys.mapNotNull { key -> apps.firstOrNull { it.key == key } }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(inside, key = { it.key }) { app ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AppIcon(
                                app, prefs,
                                labelOverride = displayLabel(app, prefs),
                                iconOverride = customIconFor(app, prefs),
                                onClickOverride = { onDismiss(); launchApp(context, app) },
                                onLongPress = onLongPress
                            )
                            TextButton(onClick = {
                                onChange(folder.copy(name = name, appKeys = folder.appKeys - app.key))
                            }) { Text("Tirar", fontSize = 11.sp) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { onChange(folder.copy(name = name, appKeys = emptyList())) }) {
                        Text("Desfazer pasta", color = Color(0xFFEF4444))
                    }
                    TextButton(onClick = { onChange(folder.copy(name = name)); onDismiss() }) {
                        Text("Salvar")
                    }
                }
            }
        }
    }
}

@Composable
private fun Phase1Dock(
    items: List<HomeItem>, apps: List<AppEntry>, prefs: LauncherPrefs,
    onSave: (List<HomeItem>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenFolder: (HomeItem) -> Unit,
    onLongPress: (AppEntry) -> Unit
) {
    val context = LocalContext.current
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragX by remember { mutableStateOf(0f) }
    GlassPanel(
        prefs = prefs,
        radiusDp = prefs.cornerRadius + 8f,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.sortedBy { it.cell }.forEach { item ->
                val index = items.sortedBy { it.cell }.indexOf(item)
                Box(
                    modifier = Modifier
                        .offset { IntOffset(if (dragId == item.id) dragX.roundToInt() else 0, 0) }
                        .zIndex(if (dragId == item.id) 2f else 1f)
                        .pointerInput(item.id, items) {
                            detectTapGestures(onTap = {
                                when (item.kind) {
                                    "app" -> apps.firstOrNull { it.key == item.appKey }
                                        ?.let { launchApp(context, it) }
                                    "folder" -> onOpenFolder(item)
                                }
                            })
                        }
                        .pointerInput(item.id, items) {
                            var total = 0f
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragId = item.id; dragX = 0f; total = 0f },
                                onDrag = { change, amount -> change.consume(); total += amount.x; dragX = total },
                                onDragEnd = {
                                    dragId = null; dragX = 0f
                                    if (abs(total) < 24f) {
                                        when (item.kind) {
                                            "app" -> apps.firstOrNull { it.key == item.appKey }?.let(onLongPress)
                                            "folder" -> onOpenFolder(item)
                                        }
                                        return@detectDragGesturesAfterLongPress
                                    }
                                    val slotPx = 220f
                                    val target = (index + (total / slotPx).roundToInt())
                                        .coerceIn(0, items.size - 1)
                                    val sorted = items.sortedBy { it.cell }
                                    val occupant = sorted.getOrNull(target)
                                    val frac = abs(total / slotPx - (total / slotPx).roundToInt())
                                    val newItems = when {
                                        occupant == null || occupant.id == item.id -> items
                                        frac < 0.22f && occupant.kind == "folder" && item.kind == "app" ->
                                            items.filter { it.id != item.id }.map {
                                                if (it.id == occupant.id)
                                                    it.copy(appKeys = (it.appKeys + item.appKey).distinct()) else it
                                            }
                                        frac < 0.22f && occupant.kind == "app" && item.kind == "app" ->
                                            items.filter { it.id != item.id && it.id != occupant.id } +
                                                HomeItem(
                                                    id = "folder:${System.currentTimeMillis()}",
                                                    kind = "folder", name = "Pasta",
                                                    appKeys = listOf(occupant.appKey, item.appKey),
                                                    page = 0, cell = occupant.cell
                                                )
                                        else -> {
                                            val mutable = sorted.toMutableList()
                                            mutable.remove(item); mutable.add(target, item)
                                            mutable
                                        }
                                    }
                                    onSave(newItems)
                                },
                                onDragCancel = { dragId = null; dragX = 0f }
                            )
                        }
                ) {
                    when (item.kind) {
                        "app" -> apps.firstOrNull { it.key == item.appKey }?.let { app ->
                            AppIcon(
                                app, prefs, showLabel = false,
                                labelOverride = displayLabel(app, prefs),
                                iconOverride = customIconFor(app, prefs),
                                onClickOverride = { launchApp(context, app) },
                                onLongPress = {}
                            )
                        }
                        "folder" -> FolderIcon(item, apps, prefs)
                    }
                }
            }
            DrawerButton(prefs, onOpenDrawer)
        }
    }
}

@Composable
fun Phase1AppMenu(
    app: AppEntry,
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    onDismiss: () -> Unit,
    onUpdate: ((LauncherPrefs) -> LauncherPrefs) -> Unit
) {
    val context = LocalContext.current
    val color = contentColorFor(prefs)
    val homeItems = LayoutCodec.decode(prefs.homeLayoutJson)
    val dockItems = LayoutCodec.decode(prefs.dockLayoutJson)
    val inHome = homeItems.any { it.appKey == app.key || app.key in it.appKeys } ||
        (homeItems.isEmpty() && app.key in prefs.favorites)
    val inDock = dockItems.any { it.appKey == app.key || app.key in it.appKeys } ||
        (dockItems.isEmpty() && app.key in prefs.dock)
    val hidden = app.key in prefs.hiddenApps
    val shortcuts = remember(app.key) { loadShortcuts(context, app) }
    var renaming by remember { mutableStateOf(false) }
    var newName by remember(app.key) { mutableStateOf(displayLabel(app, prefs)) }

    val iconPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onUpdate { p ->
                val map = MapCodec.decode(p.customIconsJson) + (app.key to uri.toString())
                p.copy(customIconsJson = MapCodec.encode(map))
            }
            onDismiss()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val icon = customIconFor(app, prefs) ?: app.icon
                    if (icon != null) {
                        Image(icon, contentDescription = app.label,
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)))
                        Spacer(Modifier.width(12.dp))
                    }
                    Column {
                        Text(displayLabel(app, prefs), color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(app.packageName, color = color.copy(alpha = 0.7f), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                LazyColumn(Modifier.fillMaxWidth().height(430.dp)) {
                    item {
                        MenuRow("Abrir", Icons.Filled.Apps, color) { onDismiss(); launchApp(context, app) }
                    }
                    items(shortcuts, key = { it.id }) { shortcut ->
                        MenuRow(shortcut.label, Icons.Filled.PushPin, color) {
                            onDismiss(); launchShortcut(context, shortcut)
                        }
                    }
                    item {
                        MenuRow(
                            if (inHome) "Remover da tela inicial" else "Adicionar à tela inicial",
                            if (inHome) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, color
                        ) {
                            onUpdate { p ->
                                val current = LayoutCodec.decode(p.homeLayoutJson)
                                    .ifEmpty { defaultHomeItems(apps, p.favorites, p.columns, 5) }
                                val updated = if (inHome) {
                                    current.filter { it.appKey != app.key }
                                        .map { it.copy(appKeys = it.appKeys - app.key) }
                                        .filter { it.kind != "folder" || it.appKeys.isNotEmpty() }
                                } else {
                                    val (page, cell) = firstFreeCell(current, p.columns, 5, 1, 1)
                                    current + HomeItem("app:${app.key}", "app", app.key, app.label, page = page, cell = cell)
                                }
                                p.copy(
                                    homeLayoutJson = LayoutCodec.encode(updated),
                                    favorites = if (inHome) p.favorites - app.key else p.favorites + app.key
                                )
                            }
                            onDismiss()
                        }
                        MenuRow(
                            if (inDock) "Remover do dock" else "Adicionar ao dock",
                            Icons.Filled.PushPin, color
                        ) {
                            onUpdate { p ->
                                val current = LayoutCodec.decode(p.dockLayoutJson)
                                    .ifEmpty { defaultDockItems(apps, p.dock) }
                                val updated = if (inDock) {
                                    current.filter { it.appKey != app.key }
                                        .map { it.copy(appKeys = it.appKeys - app.key) }
                                        .filter { it.kind != "folder" || it.appKeys.isNotEmpty() }
                                } else {
                                    (current + HomeItem("app:${app.key}", "app", app.key, app.label, cell = current.size)).take(5)
                                }
                                p.copy(
                                    dockLayoutJson = LayoutCodec.encode(
                                        updated.mapIndexed { i, it2 -> it2.copy(cell = i, page = 0) }
                                    ),
                                    dock = if (inDock) p.dock - app.key else p.dock + app.key
                                )
                            }
                            onDismiss()
                        }
                        MenuRow(if (hidden) "Mostrar na gaveta" else "Ocultar da gaveta",
                            Icons.Filled.Close, color) {
                            onUpdate { p ->
                                p.copy(hiddenApps = if (hidden) p.hiddenApps - app.key else p.hiddenApps + app.key)
                            }
                            onDismiss()
                        }
                        MenuRow("Renomear", Icons.Filled.Info, color) { renaming = true }
                        MenuRow("Trocar ícone (galeria)", Icons.Filled.Apps, color) {
                            iconPicker.launch(arrayOf("image/*"))
                        }
                        if (MapCodec.decode(prefs.customIconsJson).containsKey(app.key) ||
                            MapCodec.decode(prefs.customLabelsJson).containsKey(app.key)
                        ) {
                            MenuRow("Restaurar nome e ícone", Icons.Filled.Close, color) {
                                onUpdate { p ->
                                    p.copy(
                                        customIconsJson = MapCodec.encode(MapCodec.decode(p.customIconsJson) - app.key),
                                        customLabelsJson = MapCodec.encode(MapCodec.decode(p.customLabelsJson) - app.key)
                                    )
                                }
                                onDismiss()
                            }
                        }
                        MenuRow("Informações do app", Icons.Filled.Info, color) {
                            onDismiss(); openAppInfo(context, app)
                        }
                        MenuRow("Desinstalar", Icons.Filled.Delete, Color(0xFFEF4444)) {
                            onDismiss(); uninstallApp(context, app)
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Cancelar")
                }
            }
        }
    }

    if (renaming) {
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Renomear app") },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it },
                    singleLine = true, label = { Text("Nome") })
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdate { p ->
                        val map = if (newName.isBlank() || newName == app.label)
                            MapCodec.decode(p.customLabelsJson) - app.key
                        else MapCodec.decode(p.customLabelsJson) + (app.key to newName.trim())
                        p.copy(customLabelsJson = MapCodec.encode(map))
                    }
                    renaming = false; onDismiss()
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun Phase1Drawer(
    apps: List<AppEntry>,
    prefs: LauncherPrefs,
    onBack: () -> Unit,
    onLongPress: (AppEntry) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("todos") } // todos | categorias | ocultos
    val color = contentColorFor(prefs)
    val visible = apps.filter { it.key !in prefs.hiddenApps }
    val base = when (mode) {
        "ocultos" -> apps.filter { it.key in prefs.hiddenApps }
        else -> visible
    }
    val filtered = if (query.isBlank()) base
    else base.filter { displayLabel(it, prefs).contains(query.trim(), ignoreCase = true) }

    BoxWithConstraints(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        val landscape = maxWidth > maxHeight
        val columns = if (landscape) prefs.columns + 4 else prefs.columns
        GlassPanel(prefs = prefs, modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Todos os apps", color = color, fontSize = 24.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = color)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Buscar app") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("todos" to "Todos", "categorias" to "Categorias", "ocultos" to "Ocultos")
                        .forEach { (value, label) ->
                            if (mode == value) Button(onClick = { mode = value }) { Text(label) }
                            else OutlinedButton(onClick = { mode = value }) { Text(label) }
                        }
                }
                Spacer(Modifier.height(12.dp))
                if (filtered.isEmpty()) {
                    Text(
                        when {
                            apps.isEmpty() -> "Carregando apps…"
                            mode == "ocultos" -> "Nenhum app oculto."
                            else -> "Nenhum app encontrado."
                        },
                        color = color.copy(alpha = 0.8f)
                    )
                } else if (mode == "categorias") {
                    val groups = remember(filtered) { groupAppsByCategory(context, filtered) }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        groups.forEach { (category, groupApps) ->
                            item(key = "cat:$category", span = { GridItemSpan(maxLineSpan) }) {
                                Text(category, color = color, fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 8.dp))
                            }
                            items(groupApps, key = { it.key }) { app ->
                                AppIcon(
                                    app, prefs,
                                    animate = prefs.iconAnimationScope == IconAnimationScope.TODOS,
                                    labelOverride = displayLabel(app, prefs),
                                    iconOverride = customIconFor(app, prefs),
                                    onLongPress = onLongPress
                                )
                            }
                        }
                    }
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
                                app, prefs,
                                animate = prefs.iconAnimationScope == IconAnimationScope.TODOS,
                                labelOverride = displayLabel(app, prefs),
                                iconOverride = customIconFor(app, prefs),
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
fun BackupSection(prefs: LauncherPrefs, color: Color, onReloadPrefs: () -> Unit) {
    val context = LocalContext.current
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(BackupCodec.export(context).toByteArray(Charsets.UTF_8))
                } ?: error("sem stream")
            }.isSuccess
            Toast.makeText(context,
                if (ok) "Backup exportado." else "Não foi possível exportar.",
                Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val json = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            }.getOrNull()
            val ok = json != null && BackupCodec.import(context, json)
            if (ok) onReloadPrefs()
            Toast.makeText(context,
                if (ok) "Backup restaurado." else "Arquivo de backup inválido.",
                Toast.LENGTH_SHORT).show()
        }
    }
    Text(
        "Exporte configurações, layout, pastas e personalização para um arquivo JSON e restaure quando quiser.",
        color = color.copy(alpha = 0.75f), fontSize = 14.sp
    )
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { exportLauncher.launch("mzn-liquid-launcher-backup.json") }) {
            Text("Exportar backup")
        }
        OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }) {
            Text("Importar backup")
        }
    }
}
