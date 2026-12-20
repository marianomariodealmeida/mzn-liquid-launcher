package com.mzn.liquidlauncher

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Process
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Atalho (shortcut) de um app, como os exibidos ao segurar o ícone
 * no launcher padrão (ex.: "Nova conversa" no WhatsApp).
 */
data class ShortcutEntry(
    val id: String,
    val label: String,
    val packageName: String
)

/**
 * Carrega os atalhos dinâmicos, de manifesto e fixados de [app].
 *
 * Só o launcher padrão (ou apps com permissão equivalente) consegue
 * ler os atalhos de outros apps; se este launcher não for o padrão,
 * o sistema lança [SecurityException] e a função degrada
 * graciosamente retornando lista vazia. No máximo 4 atalhos.
 */
fun loadShortcuts(context: Context, app: AppEntry): List<ShortcutEntry> {
    return runCatching {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
            ?: return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        val shortcuts = launcherApps.getShortcuts(query, Process.myUserHandle())
            ?: return emptyList()
        shortcuts
            .filter { it.isEnabled }
            .mapNotNull { info ->
                val label = info.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: info.longLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                ShortcutEntry(
                    id = info.id,
                    label = label,
                    packageName = info.`package`
                )
            }
            .distinctBy { it.id }
            .take(4)
    }.getOrDefault(emptyList())
}

/**
 * Abre o atalho [shortcut]. Retorna `true` se o sistema aceitou a
 * abertura, `false` em qualquer erro (atalho removido, sem permissão
 * por não ser o launcher padrão etc.).
 */
fun launchShortcut(context: Context, shortcut: ShortcutEntry): Boolean {
    return runCatching {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
            ?: return false
        launcherApps.startShortcut(
            shortcut.packageName,
            shortcut.id,
            null,
            null,
            Process.myUserHandle()
        )
        true
    }.getOrDefault(false)
}

/**
 * Carrega um ícone personalizado escolhido da galeria, a partir da
 * URI (em texto) persistida nas preferências.
 *
 * A imagem é reduzida para no máximo 256px no maior lado, mantendo a
 * proporção. Retorna `null` se a URI estiver vazia, inválida, sem
 * permissão de leitura ou não for uma imagem decodificável.
 */
fun loadCustomIcon(context: Context, uriString: String): ImageBitmap? {
    if (uriString.isBlank()) return null
    return runCatching {
        val uri = Uri.parse(uriString)
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null
        scaleDownToMax(bitmap, maxSize = 256).asImageBitmap()
    }.getOrNull()
}

/** Reduz [bitmap] para caber em [maxSize]px no maior lado, sem ampliar. */
private fun scaleDownToMax(bitmap: Bitmap, maxSize: Int): Bitmap {
    val largestSide = max(bitmap.width, bitmap.height)
    if (largestSide <= maxSize) return bitmap
    val scale = maxSize.toFloat() / largestSide
    val newWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
    val newHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}

/**
 * Nome em português da categoria declarada pelo app no manifesto
 * (`android:appCategory`, API 26+). Apps sem categoria declarada, ou
 * qualquer erro de leitura, caem em "Outros".
 */
fun appCategoryLabel(context: Context, app: AppEntry): String {
    val category = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getApplicationInfo(app.packageName, 0).category
    }.getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
    return when (category) {
        ApplicationInfo.CATEGORY_GAME -> "Jogos"
        ApplicationInfo.CATEGORY_AUDIO -> "Áudio"
        ApplicationInfo.CATEGORY_VIDEO -> "Vídeo"
        ApplicationInfo.CATEGORY_IMAGE -> "Imagens"
        ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        ApplicationInfo.CATEGORY_NEWS -> "Notícias"
        ApplicationInfo.CATEGORY_MAPS -> "Mapas"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Produtividade"
        ApplicationInfo.CATEGORY_ACCESSIBILITY -> "Acessibilidade"
        else -> "Outros"
    }
}

/**
 * Agrupa [apps] pela categoria (ver [appCategoryLabel]).
 *
 * O mapa retornado preserva a ordem: categorias em ordem alfabética,
 * com "Outros" sempre por último; dentro de cada grupo os apps vêm
 * ordenados pelo nome (label).
 */
fun groupAppsByCategory(
    context: Context,
    apps: List<AppEntry>
): Map<String, List<AppEntry>> {
    val grouped = apps.groupBy { appCategoryLabel(context, it) }
    val orderedKeys = grouped.keys.sortedWith(
        compareBy<String> { it == "Outros" }
            .thenBy { it.lowercase() }
    )
    return orderedKeys.associateWith { category ->
        grouped.getValue(category).sortedBy { it.label.lowercase() }
    }
}
