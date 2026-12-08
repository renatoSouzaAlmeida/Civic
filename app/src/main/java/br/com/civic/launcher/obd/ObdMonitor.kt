package br.com.civic.launcher.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class EstadoObd { Desconectado, Procurando, Conectando, Conectado, Demonstracao }

data class DadosObd(
    val rpm: Int? = null,
    val velocidade: Int? = null,
    val tempMotor: Int? = null,
    val tensao: Float? = null,
    val carga: Int? = null,
    val tempAdmissao: Int? = null,
    val acelerador: Int? = null,
    /** Pedal do acelerador, 0 a 100 % (PID 0149 se o carro informar; senão a posição da borboleta, PID 0111). Lido a toda volta com a tela de comandos aberta. */
    val pedal: Int? = null,
    val falhas: Int? = null,
    val luzMotor: Boolean = false,
    val codigos: List<String> = emptyList(),
    /** Códigos pendentes (modo 07): o carro detectou, mas ainda não confirmou nem acendeu a luz. */
    val codigosPendentes: List<String> = emptyList(),
    /** Correção de combustível curta e longa (%), banco 1. Positiva = injeção enriquecendo (mistura pobre). */
    val stft: Float? = null,
    val ltft: Float? = null,
    /** Injeção em malha fechada (corrigindo pela sonda). Null = o carro não informou. */
    val malhaFechada: Boolean? = null,
    // Combustível (previsto; ver docs/BACKLOG.md). Nulo = ainda não lido.
    val nivelCombustivel: Int? = null,      // % do tanque (PID 012F, se o carro informar)
    val consumoMedio: Float? = null,        // km/l desde que o app começou a medir
    val consumoInstantaneo: Float? = null,  // km/l agora (parado = nulo)
    /** Monitores de emissões (vistoria): quantos estão prontos e quais ainda não rodaram. Null = o carro não informou. */
    val monitoresProntos: Int? = null,
    val monitoresTotal: Int? = null,
    val monitoresPendentes: List<String> = emptyList(),
    /** Km rodados desde que os códigos de falha foram apagados (PID 0131). */
    val kmDesdeApagar: Int? = null,
    /** Temperatura do fluido do câmbio (PID personalizado em Config. do diagnóstico). */
    val tempCambio: Int? = null,
    /** Pressão do coletor (PID 010B, kPa) e avanço da ignição (PID 010E, graus antes do ponto morto superior). */
    val map: Int? = null,
    val avanco: Float? = null,
    // Sinais do carro (previstos). Não fazem parte do OBD padrão: dependem da rede CAN de carroceria
    // do Honda. Nulo = desconhecido (a luz-espia aparece apagada e esmaecida).
    val farol: Boolean? = null,
    val farolete: Boolean? = null,
    val pilotoAutomatico: Boolean? = null,
    val alerta: Boolean? = null,
    val setaEsquerda: Boolean? = null,
    val setaDireita: Boolean? = null,
    /** Aprendidos pelo teste guiado (rede CAN do carro). Nulo = desconhecido. */
    val farolAlto: Boolean? = null,
    val freio: Boolean? = null,
    val cinto: Boolean? = null,
    val porta: Boolean? = null,
    val arCondicionado: Boolean? = null,
    val neblina: Boolean? = null,
    /** Botão ECON (modo econômico) ligado e botão VSA OFF acionado (controle de estabilidade desligado). */
    val econ: Boolean? = null,
    val vsaOff: Boolean? = null,
    /** Aviso de reserva de combustível (os 2 pontinhos e a luz no painel), aprendido pelo teste guiado. */
    val reserva: Boolean? = null,
    /** Posição da alavanca: 'P', 'R', 'N', 'D' ou 'S'. */
    val marcha: Char? = null,
)

class DispositivoBle(val nome: String, val endereco: String)

/**
 * Leitor OBD-II por Bluetooth de baixa energia (BLE) para adaptadores ELM327, como o Veepeak OBDCheck BLE+.
 * Vive durante todo o processo (singleton), então continua lendo mesmo com o Waze na frente.
 * Também tem um modo de demonstração (dados simulados) para testar a tela sem o adaptador.
 */
@SuppressLint("MissingPermission")
class ObdMonitor private constructor(private val ctx: Context) {
    var estado by mutableStateOf(EstadoObd.Desconectado)
        private set
    private var dadosAtuais by mutableStateOf(DadosObd())
    /** Últimos dados lidos. Cada atualização passa pelos alertas inteligentes do motor. */
    var dados: DadosObd
        get() = dadosAtuais
        private set(bruto) {
            // Camada de qualidade: valores impossíveis viram "sem dado" (e são contados) antes de chegar aos alertas e às telas.
            val novo = if (demo) bruto else QualidadeDados.sanear(bruto) { campo -> descartadas.merge(campo, 1, Int::plus) }
            dadosAtuais = novo
            alertas.avaliar(novo, demonstracao = demo)
            br.com.civic.launcher.ComputadorBordo.obter(ctx).amostraObd(novo.velocidade, novo.rpm, demonstracao = demo, consumoInstantaneo = novo.consumoInstantaneo, acelerador = novo.acelerador, tempMotorC = novo.tempMotor)
            br.com.civic.launcher.ComputadorBordo.obter(ctx).amostraSinais(novo, demonstracao = demo)
            if (!demo) HistoricoFalhas.obter(ctx).registrar(novo.codigos, novo.codigosPendentes)
            SaudeBateria.obter(ctx).amostra(novo.tensao, novo.rpm, demonstracao = demo)
            CorrecaoCombustivel.obter(ctx).amostra(novo, demonstracao = demo)
            EcoConducao.obter().amostra(novo)
            br.com.civic.launcher.LocalEstacionamento.obter(ctx).amostra(novo.rpm, demonstracao = demo)
            br.com.civic.launcher.RetomarMusica.obter(ctx).amostra(novo.rpm, demonstracao = demo)
            br.com.civic.launcher.EstadoCarro.obter(ctx).amostra(novo, demonstracao = demo)
            br.com.civic.launcher.Telemetria.obter(ctx).amostra(novo.rpm, novo.tensao, demonstracao = demo)
            br.com.civic.launcher.Seguranca.obter(ctx).amostra(novo, demonstracao = demo)
            if (!demo) br.com.civic.launcher.CaixaPreta.obter(ctx).amostraObd(novo)
            SeriesObd.obter().amostra(novo)
            if (!demo) DiagnosticoAvancado.obter(ctx).let { dg ->
                dg.termostato(novo.tempMotor, novo.rpm)
                dg.dreno(novo.tensao, novo.rpm)
                dg.marchaLenta(novo.rpm, novo.velocidade, novo.tempMotor)
                dg.tempCambio = novo.tempCambio
            }
            br.com.civic.launcher.obd.Reserva.obter(ctx).amostra(novo, demo)
            br.com.civic.launcher.AbastecimentoAuto.obter(ctx).amostra(novo.nivelCombustivel, novo.rpm, demonstracao = demo, velocidade = novo.velocidade)
        }
    private val alertas = AlertasMotor.obter(ctx)
    /** Quando cada PID respondeu pela última vez (a leitura só vale a partir daí; o valor antigo fica no painel até chegar outro). */
    private val pidEm = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** Quantas leituras impossíveis foram descartadas, por campo (desde que o app abriu). */
    val descartadas = java.util.concurrent.ConcurrentHashMap<String, Int>()
    var encontrados by mutableStateOf<List<DispositivoBle>>(emptyList())
        private set
    var buscandoLista by mutableStateOf(false)
        private set

    /** Quando o carro respondeu pela última vez a um PID (0 = nunca nesta sessão). Base do estado "sem resposta" e da idade das leituras. */
    var ultimaRespostaEm by mutableStateOf(0L)
        private set
    /** Quando o adaptador desconectou e as últimas leituras de antes disso (mostradas com a idade em vez de virar "—"). */
    var desconectouEm by mutableStateOf(0L)
        private set
    var ultimosDados by mutableStateOf<DadosObd?>(null)
        private set
    /** Quando será a próxima tentativa automática de conexão (0 = não há). */
    var proximaTentativaEm by mutableStateOf(0L)
        private set
    private var tentativas = 0

    private val principal = Handler(Looper.getMainLooper())
    private val prefs = ctx.getSharedPreferences("obd", Context.MODE_PRIVATE)
    private val trava = Object()
    private val resposta = StringBuilder()
    @Volatile private var respostaPronta = false

    private var iniciado = false
    private var demo = false
    private var demoCodigos = listOf("P0420")
    private var demoPendentes = listOf("P0171")
    @Volatile private var pedidoApagar = false
    @Volatile private var pedidoLer = false
    /** Mensagem do último pedido de leitura/apagamento de falhas (para a tela de falhas). */
    var situacaoFalhas by mutableStateOf<String?>(null)
        private set
    var ocupadoFalhas by mutableStateOf(false)
        private set
    private var inicioDemo = 0L
    private var estadoReal = EstadoObd.Desconectado
    private var gatt: BluetoothGatt? = null
    private var escrita: BluetoothGattCharacteristic? = null
    private var sessao: Thread? = null
    private var buscando = false
    // Combustível: PIDs que o carro diz suportar e acumuladores do consumo médio (litros e km desde que o app abriu).
    private var suportados: Set<Int>? = null
    private var litrosAcum = 0.0
    private var kmAcum = 0.0
    private var ultimoCombustivel = 0L
    // Luzes-espia pelo CAN (experimental): captura guiada para descobrir quais bits mudam com cada luz.
    /** Teste de diagnóstico pedido pela tela ("catalisador", "modo06" ou "cambio"). */
    @Volatile private var tarefaDiag: String? = null
    @Volatile private var tarefaCan: Boolean? = null // null = nada; false = captura "apagado"; true = captura "aceso"
    /** Análise do adaptador: "varredura" ou a chave de um PassoAnalise (captura CAN guiada). */
    @Volatile private var tarefaAnalise: String? = null
    /** Registro da conexão (mais novo primeiro): mostra por que o adaptador não conecta. */
    val registroConexao = mutableStateListOf<String>()
    private var relatorioFalhaEnviado = false
    private var ultimoLigarBt = 0L
    private var ultimoAvisoBt = 0L

    /** O Bluetooth do Android está ligado (o OBD depende dele)? */
    val bluetoothLigado: Boolean get() = runCatching { adaptador?.isEnabled == true }.getOrDefault(false)

    /** Liga o Bluetooth: direto quando o sistema deixa (até o Android 12); senão abre o pedido do sistema. */
    fun ligarBluetooth() {
        val bt = adaptador ?: return
        val ok = runCatching { @Suppress("DEPRECATION") bt.enable() }.getOrDefault(false)
        registrar(if (ok) "Pedido: ligar o Bluetooth (aceito)." else "Pedido: ligar o Bluetooth (abrindo a confirmação do sistema).")
        if (!ok) runCatching {
            ctx.startActivity(android.content.Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        tentativas = 0
        principal.postDelayed({ tentarAgora() }, 4_000)
    }

    private fun registrar(msg: String) {
        val linha = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + "  " + msg
        principal.post {
            registroConexao.add(0, linha)
            while (registroConexao.size > 60) registroConexao.removeAt(registroConexao.size - 1)
        }
    }

    /** Esquece a tentativa em andamento e tenta conectar de novo agora (botão "Reconectar"). */
    fun reconectarAgora(esquecerAdaptador: Boolean = false) {
        registrar(if (esquecerAdaptador) "Pedido: esquecer o adaptador salvo e procurar de novo." else "Pedido: reconectar agora.")
        if (esquecerAdaptador) prefs.edit().remove("endereco").apply()
        pararBusca()
        desconectar()
        relatorioFalhaEnviado = false
        ultimaBusca = 0L
        acordar("botão Reconectar")
    }
    var capturaBase by mutableStateOf<Map<String, List<IntArray>>>(emptyMap())
        private set
    var capturaLigado by mutableStateOf<Map<String, List<IntArray>>>(emptyMap())
        private set
    var situacaoCan by mutableStateOf<String?>(null)
        private set
    private val falhasPorPid = HashMap<String, Int>()
    private val pausaAte = HashMap<String, Long>()

    private val adaptador: BluetoothAdapter? get() = ctx.getSystemService(BluetoothManager::class.java)?.adapter

    // ---------- ciclo de vida ----------

    /** Seguro chamar várias vezes: liga a tentativa automática de conexão. */
    fun iniciar() {
        if (iniciado) return
        iniciado = true
        // Bluetooth desligado na abertura: liga já (antes esperava a primeira tentativa).
        adaptador?.let { bt -> if (!bt.isEnabled) { ultimoLigarBt = SystemClock.elapsedRealtime(); val ok = runCatching { @Suppress("DEPRECATION") bt.enable() }.getOrDefault(false); registrar(if (ok) "Abertura: Bluetooth estava desligado, pedi para ligar." else "Abertura: Bluetooth desligado e o sistema não deixou ligar sozinho.") } }
        // Acorda a conexão na hora quando o Bluetooth liga e quando a tela acende (ignição).
        val filtro = android.content.IntentFilter().apply { addAction(BluetoothAdapter.ACTION_STATE_CHANGED); addAction(android.content.Intent.ACTION_SCREEN_ON) }
        runCatching {
            ctx.applicationContext.registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, i: android.content.Intent) {
                    when (i.action) {
                        BluetoothAdapter.ACTION_STATE_CHANGED -> when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                            // A central repete esse aviso a cada ~2 min mesmo com o Bluetooth ligado: só registra se não estiver conectado.
                            BluetoothAdapter.STATE_ON -> if (estadoReal != EstadoObd.Conectado && SystemClock.elapsedRealtime() - ultimoAvisoBt > 10_000) {
                                ultimoAvisoBt = SystemClock.elapsedRealtime()
                                registrar("Bluetooth ligou: conectando ao adaptador.")
                                principal.postDelayed({ acordar("Bluetooth ligado") }, 1_500)
                            }
                            // Bluetooth desligando: descarta a conexão pendente (ela não sobrevive) para recomeçar limpo quando religar.
                            BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> if (estadoReal != EstadoObd.Desconectado) { registrar("Bluetooth desligou."); pararBusca(); desconectar() }
                        }
                        android.content.Intent.ACTION_SCREEN_ON -> acordar("tela acesa")
                    }
                }
            }, filtro)
        }
        acordar("abertura do app")
    }

    /** Ciclo de tentativas (um só agendado por vez). */
    private val ciclo = Runnable { tentarConectar() }
    /** Até quando tenta a cada 5 s (após abrir o app, ligar o Bluetooth, acender a tela ou cair a conexão). */
    private var rapidoAte = 0L

    /** Recomeça as tentativas já, no modo rápido por 5 min (o mesmo efeito do botão "Reconectar agora", mas sozinho). */
    private fun acordar(motivo: String) {
        if (demo || estadoReal == EstadoObd.Conectado || estadoReal == EstadoObd.Conectando) return
        rapidoAte = SystemClock.elapsedRealtime() + 5 * 60_000L
        if (acordouEm == 0L) acordouEm = SystemClock.elapsedRealtime()
        tentativas = 0
        principal.removeCallbacks(ciclo)
        principal.post(ciclo)
    }

    private fun tentarConectar() {
        // Modo rápido (5 s) nos primeiros minutos; depois backoff de 15 s, 30 s, 60 s e no máximo 2 min (poupa Bluetooth com o carro desligado).
        val rapido = SystemClock.elapsedRealtime() < rapidoAte
        val intervalo = if (rapido) 5_000L else minOf(15_000L shl tentativas.coerceAtMost(3), 120_000L)
        proximaTentativaEm = System.currentTimeMillis() + intervalo
        principal.removeCallbacks(ciclo)
        principal.postDelayed(ciclo, intervalo)
        tentarAgora()
    }

    private fun tentarAgora() {
        if (demo || estadoReal != EstadoObd.Desconectado) return
        tentativas++
        if (tentativas == 4 && !relatorioFalhaEnviado) { relatorioFalhaEnviado = true; AnaliseAdaptador.obter(ctx).enviarConexao(registroConexao.toList()) }
        val bt = adaptador ?: run { registrar("Este aparelho não tem Bluetooth disponível."); return }
        if (!bt.isEnabled) {
            // O Bluetooth do Android da multimídia desliga às vezes (o ícone da central pode continuar aceso: o viva-voz é outro módulo).
            // Tenta religar sozinho no máximo a cada 2 min.
            val agora = SystemClock.elapsedRealtime()
            if (agora - ultimoLigarBt > 120_000 || ultimoLigarBt == 0L) {
                ultimoLigarBt = agora
                val ok = runCatching { @Suppress("DEPRECATION") bt.enable() }.getOrDefault(false)
                registrar(if (ok) "Bluetooth do Android estava DESLIGADO: pedi para ligar; conecto na próxima tentativa." else "Bluetooth do Android DESLIGADO e o sistema não deixou ligar sozinho: toque em \"Ligar Bluetooth\".")
            } else registrar("Bluetooth do Android DESLIGADO na multimídia.")
            return
        }
        // 1) Adaptador pareado no Android (Bluetooth clássico, como o Car Scanner e o Torque usam): conexão serial (SPP).
        //    Alterna com o BLE: tentativas ímpares pelo clássico; pares pelo BLE (endereço salvo ou busca).
        val pareado = runCatching { bt.bondedDevices }.getOrNull().orEmpty().firstOrNull { pareceNome(runCatching { it.name }.getOrNull()) }
        val salvo = prefs.getString("endereco", null)
        if (pareado != null) {
            if (tentativas % 2 == 1) { conectarClassico(pareado); return }
            if (salvo != null) {
                registrar("Tentativa $tentativas: BLE no adaptador salvo ($salvo).")
                runCatching { conectar(bt.getRemoteDevice(salvo)) }.onFailure { registrar("Erro ao conectar: ${it.message}") }
                return
            }
        } else if (salvo != null) {
            // Adaptador conhecido só por BLE. Nos primeiros minutos (abriu o app, ligou o Bluetooth, acendeu a tela): conexão
            // DIRETA, que leva 1 a 3 s quando o adaptador está ligado; tenta de novo a cada ~12 s. A conexão automática do
            // Android (autoConnect) usa uma busca lenta de economia e chegava a demorar minutos: fica só para depois disso.
            val rapido = SystemClock.elapsedRealtime() < rapidoAte
            if (rapido) registrar("Tentativa $tentativas: conexão direta no adaptador $salvo.")
            else registrar("Aguardando o adaptador $salvo: conecta sozinho assim que ele ligar (sem busca).")
            runCatching { conectar(bt.getRemoteDevice(salvo), automatico = !rapido, limiteMs = 12_000) }.onFailure { registrar("Erro ao conectar: ${it.message}") }
            return
        }
        // Senão, busca. O Android bloqueia em silêncio quem inicia mais de 5 buscas em 30 s: no mínimo 25 s entre buscas.
        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimaBusca < 25_000) return
        ultimaBusca = agora
        registrar("Tentativa $tentativas: procurando adaptadores BLE por 12 s…")
        buscar(12_000) { d -> if (pareceAdaptador(d)) { pararBusca(); registrar("Adaptador encontrado na busca: ${nomeDe(d)} (${d.address})."); conectar(d) } }
    }

    /**
     * Situação da leitura em palavras, com a idade dos dados (o adaptador e o carro são coisas diferentes):
     * conectado e respondendo; conectado mas o carro não responde (ignição desligada ou adaptador sem energia); desconectado.
     */
    fun descricaoSituacao(agora: Long = System.currentTimeMillis()): String {
        fun idade(ms: Long): String { val s = ((agora - ms) / 1000).coerceAtLeast(0); return if (s < 90) "${s} s" else if (s < 5400) "${s / 60} min" else "${s / 3600} h" }
        return when (estado) {
            EstadoObd.Demonstracao -> "Modo de demonstração (dados simulados)"
            EstadoObd.Procurando -> "Procurando o adaptador…"
            EstadoObd.Conectando -> "Aguardando o adaptador: conecta sozinho assim que ele ligar (ignição ligada).${avisoOutrosBle()}"
            EstadoObd.Conectado -> {
                val calado = ultimaRespostaEm > 0 && agora - ultimaRespostaEm >= 10_000
                when {
                    calado -> "Sem resposta há ${idade(ultimaRespostaEm)}: o adaptador está ligado, mas o carro não responde (ignição desligada ou adaptador sem energia). Leituras desatualizadas."
                    (dados.rpm ?: 0) > 400 -> "Conectado, motor ligado (${dados.rpm} rpm)"
                    else -> "Conectado, motor desligado"
                }
            }
            EstadoObd.Desconectado -> {
                val prox = if (proximaTentativaEm > agora) " Nova tentativa em ${(proximaTentativaEm - agora) / 1000 + 1} s." else ""
                val ult = ultimosDados?.takeIf { desconectouEm > 0 }?.let { u ->
                    val l = listOfNotNull(u.tempMotor?.let { "motor $it °C" }, u.tensao?.let { "%.1f V".format(java.util.Locale.US, it) }, u.rpm?.takeIf { it > 0 }?.let { "$it rpm" })
                    if (l.isEmpty()) "" else " Últimas leituras (há ${idade(desconectouEm)}): ${l.joinToString(", ")}."
                }.orEmpty()
                if (!bluetoothLigado) "Indisponível: o Bluetooth do Android da multimídia está DESLIGADO. Toque em \"Ligar Bluetooth\".$ult"
                else "Indisponível: adaptador desconectado (sem energia, fora de alcance ou preso a outro aparelho, como o app no celular).$ult$prox${avisoOutrosBle()}"
            }
        }
    }

    /** Outros aparelhos BLE (fita de LED, etc.) já conectados à multimídia; podem tomar o canal do adaptador. */
    @android.annotation.SuppressLint("MissingPermission")
    fun outrosBle(): List<String> = try {
        ctx.getSystemService(BluetoothManager::class.java)
            ?.getConnectedDevices(android.bluetooth.BluetoothProfile.GATT).orEmpty()
            .filter { it.address != prefs.getString("endereco", null) && !pareceAdaptador(it) && !pareceNome(it.name) }
            .map { it.name ?: it.address }
    } catch (_: Throwable) { emptyList() }

    private fun avisoOutrosBle(): String =
        outrosBle().takeIf { it.isNotEmpty() }?.let { " Atenção: ${it.joinToString()} está conectado por Bluetooth e pode atrapalhar o OBD; desvincule ou feche o app dele." }.orEmpty()

    private fun explicarStatus(s: Int) = when (s) {
        0 -> ""; 8 -> ": fora de alcance ou adaptador desligou"; 19 -> ": o adaptador encerrou a conexão"; 22 -> ": a multimídia encerrou a conexão"
        62 -> ": falhou ao estabelecer a conexão"; 133 -> ": erro genérico do Bluetooth (adaptador ocupado com outro aparelho, fora de alcance ou Bluetooth travado)"
        else -> ""
    }

    /** Quando começou a procurar o adaptador (abertura, Bluetooth ligado, tela acesa): mede quanto a conexão demorou. */
    private var acordouEm = 0L

    private fun definirReal(novo: EstadoObd) {
        if (novo == EstadoObd.Conectado) {
            tentativas = 0; desconectouEm = 0L; ultimaRespostaEm = System.currentTimeMillis()
            if (acordouEm > 0) {
                val s = (SystemClock.elapsedRealtime() - acordouEm) / 1000
                acordouEm = 0L
                registrar("OBD pronto em $s s desde que começou a procurar.")
                // Envia o registro desta conexão (quanto demorou e por quê), para acompanhar a velocidade.
                principal.postDelayed({ AnaliseAdaptador.obter(ctx).enviarConexao(registroConexao.toList()) }, 2_000)
            }
        }
        estadoReal = novo
        if (!demo) estado = novo
    }

    // ---------- busca BLE ----------

    /** Nomes vistos na busca, por endereço: evita perguntar o nome ao sistema (chamada lenta) a cada anúncio recebido. */
    private val nomesVistos = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun nomeDe(d: BluetoothDevice, r: ScanResult? = null): String {
        r?.scanRecord?.deviceName?.takeIf { it.isNotBlank() }?.let { nomesVistos[d.address] = it; return it }
        return nomesVistos[d.address] ?: runCatching { d.name }.getOrNull().orEmpty().also { nomesVistos[d.address] = it }
    }

    private fun pareceAdaptador(d: BluetoothDevice): Boolean = pareceNome(nomesVistos[d.address])

    private fun pareceNome(nome: String?): Boolean {
        val n = nome.orEmpty().lowercase()
        return AdaptadoresConhecidos.parece(n)
    }

    private var ultimaBusca = 0L
    private val fimDaBusca = Runnable { pararBusca() }
    private var semNome = 0
    private var aoEncontrar: ((BluetoothDevice) -> Unit)? = null
    private val vistosNaBusca = HashSet<String>()
    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(tipo: Int, r: ScanResult) {
            // Roda na thread da tela e chega dezenas de vezes por segundo: só o nome do próprio anúncio (sem chamar o sistema)
            // e cada aparelho é tratado uma vez por busca. Antes, perguntar o nome de cada anúncio deixava a tela lenta.
            val end = r.device.address
            if (!vistosNaBusca.add(end)) return // cada aparelho uma vez por busca
            // Nome do anúncio; se o anúncio não traz nome, o nome que o sistema guardou (uma vez por aparelho).
            val nome = r.scanRecord?.deviceName?.trim().orEmpty().ifEmpty { nomesVistos[end] ?: runCatching { r.device.name }.getOrNull()?.trim().orEmpty() }
            nomesVistos[end] = nome
            if (nome.isNotEmpty()) encontrados = encontrados + DispositivoBle(nome, end) else semNome++
            aoEncontrar?.invoke(r.device)
        }
    }

    private fun buscar(duracaoMs: Long, aoAcharDispositivo: ((BluetoothDevice) -> Unit)?) {
        if (buscando) return
        val scanner = adaptador?.bluetoothLeScanner ?: run { registrar("Busca BLE indisponível (Bluetooth desligado?)."); return }
        buscando = true
        vistosNaBusca.clear()
        semNome = 0
        if (aoAcharDispositivo != null) encontrados = emptyList()
        aoEncontrar = aoAcharDispositivo
        if (aoAcharDispositivo == null) buscandoLista = true else definirReal(EstadoObd.Procurando)
        val ajustes = android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_BALANCED).build()
        runCatching { scanner.startScan(null, ajustes, scanCallback) }.onFailure { buscando = false; buscandoLista = false; registrar("Falha ao iniciar a busca BLE: ${it.message}") }
        principal.removeCallbacks(fimDaBusca)
        principal.postDelayed(fimDaBusca, duracaoMs)
    }

    private fun pararBusca() {
        if (!buscando) return
        buscando = false
        buscandoLista = false
        principal.removeCallbacks(fimDaBusca)
        runCatching { adaptador?.bluetoothLeScanner?.stopScan(scanCallback) }
        if (estadoReal == EstadoObd.Procurando) {
            val vistos = encontrados.joinToString(", ") { it.nome }.ifEmpty { "nenhum aparelho com nome" } + " (+$semNome sem nome)"
            registrar("Busca terminou sem o adaptador. Vistos: $vistos. Se o Veepeak não aparece, ele está sem energia ou conectado a outro aparelho (ex.: app no celular).")
            definirReal(EstadoObd.Desconectado)
        }
    }

    /** Para o seletor manual: lista os aparelhos BLE próximos por alguns segundos. */
    fun buscarLista() {
        encontrados = emptyList()
        buscar(8_000, null)
    }

    /** Guarda o adaptador escolhido e conecta nele. */
    fun escolher(d: DispositivoBle) {
        pararBusca()
        desconectar()
        val dev = runCatching { adaptador!!.getRemoteDevice(d.endereco) }.getOrNull() ?: return
        // Pareado no Android: Bluetooth clássico (porta serial); senão, BLE.
        if (runCatching { dev.bondState }.getOrNull() == BluetoothDevice.BOND_BONDED) conectarClassico(dev)
        else { prefs.edit().putString("endereco", d.endereco).apply(); conectar(dev) }
    }

    // ---------- conexão GATT ----------

    private fun conectar(d: BluetoothDevice, automatico: Boolean = false, limiteMs: Long = 30_000) {
        if (estadoReal == EstadoObd.Conectando || estadoReal == EstadoObd.Conectado) return
        definirReal(EstadoObd.Conectando)
        outrosBle().takeIf { it.isNotEmpty() }?.let { registrar("Outros aparelhos BLE conectados (podem atrapalhar o OBD): ${it.joinToString()}") }
        val g = d.connectGatt(ctx, automatico, gattCallback, BluetoothDevice.TRANSPORT_LE)
        if (g == null) { registrar("O Android recusou abrir a conexão (connectGatt nulo)."); definirReal(EstadoObd.Desconectado); return }
        gatt = g
        // Na conexão automática o sistema espera o adaptador o tempo que for: sem vigia.
        if (automatico) return
        // Vigia: se no limite não chegar a conectado, desiste e deixa a próxima tentativa recomeçar do zero (logo, no modo rápido).
        principal.postDelayed({
            if (gatt === g && estadoReal == EstadoObd.Conectando) {
                registrar("Tempo esgotado (${limiteMs / 1000} s): o adaptador não respondeu (desligado ou ainda acordando).")
                desconectar()
                principal.removeCallbacks(ciclo); principal.postDelayed(ciclo, 1_000)
            }
        }, limiteMs)
    }

    // ---------- conexão clássica (SPP) ----------

    private val SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    @Volatile private var socket: android.bluetooth.BluetoothSocket? = null
    private var leitor: Thread? = null

    /** Conecta pelo Bluetooth clássico (porta serial) num adaptador pareado. A conexão roda fora da tela (não trava). */
    private fun conectarClassico(d: BluetoothDevice) {
        if (estadoReal == EstadoObd.Conectando || estadoReal == EstadoObd.Conectado) return
        definirReal(EstadoObd.Conectando)
        val nome = runCatching { d.name }.getOrNull() ?: d.address
        registrar("Conectando pelo Bluetooth clássico em $nome (${d.address})…")
        thread(name = "obd-spp") {
            runCatching { adaptador?.cancelDiscovery() }
            val r = runCatching {
                val sk = d.createRfcommSocketToServiceRecord(SPP)
                try { sk.connect(); sk } catch (e: java.io.IOException) { runCatching { sk.close() }; throw e }
            }.recoverCatching {
                // Alguns adaptadores só respondem no canal 1 direto.
                val sk = d.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(d, 1) as android.bluetooth.BluetoothSocket
                try { sk.connect(); sk } catch (e: java.io.IOException) { runCatching { sk.close() }; throw e }
            }
            principal.post {
                r.onSuccess { sk ->
                    if (estadoReal != EstadoObd.Conectando || gatt != null) { runCatching { sk.close() }; return@post }
                    socket = sk
                    registrar("Conectado pelo Bluetooth clássico. Conversando com o adaptador…")
                    iniciarLeitor(sk)
                    iniciarSessao(null)
                }.onFailure {
                    registrar("Bluetooth clássico falhou: ${it.message ?: it.javaClass.simpleName}. (Adaptador desligado, ou preso a outro app/aparelho: feche o Car Scanner e o app do celular.)")
                    if (estadoReal == EstadoObd.Conectando && gatt == null) definirReal(EstadoObd.Desconectado)
                }
            }
        }
    }

    /** Lê o que o adaptador manda pela porta serial e entrega ao mesmo buffer do BLE. Se a leitura cair, a conexão caiu. */
    private fun iniciarLeitor(sk: android.bluetooth.BluetoothSocket) {
        leitor = thread(name = "obd-spp-leitor") {
            val buf = ByteArray(512)
            try {
                val ent = sk.inputStream
                while (true) {
                    val n = ent.read(buf)
                    if (n < 0) break
                    val texto = String(buf, 0, n, Charsets.US_ASCII)
                    synchronized(trava) {
                        resposta.append(texto)
                        if (resposta.contains('>')) { respostaPronta = true; trava.notifyAll() }
                    }
                }
            } catch (_: Exception) {
            }
            principal.post {
                if (socket !== sk) return@post
                registrar("Conexão clássica caiu.")
                val caiu = estadoReal == EstadoObd.Conectado
                fecharClassico()
                if (!demo && (dados.rpm != null || dados.tempMotor != null || dados.tensao != null)) { ultimosDados = dados; desconectouEm = System.currentTimeMillis(); dados = DadosObd() }
                definirReal(EstadoObd.Desconectado)
                if (caiu) acordar("conexão caiu")
            }
        }
    }

    private fun fecharClassico() {
        val sk = socket ?: return
        socket = null
        sessao?.interrupt(); sessao = null
        runCatching { sk.close() }
        leitor = null
    }

    private fun desconectar() {
        fecharClassico()
        sessao?.interrupt()
        sessao = null
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
        escrita = null
        definirReal(EstadoObd.Desconectado)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, novoEstado: Int) {
            if (novoEstado == BluetoothProfile.STATE_CONNECTED) {
                registrar("Conectado ao adaptador (status $status). Lendo os serviços…")
                // Guarda o endereço: nas próximas vezes conecta direto, sem busca.
                prefs.edit().putString("endereco", g.device.address).apply()
                if (!g.discoverServices()) registrar("Falha ao pedir os serviços do adaptador.")
            } else {
                registrar("Desconectado (status $status${explicarStatus(status)}).")
                principal.post {
                    sessao?.interrupt()
                    sessao = null
                    runCatching { g.close() }
                    if (gatt === g) gatt = null
                    escrita = null
                    if (!demo) {
                        // Guarda as últimas leituras com a hora: a tela mostra "há 2 min" em vez de zerar tudo.
                        if (dados.rpm != null || dados.tempMotor != null || dados.tensao != null) { ultimosDados = dados; desconectouEm = System.currentTimeMillis() }
                        dados = DadosObd()
                    }
                    val caiu = estadoReal == EstadoObd.Conectado
                    definirReal(EstadoObd.Desconectado)
                    // Conexão que estava boa e caiu: volta ao modo rápido. Falha de quem nem conectou segue o ciclo normal.
                    if (caiu) acordar("conexão caiu")
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            var notificacao: BluetoothGattCharacteristic? = null
            var escritaEncontrada: BluetoothGattCharacteristic? = null
            for (servico in g.services) {
                val id = servico.uuid.toString()
                if (id.startsWith("00001800") || id.startsWith("00001801") || id.startsWith("0000180a")) continue
                for (c in servico.characteristics) {
                    val p = c.properties
                    if (notificacao == null && p and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) notificacao = c
                    if (escritaEncontrada == null && p and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) escritaEncontrada = c
                }
                if (notificacao != null && escritaEncontrada != null) break
            }
            if (notificacao == null || escritaEncontrada == null) {
                registrar("Serviços lidos (status $status, ${g.services.size} serviços), mas sem o canal serial do ELM327: não parece um adaptador OBD.")
                g.disconnect()
                return
            }
            escrita = escritaEncontrada
            g.setCharacteristicNotification(notificacao, true)
            val cccd = notificacao.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
            if (cccd == null) {
                iniciarSessao(g)
            } else {
                cccd.value = if (notificacao.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                g.writeDescriptor(cccd)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descritor: BluetoothGattDescriptor, status: Int) {
            iniciarSessao(g)
        }

        @Deprecated("Usado também no Android 13+ (a versão nova chama esta)")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            val texto = String(c.value ?: return, Charsets.US_ASCII)
            synchronized(trava) {
                resposta.append(texto)
                if (resposta.contains('>')) {
                    respostaPronta = true
                    trava.notifyAll()
                }
            }
        }
    }

    // ---------- conversa com o ELM327 ----------

    private fun iniciarSessao(g: BluetoothGatt?) {
        if (sessao != null) return
        sessao = thread(name = "obd") {
            try {
                for (cmd in listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) {
                    val r = enviar(cmd, 4_000)
                    if (cmd == "ATZ") registrar("Adaptador respondeu ao ATZ: ${r?.replace(Regex("[\\s>]+"), " ")?.trim()?.ifEmpty { "(vazio)" } ?: "SEM RESPOSTA"}")
                }
                principal.post { definirReal(EstadoObd.Conectado) }
                laco()
            } catch (_: InterruptedException) {
            } finally {
                val eu = Thread.currentThread()
                principal.post {
                    if (g != null) { if (gatt === g) runCatching { g.disconnect() } }
                    // Clássico: se esta sessão terminou sozinha (erro), fecha a porta; o leitor percebe e trata como conexão caída.
                    else if (sessao === eu) runCatching { socket?.close() }
                }
            }
        }
    }

    private fun enviar(comando: String, timeoutMs: Long): String? {
        if (!escrever(comando)) return null
        return aguardar(timeoutMs)
    }

    /** Manda o comando sem esperar a resposta (limpa o buffer antes). */
    private fun escrever(comando: String): Boolean {
        socket?.let { sk ->
            synchronized(trava) { resposta.setLength(0); respostaPronta = false }
            return runCatching { sk.outputStream.write((comando + "\r").toByteArray()); sk.outputStream.flush() }.isSuccess
        }
        val c = escrita ?: return false
        val g = gatt ?: return false
        synchronized(trava) {
            resposta.setLength(0)
            respostaPronta = false
        }
        val semResposta = c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE == 0
        c.writeType = if (semResposta) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        c.value = (comando + "\r").toByteArray()
        return g.writeCharacteristic(c)
    }

    /** Espera o ELM327 devolver o prompt ">" e entrega o texto recebido (null = estourou o tempo). */
    private fun aguardar(timeoutMs: Long): String? {
        synchronized(trava) {
            val fim = SystemClock.elapsedRealtime() + timeoutMs
            while (!respostaPronta) {
                val resta = fim - SystemClock.elapsedRealtime()
                if (resta <= 0) return null
                trava.wait(resta)
            }
            return resposta.toString()
        }
    }

    /** Pergunta um PID (ex.: "010C") e devolve os bytes de dados, ou null se o carro não respondeu. */
    private fun consultar(pid: String): IntArray? {
        // PID que falhou 3 vezes seguidas fica 30 s sem ser perguntado (ex.: ignição desligada); o rpm nunca para,
        // porque é ele que mostra quando o motor liga.
        if (pid != "010C" && (falhasPorPid[pid] ?: 0) >= 3 && SystemClock.elapsedRealtime() < (pausaAte[pid] ?: 0L)) return null
        val bruto = enviar(pid, 2_500)
            ?.uppercase()?.replace("\\s".toRegex(), "")?.replace(">", "").orEmpty()
        val prefixo = "41" + pid.substring(2)
        val i = bruto.indexOf(prefixo)
        if (i < 0 || bruto.contains("NODATA")) {
            falhasPorPid[pid] = (falhasPorPid[pid] ?: 0) + 1
            if ((falhasPorPid[pid] ?: 0) >= 3) pausaAte[pid] = SystemClock.elapsedRealtime() + 30_000
            return null
        }
        falhasPorPid[pid] = 0
        pidEm[pid] = System.currentTimeMillis()
        val agora = System.currentTimeMillis()
        principal.post { ultimaRespostaEm = agora }
        return bruto.substring(i + prefixo.length).chunked(2).mapNotNull { it.toIntOrNull(16) }.toIntArray()
    }

    private var falhasRpm = 0
    /** A tela de conferência ao vivo está aberta: lê todos os sinais aprendidos com o carro parado. */
    @Volatile var leituraAoVivo = false
    /** Duração média de uma volta de leitura dos sinais (ms), para a tela de comandos mostrar a velocidade da atualização. */
    var voltaSinaisMs by mutableStateOf(0L)
        private set

    private fun laco() {
        var ciclo = 0
        noModoSinais = false
        while (!Thread.currentThread().isInterrupted) {
            var d = dados
            if (pedidoApagar) {
                pedidoApagar = false
                val r = enviar("04", 5_000)?.uppercase().orEmpty()
                val ok = r.contains("44")
                d = lerFalhas(d.copy(codigos = emptyList(), codigosPendentes = emptyList()))
                val msg = if (ok) "Códigos apagados. Se o defeito continuar, eles voltam." else "O carro não confirmou o apagamento. Tente com a ignição ligada e o motor desligado."
                principal.post { ocupadoFalhas = false; situacaoFalhas = msg }
            }
            if (pedidoLer) {
                pedidoLer = false
                d = lerFalhas(d)
                val qtd = d.codigos.size + d.codigosPendentes.size
                principal.post { ocupadoFalhas = false; situacaoFalhas = if (qtd == 0) "Nenhum código de falha no carro." else "Leitura concluída: $qtd código(s)." }
            }
            tarefaDiag?.let { t -> tarefaDiag = null; executarTarefaDiag(t, d) }
            tarefaAnalise?.let { t -> tarefaAnalise = null; executarAnalise(t) }
            tarefaCan?.let { ligado ->
                tarefaCan = null
                val quadros = escutarCan(5_000)
                val total = quadros.values.sumOf { it.size }
                principal.post {
                    if (ligado) capturaLigado = quadros else capturaBase = quadros
                    situacaoCan = if (total == 0) "Nenhum quadro CAN recebido: este carro não passa esses sinais pela tomada OBD (ou a ignição está desligada)."
                    else "Capturado com a luz ${if (ligado) "ACESA" else "APAGADA"}: $total quadros de ${quadros.size} IDs."
                }
            }
            if ((d.rpm ?: 0) < 400) {
                ultimoCombustivel = 0L
                // Motor desligado: só tensão e rpm, o mais rápido possível, para registrar a queda de tensão da partida.
                lerTensao()?.let { d = d.copy(tensao = it) }
                val rpm = consultar("010C")?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 4 }
                d = d.copy(rpm = rpm ?: 0)
                // Chave ligada e motor desligado com a tela de comandos aberta: também lê os sinais (setas, luzes, câmbio).
                if (leituraAoVivo) { val regras = MapaCan.obter(ctx).regras; if (regras.isNotEmpty()) d = rajadaSinais(d, regras, 3_000) }
                val parado = d
                principal.post { if (!demo) dados = parado }
                continue
            }
            val rpmLido = consultar("010C")?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 4 }
            // Uma falha isolada (ex.: logo depois de escutar a rede) mantém o último rpm; só 3 seguidas = motor desligado.
            falhasRpm = if (rpmLido == null) falhasRpm + 1 else 0
            d = d.copy(rpm = rpmLido ?: if (falhasRpm < 3) d.rpm else 0)
            consultar("010D")?.firstOrNull()?.let { d = d.copy(velocidade = it) }
            // Pedal do acelerador a toda volta com a tela de comandos aberta (muda rápido; o pé vai e volta em frações de segundo).
            if (leituraAoVivo && suportados != null) {
                val pid49 = suporta(0x49)
                consultar(if (pid49) "0149" else "0111")?.firstOrNull()?.let { v ->
                    val pct = v * 100 / 255
                    d = if (pid49) d.copy(pedal = pct) else d.copy(pedal = pct, acelerador = pct)
                }
            }
            // Com a tela de comandos aberta, as leituras pesadas do motor ficam mais espaçadas: o tempo vai para os sinais (setas).
            if (ciclo % (if (leituraAoVivo) 8 else 4) == 0) {
                consultar("0105")?.firstOrNull()?.let { d = d.copy(tempMotor = it - 40) }
                consultar("0104")?.firstOrNull()?.let { d = d.copy(carga = it * 100 / 255) }
                consultar("0111")?.firstOrNull()?.let { d = d.copy(acelerador = it * 100 / 255, pedal = d.pedal ?: (it * 100 / 255)) }
                consultar("010F")?.firstOrNull()?.let { d = d.copy(tempAdmissao = it - 40) }
                if (suportados == null) suportados = lerSuportados()
                if (suporta(0x0B)) consultar("010B")?.firstOrNull()?.let { d = d.copy(map = it) }
                if (suporta(0x0E)) consultar("010E")?.firstOrNull()?.let { d = d.copy(avanco = it / 2f - 64f) }
                if (ciclo % 20 == 0) DiagnosticoAvancado.obter(ctx).cambio.takeIf { it.ativo }?.let { c -> lerCambioPid(c).first?.let { d = d.copy(tempCambio = it) } }
                d = lerCombustivel(d)
                if (ciclo % 10 == 0 && suporta(0x2F)) consultar("012F")?.firstOrNull()?.let { d = d.copy(nivelCombustivel = it * 100 / 255) }
                // Correção de combustível (fuel trims) e estado da malha da injeção.
                consultar("0106")?.firstOrNull()?.let { d = d.copy(stft = (it - 128) * 100f / 128f) }
                consultar("0107")?.firstOrNull()?.let { d = d.copy(ltft = (it - 128) * 100f / 128f) }
                consultar("0103")?.firstOrNull()?.let { d = d.copy(malhaFechada = it and 0x02 != 0) }
                lerTensao()?.let { d = d.copy(tensao = it) }
            }
            if (ciclo % 60 == 0) d = lerFalhas(d)
            // Sinais do carro (aprendidos no teste guiado): a cada 3 voltas, para pegar setas e trocas de marcha.
            // Parado: toda volta, para perceber o P/N na hora (a central apaga segundos depois de desligar a chave).
            if (leituraAoVivo || ciclo % 3 == 1 || (d.velocidade ?: 0) < 3) {
                // No uso normal, só os sinais já conferidos (escutar a rede pausa as outras leituras por ~0,3 s por ID);
                // com a tela de comandos aberta: rajada rápida (~1 s por volta), com o carro parado ou andando.
                val mapa = MapaCan.obter(ctx)
                if (leituraAoVivo) {
                    val parado = (d.velocidade ?: 0) < 3
                    val regras = if (parado) mapa.regras else mapa.regras.filterKeys { it in mapa.confirmados }
                    if (regras.isNotEmpty()) d = rajadaSinais(d, regras, 2_500)
                } else {
                    val regras = mapa.regras.filterKeys { it in mapa.confirmados }
                    if (regras.isNotEmpty()) d = aplicarCan(d, regras)
                }
            }
            val novo = d
            principal.post { if (!demo) dados = novo }
            ciclo++
        }
    }

    /** PID 0101 (carros a gasolina): quais monitores de emissões o carro suporta e quais já terminaram (pronto para vistoria). */
    private fun lerMonitores(d: DadosObd, b: IntArray): DadosObd {
        val nomes = mutableListOf<Pair<String, Boolean>>() // nome, completo
        fun item(nome: String, suporta: Boolean, incompleto: Boolean) { if (suporta) nomes += nome to !incompleto }
        item("Falha de ignição", b[1] and 0x01 != 0, b[1] and 0x10 != 0)
        item("Sistema de combustível", b[1] and 0x02 != 0, b[1] and 0x20 != 0)
        item("Componentes", b[1] and 0x04 != 0, b[1] and 0x40 != 0)
        val c = listOf("Catalisador", "Catalisador aquecido", "Evaporativo (EVAP)", "Ar secundário", "Ar-condicionado", "Sonda de oxigênio", "Aquecedor da sonda", "EGR")
        c.forEachIndexed { i, n -> item(n, b[2] and (1 shl i) != 0, b[3] and (1 shl i) != 0) }
        return d.copy(monitoresProntos = nomes.count { it.second }, monitoresTotal = nomes.size, monitoresPendentes = nomes.filter { !it.second }.map { it.first })
    }

    /** O carro informa o nível do tanque (PID 012F)? Null = ainda não consultado. */
    val nivelTanqueSuportado: Boolean? get() = suportados?.contains(0x2F)
    /** O carro informa a vazão de ar (MAF 0110)? Sem ela, o consumo é estimado pelo MAP. */
    val mafSuportado: Boolean? get() = suportados?.contains(0x10)

    // ---------- diagnóstico avançado ----------

    /** Texto hexadecimal limpo de uma resposta do ELM327 (junta as linhas, tira espaços, prompt e o contador "0:"). */
    private fun limparHex(bruto: String): String = bruto.uppercase().split('\r', '\n')
        .map { it.trim().replace(">", "").replace(Regex("^[0-9A-F]:"), "").replace(" ", "") }
        .filter { it.isNotEmpty() && it.length != 3 && !it.contains("NODATA") }.joinToString("")

    /** Modo 02: valor de um PID no instante em que o código de falha surgiu (quadro 0). */
    private fun consultarFreeze(pid: String): IntArray? {
        val hex = limparHex(enviar("02${pid}00", 2_500).orEmpty())
        val p = "42${pid}00"
        val i = hex.indexOf(p)
        if (i < 0) return null
        return hex.substring(i + p.length).chunked(2).mapNotNull { it.toIntOrNull(16) }.toIntArray()
    }

    private fun lerFreeze(codigo: String) {
        val itens = mutableListOf<Pair<String, String>>()
        consultarFreeze("0C")?.takeIf { it.size >= 2 }?.let { itens += "rpm" to "${(it[0] * 256 + it[1]) / 4}" }
        consultarFreeze("0D")?.firstOrNull()?.let { itens += "velocidade" to "$it km/h" }
        consultarFreeze("05")?.firstOrNull()?.let { itens += "temp. motor" to "${it - 40} °C" }
        consultarFreeze("04")?.firstOrNull()?.let { itens += "carga" to "${it * 100 / 255}%" }
        consultarFreeze("0B")?.firstOrNull()?.let { itens += "MAP" to "$it kPa" }
        consultarFreeze("0F")?.firstOrNull()?.let { itens += "temp. ar" to "${it - 40} °C" }
        consultarFreeze("06")?.firstOrNull()?.let { itens += "correção curta" to "%.1f%%".format(java.util.Locale("pt", "BR"), (it - 128) * 100f / 128f) }
        consultarFreeze("07")?.firstOrNull()?.let { itens += "correção longa" to "%.1f%%".format(java.util.Locale("pt", "BR"), (it - 128) * 100f / 128f) }
        if (itens.isEmpty()) return // o carro não guardou freeze frame
        val f = FreezeFrame(codigo, System.currentTimeMillis(), itens)
        principal.post { DiagnosticoAvancado.obter(ctx).registrarFreeze(f) }
    }

    /** Pede um teste de diagnóstico (catalisador, modo 06 ou câmbio). Roda na próxima volta do laço. */
    fun pedirTeste(nome: String) {
        val dg = DiagnosticoAvancado.obter(ctx)
        if (demo) { dg.situacao = "Desligue a demonstração para testar o carro."; return }
        if (estado != EstadoObd.Conectado) { dg.situacao = "Conecte o adaptador OBD primeiro."; return }
        if (nome != "modo06" && (dados.rpm ?: 0) < 400) { dg.situacao = "Ligue o motor para fazer este teste."; return }
        dg.ocupado = true
        dg.situacao = when (nome) { "catalisador" -> "Testando o catalisador por 45 s… mantenha velocidade constante."; "modo06" -> "Lendo o modo 06…"; else -> "Lendo o PID do câmbio…" }
        tarefaDiag = nome
    }

    private fun executarTarefaDiag(nome: String, d: DadosObd) {
        val dg = DiagnosticoAvancado.obter(ctx)
        val msg = runCatching {
            when (nome) {
                "catalisador" -> testarCatalisador(d, dg)
                "modo06" -> lerModo06(dg)
                else -> testarCambio(dg)
            }
        }.getOrElse { "Não foi possível concluir o teste." }
        principal.post { dg.situacao = msg; dg.ocupado = false }
    }

    private fun testarCatalisador(d: DadosObd, dg: DiagnosticoAvancado): String {
        if (suportados == null) suportados = lerSuportados()
        val antesPid = if (suporta(0x14) && suportados?.contains(0x14) == true) "0114" else if (suportados?.contains(0x24) == true) "0124" else null
        if (antesPid == null || suportados?.contains(0x15) != true) return "O carro não informa as sondas de oxigênio pelo OBD (PIDs 0114/0124 e 0115): teste indisponível."
        if ((d.tempMotor ?: 0) < 75) return "Aqueça o motor (acima de 75 °C) e repita o teste em velocidade constante."
        val antes = ArrayList<Double>(); val depois = ArrayList<Double>()
        val fim = SystemClock.elapsedRealtime() + 45_000
        while (SystemClock.elapsedRealtime() < fim && !Thread.currentThread().isInterrupted) {
            consultar(antesPid)?.let { b -> if (antesPid == "0114") antes += b[0] / 200.0 else if (b.size >= 2) antes += (b[0] * 256 + b[1]) * 2 / 65535.0 }
            consultar("0115")?.let { b -> depois += b[0] / 200.0 }
        }
        if (antes.size < 25 || depois.size < 25) return "Poucas leituras das sondas (${antes.size}/${depois.size}). Tente de novo."
        val r = dg.analisarCatalisador(antes, depois)
        return r.parecer
    }

    /** Modo 06: lista os testes que o carro suporta e guarda o resultado bruto de cada um (para análise). */
    private fun lerModo06(dg: DiagnosticoAvancado): String {
        val suportadosMid = ArrayList<Int>()
        var base = 0
        while (base <= 0xE0) {
            val hex = limparHex(enviar("06%02X".format(base), 3_000).orEmpty())
            val p = "46%02X".format(base)
            val i = hex.indexOf(p)
            if (i < 0) break
            val b = hex.substring(i + p.length).chunked(2).mapNotNull { it.toIntOrNull(16) }
            if (b.size < 4) break
            for (k in 0..31) if ((b[k / 8] shr (7 - k % 8)) and 1 == 1) suportadosMid += base + k + 1
            if ((base + 0x20) !in suportadosMid) break
            base += 0x20
        }
        if (suportadosMid.isEmpty()) return "O carro não respondeu ao modo 06."
        val linhas = suportadosMid.filter { it % 0x20 != 0 }.take(24).map { mid ->
            "MID %02X: %s".format(mid, limparHex(enviar("06%02X".format(mid), 3_000).orEmpty()).ifEmpty { "sem dados" })
        }
        principal.post { dg.definirModo06(linhas) }
        return "Modo 06 lido: ${linhas.size} testes."
    }

    private fun testarCambio(dg: DiagnosticoAvancado): String {
        val c = dg.cambio
        if (!c.ativo) return "Informe o comando (ex.: 221234) e salve antes de testar."
        val (valor, hex) = lerCambioPid(c)
        return if (valor != null) { principal.post { dg.tempCambio = valor }; "Resposta: $hex → $valor °C" } else "Sem resposta válida. Recebido: ${hex.ifEmpty { "nada" }}"
    }

    /** Lê o PID personalizado do câmbio (modo 22 etc.). Devolve o valor convertido (ou null) e o texto recebido. */
    private fun lerCambioPid(c: ConfigCambio): Pair<Int?, String> {
        if (c.cabecalho.isNotBlank()) enviar("ATSH${c.cabecalho.trim()}", 2_000)
        val bruto = enviar(c.comando.trim().uppercase(), 3_000).orEmpty()
        if (c.cabecalho.isNotBlank()) enviar("ATSH7DF", 2_000)
        val hex = limparHex(bruto)
        val cmd = c.comando.trim().uppercase()
        val esperado = "%02X".format(cmd.take(2).toInt(16) + 0x40) + cmd.drop(2)
        val i = hex.indexOf(esperado)
        if (i < 0) return null to hex
        val b = hex.substring(i + esperado.length).chunked(2).mapNotNull { it.toIntOrNull(16) }
        val bruto2 = if (c.bytes >= 2 && b.size >= 2) b[0] * 256 + b[1] else b.firstOrNull() ?: return null to hex
        return Math.round(bruto2 * c.multiplicador + c.deslocamento).toInt() to hex
    }

    // ---------- combustível ----------

    private fun suporta(pid: Int) = suportados?.contains(pid) ?: true

    /** Lê 0100/0120/0140: a lista de PIDs que o carro suporta. Null = o carro não respondeu (tenta de novo depois). */
    private fun lerSuportados(): Set<Int>? {
        val achados = HashSet<Int>()
        var base = 0
        while (base <= 0x40) {
            val b = consultar("01%02X".format(base))?.takeIf { it.size >= 4 } ?: break
            for (i in 0..31) if ((b[i / 8] shr (7 - i % 8)) and 1 == 1) achados += base + i + 1
            if (!achados.contains(base + 0x20)) break
            base += 0x20
        }
        return achados.takeIf { it.isNotEmpty() }
    }

    /**
     * Consumo pela vazão de ar: MAF (0110) se o carro tiver; senão estima pelo MAP (010B), temperatura do ar e rpm.
     * Combustível ≈ ar / 13,2 (gasolina brasileira com ~27% de etanol), densidade 750 g/l. É uma estimativa:
     * pode variar com etanol puro e com enriquecimento em aceleração forte.
     */
    private fun lerCombustivel(d: DadosObd): DadosObd {
        val rpm = d.rpm ?: return d
        var arGs: Double? = null
        if (suporta(0x10)) arGs = consultar("0110")?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 100.0 }
        if (arGs == null && suporta(0x0B)) {
            val mapKpa = consultar("010B")?.firstOrNull()
            if (mapKpa != null) {
                val cilindrada = if (br.com.civic.launcher.Configuracoes.obter(ctx).imagemCarro == br.com.civic.launcher.ImagemCarro.Fit) 0.0015 else 0.0018
                val kelvin = (d.tempAdmissao ?: 30) + 273.15
                arGs = mapKpa * 1000.0 * cilindrada * 0.80 * (rpm / 120.0) * 28.97 / (8.314 * kelvin) // eficiência volumétrica ~80%
            }
        }
        val agora = SystemClock.elapsedRealtime()
        val dt = if (ultimoCombustivel == 0L) 0.0 else (agora - ultimoCombustivel).coerceIn(0, 10_000) / 1000.0
        ultimoCombustivel = agora
        if (arGs == null || arGs <= 0.0) return d
        val litrosHora = arGs / 13.2 / 750.0 * 3600.0
        val vel = d.velocidade ?: 0
        litrosAcum += litrosHora * dt / 3600.0
        kmAcum += vel * dt / 3600.0
        val medio = if (kmAcum > 0.3 && litrosAcum > 0.01) (kmAcum / litrosAcum).toFloat() else d.consumoMedio
        val inst = if (vel > 3 && litrosHora > 0.05) (vel / litrosHora).toFloat().coerceAtMost(60f) else null
        return d.copy(consumoMedio = medio, consumoInstantaneo = inst)
    }

    // ---------- análise do adaptador ----------

    /** Pede a varredura completa ("varredura") ou um passo da captura guiada (chave de PassoAnalise). */
    fun pedirAnalise(tarefa: String) {
        val a = AnaliseAdaptador.obter(ctx)
        if (demo) { a.situacao = "Desligue a demonstração para analisar o adaptador."; return }
        if (estado != EstadoObd.Conectado) { a.situacao = "Conecte o adaptador OBD primeiro (ignição ligada)."; return }
        if (a.ocupado) return
        a.ocupado = true
        a.situacao = if (tarefa == "varredura") "Varrendo o que o carro informa… (leva até 1 min)"
        else "Lendo a rede do carro (cerca de 15 s, mantenha a posição): ${PassoAnalise.entries.firstOrNull { it.chave == tarefa }?.instrucao.orEmpty()}"
        tarefaAnalise = tarefa
    }

    private fun executarAnalise(tarefa: String) {
        val a = AnaliseAdaptador.obter(ctx)
        val msg = runCatching {
            if (tarefa == "varredura") {
                val linhas = varrer()
                principal.post { a.guardarVarredura(linhas) }
                "Varredura concluída: ${linhas.count { it.codigo.startsWith("01") && it.bruto.isNotEmpty() }} PIDs do modo 01 responderam."
            } else {
                val passo = PassoAnalise.entries.first { it.chave == tarefa }
                val quadros = escutarCompleto()
                val resumo = a.resumir(quadros)
                principal.post { a.guardarCaptura(passo, resumo) }
                if (quadros.isEmpty()) "Nenhum quadro CAN recebido em \"${passo.rotulo}\": a tomada OBD deste carro pode não passar o CAN de carroceria."
                else "${passo.rotulo}: ${quadros.values.sumOf { it.size }} quadros de ${quadros.size} IDs."
            }
        }.getOrElse { "Não foi possível concluir: ${it.message ?: "erro"}" }
        principal.post { a.situacao = msg; a.ocupado = false }
    }

    /** Pergunta tudo o que o carro diz suportar (sem a pausa de PIDs que falham) e os dados do adaptador e do carro. */
    private fun varrer(): List<LinhaVarredura> {
        val saida = ArrayList<LinhaVarredura>()
        fun at(cmd: String, nome: String) { saida += LinhaVarredura(cmd, nome, enviar(cmd, 3_000).orEmpty().replace(">", "").trim().replace(Regex("\\s+"), " "), null) }
        at("ATI", "Versão do ELM327"); at("AT@1", "Descrição do adaptador"); at("ATDP", "Protocolo"); at("ATDPN", "Protocolo (número)"); at("ATRV", "Tensão na tomada")
        fun pedir(cmd: String): IntArray? {
            val hex = limparHex(enviar(cmd, 3_000).orEmpty())
            val p = "%02X".format(cmd.take(2).toInt(16) + 0x40) + cmd.drop(2)
            val i = hex.indexOf(p)
            return if (i < 0 || hex.contains("NODATA")) null else hex.substring(i + p.length).chunked(2).mapNotNull { it.toIntOrNull(16) }.toIntArray()
        }
        // Modo 01: blocos de suportados 0100, 0120 … 01E0.
        val sup = sortedSetOf<Int>()
        var base = 0
        while (base <= 0xE0) {
            val b = pedir("01%02X".format(base))?.takeIf { it.size >= 4 } ?: break
            for (i in 0..31) if ((b[i / 8] shr (7 - i % 8)) and 1 == 1) sup += base + i + 1
            saida += LinhaVarredura("01%02X".format(base), "Suportados %02X–%02X".format(base + 1, base + 0x20), b.joinToString(" ") { "%02X".format(it) }, null)
            if (!sup.contains(base + 0x20)) break
            base += 0x20
        }
        if (sup.isNotEmpty()) suportados = sup
        // Marcha e hodômetro são perguntados mesmo sem aparecer na lista (alguns carros respondem assim mesmo).
        val alvo = (sup.filter { it % 0x20 != 0 } + listOf(0xA4, 0xA6)).distinct().sorted()
        for (pid in alvo) {
            if (Thread.currentThread().isInterrupted) break
            val b = pedir("01%02X".format(pid))
            val nome = (AnaliseAdaptador.NOMES[pid] ?: "PID %02X".format(pid)) + if (pid !in sup) " (fora da lista)" else ""
            saida += LinhaVarredura("01%02X".format(pid), nome, b?.joinToString(" ") { "%02X".format(it) }.orEmpty(), b?.let { AnaliseAdaptador.traduzir(pid, it) } ?: if (b == null) "sem resposta" else null)
        }
        // Modo 09: VIN, calibração, nome do módulo.
        for ((cmd, nome) in listOf("0900" to "Modo 09 suportados", "0902" to "VIN (chassi)", "0904" to "Calibração", "090A" to "Nome do módulo")) {
            val b = pedir(cmd)
            val texto = b?.filter { it in 0x20..0x7E }?.map { it.toChar() }?.joinToString("")?.trim()
            saida += LinhaVarredura(cmd, nome, b?.joinToString(" ") { "%02X".format(it) }.orEmpty(), if (b == null) "sem resposta" else if (cmd == "0900") null else texto)
        }
        // Teste rápido do CAN: quantos IDs passam pela tomada em 2 s.
        val q = escutarCan(4_000)
        saida += LinhaVarredura("ATMA", "Tráfego CAN na tomada (4 s, 11 e 29 bits)", q.keys.sorted().joinToString(" "), if (q.isEmpty()) "nenhum quadro" else "${q.size} IDs, ${q.values.sumOf { it.size }} quadros")
        return saida
    }

    // ---------- luzes-espia pelo CAN (experimental) ----------

    /** Pede uma captura de 5 s dos quadros CAN (modo monitor do ELM327). Rodada na próxima volta do laço. */
    fun capturarCan(ligado: Boolean) {
        if (demo) { situacaoCan = "Desligue a demonstração para capturar."; return }
        if (estado != EstadoObd.Conectado) { situacaoCan = "Conecte o adaptador OBD primeiro."; return }
        situacaoCan = "Capturando por 5 s… não mexa na luz."
        tarefaCan = ligado
    }

    /** Liga o modo monitor (ATMA) por [ms] e devolve os quadros recebidos, agrupados por ID de 11 bits. */
    private fun escutarCan(ms: Long, onze: Boolean = true, nativo: Boolean = true): Map<String, List<IntArray>> {
        // O protocolo do carro (ex.: A7 = CAN 29 bits a 500k no Honda) é guardado para voltar a ele no fim.
        val dpn = enviar("ATDPN", 2_000)?.replace(Regex("[\\s>]"), "")?.takeIf { it.isNotEmpty() && !it.contains('?') } ?: "0"
        enviar("ATH1", 2_000); enviar("ATCAF0", 2_000)
        val quadros = HashMap<String, MutableList<IntArray>>()
        // O diagnóstico do Honda é em 29 bits, mas o tráfego do próprio carro (marcha, rodas, painel) costuma ser em 11 bits
        // a 500k, e o ELM327 só mostra no monitor os quadros do protocolo escolhido: escuta nos dois.
        val fases = when {
            onze && nativo -> listOf("6" to ms * 6 / 10, dpn to ms * 4 / 10)
            onze -> listOf("6" to ms)
            else -> listOf(dpn to ms)
        }
        for ((protocolo, tempo) in fases) {
            enviar("ATSP$protocolo", 2_000)
            escrever("ATMA")
            Thread.sleep(tempo)
            val texto = synchronized(trava) { resposta.toString() }
            escrever("") // qualquer caractere interrompe o monitor
            aguardar(2_000)
            lerQuadros(texto, quadros)
        }
        restaurarProtocolo(dpn)
        return quadros
    }

    /**
     * Volta ao protocolo do carro depois de escutar a rede. Fixo (sem a busca automática do "A7", que fazia a próxima leitura
     * falhar e o rpm piscar para 0) e com uma consulta de aquecimento antes de voltar às leituras normais.
     */
    private fun restaurarProtocolo(dpn: String, aquecer: Boolean = true) {
        enviar("ATSP" + dpn.removePrefix("A").ifEmpty { "0" }, 2_000)
        enviar("ATAR", 2_000); enviar("ATH0", 2_000); enviar("ATCAF1", 2_000)
        if (aquecer) enviar("0100", 3_000)
    }

    /** Separa as linhas do monitor em quadros por ID (descarta linhas emendadas ou cortadas pelo Bluetooth). */
    private fun lerQuadros(texto: String, quadros: HashMap<String, MutableList<IntArray>>) {
        for (bruto in texto.uppercase().split('\r', '\n')) {
            val l = bruto.replace(" ", "").replace(">", "")
            if (l.isEmpty() || !l.all { it in '0'..'9' || it in 'A'..'F' }) continue
            // Sem espaços: ID de 11 bits = 3 dígitos (linha de tamanho ímpar); ID de 29 bits = 8 dígitos (tamanho par).
            val tamId = if (l.length % 2 == 1) 3 else 8
            if (l.length < tamId + 2 || l.length > tamId + 16) continue
            // 11 bits vai até 7FF; 29 bits até 1FFFFFFF: fora disso é linha emendada.
            if (tamId == 3 && l[0] > '7') continue
            if (tamId == 8 && l[0] > '1') continue
            val lista = quadros.getOrPut(l.substring(0, tamId)) { ArrayList() }
            if (lista.size < 200) lista += l.substring(tamId).chunked(2).map { it.toInt(16) }.toIntArray()
        }
        // Quadro truncado pelo Bluetooth (menor que os outros do mesmo ID) vira leitura falsa: descarta.
        for (lista in quadros.values) { val maior = lista.maxOfOrNull { it.size } ?: continue; lista.removeAll { it.size < maior } }
    }

    private val confirmacoes = HashMap<SinalCan, Int>()
    /** Porta/cinto só mudam após 2 leituras iguais seguidas; null = sem leitura nova. Devolve o valor a manter. */
    private fun estavel(s: SinalCan, novo: Boolean?, atual: Boolean?): Boolean? {
        if (novo == null) return atual
        if (atual == null || novo == atual) { confirmacoes[s] = 0; return novo }
        val n = (confirmacoes[s] ?: 0) + 1
        return if (n >= 2) { confirmacoes[s] = 0; novo } else { confirmacoes[s] = n; atual }
    }

    /**
     * Escuta cada ID sozinho (filtro do ELM327): sem filtro, a 500k o adaptador não dá conta e perde quadros ao acaso
     * (um ID "some" num passo e "aparece" no outro sem ter mudado nada). Com o filtro, a leitura de cada ID é completa.
     */
    private fun escutarFiltrado(ids: List<String>, msPorId: Long): Map<String, List<IntArray>> {
        val dpn = enviar("ATDPN", 2_000)?.replace(Regex("[\\s>]"), "")?.takeIf { it.isNotEmpty() && !it.contains('?') } ?: "0"
        enviar("ATH1", 2_000); enviar("ATCAF0", 2_000); enviar("ATSP6", 2_000)
        val quadros = HashMap<String, MutableList<IntArray>>()
        for (id in ids.filter { it.length == 3 }) lerId(id, msPorId)?.let { quadros[id] = it.toMutableList() }
        enviar("ATCRA", 2_000)
        restaurarProtocolo(dpn)
        return quadros
    }

    /** Escuta um único ID (filtro do adaptador) por [ms]. Já precisa estar no modo de escuta (ATH1, ATCAF0, ATSP6). */
    private fun lerId(id: String, ms: Long, lentoMs: Long = 1_100): List<IntArray>? {
        enviar("ATCRA$id", 2_000)
        escrever("ATMA")
        // Mensagens lentas (porta, cinto: ≈1 por segundo) precisam de mais tempo para aparecer.
        Thread.sleep(if (id in PerfilVeiculo.lentas) maxOf(ms, lentoMs) else ms)
        val texto = synchronized(trava) { resposta.toString() }
        escrever("")
        aguardar(2_000)
        val so = HashMap<String, MutableList<IntArray>>()
        lerQuadros(texto, so)
        return so[id]
    }

    // ---------- sinais em tempo real (rajada) ----------

    private var dpnAntes = "0"
    private var dpnCache: String? = null
    private var noModoSinais = false

    private fun entrarModoSinais() {
        if (noModoSinais) return
        // O protocolo do carro é lido uma vez só (a cada entrada, o ATDPN custava uma volta de Bluetooth).
        dpnAntes = dpnCache ?: (enviar("ATDPN", 2_000)?.replace(Regex("[\\s>]"), "")?.takeIf { it.isNotEmpty() && !it.contains('?') } ?: "0").also { dpnCache = it }
        enviar("ATH1", 2_000); enviar("ATCAF0", 2_000); enviar("ATSP6", 2_000)
        noModoSinais = true
    }

    private fun sairModoSinais() {
        if (!noModoSinais) return
        enviar("ATCRA", 2_000)
        restaurarProtocolo(dpnAntes, aquecer = false) // a próxima leitura do motor já reabre a conexão (protocolo fixo)
        noModoSinais = false
    }

    /**
     * Rajada de leitura dos sinais com o carro parado (telas que mostram os comandos ao vivo): fica no modo de escuta por
     * [duracaoMs] e lê os IDs em rodízio, sem voltar ao protocolo do motor a cada volta (o que levava 4 a 5 s para notar uma seta).
     * A seta (0x294) é lida em toda volta (~1 s); os outros IDs, 2 por volta; os lentos (porta), a cada 5 voltas.
     */
    private fun rajadaSinais(d0: DadosObd, regras: Map<SinalCan, RegraCan>, duracaoMs: Long): DadosObd {
        val ids = regras.values.map { it.id }.filter { it.length == 3 }.distinct()
        if (ids.isEmpty()) return d0
        val prioritarios = ids.filter { it == "294" }
        val lentos = ids.filter { it in PerfilVeiculo.lentas }
        val rodizio = ids.filter { it !in prioritarios && it !in lentos }
        var d = d0
        entrarModoSinais()
        val fim = SystemClock.elapsedRealtime() + duracaoMs
        var volta = 0; var cursor = 0
        while (SystemClock.elapsedRealtime() < fim && !Thread.currentThread().isInterrupted && leituraAoVivo &&
            tarefaAnalise == null && tarefaCan == null && tarefaDiag == null) {
            val t0 = SystemClock.elapsedRealtime()
            val daVez = ArrayList<String>(prioritarios)
            repeat(minOf(2, rodizio.size)) { daVez += rodizio[(cursor + it) % rodizio.size] }
            cursor = if (rodizio.isEmpty()) 0 else (cursor + 2) % rodizio.size
            if (lentos.isNotEmpty() && volta % 3 == 0) daVez += lentos
            val lidos = HashMap<String, List<IntArray>>()
            val tentados = HashSet<String>()
            // As mensagens do carro chegam 13 a 20 vezes por segundo: 110 ms bastam. As lentas (porta, cinto) pedem ~500 ms.
            for (id in daVez.distinct()) { tentados += id; lerId(id, 110, 500)?.let { lidos[id] = it } }
            d = aplicarQuadros(d, regras, lidos, tentados)
            val novo = d
            val ms = SystemClock.elapsedRealtime() - t0
            principal.post { if (!demo) dados = novo; voltaSinaisMs = if (voltaSinaisMs == 0L) ms else (voltaSinaisMs * 3 + ms) / 4 }
            volta++
        }
        sairModoSinais()
        return d
    }

    /** Captura completa do teste guiado: descobre os IDs (3 s sem filtro) e lê cada um com filtro (300 ms por ID). */
    private fun escutarCompleto(): Map<String, List<IntArray>> {
        var descoberta = escutarCan(3_000, onze = true, nativo = false)
        if (descoberta.isEmpty()) descoberta = escutarCan(3_000, onze = true, nativo = false) // uma segunda chance
        // As mensagens lentas (cinto e porta) nem sempre aparecem na descoberta de 3 s: sempre entram na leitura filtrada.
        val conhecidos = (descoberta.keys + MapaCan.obter(ctx).regras.values.map { it.id } + PerfilVeiculo.lentas + idsVistos).filter { it.length == 3 }.distinct().sorted().take(60)
        idsVistos += descoberta.keys.filter { it.length == 3 }
        val filtrado = escutarFiltrado(conhecidos, 300)
        val r = HashMap<String, List<IntArray>>()
        r.putAll(descoberta.filterKeys { it.length == 3 })
        r.putAll(filtrado)
        // ID que a descoberta viu mas o filtro não: fica como ausente (o filtro é a leitura confiável).
        conhecidos.forEach { if (it !in filtrado) r.remove(it) }
        return r
    }

    /** IDs de 11 bits já vistos nesta sessão (para o teste guiado ler sempre os mesmos). */
    private val idsVistos = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun aplicarCan(d: DadosObd, regras: Map<SinalCan, RegraCan>): DadosObd {
        // Lê só os IDs das regras, cada um com filtro (leitura completa).
        val ids = regras.values.map { it.id }.distinct()
        return aplicarQuadros(d, regras, escutarFiltrado(ids, 250), ids.toSet())
    }

    /**
     * Aplica nos dados os quadros lidos. [tentados] = IDs que foram escutados nesta rodada. ID que não apareceu = sem leitura
     * nova (mantém o valor anterior), não "desligado": senão o sinal piscava sozinho. Só a regra de presença (o ID só existe com
     * o sinal ligado) vale desligado.
     */
    private fun aplicarQuadros(d: DadosObd, regras: Map<SinalCan, RegraCan>, quadros: Map<String, List<IntArray>>, tentados: Set<String>): DadosObd {
        fun ativo(s: SinalCan): Boolean? = regras[s]?.let { r ->
            val q = quadros[r.id]
            when { q != null -> q.any { r.ativo(it) }; r.mascara == 0 && r.id in tentados -> false; else -> null }
        }
        val esq = ativo(SinalCan.SetaEsquerda); val dir = ativo(SinalCan.SetaDireita)
        val marcha = when {
            regras.keys.none { it.name.startsWith("Marcha") } || quadros.isEmpty() -> d.marcha
            ativo(SinalCan.MarchaR) == true -> 'R'
            ativo(SinalCan.MarchaN) == true -> 'N'
            ativo(SinalCan.MarchaD) == true -> 'D'
            ativo(SinalCan.MarchaS) == true -> 'S'
            ativo(SinalCan.MarchaP) == true -> 'P'
            else -> d.marcha
        }
        // A chave de luzes é em sequência (lanterna → farol → neblina): com o farol ligado, a lanterna também está.
        val farolNovo = ativo(SinalCan.Farol) ?: d.farol
        val fareteNovo = ativo(SinalCan.Farolete) ?: d.farolete
        return d.copy(
            farol = farolNovo, farolete = if (farolNovo == true) true else fareteNovo, neblina = ativo(SinalCan.Neblina) ?: d.neblina,
            setaEsquerda = esq ?: d.setaEsquerda, setaDireita = dir ?: d.setaDireita,
            alerta = ativo(SinalCan.Alerta) ?: d.alerta,
            pilotoAutomatico = ativo(SinalCan.Piloto) ?: d.pilotoAutomatico,
            farolAlto = ativo(SinalCan.FarolAlto) ?: d.farolAlto, freio = ativo(SinalCan.Freio) ?: d.freio,
            cinto = estavel(SinalCan.Cinto, ativo(SinalCan.Cinto), d.cinto), porta = estavel(SinalCan.Porta, ativo(SinalCan.Porta), d.porta), marcha = marcha,
            arCondicionado = ativo(SinalCan.ArCondicionado) ?: d.arCondicionado,
            econ = ativo(SinalCan.Econ) ?: d.econ, vsaOff = ativo(SinalCan.VsaOff) ?: d.vsaOff, reserva = ativo(SinalCan.Reserva) ?: d.reserva,
        )
    }

    private fun lerTensao(): Float? =
        Regex("([0-9]+\\.[0-9]+)").find(enviar("ATRV", 2_000).orEmpty())?.value?.toFloatOrNull()?.also { pidEm["ATRV"] = System.currentTimeMillis() }

    /**
     * As leituras do OBD com valor, unidade, fonte, hora e estado (Atual, Atrasada ou Indisponível), para as telas e o diagnóstico.
     * A validade é de 10 s para o que o laço lê sempre e de 90 s para o que é lido de tempos em tempos.
     */
    fun leituras(agora: Long = System.currentTimeMillis()): List<LeituraQ> {
        val d = dados
        val vivo = estado == EstadoObd.Conectado && (ultimaRespostaEm == 0L || agora - ultimaRespostaEm < 10_000)
        fun l(campo: String, rotulo: String, v: Number?, un: String, pid: String, validade: Long, casas: Int = 0) =
            LeituraQ(rotulo, QualidadeDados.formatar(v, casas), un, FonteDado.Obd, pidEm[pid] ?: 0L, validade, QualidadeDados.estado(v, pidEm[pid] ?: 0L, validade, agora, vivo), descartadas[campo] ?: 0)
        return listOf(
            l("rpm", "Rotação", d.rpm, "rpm", "010C", 10_000), l("velocidade", "Velocidade", d.velocidade, "km/h", "010D", 10_000),
            l("tensao", "Tensão", d.tensao, "V", "ATRV", 10_000, 1), l("tempMotor", "Temp. do motor", d.tempMotor, "°C", "0105", 90_000),
            l("carga", "Carga do motor", d.carga, "%", "0104", 90_000), l("acelerador", "Acelerador", d.acelerador, "%", "0111", 90_000),
            l("tempAdmissao", "Temp. de admissão", d.tempAdmissao, "°C", "010F", 90_000), l("map", "Pressão do coletor", d.map, "kPa", "010B", 90_000),
            l("avanco", "Avanço da ignição", d.avanco, "°", "010E", 90_000, 1), l("nivelCombustivel", "Nível do tanque", d.nivelCombustivel, "%", "012F", 300_000),
            l("stft", "Correção curta", d.stft, "%", "0106", 90_000, 1), l("ltft", "Correção longa", d.ltft, "%", "0107", 90_000, 1),
        )
    }

    private fun lerFalhas(d: DadosObd): DadosObd {
        var novo = d
        consultar("0101")?.let { b ->
            val a = b.firstOrNull() ?: return@let
            novo = novo.copy(luzMotor = a and 0x80 != 0, falhas = a and 0x7F)
            if (b.size >= 4) novo = lerMonitores(novo, b)
        }
        val confirmados = if ((novo.falhas ?: 0) > 0) lerCodigos("03", "43") else emptyList()
        val pendentes = lerCodigos("07", "47")
        consultar("0131")?.takeIf { it.size >= 2 }?.let { b -> (b[0] * 256 + b[1]).let { km -> novo = novo.copy(kmDesdeApagar = km); DiagnosticoAvancado.obter(ctx).verificarApagados(km) } }
        // Código novo: guarda o freeze frame (dados do motor no instante da falha).
        val dg = DiagnosticoAvancado.obter(ctx)
        confirmados?.firstOrNull { it !in d.codigos && !dg.jaTemFreeze(it) }?.let { lerFreeze(it) }
        return novo.copy(codigos = confirmados ?: novo.codigos, codigosPendentes = pendentes ?: novo.codigosPendentes)
    }

    /**
     * Lê uma lista de códigos (03 = confirmados, 07 = pendentes). Aceita respostas em várias linhas
     * ("0: 43 02 …"); em CAN o primeiro byte depois do marcador é a quantidade. Null = sem resposta.
     */
    private fun lerCodigos(modo: String, marcador: String): List<String>? {
        val bruto = enviar(modo, 3_000)?.uppercase() ?: return null
        if (bruto.contains("NO DATA")) return emptyList()
        val hex = bruto.split('\r', '\n')
            .map { it.trim().replace(">", "").replace(Regex("^[0-9A-F]:"), "").replace(" ", "") }
            .filter { it.isNotEmpty() && it.length != 3 } // descarta a linha só com o tamanho (ex.: "00A")
            .joinToString("")
        val i = hex.indexOf(marcador)
        if (i < 0) return null
        val bytes = hex.substring(i + 2).chunked(2).mapNotNull { it.toIntOrNull(16) }
        return bytes.drop(1).chunked(2).filter { it.size == 2 && (it[0] != 0 || it[1] != 0) }.map { codigoDtc(it[0], it[1]) }.distinct()
    }

    /** Pede uma leitura das falhas agora (na próxima volta do laço de leitura). */
    fun lerFalhasAgora() {
        if (demo) { situacaoFalhas = "Leitura concluída (demonstração)."; return }
        if (estado != EstadoObd.Conectado) { situacaoFalhas = "Conecte o adaptador OBD para ler as falhas."; return }
        ocupadoFalhas = true; situacaoFalhas = "Lendo os códigos…"; pedidoLer = true
    }

    /** Apaga os códigos de falha (modo 04). Também zera os monitores de emissões do carro. */
    fun apagarFalhas() {
        if (demo) {
            demoCodigos = emptyList(); demoPendentes = emptyList()
            situacaoFalhas = "Códigos apagados (demonstração)."; return
        }
        if (estado != EstadoObd.Conectado) { situacaoFalhas = "Conecte o adaptador OBD para apagar as falhas."; return }
        ocupadoFalhas = true; situacaoFalhas = "Apagando…"; pedidoApagar = true
    }

    private fun codigoDtc(a: Int, b: Int): String {
        val letra = "PCBU"[(a shr 6) and 3]
        return "%c%d%X%02X".format(letra, (a shr 4) and 3, a and 0xF, b)
    }

    // ---------- demonstração ----------

    fun alternarDemonstracao() {
        if (demo) {
            demo = false
            principal.removeCallbacks(tique)
            // Parar a simulação = simular o desligamento do carro: grava a viagem e onde estacionou (no app e na nuvem,
            // marcados como simulação) e manda os avisos para o Telegram, para conferir o caminho completo.
            val cb = br.com.civic.launcher.ComputadorBordo.obter(ctx)
            val viagem = cb.atual
            val ultimos = dados
            cb.finalizar(simulacao = true)
            br.com.civic.launcher.LocalEstacionamento.obter(ctx).estacionar(manual = false, simulado = true)
            br.com.civic.launcher.EstadoCarro.obter(ctx).enviarSimulacao(viagem, ultimos)
            viagem?.let { br.com.civic.launcher.Telemetria.obter(ctx).simularViagem(it.inicio, it.fim) }
            dados = DadosObd()
            estado = estadoReal
        } else {
            demo = true
            inicioDemo = SystemClock.elapsedRealtime()
            demoCodigos = listOf("P0420"); demoPendentes = listOf("P0171")
            estado = EstadoObd.Demonstracao
            tique.run()
        }
    }

    private val tique = object : Runnable {
        override fun run() {
            if (!demo) return
            val t = SystemClock.elapsedRealtime() / 1000.0
            val onda = (sin(t * 2 * PI / 20) + 1) / 2 // 0..1 a cada 20 s
            // Roteiro para mostrar os alertas: motor frio nos primeiros 40 s (com uma acelerada acima de
            // 3.000 rpm entre 15 e 25 s) e, depois, 15 s de superaquecimento a cada minuto.
            val desde = (SystemClock.elapsedRealtime() - inicioDemo) / 1000.0
            val frio = desde < 40
            val ciclo = (desde - 40) % 60
            val temperatura = when {
                frio -> (55 + desde * 0.9).toInt()
                ciclo in 45.0..59.9 -> 107
                else -> 90 + (sin(t / 30) * 2).toInt()
            }
            // Partida simulada: 3 s parado (12,6 V), 1 s de arranque (cai para ~10,3 V) e o motor pega.
            val partida = desde < 4.0
            val rpmDemo = when {
                desde < 3.0 -> 0
                partida -> 220
                frio && desde in 15.0..25.0 -> 3400
                else -> (900 + onda * 2600 + abs(sin(t * 3)) * 150).toInt()
            }
            val tensaoDemo = when {
                desde < 3.0 -> 12.6f
                partida -> 10.3f + ((desde - 3.0) * 0.4).toFloat()
                else -> 14.1f + (sin(t) * 0.1f).toFloat()
            }
            dados = DadosObd(
                rpm = rpmDemo,
                velocidade = if (partida) 0 else (onda * 90).toInt(),
                tempMotor = temperatura,
                tensao = tensaoDemo,
                // Demonstração: mistura pobre só em marcha lenta (caso clássico de entrada falsa de ar).
                stft = (3.0 * sin(t * 1.7)).toFloat() + if (rpmDemo in 401..1099) 4f else 0f,
                ltft = if (rpmDemo in 401..1099) 8f else 2.5f,
                malhaFechada = temperatura >= 70,
                carga = (20 + onda * 45).toInt(),
                tempAdmissao = 34,
                acelerador = (8 + onda * 30).toInt(),
                pedal = (8 + onda * 30).toInt(),
                falhas = demoCodigos.size,
                codigos = demoCodigos,
                codigosPendentes = demoPendentes,
                map = (38 + sin(t / 3) * 6).toInt(),
                avanco = (12 + sin(t / 2) * 3).toFloat(),
                nivelCombustivel = 62,
                consumoMedio = 11.8f + (sin(t / 15) * 0.4f).toFloat(),
                consumoInstantaneo = if (partida) null else (6f + onda * 10f).toFloat(),
                // Ciclo de 60 s para mostrar as luzes-espia: farol, setas, piloto e alerta.
                farol = (t % 60) < 40,
                farolete = (t % 60) < 50,
                pilotoAutomatico = onda > 0.75,
                setaEsquerda = (t % 60) in 5.0..10.0,
                setaDireita = (t % 60) in 20.0..25.0,
                alerta = (t % 60) in 45.0..50.0,
            )
            principal.postDelayed(this, 300)
        }
    }

    companion object {
        @Volatile private var instancia: ObdMonitor? = null

        fun obter(ctx: Context): ObdMonitor =
            instancia ?: synchronized(this) { instancia ?: ObdMonitor(ctx.applicationContext).also { instancia = it } }
    }
}
