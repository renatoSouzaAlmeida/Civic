package br.com.civic.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.Destino

/** "Para onde você vai?": um toque num atalho registra o destino da viagem. Some sozinho em 20 s. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DialogoDestino(aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    fun escolher(nome: String) { Destino.escolher(ctx, nome, "perguntado"); aoFechar() }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Para onde você vai?", fontWeight = FontWeight.Bold) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (listOf("Casa", "Trabalho") + Destino.lugares.map { it.nome }).forEach { n ->
                    Button(onClick = { escolher(n) }) { Text(n, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = aoFechar) { Text("Agora não", fontSize = 18.sp) } },
    )
}
