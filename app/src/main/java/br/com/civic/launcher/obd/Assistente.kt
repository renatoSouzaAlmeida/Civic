package br.com.civic.launcher.obd

import android.content.Context
import br.com.civic.launcher.Nuvem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Assistente mecânico: junta o que o app sabe do carro (falhas com descrição, mapa de saúde fora do normal, qualidade dos dados)
 * e pede à função `civic-assistente` (IA) uma explicação NÃO prescritiva. A IA explica; nunca comanda o carro nem dá diagnóstico
 * definitivo. Sem internet ou sem a chave da IA na nuvem, o app mostra só a explicação local (descrição dos códigos e estado dos subsistemas).
 */
object Assistente {
    /** O contexto que vai para a IA: só dados do carro, sem posição, nome ou qualquer dado pessoal. */
    fun contexto(ctx: Context, obd: ObdMonitor): JSONObject {
        val d = obd.dados
        val agora = System.currentTimeMillis()
        val falhas = JSONArray().also { a ->
            (d.codigos.map { it to "confirmado" } + d.codigosPendentes.map { it to "pendente" }).forEach { (c, tipo) ->
                val i = CodigosFalha.info(c)
                a.put(JSONObject().put("codigo", c).put("tipo", tipo).put("descricao", i.descricao).put("gravidade", i.gravidade.name))
            }
        }
        val saude = JSONArray().also { a ->
            MapaSaude.montar(ctx, obd, agora).filter { it.nivel != NivelSaude.Ok }.forEach {
                a.put(JSONObject().put("subsistema", it.nome).put("estado", it.nivel.rotulo).put("observado", it.observado).put("fonte", it.fonte).put("confianca", it.confianca).put("idade", it.idade ?: JSONObject.NULL))
            }
        }
        val leituras = JSONArray().also { a ->
            obd.leituras(agora).filter { it.valor != null }.forEach {
                a.put(JSONObject().put("campo", it.campo).put("valor", it.valor).put("unidade", it.unidade).put("estado", it.estado.rotulo))
            }
        }
        return JSONObject().put("falhas", falhas).put("luz_injecao", d.luzMotor).put("fora_do_normal", saude).put("leituras", leituras)
            .put("km_desde_apagar_codigos", d.kmDesdeApagar ?: JSONObject.NULL)
            .put("monitores_pendentes", JSONArray(d.monitoresPendentes))
    }

    /** Explicação local, sem internet nem IA: o que o app já sabe, com a mesma ressalva. */
    fun explicacaoLocal(ctx: Context, obd: ObdMonitor): String {
        val d = obd.dados
        val linhas = mutableListOf<String>()
        (d.codigos.map { it to "confirmado" } + d.codigosPendentes.map { it to "pendente" }).forEach { (c, tipo) ->
            val i = CodigosFalha.info(c)
            linhas += "• $c ($tipo, ${i.gravidade.name.lowercase()}): ${i.descricao}"
        }
        if (d.luzMotor) linhas += "• A luz de injeção está acesa: vale levar à oficina para ler os códigos e verificar."
        MapaSaude.montar(ctx, obd).filter { it.nivel == NivelSaude.Atencao || it.nivel == NivelSaude.Alerta }.forEach {
            linhas += "• ${it.nome} (${it.nivel.rotulo}): ${it.observado} — fonte ${it.fonte}, confiança ${it.confianca}."
        }
        if (linhas.isEmpty()) linhas += "Nada fora do normal nos dados disponíveis. Subsistemas \"Sem dados\" não significam \"normal\": veja Diagnóstico > Saúde."
        return linhas.joinToString("\n") + "\n\nÉ indício, não diagnóstico: confirme na oficina."
    }

    /** Pergunta à IA. [aoTerminar] recebe (texto, veioDaIa, motivoSeNao). */
    fun perguntar(ctx: Context, obd: ObdMonitor, pergunta: String, aoTerminar: (String, Boolean, String?) -> Unit) {
        val corpo = JSONObject().put("pergunta", pergunta).put("contexto", contexto(ctx, obd)).toString()
        Nuvem.obter(ctx).perguntarAssistente(corpo) { status, texto ->
            val j = runCatching { JSONObject(texto) }.getOrNull()
            when {
                status == 200 && j?.optString("resposta").orEmpty().isNotBlank() -> aoTerminar(j!!.getString("resposta"), true, null)
                status == -1 -> aoTerminar(explicacaoLocal(ctx, obd), false, "Sem internet: mostrando só a explicação local.")
                status == 503 -> aoTerminar(explicacaoLocal(ctx, obd), false, "A IA ainda não foi ligada na nuvem (falta a chave): mostrando só a explicação local.")
                status == 429 -> aoTerminar(explicacaoLocal(ctx, obd), false, "Limite de perguntas de hoje atingido: mostrando só a explicação local.")
                else -> aoTerminar(explicacaoLocal(ctx, obd), false, "A IA não respondeu agora: mostrando só a explicação local.")
            }
        }
    }
}
