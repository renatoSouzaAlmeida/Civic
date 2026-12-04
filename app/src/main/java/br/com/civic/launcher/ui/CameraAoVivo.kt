package br.com.civic.launcher.ui

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import br.com.civic.launcher.CameraCarro

/**
 * Vídeo ao vivo da câmera do carro (AZDOME M550 Pro): RTSP da câmera 1 (frente, liveRTSP/av4) ou da câmera 2 (av5).
 * O vídeo vem pela rede Wi-Fi da câmera (o player usa essa rede direto; a internet do app continua pelos dados móveis).
 */
@OptIn(UnstableApi::class)
@Composable
fun CameraAoVivo(aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    var canal by remember { mutableStateOf("av4") }
    var erro by remember { mutableStateOf<String?>(null) }
    var tocando by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        CameraCarro.conectarAoVivo(ctx)
        onDispose { CameraCarro.desconectarAoVivo(ctx) }
    }
    val rede = CameraCarro.redeAoVivo
    val superficie = remember { SurfaceView(ctx) }
    // Um player por rede e canal; liberado ao trocar ou fechar.
    DisposableEffect(rede, canal) {
        if (rede == null) return@DisposableEffect onDispose { }
        erro = null; tocando = false
        // Buffer mínimo: o vídeo ao vivo começa com ~0,25 s recebido (o padrão espera 2,5 s antes de mostrar o primeiro quadro).
        val carga = DefaultLoadControl.Builder().setBufferDurationsMs(500, 2_000, 250, 500).build()
        val player = ExoPlayer.Builder(ctx).setLoadControl(carga).build()
        CameraCarro.marcar("player_criado_ms")
        player.setVideoSurfaceView(superficie)
        player.volume = 0f
        val fonte = RtspMediaSource.Factory()
            .setSocketFactory(rede.socketFactory)
            .setForceUseRtpTcp(true) // pelo TCP: mais estável no Wi-Fi da câmera
            .setTimeoutMs(8_000)
            .createMediaSource(MediaItem.fromUri("rtsp://${CameraCarro.ip(ctx)}/liveRTSP/$canal"))
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(estado: Int) { tocando = estado == Player.STATE_READY }
            override fun onRenderedFirstFrame() { CameraCarro.marcar("primeiro_quadro_ms"); CameraCarro.enviarTempos(ctx, canal) }
            override fun onPlayerError(e: PlaybackException) { erro = "Sem vídeo: ${e.errorCodeName}" }
        })
        player.setMediaSource(fonte)
        player.playWhenReady = true
        player.prepare()
        onDispose { player.release() }
    }

    Dialog(onDismissRequest = aoFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.9f).fillMaxHeight(0.9f).clip(RoundedCornerShape(24.dp)).background(Color.Black).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Câmera ao vivo", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Opcao("Câmera 1 (frente)", canal == "av4", Modifier.width(190.dp)) { canal = "av4" }
                Opcao("Câmera 2", canal == "av5", Modifier.width(140.dp)) { canal = "av5" }
                BotaoPilula("Foto", Icons.Filled.PhotoCamera) {
                    if (!tocando) Toast.makeText(ctx, "Espere o vídeo aparecer para tirar a foto.", Toast.LENGTH_SHORT).show()
                    else tirarFoto(ctx, superficie)
                }
                BotaoPilula("Fechar", Icons.Filled.Close) { aoFechar() }
            }
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF111111)), contentAlignment = Alignment.Center) {
                AndroidView({ superficie }, Modifier.fillMaxSize())
                val aviso = erro ?: CameraCarro.situacaoAoVivo ?: if (rede != null && !tocando) "Wi-Fi conectado. Abrindo o vídeo…" else null
                if (aviso != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (erro == null) CircularProgressIndicator(color = Color.White)
                    Text(aviso, color = Color.White, fontSize = 16.sp)
                }
            }
        }
    }
}

/** Copia o quadro que está na tela (PixelCopy) e guarda em Imagens/Civic Câmera (Android 10+) ou na pasta do app. */
private fun tirarFoto(ctx: android.content.Context, v: SurfaceView) {
    if (v.width <= 0 || v.height <= 0) return
    val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
    PixelCopy.request(v, bmp, { r ->
        val nome = "camera_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date()) + ".jpg"
        val ok = r == PixelCopy.SUCCESS && runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, nome)
                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Civic Câmera")
                }
                val uri = ctx.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)!!
                ctx.contentResolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            } else {
                val dir = java.io.File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "Civic Câmera").apply { mkdirs() }
                java.io.File(dir, nome).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            }
        }.isSuccess
        Toast.makeText(ctx, if (ok) "Foto salva em Imagens/Civic Câmera." else "Não foi possível tirar a foto.", Toast.LENGTH_LONG).show()
    }, Handler(Looper.getMainLooper()))
}
