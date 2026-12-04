package br.com.civic.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fila de relatórios para a nuvem (civic_relatorios) que funciona sem internet: tudo é gravado no aparelho primeiro e sai quando
 * houver conexão (a garagem sem rede, por exemplo). Tenta na hora e de novo a cada 30 s (a telemetria chama enviarPendentes).
 * Relatórios do mesmo tipo "de estado" (análise, conferência dos sinais, conexão, notificações) substituem o anterior ainda não
 * enviado: só o mais novo interessa.
 */
object FilaRelatorios {
    private const val MAXIMO = 40
    private val substituiveis = setOf("analise_adaptador", "sinais_conferidos", "conexao_obd", "notificacoes_ativas", "camera")
    private val principal = android.os.Handler(android.os.Looper.getMainLooper())

    /** Quantos relatórios estão guardados esperando internet (para as telas mostrarem). */
    var pendentes by mutableStateOf(0)
        private set
    private var enviando = false
    /** Chamado quando um relatório desse tipo acaba de subir (ex.: a análise confere no banco). */
    var aoEnviar: ((String) -> Unit)? = null

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("fila_relatorios", Context.MODE_PRIVATE)
    // Fila em SQLite (BancoLocal), migrada sozinha do SharedPreferences; a gravação espera o disco (a central pode apagar logo depois).
    private fun ler(ctx: Context): JSONArray = BancoLocal.ler(ctx, "fila_relatorios", prefs(ctx), "itens")
    private fun gravar(ctx: Context, a: JSONArray) { BancoLocal.gravarAgora(ctx, "fila_relatorios", a); pendentes = a.length() }

    fun contar(ctx: Context) { pendentes = ler(ctx).length() }

    /** Guarda o relatório e tenta enviar já. [aoTerminar] recebe true se subiu agora, false se ficou guardado para depois. */
    fun enfileirar(ctx: Context, tipo: String, dados: JSONObject, aoTerminar: (Boolean) -> Unit = {}) {
        val app = ctx.applicationContext
        val id = System.currentTimeMillis().toString() + "-" + (Math.random() * 1000).toInt()
        val atual = ler(app)
        val nova = JSONArray()
        for (i in 0 until atual.length()) { val o = atual.getJSONObject(i); if (!(tipo in substituiveis && o.optString("tipo") == tipo)) nova.put(o) }
        nova.put(JSONObject().put("id", id).put("tipo", tipo).put("dados", dados).put("em", System.currentTimeMillis()))
        while (nova.length() > MAXIMO) nova.remove(0)
        gravar(app, nova)
        enviarPendentes(app) { aindaNaFila -> aoTerminar(!aindaNaFila(id)) }
    }

    /** Envia o que está guardado, um por vez, parando no primeiro que falhar. */
    fun enviarPendentes(ctx: Context, fim: (((String) -> Boolean) -> Unit)? = null) {
        val app = ctx.applicationContext
        if (enviando) { fim?.invoke { id -> ler(app).let { a -> (0 until a.length()).any { a.getJSONObject(it).optString("id") == id } } }; return }
        enviando = true
        fun proximo() {
            val a = ler(app)
            if (a.length() == 0) { enviando = false; pendentes = 0; fim?.invoke { false }; return }
            val o = a.getJSONObject(0)
            val corpo = JSONObject().put("dispositivo", Nuvem.obter(app).token).put("tipo", o.getString("tipo")).put("dados", o.getJSONObject("dados"))
            Nuvem.obter(app).enviarJson("/rest/v1/civic_relatorios", corpo.toString(), "return=minimal") { ok ->
                if (!ok) {
                    enviando = false
                    fim?.invoke { id -> ler(app).let { b -> (0 until b.length()).any { b.getJSONObject(it).optString("id") == id } } }
                    return@enviarJson
                }
                val depois = JSONArray()
                val b = ler(app)
                for (i in 0 until b.length()) if (b.getJSONObject(i).optString("id") != o.optString("id")) depois.put(b.getJSONObject(i))
                gravar(app, depois)
                aoEnviar?.invoke(o.getString("tipo"))
                principal.post { proximo() }
            }
        }
        proximo()
    }
}
