package br.com.civic.launcher.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.SinaisViagem
import br.com.civic.launcher.TiposEvento
import br.com.civic.launcher.Viagem
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BRA = Locale("pt", "BR")
private val FundoEscuro = Color(0xFF0B1B3B)
private val TextoClaro = Color(0xFF9CA3AF)

@Composable
private fun corDaNota(n: Int): Color = when { n >= 90 -> Cores.Ok; n >= 75 -> Cores.Destaque; n >= 55 -> Cores.Amarelo; else -> Cores.Vermelho }

/** 33 s, 4 min, 1 h 02 min. */
private fun tempo(s: Long): String = when { s < 60 -> "$s s"; s < 3600 -> "${s / 60} min"; else -> "${s / 3600} h %02d min".format(BRA, (s % 3600) / 60) }

/**
 * Análise de condução da viagem escolhida, no mesmo desenho da versão web (Casa Tech): indicadores e resumo, nota com ranking e
 * comparação com a média, painel de eventos/temperatura/diagnóstico, gráficos (velocidade, giro do motor, temperatura, acelerador,
 * consumo e trajeto), linha do tempo e sinais do carro. Só o que a viagem mediu aparece com valor; sem OBD mostra "—".
 */
@Composable
fun AnaliseViagem(v: Viagem, historico: List<Viagem> = emptyList()) {
    val s = v.serie
    val acel = s.filter { it.acel >= 0 }.map { it.acel.toFloat() }
    val rpms = s.filter { it.rpm > 400 }.map { it.rpm }
    val temps = s.filter { it.temp >= 0 }.map { it.temp.toFloat() }
    val cons = s.filter { it.cons >= 0 }.map { it.cons / 10f }
    val vels = s.map { it.vel.toFloat() }
    val sinais = remember(v.sinais) { runCatching { SinaisViagem.de(v.sinais.ifEmpty { null }).resultado() }.getOrDefault(JSONObject()) }
    val fmtData = remember { SimpleDateFormat("dd/MM HH:mm", BRA) }
    val fmtHora = remember { SimpleDateFormat("HH:mm", BRA) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text("Análise de condução", color = Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(fmtData.format(Date(v.inicio)) + " → " + fmtHora.format(Date(v.fim)) + (if (v.demonstracao) " · demonstração" else "") + " · " + (if (v.comObd) "OBD" else "só GPS"),
                color = Cores.TextoSuave, fontSize = 14.sp)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val larga = maxWidth >= 900.dp
            val topo: @Composable (Modifier) -> Unit = { m -> Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) { Indicadores(v, acel, rpms, sinais) } }
            val nota: @Composable (Modifier) -> Unit = { m -> CartaoNota(v, historico, m) }
            val painel: @Composable () -> Unit = { PainelEscuro(v, temps, sinais, larga) }
            val graficos: @Composable () -> Unit = { Graficos(v, vels, rpms, temps, acel, cons, larga) }
            val baixo: @Composable () -> Unit = { LinhaESinais(v, sinais, larga) }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (larga) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    topo(Modifier.weight(1.45f)); nota(Modifier.weight(1f))
                } else { topo(Modifier.fillMaxWidth()); nota(Modifier.fillMaxWidth()) }
                painel()
                graficos()
                baixo()
            }
        }
    }
}

@Composable
private fun Caixa(modifier: Modifier = Modifier, escuro: Boolean = false, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(if (escuro) FundoEscuro else Cores.Chip).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp), content = conteudo,
    )
}

@Composable
private fun Dado(rotulo: String, valor: String, sub: String? = null, modifier: Modifier) {
    Caixa(modifier) {
        Text(rotulo, color = Cores.TextoSuave, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(valor, color = Cores.Texto, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        if (sub != null) Text(sub, color = Cores.TextoSuave, fontSize = 11.sp, maxLines = 2)
    }
}

@Composable
private fun Indicadores(v: Viagem, acel: List<Float>, rpms: List<Int>, sinais: JSONObject) {
    val acelMedia = acel.takeIf { it.isNotEmpty() }?.average()
    val falhas = sinais.optJSONArray("codigos_falha")?.length() ?: 0
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Dado("Acelerações bruscas", v.aceleracoes.toString(), acelMedia?.let { "acelerador médio %.0f%%".format(BRA, it) }, Modifier.weight(1f))
        Dado("RPM máximo", if (v.comObd) "%,d".format(BRA, v.rpmMaximo) else "—", if (v.comObd) "${rpms.count { it >= 4000 }} leituras em giro alto" else null, Modifier.weight(1f))
        Dado("Consumo", v.consumoMedio?.let { "%.1f km/l".format(BRA, it) } ?: "—", null, Modifier.weight(1f))
    }
    Text("Resumo da viagem", color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Dado("Velocidade média", "%.0f km/h".format(BRA, v.velMedia), null, Modifier.weight(1f))
        Dado("Distância", "%.1f km".format(BRA, v.distanciaKm), null, Modifier.weight(1f))
        Dado("Duração", br.com.civic.launcher.ComputadorBordo.duracao(v.duracaoMs), null, Modifier.weight(1f))
        Dado("Tempo em marcha lenta", if (v.comObd) tempo(v.marchaLentaMs / 1000) else "—", null, Modifier.weight(1f))
    }
    Text(
        if (falhas == 0) "Sem falhas" else "$falhas código(s) de falha",
        color = if (falhas == 0) Cores.Ok else Cores.Vermelho, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background((if (falhas == 0) Cores.Ok else Cores.Vermelho).copy(alpha = 0.15f)).padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun CartaoNota(v: Viagem, historico: List<Viagem>, modifier: Modifier) {
    val nota = v.nota
    val cor = nota?.let { corDaNota(it) } ?: Cores.TextoSuave
    val outras = historico.filter { it.inicio != v.inicio && it.nota != null }
    val media = outras.takeIf { it.isNotEmpty() }?.map { it.nota!! }?.average()
    val posicao = if (nota != null) outras.count { it.nota!! > nota } + 1 else null
    val pesos = listOf("frenagens bruscas" to 6 * v.frenagens, "acelerações bruscas" to 4 * v.aceleracoes, "excessos de velocidade" to 3 * v.excessos, "rpm elevado" to 2 * v.rpmAlto).filter { it.second > 0 }
    val mensagem = when {
        nota == null -> "Viagem curta demais para dar nota (menos de 0,5 km)."
        pesos.isEmpty() -> "Ritmo suave, sem eventos."
        nota >= 75 -> "Boa condução. Mais pesou: ${pesos.maxByOrNull { it.second }!!.first}."
        else -> "Dá para suavizar o ritmo. Mais pesou: ${pesos.maxByOrNull { it.second }!!.first}."
    }
    Caixa(modifier) {
        Text(
            when { nota == null -> "Sem nota"; nota >= 75 -> "Condução eficiente"; nota >= 55 -> "Condução com atenção"; else -> "Condução a melhorar" },
            color = cor, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(cor.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 4.dp),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(nota?.toString() ?: "—", color = Cores.Texto, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold)
                Text("%", color = Cores.TextoSuave, fontSize = 20.sp, modifier = Modifier.padding(bottom = 8.dp))
            }
            Text(mensagem, color = Cores.TextoSuave, fontSize = 14.sp, modifier = Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Cores.Borda)) {
            if (nota != null) Box(Modifier.fillMaxWidth(nota / 100f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Brush.horizontalGradient(listOf(cor.copy(alpha = 0.7f), cor))))
        }
        if (nota != null && media != null) {
            val d = Math.round(nota - media).toInt()
            Text(
                when { d > 0 -> "Esta viagem ficou $d pontos acima da média"; d < 0 -> "Esta viagem ficou ${-d} pontos abaixo da média"; else -> "Esta viagem ficou na média" },
                color = Cores.TextoSuave, fontSize = 13.sp,
            )
        }
        if (posicao != null) Text("Ranking: ${posicao}ª de ${outras.size + 1} viagens", color = Cores.TextoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun PainelEscuro(v: Viagem, temps: List<Float>, sinais: JSONObject, larga: Boolean) {
    val tempMotor = if (sinais.has("temp_motor_max")) sinais.optDouble("temp_motor_max") else temps.maxOrNull()?.toDouble()
    val tempAdm = if (sinais.has("temp_admissao_max")) sinais.optDouble("temp_admissao_max") else null
    val codigos = sinais.optJSONArray("codigos_falha")
    val eventos: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Eventos", color = Color(0xFF7DB4FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Linha2("Frenagens bruscas", v.frenagens.toString())
            Linha2("Excessos de velocidade", v.excessos.toString())
            Linha2("Mais acima do limite", "${v.excessoMaxKmh} km/h")
            Linha2("Tempo acima do limite", "${v.excessoMs / 60_000} min")
            Linha2("Velocidade máxima", "${v.velMaxima} km/h")
        }
    }
    val temperatura: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Temperatura", color = Color(0xFF7DB4FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column { Text(tempMotor?.let { "%.0f".format(BRA, it) } ?: "—", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold); Text("°C motor (máx.)", color = TextoClaro, fontSize = 11.sp) }
                Column { Text(tempAdm?.let { "%.0f".format(BRA, it) } ?: "—", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold); Text("°C admissão", color = TextoClaro, fontSize = 11.sp) }
            }
        }
    }
    val diagnostico: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Diagnóstico", color = Color(0xFF7DB4FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (codigos == null || codigos.length() == 0) Text("Nenhuma falha", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            else Text((0 until codigos.length()).joinToString(", ") { codigos.getString(it) }, color = Color(0xFFFCA5A5), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
    Caixa(Modifier.fillMaxWidth(), escuro = true) {
        if (larga) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            eventos(Modifier.weight(1f)); temperatura(Modifier.weight(1f)); diagnostico(Modifier.weight(1f))
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { eventos(Modifier.fillMaxWidth()); temperatura(Modifier.fillMaxWidth()); diagnostico(Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun Linha2(rotulo: String, valor: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(rotulo, color = Color(0xFFD1D5DB), fontSize = 13.sp)
        Text(valor, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Graficos(v: Viagem, vels: List<Float>, rpms: List<Int>, temps: List<Float>, acel: List<Float>, cons: List<Float>, larga: Boolean) {
    val semObd = "Sem OBD nesta viagem: o gráfico só existe com o adaptador."
    val ctx = LocalContext.current
    val c1: List<@Composable (Modifier) -> Unit> = listOf(
        { m -> Caixa(m) {
            Text("VELOCIDADE AO LONGO DA VIAGEM", color = Cores.TextoSuave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (vels.size >= 2) Linha(vels, Cores.Destaque, Modifier.fillMaxWidth().height(90.dp), 0f) else Text("Sem pontos suficientes.", color = Cores.TextoSuave, fontSize = 12.sp)
        } },
        { m -> Caixa(m) {
            Text("GIRO DO MOTOR (RPM)", color = Cores.TextoSuave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (rpms.size >= 2) HistogramaVertical(rpms, Modifier.fillMaxWidth().height(110.dp)) else Text(semObd, color = Cores.TextoSuave, fontSize = 12.sp)
        } },
        { m -> Caixa(m) {
            Text("TEMPERATURA DO MOTOR", color = Cores.TextoSuave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (temps.size >= 2) Linha(temps, Cores.Amarelo, Modifier.fillMaxWidth().height(90.dp)) else Text(semObd, color = Cores.TextoSuave, fontSize = 12.sp)
        } },
    )
    val c2: List<@Composable (Modifier) -> Unit> = listOf(
        { m -> Caixa(m) {
            Text("ACELERADOR (%)", color = Cores.TextoSuave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (acel.size >= 2) Linha(acel, Cores.Destaque, Modifier.fillMaxWidth().height(90.dp), 0f, 100f) else Text(semObd, color = Cores.TextoSuave, fontSize = 12.sp)
        } },
        { m -> Caixa(m) {
            Text("CONSUMO INSTANTÂNEO", color = Cores.TextoSuave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (cons.size >= 2) Linha(cons, Cores.Ok, Modifier.fillMaxWidth().height(90.dp), 0f) else Text(semObd, color = Cores.TextoSuave, fontSize = 12.sp)
        } },
        { m -> Caixa(m) {
            Text("TRAJETO", color = Cores.TextoSuave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            val la = v.latFim; val lo = v.lonFim
            if (v.latIni != null && v.lonIni != null && la != null && lo != null) {
                Text("Saída  %.4f, %.4f".format(Locale.US, v.latIni, v.lonIni), color = Cores.Texto, fontSize = 12.sp)
                Text("Chegada  %.4f, %.4f".format(Locale.US, la, lo), color = Cores.Texto, fontSize = 12.sp)
                Text("Ver no mapa", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Cores.Destaque).clickable {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$la,$lo?q=$la,$lo(Chegada)")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }.padding(horizontal = 14.dp, vertical = 6.dp))
            } else Text("Esta viagem não guardou a posição.", color = Cores.TextoSuave, fontSize = 12.sp)
        } },
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (larga) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { c1.forEach { it(Modifier.weight(1f)) } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { c2.forEach { it(Modifier.weight(1f)) } }
        } else (c1 + c2).forEach { it(Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun LinhaESinais(v: Viagem, sinais: JSONObject, larga: Boolean) {
    val linha: @Composable (Modifier) -> Unit = { m -> LinhaDoTempo(v, m) }
    val grupos: @Composable (Modifier) -> Unit = { m -> SinaisDoCarro(sinais, m) }
    if (larga) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { linha(Modifier.weight(1.25f)); grupos(Modifier.weight(1f)) }
    else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { linha(Modifier.fillMaxWidth()); grupos(Modifier.fillMaxWidth()) }
}

@Composable
private fun LinhaDoTempo(v: Viagem, modifier: Modifier) {
    val hora = remember { SimpleDateFormat("HH:mm:ss", BRA) }
    Caixa(modifier) {
        Text("LINHA DO TEMPO DA VIAGEM", color = Cores.TextoSuave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (v.eventos.isEmpty()) Text("Esta viagem não tem eventos registrados (viagens antigas não guardavam a linha do tempo).", color = Cores.TextoSuave, fontSize = 13.sp)
        v.eventos.forEach { e ->
            val info = TiposEvento.linhaDoTempo(e.tipo)
            val (cor, icone) = when (e.tipo) {
                "partida" -> Cores.Ok to Icons.Filled.PlayArrow
                "estacionou", "cambio" -> Cores.Destaque to Icons.Filled.Flag
                "colisao", "sos" -> Cores.Vermelho to Icons.Filled.Warning
                "aceleracao" -> Cores.Amarelo to Icons.Filled.Speed
                else -> Cores.Amarelo to Icons.Filled.Warning
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(cor.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(icone, null, tint = cor, modifier = Modifier.size(17.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(e.texto, color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    val conf = when (info.confianca) { "alta" -> "alta"; "media" -> "média"; "baixa" -> "baixa"; else -> info.confianca }
                    Text("${info.fonte} · Confiança $conf", color = Cores.TextoSuave, fontSize = 11.sp)
                }
                Text(hora.format(Date(e.em)), color = Cores.TextoSuave, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SinaisDoCarro(s: JSONObject, modifier: Modifier) {
    fun seg(k: String) = if (s.has(k)) tempo(s.optLong(k)) else null
    fun inteiro(k: String) = if (s.has(k)) "${s.optInt(k)} vez(es)" else null
    fun graus(k: String) = if (s.has(k)) "%.0f °C".format(BRA, s.optDouble(k)) else null
    fun volts(k: String) = if (s.has(k)) "%.1f V".format(BRA, s.optDouble(k)) else null
    fun pct(k: String) = if (s.has(k)) "%.0f %%".format(BRA, s.optDouble(k)) else null
    val grupos = listOf(
        "Freio e câmbio" to listOf("Freadas" to inteiro("freadas"), "Tempo com freio acionado" to seg("freio_s"), "Marcha P" to seg("marcha_p_s"), "Marcha R" to seg("marcha_r_s"),
            "Marcha N" to seg("marcha_n_s"), "Marcha D" to seg("marcha_d_s"), "Marcha à ré" to inteiro("re_vezes"), "Trocas de marcha" to inteiro("trocas_marcha")),
        "Motor" to listOf("Temperatura máxima do motor" to graus("temp_motor_max"), "Temperatura mínima do motor" to graus("temp_motor_min"), "Temperatura máxima da admissão" to graus("temp_admissao_max"),
            "Tensão mínima (ligado)" to volts("tensao_min_ligado"), "Tensão máxima" to volts("tensao_max"), "Carga média" to pct("carga_media_pct"),
            "Acelerador médio" to pct("acelerador_medio_pct"), "Acelerador máximo" to pct("acelerador_max_pct"), "Pedal fundo" to inteiro("pedal_fundo_vezes")),
        "Faróis e setas" to listOf("Seta esquerda" to inteiro("setas_esquerda"), "Seta direita" to inteiro("setas_direita"), "Pisca-alerta" to seg("pisca_alerta_s"), "Farol baixo" to seg("farol_baixo_s"),
            "Farol alto" to inteiro("farol_alto_vezes"), "Andando sem farol" to seg("andando_sem_farol_s")),
        "Segurança e conforto" to listOf("Andando sem cinto" to seg("sem_cinto_s"), "Porta aberta andando" to inteiro("porta_aberta_andando"), "Ar-condicionado" to seg("ar_condicionado_s"),
            "Piloto automático" to seg("piloto_automatico_s"), "Modo ECON" to seg("econ_s"), "VSA desligado" to seg("vsa_desligado_s")),
    ).map { (nome, itens) -> nome to itens.mapNotNull { (r, valor) -> valor?.let { r to it } } }.filter { it.second.isNotEmpty() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("SINAIS DO CARRO", color = Cores.TextoSuave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (grupos.isEmpty()) Caixa(Modifier.fillMaxWidth()) { Text("Esta viagem não guardou sinais do carro (precisa do OBD e dos sinais conferidos na Análise).", color = Cores.TextoSuave, fontSize = 13.sp) }
        grupos.forEach { (nome, itens) ->
            Caixa(Modifier.fillMaxWidth()) {
                Text(nome.uppercase(BRA), color = Cores.Destaque, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                itens.forEach { (r, valor) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r, color = Cores.TextoSuave, fontSize = 13.sp)
                        Text(valor, color = Cores.Texto, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Linha simples: valores ao longo da viagem. [min]/[max] fixam a escala (senão usa a faixa dos próprios dados). */
@Composable
private fun Linha(valores: List<Float>, cor: Color, modifier: Modifier, min: Float? = null, max: Float? = null) {
    Canvas(modifier) {
        if (valores.size < 2) return@Canvas
        val lo = min ?: valores.min(); var hi = max ?: valores.max()
        if (hi - lo < 1f) hi = lo + 1f
        val p = Path()
        valores.forEachIndexed { i, y ->
            val px = size.width * i / (valores.size - 1)
            val py = size.height - (y - lo) / (hi - lo) * size.height
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        drawPath(p, cor, style = Stroke(width = 2.5.dp.toPx()))
        val ultimo = valores.last()
        drawCircle(cor, 4.dp.toPx(), Offset(size.width, size.height - (ultimo - lo) / (hi - lo) * size.height))
    }
}

/** Colunas de 500 em 500 rpm (rótulo em milhares); destaque azul na zona eficiente (1.500 a 2.500) e a contagem de leituras acima de cada coluna. */
@Composable
private fun HistogramaVertical(rpms: List<Int>, modifier: Modifier) {
    val ate = ((rpms.max() / 500) + 1).coerceIn(3, 12)
    val contagem = IntArray(ate) { 0 }
    rpms.forEach { r -> contagem[(r / 500).coerceIn(0, ate - 1)]++ }
    val maior = (contagem.maxOrNull() ?: 1).coerceAtLeast(1)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            contagem.forEachIndexed { i, c ->
                val ini = i * 500
                val cor = when { ini in 1500..2499 -> Cores.Destaque; ini >= 4000 -> Cores.Vermelho; else -> Cores.Destaque.copy(alpha = 0.45f) }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    if (c > 0) Text("$c", color = Cores.TextoSuave, fontSize = 10.sp, maxLines = 1)
                    Box(Modifier.fillMaxWidth().fillMaxHeight(if (c == 0) 0.02f else (0.85f * c / maior).coerceAtLeast(0.04f)).clip(RoundedCornerShape(5.dp)).background(cor))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            contagem.forEachIndexed { i, _ -> Text("%.1f".format(Locale.US, i * 0.5), color = Cores.TextoSuave, fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1, softWrap = false) }
        }
        Text("Em mil rpm · destaque = zona eficiente (1,5 a 2,5)", color = Cores.TextoSuave, fontSize = 10.sp)
    }
}
