package br.com.civic.launcher

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.civic.launcher.obd.AnaliseAdaptador
import org.json.JSONArray
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Medidor de travamentos da tela: uma thread separada cutuca a thread da tela a cada 250 ms. Se ela não responder em 0,7 s,
 * fotografa o que a tela está executando naquele instante (pilha de chamadas); se o travamento passar de 1 s, guarda a duração
 * e a pilha e envia para a nuvem (civic_relatorios, tipo "travamento"), para achar exatamente o trecho que trava.
 */
object MonitorTravamento {
    var quantidade by mutableStateOf(0)
        private set
    var maiorMs by mutableStateOf(0L)
        private set
    private var iniciado = false
    private var enviados = 0

    fun iniciar(ctx: Context) {
        if (iniciado) return
        iniciado = true
        val app = ctx.applicationContext
        val principal = Handler(Looper.getMainLooper())
        thread(name = "monitor-travamento", isDaemon = true, priority = Thread.MIN_PRIORITY) {
            while (true) {
                val inicio = SystemClock.elapsedRealtime()
                val marca = java.util.concurrent.atomic.AtomicBoolean(false)
                principal.post { marca.set(true) }
                try { Thread.sleep(700) } catch (_: InterruptedException) { return@thread }
                if (marca.get()) { try { Thread.sleep(250) } catch (_: InterruptedException) { return@thread }; continue }
                // Travado: fotografa a pilha da tela agora (é o trecho que está segurando).
                val pilha = Looper.getMainLooper().thread.stackTrace.take(30).map { it.toString() }
                while (!marca.get()) { try { Thread.sleep(100) } catch (_: InterruptedException) { return@thread } }
                val duracao = SystemClock.elapsedRealtime() - inicio
                if (duracao < 1_000) continue
                principal.post { quantidade++; if (duracao > maiorMs) maiorMs = duracao }
                if (enviados < 15) {
                    enviados++
                    val dados = JSONObject().put("duracao_ms", duracao).put("em", System.currentTimeMillis()).put("pilha", JSONArray(pilha))
                        .put("obd", runCatching { br.com.civic.launcher.obd.ObdMonitor.obter(app).estado.name }.getOrDefault("?"))
                    principal.post { AnaliseAdaptador.obter(app).enviarRelatorio("travamento", dados) }
                }
            }
        }
    }
}
