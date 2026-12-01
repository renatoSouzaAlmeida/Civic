package br.com.civic.launcher

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.civic.launcher.obd.AnaliseAdaptador
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URL
import kotlin.concurrent.thread

/**
 * Câmera do carro (AZDOME M550 Pro, chip Novatek). Primeira etapa da integração: sondagem. A multimídia conecta no
 * Wi-Fi da câmera só durante o teste (pedido ao Android para esta tarefa; a internet continua pelos dados móveis),
 * descobre o endereço dela e testa o que ela responde: a API HTTP das câmeras Novatek (/?custom=1&cmd=...), a porta do
 * vídeo ao vivo (RTSP 554) e outras portas. O resultado vai para a nuvem (civic_relatorios, tipo "camera") para
 * decidir o que dá para integrar (ver ao vivo, listar e baixar vídeos, foto, gravação de emergência).
 */
object CameraCarro {
    var ocupado by mutableStateOf(false)
        private set
    var situacao by mutableStateOf<String?>(null)
        private set
    val linhas = mutableStateListOf<String>()
    private val principal = Handler(Looper.getMainLooper())

    fun ssid(ctx: Context): String = ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).getString("ssid", "M550Pro_065f38_5G")!!
    fun senha(ctx: Context): String = ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).getString("senha", "12345678")!!
    fun salvar(ctx: Context, ssid: String, senha: String) =
        ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).edit().putString("ssid", ssid.trim()).putString("senha", senha).apply()

    private fun linha(t: String) { principal.post { linhas += t } }

    fun sondar(context: Context) {
        val ctx = context.applicationContext
        if (ocupado) return
        if (Build.VERSION.SDK_INT < 29) { situacao = "Esta multimídia é anterior ao Android 10: a conexão automática com a câmera não está disponível."; return }
        ocupado = true; linhas.clear()
        situacao = "Conectando no Wi-Fi da câmera (${ssid(ctx)})… se o Android perguntar, toque em Conectar."
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val spec = WifiNetworkSpecifier.Builder().setSsid(ssid(ctx)).apply { if (senha(ctx).isNotEmpty()) setWpa2Passphrase(senha(ctx)) }.build()
        val pedido = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec).build()
        val resultado = JSONObject().put("ssid", ssid(ctx)).put("em", System.currentTimeMillis())
        val cb = object : ConnectivityManager.NetworkCallback() {
            @Volatile var usada = false
            override fun onAvailable(rede: Network) {
                if (usada) return
                usada = true
                principal.post { situacao = "Conectado na câmera. Testando o que ela responde (até 1 min)…" }
                thread(name = "camera") {
                    runCatching { testar(cm, rede, resultado) }.onFailure { resultado.put("erro", it.toString()) }
                    principal.post {
                        runCatching { cm.unregisterNetworkCallback(this) } // solta o Wi-Fi da câmera e volta à internet
                        terminar(ctx, resultado)
                    }
                }
            }
            override fun onUnavailable() {
                principal.post {
                    resultado.put("erro", "nao_conectou")
                    situacao = "Não conectou no Wi-Fi da câmera. Confira se ela está ligada, o nome da rede e a senha."
                    ocupado = false
                    AnaliseAdaptador.obter(ctx).enviarRelatorio("camera", resultado)
                }
            }
        }
        runCatching { cm.requestNetwork(pedido, cb, 60_000) }.onFailure { ocupado = false; situacao = "O Android recusou a conexão: ${it.message}" }
    }

    private fun terminar(ctx: Context, r: JSONObject) {
        situacao = "Sondagem concluída. Enviando o resultado para a nuvem…"
        // Dá 3 s para a internet voltar pelos dados móveis antes de enviar.
        principal.postDelayed({
            AnaliseAdaptador.obter(ctx).enviarRelatorio("camera", r.put("linhas", JSONArray(linhas.toList()))) { ok ->
                ocupado = false
                situacao = if (ok) "Resultado da câmera salvo na nuvem." else "Resultado guardado; sem internet para enviar agora."
            }
        }, 3_000)
    }

    private fun testar(cm: ConnectivityManager, rede: Network, r: JSONObject) {
        val lp = cm.getLinkProperties(rede)
        val meuIp = lp?.linkAddresses?.firstOrNull { it.address is java.net.Inet4Address }?.address?.hostAddress
        val gateway = lp?.routes?.firstOrNull { it.isDefaultRoute && it.gateway is java.net.Inet4Address }?.gateway?.hostAddress
        r.put("ip_multimidia", meuIp ?: JSONObject.NULL).put("gateway", gateway ?: JSONObject.NULL)
        linha("Rede da câmera: multimídia $meuIp, câmera (gateway) ${gateway ?: "?"}")
        val alvos = listOfNotNull(gateway, "192.168.1.254", "192.168.169.1", "192.168.0.1", "192.168.42.1").distinct()
        val portas = JSONObject()
        var ip: String? = null
        for (a in alvos) {
            val abertas = listOf(80, 554, 8192, 3333, 8080, 7777, 6666, 9000).filter { porta ->
                runCatching { rede.socketFactory.createSocket().use { s -> s.connect(InetSocketAddress(a, porta), 1_200); true } }.getOrDefault(false)
            }
            portas.put(a, JSONArray(abertas))
            linha("$a: portas abertas ${abertas.ifEmpty { listOf("nenhuma") }.joinToString()}")
            if (abertas.isNotEmpty() && ip == null) ip = a
        }
        r.put("portas", portas)
        val cam = ip ?: run { linha("Nenhum endereço respondeu: a câmera pode bloquear conexões de fora do app dela."); return }
        r.put("ip_camera", cam)
        // API HTTP das câmeras Novatek: comando 3016 = está viva; 3012 = versão; 3014 = estado; 3017 = espaço; 3015 = lista de arquivos.
        val http = JSONObject()
        for ((cmd, nome) in listOf("3016" to "vivo", "3012" to "versao", "3014" to "estado", "3017" to "espaco", "3019" to "bateria", "3015" to "arquivos", "2016" to "tempo_gravacao")) {
            val (cod, txt) = get(rede, "http://$cam/?custom=1&cmd=$cmd", 6_000)
            http.put(cmd, JSONObject().put("nome", nome).put("codigo", cod).put("resposta", txt))
            linha("cmd $cmd ($nome): HTTP $cod ${txt.take(120).replace('\n', ' ')}")
        }
        for (caminho in listOf("/", "/DCIM/", "/CARDV/", "/NOVATEK/")) {
            val (cod, txt) = get(rede, "http://$cam$caminho", 3_000)
            http.put(caminho, JSONObject().put("codigo", cod).put("resposta", txt))
            linha("GET $caminho: HTTP $cod ${txt.take(80).replace('\n', ' ')}")
        }
        r.put("http", http)
        // Vídeo ao vivo (RTSP): pergunta os caminhos conhecidos das Novatek.
        val rtsp = JSONObject()
        for (caminho in listOf("liveRTSP/av4", "liveRTSP/av5", "xxx.mov", "live", "")) {
            val resp = rtspDescribe(rede, cam, caminho)
            rtsp.put(caminho.ifEmpty { "/" }, resp)
            linha("RTSP /$caminho: ${resp.lineSequence().firstOrNull() ?: "sem resposta"}")
        }
        r.put("rtsp", rtsp)
    }

    private fun get(rede: Network, url: String, limite: Int): Pair<Int, String> = runCatching {
        val c = rede.openConnection(URL(url)) as HttpURLConnection
        c.connectTimeout = 3_000; c.readTimeout = 4_000
        val cod = c.responseCode
        val txt = (if (cod in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText().take(limite) }.orEmpty()
        c.disconnect()
        cod to txt
    }.getOrElse { -1 to (it.message ?: it.javaClass.simpleName) }

    private fun rtspDescribe(rede: Network, ip: String, caminho: String): String = runCatching {
        rede.socketFactory.createSocket().use { s ->
            s.connect(InetSocketAddress(ip, 554), 2_000); s.soTimeout = 3_000
            s.getOutputStream().write("DESCRIBE rtsp://$ip:554/$caminho RTSP/1.0\r\nCSeq: 1\r\nAccept: application/sdp\r\n\r\n".toByteArray())
            val buf = ByteArray(2048); val n = s.getInputStream().read(buf)
            if (n > 0) String(buf, 0, n) else "sem resposta"
        }
    }.getOrElse { "erro: ${it.message}" }
}
