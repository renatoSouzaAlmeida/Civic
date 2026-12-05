package br.com.civic.launcher.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.obd.Assistente
import br.com.civic.launcher.obd.ObdMonitor

/** Assistente mecânico (IA): explica falhas, tendências e o mapa de saúde, sem prescrever nem dar diagnóstico definitivo. */
@Composable
fun TelaAssistente(obd: ObdMonitor) {
    val ctx = LocalContext.current.applicationContext
    var carregando by remember { mutableStateOf(false) }
    var resposta by remember { mutableStateOf<String?>(null) }
    var daIa by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var pergunta by remember { mutableStateOf("") }

    fun perguntar(texto: String) {
        pergunta = texto; carregando = true; resposta = null; aviso = null
        Assistente.perguntar(ctx, obd, texto) { r, ia, motivo -> resposta = r; daIa = ia; aviso = motivo; carregando = false }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Secao("Assistente mecânico") {
            Text("Explica as falhas, o mapa de saúde e o que está fora do normal. A IA explica: nunca comanda o carro nem dá diagnóstico definitivo, e só vê dados do carro (sem posição nem nome). É indício, confirme na oficina.", color = Cores.TextoSuave, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { perguntar("Explique o que está fora do normal e o que vale verificar.") }, enabled = !carregando) { Text("O que está fora do normal?", fontSize = 16.sp) }
                TextButton(onClick = { perguntar("Explique as falhas (códigos DTC) atuais e quão urgentes são.") }, enabled = !carregando) { Text("Explicar as falhas", fontSize = 16.sp) }
                TextButton(onClick = { perguntar("Posso seguir viagem com o carro nessas condições?") }, enabled = !carregando) { Text("Posso seguir viagem?", fontSize = 16.sp) }
            }
        }
        if (carregando) Text("Consultando o assistente…", color = Cores.TextoSuave, fontSize = 15.sp)
        resposta?.let { r ->
            Secao(if (daIa) "Resposta do assistente (IA)" else "Explicação local") {
                aviso?.let { Text(it, color = Cores.Amarelo, fontSize = 13.sp) }
                Text(r, color = Cores.Texto, fontSize = 16.sp)
                Text("Pergunta: $pergunta", color = Cores.TextoSuave, fontSize = 12.sp)
            }
        }
    }
}
