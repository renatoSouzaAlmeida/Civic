package br.com.civic.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.mutableStateListOf
import br.com.civic.launcher.obd.AnaliseAdaptador
import org.json.JSONObject

/**
 * Diagnóstico da abertura automática do launcher: registra cada evento (multimídia ligou, acordou, app aberto) com o tempo
 * desde que a multimídia ligou e desde que o processo do app nasceu, se o launcher é a tela inicial padrão e se tem a
 * permissão de sobrepor. Envia cada evento para a nuvem (civic_relatorios, tipo "abertura_launcher").
 * Com isso dá para saber se a multimídia reinicia ou só suspende, e se o app sobrevive ao desligar a chave.
 */
object Abertura {
    val eventos = mutableStateListOf<String>()

    /** Pacote da tela inicial padrão do Android ("android" = nenhuma escolhida, o sistema pergunta). */
    fun telaInicialPadrao(ctx: Context): String = runCatching {
        ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }.getOrNull() ?: "?"

    fun ehTelaInicial(ctx: Context) = telaInicialPadrao(ctx) == ctx.packageName

    fun nomeDoApp(ctx: Context, pacote: String): String = when (pacote) {
        "android", "?" -> "nenhuma escolhida (o sistema pergunta)"
        else -> runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pacote, 0)).toString() }.getOrDefault(pacote)
    }

    /** Abre a tela do sistema onde se escolhe o app de tela inicial. */
    fun escolherTelaInicial(ctx: Context) {
        val tentativas = listOf(Settings.ACTION_HOME_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)
        for (acao in tentativas) if (runCatching { ctx.startActivity(Intent(acao).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }

    fun registrar(ctx: Context, evento: String) {
        val app = ctx.applicationContext
        val ligadaHa = SystemClock.elapsedRealtime() / 1000
        val processoHa = (SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()) / 1000
        val home = telaInicialPadrao(app)
        val sobrepor = Settings.canDrawOverlays(app)
        val linha = java.text.SimpleDateFormat("dd/MM HH:mm:ss", java.util.Locale.US).format(java.util.Date()) +
            "  $evento · multimídia ligada há ${ligadaHa}s · app vivo há ${processoHa}s"
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            eventos.add(0, linha); while (eventos.size > 20) eventos.removeAt(eventos.size - 1)
        }
        val dados = JSONObject().put("evento", evento).put("em", System.currentTimeMillis()).put("multimidia_ligada_s", ligadaHa)
            .put("processo_vivo_s", processoHa).put("tela_inicial", home).put("sobrepor", sobrepor)
            .put("abrir_ao_ligar", Configuracoes.obter(app).abrirAoLigar)
        android.os.Handler(android.os.Looper.getMainLooper()).post { AnaliseAdaptador.obter(app).enviarRelatorio("abertura_launcher", dados) }
    }
}
