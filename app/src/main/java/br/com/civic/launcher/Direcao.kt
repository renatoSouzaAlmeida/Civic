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
    /**
     * Toda chamada ao serviço de acessibilidade (janelas, tocar na lista, dividir) é uma ligação ao sistema que pode ficar parada enquanto a multimídia
     * anima a divisão. Na thread principal isso travava o app ("não está respondendo") e, junto, a multimídia inteira: por isso roda numa thread própria.
     */
    private val fundo = Handler(android.os.HandlerThread("divisao-tela").apply { start() }.looper)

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
        fundo.postDelayed({
            val alternou = DivisorTelaService.alternarDivisao()
            log(ctx, "mapa na frente: pedido ao sistema=$alternou, janelas=${resumoJanelas()}")
            if (!alternou) { semDivisaoAviso(ctx, intentMapa, abrirMapa = false); return@postDelayed }
            divididoPorNos = true
            escolherLado(ctx, intentMapa, 1)
        }, 1800)
    }

    /** Espera a lista da multimídia aparecer e toca no cockpit; se não achar o item, abre o cockpit ao lado pelo sistema. */
    private fun escolherLado(ctx: Context, intentMapa: Intent?, tentativa: Int) {
        fundo.postDelayed({
            if (DivisorTelaService.tocarTexto("tela dividida")) {
                log(ctx, "toquei em \"Civic Renatin (tela dividida)\" (tentativa $tentativa)"); aberta = true
                fundo.postDelayed({
                    log(ctx, "resultado final: janelas=${resumoJanelas()}")
                }, 2000)
            } else if (tentativa < 8) escolherLado(ctx, intentMapa, tentativa + 1)
            else {
                // A lista não apareceu: abre o cockpit ao lado pelo sistema. Não desfaz a divisão nem repete o pedido (dividir duas vezes seguidas travava a multimídia).
                log(ctx, "não achei o item na lista; abrindo o cockpit ao lado. janelas=${resumoJanelas()}")
                aberta = true
                runCatching { ctx.startActivity(Intent(ctx, MainActivityDividida::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)) }
            }
        }, 600)
    }

    /**
     * A tela não dividiu. Sem o serviço de Acessibilidade ligado, o aviso com o passo a passo aparece uma única vez; nas demais, e sempre
     * que o serviço já está ligado (a multimídia é que não dividiu), só um aviso curto e o mapa abre normalmente, sem diálogo.
     */
    private fun semDivisaoAviso(ctx: Context, intentMapa: Intent?, abrirMapa: Boolean = true) {
        val prefs = ctx.getSharedPreferences("preferencias", Context.MODE_PRIVATE)
        if (!DivisorTelaService.ativo() && !prefs.getBoolean("aviso_divisao_visto", false)) { semDivisao = true; return }
        principal.post { Toast.makeText(ctx, "A tela não dividiu: use o botão de tela dividida da multimídia. Abrindo o mapa.", Toast.LENGTH_LONG).show() }
        if (abrirMapa) lancarMapa(ctx, intentMapa, lado = false)
    }

    private fun lancarMapa(ctx: Context, intentMapa: Intent?, lado: Boolean = true) {
        val mapa = Configuracoes.obter(ctx).mapa
        val intent = intentMapa ?: ctx.packageManager.getLaunchIntentForPackage(mapa.pacote)
        if (intent == null) { principal.post { Toast.makeText(ctx, "App de navegação não instalado: ${mapa.pacote}", Toast.LENGTH_LONG).show() }; return }
        runCatching { ctx.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or if (lado) Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT else 0)) }
    }

    /** Fecha o cockpit (e desfaz a divisão, se foi este app que dividiu). */
    fun fechar() {
        aberta = false
        if (divididoPorNos) { divididoPorNos = false; fundo.post { DivisorTelaService.alternarDivisao() } }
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
