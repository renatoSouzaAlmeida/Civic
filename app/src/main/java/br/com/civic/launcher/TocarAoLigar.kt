package br.com.civic.launcher

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.view.KeyEvent

/**
 * Ao ligar a multimídia, manda o Spotify tocar o que estava engatilhado, sem abrir o app na tela: envia a tecla "play" de mídia
 * direto ao Spotify (o que o acorda em segundo plano) e, se nada tocar, ao player ativo do sistema. Só manda "play" (nunca "play/pause"),
 * então não pausa uma música que já esteja tocando. Tenta aos 10, 25, 45 e 75 s (o áudio e o Bluetooth demoram a ficar prontos).
 */
object TocarAoLigar {
    // Tudo roda numa thread própria: mandar tecla de mídia é uma chamada ao sistema que pode ficar parada (e travava o app inteiro na thread principal).
    private val principal = Handler(android.os.HandlerThread("tocar-ao-ligar").apply { start() }.looper)

    private val tentativas = listOf(10_000L, 25_000L, 45_000L, 75_000L)

    fun agendar(ctx: Context) {
        val app = ctx.applicationContext
        if (!Configuracoes.obter(app).tocarAoLigar) return
        tentativas.forEachIndexed { i, espera -> principal.postDelayed({ tentar(app, i) }, espera) }
    }

    private fun play(audio: AudioManager) {
        runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
        }
    }

    /**
     * 1ª a 3ª: tecla de mídia pelo sistema, que a entrega ao último player usado (o Spotify) com permissão para acordá-lo em segundo plano
     * (um aviso direto ao Spotify não tem essa permissão e o Android o ignora). 4ª e última: se ainda não tocou, abre o Spotify um instante,
     * manda o play e volta ao launcher.
     */
    private fun tentar(ctx: Context, vez: Int) {
        val audio = ctx.getSystemService(AudioManager::class.java)
        if (audio.isMusicActive) { if (vez == 0) Abertura.registrar(ctx, "tocar ao ligar: já tocando"); return }
        Abertura.registrar(ctx, "tocar ao ligar: play (tentativa ${vez + 1} de ${tentativas.size})")
        if (vez < tentativas.size - 1) { play(audio); return }
        val abrir = ctx.packageManager.getLaunchIntentForPackage("com.spotify.music") ?: return
        runCatching { ctx.startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        principal.postDelayed({ play(audio) }, 4_000L)
        principal.postDelayed({
            runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
            Abertura.registrar(ctx, "tocar ao ligar: tocando=${audio.isMusicActive}")
        }, 9_000L)
    }
}
