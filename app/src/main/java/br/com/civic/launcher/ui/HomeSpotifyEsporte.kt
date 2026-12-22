package br.com.civic.launcher.ui

import br.com.civic.launcher.obd.VelocidadeVeiculo
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.MediaMonitor
import br.com.civic.launcher.R
import br.com.civic.launcher.Sensores
import br.com.civic.launcher.Veiculo
import br.com.civic.launcher.abrirSpotify
import br.com.civic.launcher.obd.DadosObd
import br.com.civic.launcher.obd.ObdMonitor
import kotlinx.coroutines.delay
import java.util.Locale
import android.os.SystemClock

private val BRE = Locale("pt", "BR")
private val NeonVerde = Color(0xFF22E58B)

/**
 * Início "Spotify + Esportivo": à esquerda (1/3 da tela) o Spotify ocupando tudo, com a capa do álbum em tela cheia, título, artista,
 * progresso e controles; à direita um painel escuro e esportivo com tudo o que o OBD está lendo agora (velocidade, rpm com luzes de
 * troca de marcha, câmbio, motor, bateria, combustível, correção de combustível, pedal...) e, embaixo, o tempo e a navegação (mapas).
 * Os dados que o carro não informa não aparecem (só os principais ficam com "—").
 */
@Composable
fun HomeSpotifyEsporte(monitor: MediaMonitor, sensores: Sensores, obd: ObdMonitor) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        SpotifyCapaTotal(monitor, Modifier.weight(2f).fillMaxHeight())
        Column(Modifier.weight(3f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PainelVeiculoEsporte(sensores, obd, Modifier.weight(1.6f).fillMaxWidth())
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CartaoClima(sensores.clima, Modifier.weight(1f).fillMaxHeight())
                CartaoNavegacaoApps(Modifier.weight(1.25f).fillMaxHeight())
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Spotify de tela cheia
// ---------------------------------------------------------------------------------------------

@Composable
private fun SpotifyCapaTotal(monitor: MediaMonitor, modifier: Modifier) {
    val ctx = LocalContext.current
    val m = monitor.estado
    val capa = remember(m.capa) { m.capa?.asImageBitmap() }
    val forma = RoundedCornerShape(28.dp)
    val titulo = if (m.temSessao && m.titulo.isNotEmpty()) m.titulo else "Spotify"
    val sub = when { !m.permitido -> "Toque para ativar capa e título"; m.temSessao -> m.artista; else -> "Toque para abrir" }
    // Mesma base de tempo do cartão do Spotify das outras telas (a hora do estado vem de SystemClock.elapsedRealtime).
    var agora by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(m.tocando, m.posicao, m.atualizadoEm) {
        agora = SystemClock.elapsedRealtime()
        while (m.tocando) { delay(1_000); agora = SystemClock.elapsedRealtime() }
    }
    val posicao = if (m.tocando) m.posicao + ((agora - m.atualizadoEm) * m.velocidade).toLong() else m.posicao

    Box(
        modifier.clip(forma).background(Brush.verticalGradient(listOf(Color(0xFF1B3B7A), Color(0xFF0A1530)))).border(2.dp, NeonVerde.copy(alpha = 0.75f), forma)
            .clickable { ctx.abrirSpotify() },
    ) {
        // Capa quadrada na largura toda (sem esticar nem ampliar além do tamanho original); o resto fica no degradê azul.
        if (capa != null) Image(capa, null, Modifier.fillMaxWidth().align(Alignment.TopCenter), contentScale = ContentScale.FillWidth)
        else Icon(painterResource(R.drawable.ic_spotify), null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.4f).aspectRatio(1f))
        // Degradê embaixo para o texto e os controles ficarem legíveis sobre qualquer capa.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 0.62f to Color(0x99000000), 1f to Color(0xF2000000))))
        // Faixa de cima: etiqueta SPOTIFY e equalizador que dança enquanto toca.
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color(0xAA000000)).border(1.dp, NeonVerde, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(R.drawable.ic_spotify), null, tint = NeonVerde, modifier = Modifier.size(18.dp))
                Text("SPOTIFY", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            }
            Spacer(Modifier.weight(1f))
            Equalizador(m.tocando)
        }
        // Texto e controles ficam acima dos botões de notificação, vídeo, e-mail e análise geral (canto inferior esquerdo da Home).
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 78.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(titulo.uppercase(BRE), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, letterSpacing = 1.sp, lineHeight = 33.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, color = NeonVerde, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (m.temSessao && m.duracao > 0) {
                val fracao = (posicao.toFloat() / m.duracao).coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(mmss(posicao), color = Color(0xFFD0D8E8), fontSize = 14.sp)
                    BarraSegmentada(fracao, Modifier.weight(1f))
                    Text(mmss(m.duracao), color = Color(0xFFD0D8E8), fontSize = 14.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                BotaoMidia(Icons.Filled.SkipPrevious, 58.dp, false) { monitor.anterior() }
                BotaoMidia(if (m.tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, 74.dp, true) { if (m.temSessao || !m.permitido) monitor.alternar() else ctx.abrirSpotify() }
                BotaoMidia(Icons.Filled.SkipNext, 58.dp, false) { monitor.proxima() }
                if (m.acaoCurtir != null) BotaoMidia(if (m.curtida) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, 58.dp, false) { monitor.curtir() }
            }
        }
    }
}

/** Progresso em segmentos, no mesmo estilo das luzes de rpm do painel: 30 barras que acendem em verde neon. */
@Composable
private fun BarraSegmentada(fracao: Float, modifier: Modifier) {
    val total = 30
    val acesos = (fracao * total).toInt().coerceIn(0, total)
    Row(modifier.height(12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until total) Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (i < acesos) NeonVerde else Color(0x44FFFFFF)))
    }
}

/** Equalizador: 5 barras que sobem e descem enquanto toca; paradas e baixas quando em pausa. */
@Composable
private fun Equalizador(tocando: Boolean) {
    val t = rememberInfiniteTransition(label = "eq")
    val duracoes = listOf(520, 380, 610, 450, 700)
    Row(Modifier.height(30.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        duracoes.forEachIndexed { i, ms ->
            val altura by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse), label = "b$i")
            Box(Modifier.width(6.dp).fillMaxHeight(if (tocando) altura else 0.2f).clip(RoundedCornerShape(3.dp)).background(NeonVerde))
        }
    }
}

@Composable
private fun BotaoMidia(icone: ImageVector, tamanho: Dp, principal: Boolean, aoClicar: () -> Unit) {
    Box(
        Modifier.size(tamanho).clip(CircleShape).background(if (principal) NeonVerde else Color(0x99000000)).border(2.dp, if (principal) Color.White.copy(alpha = 0.8f) else NeonVerde.copy(alpha = 0.7f), CircleShape).clickable(onClick = aoClicar),
        contentAlignment = Alignment.Center,
    ) { Icon(icone, null, tint = if (principal) Color(0xFF04210F) else Color.White, modifier = Modifier.size(tamanho * 0.55f)) }
}

private fun mmss(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

// ---------------------------------------------------------------------------------------------
// Painel esportivo do veículo (segue o tema do launcher: claro ou escuro)
// ---------------------------------------------------------------------------------------------

private enum class Nivel { Normal, Aviso, Critico }
private class Leitura(val valor: String, val rotulo: String, val nivel: Nivel = Nivel.Normal)

@Composable
private fun PainelVeiculoEsporte(sensores: Sensores, obd: ObdMonitor, modifier: Modifier) {
    val ctx = LocalContext.current
    val d = obd.dados
    val vel = (VelocidadeVeiculo.kmh(obd, sensores) ?: 0f)
    val forma = RoundedCornerShape(28.dp)
    val itens = leituras(d, ctx)
    val destaque = Cores.Destaque

    Column(
        modifier.clip(forma).background(Cores.CartaoSolido).border(1.5.dp, destaque.copy(alpha = 0.6f), forma).padding(horizontal = 22.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Velocidade, rpm com luzes de troca de marcha e situação do carro.
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${vel.toInt()}", color = Cores.Texto, fontSize = 80.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, maxLines = 1, softWrap = false)
                Text("km/h", color = destaque, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(d.rpm?.toString() ?: "—", color = Cores.Texto, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, maxLines = 1, softWrap = false)
                    Text("RPM", color = destaque, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                }
                LuzesRpm(d.rpm ?: 0)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    d.marcha?.let { Etiqueta("Marcha $it", destaque) }
                    if (d.econ == true) Etiqueta("ECON", Cores.Ok)
                    if (d.vsaOff == true) Etiqueta("VSA OFF", Cores.Amarelo)
                    if (d.pilotoAutomatico == true) Etiqueta("CRUISE", Cores.Ok)
                    val f = d.falhas
                    Etiqueta(when (f) { null -> "Falhas —"; 0 -> "Sem falhas"; 1 -> "1 falha"; else -> "$f falhas" }, if (f == null) Cores.TextoSuave else if (f == 0) Cores.Ok else Cores.Vermelho, if (f == 0) Icons.Filled.CheckCircle else if (f == null) null else Icons.Filled.Warning)
                    Spacer(Modifier.weight(1f))
                    LuzesCarro(d, Modifier, 18)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cores.Borda))
        // Todas as leituras que o carro está informando, em fileiras de até 4.
        Column(Modifier.fillMaxWidth().weight(1.15f), verticalArrangement = Arrangement.SpaceEvenly) {
            itens.chunked(4).forEach { fileira ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    fileira.forEach { l -> TileLeitura(l, Modifier.weight(1f)) }
                    repeat(4 - fileira.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** As leituras principais ficam sempre (com "—" se faltar); as demais só aparecem quando o carro informa. */
private fun leituras(d: DadosObd, ctx: android.content.Context): List<Leitura> {
    fun f1(v: Float?) = v?.let { "%.1f".format(BRE, it) }
    val consumo = (d.consumoMedio ?: Veiculo.obter(ctx).consumoMedio())?.let { "%.1f".format(BRE, it) } ?: "—"
    val lista = mutableListOf(
        Leitura(d.tempMotor?.toString() ?: "—", "°C motor", if ((d.tempMotor ?: 0) > 105) Nivel.Critico else Nivel.Normal),
        Leitura(d.tempAdmissao?.toString() ?: "—", "°C ar"),
        Leitura(f1(d.tensao) ?: "—", "V bateria", if ((d.tensao ?: 14f) < 12.2f && (d.rpm ?: 0) > 400) Nivel.Aviso else Nivel.Normal),
        Leitura(d.nivelCombustivel?.toString() ?: "—", "% combustível"),
        Leitura(consumo, "km/l média"),
    )
    d.consumoInstantaneo?.let { lista += Leitura("%.1f".format(BRE, it), "km/l agora") }
    d.carga?.let { lista += Leitura("$it", "% carga") }
    (d.pedal ?: d.acelerador)?.let { lista += Leitura("$it", "% pedal") }
    d.map?.let { lista += Leitura("$it", "kPa coletor") }
    d.avanco?.let { lista += Leitura("%.0f".format(BRE, it), "° avanço") }
    d.stft?.let { lista += Leitura("%+.1f".format(BRE, it), "% corr. curta", if (Math.abs(it) > 10f) Nivel.Aviso else Nivel.Normal) }
    d.ltft?.let { lista += Leitura("%+.1f".format(BRE, it), "% corr. longa", if (Math.abs(it) > 10f) Nivel.Aviso else Nivel.Normal) }
    d.tempCambio?.let { lista += Leitura("$it", "°C câmbio", if (it > 110) Nivel.Critico else Nivel.Normal) }
    return lista
}

@Composable
private fun TileLeitura(l: Leitura, modifier: Modifier) {
    val cor = when (l.nivel) { Nivel.Critico -> Cores.Vermelho; Nivel.Aviso -> Cores.Amarelo; Nivel.Normal -> Cores.Texto }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(l.valor, color = cor, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        Text(l.rotulo, color = Cores.TextoSuave, fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

/** Luzes de troca de marcha: 24 segmentos que acendem com o giro (verde até 60%, âmbar até 80%, vermelho acima; fundo de escala em 7.000 rpm). */
@Composable
private fun LuzesRpm(rpm: Int) {
    val total = 24
    val acesos = (rpm / 7000f * total).toInt().coerceIn(0, total)
    val verde = Cores.Ok; val ambar = Cores.Amarelo; val vermelho = Cores.Vermelho; val vazio = Cores.SegVazio
    Row(Modifier.fillMaxWidth().height(16.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until total) {
            val cor = when { i < total * 0.6 -> verde; i < total * 0.8 -> ambar; else -> vermelho }
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (i < acesos) cor else vazio))
        }
    }
}

@Composable
private fun Etiqueta(texto: String, cor: Color, icone: ImageVector? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(cor.copy(alpha = 0.16f)).border(1.dp, cor.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icone != null) Icon(icone, null, tint = cor, modifier = Modifier.size(16.dp))
        Text(texto, color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
