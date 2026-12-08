package br.com.civic.launcher.obd

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.civic.launcher.FilaRelatorios
import br.com.civic.launcher.Nuvem
import org.json.JSONArray
import org.json.JSONObject

/** Uma linha da varredura: o que foi perguntado ao carro, a resposta bruta e o valor traduzido (quando conhecido). */
data class LinhaVarredura(val codigo: String, val nome: String, val bruto: String, val valor: String?)

/** Um passo do teste guiado: o que o motorista faz enquanto o app escuta o CAN por 5 s. */
enum class PassoAnalise(val chave: String, val rotulo: String, val instrucao: String) {
    Base("base", "Base", "Tudo desligado (setas, faróis, freio solto) e alavanca em P."),
    SetaEsquerda("seta_esquerda", "Seta esquerda", "Ligue a seta para a ESQUERDA e deixe piscando."),
    SetaDireita("seta_direita", "Seta direita", "Ligue a seta para a DIREITA e deixe piscando."),
    Alerta("alerta", "Pisca-alerta", "Ligue o pisca-alerta."),
    Farolete("farolete", "Lanterna", "Gire o anel de luzes para a LANTERNA (primeira posição) e pare ali."),
    FarolBaixo("farol_baixo", "Farol baixo", "Gire o anel de luzes até o FAROL BAIXO (passa pela lanterna)."),
    BaseFarol("base_farol", "Base com farol", "Deixe o FAROL BAIXO LIGADO (posição automático ou farol) e a alavanca em P, SEM o farol alto, e capture."),
    FarolAlto("farol_alto", "Farol alto", "Com o MESMO farol baixo ligado, ligue só o FAROL ALTO (luz azul no painel) e capture."),
    Neblina("neblina", "Farol de neblina", "Com o FAROL BAIXO ligado, gire o outro anel para o FAROL DE NEBLINA (luz de neblina no painel)."),
    Freio("freio", "Freio", "Pise e segure o pedal do freio (alavanca em P)."),
    MarchaR("marcha_r", "Marcha R", "Com o pé no freio, coloque em R (ré)."),
    MarchaN("marcha_n", "Marcha N", "Com o pé no freio, coloque em N (neutro)."),
    MarchaD("marcha_d", "Marcha D", "Com o pé no freio, coloque em D."),
    MarchaS("marcha_s", "Marcha S", "Pé no freio: passe por P, R, N e D (o S só se alcança de D, sem capturar nesses) e, parado em D, vá para S. Capture SÓ quando a alavanca estiver no S."),
    MarchaP("marcha_p", "Volta ao P", "Com o pé no freio, volte para P."),
    Porta("porta", "Porta aberta", "Abra a porta do motorista."),
    Cinto("cinto", "Cinto", "Afivele o cinto do motorista."),
    ArLigado("ar_ligado", "A/C ligado", "Motor ligado: ligue o ar-condicionado (luz do botão A/C acesa)."),
    ArDesligado("ar_desligado", "A/C desligado", "Motor ligado: desligue o ar-condicionado (luz do botão A/C apagada; a ventilação pode ficar)."),
    EconLigado("econ_ligado", "ECON ligado", "Ligue o modo ECON (botão da folha): a luz verde ECON acende no painel. Capture e depois desligue de novo."),
    EconDesligado("econ_desligado", "ECON desligado", "Deixe o modo ECON DESLIGADO (luz verde apagada) e capture."),
    VsaAtivo("vsa_ativo", "VSA ativo", "Deixe o VSA ATIVO (normal, sem a luz VSA OFF no painel) e capture."),
    VsaDesligado("vsa_desligado", "VSA desligado", "Segure o botão VSA OFF até acender a luz VSA OFF no painel e capture. Depois aperte de novo para religar."),
    Cruzeiro("cruzeiro", "Piloto automático", "Aperte o botão principal do piloto automático (CRUISE MAIN): a luz CRUISE acende no painel."),
    Reserva("reserva", "Reserva de combustível", "SÓ quando o carro avisar que entrou na reserva (os 2 pontinhos no marcador e o aviso de baixo combustível acesos): capture. Não dá para provocar; faça na hora em que acontecer, com o motor ligado e em P."),
}

/**
 * Análise do adaptador OBD: descobre tudo o que o carro informa pela tomada.
 * 1) Varredura: PIDs padrão suportados (modo 01, incluindo marcha 01A4 e hodômetro 01A6), VIN e módulos (modo 09) e dados do adaptador.
 * 2) Teste guiado: em cada passo (seta, farol, marcha…) o app escuta o CAN e compara com a base, mostrando quais bytes mudaram.
 * O relatório vai para a nuvem (tabela civic_relatorios) para análise.
 */
class AnaliseAdaptador private constructor(private val ctx: Context) {
    var ocupado by mutableStateOf(false)
    var situacao by mutableStateOf<String?>(null)
    var varredura by mutableStateOf<List<LinhaVarredura>>(emptyList())
    var varreduraEm by mutableStateOf(0L)
    /** Por passo: ID CAN → para cada byte, os valores vistos. */
    val capturas = mutableStateMapOf<PassoAnalise, Map<String, List<Set<Int>>>>()
    var enviadoEm by mutableStateOf(0L)
    /** Última mudança nas capturas (para saber se há algo ainda não salvo na nuvem). */
    var alteradoEm by mutableStateOf(0L)
        private set
    /** Confirmação lida de volta da nuvem: "relatório nº X às HH:mm". Null = ainda não confirmado. */
    var confirmacaoNuvem by mutableStateOf<String?>(null)
        private set
    var salvando by mutableStateOf(false)
        private set
    val pendente: Boolean get() = (varredura.isNotEmpty() || capturas.isNotEmpty()) && alteradoEm > enviadoEm

    private val prefs = ctx.getSharedPreferences("analise_adaptador", Context.MODE_PRIVATE)
    private val principal = android.os.Handler(android.os.Looper.getMainLooper())
    private val envioAutomatico = Runnable { enviar(automatico = true) }

    /** Sinais aprendidos do teste guiado (seta, farol, cinto, marcha…), já em uso pelo leitor. */
    var aprendidos by mutableStateOf<Map<SinalCan, RegraCan>>(emptyMap())
        private set

    init {
        carregar(); aprender(); FilaRelatorios.contar(ctx)
        // O que ficou guardado sem internet acaba de subir: a análise confere no banco.
        FilaRelatorios.aoEnviar = { tipo ->
            if (tipo == "analise_adaptador") principal.post { enviadoEm = maxOf(alteradoEm, System.currentTimeMillis()); prefs.edit().putLong("enviado_em", enviadoEm).apply(); verificarNaNuvem() }
        }
    }

    /** Guarda a varredura (em disco também) e agenda o envio automático. */
    fun guardarVarredura(linhas: List<LinhaVarredura>) { varredura = linhas; varreduraEm = System.currentTimeMillis(); salvar() }

    /** Guarda a captura de um passo (em disco também: uma atualização ou o desligar do carro não apagam) e agenda o envio. */
    fun guardarCaptura(passo: PassoAnalise, resumo: Map<String, List<Set<Int>>>) { capturas[passo] = resumo; aprender(); salvar() }


    /** Refaz o aprendizado com as capturas atuais e passa as regras para o leitor do OBD. */
    fun aprender() {
        val novas = runCatching { AprendizadoCan.aprender(capturas.toMap()) }.getOrDefault(emptyMap())
        aprendidos = novas
        MapaCan.obter(ctx).definirTodas(novas)
    }

    private fun salvar() {
        alteradoEm = System.currentTimeMillis()
        runCatching { prefs.edit().putString("relatorio", relatorio().toString()).putLong("alterado_em", alteradoEm).apply() }
        // Envio automático 20 s depois da última captura (o dono não precisa lembrar de tocar em Enviar).
        principal.removeCallbacks(envioAutomatico)
        principal.postDelayed(envioAutomatico, 20_000)
    }

    private fun carregar() = runCatching {
        alteradoEm = prefs.getLong("alterado_em", 0L); enviadoEm = prefs.getLong("enviado_em", 0L); confirmacaoNuvem = prefs.getString("confirmacao", null)
        val j = JSONObject(prefs.getString("relatorio", null) ?: return@runCatching)
        val v = j.optJSONArray("varredura")
        if (v != null) varredura = List(v.length()) { i -> v.getJSONObject(i).let { o ->
            LinhaVarredura(o.optString("codigo"), o.optString("nome"), o.optString("bruto"), if (o.isNull("valor")) null else o.optString("valor"))
        } }
        varreduraEm = j.optLong("gerado_em")
        val c = j.optJSONObject("capturas") ?: return@runCatching
        for (passo in PassoAnalise.entries) {
            val o = c.optJSONObject(passo.chave) ?: continue
            val m = HashMap<String, List<Set<Int>>>()
            for (id in o.keys()) {
                val bytes = o.getJSONArray(id)
                m[id] = List(bytes.length()) { b -> bytes.getJSONArray(b).let { arr -> List(arr.length()) { k -> arr.getInt(k) }.toSet() } }
            }
            capturas[passo] = m
        }
    }

    /** Resume os quadros de uma captura: por ID, os valores distintos de cada byte (no máximo 32 por byte). */
    fun resumir(quadros: Map<String, List<IntArray>>): Map<String, List<Set<Int>>> = quadros.mapValues { (_, lista) ->
        val n = lista.maxOfOrNull { it.size } ?: 0
        List(n) { i -> lista.mapNotNull { it.getOrNull(i) }.toSortedSet().take(32).toSet() }
    }

    /** O que mudou num passo em relação à base: "ID byte: base → passo". IDs novos ou que sumiram também aparecem. */
    fun diferencas(passo: PassoAnalise): List<String> {
        val base = capturas[PassoAnalise.Base] ?: return emptyList()
        val p = capturas[passo] ?: return emptyList()
        val saida = ArrayList<String>()
        for (id in (base.keys + p.keys).sorted()) {
            val b = base[id]; val q = p[id]
            if (b == null) { saida += "ID $id apareceu"; continue }
            if (q == null) { saida += "ID $id sumiu"; continue }
            for (i in 0 until maxOf(b.size, q.size)) {
                val vb = b.getOrNull(i) ?: emptySet(); val vq = q.getOrNull(i) ?: emptySet()
                if (vb == vq) continue
                // Byte que já varia muito na base (contador, checksum) não ajuda: ignora.
                if (vb.size > 6 && vq.size > 6) continue
                saida += "ID $id byte $i: ${hex(vb)} → ${hex(vq)}"
            }
        }
        return saida
    }

    private fun hex(s: Set<Int>) = if (s.isEmpty()) "—" else s.take(6).joinToString("/") { "%02X".format(it) } + if (s.size > 6) "…(${s.size})" else ""

    fun relatorio(): JSONObject {
        val j = JSONObject().put("gerado_em", System.currentTimeMillis())
        j.put("varredura", JSONArray().apply {
            varredura.forEach { put(JSONObject().put("codigo", it.codigo).put("nome", it.nome).put("bruto", it.bruto).put("valor", it.valor ?: JSONObject.NULL)) }
        })
        val cap = JSONObject()
        capturas.forEach { (passo, ids) ->
            val o = JSONObject()
            ids.forEach { (id, bytes) -> o.put(id, JSONArray().apply { bytes.forEach { put(JSONArray(it.sorted())) } }) }
            cap.put(passo.chave, o)
        }
        j.put("capturas", cap)
        j.put("registro_conexao", JSONArray(ObdMonitor.obter(ctx).registroConexao.toList()))
        j.put("sinais_aprendidos", JSONObject().apply { aprendidos.forEach { (s, r) -> put(s.name, r.texto) } })
        MapaCan.obter(ctx).let { m -> j.put("sinais_confirmados", JSONArray(m.confirmados.map { it.name })).put("sinais_errados", JSONArray(m.errados.map { it.name })) }
        j.put("diferencas", JSONObject().apply { PassoAnalise.entries.drop(1).forEach { p -> if (capturas[p] != null) put(p.chave, JSONArray(diferencas(p))) } })
        return j
    }

    fun enviar(automatico: Boolean = false) {
        if (varredura.isEmpty() && capturas.isEmpty()) { if (!automatico) situacao = "Nada para enviar ainda: rode a varredura ou um passo do teste."; return }
        if (automatico && ocupado) { principal.postDelayed(envioAutomatico, 20_000); return }
        situacao = if (automatico) "Enviando o relatório sozinho para a nuvem…" else "Enviando relatório para a nuvem…"
        val versao = alteradoEm
        salvando = true
        FilaRelatorios.enfileirar(ctx, "analise_adaptador", relatorio()) { subiu ->
            if (!subiu) { salvando = false; situacao = "Sem internet agora: o relatório ficou guardado no aparelho e sobe sozinho quando houver conexão."; return@enfileirar }
            enviadoEm = maxOf(versao, System.currentTimeMillis())
            prefs.edit().putLong("enviado_em", enviadoEm).apply()
            verificarNaNuvem()
        }
    }

    /** Botão "Salvar na nuvem": envia e confere lendo de volta do banco. */
    fun salvarNaNuvem() {
        if (varredura.isEmpty() && capturas.isEmpty()) { situacao = "Nada para salvar ainda: faça a varredura ou um passo do teste."; return }
        enviar()
    }

    /** Lê do banco o último relatório deste aparelho, para confirmar que ele está lá de fato. */
    fun verificarNaNuvem() {
        salvando = true
        Nuvem.obter(ctx).consultarJson("/rest/v1/civic_relatorios?select=id,criado_em&tipo=eq.analise_adaptador&order=criado_em.desc&limit=1") { txt ->
            salvando = false
            val o = runCatching { JSONArray(txt).getJSONObject(0) }.getOrNull()
            if (o == null) { situacao = "Enviado, mas não consegui confirmar na nuvem agora (sem internet?). Toque em Salvar de novo."; return@consultarJson }
            val hora = runCatching {
                val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                java.text.SimpleDateFormat("dd/MM 'às' HH:mm", java.util.Locale("pt", "BR")).format(f.parse(o.getString("criado_em").take(19))!!)
            }.getOrDefault("")
            confirmacaoNuvem = "relatório nº ${o.getLong("id")} de $hora"
            prefs.edit().putString("confirmacao", confirmacaoNuvem).apply()
            situacao = "✓ Confirmado na nuvem: $confirmacaoNuvem."
        }
    }

    /**
     * Um sinal foi marcado como certo ou errado: envia na hora o resultado das conferências (vale mesmo sem capturas
     * no aparelho, por exemplo depois de Limpar) e agenda o relatório completo.
     */
    fun registrarConferencia() {
        val m = MapaCan.obter(ctx)
        val dados = JSONObject().put("gerado_em", System.currentTimeMillis())
            .put("certos", JSONArray(m.confirmados.map { it.name })).put("errados", JSONArray(m.errados.map { it.name }))
            .put("regras", JSONObject().apply { m.regras.forEach { (s, r) -> put(s.name, r.texto) } })
        enviarRelatorio("sinais_conferidos", dados) { ok -> situacao = if (ok) "Resultado do teste salvo na nuvem." else "Resultado guardado no aparelho; vai para a nuvem quando houver internet." }
        if (varredura.isNotEmpty() || capturas.isNotEmpty()) { principal.removeCallbacks(envioAutomatico); principal.postDelayed(envioAutomatico, 20_000) }
    }

    /** Envia o registro da conexão (feito sozinho quando o adaptador falha várias vezes seguidas). */
    fun enviarConexao(registro: List<String>, aoTerminar: (Boolean) -> Unit = {}) =
        enviarRelatorio("conexao_obd", JSONObject().put("registro", JSONArray(registro)).put("gerado_em", System.currentTimeMillis()), aoTerminar)

    /** Grava um relatório qualquer em civic_relatorios. */
    fun enviarRelatorio(tipo: String, dados: JSONObject, aoTerminar: (Boolean) -> Unit = {}) {
        // Vai para a fila do aparelho: sem internet (garagem) fica guardado e sobe sozinho quando houver conexão.
        FilaRelatorios.enfileirar(ctx, tipo, dados, aoTerminar)
    }

    fun limpar() { MapaCan.obter(ctx).limparErrados(); varredura = emptyList(); capturas.clear(); situacao = "Teste limpo: pode começar pela Base."; enviadoEm = 0L; alteradoEm = 0L; confirmacaoNuvem = null; prefs.edit().clear().apply(); principal.removeCallbacks(envioAutomatico) }

    companion object {
        @Volatile private var instancia: AnaliseAdaptador? = null
        fun obter(ctx: Context): AnaliseAdaptador = instancia ?: synchronized(this) {
            instancia ?: AnaliseAdaptador(ctx.applicationContext).also { instancia = it }
        }

        /** Nomes dos PIDs do modo 01 que interessam (o resto aparece como "PID xx"). */
        val NOMES = mapOf(
            0x01 to "Monitores / luz de injeção", 0x03 to "Sistema de combustível", 0x04 to "Carga do motor", 0x05 to "Temp. do motor",
            0x06 to "Correção curta B1", 0x07 to "Correção longa B1", 0x0B to "Pressão do coletor", 0x0C to "Rotação", 0x0D to "Velocidade",
            0x0E to "Avanço da ignição", 0x0F to "Temp. de admissão", 0x10 to "MAF (vazão de ar)", 0x11 to "Acelerador",
            0x13 to "Sondas presentes", 0x14 to "Sonda 1", 0x15 to "Sonda 2", 0x1C to "Norma OBD", 0x1F to "Tempo desde a partida",
            0x21 to "Km com luz de injeção", 0x2E to "Purga EVAP", 0x2F to "Nível do tanque", 0x30 to "Aquecimentos desde apagar",
            0x31 to "Km desde apagar códigos", 0x33 to "Pressão barométrica", 0x34 to "Sonda larga 1", 0x3C to "Temp. do catalisador",
            0x42 to "Tensão do módulo", 0x43 to "Carga absoluta", 0x44 to "Lambda comandado", 0x45 to "Acelerador relativo",
            0x46 to "Temp. ambiente", 0x47 to "Acelerador B", 0x49 to "Pedal D", 0x4A to "Pedal E", 0x4C to "Borboleta comandada",
            0x51 to "Tipo de combustível", 0x52 to "% de etanol", 0x5A to "Pedal relativo", 0x5C to "Temp. do óleo",
            0x5E to "Vazão de combustível", 0x61 to "Torque pedido", 0x62 to "Torque real", 0x63 to "Torque de referência",
            0xA4 to "Marcha atual (câmbio)", 0xA6 to "Hodômetro",
        )

        /** Traduz os PIDs mais úteis. Null = só o bruto. */
        fun traduzir(pid: Int, b: IntArray): String? {
            fun u16() = if (b.size >= 2) b[0] * 256 + b[1] else null
            val a = b.getOrNull(0) ?: return null
            return when (pid) {
                0x04, 0x11, 0x2F, 0x45, 0x47, 0x49, 0x4A, 0x4C, 0x52, 0x5A -> "%.0f %%".format(a * 100 / 255.0)
                0x05, 0x0F, 0x46, 0x5C -> "${a - 40} °C"
                0x0C -> u16()?.let { "${it / 4} rpm" }
                0x0D -> "$a km/h"
                0x0B, 0x33 -> "$a kPa"
                0x10 -> u16()?.let { "%.2f g/s".format(it / 100.0) }
                0x1F -> u16()?.let { "$it s" }
                0x21, 0x31 -> u16()?.let { "$it km" }
                0x42 -> u16()?.let { "%.2f V".format(it / 1000.0) }
                0x51 -> when (a) { 1 -> "Gasolina"; 2 -> "Metanol"; 3 -> "Etanol"; 4 -> "Diesel"; 5 -> "GLP"; 6 -> "GNV"; 8 -> "Elétrico"; 9 -> "Flex rodando com gasolina"; 10 -> "Flex rodando com metanol"; 11 -> "Flex rodando com etanol"; else -> "código $a" }
                0x1C -> when (a) { 1 -> "OBD-II (EUA)"; 3 -> "OBD + OBD-II"; 6 -> "EOBD"; 7 -> "EOBD + OBD-II"; 28 -> "OBD Brasil (OBDBr-1)"; 29 -> "OBD Brasil (OBDBr-2)"; else -> "código $a" }
                0x61, 0x62 -> "${a - 125} %"
                0x63 -> u16()?.let { "$it Nm" }
                0xA4 -> if (b.size >= 4) {
                    // A bit 1 = marcha informada; B bits 7-4 = marcha (0 = neutro/P); C,D = relação ×1000.
                    val marcha = (b[1] shr 4) and 0x0F
                    val rel = (b[2] * 256 + b[3]) / 1000.0
                    "marcha $marcha · relação %.3f%s".format(rel, if (a and 0x02 == 0) " (sem marcha informada)" else "")
                } else null
                0xA6 -> if (b.size >= 4) "%.1f km".format(((b[0].toLong() shl 24) or (b[1].toLong() shl 16) or (b[2].toLong() shl 8) or b[3].toLong()) / 10.0) else null
                else -> null
            }
        }
    }
}
