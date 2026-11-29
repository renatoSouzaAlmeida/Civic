package br.com.civic.launcher

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.civic.launcher.obd.AnaliseAdaptador
import org.json.JSONArray
import org.json.JSONObject

/** Uma notificação do sistema da multimídia, já em texto. */
data class NotifSistema(
    val chave: String, val pacote: String, val app: String, val titulo: String, val texto: String,
    val canal: String?, val categoria: String?, val fixa: Boolean, val em: Long,
) {
    val assinatura get() = "$pacote|$titulo|$texto"
    fun json(): JSONObject = JSONObject().put("pacote", pacote).put("app", app).put("titulo", titulo).put("texto", texto)
        .put("canal", canal ?: JSONObject.NULL).put("categoria", categoria ?: JSONObject.NULL).put("fixa", fixa).put("em", em)
}

/**
 * Leitor das notificações da multimídia: esta central não mostra a gaveta de notificações, então a launcher lê pelo
 * acesso às notificações, lista na tela (Diagnóstico > Análise e Configurações) e manda para a nuvem as novas
 * (tabela civic_relatorios, tipo "notificacao_sistema"), para descobrir o que cada aviso diz.
 */
class NotificacoesSistema private constructor(private val ctx: Context) {
    val ativas = mutableStateListOf<NotifSistema>()
    /** Todas as que chegaram desde que o app abriu (mais nova primeiro, sem repetir o mesmo texto). */
    val historico = mutableStateListOf<NotifSistema>()
    var situacao by mutableStateOf<String?>(null)
    private val enviadas = HashSet<String>()

    val permitido: Boolean get() = MediaListenerService.instancia != null

    private fun ehMidia(n: Notification) = n.extras?.getString(Notification.EXTRA_TEMPLATE)?.contains("MediaStyle") == true

    private fun converter(sbn: StatusBarNotification): NotifSistema {
        val n = sbn.notification
        val e = n.extras
        fun t(k: String) = e?.getCharSequence(k)?.toString()?.trim().orEmpty()
        val linhas = e?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString(" / ").orEmpty()
        val texto = listOf(t(Notification.EXTRA_BIG_TEXT).ifEmpty { t(Notification.EXTRA_TEXT) }, linhas, t(Notification.EXTRA_SUB_TEXT), t(Notification.EXTRA_INFO_TEXT), n.tickerText?.toString().orEmpty())
            .filter { it.isNotEmpty() }.distinct().joinToString(" · ")
        val app = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        return NotifSistema(
            sbn.key, sbn.packageName, app, t(Notification.EXTRA_TITLE).ifEmpty { t(Notification.EXTRA_TITLE_BIG) }, texto,
            n.channelId, n.category, (n.flags and Notification.FLAG_ONGOING_EVENT) != 0 || !sbn.isClearable, sbn.postTime,
        )
    }

    /** Relê as notificações ativas (e, se pedido, manda o retrato de todas para a nuvem). */
    fun recarregar(enviarRetrato: Boolean = false) {
        val s = MediaListenerService.instancia ?: run { situacao = "Sem acesso às notificações: ative para o Civic Renatin."; return }
        val lista = runCatching { s.activeNotifications?.toList() }.getOrNull().orEmpty().filterNot { ehMidia(it.notification) }.map { converter(it) }
        ativas.clear(); ativas.addAll(lista.sortedByDescending { it.em })
        lista.forEach { guardar(it) }
        situacao = "${lista.size} notificação(ões) ativa(s)."
        if (enviarRetrato) enviar("notificacoes_ativas", lista, silencioso = true)
    }

    fun chegou(sbn: StatusBarNotification) {
        if (ehMidia(sbn.notification)) return
        val n = converter(sbn)
        val i = ativas.indexOfFirst { it.chave == n.chave }
        if (i >= 0) ativas[i] = n else ativas.add(0, n)
        guardar(n)
        if (n.pacote != ctx.packageName && n.assinatura !in enviadas) enviar("notificacao_sistema", listOf(n), silencioso = true)
    }

    /** As que interessam ao motorista: sem as fixas (serviços em execução) e sem as do próprio launcher. */
    val visiveis: List<NotifSistema> get() = ativas.filter { !it.fixa && it.pacote != ctx.packageName && (it.titulo.isNotEmpty() || it.texto.isNotEmpty()) }

    /** Apaga da multimídia todas as notificações que podem ser apagadas (as fixas ficam). */
    fun limparTodas() {
        runCatching { MediaListenerService.instancia?.cancelAllNotifications() }
        ativas.removeAll { !it.fixa }
    }

    /** Apaga uma notificação da multimídia (some também da barra do sistema). */
    fun dispensar(chave: String) {
        runCatching { MediaListenerService.instancia?.cancelNotification(chave) }
        ativas.removeAll { it.chave == chave }
    }

    fun removida(sbn: StatusBarNotification) { ativas.removeAll { it.chave == sbn.key } }

    /** Guarda no histórico; devolve true se o texto é novo. */
    private fun guardar(n: NotifSistema): Boolean {
        if (historico.any { it.assinatura == n.assinatura }) return false
        historico.add(0, n)
        while (historico.size > 50) historico.removeAt(historico.size - 1)
        return true
    }

    /** Manda para a nuvem. Sozinho, cada texto novo vai uma vez por sessão; o botão manda tudo o que está ativo. */
    fun enviar(tipo: String = "notificacoes_ativas", lista: List<NotifSistema> = ativas.toList(), silencioso: Boolean = false) {
        val novas = lista
        novas.forEach { enviadas.add(it.assinatura) }
        val dados = JSONObject().put("gerado_em", System.currentTimeMillis()).put("notificacoes", JSONArray().apply { novas.forEach { put(it.json()) } })
        if (!silencioso) situacao = "Enviando ${novas.size} notificação(ões)…"
        AnaliseAdaptador.obter(ctx).enviarRelatorio(tipo, dados) { ok ->
            if (!silencioso) situacao = if (ok) "Enviado para a nuvem." else "Não foi possível enviar agora (sem internet?)."
        }
    }

    companion object {
        @Volatile private var instancia: NotificacoesSistema? = null
        fun obter(ctx: Context): NotificacoesSistema = instancia ?: synchronized(this) {
            instancia ?: NotificacoesSistema(ctx.applicationContext).also { instancia = it }
        }
    }
}
