package br.com.civic.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Serviço de acessibilidade do Civic Renatin. Faz duas coisas: (1) quando a tela de outro launcher (a do fabricante) aparece,
 * traz o Civic Renatin para a frente (ver GuardaInicio; só usa o nome do app da janela, nunca o conteúdo); (2) pede ao Android
 * "alternar tela dividida" para o modo Direção. O dono liga em Acessibilidade (Config. > Ao ligar a multimídia).
 */
class DivisorTelaService : AccessibilityService() {
    override fun onServiceConnected() {
        instancia = this
        // O sistema religa este serviço quando a central acorda: se a tela já estiver acesa e o launcher não estiver na frente, abre.
        Abertura.registrar(this, "serviço de acessibilidade conectado")
        AbrirLauncher.agendar(this)
    }
    override fun onAccessibilityEvent(evento: AccessibilityEvent?) {
        if (evento?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pacote = evento.packageName?.toString() ?: return
        runCatching { GuardaInicio.janela(this, pacote) }
    }
    override fun onInterrupt() {}
    override fun onUnbind(intent: Intent?): Boolean { instancia = null; return super.onUnbind(intent) }

    companion object {
        @Volatile private var instancia: DivisorTelaService? = null
        fun ativo() = instancia != null
        /** Liga ou desliga a tela dividida do sistema. Devolve false se o serviço não está ligado ou o sistema recusou. */
        /** Janelas de aplicativos na tela, da de cima para a de baixo: (pacote, retângulo na tela). Só o tamanho e a posição, nunca o conteúdo. */
        fun janelas(): List<Pair<String, android.graphics.Rect>>? = instancia?.let { s ->
            runCatching {
                s.windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }.map { w ->
                    val r = android.graphics.Rect(); w.getBoundsInScreen(r)
                    val pacote = w.root?.packageName?.toString() ?: "?"
                    pacote to r
                }
            }.getOrNull()
        }
        /** Toca no item da tela (de qualquer janela, inclusive a lista da própria multimídia) que contém [trecho]. Faz o mesmo que o dono faria com o dedo. */
        fun tocarTexto(trecho: String): Boolean = instancia?.let { s ->
            runCatching {
                s.windows.any { w ->
                    val raiz = w.root ?: return@any false
                    raiz.findAccessibilityNodeInfosByText(trecho).any { n ->
                        var alvo: android.view.accessibility.AccessibilityNodeInfo? = n
                        while (alvo != null && !alvo.isClickable) alvo = alvo.parent
                        alvo?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true
                    }
                }
            }.getOrDefault(false)
        } ?: false
        fun alternarDivisao(): Boolean = instancia?.performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN) == true
    }
}
