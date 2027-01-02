package br.com.civic.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Uma evolução: pedidos seguidos sobre o mesmo módulo e assunto ficam juntos, num só item. [versao] é a faixa de versões do app. */
data class Evolucao(val versao: String, val data: String, val modulo: String, val resumo: String)

/**
 * Histórico de versões. REGRA: todo novo pedido entra aqui (no topo) com o número da versão em que foi entregue; pedidos seguidos do mesmo
 * módulo e assunto se juntam ao item existente (a faixa de versões cresce e o resumo é reescrito). Versão = 1.4.(execução do CI − 256).
 */
object HistoricoVersoes {
    val itens = listOf(
        Evolucao("1.4.70", "02/01", "Combustível", "Fim da identificação automática de abastecimento (só valem os lançados à mão). No cadastro, escolha entre Gasolina comum, Gasolina aditivada e Etanol."),
        Evolucao("1.4.69", "01/01", "Geofence", "Avisos de entrada e saída das áreas (Telegram, sino e faixa) desligados: eram muitos e pouco relevantes. As áreas continuam valendo para reconhecer lugares."),
        Evolucao("1.4.64 a 1.4.66", "28/12", "Estabilidade", "Retirada a vibração dos toques (travava a tela quando o sistema da multimídia estava ocupado). Erros do app são contidos e registrados em vez de fechar o launcher (com disjuntor para falhas em laço); o vigia da tela principal registra onde o app parou por mais de 4 s; os nomes do app aparecem legíveis nos registros."),
        Evolucao("1.4.63", "27/12", "Estabilidade", "Corrigida a falha que derrubava o launcher em laço (a placa do carro na Home quando a área disponível ficava pequena demais), que travava a multimídia e impedia fechar janelas e abrir a câmera de ré."),
        Evolucao("1.4.61", "26/12", "Estabilidade", "O religar sozinho da acessibilidade fica desligado por padrão (opção em Config.), pois coincidiu com reinícios do app ao ligar a multimídia, e o play automático do Spotify roda fora da thread principal."),
        Evolucao("1.4.60", "26/12", "Painel de direção", "Novos estilos Modelo A (completo) e Modelo B (minimalista): faixas horizontais no topo ou embaixo, com fundo escuro ou transparente, conforme a especificação de design."),
        Evolucao("1.4.58", "26/12", "Estabilidade", "O app passa a registrar o motivo de qualquer falha que o derrube, e o religar da acessibilidade espera o sistema ligar e tenta no máximo uma vez por minuto."),
        Evolucao("1.4.57, 1.4.59 e 1.4.62", "26 e 27/12", "Spotify", "Ao ligar a multimídia (ou ao acordar dela), o Spotify toca sozinho o que estava engatilhado (opção em Config. > Ao ligar a multimídia): abre o Spotify 2 s depois de ligar, dá o play e volta ao launcher."),
        Evolucao("1.4.53, 1.4.54 e 1.4.67", "24/12 a 01/01", "Destino", "A janela também tem \"Informar outro destino\" (busca por nome ou endereço, já navegando) e \"Cadastrar novo endereço\". Em todos os layouts da Home, tocar no mapa abre uma janela com os destinos cadastrados (Casa, Trabalho e lugares); o escolhido vai para o mapa padrão já navegando."),
        Evolucao("1.4.52", "24/12", "Destino e acessibilidade", "O botão Direção agora manda o destino escolhido (Casa, Trabalho, lugar ou busca) para o Waze. A acessibilidade pode ser religada sozinha ao ligar a multimídia, se a permissão especial for concedida por adb."),
        Evolucao("1.4.50", "22/12", "Acessibilidade", "Aviso ao abrir o app quando a acessibilidade (necessária para a tela dividida) foi desligada pela multimídia após a atualização, com atalho direto para a tela de ligar."),
        Evolucao("1.4.49", "22/12", "Spotify", "Botão de coração para curtir a música (Músicas Curtidas) nos cartões do Spotify, quando o Spotify oferece a ação."),
        Evolucao("1.4.47", "18/12", "Segurança", "Corrigido o aviso falso de fadiga (“dirigindo há 23760 h”): a contagem usa um relógio que não é afetado pelo ajuste de data da multimídia. Viagens com relógio errado não são mais gravadas."),
        Evolucao("1.4.39 a 1.4.42 e 1.4.46", "13 e 15/12", "Destino da viagem", "Atalhos de lugares conhecidos (Casa, Trabalho e os seus), pergunta “Para onde você vai?” ao sair, busca por nome ou endereço (“Informar destino”) e reconhecimento do lugar ao chegar. O destino vai para o aviso do Telegram e para o banco (Casa Tech)."),
        Evolucao("1.4.45", "15/12", "Atualização do app", "O aviso na barra do topo ficou simples: “verificando…” em laranja, sem mostrar o erro técnico quando não há internet."),
        Evolucao("1.4.44", "15/12", "Histórico de versões", "Nova página em Config com a lista das evoluções do app, por versão e módulo."),
        Evolucao("1.4.43", "15/12", "Tema", "O tema automático segue só o horário (claro de dia, escuro à noite); o farol aceso não conta mais."),
        Evolucao("1.4.37 e 1.4.38", "12/12", "Central de notificações", "Passou a abrir como pop-up no centro da tela, sem quebrar o título em janela estreita."),
        Evolucao("1.4.16 a 1.4.36, 1.4.49 e 1.4.56", "09 a 12/12 e 22 a 26/12", "Tela dividida", "Corrigido o travamento da multimídia ao dividir: as chamadas ao sistema saem da thread principal e o app não repete nem desfaz a divisão sozinho. Quando a multimídia divide em cima/embaixo e deixa só a barra escura, o app desfaz a divisão e volta ao launcher. Detecção da divisão pelo tamanho da janela, cockpit só depois de dividir, entrada própria no seletor da multimídia, recuo da Home pela faixa coberta (acessibilidade), botões da Home em faixa própria, registro de diagnóstico no banco e divisão automática a partir do mapa, tocando no item da lista da multimídia."),
        Evolucao("1.4.17 e 1.4.29", "09 e 10/12", "Painel de direção", "Ícone de ajustes com todas as opções do modo; novo estilo Dividido (Spotify de um lado; velocidade, setas, dados do motor e atalhos do carro do outro)."),
        Evolucao("1.4.34", "11/12", "Viagens", "A análise de cada viagem no launcher ganhou o layout da análise de condução da web: indicadores, nota com ranking, eventos, gráficos, linha do tempo e sinais do carro."),
        Evolucao("1.4.31 a 1.4.33 e 1.4.48", "11 e 22/12", "Km do veículo", "Botão na Home, atalho no ícone do app e pergunta diária; o km é gravado no banco e só aparece como salvo depois da confirmação do servidor. Depois de salvo, a janela mostra o sucesso por 4 segundos e fecha sozinha."),
        Evolucao("1.4.28", "10/12", "Estacionamento", "O aviso sai na hora, sem esperar o endereço, e a nuvem reage em cerca de 75 s de silêncio."),
        Evolucao("1.4.26", "10/12", "Viagens (servidor)", "Visão de viagens detalhadas para a Casa Tech, com origem, destino, combustível e condução; fim de viagem esquecida aberta."),
        Evolucao("1.4.23 a 1.4.25", "10/12", "Config e Rotina diária", "Seções redistribuídas nas duas colunas; rotina com local atual (GPS) e clonagem; nome do lugar nos avisos do Telegram e no histórico de vagas."),
        Evolucao("1.4.14 e 1.4.15", "09/12", "Câmera", "Só pede o Wi-Fi quando a rede da câmera está no ar, e conecta sozinho por sugestão de rede."),
        Evolucao("1.4.12", "08/12", "Viagens", "Correção de km e tempo subcontados (intervalos do OBD), zona morta do GPS e ajuste do painel no km."),
        Evolucao("1.4.10", "08/12", "Combustível", "Aviso de reserva (sinal do carro e nível do tanque), com voz, Telegram e ícone na Home."),
        Evolucao("1.4.9", "08/12", "Atualização do app", "Mostra o motivo da falha, não trava em “Baixando” e tem plano B sem a API do GitHub."),
        Evolucao("1.4.6 a 1.4.8", "08/12", "Velocidade", "Velocidade centralizada (ignora OBD velho), aviso de outros aparelhos BLE concorrendo e opção de igualar ao painel do carro."),
        Evolucao("1.4.3 a 1.4.13", "08 e 09/12", "Home Spotify + Esportivo", "Novo layout: Spotify com capa em tela cheia (hoje 40% da tela), painel esportivo do veículo que segue o tema, controles acima dos botões."),
        Evolucao("1.4.1 e 1.4.2", "06/12", "OBD", "Teste guiado explica a marcha S e ECON validado no carro; pedal do acelerador ao lado do freio, também registrado na viagem."),
        Evolucao("1.4.0", "05/12", "Arquitetura", "Assistente mecânico (IA), perfis de veículo e adaptadores, persistência local em SQLite, partida mais rápida e dados de qualidade na Casa Tech."),
    )
}

/** Página do histórico de versões (tela cheia). */
@Composable
fun PaginaHistoricoVersoes(aoFechar: () -> Unit) {
    Dialog(onDismissRequest = aoFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Cores.Fundo).padding(horizontal = 24.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Histórico de versões", color = Cores.Texto, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("Cada pedido vira uma versão; pedidos seguidos do mesmo assunto ficam juntos.", color = Cores.TextoSuave, fontSize = 14.sp)
                }
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Cores.Chip).clickable(onClick = aoFechar).padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text("Fechar", color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(HistoricoVersoes.itens) { e ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Cores.CartaoSolido).border(1.dp, Cores.Borda, RoundedCornerShape(16.dp)).padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(Modifier.width(150.dp)) {
                            Text(e.versao, color = Cores.Destaque, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(e.data, color = Cores.TextoSuave, fontSize = 13.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(e.modulo, color = Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(e.resumo, color = Cores.TextoSuave, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}
