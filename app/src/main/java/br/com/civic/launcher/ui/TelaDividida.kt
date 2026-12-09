package br.com.civic.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

private fun Context.atividade(): Activity? { var c: Context? = this; while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }; return null }

/**
 * O launcher está numa parte da tela (tela dividida do sistema)? Não basta o `isInMultiWindowMode`: algumas multimídias dividem
 * a tela sem avisá-lo (ou avisam atrasado). Por isso também vale a medida: janela bem menor que a tela real em largura ou altura.
 */
fun janelaDividida(ctx: Context): Boolean {
    val act = ctx.atividade()
    if (act?.isInMultiWindowMode == true) return true
    val cfg = ctx.resources.configuration
    val d = ctx.resources.displayMetrics.density
    val real = android.util.DisplayMetrics()
    val ativ = act ?: return false
    @Suppress("DEPRECATION")
    ativ.windowManager.defaultDisplay.getRealMetrics(real)
    val l = cfg.screenWidthDp * d
    val a = cfg.screenHeightDp * d
    return l < real.widthPixels * 0.85f || a < real.heightPixels * 0.85f
}

/** Versão para a tela: recalcula quando o tamanho da janela muda (a Activity não é recriada nessa mudança). */
@Composable
fun emTelaDividida(): Boolean {
    val ctx = LocalContext.current
    val cfg = LocalConfiguration.current
    return remember(cfg.screenWidthDp, cfg.screenHeightDp, cfg.orientation) { janelaDividida(ctx) }
}
