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

    /** A rede Wi-Fi da câmera aparece na lista de redes agora? Se não, nem adianta pedir a conexão (o Android abriria a janela à toa). */
    @Suppress("DEPRECATION")
    fun wifiVisivel(ctx: Context): Boolean = runCatching {
        val wm = ctx.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
        wm.scanResults.orEmpty().any { it.SSID == ssid(ctx) }
    }.getOrDefault(false)

    /** Pede uma nova busca de redes (o resultado chega em alguns segundos). */
    @Suppress("DEPRECATION")
    fun buscarRedes(ctx: Context) { runCatching { ctx.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java).startScan() } }

    /**
     * Depois que o dono cancela o pedido do Android, o app não pede mais sozinho (gravação por evento): só volta a pedir
     * quando ele aciona a câmera (ao vivo, teste ou gravar um trecho).
     */
    fun automaticoPausado(ctx: Context): Boolean = ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).getBoolean("auto_pausado", false)
    fun pausarAutomatico(ctx: Context, pausado: Boolean) { ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).edit().putBoolean("auto_pausado", pausado).apply() }

    // ---------- conexão automática (sugestão de rede) ----------

    var situacaoSugestao by mutableStateOf<String?>(null)
        private set
    fun sugestaoAtiva(ctx: Context): Boolean = ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).getBoolean("sugestao", false)

    /**
     * Pede ao Android que conecte sozinho no Wi-Fi da câmera sempre que ela estiver no ar. O dono aprova UMA vez (notificação
     * "permitir sugestões de rede") e depois não há mais janela de Cancelar/Conectar. Pode derrubar o Wi-Fi atual da multimídia.
     */
    fun ativarSugestao(context: Context) {
        val ctx = context.applicationContext
        if (Build.VERSION.SDK_INT < 29) { situacaoSugestao = "Precisa do Android 10 ou mais novo."; return }
        val wm = ctx.getSystemService(android.net.wifi.WifiManager::class.java)
        val sug = android.net.wifi.WifiNetworkSuggestion.Builder().setSsid(ssid(ctx)).apply { if (senha(ctx).isNotEmpty()) setWpa2Passphrase(senha(ctx)) }.build()
        runCatching { wm.removeNetworkSuggestions(listOf(sug)) }
        val r = runCatching { wm.addNetworkSuggestions(listOf(sug)) }.getOrElse { situacaoSugestao = "O Android recusou: ${it.message}"; return }
        situacaoSugestao = when (r) {
            android.net.wifi.WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS -> {
                ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).edit().putBoolean("sugestao", true).apply()
                pausarAutomatico(ctx, false)
                "Pronto. Se o Android mostrar uma notificação para permitir sugestões de rede, toque em Permitir (só uma vez). Depois, com o Wi-Fi da câmera ligado, ele conecta sozinho."
            }
            android.net.wifi.WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED -> "O Android bloqueou: permita sugestões de rede para este app em Configurações > Apps > Civic Renatin (ou Configurações > Wi-Fi > Preferências)."
            else -> "O Android respondeu código $r."
        }
    }

    fun desativarSugestao(context: Context) {
        val ctx = context.applicationContext
        if (Build.VERSION.SDK_INT < 29) return
        val wm = ctx.getSystemService(android.net.wifi.WifiManager::class.java)
        runCatching { wm.removeNetworkSuggestions(emptyList()) } // lista vazia = remove todas as sugestões do app
        ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).edit().putBoolean("sugestao", false).apply()
        situacaoSugestao = "Conexão automática desligada."
    }

    /** A multimídia já está conectada no Wi-Fi da câmera? Devolve a rede. */
    @Suppress("DEPRECATION")
    private fun redeConectada(ctx: Context): Network? {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val wm = ctx.getSystemService(android.net.wifi.WifiManager::class.java)
        val atual = runCatching { wm.connectionInfo?.ssid?.trim('"') }.getOrNull()
        return if (atual == ssid(ctx)) cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true } else null
    }

    private fun linha(t: String) { principal.post { linhas += t } }

    /** Endereço da câmera descoberto na sondagem (192.168.1.1 na M550 Pro). */
    @Volatile private var ipSalvo: String? = null
    fun ip(ctx: Context): String = ipSalvo ?: ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).getString("ip", "192.168.1.1")!!

    // ---------- ao vivo ----------

    /** Rede Wi-Fi da câmera enquanto o "ao vivo" está aberto (null = conectando ou desconectado). */
    var redeAoVivo by mutableStateOf<Network?>(null)
        private set
    var situacaoAoVivo by mutableStateOf<String?>(null)
        private set
    private var cbAoVivo: ConnectivityManager.NetworkCallback? = null

    /** Tempos da abertura do vídeo (ms desde o toque): Wi-Fi conectado, player pronto e primeiro quadro. Vão para a nuvem. */
    private var tToque = 0L
    private val marcas = JSONObject()
    fun marcar(nome: String) {
        if (tToque == 0L || marcas.has(nome)) return
        marcas.put(nome, System.currentTimeMillis() - tToque)
    }
    /** Envia os tempos da abertura (uma vez por abertura) para a nuvem. */
    fun enviarTempos(ctx: Context, canal: String) {
        if (tToque == 0L || !marcas.has("primeiro_quadro_ms")) return
        marcas.put("canal", canal).put("em", System.currentTimeMillis()).put("ssid", ssid(ctx))
        val m = JSONObject(marcas.toString()); tToque = 0L
        AnaliseAdaptador.obter(ctx.applicationContext).enviarRelatorio("camera_ao_vivo", m)
    }

    /** Conecta no Wi-Fi da câmera e mantém enquanto o vídeo ao vivo estiver aberto (a internet segue pelos dados móveis). */
    fun conectarAoVivo(context: Context) {
        val ctx = context.applicationContext
        if (cbAoVivo != null || redeAoVivo != null) return
        tToque = System.currentTimeMillis(); marcas.keys().asSequence().toList().forEach { marcas.remove(it) }
        ipSalvo?.let { ctx.getSharedPreferences("camera", Context.MODE_PRIVATE).edit().putString("ip", it).apply() }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val wm = ctx.getSystemService(android.net.wifi.WifiManager::class.java)
        val atual = runCatching { @Suppress("DEPRECATION") wm.connectionInfo?.ssid?.trim('"') }.getOrNull()
        cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
            ?.takeIf { atual == ssid(ctx) }?.let { marcas.put("modo", "wifi_ja_conectado"); marcar("wifi_conectado_ms"); redeAoVivo = it; situacaoAoVivo = null; return }
        if (Build.VERSION.SDK_INT < 29) { situacaoAoVivo = "Ligue o Wi-Fi da câmera nas Configurações do Android."; return }
        pausarAutomatico(ctx, false) // o dono acionou a câmera: pode pedir a permissão de novo
        if (wifiVisivel(ctx) && !sugestaoAtiva(ctx)) { pedirAoVivo(ctx); return }
        // A câmera não inicia com o Wi-Fi ligado: sem a rede dela no ar, o pedido do Android só atrapalharia a tela.
        // Com a conexão automática ligada, dá tempo ao Android de conectar sozinho antes de pedir.
        situacaoAoVivo = if (sugestaoAtiva(ctx)) "Aguardando a conexão automática com o Wi-Fi da câmera…" else "Procurando o Wi-Fi da câmera…"
        buscarRedes(ctx)
        cbAoVivo = object : ConnectivityManager.NetworkCallback() {} // marca "em andamento" para não repetir o toque
        principal.postDelayed({
            if (cbAoVivo == null) return@postDelayed // o vídeo foi fechado nesse meio-tempo
            cbAoVivo = null
            val ja = redeConectada(ctx)
            if (ja != null) { marcas.put("modo", "sugestao_conectada"); marcar("wifi_conectado_ms"); redeAoVivo = ja; situacaoAoVivo = null }
            else if (wifiVisivel(ctx)) pedirAoVivo(ctx)
            else situacaoAoVivo = "Wi-Fi da câmera não encontrado. Ligue o Wi-Fi da câmera (botão da câmera) e abra o vídeo de novo."
        }, if (sugestaoAtiva(ctx)) 8_000L else 4_000L)
    }

    private fun pedirAoVivo(ctx: Context) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        situacaoAoVivo = "Conectando no Wi-Fi da câmera (costuma levar de 5 a 20 s)…"
        val spec = WifiNetworkSpecifier.Builder().setSsid(ssid(ctx)).apply { if (senha(ctx).isNotEmpty()) setWpa2Passphrase(senha(ctx)) }.build()
        val pedido = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec).build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(rede: Network) { principal.post { marcar("wifi_conectado_ms"); redeAoVivo = rede; situacaoAoVivo = null } }
            override fun onLost(rede: Network) { principal.post { if (redeAoVivo == rede) { redeAoVivo = null; situacaoAoVivo = "A conexão com a câmera caiu." } } }
            override fun onUnavailable() { principal.post { cbAoVivo = null; situacaoAoVivo = "Não conectou na câmera (ligada? Wi-Fi da câmera ativo? app da AZDOME fechado no celular?)." } }
        }
        cbAoVivo = cb
        runCatching { cm.requestNetwork(pedido, cb, 60_000) }.onFailure { cbAoVivo = null; situacaoAoVivo = "O Android recusou: ${it.message}" }
    }

    /** Solta o Wi-Fi da câmera (fecha o ao vivo). */
    fun desconectarAoVivo(context: Context) {
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        cbAoVivo?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        cbAoVivo = null; redeAoVivo = null
    }

    fun sondar(context: Context) {
        val ctx = context.applicationContext
        if (ocupado) return
        if (Build.VERSION.SDK_INT < 29) { situacao = "Esta multimídia é anterior ao Android 10: a conexão automática com a câmera não está disponível."; return }
        ocupado = true; linhas.clear()
        pausarAutomatico(ctx, false)
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val resultado0 = JSONObject().put("ssid", ssid(ctx)).put("em", System.currentTimeMillis()).put("sdk", Build.VERSION.SDK_INT)
        // 1) Já está no Wi-Fi da câmera (ligado à mão em Configurações > Wi-Fi)? Usa essa conexão direto.
        val wm = ctx.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
        val atual = runCatching { @Suppress("DEPRECATION") wm.connectionInfo?.ssid?.trim('"') }.getOrNull()
        val redeWifi = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
        if (redeWifi != null && atual == ssid(ctx)) {
            resultado0.put("modo", "wifi_ja_conectado")
            situacao = "A multimídia já está no Wi-Fi da câmera. Testando o que ela responde…"
            thread(name = "camera") {
                runCatching { testar(cm, redeWifi, resultado0) }.onFailure { resultado0.put("erro", it.toString()) }
                principal.post { terminar(ctx, resultado0) }
            }
            return
        }
        // 2) Redes que a multimídia enxerga agora: a câmera aparece? Em qual faixa (2,4 ou 5 GHz)?
        val visiveis = runCatching { wm.scanResults.orEmpty() }.getOrDefault(emptyList())
        val daCamera = visiveis.filter { it.SSID.orEmpty().startsWith("M550Pro") || it.SSID == ssid(ctx) }
        resultado0.put("ve_5ghz", runCatching { wm.is5GHzBandSupported }.getOrNull() ?: JSONObject.NULL)
            .put("redes_camera", JSONArray().apply { daCamera.forEach { put(JSONObject().put("ssid", it.SSID).put("mhz", it.frequency).put("sinal", it.level)) } })
            .put("redes_visiveis", visiveis.size)
        linha("Multimídia: Android SDK ${Build.VERSION.SDK_INT} · Wi-Fi 5 GHz: ${runCatching { if (wm.is5GHzBandSupported) "sim" else "NÃO" }.getOrDefault("?")} · ${visiveis.size} redes visíveis")
        if (daCamera.isEmpty()) linha("A rede da câmera NÃO aparece na lista de redes da multimídia.")
        daCamera.forEach { linha("Câmera vista: ${it.SSID} · ${if (it.frequency > 4000) "5 GHz" else "2,4 GHz"} (${it.frequency} MHz) · sinal ${it.level} dBm") }
        situacao = "Conectando no Wi-Fi da câmera (${ssid(ctx)})… se o Android perguntar, toque em Conectar."
        val inicio = System.currentTimeMillis()
        val spec = WifiNetworkSpecifier.Builder().setSsid(ssid(ctx)).apply { if (senha(ctx).isNotEmpty()) setWpa2Passphrase(senha(ctx)) }.build()
        val pedido = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec).build()
        val resultado = resultado0.put("modo", "pedido_ao_android")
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
                    val ms = System.currentTimeMillis() - inicio
                    resultado.put("erro", "nao_conectou").put("falhou_em_ms", ms).put("linhas", JSONArray(linhas.toList()))
                    val cincoSemSuporte = runCatching { !wm.is5GHzBandSupported }.getOrDefault(false) || daCamera.isEmpty()
                    situacao = when {
                        daCamera.isEmpty() && ssid(ctx).endsWith("_5G") -> "Não conectou: a multimídia não enxerga a rede 5G da câmera (provavelmente o Wi-Fi dela é só 2,4 GHz). No menu da câmera, troque o Wi-Fi para 2,4G, corrija o nome da rede aqui (sem o _5G) e teste de novo."
                        cincoSemSuporte -> "Não conectou: a multimídia não enxerga a rede da câmera. Confira se o Wi-Fi da câmera está ligado e em 2,4G."
                        ms < 3_000 -> "Não conectou: o Android recusou na hora (esta central pode não aceitar a conexão automática). Ligue à mão: Configurações do Android > Wi-Fi > ${ssid(ctx)} (senha ${senha(ctx)}) e toque em Testar de novo."
                        else -> "Não conectou no Wi-Fi da câmera. Confira a senha, ou ligue à mão em Configurações do Android > Wi-Fi e teste de novo."
                    }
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
            val abertas = listOf(21, 22, 23, 80, 81, 443, 554, 8000, 8080, 8081, 8192, 8554, 8888, 8899, 3333, 5000, 5001, 6666, 7070, 7777, 9000, 9527, 6200, 49152).filter { porta ->
                runCatching { rede.socketFactory.createSocket().use { s -> s.connect(InetSocketAddress(a, porta), 600); true } }.getOrDefault(false)
            }
            portas.put(a, JSONArray(abertas))
            linha("$a: portas abertas ${abertas.ifEmpty { listOf("nenhuma") }.joinToString()}")
            if (abertas.isNotEmpty() && ip == null) ip = a
        }
        r.put("portas", portas)
        val cam = ip ?: run { linha("Nenhum endereço respondeu: a câmera pode bloquear conexões de fora do app dela."); return }
        r.put("ip_camera", cam)
        ipSalvo = cam
        // API HTTP das câmeras Novatek: comando 3016 = está viva; 3012 = versão; 3014 = estado; 3017 = espaço; 3015 = lista de arquivos.
        val http = JSONObject()
        for ((cmd, nome) in listOf("3016" to "vivo", "3012" to "versao", "3014" to "estado", "3017" to "espaco", "3019" to "bateria", "3015" to "arquivos", "2016" to "tempo_gravacao")) {
            val (cod, txt) = get(rede, "http://$cam/?custom=1&cmd=$cmd", 6_000)
            http.put(cmd, JSONObject().put("nome", nome).put("codigo", cod).put("resposta", txt))
            linha("cmd $cmd ($nome): HTTP $cod ${txt.take(120).replace('\n', ' ')}")
        }
        for (caminho in listOf("/", "/DCIM/", "/CARDV/", "/NOVATEK/", "/index.html", "/cgi-bin/", "/app/getdeviceattr", "/api/", "/mnt/sd/", "/sd/", "/video/", "/files", "/file/list")) {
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
