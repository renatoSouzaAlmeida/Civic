package br.com.civic.launcher

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/** Um lugar conhecido: nome no atalho e o endereço que o mapa recebe. */
data class Lugar(val nome: String, val endereco: String)

/**
 * Destino da viagem. O Waze não informa para onde o dono vai, então o launcher guarda o atalho escolhido (Casa, Trabalho ou um lugar
 * cadastrado) e o anexa à viagem em andamento. Os lugares cadastrados ficam só no aparelho.
 */
object Destino {
    val lugares = mutableStateListOf<Lugar>()
    private var carregado = false
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("destinos", Context.MODE_PRIVATE)

    fun carregar(ctx: Context) {
        if (carregado) return
        carregado = true
        runCatching {
            val a = JSONArray(prefs(ctx).getString("lugares", "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let { lugares.add(Lugar(it.getString("n"), it.getString("e"))) }
        }
    }

    private fun gravar(ctx: Context) {
        val a = JSONArray(); lugares.forEach { a.put(JSONObject().put("n", it.nome).put("e", it.endereco)) }
        prefs(ctx).edit().putString("lugares", a.toString()).apply()
    }

    fun adicionar(ctx: Context, nome: String, endereco: String) {
        val n = nome.trim(); val e = endereco.trim()
        if (n.isEmpty() || e.isEmpty()) return
        lugares.removeAll { it.nome.equals(n, true) }; lugares.add(Lugar(n, e)); gravar(ctx)
    }

    fun remover(ctx: Context, l: Lugar) { lugares.remove(l); gravar(ctx) }

    /** O dono escolheu este destino agora (vale para a viagem que está começando ou em andamento). */
    fun escolher(ctx: Context, nome: String) {
        prefs(ctx).edit().putString("escolhido", nome).putLong("escolhido_em", System.currentTimeMillis()).apply()
    }

    /** Destino da viagem [inicio, fim]: o escolhido de 30 min antes da partida até o fim. Consome a escolha. */
    fun paraViagem(ctx: Context, inicio: Long, fim: Long): String? {
        val p = prefs(ctx)
        val em = p.getLong("escolhido_em", 0L)
        val nome = p.getString("escolhido", null) ?: return null
        if (em < inicio - 30 * 60_000L || em > fim) return null
        p.edit().remove("escolhido").remove("escolhido_em").apply()
        return nome
    }
}
