package br.com.civic.launcher

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

/**
 * Ao ligar a multimídia, manda o Spotify tocar o que estava engatilhado, sem abrir o app na tela: envia a tecla "play" de mídia
 * direto ao Spotify (o que o acorda em segundo plano) e, se nada tocar, ao player ativo do sistema. Só manda "play" (nunca "play/pause"),
 * então não pausa uma música que já esteja tocando. Tenta aos 8, 20 e 40 s (o áudio e o Bluetooth demoram a ficar prontos).
 */
object TocarAoLigar {
    private val principal = Handler(Looper.getMainLooper())

    fun agendar(ctx: Context) {
        val app = ctx.applicationContext
        if (!Configuracoes.obter(app).tocarAoLigar) return
        listOf(8_000L, 20_000L, 40_000L).forEachIndexed { i, espera -> principal.postDelayed({ tentar(app, i) }, espera) }
    }

    private fun tentar(ctx: Context, vez: Int) {
        val audio = ctx.getSystemService(AudioManager::class.java)
        if (audio.isMusicActive) return
        Abertura.registrar(ctx, "tocar ao ligar: play (tentativa ${vez + 1})")
        if (vez == 0 || vez == 2) {
            for (acao in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                runCatching { ctx.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage("com.spotify.music").putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(acao, KeyEvent.KEYCODE_MEDIA_PLAY))) }
        } else {
            runCatching {
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
            }
        }
    }
}
