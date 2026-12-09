package br.com.civic.launcher.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.CameraCarro
import br.com.civic.launcher.Configuracoes
import br.com.civic.launcher.GravadorCamera

/** Câmera do carro (AZDOME): nome da rede e senha da câmera e o botão de sondagem; mostra o que ela respondeu. */
@Composable
fun SecaoCamera() {
    val ctx = LocalContext.current
    var ssid by remember { mutableStateOf(CameraCarro.ssid(ctx)) }
    var senha by remember { mutableStateOf(CameraCarro.senha(ctx)) }
    val config = remember { Configuracoes.obter(ctx) }
    Secao("Câmera do carro (AZDOME): gravar em situação de perigo") {
        Text("Quando a caixa-preta dispara (frenagem brusca, possível colisão, SOS ou alerta crítico), a multimídia entra no Wi-Fi da câmera e grava um trecho do vídeo (só imagem, câmera 1) em Filmes/Civic Câmera, guardando os 12 mais recentes. Grava só o DEPOIS do evento; o ANTES fica no gravador de ciclo da própria câmera. Experimental. Atenção: usar o Wi-Fi da central pode derrubar o CarPlay/Android Auto sem fio durante a gravação.", color = Cores.TextoSuave, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Opcao("Gravar nos eventos", config.cameraEventosAtiva, Modifier.weight(1f)) { config.salvarCameraEventos(true, config.cameraSegundos) }
            Opcao("Desligado", !config.cameraEventosAtiva, Modifier.weight(1f)) { config.salvarCameraEventos(false, config.cameraSegundos) }
        }
        if (config.cameraEventosAtiva) {
            Text("Duração do trecho", color = Cores.Texto, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(20, 30, 45).forEach { v -> Opcao("$v s", config.cameraSegundos == v, Modifier.weight(1f)) { config.salvarCameraEventos(true, v) } }
            }
            BotaoPilula("Gravar um trecho agora (teste)", Icons.Filled.Videocam, Modifier.fillMaxWidth()) { GravadorCamera.gravar(ctx, "teste") }
        }
        GravadorCamera.situacao?.let { Text(it, color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
    Secao("Câmera do carro (AZDOME): sondagem") {
        Text("Testa a integração com a câmera: a multimídia entra no Wi-Fi da câmera só durante o teste (a internet continua pelos dados móveis), vê o que ela responde e manda o resultado para a nuvem. Feche o app da AZDOME no celular antes (a câmera aceita um aparelho por vez). Se não conectar: use o Wi-Fi 2,4G da câmera (a central pode não ter 5 GHz) ou ligue o Wi-Fi da câmera à mão nas Configurações do Android e toque em Testar.", color = Cores.TextoSuave, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Campo("Wi-Fi da câmera", ssid, Modifier.weight(1f)) { ssid = it; CameraCarro.salvar(ctx, ssid, senha) }
            Campo("Senha (padrão 12345678)", senha, Modifier.weight(1f)) { senha = it; CameraCarro.salvar(ctx, ssid, senha) }
        }
        var sugestao by remember { mutableStateOf(CameraCarro.sugestaoAtiva(ctx)) }
        Text("Conexão automática: o Android pede sua permissão uma única vez e depois conecta sozinho no Wi-Fi da câmera sempre que ela estiver ligada, sem a janela de Cancelar/Conectar. Pode derrubar o Wi-Fi atual da multimídia (CarPlay/Android Auto sem fio).", color = Cores.TextoSuave, fontSize = 14.sp)
        BotaoPilula(if (sugestao) "Conexão automática: ligada (tocar para desligar)" else "Ligar conexão automática", Icons.Filled.Videocam, Modifier.fillMaxWidth()) {
            if (sugestao) CameraCarro.desativarSugestao(ctx) else CameraCarro.ativarSugestao(ctx)
            sugestao = CameraCarro.sugestaoAtiva(ctx)
        }
        CameraCarro.situacaoSugestao?.let { Text(it, color = Cores.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        var aoVivo by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotaoPilula("Ver ao vivo", Icons.Filled.Videocam, Modifier.weight(1f)) { aoVivo = true }
            BotaoPilula(if (CameraCarro.ocupado) "Testando…" else "Testar a câmera", Icons.Filled.Videocam, Modifier.weight(1f)) { CameraCarro.sondar(ctx) }
        }
        if (aoVivo) CameraAoVivo { aoVivo = false }
        CameraCarro.situacao?.let { Text(it, color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        CameraCarro.linhas.forEach { Text(it, color = Cores.TextoSuave, fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
    }
}
