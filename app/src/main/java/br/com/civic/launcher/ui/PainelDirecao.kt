package br.com.civic.launcher.ui

import br.com.civic.launcher.obd.VelocidadeVeiculo
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import br.com.civic.launcher.R
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.CondicaoClima
import br.com.civic.launcher.MediaMonitor
import br.com.civic.launcher.Sensores
import br.com.civic.launcher.obd.ObdMonitor
import kotlinx.coroutines.delay
import java.util.Date

// Só o fundo do painel e o cartão da música são translúcidos; a barra de botões é opaca.
private const val OPACIDADE_FUNDO = 0.68f
private const val OPACIDADE_CARTAO = 0.78f

/** Onde o painel fica na tela. Automático: à direita com a tela deitada, embaixo com a tela em pé. */
enum class PosicaoPainel(val rotulo: String) {
    Automatico("Auto"), Direita("Direita"), Esquerda("Esquerda"), Topo("Topo"), Baixo("Baixo");

    fun resolver(telaEmPaisagem: Boolean): PosicaoPainel =
        if (this == Automatico) (if (telaEmPaisagem) Direita else Baixo) else this

    /** Coluna lateral (true) ou faixa (false). */
    val vertical: Boolean get() = this == Direita || this == Esquerda

    /** Ordem do botão da barra: direita → baixo → esquerda → topo. */
    fun proxima(): PosicaoPainel = when (this) {
        Direita -> Baixo
        Baixo -> Esquerda
        Esquerda -> Topo
        Topo, Automatico -> Direita
    }

    companion object {
        private const val ARQUIVO = "preferencias"
        private const val CHAVE = "posicao_painel"

        fun ler(ctx: Context): PosicaoPainel = runCatching {
            valueOf(ctx.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE).getString(CHAVE, null) ?: "")
        }.getOrDefault(Automatico)

        fun salvar(ctx: Context, posicao: PosicaoPainel) {
            ctx.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE).edit().putString(CHAVE, posicao.name).apply()
        }
    }
}

/**
 * Tamanho do painel sobre o Waze: na coluna, fração da largura da tela; na faixa (topo/baixo), altura em dp.
 * A faixa Compacta é uma barra fina de uma linha só.
 */
enum class TamanhoPainel(val fracaoLargura: Float, val alturaFaixaDp: Int, val rotulo: String) {
    // Os três de sempre e as larguras maiores (30%, 40% e metade da tela): quanto maior, mais informações nos estilos novos.
    Compacto(0.22f, 64, "22%"), Medio(0.28f, 120, "28%"), P30(0.30f, 140, "30%"), Grande(0.36f, 190, "36%"), P40(0.40f, 220, "40%"), P50(0.50f, 260, "50%");

    fun proximo() = entries[(ordinal + 1) % entries.size]

    companion object {
        private const val ARQUIVO = "preferencias"
        private const val CHAVE = "tamanho_painel"

        fun ler(ctx: Context): TamanhoPainel = runCatching {
            valueOf(ctx.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE).getString(CHAVE, null) ?: "")
        }.getOrDefault(Medio)

        fun salvar(ctx: Context, tamanho: TamanhoPainel) {
            ctx.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE).edit().putString(CHAVE, tamanho.name).apply()
        }
    }
}

/** Estilo do painel: o Clássico de sempre e dois novos, que mostram mais informações quanto mais largo o painel. */
enum class EstiloPainel(val rotulo: String, val descricao: String) {
    Classico("Clássico", "Velocidade e Spotify (o de sempre)."),
    Completo("Completo", "Velocímetro grande, setas e farol, leituras do carro, viagem, clima e o Spotify com a capa."),
    Cartoes("Cartões", "Tudo em cartões: velocidade, rpm, motor, tensão, combustível, consumo, autonomia, viagem, clima e Spotify."),
    Dividido("Dividido", "Duas áreas: o Spotify de um lado e, do outro, velocidade, setas e farol, dados do motor e atalhos do carro (volume, mudo, estacionado)."),
    ModeloA("Modelo A", "Faixa horizontal completa (topo ou baixo): velocímetro, rpm, temperatura, bateria, consumo, clima e Spotify ampliado com favoritar."),
    ModeloB("Modelo B", "Faixa horizontal minimalista (topo ou baixo): velocidade grande, rpm, temperatura, bateria, clima e Spotify ampliado com favoritar.");

    /** Os modelos A e B são faixas de tamanho fixo (topo ou baixo), desenhadas por [PainelModelo]. */
    val ehModelo get() = this == ModeloA || this == ModeloB

    companion object {
        fun ler(ctx: Context): EstiloPainel = runCatching { valueOf(ctx.getSharedPreferences("preferencias", Context.MODE_PRIVATE).getString("estilo_painel", null) ?: "") }.getOrDefault(Classico)
        fun salvar(ctx: Context, v: EstiloPainel) { ctx.getSharedPreferences("preferencias", Context.MODE_PRIVATE).edit().putString("estilo_painel", v.name).apply() }
    }
}

/** Fundo do painel: transparente (o mapa aparece por trás, como sempre) ou escuro (opaco, mais legível ao sol). */
enum class FundoPainel(val rotulo: String) {
    Transparente("Transparente"), Escuro("Escuro");

    companion object {
        fun ler(ctx: Context): FundoPainel = runCatching { valueOf(ctx.getSharedPreferences("preferencias", Context.MODE_PRIVATE).getString("fundo_painel", null) ?: "") }.getOrDefault(Transparente)
        fun salvar(ctx: Context, v: FundoPainel) { ctx.getSharedPreferences("preferencias", Context.MODE_PRIVATE).edit().putString("fundo_painel", v.name).apply() }
    }
}

/**
 * Modo Direção: painel sobre o Waze. Em cima, uma barra opaca e pequena (Início, hora/clima, formato, tamanho, Fechar);
 * embaixo, a velocidade em uma linha e o Spotify ocupando o resto.
 */
@Composable
fun PainelDirecao(
    sensores: Sensores,
    monitor: MediaMonitor,
    obd: ObdMonitor,
    aoVoltarInicio: () -> Unit,
    aoAlternarTamanho: () -> Unit,
    aoAlternarPosicao: () -> Unit,
    aoFechar: () -> Unit,
    estilo: EstiloPainel = EstiloPainel.Classico,
    fundoEscuro: Boolean = false,
) {
    if (estilo != EstiloPainel.Classico) {
        // Estilos novos: a mesma barra de cima (Início, hora, posição, tamanho, fechar) e o conteúdo que cresce com a largura.
        PainelNovo(sensores, monitor, obd, estilo, fundoEscuro) { mostrarIndicadores ->
            BarraSuperior(sensores, obd, mostrarIndicadores, aoVoltarInicio, aoAlternarTamanho, aoAlternarPosicao, aoFechar)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Cores.Fundo.copy(alpha = if (fundoEscuro) 0.97f else OPACIDADE_FUNDO))) {
        val larga = maxWidth > maxHeight
        val alto = maxHeight // guardado aqui: dentro da coluna aninhada o Kotlin não permite ler maxHeight
        if (larga && alto < 140.dp) {
            BarraFina(sensores, monitor, obd, aoVoltarInicio, aoAlternarTamanho, aoAlternarPosicao, aoFechar)
        } else Column(Modifier.fillMaxSize()) {
            BarraSuperior(sensores, obd, mostrarIndicadores = larga, aoVoltarInicio, aoAlternarTamanho, aoAlternarPosicao, aoFechar)
            BannerAlerta(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp), compacto = true)
            if (larga) {
                // Faixa larga (tela em retrato): velocidade à esquerda, música ocupa o resto.
                Row(Modifier.weight(1f).fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Velocidade(sensores, obd, Modifier.width(110.dp).fillMaxHeight())
                    Musica(monitor, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                // Coluna estreita (tela em paisagem): velocidade numa linha e a música com todo o resto.
                Column(Modifier.weight(1f).fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Com espaço de sobra (tablet), o velocímetro cresce e a música desce.
                    if (alto > 460.dp) VelocimetroGrande(sensores, obd, Modifier.weight(0.85f).fillMaxWidth())
                    else Velocidade(sensores, obd, Modifier.fillMaxWidth())
                    // Setas e farol entre a velocidade e o Spotify.
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { IndicadoresVeiculo(obd, tamanho = 34.dp) }
                    Musica(monitor, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        // "Estacionado" (só com o carro parado); na faixa fina não cabe, lá fica só a Home.
        if (!(larga && alto < 140.dp)) BotaoEstacionado(sensores, obd, Modifier.align(Alignment.BottomEnd).padding(8.dp))
    }
}

/**
 * Painel em faixa fina (≈ 64 dp): tudo numa linha — Início, velocidade, música com controles,
 * hora e os botões de posição, tamanho e fechar. Ocupa o mínimo da tela do mapa.
 */
@Composable
private fun BarraFina(
    sensores: Sensores, monitor: MediaMonitor, obd: ObdMonitor,
    aoVoltarInicio: () -> Unit, aoAlternarTamanho: () -> Unit, aoAlternarPosicao: () -> Unit, aoFechar: () -> Unit,
) {
    val ctx = LocalContext.current
    var agora by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { agora = Date(); delay(1_000) } }
    val hora = DateFormat.getTimeFormat(ctx).format(agora)
    val vel = (VelocidadeVeiculo.kmh(obd, sensores) ?: 0f)
    val m = monitor.estado
    BoxWithConstraints(Modifier.fillMaxSize().background(Cores.CartaoSolido).padding(horizontal = 8.dp, vertical = 6.dp)) {
        val curta = maxWidth < 620.dp
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotaoPequeno(Icons.Filled.Home, "Início", aoVoltarInicio)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${vel.toInt()}", color = br.com.civic.launcher.obd.EcoConducao.obter().nivel?.cor ?: Cores.Texto, fontSize = 30.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                Text(" km/h", color = Cores.TextoSuave, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
            }
            IndicadoresVeiculo(obd)
            if (m.capa != null) {
                Image(m.capa.asImageBitmap(), null, Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
            }
            // Com alerta do motor, a faixa ocupa o lugar do título da música.
            if (br.com.civic.launcher.obd.AlertasMotor.obter(ctx).atual != null) {
                BannerAlerta(Modifier.weight(1f), compacto = true)
            } else Column(Modifier.weight(1f)) {
                Text(if (m.temSessao && m.titulo.isNotEmpty()) m.titulo else "Spotify", color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (m.temSessao) m.artista else "Nada tocando", color = Cores.TextoSuave, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Controle(Icons.Filled.SkipPrevious, 36.dp, Cores.TextoSuave) { monitor.anterior() }
            Controle(if (m.tocando) Icons.Filled.PauseCircleFilled else Icons.Filled.PlayCircleFilled, 46.dp, Cores.Spotify) { monitor.alternar() }
            Controle(Icons.Filled.SkipNext, 36.dp, Cores.TextoSuave) { monitor.proxima() }
            if (!curta) Text(hora, color = Cores.Texto, fontSize = 15.sp, fontFamily = FonteTitulo, maxLines = 1)
            BotaoPequeno(Icons.Filled.Settings, "Configurar o painel") { ctx.startActivity(android.content.Intent(ctx, br.com.civic.launcher.ConfigDirecaoActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            BotaoPequeno(Icons.Filled.OpenWith, "Mudar posição do painel", aoAlternarPosicao)
            BotaoPequeno(Icons.Filled.OpenInFull, "Tamanho do painel", aoAlternarTamanho)
            BotaoPequeno(Icons.Filled.Close, "Fechar", aoFechar)
        }
    }
}

@Composable
private fun BarraSuperior(sensores: Sensores, obd: ObdMonitor, mostrarIndicadores: Boolean, aoVoltarInicio: () -> Unit, aoAlternarTamanho: () -> Unit, aoAlternarPosicao: () -> Unit, aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    var agora by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { agora = Date(); delay(1_000) } }
    val hora = DateFormat.getTimeFormat(ctx).format(agora)
    val clima = sensores.clima

    BoxWithConstraints(Modifier.fillMaxWidth().background(Cores.CartaoSolido).padding(horizontal = 6.dp, vertical = 5.dp)) {
        val estreita = maxWidth < 270.dp
        val cabeIndicadores = maxWidth >= 360.dp
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotaoPequeno(Icons.Filled.Home, "Início", aoVoltarInicio)
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!estreita && clima != null) {
                    val (icone, cor) = iconeClima(clima.condicao)
                    Icon(icone, null, tint = cor, modifier = Modifier.size(18.dp))
                    Text("${clima.temperatura}°", color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Text(hora, color = Cores.Texto, fontSize = 15.sp, fontFamily = FonteTitulo, maxLines = 1)
            }
            if (mostrarIndicadores && cabeIndicadores) IndicadoresVeiculo(obd)
            BotaoPequeno(Icons.Filled.Settings, "Configurar o painel") { ctx.startActivity(android.content.Intent(ctx, br.com.civic.launcher.ConfigDirecaoActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            BotaoPequeno(Icons.Filled.OpenWith, "Mudar posição do painel", aoAlternarPosicao)
            BotaoPequeno(Icons.Filled.OpenInFull, "Tamanho do painel", aoAlternarTamanho)
            BotaoPequeno(Icons.Filled.Close, "Fechar", aoFechar)
        }
    }
}

@Composable
private fun Velocidade(sensores: Sensores, obd: ObdMonitor, modifier: Modifier) {
    val vel = (VelocidadeVeiculo.kmh(obd, sensores) ?: 0f)
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        Text("${vel.toInt()}", color = br.com.civic.launcher.obd.EcoConducao.obter().nivel?.cor ?: Cores.Texto, fontSize = 38.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(" km/h", color = Cores.TextoSuave, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
    }
}

@Composable
private fun VelocimetroGrande(sensores: Sensores, obd: ObdMonitor, modifier: Modifier) {
    val vel = (VelocidadeVeiculo.kmh(obd, sensores) ?: 0f)
    Box(modifier, contentAlignment = Alignment.Center) {
        Medidor(vel / 220f, br.com.civic.launcher.obd.EcoConducao.obter().nivel?.cor ?: Cores.Destaque, Modifier.aspectRatio(1f), espessura = 14.dp) { dm ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${vel.toInt()}", color = br.com.civic.launcher.obd.EcoConducao.obter().nivel?.cor ?: Cores.Texto, fontSize = (dm.value * 0.30f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                Text("km/h", color = Cores.TextoSuave, fontSize = (dm.value * 0.09f).sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Musica(monitor: MediaMonitor, modifier: Modifier) {
    val m = monitor.estado
    BoxWithConstraints(modifier.clip(RoundedCornerShape(20.dp)).background(Cores.Cartao.copy(alpha = OPACIDADE_CARTAO))) {
        val estreita = maxWidth < 190.dp
        val capa = minOf(maxWidth * 0.4f, 120.dp)
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Capa, título e progresso cedem espaço; os controles abaixo nunca são espremidos.
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (m.capa != null) {
                        Image(m.capa.asImageBitmap(), null, Modifier.size(capa).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                    } else {
                        Icon(Icons.Filled.MusicNote, null, tint = Cores.Spotify, modifier = Modifier.size(capa * 0.5f))
                    }
                    Text(
                        if (m.temSessao && m.titulo.isNotEmpty()) m.titulo else "Spotify",
                        color = Cores.Texto, fontSize = if (estreita) 17.sp else 21.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (m.temSessao) m.artista else "Nada tocando",
                        color = Cores.TextoSuave, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (m.temSessao && m.duracao > 0) BarraProgresso(m)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Controle(Icons.Filled.SkipPrevious, if (estreita) 40.dp else 52.dp, Cores.TextoSuave) { monitor.anterior() }
                Controle(
                    if (m.tocando) Icons.Filled.PauseCircleFilled else Icons.Filled.PlayCircleFilled,
                    if (estreita) 56.dp else 72.dp, Cores.Spotify,
                ) { monitor.alternar() }
                Controle(Icons.Filled.SkipNext, if (estreita) 40.dp else 52.dp, Cores.TextoSuave) { monitor.proxima() }
            }
        }
    }
}

/** Botão pequeno (36 dp) da barra superior do painel. */
@Composable
private fun BotaoPequeno(icone: ImageVector, descricao: String, aoTocar: () -> Unit) {
    Box(
        Modifier.toqueSuave(aoTocar).size(36.dp).clip(RoundedCornerShape(10.dp)).background(Cores.CartaoAlto),
        contentAlignment = Alignment.Center,
    ) { Icon(icone, descricao, tint = Cores.Texto, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun iconeClima(c: CondicaoClima): Pair<ImageVector, Color> = when (c) {
    CondicaoClima.Limpo -> Icons.Filled.WbSunny to Cores.Amarelo
    CondicaoClima.Parcial -> Icons.Filled.WbSunny to Cores.Amarelo
    CondicaoClima.Nublado -> Icons.Filled.Cloud to Cores.TextoSuave
    CondicaoClima.Chuva -> Icons.Filled.WaterDrop to Cores.Waze
    CondicaoClima.Tempestade -> Icons.Filled.Bolt to Cores.Amarelo
}

/**
 * Indicadores do veículo na barra: seta esquerda, farol e seta direita.
 * Acesos em verde (setas piscam); apagados em cinza; bem esmaecidos se o carro ainda não informa o sinal.
 */
@Composable
internal fun IndicadoresVeiculo(obd: ObdMonitor, tamanho: androidx.compose.ui.unit.Dp = 26.dp) {
    val d = obd.dados
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tamanho * 0.4f)) {
        IndicadorBarra(R.drawable.ic_seta, d.setaEsquerda, tamanho, piscar = true)
        IndicadorBarra(R.drawable.ic_farol, d.farol, tamanho)
        IndicadorBarra(R.drawable.ic_seta, d.setaDireita, tamanho, piscar = true, espelhar = true)
    }
}

@Composable
private fun IndicadorBarra(icone: Int, ativo: Boolean?, tamanho: androidx.compose.ui.unit.Dp, piscar: Boolean = false, espelhar: Boolean = false) {
    val cor = when (ativo) {
        true -> Color(0xFF22C55E)
        false -> Cores.TextoSuave.copy(alpha = 0.45f)
        null -> Cores.TextoSuave.copy(alpha = 0.2f)
    }
    val pisca = if (ativo == true && piscar) {
        pulsar(1f, 0.15f, 420)
    } else null
    Icon(
        androidx.compose.ui.res.painterResource(icone), null, tint = cor,
        modifier = Modifier.size(tamanho).graphicsLayer {
            alpha = pisca?.value ?: 1f
            if (espelhar) scaleX = -1f
        },
    )
}
