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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Insights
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

/** Notificações não lidas: avisos do Civic Renatin e notificações da multimídia agrupadas por app, com ícone e hora. */
@Composable
private fun ModalNotificacoes(aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    val central = remember { CentralNotificacoes.obter(ctx) }
    val ns = remember { NotificacoesSistema.obter(ctx) }
    val avisos = central.itens.filter { !it.lida }
    val porApp = ns.visiveis.sortedByDescending { it.em }.groupBy { it.pacote }
    val total = avisos.size + ns.visiveis.size
    val fechar = { central.marcarTodasLidas(); aoFechar() }

    JanelaHome(
        "Notificações", if (total == 0) "Tudo em dia" else "$total não lida(s)", Icons.Filled.Notifications, fechar,
        rodape = {
            if (total > 0) BotaoPilula("Limpar todas", Icons.Filled.DeleteSweep) { central.limpar(); ns.limparTodas(); aoFechar() }
        },
    ) {
        if (total == 0) {
            Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.CheckCircle, null, tint = Cores.Ok, modifier = Modifier.size(56.dp))
                Text("Nenhuma notificação não lida.", color = Cores.TextoSuave, fontSize = 17.sp)
            }
        }
        if (avisos.isNotEmpty()) {
            GrupoNotif("Civic Renatin", null, avisos.size) {
                avisos.forEach { n -> LinhaNotif(n.tipo.replaceFirstChar { it.uppercase() }, n.mensagem, n.data) }
            }
        }
        porApp.forEach { (pacote, lista) ->
            val icone = remember(pacote) {
                runCatching { ctx.packageManager.getApplicationIcon(pacote).toBitmap(72, 72).asImageBitmap() }.getOrNull()
            }
            GrupoNotif(lista.first().app, icone, lista.size) {
                lista.forEach { n -> LinhaNotif(n.titulo, n.texto, n.em) }
            }
        }
    }
}

@Composable
private fun GrupoNotif(app: String, icone: ImageBitmap?, qtd: Int, linhas: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icone != null) Image(icone, null, Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)))
            else Box(Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)).background(Cores.Destaque), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Notifications, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Text(app, color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Cores.Chip).padding(horizontal = 10.dp, vertical = 3.dp)) {
                Text("$qtd", color = Cores.TextoSuave, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        linhas()
    }
}

@Composable
private fun LinhaNotif(titulo: String, texto: String, em: Long) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.padding(top = 7.dp).size(8.dp).clip(CircleShape).background(Cores.Destaque))
        Column(Modifier.weight(1f)) {
            if (titulo.isNotEmpty()) Text(titulo, color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (texto.isNotEmpty()) Text(texto, color = Cores.TextoSuave, fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Text(tempoRelativo(em), color = Cores.TextoSuave, fontSize = 12.sp)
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
        else -> "$problemas problema(s) · $atencao ponto(s) de atenção · " + when (AnaliseGeral.enviado) { true -> "relatório enviado"; false -> "não enviado"; null -> "" }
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
            AnaliseGeral.etapa, color = if (AnaliseGeral.enviado == true) Cores.Ok else Cores.Vermelho, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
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
