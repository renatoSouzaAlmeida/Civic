package br.com.civic.launcher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.*

/**
 * Nome do lugar (escola, mercado, posto...) pelas coordenadas, no OpenStreetMap (Overpass). Prefere o lugar que contém o ponto e,
 * senão, o mais perto num raio de 60 m. Mesma regra da nuvem (civic-notificar), para o app e o Telegram mostrarem o mesmo nome.
 * Faz rede: chame fora da thread principal. Devolve null sem internet ou sem lugar com nome por perto.
 */
object NomeLugar {
    private val CHAVES = "^(amenity|shop|leisure|office|tourism|healthcare|craft)$"
    private val RUINS = setOf("parking", "parking_space", "bicycle_parking", "bench", "waste_basket", "toilets")

    private fun metros(a: Double, b: Double, c: Double, d: Double): Double {
        val r = 6371000.0; val p = PI / 180
        val h = sin((c - a) * p / 2).pow(2) + cos(a * p) * cos(c * p) * sin((d - b) * p / 2).pow(2)
        return 2 * r * asin(sqrt(h))
    }

    fun buscar(lat: Double, lon: Double): String? {
        val q = "[out:json][timeout:6];is_in($lat,$lon)->.a;(wr(pivot.a)[\"name\"][~\"$CHAVES\"~\".\"];nwr(around:60,$lat,$lon)[\"name\"][~\"$CHAVES\"~\".\"];);out tags center 40;"
        for (host in listOf("https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter")) {
            val resp = runCatching {
                val c = URL(host).openConnection() as HttpURLConnection
                c.requestMethod = "POST"; c.connectTimeout = 4000; c.readTimeout = 5000; c.doOutput = true
                c.setRequestProperty("User-Agent", "CivicRenatin/1.2 (launcher)")
                c.outputStream.use { it.write(("data=" + URLEncoder.encode(q, "UTF-8")).toByteArray()) }
                if (c.responseCode != 200) null else c.inputStream.bufferedReader().readText()
            }.getOrNull() ?: continue
            val els = runCatching { JSONObject(resp).getJSONArray("elements") }.getOrNull() ?: continue
            var melhor: String? = null; var nota = Double.MAX_VALUE
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i); val tags = e.optJSONObject("tags") ?: continue
                val nome = tags.optString("name"); if (nome.isEmpty()) continue
                val centro = e.optJSONObject("center")
                val d = when {
                    centro != null -> metros(lat, lon, centro.getDouble("lat"), centro.getDouble("lon"))
                    e.has("lat") -> metros(lat, lon, e.getDouble("lat"), e.getDouble("lon"))
                    else -> 999.0
                }
                val contem = e.optString("type") != "node" && d > 60
                val n = (if (contem) 20.0 else d) + (if (tags.optString("amenity") in RUINS) 1000 else 0)
                if (n < nota) { nota = n; melhor = nome }
            }
            return melhor?.take(120)
        }
        return null
    }
}
