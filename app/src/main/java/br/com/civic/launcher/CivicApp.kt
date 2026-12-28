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
        // Outras threads: o erro é registrado e a thread morre sozinha, sem derrubar o app.
        // Thread principal: o laço abaixo captura o erro; só chega aqui se o app estiver em falha repetida (disjuntor).
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            if (t !== android.os.Looper.getMainLooper().thread && e !is OutOfMemoryError) { registrarErro(t, e, "erro contido (thread ${t.name})"); return@setDefaultUncaughtExceptionHandler }
            runCatching { prefs.edit().putString("ultima", "thread=${t.name} ${resumo(e)}".take(1500)).commit() }
            anterior?.uncaughtException(t, e)
        }
        // Thread principal: um erro em qualquer toque, callback ou serviço é registrado e o app continua, em vez de fechar.
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            while (true) {
                try { android.os.Looper.loop(); break } catch (e: Throwable) {
                    if (e is OutOfMemoryError || !contido(e)) throw e
                }
            }
        }
    }

    private val instantes = ArrayDeque<Long>()
    private val ultimosAvisos = HashMap<String, Long>()

    private fun resumo(e: Throwable) = e.stackTraceToString().lineSequence().filter { it.isNotBlank() }.take(14).joinToString(" | ") { it.trim() }

    /** Registra o erro e diz se o app deve seguir vivo. Disjuntor: mais de 6 erros em 10 s é falha em laço, e então deixa o app fechar (como antes). */
    private fun contido(e: Throwable): Boolean {
        val agora = android.os.SystemClock.elapsedRealtime()
        instantes.addLast(agora)
        while (instantes.isNotEmpty() && agora - instantes.first() > 10_000) instantes.removeFirst()
        registrarErro(android.os.Looper.getMainLooper().thread, e, "erro contido (tela principal)")
        return instantes.size <= 6
    }

    private fun registrarErro(t: Thread, e: Throwable, rotulo: String) {
        runCatching {
            val chave = "${e.javaClass.name}:${e.stackTrace.firstOrNull()}"
            val agora = android.os.SystemClock.elapsedRealtime()
            if (agora - (ultimosAvisos[chave] ?: -120_000L) < 60_000L) return   // o mesmo erro só uma vez por minuto
            ultimosAvisos[chave] = agora
            Abertura.registrar(this, "$rotulo: ${resumo(e)}".take(1800))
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
