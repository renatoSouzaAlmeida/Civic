package br.com.civic.launcher

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.view.KeyEvent

/**
 * Ao ligar a multimídia, manda o Spotify tocar o que estava engatilhado, sem abrir o app na tela: envia a tecla "play" de mídia
 * direto ao Spotify (o que o acorda em segundo plano) e, se nada tocar, ao player ativo do sistema. Só manda "play" (nunca "play/pause"),
 * então não pausa uma música que já esteja tocando. 
 */
object TocarAoLigar {
    // Tudo roda numa thread própria: mandar tecla de mídia é uma chamada ao sistema que pode ficar parada (e travava o app inteiro na thread principal).
    private val principal = Handler(android.os.HandlerThread("tocar-ao-ligar").apply { start() }.looper)

    private val tentativas = listOf(2_000L, 15_000L, 40_000L)

    /** Chamado ao ligar o sistema, ao acordar a multimídia ou quando o app é recriado com a tela acesa; vários avisos seguidos viram um só (3 min). */
    fun agendar(ctx: Context) {
        val app = ctx.applicationContext
        if (!Configuracoes.obter(app).tocarAoLigar) return
        val prefs = app.getSharedPreferences("abertura", Context.MODE_PRIVATE)
        val agora = System.currentTimeMillis()
        if (agora - prefs.getLong("tocar_agendado", 0L) < 180_000L) return
        prefs.edit().putLong("tocar_agendado", agora).apply()
        tentativas.forEachIndexed { i, espera -> principal.postDelayed({ tentar(app, i) }, espera) }
    }

    private fun play(audio: AudioManager) {
        runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
        }
    }

    /**
     * Só abrir o Spotify por um instante funciona nesta multimídia (o play pelo sistema não acorda o app em segundo plano): abre o Spotify,
     * manda o play e volta ao launcher. Começa 2 s depois de ligar e repete aos 15 e 40 s se ainda não estiver tocando.
     */
    private fun tentar(ctx: Context, vez: Int) {
        val audio = ctx.getSystemService(AudioManager::class.java)
        if (audio.isMusicActive) { if (vez == 0) Abertura.registrar(ctx, "tocar ao ligar: já tocando"); return }
        Abertura.registrar(ctx, "tocar ao ligar: abrindo o Spotify e dando play (tentativa ${vez + 1} de ${tentativas.size})")
        val abrir = ctx.packageManager.getLaunchIntentForPackage("com.spotify.music") ?: return
        runCatching { ctx.startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        principal.postDelayed({ play(audio) }, 3_000L)
        principal.postDelayed({ if (!audio.isMusicActive) play(audio) }, 6_000L)
        principal.postDelayed({
            runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
            Abertura.registrar(ctx, "tocar ao ligar: tocando=${audio.isMusicActive}")
        }, 8_000L)
    }
}
