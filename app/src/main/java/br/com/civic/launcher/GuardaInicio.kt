package br.com.civic.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Guarda da tela inicial. A central fecha os apps ao desligar a chave e, ao ligar, abre a tela do fabricante direto (sem passar
 * pelo "Início" do Android), por isso o launcher não aparecia mesmo sendo a tela inicial padrão. Com o serviço de acessibilidade
 * do Civic Renatin ligado, o sistema avisa sempre que uma janela nova aparece (só o nome do app, nada do conteúdo): se for a tela
 * de outro launcher (a do fabricante), traz o Civic Renatin para a frente. Abrir essa tela pela lista de Apps é respeitado por 10 min.
 */
object GuardaInicio {
    private val principal = Handler(Looper.getMainLooper())
    private var outrosLaunchers: Set<String> = emptySet()
    private var listaEm = 0L
    private var ultimaVez = 0L
    private var ultimoRegistro = 0L
    private val permitidos = HashMap<String, Long>()

    private fun launchers(ctx: Context): Set<String> {
        if (SystemClock.elapsedRealtime() - listaEm > 10 * 60_000L || listaEm == 0L) {
            listaEm = SystemClock.elapsedRealtime()
            outrosLaunchers = runCatching {
                ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_ALL)
                    // CarPlay e Android Auto nunca são tirados da frente, mesmo que se declarem "tela inicial".
                    .map { it.activityInfo.packageName }.toSet() - ctx.packageName - setOf("android", "com.android.settings", "com.zjinnova.zlink", "com.google.android.projection.gearhead")
            }.getOrDefault(emptySet()).filterNot { espelhamento(it) }.toSet()
        }
        return outrosLaunchers
    }

    /** Apps de CarPlay / Android Auto (Tlink/zlink, Carlinkit, Autokit, AutoLink…): ficam sempre na frente quando abertos. */
    fun espelhamento(pacote: String): Boolean {
        val p = pacote.lowercase()
        return listOf("zlink", "carplay", "carlink", "autokit", "autolink", "projection", "androidauto", "phonelink", "easyconn", "tlink").any { it in p }
    }

    /** O dono abriu esse app pela lista de Apps: deixa ele na frente por 10 min. */
    fun permitir(pacote: String) { permitidos[pacote] = SystemClock.elapsedRealtime() + 10 * 60_000L }

    /** Chamado pelo serviço de acessibilidade a cada janela nova. */
    fun janela(ctx: Context, pacote: String) {
        val app = ctx.applicationContext
        if (pacote == app.packageName || espelhamento(pacote) || pacote !in launchers(app)) return
        if ((permitidos[pacote] ?: 0L) > SystemClock.elapsedRealtime()) return
        if (!Configuracoes.obter(app).abrirAoLigar || !Abertura.ehTelaInicial(app)) return
        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimaVez < 2_500) return
        ultimaVez = agora
        if (agora - ultimoRegistro > 60_000) { ultimoRegistro = agora; Abertura.registrar(app, "tela do fabricante apareceu ($pacote): trazendo o launcher") }
        principal.postDelayed({
            if (!MainActivity.visivel) runCatching {
                app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }
        }, 300)
    }
}
