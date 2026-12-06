package br.com.civic.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.ComputadorBordo
import br.com.civic.launcher.MediaMonitor
import br.com.civic.launcher.R
import br.com.civic.launcher.obd.EstadoObd
import br.com.civic.launcher.obd.MapaCan
import br.com.civic.launcher.obd.ObdMonitor
import br.com.civic.launcher.obd.SinalCan
import org.json.JSONObject
import java.util.Locale

private val BRC = Locale("pt", "BR")

/**
 * Layout OBD "Modular + Comandos": a mesma cara do Modular, com um painel que mostra todos os comandos do carro que o app
 * monitora (setas, pisca-alerta, lanterna, faróis, freio, cinto, porta, ar-condicionado, piloto automático e câmbio P/R/N/D).
 * Enquanto esta tela está aberta, o leitor do OBD lê os sinais em rajada (cerca de 1 s por volta com o carro parado).
 */
@Composable
fun LayoutModularComandos(obd: ObdMonitor, monitor: MediaMonitor, vel: Float, aoVerFalhas: () -> Unit) {
    val ctx = LocalContext.current
    val d = obd.dados
    val mapa = remember { MapaCan.obter(ctx) }
    val cb = remember { ComputadorBordo.obter(ctx) }
    val viagem = cb.atual
    DisposableEffect(Unit) { obd.leituraAoVivo = true; onDispose { obd.leituraAoVivo = false } }

    fun mapeado(s: SinalCan) = mapa.regras[s] != null
    fun conferido(s: SinalCan) = s in mapa.confirmados

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        ModuloVelocidade(d, vel, Modifier.weight(1.05f).fillMaxHeight())

        Column(Modifier.weight(2.6f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MiniLeitura("Temp. Motor", Icons.Outlined.Thermostat, d.tempMotor?.toString() ?: "—", "°C", Modifier.weight(1f).fillMaxHeight())
                MiniLeitura("Tensão", Icons.Outlined.BatteryChargingFull, d.tensao?.let { "%.1f".format(BRC, it) } ?: "—", "V", Modifier.weight(1f).fillMaxHeight())
                MiniLeitura("Combustível", Icons.Outlined.LocalGasStation, d.nivelCombustivel?.toString() ?: "—", "%", Modifier.weight(1f).fillMaxHeight())
                MiniLeitura("Consumo", Icons.Outlined.Speed, d.consumoMedio?.let { "%.1f".format(BRC, it) } ?: "—", "km/l", Modifier.weight(1f).fillMaxHeight())
            }
            Column(Modifier.weight(1f).fillMaxWidth().cartaoSuave().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Comandos do carro", color = Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        "Luzes em sequência: lanterna → farol → neblina" + if (obd.voltaSinaisMs > 0) " · leitura a cada %.1f s".format(BRC, obd.voltaSinaisMs / 1000.0) else "",
                        color = Cores.TextoSuave, fontSize = 12.sp, maxLines = 1,
                    )
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("Seta esquerda", d.setaEsquerda, mapeado(SinalCan.SetaEsquerda), conferido(SinalCan.SetaEsquerda), "LIGADA", "desligada", true, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(painterResource(R.drawable.ic_seta), null, tint = c, modifier = m)
                    }
                    Tile("Pisca-alerta", d.alerta, mapeado(SinalCan.Alerta), conferido(SinalCan.Alerta), "LIGADO", "desligado", true, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(painterResource(R.drawable.ic_alerta), null, tint = c, modifier = m)
                    }
                    Tile("Seta direita", d.setaDireita, mapeado(SinalCan.SetaDireita), conferido(SinalCan.SetaDireita), "LIGADA", "desligada", true, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(painterResource(R.drawable.ic_seta), null, tint = c, modifier = m.graphicsLayer { scaleX = -1f })
                    }
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("Lanterna", d.farolete, mapeado(SinalCan.Farolete), conferido(SinalCan.Farolete), "LIGADA", "desligada", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(painterResource(R.drawable.ic_farolete), null, tint = c, modifier = m)
                    }
                    Tile("Farol baixo", d.farol, mapeado(SinalCan.Farol), conferido(SinalCan.Farol), "LIGADO", "desligado", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(painterResource(R.drawable.ic_farol), null, tint = c, modifier = m)
                    }
                    Tile("Neblina", d.neblina, mapeado(SinalCan.Neblina), conferido(SinalCan.Neblina), "LIGADO", "desligado", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(Icons.Filled.Cloud, null, tint = c, modifier = m)
                    }
                    Tile("Farol alto", d.farolAlto, mapeado(SinalCan.FarolAlto), conferido(SinalCan.FarolAlto), "LIGADO", "desligado", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(Icons.Filled.Lightbulb, null, tint = c, modifier = m)
                    }
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("Freio", d.freio, mapeado(SinalCan.Freio), conferido(SinalCan.Freio), "PISADO", "solto", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(Icons.Filled.Stop, null, tint = c, modifier = m)
                    }
                    TilePedal(d.pedal ?: d.acelerador, Modifier.weight(1f).fillMaxHeight())
                    Tile("Cinto", d.cinto, mapeado(SinalCan.Cinto), conferido(SinalCan.Cinto), "AFIVELADO", "solto", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(Icons.Filled.EventSeat, null, tint = c, modifier = m)
                    }
                    Tile("Porta", d.porta, mapeado(SinalCan.Porta), conferido(SinalCan.Porta), "ABERTA", "fechada", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(Icons.Filled.MeetingRoom, null, tint = c, modifier = m)
                    }
                    Tile("Ar-condicionado", d.arCondicionado, mapeado(SinalCan.ArCondicionado), conferido(SinalCan.ArCondicionado), "LIGADO", "desligado", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(Icons.Filled.AcUnit, null, tint = c, modifier = m)
                    }
                    Tile("Piloto automático", d.pilotoAutomatico, mapeado(SinalCan.Piloto), conferido(SinalCan.Piloto), "LIGADO", "desligado", false, Modifier.weight(1f).fillMaxHeight()) { c, m ->
                        Icon(painterResource(R.drawable.ic_piloto), null, tint = c, modifier = m)
                    }
                }
                // Câmbio: P R N D.
                Row(Modifier.fillMaxWidth().height(62.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Câmbio", color = Cores.TextoSuave, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(56.dp))
                    listOf('P' to SinalCan.MarchaP, 'R' to SinalCan.MarchaR, 'N' to SinalCan.MarchaN, 'D' to SinalCan.MarchaD, 'S' to SinalCan.MarchaS).forEach { (letra, s) ->
                        val ativa = d.marcha == letra && mapeado(s)
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                                .background(if (ativa) Cores.Ok.copy(alpha = 0.22f) else Cores.Chip)
                                .border(if (ativa) 2.dp else 1.dp, if (ativa) Cores.Ok else Cores.ChipBorda, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("$letra", color = if (ativa) Cores.Ok else if (mapeado(s)) Cores.Texto else Cores.TextoSuave.copy(alpha = 0.5f), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                                Text(if (!mapeado(s)) "—" else if (conferido(s)) "✓" else "?", color = Cores.TextoSuave, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                    TileCompacto("ECON", d.econ, mapeado(SinalCan.Econ), conferido(SinalCan.Econ), "ligado", "desligado", false, Modifier.weight(2.1f).fillMaxHeight()) { c, m ->
                        Icon(Icons.Filled.Eco, null, tint = c, modifier = m)
                    }
                    TileCompacto("Controle de tração (VSA)", d.vsaOff, mapeado(SinalCan.VsaOff), conferido(SinalCan.VsaOff), "DESLIGADO", "ativo", true, Modifier.weight(2.1f).fillMaxHeight()) { c, m ->
                        IconeVsaOff(c, m)
                    }
                }
            }
        }

        Column(Modifier.weight(0.95f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(0.8f).fillMaxWidth().cartaoSuave().clickable(onClick = aoVerFalhas).padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (obd.estado == EstadoObd.Conectado) Cores.Ok else if (obd.estado == EstadoObd.Demonstracao) Cores.Waze else Cores.TextoSuave))
                    Text(when (obd.estado) { EstadoObd.Conectado -> "OBD conectado"; EstadoObd.Demonstracao -> "OBD demonstração"; else -> "OBD desconectado" }, color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                Text("Sistemas monitorados", color = Cores.TextoSuave, fontSize = 12.sp)
                Text(if (d.luzMotor) "Luz de injeção acesa" else if ((d.rpm ?: 0) > 400) "Pronto para dirigir" else "Motor desligado", color = if (d.luzMotor) Cores.Amarelo else Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Column(Modifier.weight(1f).fillMaxWidth().cartaoSuave().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Nesta viagem", color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                val s = runCatching { JSONObject(viagem?.sinais.orEmpty().ifEmpty { "{}" }) }.getOrDefault(JSONObject())
                Contador("Setas à esquerda", s.optInt("setas_esquerda"), viagem != null)
                Contador("Setas à direita", s.optInt("setas_direita"), viagem != null)
                Contador("Pisca-alerta", s.optInt("pisca_alerta_vezes"), viagem != null)
                Contador("Freadas", s.optInt("freadas"), viagem != null)
                Contador("Acelerador a fundo", s.optInt("pedal_fundo_vezes"), viagem != null)
                Text("Só entram os sinais já conferidos.", color = Cores.TextoSuave, fontSize = 12.sp)
            }
            SpotifyGrande(monitor, Modifier.weight(1.1f).fillMaxWidth().cartaoSuave(RoundedCornerShape(20.dp)).padding(10.dp))
        }
    }
}

@Composable
private fun Contador(rotulo: String, valor: Int, temViagem: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(rotulo, color = Cores.TextoSuave, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
        Text(if (temViagem) "$valor" else "—", color = Cores.Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniLeitura(titulo: String, icone: ImageVector, valor: String, unidade: String, modifier: Modifier) {
    Row(modifier.cartaoSuave().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icone, null, tint = Cores.TextoSuave, modifier = Modifier.size(26.dp))
        Column {
            Text(titulo, color = Cores.TextoSuave, fontSize = 13.sp, maxLines = 1)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(valor, color = Cores.Texto, fontSize = 30.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(" $unidade", color = Cores.TextoSuave, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1)
            }
        }
    }
}

/**
 * Um comando do carro: ícone, nome e estado. Verde quando ligado; cinza quando desligado; esmaecido sem leitura; "não mapeado"
 * quando o app ainda não identificou a mensagem do carro para esse comando.
 */
@Composable
/** Pedal do acelerador ao lado do freio: barra que enche de 0 a 100 % (dado do OBD, lido a toda volta com esta tela aberta). */
private fun TilePedal(pct: Int?, modifier: Modifier) {
    val forma = RoundedCornerShape(18.dp)
    val ativo = (pct ?: 0) > 5
    val cor = when { pct == null -> Cores.TextoSuave.copy(alpha = 0.45f); pct >= 80 -> Cores.Amarelo; ativo -> Cores.Ok; else -> Cores.TextoSuave }
    Column(
        modifier.clip(forma).background(if (ativo) cor.copy(alpha = 0.16f) else Cores.Chip)
            .border(if (ativo) 2.dp else 1.dp, if (ativo) cor else Cores.ChipBorda, forma).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(width = 36.dp, height = 36.dp).clip(RoundedCornerShape(8.dp)).background(Cores.ChipBorda.copy(alpha = 0.5f)), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(((pct ?: 0).coerceIn(0, 100)) / 100f).background(cor))
        }
        Text("Acelerador", color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(if (pct == null) "sem leitura" else "$pct %", color = if (ativo) cor else Cores.TextoSuave, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("pedal · OBD", color = Cores.TextoSuave, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun Tile(
    titulo: String, estado: Boolean?, mapeado: Boolean, conferido: Boolean,
    textoLigado: String, textoDesligado: String, piscar: Boolean, modifier: Modifier,
    icone: @Composable (Color, Modifier) -> Unit,
) {
    val ligado = mapeado && estado == true
    val cor = when { !mapeado || estado == null -> Cores.TextoSuave.copy(alpha = 0.45f); estado == true -> Cores.Ok; else -> Cores.TextoSuave }
    val pisca = if (piscar && ligado) pulsar(1f, 0.3f, 450) else null
    val forma = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(forma).background(if (ligado) Cores.Ok.copy(alpha = 0.16f) else Cores.Chip)
            .border(if (ligado) 2.dp else 1.dp, if (ligado) Cores.Ok else Cores.ChipBorda, forma).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        icone(cor, Modifier.size(36.dp).graphicsLayer { alpha = pisca?.value ?: 1f })
        Text(titulo, color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(
            when { !mapeado -> "não mapeado"; estado == null -> "sem leitura"; estado == true -> textoLigado; else -> textoDesligado },
            color = if (ligado) Cores.Ok else Cores.TextoSuave, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        )
        Text(if (mapeado) (if (conferido) "✓ conferido" else "a conferir") else " ", color = Cores.TextoSuave, fontSize = 12.sp, maxLines = 1)
    }
}


/** Comando em linha (ícone e dois textos): cabe na faixa do câmbio. [alerta] pinta o estado ligado de âmbar (ex.: VSA desligado). */
@Composable
private fun TileCompacto(
    titulo: String, estado: Boolean?, mapeado: Boolean, conferido: Boolean,
    textoLigado: String, textoDesligado: String, alerta: Boolean, modifier: Modifier,
    icone: @Composable (Color, Modifier) -> Unit,
) {
    val ligado = mapeado && estado == true
    val corLigado = if (alerta) Cores.Amarelo else Cores.Ok
    val cor = when { !mapeado || estado == null -> Cores.TextoSuave.copy(alpha = 0.45f); estado == true -> corLigado; else -> Cores.TextoSuave }
    val forma = RoundedCornerShape(16.dp)
    Row(
        modifier.clip(forma).background(if (ligado) corLigado.copy(alpha = 0.18f) else Cores.Chip)
            .border(if (ligado) 2.dp else 1.dp, if (ligado) corLigado else Cores.ChipBorda, forma).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icone(cor, Modifier.size(26.dp))
        Column {
            Text(titulo, color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                when { !mapeado -> "não mapeado"; estado == null -> "sem leitura"; estado == true -> textoLigado; else -> textoDesligado } + if (mapeado && conferido) " ✓" else "",
                color = if (ligado) corLigado else Cores.TextoSuave, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        }
    }
}


/** Símbolo do painel do Civic: carro de frente com as marcas de derrapagem e a palavra OFF. */
@Composable
private fun IconeVsaOff(cor: Color, modifier: Modifier) {
    val vidro = Cores.Chip
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        androidx.compose.foundation.Canvas(Modifier.weight(1f).aspectRatio(1f)) {
            val w = size.width; val h = size.height
            val fino = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.09f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            // carroceria: capô, teto e laterais
            val carro = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.22f, h * 0.50f); lineTo(w * 0.30f, h * 0.22f); lineTo(w * 0.70f, h * 0.22f); lineTo(w * 0.78f, h * 0.50f)
                lineTo(w * 0.78f, h * 0.62f); lineTo(w * 0.22f, h * 0.62f); close()
            }
            drawPath(carro, cor)
            drawRect(vidro, androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.28f), androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.12f))
            // marcas de derrapagem em S
            for (x in listOf(0.34f, 0.66f)) {
                val marca = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * x, h * 0.68f); cubicTo(w * (x - 0.12f), h * 0.76f, w * (x + 0.12f), h * 0.84f, w * x, h * 0.98f)
                }
                drawPath(marca, cor, style = fino)
            }
        }
        Text("OFF", color = cor, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}
