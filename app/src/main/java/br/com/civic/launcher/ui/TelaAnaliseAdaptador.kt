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
                br.com.civic.launcher.FilaRelatorios.pendentes > 0 -> "⏳ ${br.com.civic.launcher.FilaRelatorios.pendentes} relatório(s) guardado(s) no aparelho: sobem sozinhos quando houver internet" to Cores.Amarelo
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
        SecaoCamera()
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
            Text("Teste um sinal por vez, quando tiver tempo: toque em Testar no sinal que quiser. Cada resultado fica guardado e vai sozinho para a nuvem; dá para parar e continuar outro dia, de onde parou. Só os sinais marcados como certos vão para o histórico das viagens e encerram a viagem em P/N.", color = Cores.TextoSuave, fontSize = 15.sp)
            val mapa = remember { br.com.civic.launcher.obd.MapaCan.obter(ctx) }
            val certos = todosSinaisTeste.count { it in mapa.confirmados }
            val errados = todosSinaisTeste.count { it in mapa.errados }
            val faltam = todosSinaisTeste.filter { it !in mapa.confirmados && it !in mapa.errados }
            Text("Progresso: $certos certo(s) · $errados errado(s) · ${faltam.size} a testar de ${todosSinaisTeste.size}", color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            faltam.firstOrNull { mapa.regras[it] != null }?.let { prox -> Text("Próximo sugerido: ${prox.rotulo}", color = Cores.Destaque, fontSize = 14.sp) }
            var testando by remember { mutableStateOf<br.com.civic.launcher.obd.SinalCan?>(null) }
            var refazendo by remember { mutableStateOf<br.com.civic.launcher.obd.SinalCan?>(null) }
            refazendo?.let { alvo -> RefazerPasso(obd, a, alvo) { refazendo = null } }
            testando?.let { alvo -> TesteSinalAoVivo(obd, alvo, todosSinaisTeste) { ok -> if (ok != null) { mapa.conferir(alvo, ok); a.registrarConferencia() }; testando = null } }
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
            val todos = todosSinaisTeste
            fun vivo(s: br.com.civic.launcher.obd.SinalCan): Boolean? = estadoSinal(d, s)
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
                        val nota = if (r != null && br.com.civic.launcher.obd.PerfilVeiculo.regras[s] == r) "identificado (padrão Honda): só falta testar" else r?.let { avaliacao[it.texto] }
                        Text(
                            s.rotulo + when { conferido -> "  ✓ conferido"; errado -> "  ✗ errado"; nota != null -> "  · $nota"; else -> "" },
                            color = when { conferido -> Cores.Ok; errado -> Cores.Vermelho; nota == "provável" || nota?.startsWith("identificado") == true -> Cores.Destaque; else -> Cores.Texto },
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when { r == null && errado -> "marcado como errado: toque em Refazer para capturar só este passo"; r == null -> "ainda não identificado: toque em Refazer para capturar só este passo"; agora == null -> r.texto + " · aguardando leitura…"; agora -> r.texto + " · LIGADO agora"; else -> r.texto + " · desligado agora" },
                            color = Cores.TextoSuave, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                        )
                    }
                    if (r == null) {
                        BotaoPilula("Refazer", Icons.Filled.Hearing) { refazendo = s }
                    }
                    if (r != null) {
                        BotaoPilula("Testar", Icons.Filled.Hearing) { testando = s }
                        Opcao("Confere", conferido, Modifier.width(110.dp)) { mapa.conferir(s, true); a.registrarConferencia() }
                        Opcao("Errado", false, Modifier.width(100.dp)) { mapa.conferir(s, false); a.registrarConferencia() }
                    }
                }
            }
        }

        Secao("2. Teste guiado (setas, faróis, marcha…)") {
            Text("Comece pela Base (tudo desligado, em P). Depois, em cada passo, faça o que ele pede e toque em Capturar: o app lê cada mensagem da rede do carro (cerca de 15 s por passo) e mostra o que mudou em relação à Base. O relatório vai sozinho para a nuvem.", color = Cores.TextoSuave, fontSize = 15.sp)
            PassoAnalise.entries.chunked(3).forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    linha.forEach { p ->
                        val cap = a.capturas[p]
                        val fora = br.com.civic.launcher.obd.AprendizadoCan.marchaDoPasso(cap)?.takeIf { it != br.com.civic.launcher.obd.AprendizadoCan.marchaEsperada(p) }
                        val rotulo = when {
                            cap == null -> p.rotulo
                            cap.isEmpty() -> "⚠ " + p.rotulo + " (vazio)"
                            fora != null -> "✓ " + p.rotulo + " (em $fora)"
                            else -> "✓ " + p.rotulo
                        }
                        Opcao(rotulo, passoAberto == p, Modifier.weight(1f)) { passoAberto = p }
                    }
                    repeat(3 - linha.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            val foraDaMarcha = br.com.civic.launcher.obd.AprendizadoCan.foraDaMarcha(a.capturas.toMap())
            val vazios = a.capturas.filterValues { it.isEmpty() }.keys
            if (foraDaMarcha.isNotEmpty()) Text(
                "Feitos em outra marcha: " + foraDaMarcha.entries.joinToString { "${it.key.rotulo} (em ${it.value})" } +
                    ". Não precisa refazer: o app compara cada um só com os passos feitos na mesma marcha.",
                color = Cores.Destaque, fontSize = 14.sp,
            )
            if (vazios.isNotEmpty()) Text("Capturas vazias (refaça só estes): " + vazios.joinToString { it.rotulo } + ".", color = Cores.Amarelo, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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


/** Sinais da conferência ao vivo, na ordem da tela. */
internal val todosSinaisTeste = listOf(
    br.com.civic.launcher.obd.SinalCan.SetaEsquerda, br.com.civic.launcher.obd.SinalCan.SetaDireita, br.com.civic.launcher.obd.SinalCan.Farolete,
    br.com.civic.launcher.obd.SinalCan.Farol, br.com.civic.launcher.obd.SinalCan.FarolAlto, br.com.civic.launcher.obd.SinalCan.Neblina, br.com.civic.launcher.obd.SinalCan.Freio,
    br.com.civic.launcher.obd.SinalCan.Porta, br.com.civic.launcher.obd.SinalCan.Cinto, br.com.civic.launcher.obd.SinalCan.MarchaP,
    br.com.civic.launcher.obd.SinalCan.MarchaR, br.com.civic.launcher.obd.SinalCan.MarchaN, br.com.civic.launcher.obd.SinalCan.MarchaD, br.com.civic.launcher.obd.SinalCan.MarchaS,
    br.com.civic.launcher.obd.SinalCan.ArCondicionado, br.com.civic.launcher.obd.SinalCan.Piloto, br.com.civic.launcher.obd.SinalCan.Alerta,
    br.com.civic.launcher.obd.SinalCan.Econ, br.com.civic.launcher.obd.SinalCan.VsaOff,
)

/** Estado de um sinal na leitura atual (null = sem leitura). */
internal fun estadoSinal(d: br.com.civic.launcher.obd.DadosObd, s: br.com.civic.launcher.obd.SinalCan): Boolean? = when (s) {
    br.com.civic.launcher.obd.SinalCan.SetaEsquerda -> d.setaEsquerda
    br.com.civic.launcher.obd.SinalCan.SetaDireita -> d.setaDireita
    br.com.civic.launcher.obd.SinalCan.Farolete -> d.farolete
    br.com.civic.launcher.obd.SinalCan.Farol -> d.farol
    br.com.civic.launcher.obd.SinalCan.FarolAlto -> d.farolAlto
    br.com.civic.launcher.obd.SinalCan.Neblina -> d.neblina
    br.com.civic.launcher.obd.SinalCan.Freio -> d.freio
    br.com.civic.launcher.obd.SinalCan.Porta -> d.porta
    br.com.civic.launcher.obd.SinalCan.Cinto -> d.cinto
    br.com.civic.launcher.obd.SinalCan.MarchaP -> d.marcha?.let { it == 'P' }
    br.com.civic.launcher.obd.SinalCan.MarchaR -> d.marcha?.let { it == 'R' }
    br.com.civic.launcher.obd.SinalCan.MarchaN -> d.marcha?.let { it == 'N' }
    br.com.civic.launcher.obd.SinalCan.MarchaD -> d.marcha?.let { it == 'D' }
    br.com.civic.launcher.obd.SinalCan.MarchaS -> d.marcha?.let { it == 'S' }
    br.com.civic.launcher.obd.SinalCan.ArCondicionado -> d.arCondicionado
    br.com.civic.launcher.obd.SinalCan.Piloto -> d.pilotoAutomatico
    br.com.civic.launcher.obd.SinalCan.Alerta -> d.alerta
    br.com.civic.launcher.obd.SinalCan.Econ -> d.econ
    br.com.civic.launcher.obd.SinalCan.Reserva -> d.reserva
    br.com.civic.launcher.obd.SinalCan.VsaOff -> d.vsaOff
}

private fun comandoLigar(s: br.com.civic.launcher.obd.SinalCan): String = when (s) {
    br.com.civic.launcher.obd.SinalCan.SetaEsquerda -> "Ligue a seta para a ESQUERDA"
    br.com.civic.launcher.obd.SinalCan.SetaDireita -> "Ligue a seta para a DIREITA"
    br.com.civic.launcher.obd.SinalCan.Farolete -> "Gire o anel de luzes para a LANTERNA (primeira posição)"
    br.com.civic.launcher.obd.SinalCan.Farol -> "Gire o anel de luzes até o FAROL BAIXO (passa pela lanterna)"
    br.com.civic.launcher.obd.SinalCan.FarolAlto -> "Com o farol baixo já ligado, ligue o FAROL ALTO (luz azul no painel)"
    br.com.civic.launcher.obd.SinalCan.Neblina -> "Com o farol baixo ligado, gire o outro anel para o FAROL DE NEBLINA"
    br.com.civic.launcher.obd.SinalCan.Freio -> "PISE no freio e segure"
    br.com.civic.launcher.obd.SinalCan.Porta -> "ABRA a porta do motorista"
    br.com.civic.launcher.obd.SinalCan.Cinto -> "AFIVELE o cinto do motorista"
    br.com.civic.launcher.obd.SinalCan.MarchaP -> "Com o pé no freio, coloque em P"
    br.com.civic.launcher.obd.SinalCan.MarchaR -> "Com o pé no freio, coloque em R"
    br.com.civic.launcher.obd.SinalCan.MarchaN -> "Com o pé no freio, coloque em N"
    br.com.civic.launcher.obd.SinalCan.MarchaD -> "Com o pé no freio, coloque em D"
    br.com.civic.launcher.obd.SinalCan.MarchaS -> "Pé no freio: de D, passe a alavanca para S (o S só se alcança passando por P, R, N e D)"
    br.com.civic.launcher.obd.SinalCan.ArCondicionado -> "Ligue o AR-CONDICIONADO (luz do A/C acesa)"
    br.com.civic.launcher.obd.SinalCan.Piloto -> "Aperte o botão do PILOTO AUTOMÁTICO (luz CRUISE acesa)"
    br.com.civic.launcher.obd.SinalCan.Alerta -> "Ligue o PISCA-ALERTA"
    br.com.civic.launcher.obd.SinalCan.Reserva -> "Só acontece com a reserva de verdade (aviso de baixo combustível aceso)"
    br.com.civic.launcher.obd.SinalCan.Econ -> "Aperte o botão ECON (a luz verde da folha acende no painel)"
    br.com.civic.launcher.obd.SinalCan.VsaOff -> "Segure o botão VSA OFF até acender a luz VSA OFF no painel"
}

private fun comandoDesligar(s: br.com.civic.launcher.obd.SinalCan): String = when (s) {
    br.com.civic.launcher.obd.SinalCan.Freio -> "Tire o pé do freio"
    br.com.civic.launcher.obd.SinalCan.Porta -> "Feche a porta"
    br.com.civic.launcher.obd.SinalCan.Cinto -> "Desafivele o cinto"
    br.com.civic.launcher.obd.SinalCan.MarchaP -> "Com o pé no freio, coloque em D"
    br.com.civic.launcher.obd.SinalCan.MarchaR, br.com.civic.launcher.obd.SinalCan.MarchaN, br.com.civic.launcher.obd.SinalCan.MarchaD, br.com.civic.launcher.obd.SinalCan.MarchaS -> "Volte para P"
    br.com.civic.launcher.obd.SinalCan.Piloto -> "Aperte de novo o botão do piloto automático (luz apagada)"
    br.com.civic.launcher.obd.SinalCan.Econ -> "Aperte o botão ECON de novo (a luz verde apaga)"
    br.com.civic.launcher.obd.SinalCan.VsaOff -> "Aperte VSA OFF de novo para religar o VSA (a luz apaga)"
    else -> "Desligue de novo"
}

/**
 * Teste guiado de um sinal: o app manda fazer o comando, espera o sinal acender (até 25 s), manda desfazer e espera
 * apagar. Se acender e apagar certo, sem outro sinal mudar junto, diz que está certo e marca "Confere"; senão, mostra o
 * que aconteceu e deixa marcar "Errado". [aoTerminar] recebe true (certo), false (errado) ou null (cancelado).
 */
@Composable
private fun TesteSinalAoVivo(obd: ObdMonitor, alvo: br.com.civic.launcher.obd.SinalCan, todos: List<br.com.civic.launcher.obd.SinalCan>, aoTerminar: (Boolean?) -> Unit) {
    val marchas = setOf(br.com.civic.launcher.obd.SinalCan.MarchaP, br.com.civic.launcher.obd.SinalCan.MarchaR, br.com.civic.launcher.obd.SinalCan.MarchaN, br.com.civic.launcher.obd.SinalCan.MarchaD, br.com.civic.launcher.obd.SinalCan.MarchaS)
    // Mudanças esperadas junto: marchas mudam entre si e pedem o pé no freio; farol alto liga o baixo; seta pode acender o alerta.
    val toleradas = when (alvo) {
        in marchas -> marchas + br.com.civic.launcher.obd.SinalCan.Freio
        br.com.civic.launcher.obd.SinalCan.FarolAlto, br.com.civic.launcher.obd.SinalCan.Neblina -> setOf(br.com.civic.launcher.obd.SinalCan.Farol, br.com.civic.launcher.obd.SinalCan.Farolete)
        br.com.civic.launcher.obd.SinalCan.Farol -> setOf(br.com.civic.launcher.obd.SinalCan.Farolete)
        else -> emptySet()
    } + alvo + br.com.civic.launcher.obd.SinalCan.Alerta
    var fase by remember { mutableIntStateOf(0) } // 0 preparar, 1 ligar, 2 desligar, 3 resultado
    var resultado by remember { mutableStateOf<Boolean?>(null) }
    var detalhe by remember { mutableStateOf("") }
    var restante by remember { mutableIntStateOf(25) }
    val outros = remember { mutableStateMapOf<br.com.civic.launcher.obd.SinalCan, Boolean>() }
    var inicial by remember { mutableStateOf<Map<br.com.civic.launcher.obd.SinalCan, Boolean?>>(emptyMap()) }
    val seguidas = remember { HashMap<br.com.civic.launcher.obd.SinalCan, Int>() }
    val ultimaLeitura = remember { arrayOfNulls<Any>(1) }
    val ctxT = androidx.compose.ui.platform.LocalContext.current
    val confiaveis = remember { br.com.civic.launcher.obd.MapaCan.obter(ctxT).confirmados }

    // ECON e VSA ficam como o dono deixou (ligado ou desligado): o teste parte do estado atual e inverte duas vezes.
    var invertido by remember { mutableStateOf(false) }
    LaunchedEffect(fase) {
        if (fase == 1 || fase == 2) {
            val quer = (fase == 1) != invertido
            restante = 25
            val fim = System.currentTimeMillis() + 25_000
            var visto = false
            while (System.currentTimeMillis() < fim) {
                val d = obd.dados
                // Outro sinal "mudou junto" só se for um sinal confiável (conhecido do Civic ou já conferido) e se a mudança
                // aparecer em 2 leituras seguidas (uma leitura isolada pode ser ruído).
                if (d !== ultimaLeitura[0]) {
                    ultimaLeitura[0] = d
                    todos.filter { it !in toleradas && (it in br.com.civic.launcher.obd.PerfilVeiculo.regras || it in confiaveis) }.forEach { o ->
                        val v = estadoSinal(d, o)
                        if (v != null && inicial[o] != null && v != inicial[o]) { seguidas[o] = (seguidas[o] ?: 0) + 1; if ((seguidas[o] ?: 0) >= 2) outros[o] = v } else seguidas[o] = 0
                    }
                }
                if (estadoSinal(d, alvo) == quer) { visto = true; break }
                restante = ((fim - System.currentTimeMillis()) / 1000).toInt()
                kotlinx.coroutines.delay(300)
            }
            when {
                !visto && fase == 1 -> { resultado = false; detalhe = "O app não viu o sinal mudar. Este sinal está ERRADO (ou o comando não foi feito)."; fase = 3 }
                !visto -> { resultado = false; detalhe = "O sinal mudou, mas não voltou ao desfazer o comando: está ERRADO."; fase = 3 }
                fase == 1 -> fase = 2
                outros.isNotEmpty() -> { resultado = false; detalhe = "Funcionou, mas também mudou: " + outros.keys.joinToString { it.rotulo } + ". Pode estar pegando o item errado."; fase = 3 }
                else -> { resultado = true; detalhe = "O app viu acender e apagar no momento certo. Está CERTO."; fase = 3 }
            }
        }
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = { aoTerminar(null) },
        title = { Text("Testar: ${alvo.rotulo}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val atual = estadoSinal(obd.dados, alvo)
                Text("Leitura agora: " + when (atual) { true -> "LIGADO"; false -> "desligado"; null -> "aguardando leitura…" }, fontSize = 15.sp,
                    color = if (atual == true) Cores.Ok else Cores.TextoSuave, fontWeight = FontWeight.SemiBold)
                when (fase) {
                    0 -> Text(
                        "1. Deixe o carro na posição de referência (motor ligado, parado, freio de mão puxado, tudo desligado" +
                            (when (alvo) {
                                br.com.civic.launcher.obd.SinalCan.MarchaP -> ", alavanca em D com o pé no freio"
                                br.com.civic.launcher.obd.SinalCan.FarolAlto, br.com.civic.launcher.obd.SinalCan.Neblina -> ", alavanca em P e o FAROL BAIXO LIGADO"
                                else -> ", alavanca em P"
                            }) + ").\n2. Toque em Começar e faça o comando que aparecer.",
                        fontSize = 16.sp,
                    )
                    1 -> Text("Agora: ${if (invertido) comandoDesligar(alvo) else comandoLigar(alvo)}\n(esperando… ${restante}s)", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Cores.Destaque)
                    2 -> Text("O app viu! Agora: ${if (invertido) comandoLigar(alvo) else comandoDesligar(alvo)}\n(esperando… ${restante}s)", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Cores.Destaque)
                    else -> Text((if (resultado == true) "✓ " else "✗ ") + detalhe, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        color = if (resultado == true) Cores.Ok else Cores.Vermelho)
                }
            }
        },
        confirmButton = {
            when (fase) {
                0 -> androidx.compose.material3.TextButton(onClick = {
                    inicial = todos.associateWith { estadoSinal(obd.dados, it) }; outros.clear(); seguidas.clear()
                    val ehInterruptor = alvo == br.com.civic.launcher.obd.SinalCan.Econ || alvo == br.com.civic.launcher.obd.SinalCan.VsaOff
                    if (estadoSinal(obd.dados, alvo) == true) {
                        if (ehInterruptor) { invertido = true; fase = 1 }
                        else { resultado = false; detalhe = "O sinal já está aceso na posição de referência: está ERRADO (ou falta voltar à referência)."; fase = 3 }
                    } else fase = 1
                }) { Text("Começar", fontSize = 18.sp) }
                3 -> androidx.compose.material3.TextButton(onClick = { aoTerminar(resultado) }) { Text(if (resultado == true) "Marcar como certo" else "Marcar como errado", fontSize = 18.sp) }
                else -> {}
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { aoTerminar(null) }) { Text(if (fase == 3) "Fechar sem marcar" else "Cancelar", fontSize = 18.sp) } },
    )
}


/** Passos do teste guiado que alimentam cada sinal (o que refazer quando o sinal fica errado ou sem identificação). */
private fun passosDe(s: br.com.civic.launcher.obd.SinalCan): List<PassoAnalise> = when (s) {
    br.com.civic.launcher.obd.SinalCan.SetaEsquerda -> listOf(PassoAnalise.SetaEsquerda)
    br.com.civic.launcher.obd.SinalCan.SetaDireita -> listOf(PassoAnalise.SetaDireita)
    br.com.civic.launcher.obd.SinalCan.Alerta -> listOf(PassoAnalise.Alerta)
    br.com.civic.launcher.obd.SinalCan.Farolete -> listOf(PassoAnalise.Farolete)
    br.com.civic.launcher.obd.SinalCan.Farol -> listOf(PassoAnalise.FarolBaixo)
    br.com.civic.launcher.obd.SinalCan.FarolAlto -> listOf(PassoAnalise.BaseFarol, PassoAnalise.FarolAlto)
    br.com.civic.launcher.obd.SinalCan.Neblina -> listOf(PassoAnalise.BaseFarol, PassoAnalise.Neblina)
    br.com.civic.launcher.obd.SinalCan.Freio -> listOf(PassoAnalise.Freio)
    br.com.civic.launcher.obd.SinalCan.Porta -> listOf(PassoAnalise.Base, PassoAnalise.Porta)
    br.com.civic.launcher.obd.SinalCan.Cinto -> listOf(PassoAnalise.Base, PassoAnalise.Cinto)
    br.com.civic.launcher.obd.SinalCan.MarchaP -> listOf(PassoAnalise.MarchaP)
    br.com.civic.launcher.obd.SinalCan.MarchaR -> listOf(PassoAnalise.MarchaR)
    br.com.civic.launcher.obd.SinalCan.MarchaN -> listOf(PassoAnalise.MarchaN)
    br.com.civic.launcher.obd.SinalCan.MarchaD -> listOf(PassoAnalise.MarchaD)
    br.com.civic.launcher.obd.SinalCan.MarchaS -> listOf(PassoAnalise.MarchaS)
    br.com.civic.launcher.obd.SinalCan.ArCondicionado -> listOf(PassoAnalise.ArDesligado, PassoAnalise.ArLigado)
    br.com.civic.launcher.obd.SinalCan.Piloto -> listOf(PassoAnalise.Cruzeiro)
    br.com.civic.launcher.obd.SinalCan.Reserva -> listOf(PassoAnalise.Base, PassoAnalise.Reserva)
    br.com.civic.launcher.obd.SinalCan.Econ -> listOf(PassoAnalise.EconDesligado, PassoAnalise.EconLigado)
    br.com.civic.launcher.obd.SinalCan.VsaOff -> listOf(PassoAnalise.VsaAtivo, PassoAnalise.VsaDesligado)
}

/**
 * Refaz só os passos de um sinal (sem limpar o teste): mostra a instrução de cada passo com o botão Capturar. Quando o app
 * identificar o sinal, aparece a regra nova e dá para tocar em Testar.
 */
@Composable
private fun RefazerPasso(obd: ObdMonitor, a: AnaliseAdaptador, sinal: br.com.civic.launcher.obd.SinalCan, aoFechar: () -> Unit) {
    val ctxR = androidx.compose.ui.platform.LocalContext.current
    val mapa = remember { br.com.civic.launcher.obd.MapaCan.obter(ctxR) }
    val passos = passosDe(sinal)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Refazer: ${sinal.rotulo}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Só estes passos precisam ser refeitos. Carro parado, motor ligado, freio de mão puxado.", fontSize = 15.sp)
                passos.forEachIndexed { i, p ->
                    val cap = a.capturas[p]
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${i + 1}. ${p.rotulo}" + when { cap == null -> ""; cap.isEmpty() -> "   ⚠ vazio"; else -> "   ✓ capturado" }, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(p.instrucao, fontSize = 15.sp)
                        BotaoPilula(if (a.ocupado) "Aguarde…" else "Capturar (~15 s)", Icons.Filled.Hearing, Modifier.fillMaxWidth()) {
                            if (!a.ocupado) { mapa.limparErrado(sinal); obd.pedirAnalise(p.chave) }
                        }
                    }
                }
                a.situacao?.let { Text(it, fontSize = 14.sp, color = Cores.Destaque) }
                val r = mapa.regras[sinal]
                Text(
                    if (r != null) "✓ Identificado: ${r.texto}. Feche esta janela e toque em Testar." else "Ainda sem identificação: faça os passos acima na ordem.",
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (r != null) Cores.Ok else Cores.TextoSuave,
                )
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = aoFechar) { Text("Fechar", fontSize = 18.sp) } },
    )
}
