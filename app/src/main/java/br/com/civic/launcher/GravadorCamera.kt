package br.com.civic.launcher

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Grava um trecho do vídeo ao vivo da câmera (RTSP, câmera 1) quando acontece algo perigoso: frenagem brusca, possível colisão,
 * SOS ou alerta crítico (disparado pela caixa-preta). O app conecta no Wi-Fi da câmera, lê o vídeo H.264 pelo RTSP (TCP) e grava
 * um MP4 (só vídeo) em Filmes/Civic Câmera. Só grava o DEPOIS do evento (o ANTES fica no gravador de ciclo da própria câmera, que
 * também trava o arquivo no sensor de impacto). Desligado por padrão: usar o Wi-Fi da central pode derrubar o CarPlay/Android Auto sem fio.
 */
object GravadorCamera {
    var situacao by mutableStateOf<String?>(null)
        private set
    @Volatile private var gravando = false
    private val principal = Handler(Looper.getMainLooper())
    private const val MAX_CLIPES = 12

    fun gravar(context: Context, motivo: String) {
        val ctx = context.applicationContext
        val cfg = Configuracoes.obter(ctx)
        if (!cfg.cameraEventosAtiva || gravando) return
        val manual = motivo == "teste"
        if (manual) CameraCarro.pausarAutomatico(ctx, false)
        // Cancelou o pedido do Android antes? Não pergunta de novo até o dono acionar a câmera.
        if (!manual && CameraCarro.automaticoPausado(ctx)) { publicar("Câmera: gravação por evento pausada (o pedido de conexão foi cancelado). Use o botão da câmera para voltar a pedir."); return }
        gravando = true
        publicar("Câmera: conectando para gravar (${CaixaPreta.rotuloMotivo(motivo)})…")
        if (Build.VERSION.SDK_INT < 29 && CameraCarro.redeAoVivo == null) { publicar("Câmera: gravação por evento precisa do Android 10 ou mais novo."); gravando = false; return }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val pronta = CameraCarro.redeAoVivo
        if (pronta != null) { executar(ctx, pronta, motivo, null); return }
        val wm = ctx.getSystemService(android.net.wifi.WifiManager::class.java)
        val atual = runCatching { @Suppress("DEPRECATION") wm.connectionInfo?.ssid?.trim('"') }.getOrNull()
        val jaWifi = if (atual == CameraCarro.ssid(ctx)) cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true } else null
        if (jaWifi != null) { executar(ctx, jaWifi, motivo, null); return }
        // O Wi-Fi da câmera não liga sozinho: sem ele no ar, pedir a conexão só abriria a janela do Android à toa.
        if (!CameraCarro.wifiVisivel(ctx)) {
            CameraCarro.buscarRedes(ctx)
            publicar("Câmera: Wi-Fi da câmera desligado; nada gravado (${CaixaPreta.rotuloMotivo(motivo)}).")
            gravando = false; return
        }
        val senha = CameraCarro.senha(ctx)
        val spec = WifiNetworkSpecifier.Builder().setSsid(CameraCarro.ssid(ctx)).apply { if (senha.isNotEmpty()) setWpa2Passphrase(senha) }.build()
        val pedido = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec).build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            @Volatile var usada = false
            override fun onAvailable(rede: Network) {
                if (usada) return
                usada = true
                executar(ctx, rede, motivo) { runCatching { cm.unregisterNetworkCallback(this) } }
            }
            override fun onUnavailable() {
                publicar("Câmera: não conectou no Wi-Fi para gravar. A gravação por evento não pede de novo até você usar o botão da câmera.")
                if (!manual) CameraCarro.pausarAutomatico(ctx, true)
                gravando = false
            }
        }
        runCatching { cm.requestNetwork(pedido, cb, 45_000) }.onFailure { publicar("Câmera: o Android recusou a conexão (${it.message})."); gravando = false }
    }

    private fun publicar(t: String) { principal.post { situacao = t } }

    private fun executar(ctx: Context, rede: Network, motivo: String, liberar: (() -> Unit)?) {
        thread(name = "gravador-camera") {
            val seg = Configuracoes.obter(ctx).cameraSegundos
            val tmp = File(ctx.cacheDir, "clipe_camera.mp4")
            val msg = try {
                publicar("Câmera: gravando $seg s…")
                val n = Rtsp(rede, CameraCarro.ip(ctx), tmp, seg).rodar()
                if (n <= 0) "Câmera: sem vídeo recebido (câmera ocupada ou fora do Wi-Fi)."
                else salvar(ctx, tmp, motivo)?.let { "Câmera: clipe de $seg s salvo em Filmes/Civic Câmera ($it)." } ?: "Câmera: gravou, mas não conseguiu salvar o arquivo."
            } catch (e: Throwable) { "Câmera: falha ao gravar (${e.message ?: e.javaClass.simpleName})." }
            runCatching { tmp.delete() }
            runCatching { liberar?.invoke() }
            gravando = false
            publicar(msg)
        }
    }

    /** Copia o clipe para Filmes/Civic Câmera (MediaStore no Android 10+; pasta do app antes disso) e apaga os mais antigos. */
    private fun salvar(ctx: Context, arq: File, motivo: String): String? = runCatching {
        val nome = "camera_${motivo}_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, nome); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Civic Câmera")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv)!!
            ctx.contentResolver.openOutputStream(uri)!!.use { o -> arq.inputStream().use { it.copyTo(o) } }
            limparAntigos(ctx)
        } else {
            val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Civic Câmera").apply { mkdirs() }
            arq.copyTo(File(dir, nome), overwrite = true)
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_CLIPES)?.forEach { it.delete() }
        }
        nome
    }.getOrNull()

    private fun limparAntigos(ctx: Context) = runCatching {
        val col = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val ids = mutableListOf<Long>()
        ctx.contentResolver.query(col, arrayOf(MediaStore.Video.Media._ID), "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?", arrayOf("Movies/Civic Câmera%"), "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
            while (c.moveToNext()) ids += c.getLong(0)
        }
        ids.drop(MAX_CLIPES).forEach { ctx.contentResolver.delete(android.content.ContentUris.withAppendedId(col, it), null, null) }
    }

    /** Cliente RTSP mínimo (TCP intercalado) + desempacotador H.264 → MP4. Só vídeo. */
    private class Rtsp(val rede: Network, val ip: String, val saida: File, val segundos: Int) {
        private var sps: ByteArray? = null
        private var pps: ByteArray? = null
        private var muxer: MediaMuxer? = null
        private var faixa = -1
        private var ts0 = -1L
        private var amostras = 0
        private val nals = mutableListOf<ByteArray>()
        private var tsAtual = -1L
        private var fu: ByteArrayOutputStream? = null
        private var fimEm = 0L
        private val inicio = byteArrayOf(0, 0, 0, 1)

        fun rodar(): Int {
            val url = "rtsp://$ip:554/liveRTSP/av4"
            rede.socketFactory.createSocket().use { s ->
                s.connect(InetSocketAddress(ip, 554), 4_000); s.soTimeout = 6_000
                val ent = DataInputStream(s.getInputStream().buffered()); val sai = s.getOutputStream()
                var cseq = 1
                fun pedir(metodo: String, alvo: String, extra: String = ""): Pair<String, String> {
                    sai.write("$metodo $alvo RTSP/1.0\r\nCSeq: ${cseq++}\r\nUser-Agent: CivicLauncher\r\n$extra\r\n".toByteArray()); sai.flush()
                    val cab = StringBuilder(); var len = 0
                    while (true) {
                        val l = linha(ent); if (l.isEmpty()) break
                        cab.append(l).append('\n')
                        if (l.startsWith("Content-Length", true)) len = l.substringAfter(':').trim().toIntOrNull() ?: 0
                    }
                    val corpo = if (len > 0) ByteArray(len).also { ent.readFully(it) }.toString(Charsets.UTF_8) else ""
                    if (!cab.startsWith("RTSP/1.0 200")) error("RTSP ${cab.lineSequence().firstOrNull()}")
                    return cab.toString() to corpo
                }
                val (_, sdp) = pedir("DESCRIBE", url, "Accept: application/sdp\r\n")
                // Parâmetros do vídeo (SPS/PPS) e caminho da faixa de vídeo no SDP.
                val vid = sdp.substringAfter("m=video", "")
                Regex("sprop-parameter-sets=([^;\\s]+)").find(vid)?.groupValues?.get(1)?.split(',')?.let { p ->
                    sps = p.getOrNull(0)?.let { Base64.decode(it, Base64.DEFAULT) }; pps = p.getOrNull(1)?.let { Base64.decode(it, Base64.DEFAULT) }
                }
                val ctl = Regex("a=control:(\\S+)").find(vid)?.groupValues?.get(1) ?: "track1"
                val alvoFaixa = if (ctl.startsWith("rtsp://")) ctl else "$url/$ctl"
                val (cabS, _) = pedir("SETUP", alvoFaixa, "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n")
                val sessao = Regex("Session:\\s*([^;\\s]+)", RegexOption.IGNORE_CASE).find(cabS)?.groupValues?.get(1) ?: ""
                pedir("PLAY", url, "Session: $sessao\r\nRange: npt=0.000-\r\n")
                fimEm = System.currentTimeMillis() + segundos * 1_000L
                try {
                    while (System.currentTimeMillis() < fimEm) {
                        if (ent.readUnsignedByte() != '$'.code) continue // resposta de texto perdida: ressincroniza
                        val canal = ent.readUnsignedByte(); val tam = ent.readUnsignedShort()
                        val b = ByteArray(tam); ent.readFully(b)
                        if (canal == 0) rtp(b)
                    }
                } finally {
                    runCatching { sai.write("TEARDOWN $url RTSP/1.0\r\nCSeq: ${cseq++}\r\nSession: $sessao\r\n\r\n".toByteArray()) }
                    runCatching { muxer?.stop() }; runCatching { muxer?.release() }
                }
            }
            return amostras
        }

        private fun linha(e: DataInputStream): String {
            val sb = StringBuilder()
            while (true) { val c = e.readUnsignedByte(); if (c == '\n'.code) break; if (c != '\r'.code) sb.append(c.toChar()) }
            return sb.toString()
        }

        private fun rtp(b: ByteArray) {
            if (b.size < 13) return
            val cc = b[0].toInt() and 0x0F; val ext = (b[0].toInt() and 0x10) != 0; val marca = (b[1].toInt() and 0x80) != 0
            val ts = ((b[4].toLong() and 0xFF) shl 24) or ((b[5].toLong() and 0xFF) shl 16) or ((b[6].toLong() and 0xFF) shl 8) or (b[7].toLong() and 0xFF)
            var o = 12 + cc * 4
            if (ext) { if (o + 4 > b.size) return; o += 4 + 4 * (((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)) }
            if (o >= b.size) return
            if (tsAtual != -1L && ts != tsAtual && nals.isNotEmpty()) fechar() // marcador perdido
            tsAtual = ts
            when (b[o].toInt() and 0x1F) {
                in 1..23 -> nals += b.copyOfRange(o, b.size)
                24 -> { var p = o + 1; while (p + 2 <= b.size) { val n = ((b[p].toInt() and 0xFF) shl 8) or (b[p + 1].toInt() and 0xFF); p += 2; if (n <= 0 || p + n > b.size) break; nals += b.copyOfRange(p, p + n); p += n } }
                28 -> {
                    if (o + 2 > b.size) return
                    val h = b[o + 1].toInt()
                    if ((h and 0x80) != 0) { fu = ByteArrayOutputStream().also { it.write((b[o].toInt() and 0xE0) or (h and 0x1F)) } }
                    fu?.write(b, o + 2, b.size - o - 2)
                    if ((h and 0x40) != 0) { fu?.let { nals += it.toByteArray() }; fu = null }
                }
                else -> Unit
            }
            if (marca) fechar()
        }

        /** Fecha o quadro atual (todos os NALs com o mesmo carimbo) e grava no MP4. */
        private fun fechar() {
            val lista = nals.toList(); nals.clear()
            val ts = tsAtual
            var chave = false
            val amostra = ByteArrayOutputStream()
            for (n in lista) {
                if (n.isEmpty()) continue
                when (n[0].toInt() and 0x1F) {
                    7 -> sps = n
                    8 -> pps = n
                    5 -> { chave = true; amostra.write(inicio); amostra.write(n) }
                    1 -> { amostra.write(inicio); amostra.write(n) }
                }
            }
            if (amostra.size() == 0) return
            if (muxer == null) {
                val s = sps; val p = pps
                if (!chave || s == null || p == null) return // começa no primeiro quadro-chave com SPS/PPS
                val (w, h) = dimensoes(s) ?: (1920 to 1080)
                val f = MediaFormat.createVideoFormat("video/avc", w, h)
                f.setByteBuffer("csd-0", ByteBuffer.wrap(inicio + s)); f.setByteBuffer("csd-1", ByteBuffer.wrap(inicio + p))
                muxer = MediaMuxer(saida.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { faixa = it.addTrack(f); it.start() }
                ts0 = ts
            }
            val dados = amostra.toByteArray()
            val info = MediaCodec.BufferInfo()
            info.set(0, dados.size, ((ts - ts0) and 0xFFFFFFFFL) * 1_000_000L / 90_000L, if (chave) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            muxer?.writeSampleData(faixa, ByteBuffer.wrap(dados), info)
            amostras++
        }

        /** Largura e altura lidas do SPS (sem listas de escala; null se não der). */
        private fun dimensoes(sps: ByteArray): Pair<Int, Int>? = runCatching {
            val r = ByteArrayOutputStream(); var z = 0
            for (i in 1 until sps.size) { val v = sps[i].toInt() and 0xFF; if (z >= 2 && v == 3) { z = 0; continue }; r.write(v); z = if (v == 0) z + 1 else 0 }
            val bits = Bits(r.toByteArray())
            val perfil = bits.u(8); bits.u(8); bits.u(8); bits.ue()
            var croma = 1
            if (perfil in intArrayOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
                croma = bits.ue(); if (croma == 3) bits.u(1)
                bits.ue(); bits.ue(); bits.u(1)
                if (bits.u(1) == 1) return@runCatching null
            }
            bits.ue()
            val poc = bits.ue()
            if (poc == 0) bits.ue() else if (poc == 1) { bits.u(1); bits.se(); bits.se(); repeat(bits.ue()) { bits.se() } }
            bits.ue(); bits.u(1)
            val w = (bits.ue() + 1) * 16; val hm = bits.ue() + 1; val soQuadros = bits.u(1)
            var h = (2 - soQuadros) * hm * 16
            var largura = w
            if (soQuadros == 0) bits.u(1)
            bits.u(1)
            if (bits.u(1) == 1) {
                val e = bits.ue(); val d = bits.ue(); val t = bits.ue(); val ba = bits.ue()
                val ux = if (croma == 0) 1 else 2; val uy = (if (croma == 1) 2 else 1) * (2 - soQuadros)
                largura -= (e + d) * ux; h -= (t + ba) * uy
            }
            if (largura in 16..8192 && h in 16..8192) largura to h else null
        }.getOrNull()
    }

    private class Bits(val d: ByteArray) {
        var p = 0
        fun u(n: Int): Int { var v = 0; repeat(n) { val byte = d[p shr 3].toInt() and 0xFF; v = (v shl 1) or ((byte shr (7 - (p and 7))) and 1); p++ }; return v }
        fun ue(): Int { var z = 0; while (u(1) == 0 && z < 32) z++; return if (z == 0) 0 else (1 shl z) - 1 + u(z) }
        fun se(): Int { val k = ue(); return if (k % 2 == 1) (k + 1) / 2 else -(k / 2) }
    }
}
