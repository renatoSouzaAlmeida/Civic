package br.com.civic.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.Configuracoes
import br.com.civic.launcher.EstiloMenu
import br.com.civic.launcher.ImagemCarro
import br.com.civic.launcher.MapaPreferido
import br.com.civic.launcher.R

/** Tela Config.: nome do app, dados do carro, imagem, mapa preferido e tamanho do painel de direção. */
@Composable
fun TelaConfig() {
    val ctx = LocalContext.current
    val config = remember { Configuracoes.obter(ctx) }
    var tamanhoPainel by remember { mutableStateOf(TamanhoPainel.ler(ctx)) }
    var posicaoPainel by remember { mutableStateOf(PosicaoPainel.ler(ctx)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val duasColunas = maxWidth >= 860.dp
        val esquerda: @Composable ColumnScope.() -> Unit = {
            SecaoStatusApp()
            Secao("Identidade") {
                Campo("Nome do app (aparece no topo)", config.nomeApp) { config.salvarNomeApp(it) }
                Campo("Nome do carro", config.nomeCarro) { config.salvarNomeCarro(it) }
                Campo("Seu nome (para a saudação da Tela Início)", config.nomeUsuario) { config.salvarNomeUsuario(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Campo("Modelo", config.modelo, Modifier.weight(1f)) { config.salvarModelo(it) }
                    Campo("Ano", config.ano, Modifier.weight(0.6f), KeyboardType.Number) { config.salvarAno(it.filter { c -> c.isDigit() }.take(4)) }
                    Campo("Placa", config.placa, Modifier.weight(0.8f), KeyboardType.Ascii) { config.salvarPlaca(it) }
                }
            }
            Secao("Tanque de combustível") {
                Campo("Capacidade do tanque em litros (vazio = padrão do carro: ${config.capacidadeEfetiva} l)", if (config.capacidadeTanque > 0) config.capacidadeTanque.toString() else "", Modifier, KeyboardType.Number) { config.salvarCapacidade(it) }
                Text("Usada para estimar os litros de cada abastecimento detectado pela subida do nível do tanque.", color = Cores.TextoSuave, fontSize = 13.sp)
            }
            Secao("Imagem do carro") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ImagemCarro.entries.forEach { opcao ->
                        val recurso = if (opcao == ImagemCarro.Civic) R.drawable.carro_cinza else R.drawable.carro_fit_cinza
                        CartaoOpcaoImagem(opcao.rotulo, recurso, config.imagemCarro == opcao, Modifier.weight(1f)) { config.salvarImagem(opcao) }
                    }
                }
            }
            Secao("Modelo do menu") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EstiloMenu.entries.forEach { e ->
                        Opcao(e.rotulo, config.estiloMenu == e, Modifier.weight(1f)) { config.salvarEstiloMenu(e) }
                    }
                }
            }
            Secao("Desempenho") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Opcao("Normal", !config.modoLeve, Modifier.weight(1f)) { config.salvarModoLeve(false) }
                    Opcao("Modo leve", config.modoLeve, Modifier.weight(1f)) { config.salvarModoLeve(true) }
                }
                Text("Para multimídias mais simples (ex.: Honda Fit): sem animações contínuas nem vibração ao tocar.", color = Cores.TextoSuave, fontSize = 15.sp)
            }
            Secao("Painel de direção") {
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
            Secao("Sistema") {
                BotaoPilula("Configurações do Android", Icons.Filled.Settings, Modifier.fillMaxWidth()) {
                    ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                BotaoPilula("Acesso às notificações (capa do Spotify)", Icons.Filled.Notifications, Modifier.fillMaxWidth()) {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                BotaoPilula("Localização o tempo todo (onde parei o carro)", Icons.Filled.MyLocation, Modifier.fillMaxWidth()) {
                    runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                BotaoPilula("Sobrepor a outros apps (painel de direção)", Icons.Filled.Layers, Modifier.fillMaxWidth()) {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }
        val direita: @Composable ColumnScope.() -> Unit = {
            Secao("Avisos sonoros") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Opcao("Ligados", config.vozAlertas, Modifier.weight(1f)) { config.salvarVoz(true) }
                    Opcao("Desligados", !config.vozAlertas, Modifier.weight(1f)) { config.salvarVoz(false) }
                }
                Text("Desligados, o app não fala nenhum aviso (motor, fadiga, colisão). Os avisos continuam na tela e no Telegram. Também dá para ligar e desligar pelo alto-falante na barra do topo.", color = Cores.TextoSuave, fontSize = 13.sp)
            }
            Secao("Segurança") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Opcao("Vigia total: ligado", config.vigiaTotal, Modifier.weight(1f)) { config.salvarVigia(true) }
                    Opcao("Desligado", !config.vigiaTotal, Modifier.weight(1f)) { config.salvarVigia(false) }
                }
                Text("Vigia total avisa no Telegram toda partida do motor. Com ele desligado, avisa só partidas em horários em que o carro nunca é usado.", color = Cores.TextoSuave, fontSize = 13.sp)
                BotaoPilula("Testar alerta falado", Icons.Filled.Notifications, Modifier.fillMaxWidth()) {
                    br.com.civic.launcher.Voz.obter(ctx).falar("Teste do alerta falado do Civic Renatin.", forcar = true)
                }
                BotaoPilula("Abrir modo HUD (velocidade espelhada)", Icons.Filled.Speed, Modifier.fillMaxWidth()) { Hud.aberto = true }
                BotaoPilula("Testar possível colisão (10 s)", Icons.Filled.Layers, Modifier.fillMaxWidth()) {
                    br.com.civic.launcher.Seguranca.obter(ctx).testarColisao()
                }
                Text("Limite de velocidade (conta excessos na nota de condução da viagem)", color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Desligado", 80 to "80", 100 to "100", 110 to "110", 120 to "120").forEach { (km, rotulo) ->
                        Opcao(if (km == 0) rotulo else "$rotulo km/h", config.limiteVelocidade == km, Modifier.weight(1f)) { config.salvarLimiteVelocidade(km) }
                    }
                }
                Text("Igualar ao painel do carro: a velocidade real (OBD/GPS) é menor que a do painel do Civic. Some um percentual só à velocidade mostrada (alertas e viagens seguem com o valor real).", color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BotaoPilula("−1 %", Icons.Filled.Speed, Modifier.weight(1f)) { config.salvarAjusteVelocidade(config.ajusteVelocidade - 1) }
                    Text("+${config.ajusteVelocidade} %  (real 100 → ${100 + config.ajusteVelocidade} km/h)", color = Cores.Texto, fontSize = 15.sp, modifier = Modifier.weight(2f))
                    BotaoPilula("+1 %", Icons.Filled.Speed, Modifier.weight(1f)) { config.salvarAjusteVelocidade(config.ajusteVelocidade + 1) }
                }
                Text("Dica: com o painel marcando 49 e o launcher 45, o ajuste é de 9 % (49 ÷ 45).", color = Cores.TextoSuave, fontSize = 13.sp)
                Text("Fadiga, frenagens/acelerações bruscas, excessos de velocidade e a nota de condução funcionam pelo GPS (inclusive com CarPlay ou Android Auto na frente e sem OBD). RPM elevado, consumo e colisão usam o OBD.", color = Cores.TextoSuave, fontSize = 13.sp)
            }
            Secao("Ao ligar a multimídia") {
                Text("Abre o launcher sozinho quando a multimídia liga ou acorda (algumas abrem a tela do fabricante por cima, mesmo com o launcher como padrão). Precisa da permissão \"Sobrepor a outros apps\". No Fit com CarPlay, desligue.", color = Cores.TextoSuave, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Opcao("Abrir o launcher", config.abrirAoLigar, Modifier.weight(1f)) { config.salvarAbrirAoLigar(true) }
                    Opcao("Não abrir", !config.abrirAoLigar, Modifier.weight(1f)) { config.salvarAbrirAoLigar(false) }
                }
                val home = remember { br.com.civic.launcher.Abertura.telaInicialPadrao(ctx) }
                val ehHome = home == ctx.packageName
                Text(
                    "Tela inicial padrão do Android: " + br.com.civic.launcher.Abertura.nomeDoApp(ctx, home) + if (ehHome) " ✓" else "",
                    color = if (ehHome) Cores.Ok else Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )
                if (!ehHome) {
                    Text("Para abrir sozinho como os launchers da Play Store, escolha o Civic Renatin como tela inicial (Início) do Android.", color = Cores.TextoSuave, fontSize = 13.sp)
                    BotaoPilula("Escolher o Civic Renatin como tela inicial", Icons.Filled.Notifications, Modifier.fillMaxWidth()) { br.com.civic.launcher.Abertura.escolherTelaInicial(ctx) }
                }
                var acessOn by remember { mutableStateOf(br.com.civic.launcher.DivisorTelaService.ativo()) }
                LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2_000); acessOn = br.com.civic.launcher.DivisorTelaService.ativo() } }
                Text(
                    "Abertura garantida (acessibilidade): " + if (acessOn) "ligada ✓" else "desligada",
                    color = if (acessOn) Cores.Ok else Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )
                if (!acessOn) {
                    Text("Ao ligar o carro a central abre a tela do fabricante direto, sem passar pelo Início. Ligue \"Civic Renatin: abrir sempre o launcher\" em Acessibilidade e o launcher volta para a frente sozinho sempre que a tela do fabricante aparecer.", color = Cores.TextoSuave, fontSize = 13.sp)
                    BotaoPilula("Abrir Acessibilidade", Icons.Filled.Layers, Modifier.fillMaxWidth()) {
                        runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
                val semEconomia = remember { runCatching { ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(false) }
                if (!semEconomia) {
                    Text("Para o monitoramento continuar com o CarPlay / Android Auto na frente por horas, libere o app da economia de bateria do Android.", color = Cores.TextoSuave, fontSize = 13.sp)
                    BotaoPilula("Liberar da economia de bateria", Icons.Filled.Layers, Modifier.fillMaxWidth()) {
                        runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                    }
                }
                if (!android.provider.Settings.canDrawOverlays(ctx)) {
                    Text("Falta a permissão \"Sobrepor a outros apps\": sem ela o Android não deixa o launcher se abrir sozinho.", color = Cores.Texto, fontSize = 13.sp)
                    BotaoPilula("Permitir sobrepor a outros apps", Icons.Filled.Layers, Modifier.fillMaxWidth()) {
                        runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
                if (br.com.civic.launcher.Abertura.eventos.isNotEmpty()) {
                    Text("Últimas aberturas (vão também para a nuvem)", color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    br.com.civic.launcher.Abertura.eventos.take(6).forEach { Text(it, color = Cores.TextoSuave, fontSize = 12.sp) }
                }
            }
            SecaoGeofence()
            SecaoSos()
            SecaoCalendario()
            SecaoCaixaPreta()
            SecaoTpms()
            Secao("Mapa de navegação") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MapaPreferido.entries.forEach { m ->
                        Opcao(m.rotulo, config.mapa == m, Modifier.weight(1f)) { config.salvarMapa(m) }
                    }
                }
                Campo("Endereço de Casa (opcional)", config.enderecoCasa) { config.salvarEnderecoCasa(it) }
                Campo("Endereço do Trabalho (opcional)", config.enderecoTrabalho) { config.salvarEnderecoTrabalho(it) }
                Text(
                    "No Waze, sem endereço o app usa seus favoritos Casa e Trabalho. No Google Maps, o endereço é necessário.",
                    color = Cores.TextoSuave, fontSize = 13.sp,
                )
            }
            RotinaDiariaConfig()
            MusicaAoLigar()
            VolumeAuto()
            AvisosCelular()
            SecaoNotificacoesSistema()
            SecaoCamera()
            SecaoLuzesCan()
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (duasColunas) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), content = esquerda)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), content = direita)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    esquerda()
                    direita()
                }
            }
        }
    }
}

@Composable
internal fun Secao(titulo: String, conteudo: @Composable ColumnScope.() -> Unit) {
    Cartao(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(titulo, color = Cores.Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            conteudo()
        }
    }
}

@Composable
internal fun Campo(
    rotulo: String,
    valor: String,
    modifier: Modifier = Modifier,
    teclado: KeyboardType = KeyboardType.Text,
    mascara: Mascara = Mascara.Nenhuma,
    aoMudar: (String) -> Unit,
) {
    // Com máscara, o valor guardado são só os dígitos; o campo mostra formatado (120.000, R$ 5,89, 19/11/2026).
    OutlinedTextField(
        value = valor, onValueChange = { aoMudar(mascara.limpar(it)) },
        label = { Text(rotulo) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (mascara == Mascara.Nenhuma) teclado else KeyboardType.Number),
        visualTransformation = mascara.transformacao,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
internal fun Opcao(texto: String, selecionada: Boolean, modifier: Modifier, aoTocar: () -> Unit) {
    val forma = RoundedCornerShape(50)
    Box(
        modifier.clip(forma)
            .background(if (selecionada) Cores.Destaque else Cores.Chip)
            .border(1.dp, if (selecionada) Cores.Destaque else Cores.ChipBorda, forma)
            .clickable(onClick = aoTocar).padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = if (selecionada) Color.White else Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CartaoOpcaoImagem(rotulo: String, recurso: Int, selecionada: Boolean, modifier: Modifier, aoTocar: () -> Unit) {
    val forma = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(forma)
            .border(if (selecionada) 3.dp else 1.dp, if (selecionada) Cores.Destaque else Cores.ChipBorda, forma)
            .clickable(onClick = aoTocar),
    ) {
        Image(painterResource(recurso), rotulo, Modifier.fillMaxWidth().height(110.dp), contentScale = ContentScale.Crop)
        Text(
            rotulo, color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().background(Cores.Chip).padding(vertical = 10.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/**
 * Avisos no celular pelo Telegram: o app mostra um código; você envia esse código para o bot
 * do Telegram e toca em Vincular. Depois disso chegam no celular os avisos de manutenção e de abastecimento.
 */
@Composable
private fun AvisosCelular() {
    val ctx = LocalContext.current
    val nuvem = remember { br.com.civic.launcher.Nuvem.obter(ctx) }
    LaunchedEffect(Unit) { nuvem.atualizarInfo() }
    Secao("Avisos no celular (Telegram)") {
        Text(
            if (nuvem.vinculado) "✅ Vinculado. Você recebe no Telegram os avisos de manutenção e de abastecimento."
            else "1. No Telegram, abra o bot ${nuvem.nomeBot?.let { "@$it" } ?: "do Civic Renatin"}.\n" +
                "2. Envie para ele o código: ${nuvem.codigo}\n3. Volte aqui e toque em Vincular.",
            color = Cores.Texto, fontSize = 16.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotaoPilula(if (nuvem.vinculado) "Vincular de novo" else "Vincular", Icons.Filled.Link, Modifier.weight(1f)) { nuvem.vincular() }
            BotaoPilula("Enviar teste", Icons.Filled.Send, Modifier.weight(1f)) { nuvem.enviarTeste() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Opcao("Avisos ligados", nuvem.avisosLigados, Modifier.weight(1f)) { nuvem.ligarAvisos(true) }
            Opcao("Avisos desligados", !nuvem.avisosLigados, Modifier.weight(1f)) { nuvem.ligarAvisos(false) }
        }
        if (nuvem.situacao.isNotEmpty()) Text(nuvem.situacao, color = Cores.TextoSuave, fontSize = 14.sp)
    }
}

/** Volume automático pela velocidade: compensa o ruído da estrada subindo o volume aos poucos. */
@Composable
private fun VolumeAuto() {
    val ctx = LocalContext.current
    val volume = remember { br.com.civic.launcher.VolumeAutomatico.obter(ctx) }
    Secao("Volume automático pela velocidade") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            br.com.civic.launcher.NivelVolumeAuto.entries.forEach { n ->
                Opcao(n.rotulo, volume.nivel == n, Modifier.weight(1f)) { volume.definirNivel(n) }
            }
        }
        Text(
            "A partir de 40 km/h o volume sobe aos poucos (máximo perto de 110 km/h) e volta ao normal ao reduzir. " +
                "O volume que você escolhe parado é a referência; se você mexer no volume, o app aceita o novo valor.",
            color = Cores.TextoSuave, fontSize = 13.sp,
        )
        if (volume.nivel != br.com.civic.launcher.NivelVolumeAuto.Desligado && volume.volumeBase >= 0) {
            Text("Referência: ${volume.volumeBase} · ajuste agora: ${if (volume.ajusteAtual >= 0) "+" else ""}${volume.ajusteAtual}", color = Cores.Destaque, fontSize = 14.sp)
        }
    }
}

/** Retomar a música de onde parou quando o motor ligar. */
@Composable
private fun MusicaAoLigar() {
    val ctx = LocalContext.current
    val musica = remember { br.com.civic.launcher.RetomarMusica.obter(ctx) }
    var aviso by remember { mutableStateOf<String?>(null) }
    Secao("Música ao ligar o carro") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Opcao("Retomar de onde parou", musica.ligado, Modifier.weight(1f)) { musica.definirLigado(true) }
            Opcao("Não retomar", !musica.ligado, Modifier.weight(1f)) { musica.definirLigado(false) }
        }
        Text(
            "Se a música estava tocando quando você desligou o carro, o Spotify continua de onde parou assim que o motor ligar. " +
                "Se você pausou de propósito, não retoma. Para funcionar melhor, ative o acesso às notificações (abaixo, em Sistema).",
            color = Cores.TextoSuave, fontSize = 13.sp,
        )
        BotaoPilula("Testar agora", Icons.Filled.PlayArrow, Modifier.fillMaxWidth()) {
            aviso = if (musica.retomar()) "Pedido de play enviado ao Spotify." else "Não foi possível agora (em chamada?)."
        }
        aviso?.let { Text(it, color = Cores.Destaque, fontSize = 14.sp) }
    }
}
