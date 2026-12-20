package com.mzn.liquidlauncher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog

/**
 * Host de widgets do Android para a tela inicial do launcher.
 *
 * Encapsula o [AppWidgetHost] do framework: alocação de ids, vínculo
 * (bind) com o provider, listagem dos widgets instalados, criação das
 * views hospedadas e aviso de redimensionamento.
 *
 * Uso esperado pelo pai: criar uma instância, chamar [start] quando a
 * tela inicial estiver visível/ativa e [stop] ao sair dela, para o host
 * receber as atualizações (RemoteViews) dos providers.
 */
class WidgetHost(context: Context) : AppWidgetHost(context, HOST_ID) {

    // Contexto da aplicação, para não segurar referência à Activity.
    private val appContext: Context = context.applicationContext

    private val manager: AppWidgetManager = AppWidgetManager.getInstance(appContext)

    // Views já criadas, indexadas pelo id do widget, para o resize
    // conseguir chamar updateAppWidgetSize na view certa.
    private val views = mutableMapOf<Int, AppWidgetHostView>()

    /** Começa a escutar atualizações dos widgets hospedados. */
    fun start() = startListening()

    /** Para de escutar atualizações dos widgets hospedados. */
    fun stop() = stopListening()

    /** Aloca um novo id de widget. Guarde esse id (ex.: nas preferências). */
    fun allocate(): Int = allocateAppWidgetId()

    /** Apaga o id do widget, liberando o vínculo com o provider. */
    fun delete(id: Int) {
        views.remove(id)
        deleteAppWidgetId(id)
    }

    /**
     * Tenta vincular o id ao provider sem pedir permissão ao usuário.
     *
     * Retorna `true` se o vínculo foi feito (launcher com permissão
     * BIND_APPWIDGET ou vínculo já autorizado antes). Se retornar
     * `false`, o pai deve lançar [bindWidgetIntent] via ActivityResult
     * para o sistema mostrar a tela de permissão.
     */
    fun bind(id: Int, provider: ComponentName): Boolean =
        manager.bindAppWidgetIdIfAllowed(id, provider)

    /** Informações do provider vinculado ao id, ou `null` se não houver. */
    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    /** Todos os providers de widget instalados, ordenados pelo nome. */
    fun providers(): List<AppWidgetProviderInfo> =
        manager.installedProviders.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { widgetLabel(appContext, it) }
        )

    /**
     * Cria a view hospedada do widget, já vinculada ao id e ao provider.
     * Retorna `null` se o id não tiver provider (widget removido ou
     * aplicativo desinstalado).
     */
    fun createView(context: Context, id: Int): AppWidgetHostView? {
        val info = info(id) ?: return null
        val view = super.createView(context, id, info)
        views[id] = view
        return view
    }

    /**
     * Avisa o provider que o widget passou a ocupar [widthDp] x
     * [heightDp] dp, para ele redesenhar no tamanho certo. Sem efeito
     * se a view desse id ainda não foi criada por [createView].
     */
    fun resize(id: Int, widthDp: Int, heightDp: Int) {
        if (widthDp <= 0 || heightDp <= 0) return
        val view = views[id] ?: return
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
        }
        view.updateAppWidgetSize(options, widthDp, heightDp, widthDp, heightDp)
    }

    companion object {
        const val HOST_ID = 1024
    }
}

/**
 * Mostra o widget [widgetId] hospedado por [host] dentro do Compose.
 *
 * A [AppWidgetHostView] é criada uma única vez (via `remember`) e
 * reaproveitada nas recomposições. A cada mudança de tamanho do
 * espaço ocupado, o provider é avisado com [WidgetHost.resize].
 *
 * Se o widget não tiver mais provider (app desinstalado, id inválido),
 * mostra o texto "Widget indisponível" no lugar.
 */
@Composable
fun WidgetView(host: WidgetHost, widgetId: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current

    // Cria a view hospedada uma vez por host/id. O createView do host já
    // vincula id e provider; o setAppWidget explícito deixa o vínculo
    // garantido mesmo se a view vier de outro caminho no futuro.
    val hostView = remember(host, widgetId) {
        val info = host.info(widgetId) ?: return@remember null
        host.createView(context, widgetId)?.apply {
            setAppWidget(widgetId, info)
        }
    }

    if (hostView == null) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "Widget indisponível",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    // Último tamanho avisado ao provider, para não repetir o resize
    // com o mesmo tamanho a cada layout.
    var lastSize by remember(host, widgetId) { mutableStateOf<IntSize?>(null) }

    AndroidView(
        factory = { hostView },
        modifier = modifier.onSizeChanged { size ->
            if (size.width > 0 && size.height > 0 && size != lastSize) {
                lastSize = size
                with(density) {
                    host.resize(
                        id = widgetId,
                        widthDp = size.width.toDp().value.toInt(),
                        heightDp = size.height.toDp().value.toInt(),
                    )
                }
            }
        },
    )
}

/**
 * Diálogo de escolha de widget: lista rolável dos [providers] com nome
 * e pacote, e campo de busca filtrando pelo nome.
 *
 * [labelFor] resolve o nome exibido de cada provider (normalmente
 * [widgetLabel]). Ao tocar num item, chama [onPick]; o pai decide o
 * que fazer (alocar id, bind, fechar o diálogo etc.). O visual é
 * Material3 simples e herda o tema que o pai aplicar em volta.
 */
@Composable
fun WidgetPickerDialog(
    providers: List<AppWidgetProviderInfo>,
    labelFor: (AppWidgetProviderInfo) -> String,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }

    // Nomes resolvidos uma vez por lista, para a busca e a exibição
    // não recarregarem o label de cada provider a cada tecla digitada.
    val labels = remember(providers) { providers.associateWith(labelFor) }
    val filtered = remember(providers, labels, query) {
        val term = query.trim()
        if (term.isEmpty()) {
            providers
        } else {
            providers.filter { labels[it]?.contains(term, ignoreCase = true) == true }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Adicionar widget",
                    style = MaterialTheme.typography.titleMedium,
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar widget") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (filtered.isEmpty()) {
                    Text(
                        text = "Nenhum widget encontrado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    ) {
                        items(
                            items = filtered,
                            key = { it.provider.flattenToString() },
                        ) { info ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(info) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                            ) {
                                Text(
                                    text = labels[info].orEmpty(),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = info.provider.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("Cancelar")
                }
            }
        }
    }
}

/**
 * Nome de exibição do provider (ex.: "Relógio"), carregado do pacote
 * dono do widget. Se o label vier vazio ou falhar, usa o nome simples
 * da classe do provider como reserva.
 */
fun widgetLabel(context: Context, info: AppWidgetProviderInfo): String {
    val label = runCatching { info.loadLabel(context.packageManager) }.getOrNull()
    if (!label.isNullOrBlank()) return label
    return info.provider?.className?.substringAfterLast('.') ?: "Widget"
}

/**
 * Intent para pedir ao sistema a permissão de vincular o [widgetId] ao
 * [provider]. O pai lança via ActivityResult quando [WidgetHost.bind]
 * retornar `false`; resultado `RESULT_OK` significa vínculo autorizado.
 */
fun bindWidgetIntent(widgetId: Int, provider: ComponentName): Intent =
    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
    }

/**
 * Intent para abrir a tela de configuração do widget, para providers
 * que têm `configure` definido no [AppWidgetProviderInfo]. O pai lança
 * via ActivityResult depois do bind; `RESULT_OK` confirma a escolha e
 * `RESULT_CANCELED` indica que o widget deve ser descartado.
 */
fun configureWidgetIntent(widgetId: Int, configure: ComponentName): Intent =
    Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
        component = configure
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
    }
