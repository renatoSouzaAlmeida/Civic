package br.com.civic.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Um lugar conhecido: nome no atalho e o endereço que o mapa recebe. */
data class Lugar(val nome: String, val endereco: String, val lat: Double? = null, val lon: Double? = null)

/**
 * Destino da viagem. O Waze não informa para onde o dono vai, então o launcher guarda o atalho escolhido (Casa, Trabalho ou um lugar
 * cadastrado) e o anexa à viagem em andamento. Os lugares cadastrados ficam só no aparelho.
 */
/** Destino escolhido para a viagem: [origem] é atalho, perguntado, buscado ou reconhecido; [lat]/[lon] só vêm da busca. */
data class Escolha(val nome: String, val origem: String, val lat: Double? = null, val lon: Double? = null)

object Destino {
    val lugares = mutableStateListOf<Lugar>()
    private var carregado = false
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("destinos", Context.MODE_PRIVATE)

    fun carregar(ctx: Context) {
        if (carregado) return
        carregado = true
        runCatching {
            val a = JSONArray(prefs(ctx).getString("lugares", "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let { lugares.add(Lugar(it.getString("n"), it.getString("e"), if (it.has("la")) it.getDouble("la") else null, if (it.has("lo")) it.getDouble("lo") else null)) }
        }
    }

    private fun gravar(ctx: Context) {
        val a = JSONArray(); lugares.forEach { a.put(JSONObject().put("n", it.nome).put("e", it.endereco).apply { it.lat?.let { v -> put("la", v) }; it.lon?.let { v -> put("lo", v) } }) }
        prefs(ctx).edit().putString("lugares", a.toString()).apply()
    }

    fun adicionar(ctx: Context, nome: String, endereco: String) {
        val n = nome.trim(); val e = endereco.trim()
        if (n.isEmpty() || e.isEmpty()) return
        lugares.removeAll { it.nome.equals(n, true) }; lugares.add(Lugar(n, e)); gravar(ctx)
    }

    fun remover(ctx: Context, l: Lugar) { lugares.remove(l); gravar(ctx) }

    /** Pergunta ao sair: aparece no launcher quando o carro começa a andar sem destino escolhido. */
    var pergunta by androidx.compose.runtime.mutableStateOf(false)
    /** O dono está digitando o destino: a pergunta não some sozinha. */
    @Volatile var digitando = false

    /** O dono escolheu este destino agora (vale para a viagem que está começando ou em andamento). [origem]: "atalho" ou "perguntado". */
    fun escolher(ctx: Context, nome: String, origem: String = "atalho", lat: Double? = null, lon: Double? = null) {
        prefs(ctx).edit().putString("escolhido", nome).putString("escolhido_origem", origem).putLong("escolhido_em", System.currentTimeMillis())
            .putString("escolhido_lat", lat?.toString()).putString("escolhido_lon", lon?.toString()).apply()
    }

    /** Já há destino para a viagem que começou em [inicio], ou já perguntamos nela? */
    fun devePerguntar(ctx: Context, inicio: Long): Boolean {
        val p = prefs(ctx)
        if (p.getLong("perguntada_ini", 0L) == inicio) return false
        return p.getLong("escolhido_em", 0L) < inicio - 30 * 60_000L
    }

    fun marcarPerguntada(ctx: Context, inicio: Long) { prefs(ctx).edit().putLong("perguntada_ini", inicio).apply() }

    /** Destino da viagem [inicio, fim] e como foi obtido: o escolhido de 30 min antes da partida até o fim. Consome a escolha. */
    fun paraViagem(ctx: Context, inicio: Long, fim: Long): Escolha? {
        val p = prefs(ctx)
        val em = p.getLong("escolhido_em", 0L)
        val nome = p.getString("escolhido", null) ?: return null
        val origem = p.getString("escolhido_origem", "atalho") ?: "atalho"
        if (em < inicio - 30 * 60_000L || em > fim) return null
        val lat = p.getString("escolhido_lat", null)?.toDoubleOrNull(); val lon = p.getString("escolhido_lon", null)?.toDoubleOrNull()
        p.edit().remove("escolhido").remove("escolhido_em").remove("escolhido_origem").remove("escolhido_lat").remove("escolhido_lon").apply()
        return Escolha(nome, origem, lat, lon)
    }

    private fun metros(a: Double, b: Double, c: Double, d: Double) = FloatArray(1).also { android.location.Location.distanceBetween(a, b, c, d, it) }[0]

    /** Chegou em algum lugar conhecido? Áreas da Casa Tech (Casa, Trabalho…) e lugares cadastrados que já têm posição aprendida. */
    fun reconhecer(ctx: Context, lat: Double, lon: Double): String? {
        carregar(ctx)
        Geofence.obter(ctx).areas.filter { it.ativa }.minByOrNull { metros(it.lat, it.lon, lat, lon) }
            ?.takeIf { metros(it.lat, it.lon, lat, lon) <= maxOf(it.raioM, 150) }?.let { return it.nome }
        return lugares.filter { it.lat != null && it.lon != null }.minByOrNull { metros(it.lat!!, it.lon!!, lat, lon) }
            ?.takeIf { metros(it.lat!!, it.lon!!, lat, lon) <= 150 }?.nome
    }

    /** O lugar escolhido ainda não tem posição: a primeira chegada nele ensina onde fica. */
    fun aprender(ctx: Context, nome: String, lat: Double, lon: Double) {
        carregar(ctx)
        val i = lugares.indexOfFirst { it.nome.equals(nome, true) && it.lat == null }
        if (i >= 0) { lugares[i] = lugares[i].copy(lat = lat, lon = lon); gravar(ctx) }
    }
}
