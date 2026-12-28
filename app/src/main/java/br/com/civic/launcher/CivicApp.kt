package br.com.civic.launcher

import android.app.Application

/** Guarda o motivo de cada falha que derruba o app e o envia na próxima abertura (aparece como "falha: …" nos registros). */
class CivicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("falhas", MODE_PRIVATE)
        prefs.getString("ultima", null)?.let { texto ->
            prefs.edit().remove("ultima").apply()
            runCatching { Abertura.registrar(this, "falha anterior: $texto") }
        }
        iniciarVigia()
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val pilha = e.stackTraceToString().lineSequence().filter { it.isNotBlank() }.take(14).joinToString(" | ") { it.trim() }
                prefs.edit().putString("ultima", "thread=${t.name} $pilha".take(1500)).commit()
            }
            anterior?.uncaughtException(t, e)
        }
    }

    /**
     * Vigia da thread principal: a cada segundo pede um "toque" a ela; se ela não responder por mais de 4 s, guarda onde está parada (pilha).
     * Quando ela volta, registra o travamento (tempo e pilha), que sobe junto com os demais registros.
     */
    private fun iniciarVigia() {
        val principal = android.os.Handler(android.os.Looper.getMainLooper())
        val thread = android.os.Looper.getMainLooper().thread
        val prefs = getSharedPreferences("falhas", MODE_PRIVATE)
        Thread({
            while (true) {
                val inicio = android.os.SystemClock.elapsedRealtime()
                val respondeu = java.util.concurrent.atomic.AtomicBoolean(false)
                principal.post { respondeu.set(true) }
                var pilha: String? = null
                while (!respondeu.get()) {
                    Thread.sleep(500)
                    val espera = android.os.SystemClock.elapsedRealtime() - inicio
                    if (espera > 4_000 && !respondeu.get()) {
                        pilha = thread.stackTrace.take(25).joinToString(" | ") { it.toString() }
                        prefs.edit().putString("travada", "há ${espera / 1000}s: $pilha".take(1800)).apply()
                    }
                }
                val total = android.os.SystemClock.elapsedRealtime() - inicio
                if (pilha != null) {
                    prefs.edit().remove("travada").apply()
                    runCatching { Abertura.registrar(this, "travamento da tela principal por ${total / 1000}s: $pilha".take(1800)) }
                }
                Thread.sleep(1_000)
            }
        }, "vigia-principal").apply { isDaemon = true; start() }
        // Se o app foi encerrado durante um travamento, o que estava guardado sobe agora.
        prefs.getString("travada", null)?.let { t ->
            prefs.edit().remove("travada").apply()
            runCatching { Abertura.registrar(this, "travamento anterior (app encerrado): $t") }
        }
    }
}
