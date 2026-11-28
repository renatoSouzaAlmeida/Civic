package br.com.civic.launcher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.obd.EstadoObd
import br.com.civic.launcher.obd.ObdMonitor

/**
 * Adaptador OBD (botão "Adaptador" da tela do OBD): situação com o motivo de não conectar, Ligar Bluetooth,
 * Reconectar agora, Procurar adaptadores (lista para escolher) e as últimas linhas do registro da conexão.
 */
@Composable
fun DialogoAdaptador(obd: ObdMonitor, aoAnalisar: (() -> Unit)? = null, aoFechar: () -> Unit) {
    var buscou by remember { mutableStateOf(false) }
    // Atualiza a situação (Bluetooth ligado, contagem da próxima tentativa) a cada segundo.
    var tique by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1_000); tique++ } }
    val btLigado = remember(tique) { obd.bluetoothLigado }
    val situacao = remember(tique, obd.estado) { obd.descricaoSituacao() }

    AlertDialog(
        onDismissRequest = aoFechar,
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar", fontSize = 22.sp) } },
        title = { Text("Adaptador OBD") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(situacao, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (obd.estado == EstadoObd.Conectado) Cores.Ok else Cores.Texto)
                if (!btLigado) BotaoPilula("Ligar Bluetooth", Icons.Filled.Bluetooth, Modifier.fillMaxWidth()) { obd.ligarBluetooth() }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BotaoPilula("Reconectar agora", Icons.Filled.Refresh, Modifier.weight(1f)) { obd.reconectarAgora() }
                    BotaoPilula("Procurar adaptadores", Icons.Filled.Search, Modifier.weight(1f)) { buscou = true; obd.buscarLista() }
                }
                if (buscou) {
                    if (obd.buscandoLista) Text("Buscando aparelhos Bluetooth…", fontSize = 18.sp)
                    else if (obd.encontrados.isEmpty()) Text("Nenhum aparelho encontrado. Confira o Bluetooth, a ignição e se o adaptador não está conectado ao celular.", fontSize = 16.sp)
                    obd.encontrados.forEach { d ->
                        Text(
                            "${d.nome}  (${d.endereco})", fontSize = 20.sp,
                            modifier = Modifier.fillMaxWidth().clickable { obd.escolher(d); aoFechar() }.padding(vertical = 10.dp),
                        )
                    }
                }
                aoAnalisar?.let { BotaoPilula("Analisar o que o carro informa (marcha, setas, faróis…)", Icons.Filled.Search, Modifier.fillMaxWidth()) { it() } }
                Text("Registro da conexão", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (obd.registroConexao.isEmpty()) Text("Nenhuma tentativa registrada ainda.", fontSize = 14.sp)
                obd.registroConexao.take(8).forEach { Text(it, fontSize = 13.sp, fontFamily = FontFamily.Monospace) }
                Text("Registro completo e envio para a nuvem: Diagnóstico > Análise.", fontSize = 13.sp, color = Cores.TextoSuave)
            }
        },
    )
}
