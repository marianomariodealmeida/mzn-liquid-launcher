package com.mzn.liquidlauncher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Modelo do layout livre da tela inicial (Fase 1).
 *
 * Cada item ocupa uma célula ([cell]) de uma página ([page]) da grade.
 * [kind] é um de: "app", "folder" ou "widget".
 * - app: [appKey] guarda a key do app ("pacote/classe", ver [AppEntry.key]).
 * - folder: [name] é o nome da pasta e [appKeys] as keys dos apps dentro dela.
 * - widget: [widgetId] é o id do AppWidget e [spanX]/[spanY] o tamanho em células.
 */
data class HomeItem(
    val id: String,
    val kind: String,
    val appKey: String = "",
    val name: String = "",
    val appKeys: List<String> = emptyList(),
    val page: Int = 0,
    val cell: Int = 0,
    val widgetId: Int = -1,
    val spanX: Int = 1,
    val spanY: Int = 1
)

/**
 * Serializa a lista de [HomeItem] para JSON (array de objetos) e de volta,
 * usando apenas o org.json que já vem no Android.
 */
object LayoutCodec {

    private val KINDS = setOf("app", "folder", "widget")

    fun encode(items: List<HomeItem>): String {
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("kind", item.kind)
            obj.put("appKey", item.appKey)
            obj.put("name", item.name)
            obj.put("appKeys", JSONArray(item.appKeys))
            obj.put("page", item.page)
            obj.put("cell", item.cell)
            obj.put("widgetId", item.widgetId)
            obj.put("spanX", item.spanX)
            obj.put("spanY", item.spanY)
            array.put(obj)
        }
        return array.toString()
    }

    /**
     * Tolerante a erro: JSON vazio, inválido ou que não seja um array
     * retorna lista vazia. Itens individuais quebrados são pulados,
     * sem derrubar o restante do layout.
     */
    fun decode(json: String): List<HomeItem> {
        if (json.isBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val items = mutableListOf<HomeItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val kind = obj.optString("kind")
            if (kind !in KINDS) continue
            val appKey = obj.optString("appKey")
            // Sem id salvo, deriva um estável a partir do app quando possível.
            var id = obj.optString("id")
            if (id.isBlank() && appKey.isNotBlank()) id = "app:$appKey"
            if (id.isBlank()) continue
            val appKeys = mutableListOf<String>()
            val keysArray = obj.optJSONArray("appKeys")
            if (keysArray != null) {
                for (j in 0 until keysArray.length()) {
                    val key = keysArray.optString(j)
                    if (key.isNotBlank()) appKeys.add(key)
                }
            }
            items.add(
                HomeItem(
                    id = id,
                    kind = kind,
                    appKey = appKey,
                    name = obj.optString("name"),
                    appKeys = appKeys,
                    page = obj.optInt("page", 0).coerceAtLeast(0),
                    cell = obj.optInt("cell", 0).coerceAtLeast(0),
                    widgetId = obj.optInt("widgetId", -1),
                    spanX = obj.optInt("spanX", 1).coerceAtLeast(1),
                    spanY = obj.optInt("spanY", 1).coerceAtLeast(1)
                )
            )
        }
        return items
    }
}

/**
 * Layout inicial da home a partir dos favoritos atuais.
 *
 * Os favoritos que ainda estão instalados são distribuídos em páginas de
 * [columns] x [rows] células, na ordem em que aparecem em [apps].
 * Se não houver nenhum favorito válido, usa os primeiros apps (uma página).
 * Os ids são estáveis: "app:<key>".
 */
fun defaultHomeItems(
    apps: List<AppEntry>,
    favorites: Set<String>,
    columns: Int,
    rows: Int
): List<HomeItem> {
    val cellsPerPage = columns.coerceAtLeast(1) * rows.coerceAtLeast(1)
    val chosen = apps.filter { it.key in favorites }
        .ifEmpty { apps.take(cellsPerPage) }
    return chosen.mapIndexed { index, app ->
        HomeItem(
            id = "app:${app.key}",
            kind = "app",
            appKey = app.key,
            name = app.label,
            page = index / cellsPerPage,
            cell = index % cellsPerPage
        )
    }
}

/**
 * Layout inicial do dock a partir das keys salvas em [dock]:
 * até 5 apps ainda instalados, na ordem de [apps], com cell = posição.
 * Dock vazio (ou só com apps desinstalados) retorna lista vazia.
 */
fun defaultDockItems(apps: List<AppEntry>, dock: Set<String>): List<HomeItem> {
    return apps.filter { it.key in dock }
        .take(5)
        .mapIndexed { index, app ->
            HomeItem(
                id = "app:${app.key}",
                kind = "app",
                appKey = app.key,
                name = app.label,
                page = 0,
                cell = index
            )
        }
}

/**
 * Backup/restauração de TODAS as preferências do launcher.
 *
 * Formato: {"app":"mzn-liquid-launcher","version":1,
 *           "prefs":{"chave":{"t":"s|i|f|b|ss","v":...}}}
 * onde t é o tipo: s=String, i=Int, f=Float, b=Boolean, ss=Set<String>.
 */
object BackupCodec {

    private const val PREFS_NAME = "liquid_launcher"
    private const val APP_ID = "mzn-liquid-launcher"
    private const val VERSION = 1

    /** Exporta todas as entradas do SharedPreferences para JSON. */
    fun export(context: Context): String {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefs = JSONObject()
        for ((key, value) in sp.all) {
            // Entrada com tipo inesperado (ou float inválido) é pulada,
            // sem impedir o backup do restante.
            runCatching {
                val entry = JSONObject()
                when (value) {
                    is String -> {
                        entry.put("t", "s")
                        entry.put("v", value)
                    }
                    is Int -> {
                        entry.put("t", "i")
                        entry.put("v", value)
                    }
                    is Float -> {
                        entry.put("t", "f")
                        entry.put("v", value.toDouble())
                    }
                    is Boolean -> {
                        entry.put("t", "b")
                        entry.put("v", value)
                    }
                    is Set<*> -> {
                        entry.put("t", "ss")
                        entry.put("v", JSONArray(value.filterIsInstance<String>().sorted()))
                    }
                    else -> return@runCatching
                }
                prefs.put(key, entry)
            }
        }
        val root = JSONObject()
        root.put("app", APP_ID)
        root.put("version", VERSION)
        root.put("prefs", prefs)
        return root.toString()
    }

    /**
     * Restaura um backup gerado por [export]: valida o JSON inteiro antes
     * de tocar nas preferências (backup inválido não apaga nada), depois
     * limpa e regrava tudo. Retorna true em caso de sucesso.
     */
    fun import(context: Context, json: String): Boolean {
        if (json.isBlank()) return false
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return false
        // Se o campo app existir e for de outro app, recusa.
        val app = root.optString("app")
        if (app.isNotBlank() && app != APP_ID) return false
        val prefs = root.optJSONObject("prefs") ?: return false

        // Primeiro converte tudo para valores tipados; só depois grava.
        val values = mutableMapOf<String, Any>()
        val keys = prefs.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val entry = prefs.optJSONObject(key) ?: continue
            if (entry.isNull("v")) continue
            val value: Any = when (entry.optString("t")) {
                "s" -> entry.optString("v")
                "i" -> entry.optInt("v")
                "f" -> {
                    val d = entry.optDouble("v")
                    if (d.isNaN() || d.isInfinite()) continue
                    d.toFloat()
                }
                "b" -> entry.optBoolean("v")
                "ss" -> {
                    val array = entry.optJSONArray("v") ?: continue
                    val set = mutableSetOf<String>()
                    for (i in 0 until array.length()) {
                        val item = array.optString(i)
                        if (item.isNotBlank()) set.add(item)
                    }
                    set
                }
                else -> continue
            }
            values[key] = value
        }

        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = sp.edit().clear()
        for ((key, value) in values) {
            when (value) {
                is String -> editor.putString(key, value)
                is Int -> editor.putInt(key, value)
                is Float -> editor.putFloat(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        return editor.commit()
    }
}

/**
 * Codec simples para mapas String->String (ex.: nomes/ícones personalizados),
 * gravados como um objeto JSON {"chave":"valor"}.
 */
object MapCodec {

    fun encode(map: Map<String, String>): String {
        val obj = JSONObject()
        // Ordena as chaves para a saída ser estável entre gravações.
        for (key in map.keys.sorted()) {
            obj.put(key, map[key])
        }
        return obj.toString()
    }

    /** Tolerante a erro: JSON vazio ou inválido retorna mapa vazio. */
    fun decode(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        val map = mutableMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (!obj.isNull(key)) {
                map[key] = obj.optString(key)
            }
        }
        return map
    }
}
