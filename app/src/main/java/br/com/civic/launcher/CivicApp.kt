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
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val pilha = e.stackTraceToString().lineSequence().filter { it.isNotBlank() }.take(14).joinToString(" | ") { it.trim() }
                prefs.edit().putString("ultima", "thread=${t.name} $pilha".take(1500)).commit()
            }
            anterior?.uncaughtException(t, e)
        }
    }
}
