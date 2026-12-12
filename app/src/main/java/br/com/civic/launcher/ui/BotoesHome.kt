package br.com.civic.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import br.com.civic.launcher.AnaliseGeral
import br.com.civic.launcher.CentralNotificacoes
import br.com.civic.launcher.NivelItem
import br.com.civic.launcher.NotificacoesSistema
import kotlinx.coroutines.launch

/** Os dois botões da Home: Notificações (ícone com contador) e Análise geral. */
@Composable
fun BotoesHome(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val central = remember { CentralNotificacoes.obter(ctx) }
    val ns = remember { NotificacoesSistema.obter(ctx) }
    var verNotificacoes by remember { mutableStateOf(false) }
    var verAnalise by remember { mutableStateOf(false) }
    var verCamera by remember { mutableStateOf(false) }
    var verRelatorio by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()
    val total = central.naoLidas + ns.visiveis.size

    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Notificações: botão pequeno, só o ícone, com o contador vermelho.
        Box {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, CircleShape).toqueSuave { ns.recarregar(); verNotificacoes = true },
                contentAlignment = Alignment.Center,
            ) { Icon(if (total > 0) Icons.Filled.NotificationsActive else Icons.Filled.Notifications, "Notificações", tint = Cores.Destaque, modifier = Modifier.size(26.dp)) }
            if (total > 0) Box(
                Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(20.dp).clip(CircleShape).background(Cores.Vermelho),
                contentAlignment = Alignment.Center,
            ) { Text(if (total > 9) "9+" else "$total", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
        // Câmera do carro (AZDOME): abre o vídeo ao vivo.
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, CircleShape).toqueSuave { verCamera = true },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Videocam, "Câmera do carro", tint = Cores.Destaque, modifier = Modifier.size(26.dp)) }
        // Relatório: envia agora o resumo por e-mail e Telegram.
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, CircleShape).toqueSuave { verRelatorio = true },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Email, "Enviar relatório", tint = Cores.Destaque, modifier = Modifier.size(26.dp)) }
        // Km do veículo: informa o odômetro (também pelo atalho do ícone do app e uma vez por dia).
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, CircleShape).toqueSuave { br.com.civic.launcher.KmDiario.pedido = true },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Speed, "Informar o km do veículo", tint = Cores.Destaque, modifier = Modifier.size(26.dp)) }
        // Análise geral: um clique lê tudo e grava na nuvem.
        Row(
            Modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, RoundedCornerShape(26.dp))
                .toqueSuave { verAnalise = true; if (!AnaliseGeral.rodando) escopo.launch { AnaliseGeral.executar(ctx) } }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (AnaliseGeral.rodando) CircularProgressIndicator(Modifier.size(22.dp), color = Cores.Destaque, strokeWidth = 3.dp)
            else Icon(Icons.Filled.Insights, null, tint = Cores.Destaque, modifier = Modifier.size(24.dp))
            Text("Análise geral", color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (verNotificacoes) ModalNotificacoes { verNotificacoes = false }
    if (verAnalise) ModalAnaliseGeral { verAnalise = false }
    if (verCamera) CameraAoVivo { verCamera = false }
    if (verRelatorio) ModalRelatorio { verRelatorio = false }
}

/** Janela escura padrão dos dois modais: título, conteúdo rolável e rodapé. */
@Composable
private fun JanelaHome(titulo: String, subtitulo: String?, icone: ImageVector, aoFechar: () -> Unit, rodape: @Composable RowScope.() -> Unit, conteudo: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = aoFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.78f).fillMaxHeight(0.86f).clip(RoundedCornerShape(24.dp)).background(Cores.Fundo).border(1.dp, Cores.Borda, RoundedCornerShape(24.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(Cores.Destaque.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Icon(icone, null, tint = Cores.Destaque, modifier = Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(titulo, color = Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    subtitulo?.let { Text(it, color = Cores.TextoSuave, fontSize = 14.sp) }
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(Cores.Chip).toqueSuave(aoFechar), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Fechar", tint = Cores.Texto, modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = conteudo)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = rodape)
        }
    }
}

private fun tempoRelativo(ms: Long, agora: Long = System.currentTimeMillis()): String {
    val min = ((agora - ms) / 60_000).coerceAtLeast(0)
    return when {
        min < 1 -> "agora"
        min < 60 -> "há $min min"
        min < 1440 -> "há ${min / 60} h"
        else -> java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale("pt", "BR")).format(java.util.Date(ms))
    }
}

/** Uma notificação pronta para a tela (aviso do Civic Renatin ou da multimídia). */
private class NotifUi(
    val chave: String, val origem: String, val app: String, val icone: ImageBitmap?, val vetor: ImageVector,
    val titulo: String, val texto: String, val em: Long, val remover: () -> Unit,
)

private fun iconeDoAviso(tipo: String): ImageVector {
    val t = tipo.lowercase()
    return when {
        "estacion" in t || "vaga" in t -> Icons.Filled.LocalParking
        "manuten" in t -> Icons.Filled.Build
        "abastec" in t || "combust" in t -> Icons.Filled.LocalGasStation
        "sos" in t || "colis" in t || "alerta" in t || "motor" in t || "bateria" in t -> Icons.Filled.Warning
        "versao" in t || "atualiz" in t -> Icons.Filled.SystemUpdate
        else -> Icons.Filled.DirectionsCar
    }
}

private fun secaoDoDia(ms: Long): String {
    val c = java.util.Calendar.getInstance()
    val hoje = c.get(java.util.Calendar.DAY_OF_YEAR) to c.get(java.util.Calendar.YEAR)
    c.timeInMillis = ms
    val dia = c.get(java.util.Calendar.DAY_OF_YEAR) to c.get(java.util.Calendar.YEAR)
    c.timeInMillis = System.currentTimeMillis() - 86_400_000L
    val ontem = c.get(java.util.Calendar.DAY_OF_YEAR) to c.get(java.util.Calendar.YEAR)
    return when (dia) { hoje -> "Hoje"; ontem -> "Ontem"; else -> "Anteriores" }
}

/**
 * Central de notificações em pop-up (modal no centro, como o sininho do topo): filtros por app em chips, separação Hoje / Ontem /
 * Anteriores, cartões com o ícone do app, hora relativa e X para dispensar cada uma, e "Limpar todas" no topo.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ModalNotificacoes(aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    val central = remember { CentralNotificacoes.obter(ctx) }
    val ns = remember { NotificacoesSistema.obter(ctx) }
    val icones = remember { HashMap<String, ImageBitmap?>() }
    fun iconeDe(pacote: String) = icones.getOrPut(pacote) {
        runCatching { ctx.packageManager.getApplicationIcon(pacote).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
    val todas = buildList {
        central.itens.filter { !it.lida }.forEach { n ->
            add(NotifUi("c${n.id}", "civic", "Civic Renatin", null, iconeDoAviso(n.tipo), n.tipo.replaceFirstChar { it.uppercase() }, n.mensagem, n.data) { central.remover(n.id) })
        }
        ns.visiveis.forEach { n ->
            add(NotifUi("s${n.chave}", n.pacote, n.app, iconeDe(n.pacote), Icons.Filled.Notifications, n.titulo, n.texto, n.em) { ns.dispensar(n.chave) })
        }
    }.sortedByDescending { it.em }
    var filtro by remember { mutableStateOf<String?>(null) }
    val lista = if (filtro == null) todas else todas.filter { it.origem == filtro }
    val apps = todas.groupBy { it.origem }.map { (origem, l) -> Triple(origem, l.first(), l.size) }
    val fechar = { central.marcarTodasLidas(); aoFechar() }
    val visivel = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }

    Dialog(onDismissRequest = fechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().toqueSuave(fechar)) {
            androidx.compose.animation.AnimatedVisibility(
                visivel, Modifier.align(Alignment.Center),
                enter = androidx.compose.animation.scaleIn(initialScale = 0.9f) + androidx.compose.animation.fadeIn(),
            ) {
                Column(
                    Modifier.fillMaxHeight(0.88f).fillMaxWidth(if (LocalConfiguration.current.screenWidthDp < 900) 0.94f else 0.6f).widthIn(min = 380.dp, max = 680.dp).padding(10.dp)
                        .clip(RoundedCornerShape(28.dp)).background(Cores.Fundo).border(1.dp, Cores.Borda, RoundedCornerShape(28.dp))
                        .toqueSuave { } // toque dentro do painel não fecha
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Cabeçalho
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Notificações", color = Cores.Texto, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            Text(if (todas.isEmpty()) "Tudo em dia" else "${todas.size} nova(s)", color = Cores.TextoSuave, fontSize = 14.sp)
                        }
                        if (todas.isNotEmpty()) Row(
                            Modifier.clip(RoundedCornerShape(20.dp)).background(Cores.Chip).toqueSuave { central.limpar(); ns.limparTodas(); aoFechar() }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Filled.DeleteSweep, null, tint = Cores.Destaque, modifier = Modifier.size(18.dp))
                            Text("Limpar todas", color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Cores.Chip).toqueSuave(fechar), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Close, "Fechar", tint = Cores.Texto, modifier = Modifier.size(20.dp))
                        }
                    }
                    // Filtros por app
                    if (apps.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipFiltro("Todas", null, null, todas.size, filtro == null) { filtro = null }
                        apps.forEach { (origem, ex, qtd) -> ChipFiltro(ex.app, ex.icone, ex.vetor, qtd, filtro == origem) { filtro = origem } }
                    }
                    if (lista.isEmpty()) {
                        Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Box(Modifier.size(96.dp).clip(CircleShape).background(Cores.Ok.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.NotificationsNone, null, tint = Cores.Ok, modifier = Modifier.size(48.dp))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("Tudo em dia", color = Cores.Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("Nenhuma notificação nova.", color = Cores.TextoSuave, fontSize = 15.sp)
                        }
                    } else androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        lista.groupBy { secaoDoDia(it.em) }.forEach { (secao, itens) ->
                            item(key = "secao-$secao") {
                                Text(secao.uppercase(), color = Cores.TextoSuave, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp,
                                    modifier = Modifier.padding(top = 4.dp, start = 4.dp).animateItem())
                            }
                            items(itens.size, key = { itens[it].chave }) { i -> CartaoNotif(itens[i], Modifier.animateItem()) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipFiltro(rotulo: String, icone: ImageBitmap?, vetor: ImageVector?, qtd: Int, ativo: Boolean, aoTocar: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(if (ativo) Cores.Destaque else Cores.Chip).toqueSuave(aoTocar).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icone != null) Image(icone, null, Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)))
        else if (vetor != null) Icon(vetor, null, tint = if (ativo) Color.White else Cores.Destaque, modifier = Modifier.size(18.dp))
        Text(rotulo, color = if (ativo) Color.White else Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text("$qtd", color = if (ativo) Color.White.copy(alpha = 0.8f) else Cores.TextoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun CartaoNotif(n: NotifUi, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, RoundedCornerShape(20.dp)).padding(14.dp),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (n.icone != null) Image(n.icone, null, Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)))
        else Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF4D9BFF), Color(0xFF1F4FC4)))),
            contentAlignment = Alignment.Center,
        ) { Icon(n.vetor, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.app, color = Cores.Destaque, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("  ·  " + tempoRelativo(n.em), color = Cores.TextoSuave, fontSize = 13.sp, maxLines = 1)
            }
            if (n.titulo.isNotEmpty()) Text(n.titulo, color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (n.texto.isNotEmpty()) Text(n.texto, color = Cores.TextoSuave, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(32.dp).clip(CircleShape).background(Cores.Chip).toqueSuave(n.remover), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Close, "Dispensar", tint = Cores.TextoSuave, modifier = Modifier.size(16.dp))
        }
    }
}

/** Resultado da análise geral: andamento e a lista por grupo com ✓ (ok), ⚠ (atenção), ✗ (problema) e i (informação). */
@Composable
private fun ModalAnaliseGeral(aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    val itens = AnaliseGeral.itens
    val problemas = itens.count { it.nivel == NivelItem.Problema }
    val atencao = itens.count { it.nivel == NivelItem.Atencao }
    val sub = when {
        AnaliseGeral.rodando -> AnaliseGeral.etapa
        itens.isEmpty() -> "Toque em Analisar"
        else -> "$problemas problema(s) · $atencao ponto(s) de atenção · " + when (AnaliseGeral.enviado) { true -> "relatório enviado"; false -> if (AnaliseGeral.guardado) "guardado (sai com internet)" else "não enviado"; null -> "" }
    }
    JanelaHome(
        "Análise geral", sub, Icons.Filled.Insights, aoFechar,
        rodape = {
            if (!AnaliseGeral.rodando) BotaoPilula("Analisar de novo", Icons.Filled.Insights) { escopo.launch { AnaliseGeral.executar(ctx) } }
        },
    ) {
        if (AnaliseGeral.rodando) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(26.dp), color = Cores.Destaque, strokeWidth = 3.dp)
            Text(AnaliseGeral.etapa, color = Cores.Texto, fontSize = 16.sp)
        }
        if (!AnaliseGeral.rodando && AnaliseGeral.enviado != null) Text(
            AnaliseGeral.etapa, color = if (AnaliseGeral.enviado == true) Cores.Ok else if (AnaliseGeral.guardado) Cores.Amarelo else Cores.Vermelho, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        )
        itens.groupBy { it.grupo }.forEach { (grupo, lista) ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, RoundedCornerShape(18.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(grupo.uppercase(), color = Cores.TextoSuave, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                lista.forEach { i ->
                    val (icone, cor) = when (i.nivel) {
                        NivelItem.Ok -> Icons.Filled.CheckCircle to Cores.Ok
                        NivelItem.Atencao -> Icons.Filled.Warning to Cores.Amarelo
                        NivelItem.Problema -> Icons.Filled.Error to Cores.Vermelho
                        NivelItem.Info -> Icons.Filled.Info to Cores.Destaque
                    }
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(icone, null, tint = cor, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(i.nome, color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(i.detalhe, color = Cores.TextoSuave, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Envio do relatório do veículo por e-mail e Telegram, na hora: escolhe o período (7 ou 30 dias) e mostra o resultado de cada canal. */
@Composable
private fun ModalRelatorio(aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    val nuvem = remember { br.com.civic.launcher.Nuvem.obter(ctx) }
    var dias by remember { mutableStateOf(7) }
    var enviando by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf<Boolean?>(null) }
    var telegram by remember { mutableStateOf<Boolean?>(null) }
    var detalhe by remember { mutableStateOf("") }
    fun enviar() {
        enviando = true; email = null; telegram = null; detalhe = ""
        nuvem.enviarRelatorio(dias) { r ->
            enviando = false
            if (r == null) { email = false; telegram = false; detalhe = "Sem conexão com a nuvem. Tente de novo com internet."; return@enviarRelatorio }
            email = r.optBoolean("email"); telegram = r.optBoolean("telegram")
            detalhe = listOfNotNull(
                r.optString("motivo").takeIf { it.isNotBlank() },
                r.optString("erro_email").takeIf { it.isNotBlank() }?.let { "E-mail: $it" },
                if (!r.optBoolean("vinculado")) "Telegram ainda não vinculado." else null,
            ).joinToString("\n")
        }
    }
    JanelaHome(
        "Enviar relatório", "Resumo do veículo por e-mail e Telegram", Icons.Filled.Email, aoFechar,
        rodape = { if (!enviando) BotaoPilula("Enviar agora", Icons.Filled.Email) { enviar() } },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(7 to "Últimos 7 dias", 30 to "Últimos 30 dias").forEach { (d, rotulo) ->
                val ativo = dias == d
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (ativo) Cores.Destaque else Cores.Chip).border(1.dp, Cores.ChipBorda, RoundedCornerShape(50))
                        .toqueSuave { if (!enviando) dias = d }.padding(horizontal = 16.dp, vertical = 10.dp),
                ) { Text(rotulo, color = if (ativo) Color.White else Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        if (enviando) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(26.dp), color = Cores.Destaque, strokeWidth = 3.dp)
            Text("Montando e enviando o relatório… pode levar até 1 minuto.", color = Cores.Texto, fontSize = 15.sp)
        }
        listOf("E-mail" to email, "Telegram" to telegram).forEach { (canal, ok) ->
            if (ok != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Error, null, tint = if (ok) Cores.Ok else Cores.Vermelho, modifier = Modifier.size(22.dp))
                Text("$canal: " + if (ok) "enviado" else "não enviado", color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (detalhe.isNotBlank()) Text(detalhe, color = Cores.TextoSuave, fontSize = 14.sp)
        if (email == null && !enviando) Text("Envia o mesmo relatório do domingo: distância, viagens, condução, combustível e saúde do carro.", color = Cores.TextoSuave, fontSize = 14.sp)
    }
}
