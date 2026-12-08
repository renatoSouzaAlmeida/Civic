package br.com.civic.launcher.obd

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import br.com.civic.launcher.Sensores

/**
 * Velocidade mostrada na tela, num só lugar: usa o OBD enquanto o carro responde (< 10 s); se o adaptador está
 * conectado mas calado (ignição desligada, "sem resposta há X"), a última velocidade guardada NÃO vale e usa o GPS.
 * Obs.: o GPS dá a velocidade real; o painel do Civic costuma marcar uns 3–8 % a mais.
 */
object VelocidadeVeiculo {
    /** "Igualar ao painel do carro": % somado só à velocidade exibida (o painel do Civic marca a mais que a real). */
    var ajustePct by androidx.compose.runtime.mutableStateOf(0)

    fun kmh(obd: ObdMonitor, sensores: Sensores): Float? {
        val gps = sensores.velocidadeKmh?.takeIf { android.os.SystemClock.elapsedRealtime() - sensores.velocidadeEm < 5_000 } // lido sempre, para a tela recompor quando o OBD ficar velho
        val v = obd.dados.velocidade ?: return gps
        val fresco = obd.estado == EstadoObd.Demonstracao ||
            (obd.estado == EstadoObd.Conectado && obd.ultimaRespostaEm > 0 && System.currentTimeMillis() - obd.ultimaRespostaEm < 10_000)
        return (if (fresco) v.toFloat() else gps)?.let { it * (1f + ajustePct / 100f) }
    }
}
