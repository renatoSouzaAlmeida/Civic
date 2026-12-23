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

    /**
     * Abre o cockpit e coloca o mapa ao lado. [intentMapa] opcional leva direto a um destino (Casa, Trabalho, rotina).
     * Nesta multimídia a tela inicial não entra em tela dividida: então o mapa abre na frente, o sistema divide a partir dele e o app toca,
     * sozinho, no item "Civic Renatin (tela dividida)" da lista que a multimídia mostra do outro lado (o mesmo toque que o dono daria).
     */
    fun iniciar(ctx: Context, intentMapa: Intent? = null) {
        if (br.com.civic.launcher.ui.janelaDividida(ctx)) { log(ctx, "já dividida; mapa ao lado"); aberta = true; lancarMapa(ctx, intentMapa); return }
        if (!DivisorTelaService.ativo()) { log(ctx, "serviço de acessibilidade desligado"); aberta = false; semDivisaoAviso(ctx, intentMapa); return }
        lancarMapa(ctx, intentMapa, lado = false)
        principal.postDelayed({
            val alternou = DivisorTelaService.alternarDivisao()
            log(ctx, "mapa na frente: pedido ao sistema=$alternou, janelas=${resumoJanelas()}")
            if (!alternou) { semDivisaoAviso(ctx, intentMapa, abrirMapa = false); return@postDelayed }
            divididoPorNos = true
            escolherLado(ctx, intentMapa, 1)
        }, 1800)
    }

    /** Espera a lista da multimídia aparecer e toca no cockpit; se não achar o item, abre o cockpit ao lado pelo sistema. */
    private fun escolherLado(ctx: Context, intentMapa: Intent?, tentativa: Int) {
        principal.postDelayed({
            if (DivisorTelaService.tocarTexto("tela dividida")) {
                log(ctx, "toquei em \"Civic Renatin (tela dividida)\" (tentativa $tentativa)"); aberta = true
                principal.postDelayed({
                    log(ctx, "resultado final: janelas=${resumoJanelas()}")
                    if (launcherEstreito()) consertarFaixa(ctx, intentMapa)
                }, 2000)
            } else if (tentativa < 8) escolherLado(ctx, intentMapa, tentativa + 1)
            else {
                // A multimídia dividiu em cima/embaixo e a lista não apareceu: sobra só a barra escura. Desfaz a divisão e volta ao launcher,
                // de onde o botão de tela dividida da multimídia funciona (divide Waze e launcher lado a lado).
                log(ctx, "não achei o item na lista; desfazendo a divisão. janelas=${resumoJanelas()}")
                DivisorTelaService.alternarDivisao(); divididoPorNos = false; aberta = false
                principal.postDelayed({
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    Toast.makeText(ctx, "Agora toque no botão de tela dividida da multimídia.", Toast.LENGTH_LONG).show()
                }, 700)
            }
        }, 600)
    }

    /** Depois da divisão em cima/embaixo da multimídia o launcher fica reduzido a uma tira (largura mínima) e sobra uma barra escura. */
    private fun launcherEstreito(): Boolean =
        DivisorTelaService.janelas()?.any { (p, r) -> p == "br.com.civic.launcher" && r.width() < 500 } == true

    /** Repete o que o dono fazia à mão: Início e pedir de novo; com o launcher já dividido, o mapa abre ao lado e a tela se refaz sem a barra. */
    private fun consertarFaixa(ctx: Context, intentMapa: Intent?) {
        log(ctx, "launcher ficou estreito; refazendo a divisão (Início + mapa ao lado)")
        runCatching { ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        principal.postDelayed({
            lancarMapa(ctx, intentMapa)
            principal.postDelayed({ log(ctx, "depois de refazer: janelas=${resumoJanelas()}") }, 2500)
        }, 900)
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
