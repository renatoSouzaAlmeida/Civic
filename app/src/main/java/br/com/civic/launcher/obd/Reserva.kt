package br.com.civic.launcher.obd

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.civic.launcher.Nuvem
import br.com.civic.launcher.Voz

/**
 * Reserva de combustível. Duas fontes, nesta ordem:
 * 1) o aviso do próprio carro (os 2 pontinhos e a luz no painel), lido da rede CAN depois que o teste guiado aprendeu o sinal;
 * 2) o nível do tanque pelo OBD (PID 012F), se o carro informar: abaixo de [LIMITE_NIVEL] % de forma estável.
 * Só vira "reserva" depois de ficar assim por 10 s (evita o balanço do combustível). Avisa uma vez por episódio
 * (voz, Telegram e o sino) e volta ao normal quando o aviso apaga ou o nível sobe (abastecimento).
 */
class Reserva private constructor(private val ctx: Context) {
    var ativa by mutableStateOf(false)
        private set
    /** De onde veio a conclusão: "aviso do carro" ou "nível do tanque (xx%)". */
    var origem by mutableStateOf("")
        private set
    private val prefs = ctx.getSharedPreferences("reserva", Context.MODE_PRIVATE)
    private var baixoDesde = 0L
    private var normalDesde = 0L

    fun amostra(d: DadosObd, demonstracao: Boolean) {
        if (demonstracao) return
        val agora = SystemClock.elapsedRealtime()
        val nivel = d.nivelCombustivel
        val porNivel = d.reserva == null && nivel != null && (d.rpm ?: 0) > 400 && nivel <= LIMITE_NIVEL
        val baixo = d.reserva == true || porNivel
        val normal = if (d.reserva != null) d.reserva == false else nivel != null && nivel >= LIMITE_NIVEL + 6
        if (baixo) { normalDesde = 0L; if (baixoDesde == 0L) baixoDesde = agora }
        else { baixoDesde = 0L; if (normal) { if (normalDesde == 0L) normalDesde = agora } else normalDesde = 0L }
        if (!ativa && baixo && agora - baixoDesde >= 10_000) {
            ativa = true
            origem = if (d.reserva == true) "aviso do carro" else "nível do tanque ($nivel%)"
            avisar()
        } else if (ativa && normalDesde != 0L && agora - normalDesde >= 30_000) {
            ativa = false
        }
    }

    private fun avisar() {
        val agora = System.currentTimeMillis()
        if (agora - prefs.getLong("ultimo_aviso", 0L) < 2 * 3_600_000L) return // no máximo um aviso a cada 2 h
        prefs.edit().putLong("ultimo_aviso", agora).apply()
        Voz.obter(ctx).falar("Atenção: o carro entrou na reserva de combustível.")
        Nuvem.obter(ctx).avisar("reserva", "⛽ O carro entrou na reserva de combustível ($origem). Abasteça em breve.")
    }

    companion object {
        const val LIMITE_NIVEL = 12
        @Volatile private var instancia: Reserva? = null
        fun obter(ctx: Context): Reserva = instancia ?: synchronized(this) {
            instancia ?: Reserva(ctx.applicationContext).also { instancia = it }
        }
    }
}
