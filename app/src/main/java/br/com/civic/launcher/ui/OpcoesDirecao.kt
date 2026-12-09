package br.com.civic.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Todas as opções do modo Direção (usadas na tela Config. e no modal de dentro do próprio modo Direção). */
@Composable
fun ColumnScope.OpcoesPainelDirecao() {
    val ctx = LocalContext.current
    val config = remember { br.com.civic.launcher.Configuracoes.obter(ctx) }
    var tamanhoPainel by remember { mutableStateOf(TamanhoPainel.ler(ctx)) }
    var posicaoPainel by remember { mutableStateOf(PosicaoPainel.ler(ctx)) }
                Text("Modo Direção", color = Cores.TextoSuave, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    br.com.civic.launcher.ModoDirecao.entries.forEach { m ->
                        Opcao(m.rotulo, config.modoDirecao == m, Modifier.weight(1f)) { config.salvarModoDirecao(m) }
                    }
                }
                Text(
                    if (config.modoDirecao == br.com.civic.launcher.ModoDirecao.Dividido)
                        "Tela dividida (experimental): o cockpit do Civic Renatin de um lado e o mapa do outro. Precisa da tela dividida da multimídia."
                    else "Painel flutuante: o mapa em tela cheia e o painel do carro por cima (como sempre foi).",
                    color = Cores.TextoSuave, fontSize = 13.sp,
                )
                if (config.modoDirecao == br.com.civic.launcher.ModoDirecao.Dividido) {
                    var ativo by remember { mutableStateOf(br.com.civic.launcher.DivisorTelaService.ativo()) }
                    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2_000); ativo = br.com.civic.launcher.DivisorTelaService.ativo() } }
                    Text(
                        if (ativo) "Divisão automática: ligada (serviço de Acessibilidade ativo)." else "Divisão automática: desligada. Sem ela, divida a tela pelo botão da multimídia e toque em Direção.",
                        color = if (ativo) Cores.Ok else Cores.Amarelo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    )
                    if (!ativo) BotaoPilula("Ligar a divisão automática (Acessibilidade)", Icons.Filled.Settings, Modifier.fillMaxWidth()) {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    BotaoPilula("Testar o modo Direção dividido", Icons.Filled.Navigation, Modifier.fillMaxWidth()) { br.com.civic.launcher.Direcao.iniciar(ctx) }
                }
                Text("Posição do painel flutuante", color = Cores.TextoSuave, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PosicaoPainel.entries.forEach { f ->
                        Opcao(f.rotulo, posicaoPainel == f, Modifier.weight(1f)) { posicaoPainel = f; PosicaoPainel.salvar(ctx, f) }
                    }
                }
                Text("Largura do painel (% da tela; no topo/baixo, 22% é uma barra fina). Quanto maior, mais informações nos estilos Completo e Cartões.", color = Cores.TextoSuave, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TamanhoPainel.entries.forEach { t ->
                        Opcao(t.rotulo, tamanhoPainel == t, Modifier.weight(1f)) { tamanhoPainel = t; TamanhoPainel.salvar(ctx, t) }
                    }
                }
                var estiloPainel by remember { mutableStateOf(EstiloPainel.ler(ctx)) }
                var fundoPainel by remember { mutableStateOf(FundoPainel.ler(ctx)) }
                Text("Estilo do painel", color = Cores.TextoSuave, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EstiloPainel.entries.forEach { e -> Opcao(e.rotulo, estiloPainel == e, Modifier.weight(1f)) { estiloPainel = e; EstiloPainel.salvar(ctx, e) } }
                }
                Text(estiloPainel.descricao, color = Cores.TextoSuave, fontSize = 13.sp)
                Text("Fundo do painel", color = Cores.TextoSuave, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FundoPainel.entries.forEach { f -> Opcao(f.rotulo, fundoPainel == f, Modifier.weight(1f)) { fundoPainel = f; FundoPainel.salvar(ctx, f) } }
                }
                Text(if (fundoPainel == FundoPainel.Escuro) "Escuro e opaco: mais legível ao sol; o mapa não aparece por trás do painel." else "Transparente: o mapa aparece por trás do painel (como sempre foi).", color = Cores.TextoSuave, fontSize = 13.sp)
                Text("As mudanças valem na próxima vez que o painel abrir.", color = Cores.TextoSuave, fontSize = 12.sp)
}

/** Modal com as opções do modo Direção, para mudar tamanho, fundo e estilo sem sair do modo. */
@Composable
fun DialogoConfigDirecao(aoFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        confirmButton = { TextButton(onClick = aoFechar) { Text("Pronto", fontSize = 20.sp) } },
        title = { Text("Configurar o modo Direção", fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { OpcoesPainelDirecao() } },
    )
}
