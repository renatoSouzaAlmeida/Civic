package br.com.civic.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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

private val BRE = Locale("pt", "BR")
private val FundoEsporte = Color(0xFF070D18)
private val NeonAzul = Color(0xFF2F9BFF)
private val NeonVerde = Color(0xFF22E58B)
private val NeonAmbar = Color(0xFFFFB020)
private val NeonVermelho = Color(0xFFFF3B4E)

/**
 * Início "Spotify + Esportivo": à esquerda (1/3 da tela) o Spotify ocupando tudo, com a capa do álbum em tela cheia, título, artista,
 * progresso e controles; à direita um painel escuro e esportivo com tudo o que o OBD está lendo agora (velocidade, rpm com luzes de
 * troca de marcha, câmbio, motor, bateria, combustível, correção de combustível, pedal...) e, embaixo, o tempo e a navegação (mapas).
 * Os dados que o carro não informa não aparecem (só os principais ficam com "—").
 */
@Composable
fun HomeSpotifyEsporte(monitor: MediaMonitor, sensores: Sensores, obd: ObdMonitor) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        SpotifyCapaTotal(monitor, Modifier.weight(1f).fillMaxHeight())
        Column(Modifier.weight(2f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
    val agora by produceState(System.currentTimeMillis(), m.tocando) { while (true) { value = System.currentTimeMillis(); delay(1_000) } }
    val posicao = if (m.tocando) m.posicao + ((agora - m.atualizadoEm) * m.velocidade).toLong() else m.posicao

    Box(
        modifier.clip(forma).background(Brush.verticalGradient(listOf(Color(0xFF1B3B7A), Color(0xFF0A1530)))).border(1.dp, Cores.Borda, forma)
            .clickable { ctx.abrirSpotify() },
    ) {
        if (capa != null) Image(capa, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(painterResource(R.drawable.ic_spotify), null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.4f).aspectRatio(1f))
        // Degradê embaixo para o texto e os controles ficarem legíveis sobre qualquer capa.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color(0xFFD0D8E8), fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (m.temSessao && m.duracao > 0) {
                val fracao = (posicao.toFloat() / m.duracao).coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(mmss(posicao), color = Color(0xFFD0D8E8), fontSize = 14.sp)
                    Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55FFFFFF))) {
                        Box(Modifier.fillMaxWidth(fracao).fillMaxHeight().background(NeonVerde))
                    }
                    Text(mmss(m.duracao), color = Color(0xFFD0D8E8), fontSize = 14.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                BotaoMidia(Icons.Filled.SkipPrevious, 58.dp, false) { monitor.anterior() }
                BotaoMidia(if (m.tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, 72.dp, true) { if (m.temSessao || !m.permitido) monitor.alternar() else ctx.abrirSpotify() }
                BotaoMidia(Icons.Filled.SkipNext, 58.dp, false) { monitor.proxima() }
            }
        }
    }
}

@Composable
private fun BotaoMidia(icone: ImageVector, tamanho: Dp, principal: Boolean, aoClicar: () -> Unit) {
    Box(
        Modifier.size(tamanho).clip(CircleShape).background(if (principal) NeonVerde else Color(0x66000000)).border(1.dp, Color(0x55FFFFFF), CircleShape).clickable(onClick = aoClicar),
        contentAlignment = Alignment.Center,
    ) { Icon(icone, null, tint = if (principal) Color(0xFF04210F) else Color.White, modifier = Modifier.size(tamanho * 0.55f)) }
}

private fun mmss(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

// ---------------------------------------------------------------------------------------------
// Painel esportivo do veículo
// ---------------------------------------------------------------------------------------------

private class Leitura(val valor: String, val rotulo: String, val icone: ImageVector? = null, val cor: Color = Color.White)

@Composable
private fun PainelVeiculoEsporte(sensores: Sensores, obd: ObdMonitor, modifier: Modifier) {
    val ctx = LocalContext.current
    val d = obd.dados
    val vel = d.velocidade?.toFloat() ?: sensores.velocidadeKmh ?: 0f
    val forma = RoundedCornerShape(28.dp)
    val itens = leituras(d, ctx)

    Column(
        modifier.clip(forma).background(Brush.linearGradient(listOf(Color(0xFF0B1426), FundoEsporte))).border(1.5.dp, NeonAzul.copy(alpha = 0.55f), forma).padding(horizontal = 22.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Velocidade, rpm com luzes de troca de marcha e situação do carro.
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${vel.toInt()}", color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, maxLines = 1, softWrap = false)
                Text("km/h", color = NeonAzul, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(d.rpm?.toString() ?: "—", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, maxLines = 1, softWrap = false)
                    Text("RPM", color = NeonAzul, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                }
                LuzesRpm(d.rpm ?: 0)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    d.marcha?.let { Etiqueta("Marcha $it", NeonAzul) }
                    if (d.econ == true) Etiqueta("ECON", NeonVerde)
                    if (d.vsaOff == true) Etiqueta("VSA OFF", NeonAmbar)
                    if (d.pilotoAutomatico == true) Etiqueta("CRUISE", NeonVerde)
                    val f = d.falhas
                    Etiqueta(when (f) { null -> "Falhas —"; 0 -> "Sem falhas"; 1 -> "1 falha"; else -> "$f falhas" }, if (f == null) Color(0xFF8A97AD) else if (f == 0) NeonVerde else NeonVermelho, if (f == 0) Icons.Filled.CheckCircle else if (f == null) null else Icons.Filled.Warning)
                    Spacer(Modifier.weight(1f))
                    LuzesCarro(d, Modifier, 18)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(NeonAzul.copy(alpha = 0.35f)))
        // Todas as leituras que o carro está informando, em fileiras de até 6.
        Column(Modifier.fillMaxWidth().weight(1.15f), verticalArrangement = Arrangement.SpaceEvenly) {
            itens.chunked(6).forEach { fileira ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    fileira.forEach { l -> TileLeitura(l, Modifier.weight(1f)) }
                    repeat(6 - fileira.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** As leituras principais ficam sempre (com "—" se faltar); as demais só aparecem quando o carro informa. */
private fun leituras(d: DadosObd, ctx: android.content.Context): List<Leitura> {
    fun f1(v: Float?) = v?.let { "%.1f".format(BRE, it) }
    val consumo = (d.consumoMedio ?: Veiculo.obter(ctx).consumoMedio())?.let { "%.1f".format(BRE, it) } ?: "—"
    val quente = (d.tempMotor ?: 0) > 105
    val lista = mutableListOf(
        Leitura(d.tempMotor?.toString() ?: "—", "°C motor", cor = if (quente) NeonVermelho else Color.White),
        Leitura(d.tempAdmissao?.toString() ?: "—", "°C ar"),
        Leitura(f1(d.tensao) ?: "—", "V bateria", cor = if ((d.tensao ?: 14f) < 12.2f && (d.rpm ?: 0) > 400) NeonAmbar else Color.White),
        Leitura(d.nivelCombustivel?.toString() ?: "—", "% combustível"),
        Leitura(consumo, "km/l média"),
    )
    d.consumoInstantaneo?.let { lista += Leitura("%.1f".format(BRE, it), "km/l agora") }
    d.carga?.let { lista += Leitura("$it", "% carga") }
    (d.pedal ?: d.acelerador)?.let { lista += Leitura("$it", "% pedal") }
    d.map?.let { lista += Leitura("$it", "kPa coletor") }
    d.avanco?.let { lista += Leitura("%.0f".format(BRE, it), "° avanço") }
    d.stft?.let { lista += Leitura("%+.1f".format(BRE, it), "% corr. curta", cor = if (Math.abs(it) > 10f) NeonAmbar else Color.White) }
    d.ltft?.let { lista += Leitura("%+.1f".format(BRE, it), "% corr. longa", cor = if (Math.abs(it) > 10f) NeonAmbar else Color.White) }
    d.tempCambio?.let { lista += Leitura("$it", "°C câmbio", cor = if (it > 110) NeonVermelho else Color.White) }
    return lista
}

@Composable
private fun TileLeitura(l: Leitura, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(l.valor, color = l.cor, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        Text(l.rotulo, color = Color(0xFF8FA0BC), fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

/** Luzes de troca de marcha: 24 segmentos que acendem com o giro (verde até 60%, âmbar até 80%, vermelho acima; fundo de escala em 7.000 rpm). */
@Composable
private fun LuzesRpm(rpm: Int) {
    val total = 24
    val acesos = (rpm / 7000f * total).toInt().coerceIn(0, total)
    Row(Modifier.fillMaxWidth().height(16.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until total) {
            val cor = when { i < total * 0.6 -> NeonVerde; i < total * 0.8 -> NeonAmbar; else -> NeonVermelho }
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (i < acesos) cor else cor.copy(alpha = 0.14f)))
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
        Text(texto, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
