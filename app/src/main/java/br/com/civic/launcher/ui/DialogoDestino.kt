package br.com.civic.launcher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.Achado
import br.com.civic.launcher.BuscaDestino
import br.com.civic.launcher.Destino

/** "Para onde você vai?": um toque num atalho registra o destino da viagem; "Outro destino" abre a busca por nome ou endereço. Some sozinho em 20 s. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DialogoDestino(aoFechar: () -> Unit) {
    val ctx = LocalContext.current
    var buscando by remember { mutableStateOf(false) }
    fun escolher(nome: String) { Destino.escolher(ctx, nome, "perguntado"); aoFechar() }
    if (buscando) { DialogoBuscaDestino(aoFechar) { a -> Destino.escolher(ctx, a.rotulo, "buscado", a.lat, a.lon); aoFechar() }; return }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Para onde você vai?", fontWeight = FontWeight.Bold) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (listOf("Casa", "Trabalho") + Destino.lugares.map { it.nome }).forEach { n ->
                    Button(onClick = { escolher(n) }) { Text(n, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                }
                OutlinedButton(onClick = { Destino.digitando = true; buscando = true }) { Text("Informar destino", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = aoFechar) { Text("Agora não", fontSize = 18.sp) } },
    )
}

/** Digite o nome do lugar (ex.: "Hospital Santa Lúcia") ou o endereço; a busca mostra os resultados e o escolhido é salvo na viagem. */
@Composable
fun DialogoBuscaDestino(aoFechar: () -> Unit, aoEscolher: (Achado) -> Unit) {
    val ctx = LocalContext.current
    var texto by remember { mutableStateOf("") }
    var resultados by remember { mutableStateOf<List<Achado>?>(null) }
    var buscando by remember { mutableStateOf(false) }
    fun buscar() {
        if (texto.trim().length < 3 || buscando) return
        buscando = true; resultados = null
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        Thread { val r = runCatching { BuscaDestino.buscar(ctx, texto) }.getOrDefault(emptyList()); handler.post { resultados = r; buscando = false } }.start()
    }
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Informar destino", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    texto, { texto = it }, label = { Text("Nome do lugar ou endereço") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { buscar() }),
                )
                if (buscando) Text("Buscando…", fontSize = 16.sp)
                resultados?.let { lista ->
                    if (lista.isEmpty()) Text("Não encontrei esse lugar. Tente com mais detalhes (cidade ou bairro).", fontSize = 16.sp)
                    else Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        lista.forEach { a ->
                            Column(Modifier.fillMaxWidth().clickable { aoEscolher(a) }.padding(vertical = 6.dp)) {
                                Text(a.nome, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                if (a.detalhe.isNotEmpty()) Text(a.detalhe, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { buscar() }, enabled = texto.trim().length >= 3 && !buscando) { Text("Buscar", fontSize = 18.sp) } },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar", fontSize = 18.sp) } },
    )
}
