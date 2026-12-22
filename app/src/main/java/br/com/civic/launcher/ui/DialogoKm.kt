package br.com.civic.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.KmDiario
import br.com.civic.launcher.Veiculo
import java.util.Locale

/** Janela "Quanto marca o odômetro?": salva o km no app e no banco (a Casa Tech usa para calcular a autonomia). */
@Composable
fun DialogoKm(aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    val v = remember { Veiculo.obter(ctx) }
    var km by remember { mutableStateOf(if (v.kmAtual > 0) v.kmAtual.toString() else "") }
    val valor = km.toIntOrNull()
    // null = digitando; "salvando"; "ok"; ou a mensagem de erro do servidor.
    var estado by remember { mutableStateOf<String?>(null) }
    var horaGravada by remember { mutableStateOf("") }
    val valido = valor != null && valor in 1..2_000_000
    val br = Locale("pt", "BR")
    // Salvou e o servidor confirmou: mostra o sucesso por 4 s e fecha sozinho (o botão Fechar continua valendo).
    LaunchedEffect(estado) { if (estado == "ok") { kotlinx.coroutines.delay(4_000); aoFechar() } }
    AlertDialog(
        // Fechar sem informar também conta como "perguntado hoje": só volta amanhã.
        onDismissRequest = { KmDiario.marcarHoje(ctx); aoFechar() },
        title = { Text("Km do veículo", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Quanto marca o odômetro do painel agora? Isso deixa a autonomia e o combustível mais precisos na Casa Tech.", fontSize = 16.sp)
                Campo("Km atual do painel", km, Modifier, mascara = Mascara.Milhar) { km = it }
                if (v.kmAtual > 0) Text("O app estima %,d km.".format(br, v.kmAtual), fontSize = 13.sp)
                if (km.isNotEmpty() && !valido) Text("Informe um km entre 1 e 2.000.000.", fontSize = 13.sp)
                when (estado) {
                    null -> {}
                    "salvando" -> Text("Salvando no banco…", fontSize = 15.sp)
                    "ok" -> Text("✅ Salvo no banco: %,d km às %s.".format(br, valor ?: 0, horaGravada), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    else -> Text("⚠️ Não consegui gravar no banco: $estado\nO km ficou salvo no aparelho e será reenviado sozinho.", fontSize = 14.sp, color = Cores.Vermelho)
                }
                if (valor != null && v.kmAtual > 0 && valor < v.kmAtual - 5) Text("Esse valor é menor que o km estimado; salve só se for uma correção.", fontSize = 13.sp)
            }
        },
        confirmButton = {
            if (estado == "ok") TextButton(onClick = aoFechar) { Text("Fechar", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            else TextButton(enabled = valido && estado != "salvando", onClick = {
                estado = "salvando"
                v.informarKm(valor!!) { ok, detalhe ->
                    horaGravada = java.text.SimpleDateFormat("HH:mm", br).format(java.util.Date())
                    estado = if (ok) "ok" else detalhe.ifBlank { "erro desconhecido" }
                }
            }) { Text(if (estado == null || estado == "salvando") "Salvar" else "Tentar de novo", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { if (estado != "ok") TextButton(onClick = { KmDiario.marcarHoje(ctx); aoFechar() }) { Text("Agora não", fontSize = 16.sp) } },
    )
}
