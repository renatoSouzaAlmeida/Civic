package br.com.civic.launcher

import android.Manifest
import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import br.com.civic.launcher.obd.AnaliseAdaptador
import br.com.civic.launcher.obd.EstadoObd
import br.com.civic.launcher.obd.ObdMonitor
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

enum class NivelItem { Ok, Atencao, Problema, Info }

/** Um item do resultado da análise geral, para a tela. */
data class ItemAnalise(val grupo: String, val nome: String, val nivel: NivelItem, val detalhe: String)

/**
 * Análise geral (botão da Home): num clique lê tudo da multimídia, do launcher e do OBD (inclusive a varredura do adaptador,
 * se estiver conectado), mostra um resumo com ✓/⚠/✗ e grava um único relatório completo na nuvem
 * (civic_relatorios, tipo "analise_geral").
 */
object AnaliseGeral {
    var rodando by mutableStateOf(false)
        private set
    var etapa by mutableStateOf("")
        private set
    val itens = mutableStateListOf<ItemAnalise>()
    var enviado by mutableStateOf<Boolean?>(null)
        private set
    var concluidaEm by mutableStateOf(0L)
        private set
    /** Sem internet: o relatório ficou guardado no aparelho e sobe sozinho depois. */
    var guardado by mutableStateOf(false)
        private set

    private fun permitido(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    suspend fun executar(context: Context) {
        if (rodando) return
        val ctx = context.applicationContext
        rodando = true; enviado = null; guardado = false; itens.clear()
        val j = JSONObject().put("gerado_em", System.currentTimeMillis())
        fun item(grupo: String, nome: String, nivel: NivelItem, detalhe: String) { itens += ItemAnalise(grupo, nome, nivel, detalhe) }
        try {
            // ---------- App e multimídia ----------
            etapa = "Lendo a multimídia e o app…"
            val pm = ctx.packageManager
            val info = runCatching { pm.getPackageInfo(ctx.packageName, 0) }.getOrNull()
            val versao = info?.versionName ?: "?"
            val ligadaS = SystemClock.elapsedRealtime() / 1000
            val appS = (SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()) / 1000
            val am = ctx.getSystemService(ActivityManager::class.java)
            val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val disco = runCatching { StatFs(ctx.filesDir.absolutePath).availableBytes / 1_048_576 }.getOrDefault(-1)
            val dm = ctx.resources.displayMetrics
            j.put("app", JSONObject().put("versao", versao).put("processo_vivo_s", appS).put("travamentos", MonitorTravamento.quantidade).put("maior_travamento_ms", MonitorTravamento.maiorMs))
            j.put("multimidia", JSONObject().put("fabricante", Build.MANUFACTURER).put("modelo", Build.MODEL).put("aparelho", Build.DEVICE).put("placa", Build.BOARD)
                .put("android", Build.VERSION.RELEASE).put("sdk", Build.VERSION.SDK_INT).put("ligada_s", ligadaS)
                .put("tela", "${dm.widthPixels}x${dm.heightPixels} @${dm.densityDpi}dpi").put("memoria_livre_mb", mem.availMem / 1_048_576)
                .put("memoria_total_mb", mem.totalMem / 1_048_576).put("memoria_baixa", mem.lowMemory).put("disco_livre_mb", disco))
            item("Multimídia", "Aparelho", NivelItem.Info, "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · ligada há ${ligadaS / 60} min")
            item("Multimídia", "Memória", if (mem.lowMemory) NivelItem.Problema else NivelItem.Ok, "${mem.availMem / 1_048_576} MB livres de ${mem.totalMem / 1_048_576} MB")
            item("App", "Versão", NivelItem.Info, "$versao · aberto há ${appS / 60} min")
            item("App", "Travamentos da tela", if (MonitorTravamento.quantidade == 0) NivelItem.Ok else NivelItem.Atencao,
                if (MonitorTravamento.quantidade == 0) "Nenhum nesta sessão" else "${MonitorTravamento.quantidade} (o maior: %.1f s)".format(MonitorTravamento.maiorMs / 1000.0))

            // ---------- Launcher ----------
            etapa = "Conferindo o launcher e as permissões…"
            val home = Abertura.telaInicialPadrao(ctx)
            val ehHome = home == ctx.packageName
            val sobrepor = Settings.canDrawOverlays(ctx)
            val notifAcesso = MediaListenerService.instancia != null
            val bateria = runCatching { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(false)
            val perms = JSONObject()
            val listaPerm = buildList {
                add("Localização" to Manifest.permission.ACCESS_FINE_LOCATION)
                if (Build.VERSION.SDK_INT >= 29) add("Localização sempre" to Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                if (Build.VERSION.SDK_INT >= 31) { add("Bluetooth (conectar)" to Manifest.permission.BLUETOOTH_CONNECT); add("Bluetooth (buscar)" to Manifest.permission.BLUETOOTH_SCAN) }
                add("Microfone" to Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) add("Notificações" to Manifest.permission.POST_NOTIFICATIONS)
            }
            val faltando = listaPerm.filter { !permitido(ctx, it.second) }.map { it.first }
            listaPerm.forEach { perms.put(it.first, permitido(ctx, it.second)) }
            j.put("launcher", JSONObject().put("tela_inicial", home).put("e_tela_inicial", ehHome).put("sobrepor", sobrepor).put("acesso_notificacoes", notifAcesso)
                .put("sem_otimizacao_bateria", bateria).put("acessibilidade", DivisorTelaService.ativo()).put("abrir_ao_ligar", Configuracoes.obter(ctx).abrirAoLigar).put("vigia_ativo", VigiaService.ativo)
                .put("permissoes", perms).put("aberturas", JSONArray(Abertura.eventos.toList())))
            item("Launcher", "Tela inicial padrão", if (ehHome) NivelItem.Ok else NivelItem.Problema,
                if (ehHome) "Civic Renatin é a tela inicial" else "É \"${Abertura.nomeDoApp(ctx, home)}\": a multimídia não abre o launcher sozinha (Config. > Ao ligar a multimídia)")
            val acess = DivisorTelaService.ativo()
            item("Launcher", "Abertura garantida (acessibilidade)", if (acess) NivelItem.Ok else NivelItem.Problema,
                if (acess) "Ligada: a tela do fabricante é trocada pelo launcher" else "Desligada: ao ligar o carro aparece a tela do fabricante (Config. > Ao ligar a multimídia)")
            item("Launcher", "Sobrepor a outros apps", if (sobrepor) NivelItem.Ok else NivelItem.Problema, if (sobrepor) "Permitido" else "Falta: o app não consegue se abrir sozinho")
            item("Launcher", "Acesso às notificações", if (notifAcesso) NivelItem.Ok else NivelItem.Atencao, if (notifAcesso) "Permitido" else "Falta: sem capa do Spotify e sem notificações da multimídia")
            item("Launcher", "Permissões", if (faltando.isEmpty()) NivelItem.Ok else NivelItem.Atencao, if (faltando.isEmpty()) "Todas concedidas" else "Faltam: ${faltando.joinToString()}")
            item("Launcher", "Serviço de monitoramento", if (VigiaService.ativo) NivelItem.Ok else NivelItem.Atencao, if (VigiaService.ativo) "Rodando" else "Parado")
            item("Launcher", "Economia de bateria", if (bateria) NivelItem.Ok else NivelItem.Info, if (bateria) "App liberado (o sistema não o fecha)" else "App sujeito à economia de bateria do Android")

            // ---------- Rede e nuvem ----------
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
            val internet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            val tipoRede = when { caps == null -> "sem rede"; caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"; caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "dados móveis"; else -> "outra" }
            val nuvem = Nuvem.obter(ctx)
            j.put("rede", JSONObject().put("internet", internet).put("tipo", tipoRede).put("nuvem_ultima_resposta", nuvem.ultimaConexao).put("avisos_na_fila", nuvem.avisosPendentes()))
            item("Rede", "Internet", if (internet) NivelItem.Ok else NivelItem.Problema, if (internet) "Conectada ($tipoRede)" else "Sem internet ($tipoRede): o relatório fica para depois")

            // ---------- Bluetooth e OBD ----------
            etapa = "Conferindo o Bluetooth e o OBD…"
            val obd = ObdMonitor.obter(ctx)
            val bt = ctx.getSystemService(BluetoothManager::class.java)?.adapter
            val btLigado = runCatching { bt?.isEnabled == true }.getOrDefault(false)
            val pareados = runCatching { bt?.bondedDevices?.toList() }.getOrNull().orEmpty()
            val listaPareados = JSONArray().apply {
                pareados.forEach { d -> put(JSONObject().put("nome", runCatching { d.name }.getOrNull() ?: "").put("endereco", d.address).put("tipo", runCatching { d.type }.getOrDefault(-1))) }
            }
            item("Bluetooth", "Bluetooth do Android", if (btLigado) NivelItem.Ok else NivelItem.Problema, if (btLigado) "Ligado · ${pareados.size} aparelho(s) pareado(s)" else "DESLIGADO: o OBD não conecta")
            val veepeak = pareados.firstOrNull { (runCatching { it.name }.getOrNull() ?: "").contains("veepeak", true) || (runCatching { it.name }.getOrNull() ?: "").contains("obd", true) }
            item("Bluetooth", "Adaptador pareado", if (veepeak != null) NivelItem.Ok else NivelItem.Info, veepeak?.let { "${it.name} (${it.address})" } ?: "Nenhum adaptador OBD pareado no Android")
            val conectado = obd.estado == EstadoObd.Conectado
            item("OBD", "Conexão", when (obd.estado) { EstadoObd.Conectado -> NivelItem.Ok; EstadoObd.Demonstracao -> NivelItem.Info; else -> NivelItem.Problema }, obd.descricaoSituacao())
            val d = obd.dados
            j.put("obd", JSONObject().put("estado", obd.estado.name).put("situacao", obd.descricaoSituacao()).put("bluetooth_ligado", btLigado).put("pareados", listaPareados)
                .put("registro_conexao", JSONArray(obd.registroConexao.toList()))
                .put("dados", JSONObject().put("rpm", d.rpm ?: JSONObject.NULL).put("velocidade", d.velocidade ?: JSONObject.NULL).put("temp_motor", d.tempMotor ?: JSONObject.NULL)
                    .put("tensao", d.tensao?.toDouble() ?: JSONObject.NULL).put("nivel_tanque", d.nivelCombustivel ?: JSONObject.NULL).put("codigos", JSONArray(d.codigos)).put("pendentes", JSONArray(d.codigosPendentes))))
            if (conectado) {
                // Varredura completa do adaptador (PIDs, marcha, hodômetro, VIN, tráfego CAN): espera até 90 s.
                etapa = "Varrendo o que o carro informa (até 1 min)…"
                val a = AnaliseAdaptador.obter(ctx)
                obd.pedirAnalise("varredura")
                val fim = SystemClock.elapsedRealtime() + 90_000
                delay(1_500)
                while (a.ocupado && SystemClock.elapsedRealtime() < fim) delay(1_000)
                val resp = a.varredura.count { it.codigo.startsWith("01") && it.bruto.isNotEmpty() && it.valor != "sem resposta" }
                val marcha = a.varredura.firstOrNull { it.codigo == "01A4" }
                val can = a.varredura.firstOrNull { it.codigo == "ATMA" }
                item("OBD", "Dados do carro", if (resp > 0) NivelItem.Ok else NivelItem.Problema, "$resp leituras respondidas pelo carro")
                item("OBD", "Marcha (câmbio)", if (marcha?.valor != null && marcha.valor != "sem resposta") NivelItem.Ok else NivelItem.Atencao, marcha?.valor ?: "não lida")
                item("OBD", "Sinais internos (setas, faróis)", if (can?.valor?.contains("IDs") == true) NivelItem.Ok else NivelItem.Atencao, can?.valor ?: "não lido")
                j.put("obd_analise", a.relatorio())
            } else item("OBD", "Varredura do carro", NivelItem.Atencao, "Não feita: o OBD não está conectado")

            // ---------- Notificações ----------
            val ns = NotificacoesSistema.obter(ctx)
            ns.recarregar()
            j.put("notificacoes", JSONArray().apply { ns.ativas.forEach { put(it.json()) } })
            item("Multimídia", "Notificações ativas", NivelItem.Info, "${ns.ativas.size} (${ns.visiveis.size} para ler)")

            // ---------- Envio ----------
            etapa = "Enviando o relatório para a nuvem…"
            j.put("resumo", JSONArray().apply { itens.forEach { put(JSONObject().put("grupo", it.grupo).put("nome", it.nome).put("nivel", it.nivel.name).put("detalhe", it.detalhe)) } })
            var ok: Boolean? = null
            AnaliseAdaptador.obter(ctx).enviarRelatorio("analise_geral", j) { ok = it }
            val limite = SystemClock.elapsedRealtime() + 20_000
            while (ok == null && SystemClock.elapsedRealtime() < limite) delay(300)
            enviado = ok == true
            guardado = ok == false
            etapa = if (ok == true) "Relatório enviado para a nuvem." else "Sem internet agora: o relatório ficou guardado no aparelho e sobe sozinho quando houver conexão."
        } catch (e: Exception) {
            etapa = "Erro na análise: ${e.message}"
            enviado = false
        } finally {
            concluidaEm = System.currentTimeMillis()
            rodando = false
        }
    }
}
