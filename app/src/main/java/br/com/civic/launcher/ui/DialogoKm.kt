package br.com.civic.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
    val br = Locale("pt", "BR")
    AlertDialog(
        // Fechar sem informar também conta como "perguntado hoje": só volta amanhã.
        onDismissRequest = { KmDiario.marcarHoje(ctx); aoFechar() },
        title = { Text("Km do veículo", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Quanto marca o odômetro do painel agora? Isso deixa a autonomia e o combustível mais precisos na Casa Tech.", fontSize = 16.sp)
                Campo("Km atual do painel", km, Modifier, mascara = Mascara.Milhar) { km = it }
                if (v.kmAtual > 0) Text("O app estima %,d km.".format(br, v.kmAtual), fontSize = 13.sp)
                if (valor != null && v.kmAtual > 0 && valor < v.kmAtual - 5) Text("Esse valor é menor que o km estimado; salve só se for uma correção.", fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = valor != null && valor > 0, onClick = { valor?.let { v.informarKm(it) }; aoFechar() }) { Text("Salvar", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = { KmDiario.marcarHoje(ctx); aoFechar() }) { Text("Agora não", fontSize = 16.sp) } },
    )
}
