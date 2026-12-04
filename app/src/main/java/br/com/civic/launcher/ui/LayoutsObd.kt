package br.com.civic.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.Configuracoes
import br.com.civic.launcher.LayoutObd
import br.com.civic.launcher.MediaMonitor
import br.com.civic.launcher.Veiculo
import br.com.civic.launcher.obd.DadosObd
import br.com.civic.launcher.obd.EstadoObd
import br.com.civic.launcher.obd.ObdMonitor
import br.com.civic.launcher.obd.SeriesObd
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val BR = Locale("pt", "BR")
private fun n1(v: Float?) = v?.let { "%.1f".format(BR, it) } ?: "—"
private fun n0(v: Int?) = v?.toString() ?: "—"

/**
 * Barra de ferramentas de teste dos layouts do OBD (canto superior esquerdo): escolher o layout, ligar a demonstração
 * e escolher o adaptador. Fica fora das propostas, que seguem só o corpo das imagens.
 */
@Composable
fun SeletorLayoutObd(obd: ObdMonitor, aoEscolherAdaptador: () -> Unit, modifier: Modifier = Modifier) {
    val config = Configuracoes.obter(LocalContext.current)
    var aberto by remember { mutableStateOf(false) }
    @Composable fun pilula(texto: String, icone: ImageVector, ativo: Boolean = false, aoTocar: () -> Unit) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(if (ativo) Cores.Destaque else Cores.Cartao).border(1.dp, Cores.Borda, RoundedCornerShape(50))
                .clickable(onClick = aoTocar).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icone, null, tint = if (ativo) Color.White else Cores.Destaque, modifier = Modifier.size(18.dp))
            Text(texto, color = if (ativo) Color.White else Cores.Texto, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            pilula("Layout: ${config.layoutObd.rotulo}", Icons.Filled.Dashboard) { aberto = true }
            DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
                LayoutObd.entries.forEach { l ->
                    DropdownMenuItem(text = { Text(l.rotulo + if (l == config.layoutObd) "  ✓" else "", fontSize = 18.sp) }, onClick = { config.salvarLayoutObd(l); aberto = false })
                }
            }
        }
        pilula(if (obd.estado == EstadoObd.Demonstracao) "Parar demo" else "Demo", Icons.Filled.PlayArrow, obd.estado == EstadoObd.Demonstracao) { obd.alternarDemonstracao() }
        // Estado do adaptador com a idade da última resposta (conectado, sem resposta há X, desconectado), atualizado a cada segundo.
        val agora by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(1_000) } }
        val calado = obd.estado == EstadoObd.Conectado && obd.ultimaRespostaEm > 0 && agora - obd.ultimaRespostaEm >= 10_000
        val textoAdaptador = when {
            calado -> "Sem resposta " + br.com.civic.launcher.obd.QualidadeDados.idade(obd.ultimaRespostaEm, agora)
            obd.estado == EstadoObd.Conectado -> "Conectado"
            obd.estado == EstadoObd.Conectando || obd.estado == EstadoObd.Procurando -> "Procurando…"
            obd.estado == EstadoObd.Desconectado -> "Desconectado"
            else -> "Adaptador"
        }
        pilula(textoAdaptador, Icons.Filled.Bluetooth, obd.estado == EstadoObd.Conectado && !calado, aoEscolherAdaptador)
    }
}

/**
 * Idade dos dados do carro, em todos os layouts do OBD (canto superior direito): "Dados atuais · há 2 s" em verde ou
 * "Dados desatualizados · há 40 s" em âmbar quando o adaptador parou de responder (o valor na tela é o último que chegou).
 */
@Composable
internal fun ChipIdadeObd(obd: ObdMonitor, modifier: Modifier = Modifier) {
    val agora by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(1_000) } }
    val (texto, cor) = when {
        obd.estado == EstadoObd.Demonstracao -> "Demonstração (dados simulados)" to Cores.TextoSuave
        obd.estado != EstadoObd.Conectado -> "Sem dados do carro" to Cores.TextoSuave
        obd.ultimaRespostaEm == 0L -> "Aguardando a 1ª leitura" to Cores.TextoSuave
        agora - obd.ultimaRespostaEm >= 10_000 -> "Dados desatualizados · " + br.com.civic.launcher.obd.QualidadeDados.idade(obd.ultimaRespostaEm, agora) to Cores.Amarelo
        else -> "Dados atuais · " + br.com.civic.launcher.obd.QualidadeDados.idade(obd.ultimaRespostaEm, agora) to Cores.Ok
    }
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Cores.Cartao).border(1.dp, cor, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(cor))
        Text(texto, color = Cores.Texto, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Peças comuns (acabamento: cartões brancos com sombra suave, mostradores com moldura e brilho)
// ---------------------------------------------------------------------------------------------

private val FormaCartaoObd = RoundedCornerShape(22.dp)

/** Cartão com sombra suave e borda fina, como nas propostas. */
@Composable
internal fun Modifier.cartaoSuave(forma: androidx.compose.ui.graphics.Shape = FormaCartaoObd): Modifier =
    this.shadow(10.dp, forma, clip = false, ambientColor = Color(0x22283C64), spotColor = Color(0x33283C64))
        .clip(forma).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, forma)

internal val SombraNumero = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x22000000), Offset(0f, 6f), 16f))

/** Gráfico de linha suave com área (últimos 60 s). */
@Composable
internal fun Sparkline(valores: List<Float>, cor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (valores.size < 2) {
            drawLine(cor.copy(alpha = 0.35f), Offset(0f, size.height * 0.6f), Offset(size.width, size.height * 0.6f), 3f, StrokeCap.Round)
            return@Canvas
        }
        val lo = valores.min(); val hi = valores.max(); val faixa = (hi - lo).coerceAtLeast(2f)
        val passo = size.width / (valores.size - 1)
        val pts = valores.mapIndexed { i, v -> Offset(i * passo, size.height * 0.88f - ((v - lo) / faixa) * size.height * 0.7f) }
        val linha = Path(); val area = Path()
        linha.moveTo(pts[0].x, pts[0].y); area.moveTo(0f, size.height); area.lineTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) {
            // Curva suave entre os pontos (ponto médio como controle).
            val a = pts[i - 1]; val b = pts[i]; val meio = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
            linha.quadraticBezierTo(a.x, a.y, meio.x, meio.y); area.quadraticBezierTo(a.x, a.y, meio.x, meio.y)
        }
        linha.lineTo(pts.last().x, pts.last().y); area.lineTo(pts.last().x, pts.last().y)
        area.lineTo(size.width, size.height); area.close()
        drawPath(area, Brush.verticalGradient(listOf(cor.copy(alpha = 0.28f), cor.copy(alpha = 0.02f))))
        drawPath(linha, cor, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Mostrador premium de 270°: face com degradê e sombra, moldura clara, trilho, arco de valor em degradê com brilho,
 * marcas e números (alinhados de verdade sobre o círculo). O centro vem de [centro].
 */
@Composable
internal fun DialPremium(
    fracao: Float, rotulos: List<String>, modifier: Modifier = Modifier, zonaVermelhaDesde: Float = 2f, menores: Int = 4,
    espessuraArco: Float = 0.075f, centro: @Composable BoxScope.(Dp) -> Unit = {},
) {
    val trilho = Cores.SegVazio; val suave = Cores.TextoSuave; val verm = Cores.Vermelho
    val azul = Cores.Destaque; val azulClaro = Color(0xFF6FB3FF); val face = Cores.CartaoSolido; val borda = Cores.Borda
    // Aura da moldura: branca no tema escuro; azulada no claro (o branco some no fundo claro).
    val escuro = LocalPaleta.current.escuro
    val aura = if (escuro) Color.White else Color(0xFF4F8DF5)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val lado = minOf(maxWidth, maxHeight)
        Box(Modifier.size(lado).shadow(18.dp, CircleShape, clip = false,
                ambientColor = if (escuro) Color(0x22283C64) else Color(0x553B82F6), spotColor = if (escuro) Color(0x44283C64) else Color(0x773B82F6)).clip(CircleShape)
            .background(Brush.radialGradient(listOf(face, face, borda.copy(alpha = 0.55f)))), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2); val raio = size.minDimension / 2
                // Moldura.
                drawCircle(Brush.linearGradient(listOf(aura, if (escuro) borda else aura.copy(alpha = 0.35f), aura), Offset(0f, 0f), Offset(size.width, size.height)), raio - raio * 0.02f, c, style = Stroke(raio * 0.04f))
                val esp = raio * espessuraArco; val rArco = raio * 0.86f
                val canto = Offset(c.x - rArco, c.y - rArco); val tam = Size(rArco * 2, rArco * 2)
                drawArc(trilho.copy(alpha = 0.7f), 135f, 270f, false, canto, tam, style = Stroke(esp, cap = StrokeCap.Round))
                if (zonaVermelhaDesde < 1f) drawArc(verm.copy(alpha = 0.25f), 135f + 270f * zonaVermelhaDesde, 270f * (1f - zonaVermelhaDesde), false, canto, tam, style = Stroke(esp, cap = StrokeCap.Butt))
                val f = fracao.coerceIn(0f, 1f)
                if (f > 0f) {
                    val grad = Brush.linearGradient(listOf(azulClaro, azul), Offset(canto.x, canto.y + tam.height), Offset(canto.x + tam.width, canto.y))
                    drawArc(azul.copy(alpha = 0.16f), 135f, 270f * f, false, canto, tam, style = Stroke(esp * 2.2f, cap = StrokeCap.Round))
                    drawArc(grad, 135f, 270f * f, false, canto, tam, style = Stroke(esp, cap = StrokeCap.Round))
                }
                val passos = (rotulos.size - 1).coerceAtLeast(1) * (menores + 1)
                val rExt = rArco - esp * 0.9f
                for (i in 0..passos) {
                    val p = i / passos.toFloat(); val a = Math.toRadians(135.0 + 270.0 * p)
                    val grande = i % (menores + 1) == 0
                    val rInt = rExt - raio * (if (grande) 0.085f else 0.045f)
                    drawLine((if (p >= zonaVermelhaDesde) verm else suave).copy(alpha = if (grande) 0.9f else 0.55f),
                        Offset(c.x + rInt * cos(a).toFloat(), c.y + rInt * sin(a).toFloat()),
                        Offset(c.x + rExt * cos(a).toFloat(), c.y + rExt * sin(a).toFloat()), raio * (if (grande) 0.014f else 0.007f), StrokeCap.Round)
                }
            }
            // Números: posicionados a partir do canto (TopStart), senão o Box os centraliza e eles saem do lugar.
            val rRot = lado / 2 * 0.60f
            val caixa = lado * 0.12f
            if (rotulos.size >= 2) rotulos.forEachIndexed { k, t ->
                val p = k / (rotulos.size - 1).toFloat(); val a = Math.toRadians(135.0 + 270.0 * p)
                Box(
                    Modifier.align(Alignment.TopStart).offset(x = lado / 2 + rRot * cos(a).toFloat() - caixa / 2, y = lado / 2 + rRot * sin(a).toFloat() - caixa / 2).size(caixa),
                    contentAlignment = Alignment.Center,
                ) { Text(t, color = if (p >= zonaVermelhaDesde) Cores.Vermelho else Cores.TextoSuave, fontSize = (lado.value * 0.05f).sp, fontWeight = FontWeight.Medium, maxLines = 1) }
            }
            centro(lado)
        }
    }
}


/** Velocímetro com setas e farol em cima e o conta-giros num cartão próprio embaixo (layout Modular do OBD). */
@Composable
internal fun ModuloVelocidade(d: DadosObd, vel: Float, modifier: Modifier = Modifier) {
    Column(modifier.cartaoSuave(RoundedCornerShape(26.dp)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Velocidade", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            SetaObd(d, esquerda = true, tamanho = 32.dp)
            FarolObd(d, 24.dp)
            SetaObd(d, esquerda = false, tamanho = 32.dp)
        }
        DialPremium(vel / 200f, (0..10).map { (it * 20).toString() }, Modifier.weight(1f).fillMaxWidth(), menores = 1) { lado ->
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${vel.toInt()}", color = Cores.Texto, fontSize = (lado.value * 0.24f).sp, lineHeight = (lado.value * 0.24f).sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, maxLines = 1, style = SombraNumero)
                Text("km/h", color = Cores.TextoSuave, fontSize = (lado.value * 0.065f).sp)
            }
        }
        // Conta-giros fora do velocímetro, num cartão próprio logo abaixo.
        Row(Modifier.fillMaxWidth().cartaoSuave(RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DialPremium((d.rpm ?: 0) / 9000f, listOf("0", "2", "4", "6", "8"), Modifier.size(78.dp), zonaVermelhaDesde = 0.8f, menores = 1, espessuraArco = 0.09f)
            Column {
                Text("RPM", color = Cores.TextoSuave, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("%.1f".format(BR, (d.rpm ?: 0) / 1000f), color = Cores.Texto, fontSize = 34.sp, fontWeight = FontWeight.Medium)
                    Text(" x1000 rpm", color = Cores.TextoSuave, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
        }
    }
}

/** Setas (piscam quando ligadas; pisca-alerta acende as duas) e farol, com as luzes-espia do painel. */
@Composable
internal fun SetaObd(d: DadosObd, esquerda: Boolean, tamanho: Dp) {
    val ativa = if (d.alerta == true) true else if (esquerda) d.setaEsquerda else d.setaDireita
    LuzEspia(painterResource(br.com.civic.launcher.R.drawable.ic_seta), ativa, Color(0xFF22C55E), piscar = true, espelhar = !esquerda, tamanho = tamanho)
}

@Composable
internal fun FarolObd(d: DadosObd, tamanho: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LuzEspia(painterResource(br.com.civic.launcher.R.drawable.ic_farol), d.farol, Color(0xFF22C55E), tamanho = tamanho)
        Text(when (d.farol) { true -> "farol ligado"; false -> "farol desligado"; null -> "farol" }, color = Cores.TextoSuave, fontSize = 13.sp)
    }
}

@Composable
internal fun MiniMusica(monitor: MediaMonitor, modifier: Modifier = Modifier, tamanhoCapa: Dp = 44.dp) {
    val m = monitor.estado
    Row(modifier.cartaoSuave(RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Capa do álbum quando o Spotify informa; senão, a nota musical no mesmo espaço.
        if (m.capa != null) androidx.compose.foundation.Image(m.capa.asImageBitmap(), null,
            Modifier.size(tamanhoCapa).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Box(Modifier.size(tamanhoCapa).clip(RoundedCornerShape(12.dp)).background(Cores.Chip), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MusicNote, null, tint = Cores.Destaque, modifier = Modifier.size(tamanhoCapa * 0.58f))
        }
        Column(Modifier.weight(1f)) {
            Text(if (m.temSessao && m.titulo.isNotEmpty()) m.titulo else "Música", color = Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(if (m.temSessao) m.artista else "Nenhuma mídia", color = Cores.TextoSuave, fontSize = 13.sp, maxLines = 1)
        }
        Icon(Icons.Filled.SkipPrevious, null, tint = Cores.Destaque, modifier = Modifier.size(28.dp).clickable { monitor.anterior() })
        Box(Modifier.size(44.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Cores.Destaque).clickable { monitor.alternar() }, contentAlignment = Alignment.Center) {
            Icon(if (m.tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Icon(Icons.Filled.SkipNext, null, tint = Cores.Destaque, modifier = Modifier.size(28.dp).clickable { monitor.proxima() })
    }
}

@Composable
internal fun CartaoDiagnostico(d: DadosObd, modifier: Modifier = Modifier, aoVerFalhas: () -> Unit) {
    val n = d.codigos.size + d.codigosPendentes.size
    val ok = n == 0 && !d.luzMotor
    val cor = if (ok) Cores.Ok else Cores.Amarelo
    Row(modifier.cartaoSuave(RoundedCornerShape(16.dp)).clickable(onClick = aoVerFalhas).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Diagnóstico", color = Cores.TextoSuave, fontSize = 12.sp, maxLines = 1)
            Text(if (ok) "OK" else "$n falha(s)", color = cor, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Box(Modifier.size(28.dp).clip(CircleShape).background(cor), contentAlignment = Alignment.Center) {
            Icon(if (ok) Icons.Filled.Check else Icons.Filled.Warning, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 1) COCKPIT
// ---------------------------------------------------------------------------------------------

@Composable
fun LayoutCockpit(obd: ObdMonitor, monitor: MediaMonitor, vel: Float, compacto: Boolean = false, aoVerFalhas: () -> Unit) {
    val d = obd.dados
    val ctx = LocalContext.current
    val config = remember { Configuracoes.obter(ctx) }
    val v = remember { Veiculo.obter(ctx) }
    val linha = Cores.TextoSuave
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val altura = maxHeight
            // Os mostradores ficam abaixo dos cartões de música e diagnóstico (66 dp + folga).
            val gauge = minOf(maxHeight - 128.dp, maxWidth * (if (compacto) 0.31f else 0.255f))
            // Paisagem: morros suaves no horizonte e uma estrada larga em perspectiva (asfalto, bordas e faixas tracejadas).
            val asfalto = Cores.SegVazio; val morro = Cores.Destaque
            Canvas(Modifier.fillMaxSize()) {
                val hz = size.height * 0.50f; val cx = size.width / 2; val base = size.height
                // Cordilheiras em camadas (atrás, mais claras; na frente, mais definidas), atravessando a tela inteira.
                fun cordilheira(picos: List<Pair<Float, Float>>, alfa: Float) {
                    val p = Path().apply {
                        moveTo(0f, hz + size.height * 0.02f)
                        var xAnt = 0f; var yAnt = hz + size.height * 0.02f
                        for ((fx, fh) in picos) {
                            val x = size.width * fx; val y = hz - size.height * fh
                            quadraticBezierTo((xAnt + x) / 2, (yAnt + y) / 2 - size.height * 0.015f, x, y)
                            xAnt = x; yAnt = y
                        }
                        lineTo(size.width, hz + size.height * 0.02f); close()
                    }
                    drawPath(p, Brush.verticalGradient(listOf(morro.copy(alpha = alfa), morro.copy(alpha = alfa * 0.25f)), startY = hz - size.height * 0.22f, endY = hz + size.height * 0.02f))
                }
                cordilheira(listOf(0.05f to 0.12f, 0.16f to 0.20f, 0.27f to 0.10f, 0.38f to 0.15f, 0.50f to 0.08f, 0.62f to 0.16f, 0.74f to 0.11f, 0.86f to 0.21f, 0.97f to 0.13f), 0.13f)
                cordilheira(listOf(0.08f to 0.07f, 0.20f to 0.12f, 0.33f to 0.05f, 0.45f to 0.09f, 0.58f to 0.04f, 0.70f to 0.10f, 0.82f to 0.06f, 0.94f to 0.12f), 0.20f)
                // Asfalto.
                val topoL = size.width * 0.012f; val baseL = size.width * 0.36f
                val pista = Path().apply { moveTo(cx - topoL, hz); lineTo(cx + topoL, hz); lineTo(cx + baseL, base); lineTo(cx - baseL, base); close() }
                drawPath(pista, Brush.verticalGradient(listOf(asfalto.copy(alpha = 0.15f), asfalto.copy(alpha = 0.95f)), startY = hz, endY = base))
                // Bordas brancas.
                drawLine(Color.White.copy(alpha = 0.95f), Offset(cx - topoL, hz), Offset(cx - baseL * 0.97f, base), 5f)
                drawLine(Color.White.copy(alpha = 0.95f), Offset(cx + topoL, hz), Offset(cx + baseL * 0.97f, base), 5f)
                // Faixas tracejadas (três pistas): traços que crescem com a perspectiva.
                for (div in listOf(-1f / 3f, 1f / 3f)) {
                    var t = 0.04f
                    while (t < 1f) {
                        val t2 = (t + 0.05f + t * 0.10f).coerceAtMost(1f)
                        val x1 = cx + div * (topoL + (baseL - topoL) * t) * 2f; val x2 = cx + div * (topoL + (baseL - topoL) * t2) * 2f
                        drawLine(Color.White.copy(alpha = 0.85f), Offset(x1, hz + (base - hz) * t), Offset(x2, hz + (base - hz) * t2), 2f + 7f * t, StrokeCap.Butt)
                        t = t2 + 0.04f + t * 0.10f
                    }
                }
                // Névoa no horizonte.
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0f)), startY = hz - size.height * 0.08f, endY = hz + size.height * 0.10f),
                    Offset(0f, hz - size.height * 0.08f), Size(size.width, size.height * 0.18f))
            }
            if (compacto) Row(Modifier.align(Alignment.TopCenter).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Spotify grande (capa e controles) e o Diagnóstico menor.
                SpotifyGrande(monitor, Modifier.weight(2.3f).height(112.dp).cartaoSuave(RoundedCornerShape(20.dp)).padding(8.dp))
                CartaoDiagnostico(d, Modifier.weight(0.8f).height(60.dp), aoVerFalhas)
            } else Row(Modifier.align(Alignment.TopEnd), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SpotifyGrande(monitor, Modifier.width(440.dp).height(112.dp).cartaoSuave(RoundedCornerShape(20.dp)).padding(8.dp))
                CartaoDiagnostico(d, Modifier.width(160.dp).height(56.dp), aoVerFalhas)
            }
            DialPremium((d.rpm ?: 0) / 8000f, listOf("0", "1", "2", "3", "4", "5", "6", "7", "8"), Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 4.dp).size(gauge), zonaVermelhaDesde = 0.8f) { lado ->
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("%.2f".format(BR, (d.rpm ?: 0) / 1000f) + " × 1000", color = Cores.Texto, fontSize = (lado.value * 0.085f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("rpm", color = Cores.TextoSuave, fontSize = (lado.value * 0.06f).sp)
                }
            }
            val consumo = d.consumoInstantaneo ?: d.consumoMedio
            DialPremium((consumo ?: 0f) / 20f, listOf("0", "5", "10", "15", "20"), Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 4.dp).size(gauge)) { lado ->
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(n1(consumo), color = Cores.Texto, fontSize = (lado.value * 0.15f).sp, fontWeight = FontWeight.Bold, maxLines = 1, style = SombraNumero)
                        Text(" km/l", color = Cores.TextoSuave, fontSize = (lado.value * 0.06f).sp, modifier = Modifier.padding(bottom = (lado.value * 0.025f).dp))
                    }
                    Text("${n1(d.consumoMedio)} km/l", color = Cores.Texto, fontSize = (lado.value * 0.075f).sp, fontWeight = FontWeight.SemiBold)
                    Text("Média da viagem", color = Cores.TextoSuave, fontSize = (lado.value * 0.045f).sp)
                }
            }
            // A velocidade começa abaixo dos cartões de música e diagnóstico (que ficam no canto superior direito).
            Row(Modifier.align(Alignment.TopCenter).padding(top = 80.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            SetaObd(d, esquerda = true, tamanho = 44.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${vel.toInt()}", color = Cores.Texto, fontSize = (altura.value * 0.26f).sp, lineHeight = (altura.value * 0.26f).sp, fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic, letterSpacing = (-4).sp, maxLines = 1, style = SombraNumero)
                Text("km/h", color = Cores.TextoSuave, fontSize = 26.sp)
            }
            SetaObd(d, esquerda = false, tamanho = 44.dp)
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FarolObd(d, 26.dp)
                Text(listOf(config.ano, config.nomeCarro, config.modelo).filter { it.isNotBlank() }.joinToString(" "), color = Cores.Texto, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(if (v.kmAtual > 0) "Total %,d km".format(BR, v.kmAtual) else "Total — km", color = Cores.TextoSuave, fontSize = 16.sp)
            }
        }
        // Faixa de indicadores. Em meia tela vira uma grade de 2 linhas com nomes curtos (senão os números ficam cortados).
        fun rot(longo: String, curto: String) = if (compacto) curto else longo
        val itens = listOf(
            Triple(rot("Temp. Motor", "Motor"), n0(d.tempMotor) to "°C", Icons.Outlined.Thermostat), Triple(rot("Temp. Admissão", "Ar"), n0(d.tempAdmissao) to "°C", Icons.Outlined.DeviceThermostat),
            Triple("Tensão", n1(d.tensao) to "V", Icons.Outlined.BatteryChargingFull), Triple(rot("Combustível", "Tanque"), n0(d.nivelCombustivel) to "%", Icons.Outlined.LocalGasStation),
            Triple(rot("Carga Motor", "Carga"), n0(d.carga) to "%", Icons.Outlined.Memory), Triple("MAP", n0(d.map) to "kPa", Icons.Outlined.Speed),
            Triple("Avanço", (d.avanco?.let { "%.0f".format(BR, it) } ?: "—") to "°", Icons.Outlined.Tune),
        )
        @Composable fun celula(rotulo: String, vu: Pair<String, String>, ic: ImageVector, modifier: Modifier) {
            Row(modifier.padding(horizontal = if (compacto) 6.dp else 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compacto) 6.dp else 10.dp)) {
                Icon(ic, null, tint = linha, modifier = Modifier.size(if (compacto) 22.dp else 28.dp))
                Column {
                    Text(rotulo, color = Cores.TextoSuave, fontSize = if (compacto) 12.sp else 13.sp, maxLines = 1, softWrap = false)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(vu.first, color = Cores.Texto, fontSize = if (compacto) 22.sp else 28.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                        Text(" ${vu.second}", color = Cores.TextoSuave, fontSize = if (compacto) 11.sp else 13.sp, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        if (compacto) Column(Modifier.fillMaxWidth().cartaoSuave().padding(vertical = 4.dp)) {
            itens.chunked(4).forEach { grupo ->
                Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                    grupo.forEach { (rotulo, vu, ic) -> celula(rotulo, vu, ic, Modifier.weight(1f)) }
                    repeat(4 - grupo.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else Row(Modifier.fillMaxWidth().height(86.dp).cartaoSuave().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            itens.forEachIndexed { i, (rotulo, vu, ic) ->
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight(0.55f).background(Cores.Borda))
                celula(rotulo, vu, ic, Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 3) MODULAR
// ---------------------------------------------------------------------------------------------

@Composable
private fun CartaoMetrica(titulo: String, icone: ImageVector, valor: String, unidade: String, modifier: Modifier = Modifier, rodape: @Composable ColumnScope.() -> Unit) {
    Column(modifier.cartaoSuave().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icone, null, tint = Cores.TextoSuave, modifier = Modifier.size(22.dp))
            Text(titulo, color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(valor, color = Cores.Texto, fontSize = 40.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(" $unidade", color = Cores.TextoSuave, fontSize = 18.sp, modifier = Modifier.padding(bottom = 6.dp), maxLines = 1)
        }
        rodape()
    }
}

@Composable
fun LayoutModular(obd: ObdMonitor, monitor: MediaMonitor, vel: Float, compacto: Boolean = false, aoVerFalhas: () -> Unit) {
    val d = obd.dados
    val ctx = LocalContext.current
    val series = remember { SeriesObd.obter() }
    @Suppress("UNUSED_VARIABLE") val tique = series.versao
    val cb = remember { br.com.civic.launcher.ComputadorBordo.obter(ctx) }
    val viagem = cb.atual
    if (compacto) { ModularCompacto(obd, monitor, vel, aoVerFalhas); return }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // Velocidade e conta-giros (mesmo módulo usado na Tela Início, layout Painel).
        ModuloVelocidade(d, vel, Modifier.weight(1.12f).fillMaxHeight())
        // Cartões de indicadores.
        Column(Modifier.weight(2.3f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CartaoMetrica("Temp. Motor", Icons.Outlined.Thermostat, n0(d.tempMotor), "°C", Modifier.weight(1f).fillMaxHeight()) { Sparkline(series.serie("tempMotor"), Cores.Destaque, Modifier.fillMaxWidth().height(44.dp)) }
                CartaoMetrica("Temp. Admissão", Icons.Outlined.DeviceThermostat, n0(d.tempAdmissao), "°C", Modifier.weight(1f).fillMaxHeight()) { Sparkline(series.serie("tempAdmissao"), Cores.Destaque, Modifier.fillMaxWidth().height(44.dp)) }
                CartaoMetrica("Tensão", Icons.Outlined.BatteryChargingFull, n1(d.tensao), "V", Modifier.weight(1f).fillMaxHeight()) { Sparkline(series.serie("tensao"), Cores.Ok, Modifier.fillMaxWidth().height(44.dp)) }
            }
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CartaoMetrica("Combustível", Icons.Outlined.LocalGasStation, n0(d.nivelCombustivel), "%", Modifier.weight(1f).fillMaxHeight()) { BarraFina((d.nivelCombustivel ?: 0) / 100f, Cores.Destaque, Modifier.fillMaxWidth(), 12.dp) }
                CartaoMetrica("Carga Motor", Icons.Outlined.Memory, n0(d.carga), "%", Modifier.weight(1f).fillMaxHeight()) { BarraFina((d.carga ?: 0) / 100f, Cores.Destaque, Modifier.fillMaxWidth(), 12.dp) }
                CartaoMetrica("MAP", Icons.Outlined.Speed, n0(d.map), "kPa", Modifier.weight(1f).fillMaxHeight()) { Sparkline(series.serie("map"), Cores.Destaque, Modifier.fillMaxWidth().height(44.dp)) }
            }
            Row(Modifier.fillMaxWidth().height(90.dp).cartaoSuave().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Speed, null, tint = Cores.TextoSuave, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Velocidade média", color = Cores.Texto, fontSize = 15.sp)
                    Row(verticalAlignment = Alignment.Bottom) { Text(viagem?.velMedia?.let { "%.0f".format(BR, it) } ?: "—", color = Cores.Texto, fontSize = 32.sp, fontWeight = FontWeight.Bold); Text(" km/h", color = Cores.TextoSuave, fontSize = 16.sp, modifier = Modifier.padding(bottom = 5.dp)) }
                }
                Box(Modifier.width(1.dp).fillMaxHeight(0.6f).background(Cores.Borda))
                Icon(Icons.Outlined.Timeline, null, tint = Cores.TextoSuave, modifier = Modifier.padding(start = 20.dp).size(24.dp))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Distância viagem", color = Cores.Texto, fontSize = 15.sp)
                    Row(verticalAlignment = Alignment.Bottom) { Text(viagem?.distanciaKm?.let { "%.1f".format(BR, it) } ?: "—", color = Cores.Texto, fontSize = 32.sp, fontWeight = FontWeight.Bold); Text(" km", color = Cores.TextoSuave, fontSize = 16.sp, modifier = Modifier.padding(bottom = 5.dp)) }
                }
            }
        }
        // Coluna lateral.
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1.1f).fillMaxWidth().cartaoSuave().padding(14.dp)) {
                Text("Ponto de Ignição", color = Cores.Texto, fontSize = 15.sp)
                DialPremium(((d.avanco ?: 0f) + 10f) / 50f, emptyList(), Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp), menores = 0, espessuraArco = 0.09f) { lado ->
                    Text(d.avanco?.let { "%.0f°".format(BR, it) } ?: "—", color = Cores.Texto, fontSize = (lado.value * 0.26f).sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                }
            }
            Column(Modifier.weight(0.95f).fillMaxWidth().cartaoSuave().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
                Text("Consumo Médio", color = Cores.Texto, fontSize = 15.sp)
                Row(verticalAlignment = Alignment.Bottom) { Text(n1(d.consumoMedio), color = Cores.Texto, fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, maxLines = 1); Text(" km/l médio", color = Cores.TextoSuave, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1) }
            }
            Column(Modifier.weight(1f).fillMaxWidth().cartaoSuave().clickable(onClick = aoVerFalhas).padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (obd.estado == EstadoObd.Conectado) Cores.Ok else if (obd.estado == EstadoObd.Demonstracao) Cores.Waze else Cores.TextoSuave))
                    Text(when (obd.estado) { EstadoObd.Conectado -> "OBD conectado"; EstadoObd.Demonstracao -> "OBD demonstração"; else -> "OBD desconectado" }, color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                Text("Sistemas monitorados", color = Cores.TextoSuave, fontSize = 12.sp)
                Text(if (d.luzMotor) "Luz de injeção acesa" else if ((d.rpm ?: 0) > 400) "Pronto para dirigir" else "Motor desligado", color = if (d.luzMotor) Cores.Amarelo else Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            SpotifyGrande(monitor, Modifier.weight(1f).fillMaxWidth().cartaoSuave(RoundedCornerShape(20.dp)).padding(10.dp))
        }
    }
}

/** Cartão de leitura para meia tela: título curto, número médio e um detalhe fino (nada quebra linha). */
@Composable
private fun CartaoMetricaCompacta(titulo: String, icone: ImageVector, valor: String, unidade: String, modifier: Modifier = Modifier, rodape: @Composable ColumnScope.() -> Unit) {
    Column(modifier.cartaoSuave().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icone, null, tint = Cores.TextoSuave, modifier = Modifier.size(18.dp))
            Text(titulo, color = Cores.Texto, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(valor, color = Cores.Texto, fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            Text(" $unidade", color = Cores.TextoSuave, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1, softWrap = false)
        }
        rodape()
    }
}

/**
 * Modular em meia tela: velocímetro com RPM à esquerda, seis cartões de leitura em duas colunas à direita,
 * consumo e viagem embaixo e o Spotify com o diagnóstico no pé. Mesmo visual de cartões da versão em tela cheia.
 */
@Composable
private fun ModularCompacto(obd: ObdMonitor, monitor: MediaMonitor, vel: Float, aoVerFalhas: () -> Unit) {
    val d = obd.dados
    val ctx = LocalContext.current
    val series = remember { SeriesObd.obter() }
    @Suppress("UNUSED_VARIABLE") val tique = series.versao
    val viagem = remember { br.com.civic.launcher.ComputadorBordo.obter(ctx) }.atual
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1.6f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModuloVelocidade(d, vel, Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CartaoMetricaCompacta("Motor", Icons.Outlined.Thermostat, n0(d.tempMotor), "°C", Modifier.weight(1f).fillMaxHeight()) { Sparkline(series.serie("tempMotor"), Cores.Destaque, Modifier.fillMaxWidth().height(16.dp)) }
                    CartaoMetricaCompacta("Ar", Icons.Outlined.DeviceThermostat, n0(d.tempAdmissao), "°C", Modifier.weight(1f).fillMaxHeight()) { Sparkline(series.serie("tempAdmissao"), Cores.Destaque, Modifier.fillMaxWidth().height(16.dp)) }
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CartaoMetricaCompacta("Tensão", Icons.Outlined.BatteryChargingFull, n1(d.tensao), "V", Modifier.weight(1f).fillMaxHeight()) { Sparkline(series.serie("tensao"), Cores.Ok, Modifier.fillMaxWidth().height(16.dp)) }
                    CartaoMetricaCompacta("Tanque", Icons.Outlined.LocalGasStation, n0(d.nivelCombustivel), "%", Modifier.weight(1f).fillMaxHeight()) { BarraFina((d.nivelCombustivel ?: 0) / 100f, Cores.Destaque, Modifier.fillMaxWidth(), 8.dp) }
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CartaoMetricaCompacta("Carga", Icons.Outlined.Memory, n0(d.carga), "%", Modifier.weight(1f).fillMaxHeight()) { BarraFina((d.carga ?: 0) / 100f, Cores.Destaque, Modifier.fillMaxWidth(), 8.dp) }
                    CartaoMetricaCompacta("MAP", Icons.Outlined.Speed, n0(d.map), "kPa", Modifier.weight(1f).fillMaxHeight()) { Sparkline(series.serie("map"), Cores.Destaque, Modifier.fillMaxWidth().height(16.dp)) }
                }
            }
        }
        Row(Modifier.weight(0.45f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CartaoMetricaCompacta("Consumo médio", Icons.Outlined.Speed, n1(d.consumoMedio), "km/l", Modifier.weight(1f).fillMaxHeight()) {}
            CartaoMetricaCompacta("Média da viagem", Icons.Outlined.Timeline, viagem?.velMedia?.let { "%.0f".format(BR, it) } ?: "—", "km/h", Modifier.weight(1f).fillMaxHeight()) {}
            CartaoMetricaCompacta("Distância", Icons.Outlined.Timeline, viagem?.distanciaKm?.let { "%.1f".format(BR, it) } ?: "—", "km", Modifier.weight(1f).fillMaxHeight()) {}
        }
        // Spotify grande (capa e controles) e o Diagnóstico menor.
        Row(Modifier.fillMaxWidth().height(112.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SpotifyGrande(monitor, Modifier.weight(2.3f).fillMaxHeight().cartaoSuave(RoundedCornerShape(20.dp)).padding(8.dp))
            CartaoDiagnostico(d, Modifier.weight(0.8f).height(60.dp), aoVerFalhas)
        }
    }
}

@Composable
private fun MiniMusicaVertical(monitor: MediaMonitor, modifier: Modifier) {
    val m = monitor.estado
    Column(modifier.cartaoSuave().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(br.com.civic.launcher.R.drawable.ic_spotify), null, tint = Cores.Spotify, modifier = Modifier.size(20.dp))
            Text("Spotify", color = Cores.Texto, fontSize = 15.sp)
        }
        Text(if (m.temSessao && m.titulo.isNotEmpty()) m.titulo else "Nada tocando", color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.SkipPrevious, null, tint = Cores.Texto, modifier = Modifier.size(30.dp).clickable { monitor.anterior() })
            Box(Modifier.size(46.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Cores.Destaque).clickable { monitor.alternar() }, contentAlignment = Alignment.Center) {
                Icon(if (m.tocando) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Icon(Icons.Filled.SkipNext, null, tint = Cores.Texto, modifier = Modifier.size(30.dp).clickable { monitor.proxima() })
        }
    }
}
