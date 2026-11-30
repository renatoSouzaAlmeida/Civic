package br.com.civic.launcher.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.obd.AnaliseAdaptador
import br.com.civic.launcher.obd.ObdMonitor
import br.com.civic.launcher.obd.PassoAnalise

/**
 * Análise do adaptador: varredura do que o carro informa (PIDs, marcha, hodômetro, VIN) e teste guiado do CAN
 * (setas, faróis, freio, marchas P/R/N/D, porta, cinto), com o que mudou em cada passo e envio do relatório para a nuvem.
 */
@Composable
fun TelaAnaliseAdaptador(obd: ObdMonitor) {
    val ctx = LocalContext.current
    val a = remember { AnaliseAdaptador.obter(ctx) }
    var passoAberto by remember { mutableStateOf<PassoAnalise?>(null) }

    var confirmarLimpar by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Barra fixa no topo (não rola): situação na nuvem, Salvar na nuvem e Limpar teste.
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(Cores.CartaoSolido)
            .border(1.dp, Cores.Borda, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            val semDados = a.varredura.isEmpty() && a.capturas.isEmpty()
            val (texto, cor) = when {
                a.salvando -> "Salvando e conferindo na nuvem…" to Cores.Destaque
                semDados -> "Nenhum dado de teste neste aparelho." to Cores.TextoSuave
                a.pendente -> "⚠ Há capturas ainda não salvas na nuvem" to Cores.Amarelo
                a.confirmacaoNuvem != null -> "✓ Salvo na nuvem: ${a.confirmacaoNuvem}" to Cores.Ok
                else -> "Enviado; toque em Salvar para conferir na nuvem" to Cores.Texto
            }
            Text(texto, color = cor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("${a.capturas.size} de ${PassoAnalise.entries.size} passos capturados" + if (a.varredura.isNotEmpty()) " · varredura feita" else "", color = Cores.TextoSuave, fontSize = 13.sp)
            a.situacao?.let { Text(it, color = if (a.ocupado) Cores.Destaque else Cores.TextoSuave, fontSize = 13.sp) }
        }
        Row(
            Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(Cores.Destaque)
                .clickable(enabled = !a.salvando) { a.salvarNaNuvem() }.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            androidx.compose.material3.Icon(Icons.Filled.CloudUpload, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
            Text("Salvar na nuvem", color = androidx.compose.ui.graphics.Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        BotaoPilula("Limpar teste", Icons.Filled.DeleteSweep) { confirmarLimpar = true }
    }
    if (confirmarLimpar) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmarLimpar = false },
        title = { Text("Limpar o teste guiado?") },
        text = { Text("Apaga deste aparelho as capturas e a varredura para começar de novo. O que já foi salvo na nuvem continua lá, e os sinais que você já conferiu continuam valendo." + if (a.pendente) "\n\nAtenção: há capturas ainda não salvas na nuvem." else "") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { confirmarLimpar = false; a.limpar() }) { Text("Limpar") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmarLimpar = false }) { Text("Cancelar") } },
    )
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            "Travamentos da tela nesta sessão: ${br.com.civic.launcher.MonitorTravamento.quantidade}" +
                (if (br.com.civic.launcher.MonitorTravamento.maiorMs > 0) " (o maior: %.1f s). Cada um vai para a nuvem com o trecho que travou.".format(br.com.civic.launcher.MonitorTravamento.maiorMs / 1000.0) else ""),
            color = Cores.TextoSuave, fontSize = 14.sp,
        )
        SecaoConexaoObd(obd)
        SecaoNotificacoesSistema()

        Secao("1. Varredura (o que o carro informa)") {
            Text("Ignição ligada (motor pode estar desligado). O app pergunta todos os PIDs suportados, a marcha (01A4), o hodômetro (01A6), o VIN e testa o tráfego CAN.", color = Cores.TextoSuave, fontSize = 15.sp)
            BotaoPilula(if (a.ocupado) "Aguarde…" else "Rodar varredura", Icons.Filled.Search, Modifier.fillMaxWidth()) { obd.pedirAnalise("varredura") }
            a.varredura.forEach { l ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(l.codigo, color = Cores.TextoSuave, fontSize = 14.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(64.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.nome + (l.valor?.let { ": $it" } ?: ""), color = if (l.valor == "sem resposta") Cores.TextoSuave else Cores.Texto, fontSize = 15.sp)
                        if (l.bruto.isNotEmpty()) Text(l.bruto, color = Cores.TextoSuave, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        Secao("Sinais aprendidos: confira ao vivo") {
            Text("Com o carro parado e o motor ligado, mexa em cada comando (seta, farol, alavanca…) e veja se o indicador acende só quando deve. Toque em Confere ou Errado. Só os sinais conferidos vão para o histórico das viagens e encerram a viagem em P/N.", color = Cores.TextoSuave, fontSize = 15.sp)
            val mapa = remember { br.com.civic.launcher.obd.MapaCan.obter(ctx) }
            // Enquanto esta tela está aberta, o leitor também lê os sinais ainda não conferidos (com o carro parado).
            DisposableEffect(Unit) { obd.leituraAoVivo = true; onDispose { obd.leituraAoVivo = false } }
            // Avaliação feita na análise do teste de 30/11 (só vale se a regra ainda for a mesma).
            val avaliacao = mapOf(
                "ID 091 · byte 1 · máscara 40 = 00" to "provável", "ID 13C · byte 4 · máscara 01 = 01" to "provável",
                "ID 180 · byte 0 · máscara 02 = 02" to "provável", "ID 091 · byte 0 · máscara 01 = 00" to "provável",
                "ID 17C · byte 2 · máscara 08 = 08" to "possível", "ID 484 · byte 2 · máscara 02 = 02" to "duvidoso",
                "ID 484 · byte 3 · máscara 20 = 20" to "duvidoso", "ID 039 · byte 2 · máscara 02 = 00" to "duvidoso",
                "ID 17C · byte 4 · máscara 01 = 01" to "duvidoso", "ID 158 · byte 6 · máscara 22 = 20" to "duvidoso",
                "ID 13C · byte 1 · máscara 80 = 80" to "duvidoso", "ID 156 · byte 1 · máscara 02 = 00" to "provavelmente errado",
            )
            val d = obd.dados
            val todos = listOf(
                br.com.civic.launcher.obd.SinalCan.SetaEsquerda, br.com.civic.launcher.obd.SinalCan.SetaDireita, br.com.civic.launcher.obd.SinalCan.Farolete,
                br.com.civic.launcher.obd.SinalCan.Farol, br.com.civic.launcher.obd.SinalCan.FarolAlto, br.com.civic.launcher.obd.SinalCan.Freio,
                br.com.civic.launcher.obd.SinalCan.Porta, br.com.civic.launcher.obd.SinalCan.Cinto, br.com.civic.launcher.obd.SinalCan.MarchaP,
                br.com.civic.launcher.obd.SinalCan.MarchaR, br.com.civic.launcher.obd.SinalCan.MarchaN, br.com.civic.launcher.obd.SinalCan.MarchaD,
                br.com.civic.launcher.obd.SinalCan.ArCondicionado, br.com.civic.launcher.obd.SinalCan.Piloto,
            )
            fun vivo(s: br.com.civic.launcher.obd.SinalCan): Boolean? = when (s) {
                br.com.civic.launcher.obd.SinalCan.SetaEsquerda -> d.setaEsquerda
                br.com.civic.launcher.obd.SinalCan.SetaDireita -> d.setaDireita
                br.com.civic.launcher.obd.SinalCan.Farolete -> d.farolete
                br.com.civic.launcher.obd.SinalCan.Farol -> d.farol
                br.com.civic.launcher.obd.SinalCan.FarolAlto -> d.farolAlto
                br.com.civic.launcher.obd.SinalCan.Freio -> d.freio
                br.com.civic.launcher.obd.SinalCan.Porta -> d.porta
                br.com.civic.launcher.obd.SinalCan.Cinto -> d.cinto
                br.com.civic.launcher.obd.SinalCan.MarchaP -> d.marcha?.let { it == 'P' }
                br.com.civic.launcher.obd.SinalCan.MarchaR -> d.marcha?.let { it == 'R' }
                br.com.civic.launcher.obd.SinalCan.MarchaN -> d.marcha?.let { it == 'N' }
                br.com.civic.launcher.obd.SinalCan.MarchaD -> d.marcha?.let { it == 'D' }
                br.com.civic.launcher.obd.SinalCan.ArCondicionado -> d.arCondicionado
                br.com.civic.launcher.obd.SinalCan.Piloto -> d.pilotoAutomatico
                else -> null
            }
            todos.forEach { s ->
                val r = mapa.regras[s]
                val conferido = s in mapa.confirmados
                val errado = s in mapa.errados
                val agora = if (r != null) vivo(s) else null
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Indicador ao vivo: aceso (verde), apagado (cinza), sem leitura (—).
                    Box(
                        Modifier.size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(
                            when (agora) { true -> Cores.Ok; false -> Cores.Chip; null -> androidx.compose.ui.graphics.Color.Transparent }
                        ).border(1.dp, Cores.Borda, androidx.compose.foundation.shape.CircleShape),
                    )
                    Column(Modifier.weight(1f)) {
                        val nota = r?.let { avaliacao[it.texto] }
                        Text(
                            s.rotulo + when { conferido -> "  ✓ conferido"; errado -> "  ✗ errado"; nota != null -> "  · $nota"; else -> "" },
                            color = when { conferido -> Cores.Ok; errado -> Cores.Vermelho; nota == "provável" -> Cores.Destaque; else -> Cores.Texto },
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when { r == null && errado -> "marcado como errado: refaça o passo no teste guiado"; r == null -> "não identificado (refaça o passo)"; agora == null -> r.texto + " · aguardando leitura…"; agora -> r.texto + " · LIGADO agora"; else -> r.texto + " · desligado agora" },
                            color = Cores.TextoSuave, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                        )
                    }
                    if (r != null) {
                        Opcao("Confere", conferido, Modifier.width(110.dp)) { mapa.conferir(s, true); a.enviar(automatico = true) }
                        Opcao("Errado", false, Modifier.width(100.dp)) { mapa.conferir(s, false); a.enviar(automatico = true) }
                    }
                }
            }
        }

        Secao("2. Teste guiado (setas, faróis, marcha…)") {
            Text("Comece pela Base (tudo desligado, em P). Depois, em cada passo, faça o que ele pede e toque em Capturar: o app lê cada mensagem da rede do carro (cerca de 15 s por passo) e mostra o que mudou em relação à Base. O relatório vai sozinho para a nuvem.", color = Cores.TextoSuave, fontSize = 15.sp)
            PassoAnalise.entries.chunked(3).forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    linha.forEach { p ->
                        val feito = a.capturas[p] != null
                        Opcao((if (feito) "✓ " else "") + p.rotulo, passoAberto == p, Modifier.weight(1f)) { passoAberto = p }
                    }
                    repeat(3 - linha.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            passoAberto?.let { p ->
                Text(p.instrucao, color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                BotaoPilula(if (a.ocupado) "Aguarde…" else "Capturar \"${p.rotulo}\" (~15 s)", Icons.Filled.Hearing, Modifier.fillMaxWidth()) { obd.pedirAnalise(p.chave) }
                val cap = a.capturas[p]
                if (cap != null) {
                    Text("${cap.size} IDs CAN capturados.", color = Cores.TextoSuave, fontSize = 14.sp)
                    if (p != PassoAnalise.Base) {
                        val dif = remember(a.capturas[PassoAnalise.Base], cap) { a.diferencas(p) }
                        when {
                            a.capturas[PassoAnalise.Base] == null -> Text("Capture a Base primeiro para comparar.", color = Cores.TextoSuave, fontSize = 14.sp)
                            dif.isEmpty() -> Text("Nada mudou em relação à base.", color = Cores.TextoSuave, fontSize = 14.sp)
                            else -> dif.take(30).forEach { Text(it, color = Cores.Ok, fontSize = 13.sp, fontFamily = FontFamily.Monospace) }
                        }
                    }
                }
            }
        }
    }
    }
}
