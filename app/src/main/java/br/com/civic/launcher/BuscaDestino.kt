package br.com.civic.launcher

import android.content.Context
import android.location.Geocoder
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Um lugar encontrado na busca: [nome] curto e [detalhe] com o endereço. */
data class Achado(val nome: String, val detalhe: String, val lat: Double, val lon: Double) {
    /** Texto gravado na viagem: nome e um pedaço do endereço. */
    val rotulo: String get() = if (detalhe.isEmpty()) nome else "$nome · $detalhe"
}

/**
 * Busca de destino pelo nome do lugar ("Hospital Santa Lúcia") ou pelo endereço. Usa o OpenStreetMap (Nominatim) com preferência
 * pelos resultados perto de onde o carro está e, se a rede falhar, o geocodificador do Android. Faz rede: chame fora da thread principal.
 */
object BuscaDestino {
    fun buscar(ctx: Context, texto: String): List<Achado> {
        val t = texto.trim()
        if (t.length < 3) return emptyList()
        val p = runCatching { LocalEstacionamento.obter(ctx).posicaoRecente() }.getOrNull()
        val vies = p?.let { "&viewbox=${it.longitude - 0.6},${it.latitude + 0.6},${it.longitude + 0.6},${it.latitude - 0.6}" } ?: ""
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&countrycodes=br&accept-language=pt-BR&q=" + URLEncoder.encode(t, "UTF-8") + vies
        val viaRede = runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 6000; c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "CivicRenatin/1.2 (launcher)")
            if (c.responseCode != 200) return@runCatching emptyList<Achado>()
            val a = JSONArray(c.inputStream.bufferedReader().readText())
            (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
                val partes = o.optString("display_name").split(", ")
                val nome = o.optString("name").ifEmpty { partes.firstOrNull().orEmpty() }
                val resto = partes.drop(1).filter { it != nome }.take(3).joinToString(", ")
                Achado(nome, resto, o.getString("lat").toDouble(), o.getString("lon").toDouble())
            }
        }.getOrNull()
        if (!viaRede.isNullOrEmpty()) return viaRede
        return runCatching {
            if (!Geocoder.isPresent()) return emptyList()
            @Suppress("DEPRECATION")
            Geocoder(ctx, Locale("pt", "BR")).getFromLocationName(t, 5)?.map { a ->
                Achado(a.featureName ?: t, a.getAddressLine(0).orEmpty(), a.latitude, a.longitude)
            }.orEmpty()
        }.getOrDefault(emptyList())
    }
}
