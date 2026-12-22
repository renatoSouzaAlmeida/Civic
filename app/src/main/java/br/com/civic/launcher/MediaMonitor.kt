package br.com.civic.launcher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat

data class MusicaUi(
    val permitido: Boolean = false,
    val temSessao: Boolean = false,
    val titulo: String = "",
    val artista: String = "",
    val capa: Bitmap? = null,
    val tocando: Boolean = false,
    val duracao: Long = 0,
    val posicao: Long = 0,
    val atualizadoEm: Long = 0,
    val velocidade: Float = 1f,
    /** Ação “curtir” que o próprio player oferece (Spotify: adicionar às Músicas Curtidas), se existir. [curtida] = já está curtida. */
    val acaoCurtir: String? = null,
    val curtida: Boolean = false,
)

/** Observa a sessão de mídia ativa (Spotify tem prioridade) e expõe estado + controles. */
class MediaMonitor(private val ctx: Context) {
    var estado by mutableStateOf(MusicaUi())
        private set

    private val gerente = ctx.getSystemService(MediaSessionManager::class.java)
    private val componente = ComponentName(ctx, MediaListenerService::class.java)
    private var controller: MediaController? = null

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = atualizar()
        override fun onPlaybackStateChanged(state: PlaybackState?) = atualizar()
        override fun onSessionDestroyed() = escolherSessao()
    }
    private val aoMudarSessoes = MediaSessionManager.OnActiveSessionsChangedListener { escolherSessao() }

    fun temAcesso(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** Seguro chamar várias vezes (ex.: ao voltar das Configurações). */
    fun iniciar() {
        parar()
        if (!temAcesso()) {
            estado = MusicaUi(permitido = false)
            return
        }
        runCatching { gerente.addOnActiveSessionsChangedListener(aoMudarSessoes, componente) }
        escolherSessao()
    }

    fun parar() {
        runCatching { gerente.removeOnActiveSessionsChangedListener(aoMudarSessoes) }
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun escolherSessao() {
        val sessoes = runCatching { gerente.getActiveSessions(componente) }.getOrDefault(emptyList())
        val nova = sessoes.firstOrNull { it.packageName == "com.spotify.music" }
            ?: sessoes.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessoes.firstOrNull()
        if (nova?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = nova
            nova?.registerCallback(callback)
        }
        atualizar()
    }

    private fun atualizar() {
        val c = controller
        if (c == null) {
            estado = MusicaUi(permitido = true)
            return
        }
        val m = c.metadata
        estado = MusicaUi(
            permitido = true,
            temSessao = true,
            titulo = m?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artista = m?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            capa = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            tocando = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            duracao = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0,
            posicao = (c.playbackState?.position ?: 0).coerceAtLeast(0),
            atualizadoEm = c.playbackState?.lastPositionUpdateTime ?: 0,
            velocidade = c.playbackState?.playbackSpeed ?: 1f,
            acaoCurtir = acaoCurtir()?.action,
            curtida = acaoCurtir()?.let { it.name.toString().contains(Regex("remov|descurt|unlike|tirar|desfaz", RegexOption.IGNORE_CASE)) } ?: false,
        )
    }

    private val padraoCurtir = Regex("curt|like|favorit|salvar|save|cole[cç]|heart|adicionar|add", RegexOption.IGNORE_CASE)
    private fun acaoCurtir(): PlaybackState.CustomAction? =
        controller?.playbackState?.customActions?.firstOrNull { padraoCurtir.containsMatchIn(it.action) || padraoCurtir.containsMatchIn(it.name.toString()) }

    /** Adiciona (ou tira) a música atual das curtidas, pelo botão que o player expõe na sessão de mídia. */
    fun curtir() {
        val a = acaoCurtir() ?: return
        controller?.transportControls?.sendCustomAction(a, null)
    }

    /** Reserva sem permissão nenhuma: manda a tecla de mídia ao player ativo. */
    private fun teclaMidia(codigo: Int) {
        val audio = ctx.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, codigo))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, codigo))
    }

    fun alternar() {
        val t = controller?.transportControls
        if (t == null) teclaMidia(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        else if (estado.tocando) t.pause() else t.play()
    }

    fun proxima() {
        controller?.transportControls?.skipToNext() ?: teclaMidia(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun anterior() {
        controller?.transportControls?.skipToPrevious() ?: teclaMidia(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }
}
