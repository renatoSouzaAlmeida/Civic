package br.com.civic.launcher

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Modo Direção em tela dividida: o cockpit do Civic Renatin de um lado (esta tela) e o mapa do outro.
 *
 * Como divide: (1) se o launcher já está em tela dividida (o dono dividiu pelo sistema da multimídia), o mapa abre ao lado com
 * FLAG_ACTIVITY_LAUNCH_ADJACENT; (2) senão, se o serviço de acessibilidade opcional está ligado, pede ao Android para dividir a tela e abre o mapa ao lado;
 * (3) senão, avisa como ligar. EXPERIMENTAL: depende de como a multimídia implementa a tela dividida.
 */
object Direcao {
    /** O cockpit do modo Direção está na tela do launcher. */
    var aberta by mutableStateOf(false)
    /** O painel flutuante está na tela (para refazê-lo depois de mudar as opções). */
    @Volatile var painelAberto = false
    private var semDivisao by mutableStateOf(false)
    private var divididoPorNos = false
    private val principal = Handler(Looper.getMainLooper())

    private fun atividade(ctx: Context): Activity? { var c: Context? = ctx; while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }; return null }

    private fun resumoJanelas(): String =
        DivisorTelaService.janelas()?.joinToString(" | ") { (p, r) -> "$p ${r.width()}x${r.height()}@${r.left},${r.top}" } ?: "sem acessibilidade"

    private fun log(ctx: Context, texto: String) = runCatching { Abertura.registrar(ctx, "divisão: $texto") }

    /** Abre o cockpit e coloca o mapa ao lado. [intentMapa] opcional leva direto a um destino (Casa, Trabalho, rotina). */
    fun iniciar(ctx: Context, intentMapa: Intent? = null) {
        if (br.com.civic.launcher.ui.janelaDividida(ctx)) { log(ctx, "já dividida; mapa ao lado"); aberta = true; lancarMapa(ctx, intentMapa); return }
        val servico = DivisorTelaService.ativo()
        val alternou = servico && DivisorTelaService.alternarDivisao()
        log(ctx, "serviço=$servico, pedido ao sistema=$alternou, janelas=${resumoJanelas()}")
        if (!alternou) { aberta = false; semDivisaoAviso(ctx, intentMapa); return }
        // O cockpit só aparece depois de a tela realmente dividir; se a multimídia não dividir, nada fica quebrado.
        divididoPorNos = true
        verificarDivisao(ctx, intentMapa, tentativa = 1)
    }

    private fun verificarDivisao(ctx: Context, intentMapa: Intent?, tentativa: Int) {
        principal.postDelayed({
            when {
                br.com.civic.launcher.ui.janelaDividida(ctx) -> { log(ctx, "dividiu (tentativa $tentativa)"); aberta = true; lancarMapa(ctx, intentMapa) }
                tentativa < 4 -> verificarDivisao(ctx, intentMapa, tentativa + 1)
                else -> { divididoPorNos = false; aberta = false; log(ctx, "o launcher não dividiu (a tela inicial não aceita dividir); tentando com o mapa na frente. janelas=${resumoJanelas()}"); mapaPrimeiro(ctx, intentMapa) }
            }
        }, 800)
    }

    /**
     * Plano B: a tela inicial do sistema não entra em tela dividida nesta multimídia. Então o mapa abre na frente, o sistema divide a partir dele
     * (como o botão da multimídia faz) e o cockpit abre ao lado numa janela comum (MainActivityDividida, que não é a tela inicial).
     */
    private fun mapaPrimeiro(ctx: Context, intentMapa: Intent?) {
        lancarMapa(ctx, intentMapa, lado = false)
        principal.postDelayed({
            val alternou = DivisorTelaService.ativo() && DivisorTelaService.alternarDivisao()
            log(ctx, "mapa na frente: pedido ao sistema=$alternou, janelas=${resumoJanelas()}")
            if (!alternou) { semDivisaoAviso(ctx, intentMapa, abrirMapa = false); return@postDelayed }
            principal.postDelayed({
                divididoPorNos = true; aberta = true
                val ok = runCatching {
                    ctx.startActivity(Intent(ctx, MainActivityDividida::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK))
                }.isSuccess
                log(ctx, "cockpit ao lado: aberto=$ok")
                principal.postDelayed({ log(ctx, "resultado final: janelas=${resumoJanelas()}") }, 1500)
            }, 1500)
        }, 1800)
    }

    /**
     * A tela não dividiu. Sem o serviço de Acessibilidade ligado, o aviso com o passo a passo aparece uma única vez; nas demais, e sempre
     * que o serviço já está ligado (a multimídia é que não dividiu), só um aviso curto e o mapa abre normalmente, sem diálogo.
     */
    private fun semDivisaoAviso(ctx: Context, intentMapa: Intent?, abrirMapa: Boolean = true) {
        val prefs = ctx.getSharedPreferences("preferencias", Context.MODE_PRIVATE)
        if (!DivisorTelaService.ativo() && !prefs.getBoolean("aviso_divisao_visto", false)) { semDivisao = true; return }
        Toast.makeText(ctx, "A tela não dividiu: use o botão de tela dividida da multimídia. Abrindo o mapa.", Toast.LENGTH_LONG).show()
        if (abrirMapa) lancarMapa(ctx, intentMapa, lado = false)
    }

    private fun lancarMapa(ctx: Context, intentMapa: Intent?, lado: Boolean = true) {
        val mapa = Configuracoes.obter(ctx).mapa
        val intent = intentMapa ?: ctx.packageManager.getLaunchIntentForPackage(mapa.pacote)
        if (intent == null) { Toast.makeText(ctx, "App de navegação não instalado: ${mapa.pacote}", Toast.LENGTH_LONG).show(); return }
        runCatching { ctx.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or if (lado) Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT else 0)) }
    }

    /** Fecha o cockpit (e desfaz a divisão, se foi este app que dividiu). */
    fun fechar() {
        aberta = false
        if (divididoPorNos) { divididoPorNos = false; DivisorTelaService.alternarDivisao() }
    }

    private fun visto(ctx: Context) {
        semDivisao = false
        ctx.getSharedPreferences("preferencias", Context.MODE_PRIVATE).edit().putBoolean("aviso_divisao_visto", true).apply()
    }

    /** Aviso de como ligar a divisão quando não foi possível dividir sozinho. */
    @Composable
    fun AvisoSemDivisao() {
        if (!semDivisao) return
        val ctx = androidx.compose.ui.platform.LocalContext.current
        AlertDialog(
            onDismissRequest = { visto(ctx) },
            title = { Text("Dividir a tela", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Para ver o mapa ao lado, divida a tela:\n\n" +
                        "• use o botão de tela dividida da multimídia com o Civic Renatin e o mapa, ou\n" +
                        "• ligue o serviço \"Civic Renatin: dividir a tela\" em Acessibilidade para dividir sozinho (Config. > Painel de direção).\n\n" +
                        "Com a tela já dividida, toque em Direção de novo e o mapa abre ao lado.",
                    fontSize = 18.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    visto(ctx)
                    runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("Abrir Acessibilidade", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { visto(ctx) }) { Text("Entendi", fontSize = 20.sp) } },
        )
    }
}
