package br.com.civic.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pergunta do km do painel: no máximo uma vez por dia (modal) e sob demanda (botão da Home e atalho do ícone do app). */
object KmDiario {
    /** true = mostrar a janela agora (botão, atalho ou pergunta do dia). */
    var pedido by mutableStateOf(false)

    private fun hoje() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("preferencias", Context.MODE_PRIVATE)

    /** Ainda não perguntou nem recebeu o km hoje. */
    fun devePerguntar(ctx: Context): Boolean = prefs(ctx).getString("km_dia", "") != hoje()
    fun marcarHoje(ctx: Context) { prefs(ctx).edit().putString("km_dia", hoje()).apply() }
}
