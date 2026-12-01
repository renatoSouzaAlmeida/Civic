package br.com.civic.launcher

import android.content.Context
import android.os.SystemClock

/**
 * Detecta abastecimento pelo nível do tanque (PID 012F do OBD): o nível só desce com o uso, então uma subida
 * firme (10 pontos percentuais ou mais) significa que o tanque foi abastecido. Compara a mediana das últimas
 * 5 leituras (o combustível balança na estrada) com o último nível estável, e cadastra o abastecimento na hora:
 * gasolina, tanque cheio, litros estimados pela capacidade do tanque. O valor pago é informado depois.
 * Só funciona se o carro informar o nível do tanque pelo OBD.
 */
class AbastecimentoAuto private constructor(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("abastecimento_auto", Context.MODE_PRIVATE)
    private var base: Float? = if (prefs.contains("base")) prefs.getFloat("base", 0f) else null
    private val leituras = ArrayDeque<Int>()
    private var ultimaLeitura = 0L

    /**
     * A cada leitura do OBD. [nivel] é a % do tanque (nulo = o carro não informa).
     * O sensor do tanque oscila muito com o carro parado (rampa, motor recém-ligado: leituras de 75% a 94% no mesmo
     * tanque, que viravam "abastecimentos" falsos). Por isso: só leituras com o carro ANDANDO contam; a subida vira um
     * candidato, e o abastecimento só é registrado se o nível continuar alto depois de 3 km rodados.
     */
    fun amostra(nivel: Int?, rpm: Int?, demonstracao: Boolean, velocidade: Int? = null) {
        if (demonstracao || nivel == null || (rpm ?: 0) <= 400) return
        if ((velocidade ?: 0) < 15) return // parado ou manobrando: leitura não confiável
        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimaLeitura < 8_000) return // uma leitura a cada 8 s, no mínimo
        ultimaLeitura = agora
        leituras.addLast(nivel)
        if (leituras.size > 9) leituras.removeFirst()
        if (leituras.size < 9) return
        val mediana = leituras.sorted()[4]
        val v = Veiculo.obter(ctx)
        // Candidato pendente: confirma depois de 3 km ainda alto; cancela se o nível voltou para perto do anterior.
        if (prefs.contains("cand_antes")) {
            val cAntes = prefs.getInt("cand_antes", 0); val cDepois = prefs.getInt("cand_depois", 0)
            val cKm = prefs.getFloat("cand_km", 0f)
            when {
                mediana <= cAntes + 5 -> limparCandidato()
                v.kmAtual - cKm >= 3f && mediana >= cDepois - 5 -> { registrar(cAntes, cDepois); limparCandidato(); leituras.clear() }
            }
        } else {
            val antes = base
            if (antes != null && mediana - antes >= SUBIDA_MINIMA) {
                prefs.edit().putInt("cand_antes", antes.toInt()).putInt("cand_depois", mediana).putFloat("cand_km", v.kmAtual.toFloat()).apply()
            }
        }
        base = mediana.toFloat()
        prefs.edit().putFloat("base", mediana.toFloat()).apply()
    }

    private fun limparCandidato() { prefs.edit().remove("cand_antes").remove("cand_depois").remove("cand_km").apply() }

    private fun registrar(antes: Int, depois: Int) {
        val agoraMs = System.currentTimeMillis()
        if (agoraMs - prefs.getLong("ultimo", 0L) < 10 * 60_000L) return // o mesmo abastecimento não vira dois
        prefs.edit().putLong("ultimo", agoraMs).apply()
        val v = Veiculo.obter(ctx)
        val litros = (depois - antes) / 100f * Configuracoes.obter(ctx).capacidadeEfetiva
        v.adicionarAutomatico(
            Abastecimento(
                id = agoraMs, data = agoraMs, km = v.kmAtual, litros = litros, precoLitro = 0f,
                combustivel = Combustivel.Gasolina, tanqueCheio = true,
                automatico = true, nivelAntes = antes, nivelDepois = depois,
            )
        )
    }

    companion object {
        private const val SUBIDA_MINIMA = 12
        @Volatile private var instancia: AbastecimentoAuto? = null
        fun obter(ctx: Context): AbastecimentoAuto = instancia ?: synchronized(this) {
            instancia ?: AbastecimentoAuto(ctx.applicationContext).also { instancia = it }
        }
    }
}
