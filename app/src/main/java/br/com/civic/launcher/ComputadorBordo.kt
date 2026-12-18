package br.com.civic.launcher

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import br.com.civic.launcher.obd.AlertasMotor
import br.com.civic.launcher.obd.TipoAlerta
import java.util.Locale

/** Um ponto da linha do tempo da viagem. `tipo`: partida, frenagem, aceleracao, excesso, rpm, colisao, sos, alerta, estacionou. */
data class EventoViagem(val em: Long, val tipo: String, val texto: String)

/** Uma amostra da série da viagem (a cada ~10 s). -1 = sem leitura. `cons` é o km/l instantâneo vezes 10. */
data class PontoViagem(val t: Int, val vel: Int, val rpm: Int, val acel: Int, val temp: Int, val cons: Int)

/** Uma viagem: do carro começar a andar (ou o motor ligar) até ficar 5 min parado/desligado. */
data class Viagem(
    val inicio: Long,
    val fim: Long,
    val distanciaKm: Double = 0.0,
    val emMovimentoMs: Long = 0,
    val velMaxima: Int = 0,
    val rpmMaximo: Int = 0,
    val demonstracao: Boolean = false,
    /** Modo de condução: eventos contados durante a viagem (vale com OBD ou só com GPS). */
    val frenagens: Int = 0,
    val aceleracoes: Int = 0,
    val excessos: Int = 0,
    val rpmAlto: Int = 0,
    /** Maior velocidade acima do limite (km/h) e tempo total acima dele (ms). */
    val excessoMaxKmh: Int = 0,
    val excessoMs: Long = 0,
    /** Consumo medido na viagem (só com OBD): quilômetros e litros acumulados. */
    val consKm: Double = 0.0,
    val consLitros: Double = 0.0,
    /** A viagem teve leituras do OBD (senão foi medida só pelo GPS, ex.: Fit com CarPlay). */
    val comObd: Boolean = false,
    val latIni: Double? = null, val lonIni: Double? = null,
    val latFim: Double? = null, val lonFim: Double? = null,
    /** Linha do tempo: partida, frenagens e acelerações bruscas, excessos, RPM alto, possível colisão, SOS, alertas e estacionamento (no máx. 80; a partida fica sempre). */
    val eventos: List<EventoViagem> = emptyList(),
    /** Série para a análise de condução (aceleração, rpm, temperatura e consumo ao longo da viagem; no máx. 240 pontos). */
    val serie: List<PontoViagem> = emptyList(),
    /** Tempo com o motor ligado e o carro parado (só com OBD). */
    val marchaLentaMs: Long = 0,
    /** Sinais e dados do carro acumulados na viagem (setas, faróis, cinto, marcha, motor…): JSON de SinaisViagem. */
    val sinais: String = "",
    /** Tempo parado em P/N entre os trechos de uma viagem retomada: não conta na duração. */
    val pausaMs: Long = 0,
    /** Destino escolhido nos atalhos do launcher (o Waze não informa). */
    val destino: String = "",
    /** Como o destino foi obtido: atalho, perguntado ou reconhecido (chegou num lugar conhecido). */
    val destinoOrigem: String = "",
    /** Posição do destino quando veio da busca por nome ou endereço. */
    val destinoLat: Double? = null, val destinoLon: Double? = null,
) {
    fun comEvento(em: Long, tipo: String, texto: String): Viagem =
        copy(eventos = (if (eventos.size >= 80) eventos.filterIndexed { i, _ -> i != 1 } else eventos) + EventoViagem(em, tipo, texto))
    val duracaoMs: Long get() = (fim - inicio - pausaMs).coerceAtLeast(0)
    /** Média só do tempo em movimento (como o computador de bordo do carro). */
    val velMedia: Double get() = if (emMovimentoMs > 0) distanciaKm / (emMovimentoMs / 3_600_000.0) else 0.0
    val consumoMedio: Double? get() = if (consLitros > 0.05 && consKm > 0.5) consKm / consLitros else null

    /** Nota de condução de 0 a 100 (Driving Score), ou null em viagem curta demais (menos de 0,5 km). */
    val nota: Int? get() {
        if (distanciaKm < 0.5) return null
        val fator = 10.0 / maxOf(10.0, distanciaKm) // viagens longas diluem os eventos
        return (100 - (6 * frenagens + 4 * aceleracoes + 3 * excessos + 2 * rpmAlto) * fator).toInt().coerceIn(0, 100)
    }

    fun resumoConducao(): String? = nota?.let {
        "condução $it/100 ($frenagens frenagens, $aceleracoes acelerações" + (if (excessos > 0) ", $excessos excessos de velocidade (máx. $excessoMaxKmh km/h)" else "") + (if (comObd) ", $rpmAlto RPM elevado" else "") + ")"
    }

    companion object {
        fun rotuloNota(n: Int) = when { n >= 90 -> "Muito bom"; n >= 75 -> "Bom"; n >= 55 -> "Atenção"; else -> "Precisa melhorar" }
    }
}

/**
 * Computador de bordo: mede a viagem atual (distância, tempo, médias, máximas) com a velocidade
 * do OBD — ou do GPS quando o OBD não informa — e guarda o histórico das últimas viagens.
 * A distância também alimenta o odômetro do app (Veículo).
 */
class ComputadorBordo private constructor(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("computador_bordo", Context.MODE_PRIVATE)
    private val principal = Handler(Looper.getMainLooper())

    var atual by mutableStateOf<Viagem?>(null)
        private set
    val historico = mutableStateListOf<Viagem>()

    private var ultimaAmostra = 0L
    private var ultimaAtividade = 0L
    private var ultimaObd = 0L
    private var rpmAltoAtivo = false
    private var ultimoRpmAlto = 0L
    private var excessoAtivo = false
    private var acimaDesde = 0L
    private var ultimoExcesso = 0L
    private var consumoInst: Float? = null
    private var acelPct: Int? = null
    private var tempMotor: Int? = null
    private var ultimoPonto = 0L
    private var velAnterior = 0f
    private var passoSerieMs = 10_000L

    private val verificador = object : Runnable {
        override fun run() {
            if (atual != null && System.currentTimeMillis() - ultimaAtividade > 5 * 60_000) finalizar()
            principal.postDelayed(this, 60_000)
        }
    }

    init {
        carregar()
        principal.postDelayed(verificador, 60_000)
    }

    /** Velocidade e rotação vindas do OBD (prioridade sobre o GPS). */
    fun amostraObd(velKmh: Int?, rpm: Int?, demonstracao: Boolean, consumoInstantaneo: Float? = null, acelerador: Int? = null, tempMotorC: Int? = null) {
        if (velKmh == null && rpm == null) return
        ultimaObd = System.currentTimeMillis()
        consumoInst = consumoInstantaneo; acelPct = acelerador; tempMotor = tempMotorC
        amostra((velKmh ?: 0).toFloat(), rpm ?: 0, demonstracao, comObd = true)
    }

    // ---------- sinais do carro na viagem (setas, faróis, cinto, marcha…) ----------
    private var acum: SinaisViagem? = null
    private var ultimoSinal = 0L
    /** Viagem encerrada pelo câmbio (P ou N): não abre outra enquanto o carro seguir parado em P/N. */
    private var esperaSairDoP = false
    /** Última viagem encerrada pelo câmbio: se o carro voltar a andar em até 3 min (era um N no semáforo), ela é retomada. */
    private var encerradaPorCambio: Viagem? = null
    private var encerradaEm = 0L
    private var paradoEmPNDesde = 0L
    private var vagaAvisada = false

    /**
     * Cada leitura do OBD: acumula os sinais na viagem em andamento e encerra a viagem no instante em que a alavanca vai
     * para P ou N com o carro parado (a viagem vai do motor ligado até esse momento). A central apaga segundos depois de
     * desligar a chave, então tudo é enviado na hora: a viagem (sem endereço; o endereço vai depois) e a vaga — em P na hora,
     * em N depois de 5 s (para um N no semáforo não virar estacionamento; se o carro voltar a andar, a viagem é retomada).
     */
    fun amostraSinais(bruto: br.com.civic.launcher.obd.DadosObd, demonstracao: Boolean) {
        // Só os sinais que o dono conferiu no teste ao vivo valem para o histórico e para encerrar a viagem.
        val ok = br.com.civic.launcher.obd.MapaCan.obter(ctx).confirmados
        fun c(s: br.com.civic.launcher.obd.SinalCan) = s in ok
        val marchaOk = bruto.marcha?.takeIf { m -> c(when (m) { 'P' -> br.com.civic.launcher.obd.SinalCan.MarchaP; 'R' -> br.com.civic.launcher.obd.SinalCan.MarchaR; 'N' -> br.com.civic.launcher.obd.SinalCan.MarchaN; 'S' -> br.com.civic.launcher.obd.SinalCan.MarchaS; else -> br.com.civic.launcher.obd.SinalCan.MarchaD }) }
        val d = bruto.copy(
            setaEsquerda = bruto.setaEsquerda.takeIf { c(br.com.civic.launcher.obd.SinalCan.SetaEsquerda) },
            setaDireita = bruto.setaDireita.takeIf { c(br.com.civic.launcher.obd.SinalCan.SetaDireita) },
            alerta = bruto.alerta.takeIf { c(br.com.civic.launcher.obd.SinalCan.Alerta) },
            farol = bruto.farol.takeIf { c(br.com.civic.launcher.obd.SinalCan.Farol) }, farolete = bruto.farolete.takeIf { c(br.com.civic.launcher.obd.SinalCan.Farolete) },
            farolAlto = bruto.farolAlto.takeIf { c(br.com.civic.launcher.obd.SinalCan.FarolAlto) }, freio = bruto.freio.takeIf { c(br.com.civic.launcher.obd.SinalCan.Freio) },
            cinto = bruto.cinto.takeIf { c(br.com.civic.launcher.obd.SinalCan.Cinto) }, porta = bruto.porta.takeIf { c(br.com.civic.launcher.obd.SinalCan.Porta) },
            marcha = marchaOk,
            arCondicionado = bruto.arCondicionado.takeIf { c(br.com.civic.launcher.obd.SinalCan.ArCondicionado) },
            neblina = bruto.neblina.takeIf { c(br.com.civic.launcher.obd.SinalCan.Neblina) },
            econ = bruto.econ.takeIf { c(br.com.civic.launcher.obd.SinalCan.Econ) },
            reserva = bruto.reserva.takeIf { c(br.com.civic.launcher.obd.SinalCan.Reserva) },
            vsaOff = bruto.vsaOff.takeIf { c(br.com.civic.launcher.obd.SinalCan.VsaOff) },
            pilotoAutomatico = bruto.pilotoAutomatico.takeIf { c(br.com.civic.launcher.obd.SinalCan.Piloto) },
        )
        val agora = System.currentTimeMillis()
        val andando = (d.velocidade ?: 0) >= 3
        val emPN = (d.marcha == 'P' || d.marcha == 'N') && !andando
        if (!emPN) { paradoEmPNDesde = 0L; if (d.marcha != null || andando) esperaSairDoP = false }
        val v = atual
        if (v != null) {
            val a = acum ?: SinaisViagem.de(v.sinais.ifEmpty { null }).also { acum = it }
            val dt = if (ultimoSinal == 0L) 0L else (agora - ultimoSinal).coerceIn(0, 5_000)
            ultimoSinal = agora
            val eventos = a.amostra(d, dt, agora, andando, (d.rpm ?: 0) > 400)
            var nova = v.copy(sinais = a.estado())
            eventos.forEach { e -> nova = nova.comEvento(agora, e.tipo, e.texto) }
            atual = nova
        } else ultimoSinal = agora
        if (!emPN || demonstracao) return
        if (paradoEmPNDesde == 0L) { paradoEmPNDesde = agora; vagaAvisada = false }
        // Encerra a viagem na hora (fim = agora) e envia já.
        atual?.let { cur ->
            atual = cur.copy(fim = agora).comEvento(agora, "cambio", "Câmbio em ${d.marcha}: viagem encerrada")
            esperaSairDoP = true
            val n = historico.size
            finalizar(rapido = true, adiarAviso = d.marcha == 'N')
            encerradaPorCambio = if (historico.size > n) historico.firstOrNull() else null
            encerradaEm = agora
        }
        // O aviso da viagem adiado (fim em N) sai assim que a alavanca vai para P.
        if (d.marcha == 'P' && avisoViagemPendente != null) enviarAvisoViagemAgora()
        // Vaga: em P na hora; em N depois de 5 s parado em N.
        if (!vagaAvisada && (d.marcha == 'P' || agora - paradoEmPNDesde >= 5_000)) {
            vagaAvisada = true
            runCatching { LocalEstacionamento.obter(ctx).estacionar(manual = false, rapido = true) }
        }
    }

    /** Retoma a viagem encerrada pelo câmbio (era só uma parada em N/P): tira do histórico e continua contando. */
    private fun retomar(ant: Viagem, agora: Long): Viagem {
        encerradaPorCambio = null
        if (historico.firstOrNull()?.inicio == ant.inicio) { historico.removeAt(0); gravarHistorico() }
        acum = SinaisViagem.de(ant.sinais.ifEmpty { null })
        ultimaAmostra = agora
        avisoViagemPendente = null; principal.removeCallbacks(enviarAvisoPendente) // era só uma parada: o aviso da viagem não sai
        return ant.copy(pausaMs = ant.pausaMs + (agora - ant.fim).coerceAtLeast(0), eventos = ant.eventos.filterNot { it.tipo == "estacionou" })
            .comEvento(agora, "retomou", "Seguiu viagem (a parada em P/N não era o fim)")
    }

    /** A segurança avisa frenagem/aceleração brusca; entra na nota da viagem em andamento. */
    fun frenagemBrusca(detalhe: String = "") { val t = System.currentTimeMillis(); atual = atual?.let { it.copy(frenagens = it.frenagens + 1).comEvento(t, "frenagem", "Frenagem brusca" + if (detalhe.isNotEmpty()) " ($detalhe)" else "") }; salvarAtual() }
    fun aceleracaoBrusca(detalhe: String = "") { val t = System.currentTimeMillis(); atual = atual?.let { it.copy(aceleracoes = it.aceleracoes + 1).comEvento(t, "aceleracao", "Aceleração brusca" + if (detalhe.isNotEmpty()) " ($detalhe)" else "") }; salvarAtual() }
    /** Marca um ponto na linha do tempo da viagem em andamento (colisão, SOS, alerta crítico...). Sem viagem em andamento, não faz nada. */
    fun registrarEvento(tipo: String, texto: String) { atual = atual?.comEvento(System.currentTimeMillis(), tipo, texto); salvarAtual() }
    private fun salvarAtual() = salvarAtualJa()

    // Gravar a viagem em andamento (com a série de até 240 pontos) a cada leitura travava a tela por segundos na
    // central lenta. Agora: no máximo a cada 15 s, montando o texto fora da tela.
    private val gravador = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var gravadoEm = 0L
    private fun salvarAtualDepois() {
        val agora = System.currentTimeMillis()
        if (agora - gravadoEm < 15_000) return
        salvarAtualJa()
    }
    private fun salvarAtualJa() {
        gravadoEm = System.currentTimeMillis()
        val v = atual ?: return
        gravador.execute { runCatching { prefs.edit().putString("atual", paraJson(v).toString()).apply() } }
    }

    /** Velocidade do GPS: só usada se o OBD não mandou nada nos últimos 5 s. */
    fun amostraGps(velKmh: Float?) {
        if (velKmh == null || System.currentTimeMillis() - ultimaObd < 5_000) return
        amostra(velKmh, 0, false)
    }

    private fun amostra(vel: Float, rpm: Int, demonstracao: Boolean, comObd: Boolean = false) {
        val agora = System.currentTimeMillis()
        VolumeAutomatico.obter(ctx).amostra(vel, agora) // volume pela velocidade (OBD ou GPS)
        val andando = vel >= 3f
        val ligado = rpm > 400
        var v = atual
        if (v != null && v.demonstracao != demonstracao) { finalizar(); v = null }
        // Sem nenhuma amostra há mais de 10 min: a viagem anterior acabou; a nova leitura começa outra (não emenda os dois trechos).
        // (ou o relógio da multimídia voltou no tempo: a viagem anterior acaba na última hora válida)
        if (v != null && (agora - v.fim > 10 * 60_000 || agora < v.fim - 60_000)) { finalizar(); v = null }
        if (v == null) {
            if (!andando && !ligado) { AlertasMotor.obter(ctx).definirExterna(TipoAlerta.Velocidade, null); return }
            val ant = encerradaPorCambio
            if (ant != null && agora - encerradaEm < 3 * 60_000L && !esperaSairDoP) v = retomar(ant, agora)
            else if (esperaSairDoP && !andando) return
        }
        if (v == null) {
            val p = runCatching { LocalEstacionamento.obter(ctx).posicaoRecente() }.getOrNull()
            v = Viagem(inicio = agora, fim = agora, demonstracao = demonstracao, latIni = p?.latitude, lonIni = p?.longitude)
                .comEvento(agora, "partida", if (ligado) "Partida (motor ligado)" else "Partida (carro começou a andar)")
            ultimaAmostra = agora
            ultimoPonto = 0L; passoSerieMs = 10_000L
            rpmAltoAtivo = false; excessoAtivo = false
        }
        // Integra a distância; lacunas grandes (sem sinal) não contam para não inventar km.
        // O OBD manda uma amostra a cada 1–10 s (a volta de leituras é longa): um corte em 5 s perdia até 40 % do km e do tempo.
        // Com OBD vivo, aceita intervalos de até 20 s e usa a média entre a velocidade anterior e a atual (trapézio).
        val dt = (agora - ultimaAmostra).coerceIn(0, if (comObd) 20_000 else 5_000)
        val velMedia = (vel + velAnterior) / 2f
        val andou = andando || velAnterior >= 3f
        velAnterior = vel
        val kmReal = if (andou) velMedia * dt / 3_600_000.0 else 0.0
        // O odômetro do painel marca a mais que a velocidade real: o mesmo ajuste de Config. ("igualar ao painel") vale para o km.
        val km = kmReal * (1.0 + br.com.civic.launcher.obd.VelocidadeVeiculo.ajustePct / 100.0)
        v = v.copy(
            fim = agora,
            distanciaKm = v.distanciaKm + km,
            emMovimentoMs = v.emMovimentoMs + if (andou) dt else 0,
            velMaxima = maxOf(v.velMaxima, vel.toInt()),
            rpmMaximo = maxOf(v.rpmMaximo, rpm),
            comObd = v.comObd || comObd,
            marchaLentaMs = v.marchaLentaMs + if (comObd && ligado && !andando) dt else 0,
        )
        // Série da análise de condução: uma amostra a cada ~10 s; passando de 240 pontos, guarda um sim e um não e dobra o passo.
        if (agora - ultimoPonto >= passoSerieMs) {
            ultimoPonto = agora
            val fresco = comObd && agora - ultimaObd < 5_000
            var s = v.serie + PontoViagem(((agora - v.inicio) / 1000).toInt(), vel.toInt(), if (ligado) rpm else -1,
                if (fresco) acelPct ?: -1 else -1, if (fresco) tempMotor ?: -1 else -1, if (fresco) consumoInst?.let { (it * 10).toInt() } ?: -1 else -1)
            if (s.size > 240) { s = s.filterIndexed { i, _ -> i % 2 == 0 }; passoSerieMs *= 2 }
            v = v.copy(serie = s)
        }
        // RPM elevado (4.500 rpm ou mais): conta uma ocorrência por subida, com 10 s entre ocorrências.
        if (rpm >= 4_500) { if (!rpmAltoAtivo && agora - ultimoRpmAlto > 10_000) { v = v.copy(rpmAlto = v.rpmAlto + 1).comEvento(agora, "rpm", "RPM elevado ($rpm rpm)"); ultimoRpmAlto = agora }; rpmAltoAtivo = true }
        else if (rpm < 4_000) rpmAltoAtivo = false
        // Excesso de velocidade: acima do limite (+2 km/h de tolerância) por 5 s seguidos conta uma ocorrência (30 s entre elas);
        // registra a maior velocidade e o tempo total acima do limite, e mostra a faixa com voz.
        val limite = Configuracoes.obter(ctx).limiteVelocidade
        if (limite > 0 && vel > limite + 2) {
            if (acimaDesde == 0L) acimaDesde = agora
            if (excessoAtivo) v = v.copy(excessoMs = v.excessoMs + dt)
            v = v.copy(excessoMaxKmh = maxOf(v.excessoMaxKmh, vel.toInt()))
            if (!excessoAtivo && agora - acimaDesde >= 5_000L && agora - ultimoExcesso > 30_000L) {
                v = v.copy(excessos = v.excessos + 1).comEvento(agora, "excesso", "Excesso de velocidade (${vel.toInt()} km/h, limite $limite)"); ultimoExcesso = agora; excessoAtivo = true
                AlertasMotor.obter(ctx).definirExterna(TipoAlerta.Velocidade, "Reduza a velocidade: o limite configurado é de $limite km/h.")
            }
        } else if (limite == 0 || vel < limite - 5) {
            acimaDesde = 0L; excessoAtivo = false
            AlertasMotor.obter(ctx).definirExterna(TipoAlerta.Velocidade, null)
        }
        // Consumo da viagem (só com OBD): litros = km / (km/l instantâneo).
        val ci = consumoInst
        if (comObd && ci != null && ci > 1f && kmReal > 0) v = v.copy(consKm = v.consKm + kmReal, consLitros = v.consLitros + kmReal / ci)
        ultimaAmostra = agora
        if (andando || ligado) ultimaAtividade = agora
        atual = v
        if (km > 0 && !demonstracao) Veiculo.obter(ctx).somarDistancia(km)
        salvarAtualDepois()
    }

    /** Encerra a viagem atual (automático após 5 min parado/desligado, ou pelo botão). */
    private var avisoViagemPendente: String? = null
    private val enviarAvisoPendente = Runnable { enviarAvisoViagemAgora() }
    private fun enviarAvisoViagemAgora() {
        principal.removeCallbacks(enviarAvisoPendente)
        avisoViagemPendente?.let { Nuvem.obter(ctx).avisar("viagem", it) }
        avisoViagemPendente = null
    }

    /** [adiarAviso]: viagem encerrada em N (pode ser só um semáforo): o aviso do Telegram espera o P ou 90 s, e some se o carro seguir. */
    fun finalizar(simulacao: Boolean = false, rapido: Boolean = false, adiarAviso: Boolean = false) {
        val v0 = (atual ?: return).let { v -> acum?.let { v.copy(sinais = it.resultado().toString()) } ?: v.copy(sinais = SinaisViagem.de(v.sinais.ifEmpty { null }).resultado().toString()) }
        atual = null
        acum = null; ultimoSinal = 0L
        prefs.edit().remove("atual").apply()
        if (v0.distanciaKm < 0.1 && !simulacao) return // manobra na garagem não vira viagem
        if (v0.inicio < 1_767_225_600_000L && !simulacao) return // relógio da multimídia errado (antes de 2026): a viagem não tem data confiável
        val p = runCatching { LocalEstacionamento.obter(ctx).posicaoRecente() }.getOrNull()
        val fLat = p?.latitude ?: v0.latFim; val fLon = p?.longitude ?: v0.lonFim
        var dest = Destino.paraViagem(ctx, v0.inicio, v0.fim)
        if (dest != null && fLat != null && fLon != null) { if (dest.origem != "buscado") Destino.aprender(ctx, dest.nome, fLat, fLon) }
        else if (dest == null && fLat != null && fLon != null) dest = Destino.reconhecer(ctx, fLat, fLon)?.let { Escolha(it, "reconhecido") }
        val v = v0.copy(latFim = fLat, lonFim = fLon, destino = dest?.nome ?: v0.destino, destinoOrigem = dest?.origem ?: v0.destinoOrigem, destinoLat = dest?.lat ?: v0.destinoLat, destinoLon = dest?.lon ?: v0.destinoLon).comEvento(v0.fim, "estacionou", "Estacionou / viagem encerrada")
        historico.add(0, v)
        while (historico.size > 30) historico.removeAt(historico.lastIndex)
        gravarHistorico()
        if (!v.demonstracao) {
            val msg = "🏁 Viagem" + (if (v.destino.isNotEmpty()) " para ${v.destino}" else "") + ": ${resumo(v)}" + (v.resumoConducao()?.let { " · $it" } ?: "")
            if (adiarAviso) { enviarAvisoViagemAgora(); avisoViagemPendente = msg; principal.postDelayed(enviarAvisoPendente, 90_000) }
            else { enviarAvisoViagemAgora(); Nuvem.obter(ctx).avisar("viagem", msg) }
        }
        // Simulação (botão de demonstração do OBD): manda a mesma mensagem, marcada, para conferir o aviso no Telegram.
        else if (simulacao) Nuvem.obter(ctx).avisar("simulacao", "🧪 SIMULAÇÃO\n🏁 Viagem: ${resumo(v)}" + (v.resumoConducao()?.let { " · $it" } ?: ""))
        if (!v.demonstracao || simulacao) enviarParaNuvem(v, rapido)
    }

    // ---------- envio para o banco (Casa Tech) ----------

    /** Resolve os endereços de saída e chegada (se houver internet/Geocoder), guarda na fila e tenta enviar. */
    /** Versão mais recente enviada de cada viagem (início → fim): o envio com endereço não sobrescreve uma versão mais nova. */
    private val versaoEnviada = HashMap<Long, Long>()

    /**
     * Guarda na fila e envia. Rápido (câmbio em P/N, a central vai apagar): vai já sem os endereços e, em seguida, de novo com
     * os endereços (o banco sobrescreve pela mesma viagem). Normal: resolve os endereços antes.
     */
    private fun enviarParaNuvem(v: Viagem, rapido: Boolean = false) {
        versaoEnviada[v.inicio] = v.fim
        if (rapido) enfileirar(montarLinha(v, null, null))
        Thread {
            val le = LocalEstacionamento.obter(ctx)
            // O geocodificador falha às vezes (sem sinal ou limite de uso): tenta de novo até 3 vezes, 15 s depois da anterior.
            fun achar(lat: Double?, lon: Double?): String? {
                if (lat == null || lon == null) return null
                repeat(3) { i ->
                    runCatching { le.endereco(lat, lon) }.getOrNull()?.let { return it }
                    if (i < 2) Thread.sleep(15_000)
                }
                return null
            }
            val eIni = achar(v.latIni, v.lonIni)
            val eFim = achar(v.latFim, v.lonFim)
            if (rapido && eIni == null && eFim == null) return@Thread
            val o = montarLinha(v, eIni, eFim)
            principal.post { if (versaoEnviada[v.inicio] == v.fim) enfileirar(o) }
        }.start()
    }

    private fun enfileirar(o: JSONObject) {
        val fila = BancoLocal.ler(ctx, "viagens_fila_nuvem", prefs, "fila_nuvem")
        fila.put(o); BancoLocal.gravarAgora(ctx, "viagens_fila_nuvem", fila) // grava já, a central pode apagar
        enviarPendentes()
    }

    private fun montarLinha(v: Viagem, eIni: String?, eFim: String?): JSONObject {
        val o = JSONObject().put("inicio", iso(v.inicio)).put("fim", iso(v.fim)).put("distancia_km", Math.round(v.distanciaKm * 100) / 100.0)
            .put("duracao_s", v.duracaoMs / 1000).put("em_movimento_s", v.emMovimentoMs / 1000).put("vel_media", Math.round(v.velMedia * 10) / 10.0)
            .put("vel_max", v.velMaxima).put("frenagens", v.frenagens).put("aceleracoes", v.aceleracoes).put("excessos", v.excessos).put("excesso_max_kmh", v.excessoMaxKmh).put("excesso_s", v.excessoMs / 1000)
            .put("fonte", if (v.comObd) "obd" else "gps").put("simulado", v.demonstracao).put("versao_app", runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?")
        if (v.comObd) { o.put("rpm_max", v.rpmMaximo).put("rpm_alto", v.rpmAlto) }
        v.consumoMedio?.let { o.put("consumo_km_l", Math.round(it * 10) / 10.0) }
        v.nota?.let { o.put("nota", it) }
        if (v.serie.isNotEmpty()) o.put("serie", JSONArray().also { a -> v.serie.forEach { p -> a.put(JSONArray().put(p.t).put(p.vel).put(p.rpm).put(p.acel).put(p.temp).put(p.cons)) } })
        if (v.comObd) o.put("marcha_lenta_s", v.marchaLentaMs / 1000)
        runCatching { JSONObject(v.sinais) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("sinais", it) }
        if (v.eventos.isNotEmpty()) o.put("eventos", JSONArray().also { a -> v.eventos.forEach { e -> a.put(JSONObject().put("em", iso(e.em)).put("tipo", e.tipo).put("texto", e.texto).also { j -> val i = TiposEvento.linhaDoTempo(e.tipo)
            j.put("id", TiposEvento.idEstavel(v.inicio, e.em, e.tipo)).put("tipo_padrao", i.padrao).put("fonte", if (e.tipo in setOf("frenagem", "aceleracao", "rpm", "alerta") && !v.comObd) "gps" else i.fonte).put("confianca", i.confianca) }) } })
        if (v.destino.isNotEmpty()) o.put("destino_informado", v.destino).put("destino_informado_origem", v.destinoOrigem.ifEmpty { "atalho" }).also { j -> v.destinoLat?.let { j.put("destino_informado_lat", it) }; v.destinoLon?.let { j.put("destino_informado_lon", it) } }
        v.latIni?.let { o.put("lat_ini", it) }; v.lonIni?.let { o.put("lon_ini", it) }
        v.latFim?.let { o.put("lat_fim", it) }; v.lonFim?.let { o.put("lon_fim", it) }
        eIni?.let { o.put("endereco_ini", it) }; eFim?.let { o.put("endereco_fim", it) }
        return o
    }

    private var enviando = false

    /** Quantas viagens ainda não subiram para a nuvem. */
    fun viagensPendentes(): Int = runCatching { JSONArray(prefs.getString("fila_nuvem", "[]")).length() }.getOrDefault(0)

    /** Envia as viagens que ainda não subiram (sem internet ficam na fila; chamado também pela telemetria a cada 30 s). */
    fun enviarPendentes() {
        if (enviando) return
        val fila = BancoLocal.ler(ctx, "viagens_fila_nuvem", prefs, "fila_nuvem")
        if (fila.length() == 0) return
        val nuvem = Nuvem.obter(ctx)
        // Mesmos campos em todas as linhas (nulos quando faltam), senão o banco recusa o lote com erro 400.
        val campos = listOf("inicio", "fim", "distancia_km", "duracao_s", "em_movimento_s", "vel_media", "vel_max", "frenagens", "aceleracoes", "excessos", "excesso_max_kmh", "excesso_s",
            "fonte", "simulado", "versao_app", "rpm_max", "rpm_alto", "consumo_km_l", "nota", "lat_ini", "lon_ini", "lat_fim", "lon_fim", "endereco_ini", "endereco_fim", "eventos", "serie", "marcha_lenta_s", "sinais")
        // A mesma viagem pode estar duas vezes (envio rápido e depois com endereço): no lote vai só a última (o banco recusa repetida).
        val porInicio = LinkedHashMap<String, JSONObject>()
        for (i in 0 until fila.length()) fila.getJSONObject(i).let { porInicio.remove(it.optString("inicio")); porInicio[it.optString("inicio")] = it }
        val lote = JSONArray(); porInicio.values.forEach { lote.put(JSONObject(it.toString()).put("dispositivo", nuvem.token).also { o -> campos.forEach { k -> if (!o.has(k)) o.put(k, JSONObject.NULL) } }) }
        val n = fila.length()
        enviando = true
        nuvem.enviarJson("/rest/v1/civic_viagens?on_conflict=dispositivo,inicio", lote.toString(), "resolution=merge-duplicates") { ok ->
            principal.post {
                enviando = false
                if (ok) {
                    val atual2 = BancoLocal.ler(ctx, "viagens_fila_nuvem", prefs, "fila_nuvem")
                    val resto = JSONArray(); for (i in n until atual2.length()) resto.put(atual2.get(i))
                    BancoLocal.gravar(ctx, "viagens_fila_nuvem", resto)
                    if (resto.length() > 0) enviarPendentes()
                }
            }
        }
    }

    private fun iso(ms: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(ms))

    fun limparHistorico() { historico.clear(); gravarHistorico() }

    /** Litros e custo estimados pelo consumo médio real registrado nos abastecimentos. */
    fun estimativa(v: Viagem): Pair<Float, Float>? {
        val veiculo = Veiculo.obter(ctx)
        val consumo = veiculo.consumoMedio() ?: return null
        val litros = (v.distanciaKm / consumo).toFloat()
        val preco = veiculo.abastecimentos.lastOrNull { it.precoEfetivo > 0f }?.precoEfetivo ?: return litros to 0f
        return litros to litros * preco
    }

    fun resumo(v: Viagem): String {
        val br = Locale("pt", "BR")
        val est = estimativa(v)?.let { (l, c) -> " · ~%.1f l".format(br, l) + if (c > 0f) " (R$ %.2f)".format(br, c) else "" } ?: ""
        return "%.1f km em %s · média %.0f km/h · máx. %d km/h".format(br, v.distanciaKm, duracao(v.duracaoMs), v.velMedia, v.velMaxima) + est
    }

    private fun carregar() {
        runCatching {
            val arr = BancoLocal.ler(ctx, "viagens_historico", prefs, "historico")
            for (i in 0 until arr.length()) historico.add(deJson(arr.getJSONObject(i)))
        }
        // Viagem que estava em andamento quando o app foi fechado: continua se foi há pouco, senão encerra.
        prefs.getString("atual", null)?.let { texto ->
            runCatching { deJson(JSONObject(texto)) }.getOrNull()?.let { v ->
                atual = v
                ultimaAmostra = v.fim
                ultimaAtividade = v.fim
                // Estava parada há mais de 5 min quando o app abriu (multimídia desligada à noite): encerra no fim REAL da viagem,
                // em vez de emendar na próxima partida (uma viagem de 13 h com 19 km).
                if (System.currentTimeMillis() - v.fim > 5 * 60_000) principal.post { finalizar() }
            }
        }
    }

    private fun gravarHistorico() {
        val arr = JSONArray()
        historico.forEach { arr.put(paraJson(it)) }
        BancoLocal.gravar(ctx, "viagens_historico", arr)
    }

    private fun paraJson(v: Viagem) = JSONObject().put("ini", v.inicio).put("fim", v.fim).put("km", v.distanciaKm)
        .put("mov", v.emMovimentoMs).put("vmax", v.velMaxima).put("rpm", v.rpmMaximo).put("demo", v.demonstracao)
        .put("exm", v.excessoMaxKmh).put("exs", v.excessoMs)
        .put("fren", v.frenagens).put("acel", v.aceleracoes).put("exc", v.excessos).put("rpma", v.rpmAlto)
        .put("ck", v.consKm).put("cl", v.consLitros).put("obd", v.comObd)
        .put("ml", v.marchaLentaMs).put("sn", v.sinais).put("ps", v.pausaMs).put("dst", v.destino).put("dso", v.destinoOrigem).apply { v.destinoLat?.let { put("dla", it) }; v.destinoLon?.let { put("dlo", it) } }
        .put("sr", JSONArray().also { a -> v.serie.forEach { p -> a.put(JSONArray().put(p.t).put(p.vel).put(p.rpm).put(p.acel).put(p.temp).put(p.cons)) } })
        .put("ev", JSONArray().also { a -> v.eventos.forEach { e -> a.put(JSONObject().put("t", e.em).put("k", e.tipo).put("x", e.texto)) } })
        .apply { v.latIni?.let { put("lai", it) }; v.lonIni?.let { put("loi", it) }; v.latFim?.let { put("laf", it) }; v.lonFim?.let { put("lof", it) } }

    private fun deJson(o: JSONObject) = Viagem(
        o.getLong("ini"), o.getLong("fim"), o.getDouble("km"), o.getLong("mov"), o.getInt("vmax"), o.getInt("rpm"), o.optBoolean("demo"),
        o.optInt("fren"), o.optInt("acel"), o.optInt("exc"), o.optInt("rpma"), o.optInt("exm"), o.optLong("exs"), o.optDouble("ck", 0.0), o.optDouble("cl", 0.0), o.optBoolean("obd"),
        if (o.has("lai")) o.getDouble("lai") else null, if (o.has("loi")) o.getDouble("loi") else null,
        if (o.has("laf")) o.getDouble("laf") else null, if (o.has("lof")) o.getDouble("lof") else null,
        o.optJSONArray("ev")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { EventoViagem(it.getLong("t"), it.getString("k"), it.getString("x")) } } } ?: emptyList(),
        o.optJSONArray("sr")?.let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { p -> PontoViagem(p.getInt(0), p.getInt(1), p.getInt(2), p.getInt(3), p.getInt(4), p.getInt(5)) } } } ?: emptyList(),
        o.optLong("ml", 0L),
        o.optString("sn", ""),
        o.optLong("ps", 0L),
        o.optString("dst", ""),
        o.optString("dso", ""),
        if (o.has("dla")) o.getDouble("dla") else null, if (o.has("dlo")) o.getDouble("dlo") else null,
    )

    companion object {
        fun duracao(ms: Long): String {
            val min = ms / 60_000
            return if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
        }

        @Volatile private var instancia: ComputadorBordo? = null
        fun obter(ctx: Context): ComputadorBordo = instancia ?: synchronized(this) {
            instancia ?: ComputadorBordo(ctx.applicationContext).also { instancia = it }
        }
    }
}
