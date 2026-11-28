package br.com.civic.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.civic.launcher.NotifSistema
import br.com.civic.launcher.NotificacoesSistema
import br.com.civic.launcher.obd.AnaliseAdaptador
import br.com.civic.launcher.obd.ObdMonitor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Notificações da multimídia (a central não mostra a gaveta): ativas, as que chegaram desde que o app abriu e envio à nuvem. */
@Composable
fun SecaoNotificacoesSistema() {
    val ctx = LocalContext.current
    val ns = remember { NotificacoesSistema.obter(ctx) }
    LaunchedEffect(Unit) { ns.recarregar() }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale("pt", "BR")) }

    Secao("Notificações da multimídia") {
        if (!ns.permitido) {
            Text("O Civic Renatin precisa do acesso às notificações para ler os avisos do sistema.", color = Cores.TextoSuave, fontSize = 15.sp)
            BotaoPilula("Permitir acesso às notificações", Icons.Filled.Notifications, Modifier.fillMaxWidth()) {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotaoPilula("Atualizar", Icons.Filled.Refresh, Modifier.weight(1f)) { ns.recarregar() }
            BotaoPilula("Enviar para a nuvem", Icons.Filled.CloudUpload, Modifier.weight(1f)) { ns.recarregar(); ns.enviar() }
        }
        ns.situacao?.let { Text(it, color = Cores.Texto, fontSize = 15.sp) }
        Text("Ativas agora", color = Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (ns.ativas.isEmpty()) Text("Nenhuma.", color = Cores.TextoSuave, fontSize = 14.sp)
        ns.ativas.forEach { ItemNotif(it, fmt) }
        val antigas = ns.historico.filter { h -> ns.ativas.none { it.assinatura == h.assinatura } }
        if (antigas.isNotEmpty()) {
            Text("Já saíram (desde que o app abriu)", color = Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            antigas.forEach { ItemNotif(it, fmt) }
        }
    }
}

@Composable
private fun ItemNotif(n: NotifSistema, fmt: SimpleDateFormat) {
    Column {
        Text("${n.app}${if (n.titulo.isNotEmpty()) " — ${n.titulo}" else ""}", color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (n.texto.isNotEmpty()) Text(n.texto, color = Cores.Texto, fontSize = 14.sp)
        Text("${fmt.format(Date(n.em))} · ${n.pacote}${n.canal?.let { " · canal $it" } ?: ""}${if (n.fixa) " · fixa" else ""}", color = Cores.TextoSuave, fontSize = 12.sp)
    }
}

/** Conexão do adaptador OBD: situação, registro de cada tentativa (com o motivo da falha) e botões para reconectar. */
@Composable
fun SecaoConexaoObd(obd: ObdMonitor) {
    val ctx = LocalContext.current
    var envio by remember { mutableStateOf<String?>(null) }
    Secao("Conexão do adaptador") {
        Text(obd.descricaoSituacao(), color = Cores.Texto, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotaoPilula("Reconectar agora", Icons.Filled.Refresh, Modifier.weight(1f)) { obd.reconectarAgora() }
            BotaoPilula("Esquecer e procurar", Icons.Filled.Bluetooth, Modifier.weight(1f)) { obd.reconectarAgora(esquecerAdaptador = true) }
        }
        BotaoPilula("Enviar registro para a nuvem", Icons.Filled.CloudUpload, Modifier.fillMaxWidth()) {
            envio = "Enviando…"
            AnaliseAdaptador.obter(ctx).enviarConexao(obd.registroConexao.toList()) { ok -> envio = if (ok) "Registro enviado." else "Sem internet agora." }
        }
        envio?.let { Text(it, color = Cores.TextoSuave, fontSize = 14.sp) }
        if (obd.registroConexao.isEmpty()) Text("Nenhuma tentativa registrada ainda.", color = Cores.TextoSuave, fontSize = 14.sp)
        obd.registroConexao.take(25).forEach { Text(it, color = Cores.Texto, fontSize = 13.sp, fontFamily = FontFamily.Monospace) }
    }
}
