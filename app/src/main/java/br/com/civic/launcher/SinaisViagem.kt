package br.com.civic.launcher

import br.com.civic.launcher.obd.DadosObd
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tudo o que o OBD informa durante uma viagem, acumulado para o histórico (vai para a nuvem em civic_viagens.sinais):
 * setas (quantas vezes para cada lado), pisca-alerta, faróis (tempo aceso, vezes do alto, andando sem farol), cinto do
 * motorista (tempo andando sem cinto), porta aberta andando, freio (vezes e tempo), tempo em cada marcha e ré, e os dados
 * do motor (temperaturas, tensão, tanque, carga, acelerador, correção de combustível, códigos de falha que apareceram).
 * Sinais que o carro não informa ficam fora do JSON (em "disponiveis" aparece o que foi lido).
 */
class SinaisViagem(private val j: JSONObject = JSONObject()) {
    // Estado de borda (não vai para o JSON final).
    private var setaEsqEm = 0L; private var setaDirEm = 0L; private var alertaEm = 0L
    private var primeira = 0L
    private var vsaAntes = false
    private var pedalSoma = 0.0; private var pedalN = 0; private var pedalFundoAntes = false
    private var pilotoAntes = false; private var freioAntes = false; private var altoAntes = false; private var marchaAntes: Char? = null; private var portaDesde = 0L; private var portaAvisada = false
    private var cargaSoma = 0.0; private var cargaN = 0; private var acelSoma = 0.0; private var acelN = 0
    private var stftSoma = 0.0; private var stftN = 0; private var ltftSoma = 0.0; private var ltftN = 0

    private fun soma(k: String, v: Long) = j.put(k, j.optLong(k) + v)
    private fun mais1(k: String) = j.put(k, j.optInt(k) + 1)
    private fun max(k: String, v: Number) { if (!j.has(k) || j.getDouble(k) < v.toDouble()) j.put(k, v) }
    private fun min(k: String, v: Number) { if (!j.has(k) || j.getDouble(k) > v.toDouble()) j.put(k, v) }
    private fun disponivel(nome: String) { val a = j.optJSONArray("disponiveis") ?: JSONArray().also { j.put("disponiveis", it) }; if ((0 until a.length()).none { a.getString(it) == nome }) a.put(nome) }

    /** Eventos que merecem entrar na linha do tempo da viagem. */
    class Evento(val tipo: String, val texto: String)

    /** Uma leitura do OBD. dt = tempo desde a anterior (ms). Devolve os eventos novos (pisca-alerta, sem cinto, porta, ré…). */
    fun amostra(d: DadosObd, dt: Long, agora: Long, andando: Boolean, ligado: Boolean): List<Evento> {
        val ev = ArrayList<Evento>()
        // ---- Setas: uma "seta dada" por acionamento (o pisca apaga e acende; 3 s apagado conta como novo acionamento).
        val alerta = d.alerta == true
        if (d.setaEsquerda != null) { disponivel("setas")
            if (d.setaEsquerda && !alerta) { if (agora - setaEsqEm > 3_000) mais1("setas_esquerda"); setaEsqEm = agora } }
        if (d.setaDireita != null) {
            if (d.setaDireita && !alerta) { if (agora - setaDirEm > 3_000) mais1("setas_direita"); setaDirEm = agora } }
        if (d.alerta != null) { disponivel("pisca_alerta")
            if (alerta) { if (agora - alertaEm > 5_000) { mais1("pisca_alerta_vezes"); ev += Evento("pisca_alerta", "Pisca-alerta ligado" + if (andando) " com o carro andando" else "") }; alertaEm = agora; soma("pisca_alerta_ms", dt) } }
        // ---- Faróis
        if (d.farol != null) { disponivel("farol"); if (d.farol) soma("farol_baixo_ms", dt) }
        if (d.farolete != null) { disponivel("lanterna"); if (d.farolete) soma("lanterna_ms", dt) }
        if (d.neblina != null) { disponivel("neblina"); if (d.neblina) soma("neblina_ms", dt) }
        if (d.farolAlto != null) { disponivel("farol_alto"); if (d.farolAlto) { soma("farol_alto_ms", dt); if (!altoAntes) mais1("farol_alto_vezes") }; altoAntes = d.farolAlto }
        if (andando && d.farol == false && d.farolete != true && d.farolAlto != true) soma("andando_sem_farol_ms", dt)
        // ---- Cinto (motorista: o Civic 2012 só informa o do motorista na rede) e porta
        if (d.cinto != null) { disponivel("cinto_motorista")
            if (andando && !d.cinto) { if (j.optLong("sem_cinto_ms") == 0L) ev += Evento("sem_cinto", "Andando sem cinto (motorista)"); soma("sem_cinto_ms", dt) } }
        if (d.porta != null) { disponivel("porta")
            if (d.porta && andando) { portaDesde += dt; if (portaDesde >= 2_000 && !portaAvisada) { portaAvisada = true; mais1("porta_aberta_andando"); ev += Evento("porta", "Porta aberta com o carro andando") } }
            else { portaDesde = 0; if (!d.porta) portaAvisada = false } }
        // ---- Ar-condicionado e piloto automático
        if (d.arCondicionado != null) { disponivel("ar_condicionado"); if (d.arCondicionado) soma("ar_condicionado_ms", dt) }
        if (d.pilotoAutomatico != null) { disponivel("piloto_automatico")
            if (d.pilotoAutomatico) { soma("piloto_automatico_ms", dt); if (!pilotoAntes) mais1("piloto_automatico_vezes") }; pilotoAntes = d.pilotoAutomatico }
        // ---- Modo ECON e VSA (controle de estabilidade)
        if (d.econ != null) { disponivel("econ"); if (d.econ) soma("econ_ms", dt) }
        if (d.vsaOff != null) { disponivel("vsa")
            if (d.vsaOff) { soma("vsa_desligado_ms", dt); if (!vsaAntes) mais1("vsa_desligado_vezes") }; vsaAntes = d.vsaOff }
        // ---- Freio
        if (d.freio != null) { disponivel("freio")
            if (d.freio) { soma("freio_ms", dt); if (!freioAntes) mais1("freadas") }; freioAntes = d.freio }
        // ---- Pedal do acelerador (ao lado do freio): tempo pisado (acima de 5%), pico, média e vezes em que foi fundo (80% ou mais)
        d.pedal?.let { p -> disponivel("pedal")
            if (p > 5) soma("pedal_pisado_ms", dt)
            max("pedal_max_pct", p)
            pedalSoma += p; pedalN++; j.put("pedal_medio_pct", Math.round(pedalSoma / pedalN))
            val fundo = p >= 80
            if (fundo && !pedalFundoAntes) mais1("pedal_fundo_vezes"); pedalFundoAntes = fundo
            // Pisou no pedal e no freio ao mesmo tempo (pé nos dois): sinal de condução brusca ou de erro de pé.
            if (p > 10 && d.freio == true) soma("pedal_e_freio_ms", dt) }
        // ---- Marcha
        d.marcha?.let { m -> disponivel("marcha")
            soma("marcha_${m.lowercaseChar()}_ms", dt)
            if (m == 'R' && marchaAntes != 'R') { mais1("re_vezes") }
            if (marchaAntes != null && m != marchaAntes) mais1("trocas_marcha")
            marchaAntes = m }
        // ---- Motor
        d.tempMotor?.let { max("temp_motor_max", it); if (ligado) min("temp_motor_min", it) }
        d.tempAdmissao?.let { max("temp_admissao_max", it) }
        // A tensão da partida (motor de arranque) cai para ~10 V: só conta depois de 20 s de motor ligado.
        if (primeira == 0L) primeira = agora
        d.tensao?.let { if (ligado && agora - primeira > 20_000) { min("tensao_min_ligado", it); max("tensao_max", it) } }
        d.nivelCombustivel?.let { if (!j.has("tanque_inicio_pct")) j.put("tanque_inicio_pct", it); j.put("tanque_fim_pct", it) }
        d.carga?.let { cargaSoma += it; cargaN++; j.put("carga_media_pct", Math.round(cargaSoma / cargaN)) }
        d.acelerador?.let { acelSoma += it; acelN++; j.put("acelerador_medio_pct", Math.round(acelSoma / acelN)); max("acelerador_max_pct", it) }
        d.stft?.let { stftSoma += it; stftN++; j.put("stft_medio", Math.round(stftSoma / stftN * 10) / 10.0) }
        d.ltft?.let { ltftSoma += it; ltftN++; j.put("ltft_medio", Math.round(ltftSoma / ltftN * 10) / 10.0) }
        d.map?.let { max("map_max_kpa", it) }
        (d.codigos + d.codigosPendentes).forEach { c ->
            val a = j.optJSONArray("codigos_falha") ?: JSONArray().also { j.put("codigos_falha", it) }
            if ((0 until a.length()).none { a.getString(it) == c }) { a.put(c); ev += Evento("falha", "Código de falha: $c") }
        }
        if (d.luzMotor) j.put("luz_injecao", true)
        return ev
    }

    /** JSON final: tempos em segundos. */
    fun resultado(): JSONObject {
        val r = JSONObject(j.toString())
        for (k in j.keys().asSequence().toList()) if (k.endsWith("_ms")) { r.remove(k); r.put(k.removeSuffix("_ms").removeSuffix("_s") + "_s", j.getLong(k) / 1000) }
        return r
    }

    fun estado(): String = j.toString()

    companion object {
        /**
         * Carrega o acumulado. O JSON final guarda os tempos em segundos (*_s) e o acumulador trabalha em milissegundos (*_ms):
         * ao retomar uma viagem, converte de volta, senão o tempo anterior era perdido (e sobrescrito pelo do último trecho).
         */
        fun de(texto: String?): SinaisViagem {
            val j = runCatching { JSONObject(texto ?: "{}") }.getOrDefault(JSONObject())
            for (k in j.keys().asSequence().toList()) {
                if (k.endsWith("_s") && !k.endsWith("_ms")) { val v = j.optLong(k); j.remove(k); j.put(k.removeSuffix("_s") + "_ms", v * 1000) }
            }
            return SinaisViagem(j)
        }
    }
}
