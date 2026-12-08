package br.com.civic.launcher.obd

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** Luzes-espia que o app tenta ler da rede CAN (experimental: depende do que a tomada OBD do carro deixa passar). */
enum class SinalCan(val rotulo: String) {
    Farol("Farol"), Farolete("Farolete"), SetaEsquerda("Seta esquerda"), SetaDireita("Seta direita"),
    Alerta("Pisca-alerta"), Piloto("Piloto automático"),
    FarolAlto("Farol alto"), Neblina("Farol de neblina"), Freio("Freio"), Cinto("Cinto"), Porta("Porta"),
    MarchaP("Marcha P"), MarchaR("Marcha R"), MarchaN("Marcha N"), MarchaD("Marcha D"), MarchaS("Marcha S"),
    ArCondicionado("Ar-condicionado"),
    Econ("Modo ECON"), Reserva("Reserva de combustível"), VsaOff("Controle de tração (VSA) desligado"),
}

/** Um sinal vale "aceso" quando `(byte[posicao] and mascara) == valor` no quadro de [id]. */
data class RegraCan(val id: String, val posicao: Int, val mascara: Int, val valor: Int) {
    /** Máscara 0 = regra de presença: o sinal está ativo quando esse ID aparece na rede. */
    fun ativo(quadro: IntArray) = mascara == 0 || (quadro.size > posicao && (quadro[posicao] and mascara) == valor)
    val texto: String get() = if (mascara == 0) "ID $id presente" else "ID $id · byte $posicao · máscara %02X = %02X".format(mascara, valor)
}

/** Bits que ficaram sempre iguais com a luz apagada, sempre iguais com ela acesa, e diferentes entre as duas capturas. */
data class CandidatoCan(val regra: RegraCan) {
    val texto: String get() = "ID ${regra.id} · byte ${regra.posicao} · máscara %02X → %02X".format(regra.mascara, regra.valor)
}

object SinaisCan {
    /** Quadros capturados por ID (só o corpo, sem o ID). */
    fun candidatos(base: Map<String, List<IntArray>>, ligado: Map<String, List<IntArray>>): List<CandidatoCan> {
        val achados = ArrayList<CandidatoCan>()
        for ((id, quadrosBase) in base) {
            val quadrosLigado = ligado[id] ?: continue
            val tamanho = minOf(quadrosBase.minOf { it.size }, quadrosLigado.minOf { it.size })
            for (pos in 0 until tamanho) {
                var mascara = 0
                var valor = 0
                for (bit in 0..7) {
                    val m = 1 shl bit
                    val a = quadrosBase.map { it[pos] and m }.distinct()
                    val b = quadrosLigado.map { it[pos] and m }.distinct()
                    if (a.size == 1 && b.size == 1 && a[0] != b[0]) { mascara = mascara or m; valor = valor or b[0] }
                }
                if (mascara != 0) achados += CandidatoCan(RegraCan(id, pos, mascara, valor))
            }
        }
        // Poucos bits mudando = candidato mais provável (contadores e checksums mudam muitos bits).
        return achados.sortedBy { Integer.bitCount(it.regra.mascara) }.take(12)
    }
}

/**
 * Sinais já identificados com certeza neste Civic G9 (2012), conferidos nas capturas filtradas de 30/11/2026 e iguais
 * ao padrão das mensagens da Honda: seta (0x294), luzes, A/C e piloto automático (0x1A6), freio (0x17C), porta (0x405) e
 * câmbio (0x188, byte 3: 01 P, 02 R, 04 N, 08 D). Valem sempre; o aprendizado do teste guiado não os substitui.
 */
object RegrasCivicG9 {
    val regras: Map<SinalCan, RegraCan> = mapOf(
        SinalCan.SetaEsquerda to RegraCan("294", 0, 0x20, 0x20),
        SinalCan.SetaDireita to RegraCan("294", 0, 0x40, 0x40),
        SinalCan.Farolete to RegraCan("1A6", 0, 0x03, 0x01),
        SinalCan.Farol to RegraCan("1A6", 0, 0x02, 0x02),
        SinalCan.ArCondicionado to RegraCan("1A6", 2, 0x40, 0x40),
        SinalCan.Piloto to RegraCan("1A6", 5, 0x80, 0x80),
        SinalCan.Freio to RegraCan("17C", 4, 0x01, 0x01),
        SinalCan.Porta to RegraCan("405", 1, 0x02, 0x02),
        SinalCan.MarchaP to RegraCan("188", 3, 0x0F, 0x01),
        SinalCan.MarchaR to RegraCan("188", 3, 0x0F, 0x02),
        SinalCan.MarchaN to RegraCan("188", 3, 0x0F, 0x04),
        SinalCan.MarchaD to RegraCan("188", 3, 0x0F, 0x08),
    )
    /**
     * Candidatas em teste (aplicadas uma vez; o dono confere ao vivo). Cinto do motorista: na mensagem da porta (0x405, byte 2),
     * o bit 0x04 ficou LIGADO com o cinto desafivelado e DESLIGADO com ele afivelado (capturas de 01/12/2026).
     */
    val candidatas: Map<SinalCan, RegraCan> = mapOf(
        SinalCan.Cinto to RegraCan("405", 2, 0x04, 0x00),
        // Posição S do câmbio: segue o padrão da mensagem 0x188 (byte 3: 01 P, 02 R, 04 N, 08 D, 10 S).
        SinalCan.MarchaS to RegraCan("188", 3, 0x10, 0x10),
    )
    /** Mensagens enviadas devagar (≈1 vez por segundo): a escuta filtrada precisa esperar mais por elas. */
    val lentas = setOf("405", "305")
}

/** Regras escolhidas pelo usuário, guardadas no aparelho. */
class MapaCan private constructor(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("sinais_can", Context.MODE_PRIVATE)
    var regras by mutableStateOf(ler())
        private set

    /** Sinais conferidos pelo dono no teste ao vivo: só estes entram no histórico e encerram a viagem (P/N). */
    var confirmados by mutableStateOf(prefs.getStringSet("confirmados", emptySet())!!.mapNotNull { n -> SinalCan.entries.firstOrNull { it.name == n } }.toSet())
        private set
    /** Sinais que o dono marcou como errados: o aprendizado não os usa de novo até o próximo teste guiado. */
    var errados by mutableStateOf(prefs.getStringSet("errados", emptySet())!!.mapNotNull { n -> SinalCan.entries.firstOrNull { it.name == n } }.toSet())
        private set

    init {
        // Sinais conhecidos do Civic G9: entram (ou substituem uma regra aprendida diferente, que perde a marcação).
        val trocar = PerfilVeiculo.regras.filter { (s, r) -> regras[s] != r }
        if (trocar.isNotEmpty()) {
            regras = regras + trocar
            confirmados = confirmados - trocar.keys; errados = errados - trocar.keys
            gravar(); gravarMarcas()
        }
        // Candidatas (uma vez): entram no lugar de uma regra aprendida ainda não conferida, e a marca de errado anterior sai.
        if (!prefs.getBoolean("candidatas_2", false)) {
            val novas = PerfilVeiculo.candidatas.filter { (s, _) -> s !in confirmados }
            regras = regras + novas
            errados = errados - novas.keys
            gravar(); gravarMarcas()
            prefs.edit().putBoolean("candidatas_2", true).apply()
        }
    }

    fun definir(sinal: SinalCan, regra: RegraCan) { regras = regras + (sinal to regra); gravar() }

    /** Tira a marca de errado (ao refazer o passo, para o aprendizado poder propor uma regra de novo). */
    fun limparErrado(sinal: SinalCan) { if (sinal in errados) { errados = errados - sinal; gravarMarcas() } }
    /** Regras novas do aprendizado: a que mudou perde a confirmação (precisa conferir de novo). */
    fun definirTodas(novas: Map<SinalCan, RegraCan>) {
        // Os sinais conhecidos e as candidatas em uso não são trocados pelo aprendizado.
        val protegidas = PerfilVeiculo.regras.keys + PerfilVeiculo.candidatas.filter { (s, r) -> regras[s] == r }.keys
        val novasUteis = novas.filterKeys { it !in protegidas }
        val mudaram = novasUteis.filter { (s, r) -> regras[s] != r }.keys
        // Regra aprendida antes que o aprendizado não propõe mais (e que ninguém conferiu) sai: era ruído.
        val obsoletas = regras.keys.filter { it !in protegidas && it !in novasUteis && it !in confirmados }.toSet()
        regras = (regras - obsoletas) + novasUteis.filterKeys { it !in errados }
        if (mudaram.isNotEmpty()) { confirmados = confirmados - mudaram; gravarMarcas() }
        gravar()
    }
    /** Resultado do teste ao vivo: confere (passa a valer) ou errado (sai). */
    fun conferir(sinal: SinalCan, ok: Boolean) {
        if (ok) { confirmados = confirmados + sinal; errados = errados - sinal }
        else { confirmados = confirmados - sinal; errados = errados + sinal; if (sinal !in PerfilVeiculo.regras) { regras = regras - sinal; gravar() } }
        gravarMarcas()
    }
    /** Novo teste guiado: começa sem marcas de errado. */
    fun limparErrados() { errados = emptySet(); gravarMarcas() }
    private fun gravarMarcas() { prefs.edit().putStringSet("confirmados", confirmados.map { it.name }.toSet()).putStringSet("errados", errados.map { it.name }.toSet()).apply() }
    fun remover(sinal: SinalCan) { regras = regras - sinal; gravar() }

    private fun gravar() {
        val o = JSONObject()
        regras.forEach { (s, r) -> o.put(s.name, JSONObject().put("id", r.id).put("pos", r.posicao).put("mascara", r.mascara).put("valor", r.valor)) }
        prefs.edit().putString("regras", o.toString()).apply()
    }

    private fun ler(): Map<SinalCan, RegraCan> = runCatching {
        val o = JSONObject(prefs.getString("regras", "{}") ?: "{}")
        SinalCan.entries.mapNotNull { s ->
            o.optJSONObject(s.name)?.let { s to RegraCan(it.getString("id"), it.getInt("pos"), it.getInt("mascara"), it.getInt("valor")) }
        }.toMap()
    }.getOrDefault(emptyMap())

    companion object {
        @Volatile private var instancia: MapaCan? = null
        fun obter(ctx: Context): MapaCan = instancia ?: synchronized(this) { instancia ?: MapaCan(ctx.applicationContext).also { instancia = it } }
    }
}
