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

/** Câmera do carro (AZDOME): nome da rede e senha da câmera e o botão de sondagem; mostra o que ela respondeu. */
@Composable
fun SecaoCamera() {
    val ctx = LocalContext.current
    var ssid by remember { mutableStateOf(CameraCarro.ssid(ctx)) }
    var senha by remember { mutableStateOf(CameraCarro.senha(ctx)) }
    Secao("Câmera do carro (AZDOME): sondagem") {
        Text("Testa a integração com a câmera: a multimídia entra no Wi-Fi da câmera só durante o teste (a internet continua pelos dados móveis), vê o que ela responde e manda o resultado para a nuvem. Feche o app da AZDOME no celular antes (a câmera aceita um aparelho por vez). Se não conectar: use o Wi-Fi 2,4G da câmera (a central pode não ter 5 GHz) ou ligue o Wi-Fi da câmera à mão nas Configurações do Android e toque em Testar.", color = Cores.TextoSuave, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Campo("Wi-Fi da câmera", ssid, Modifier.weight(1f)) { ssid = it; CameraCarro.salvar(ctx, ssid, senha) }
            Campo("Senha (padrão 12345678)", senha, Modifier.weight(1f)) { senha = it; CameraCarro.salvar(ctx, ssid, senha) }
        }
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
