package br.com.civic.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.MediaMonitor
import br.com.civic.launcher.Sensores
import br.com.civic.launcher.obd.ObdMonitor
import br.com.civic.launcher.obd.VelocidadeVeiculo

/**
 * Painel horizontal sobreposto ao mapa, Modelos A (completo, 952×110 dp) e B (minimalista, 952×92 dp), conforme a especificação de design.
 * As medidas estão em dp da densidade de referência (1000×600 dp na tela de 2000×1200 px); [fator] = px por dp dessa referência
 * e a escala de fonte é fixa em 1,0, para o layout não estourar.
 */
private object PaletaPainel {
    fun fundo(escuro: Boolean) = if (escuro) Color(0xF50F1E33) else Color(0x9E0D1A2B)
    fun cartao(escuro: Boolean) = if (escuro) Color(0x0FFFFFFF) else Color(0x1FFFFFFF)
    fun divisor(escuro: Boolean) = if (escuro) Color(0x2EFFFFFF) else Color(0x38FFFFFF)
    fun primario(escuro: Boolean) = if (escuro) Color(0xFFEAF2FF) else Color.White
    fun secundario(escuro: Boolean) = if (escuro) Color(0xFF8FB3D9) else Color(0xFFBFDBFE)
    fun ok(escuro: Boolean) = if (escuro) Color(0xFF34D399) else Color(0xFF6EE7B7)
    val Atencao = Color(0xFFFBBF24)
    val Critico = Color(0xFFF87171)
    val Spotify = Color(0xFF1DB954)
    val Favorito = Color(0xFFEC4899)
}

@Composable
fun PainelModelo(
    modeloA: Boolean, fator: Float, sensores: Sensores, monitor: MediaMonitor, obd: ObdMonitor, fundoEscuro: Boolean,
    aoVoltarInicio: () -> Unit, aoAlternarPosicao: () -> Unit, aoFechar: () -> Unit,
) {
    CompositionLocalProvider(LocalDensity provides Density(fator, 1f)) {
        val e = fundoEscuro
        val altura = if (modeloA) 110.dp else 92.dp
        val forma = RoundedCornerShape(if (modeloA) 12.dp else 10.dp)
        val borda = if (modeloA) BorderStroke(1.5.dp, Color(0xFF4DA3FF)) else BorderStroke(1.dp, Color(0x6BFFFFFF))
        Row(
            Modifier.width(952.dp).height(altura).clip(forma).background(PaletaPainel.fundo(e)).border(borda, forma)
                .padding(vertical = if (modeloA) 11.dp else 8.dp, horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val d = obd.dados
            val vel = VelocidadeVeiculo.kmh(obd, sensores)?.toInt() ?: 0
            if (modeloA) {
                Velocimetro(vel, d.rpm, e)
                Divisor(e, 72.dp)
                BlocoRpmA(d.rpm, d.tempMotor, d.tensao, d.consumoInstantaneo, d.consumoMedio, e)
                Divisor(e, 72.dp)
                ClimaBloco(sensores, 136.dp, 36.dp, 20, e, comCondicao = true)
                Divisor(e, 72.dp)
            } else {
                Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Rotulo("VELOCIDADE", e)
                    Text("$vel", color = PaletaPainel.primario(e), fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    Text("km/h", color = PaletaPainel.secundario(e), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Divisor(e, 60.dp)
                BlocoRpmB(d.rpm, e)
                Divisor(e, 60.dp)
                Row(Modifier.width(126.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Capsula("TEMP.", d.tempMotor?.let { "$it °C" } ?: "--", corTemp(d.tempMotor, e), 60.dp, 36.dp, 13, e)
                    Capsula("BATERIA", d.tensao?.let { "%.1f V".format(java.util.Locale("pt", "BR"), it) } ?: "--", corBateria(d.tensao, d.rpm, e), 60.dp, 36.dp, 13, e)
                }
                Divisor(e, 60.dp)
                ClimaBloco(sensores, 104.dp, 34.dp, 18, e, comCondicao = false)
                Divisor(e, 60.dp)
            }
            Spotify(monitor, modeloA, e, aoVoltarInicio, aoAlternarPosicao, aoFechar, Modifier.weight(1f))
        }
    }
}

@Composable private fun Divisor(e: Boolean, altura: Dp) = Box(Modifier.width(1.dp).height(altura).background(PaletaPainel.divisor(e)))

@Composable private fun Rotulo(texto: String, e: Boolean) =
    Text(texto, color = PaletaPainel.secundario(e), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, maxLines = 1)

private fun corTemp(t: Int?, e: Boolean) = when { t == null -> if (e) Color(0xFFEAF2FF) else Color.White; t >= 110 -> PaletaPainel.Critico; t >= 105 -> PaletaPainel.Atencao; else -> PaletaPainel.ok(e) }
private fun corBateria(v: Float?, rpm: Int?, e: Boolean) = when { v == null -> if (e) Color(0xFFEAF2FF) else Color.White; v < 12.4f && (rpm ?: 0) > 0 -> PaletaPainel.Atencao; else -> PaletaPainel.ok(e) }

/** Pílula/cápsula de dado: só a cor do valor e da borda muda no alerta; o tamanho nunca. */
@Composable
private fun Capsula(rotulo: String, valor: String, cor: Color, largura: Dp, altura: Dp, tamanhoValor: Int, e: Boolean) {
    val forma = RoundedCornerShape(6.dp)
    Column(
        Modifier.width(largura).height(altura).clip(forma).background(PaletaPainel.cartao(e)).border(1.dp, cor.copy(alpha = 0.55f), forma).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(rotulo, color = PaletaPainel.secundario(e), fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Text(valor, color = cor, fontSize = tamanhoValor.sp, lineHeight = (tamanhoValor + 2).sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

@Composable
private fun Velocimetro(vel: Int, rpm: Int?, e: Boolean) {
    Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Medidor((vel / 220f).coerceIn(0f, 1f), PaletaPainel.Spotify.copy(alpha = 0f).let { Color(0xFF4DA3FF) }, Modifier.size(72.dp), espessura = 6.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("KM", color = PaletaPainel.secundario(e), fontSize = 9.sp, fontWeight = FontWeight.Black)
                Text("$vel", color = PaletaPainel.primario(e), fontSize = 30.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
        val eco = br.com.civic.launcher.obd.EcoConducao.obter().nivel
        if (eco != null) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("ECO", color = PaletaPainel.secundario(e), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
            Box(Modifier.size(7.dp).clip(CircleShape).background(eco.cor))
        } else Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun BarraRpm(rpm: Int?, altura: Dp, e: Boolean) {
    val f = ((rpm ?: 0) / 8000f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(altura).clip(RoundedCornerShape(50)).background(PaletaPainel.cartao(e).copy(alpha = 0.25f))) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(if (f >= 0.85f) PaletaPainel.Critico else Color(0xFF4DA3FF)))
    }
}

@Composable
private fun BlocoRpmA(rpm: Int?, temp: Int?, tensao: Float?, consumo: Float?, media: Float?, e: Boolean) {
    val br = java.util.Locale("pt", "BR")
    Column(Modifier.width(168.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.height(16.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Rotulo("RPM", e)
            Text(rpm?.let { "%,d".format(br, it) } ?: "--", color = PaletaPainel.primario(e), fontSize = 16.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text("rpm", color = PaletaPainel.secundario(e), fontSize = 10.sp, modifier = Modifier.padding(bottom = 1.dp))
        }
        BarraRpm(rpm, 8.dp, e)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Capsula("TEMP.", temp?.let { "$it °C" } ?: "--", corTemp(temp, e), 52.dp, 28.dp, 14, e)
            Capsula("BATERIA", tensao?.let { "%.1f V".format(br, it) } ?: "--", corBateria(tensao, rpm, e), 52.dp, 28.dp, 14, e)
            Capsula("CONSUMO", consumo?.let { "%.1f".format(br, it) } ?: "--", if (e) Color(0xFFEAF2FF) else Color.White, 52.dp, 28.dp, 14, e)
        }
        Text(media?.let { "Média %.1f km/L".format(br, it) } ?: "", color = PaletaPainel.secundario(e), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun BlocoRpmB(rpm: Int?, e: Boolean) {
    Column(Modifier.width(112.dp), verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
        Rotulo("RPM", e)
        Text(rpm?.let { "%,d".format(java.util.Locale("pt", "BR"), it) } ?: "--", color = PaletaPainel.primario(e), fontSize = 16.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
        BarraRpm(rpm, 7.dp, e)
    }
}

@Composable
private fun ClimaBloco(sensores: Sensores, largura: Dp, caixa: Dp, tamanhoTemp: Int, e: Boolean, comCondicao: Boolean) {
    val c = sensores.clima
    Row(Modifier.width(largura), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(caixa).clip(RoundedCornerShape(6.dp)).background(PaletaPainel.cartao(e)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Cloud, null, tint = PaletaPainel.primario(e), modifier = Modifier.size(caixa * 0.6f))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(c?.let { "${it.temperatura}°" } ?: "--", color = PaletaPainel.primario(e), fontSize = tamanhoTemp.sp, lineHeight = (tamanhoTemp + 2).sp, fontWeight = FontWeight.Black, maxLines = 1)
            if (comCondicao) Text(c?.condicao?.texto ?: "", color = PaletaPainel.primario(e), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c?.let { "Máx ${it.maxima}° · Mín ${it.minima}°" } ?: "", color = PaletaPainel.secundario(e), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Spotify(
    monitor: MediaMonitor, modeloA: Boolean, e: Boolean,
    aoVoltarInicio: () -> Unit, aoAlternarPosicao: () -> Unit, aoFechar: () -> Unit, modifier: Modifier,
) {
    val m = monitor.estado
    val forma = RoundedCornerShape(if (modeloA) 10.dp else 9.dp)
    val capa = if (modeloA) 64.dp else 60.dp
    Row(
        modifier.fillMaxHeight().clip(forma).background(PaletaPainel.Spotify.copy(alpha = 0.10f)).border(1.5.dp, Color(0xFF4ADE80).copy(alpha = 0.45f), forma).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (modeloA) 12.dp else 10.dp),
    ) {
        Box(Modifier.size(capa).clip(RoundedCornerShape(if (modeloA) 8.dp else 7.dp)).background(PaletaPainel.cartao(e)), contentAlignment = Alignment.Center) {
            if (m.capa != null) Image(m.capa.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Filled.MusicNote, null, tint = PaletaPainel.Spotify, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
            Text(if (m.tocando) "SPOTIFY · TOCANDO" else "SPOTIFY", color = PaletaPainel.Spotify, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, maxLines = 1)
            Text(if (m.temSessao && m.titulo.isNotEmpty()) m.titulo else "Nada tocando", color = PaletaPainel.primario(e), fontSize = if (modeloA) 15.sp else 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (m.temSessao) m.artista else "", color = PaletaPainel.secundario(e), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (modeloA && m.temSessao && m.duracao > 0) {
                Spacer(Modifier.height(2.dp))
                BarraProgresso(m, mostrarTempos = false, trilho = PaletaPainel.cartao(e).copy(alpha = 0.3f), progresso = PaletaPainel.Spotify)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Botao(Icons.Filled.SkipPrevious, 48.dp, 20.dp, Color(0x14FFFFFF), PaletaPainel.primario(e)) { monitor.anterior() }
            Botao(if (m.tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (modeloA) 56.dp else 52.dp, if (modeloA) 24.dp else 22.dp, PaletaPainel.Spotify, Color.White) { monitor.alternar() }
            Botao(Icons.Filled.SkipNext, 48.dp, 20.dp, Color(0x14FFFFFF), PaletaPainel.primario(e)) { monitor.proxima() }
            val fav = m.curtida
            Botao(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, 48.dp, 20.dp, if (fav) PaletaPainel.Favorito else Color(0x14FFFFFF), if (fav) Color.White else PaletaPainel.primario(e).copy(alpha = if (m.acaoCurtir != null) 1f else 0.4f)) { monitor.curtir() }
        }
        // Início, posição (topo ⇄ baixo) e fechar: pequenos, na ponta direita (fora da especificação, mas necessários para operar o painel).
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Mini(Icons.Filled.Home, PaletaPainel.primario(e), aoVoltarInicio)
            Mini(Icons.Filled.OpenWith, PaletaPainel.primario(e), aoAlternarPosicao)
            Mini(Icons.Filled.Close, PaletaPainel.primario(e), aoFechar)
        }
    }
}

@Composable
private fun Botao(icone: ImageVector, diametro: Dp, tamanhoIcone: Dp, fundo: Color, cor: Color, aoTocar: () -> Unit) {
    Box(Modifier.size(diametro).clip(CircleShape).background(fundo).toqueSuave(aoTocar), contentAlignment = Alignment.Center) {
        Icon(icone, null, tint = cor, modifier = Modifier.size(tamanhoIcone))
    }
}

@Composable
private fun Mini(icone: ImageVector, cor: Color, aoTocar: () -> Unit) {
    Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).toqueSuave(aoTocar), contentAlignment = Alignment.Center) {
        Icon(icone, null, tint = cor.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
    }
}
