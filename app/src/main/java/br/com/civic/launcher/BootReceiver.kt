package br.com.civic.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Liga o Vigia (GPS, estacionamento, telemetria, condução) assim que a multimídia/tablet liga ou o app é atualizado.
 * Sem isto o monitoramento só começava quando a tela do launcher era aberta, e no Honda Fit o CarPlay abre direto,
 * então o launcher nunca aparecia, nada era monitorado e o aviso de estacionamento não saía.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, "android.intent.action.QUICKBOOT_POWERON", "com.htc.intent.action.QUICKBOOT_POWERON", Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Abertura.registrar(context, "evento do sistema: ${intent.action?.substringAfterLast('.')}")
                // Espera o sistema terminar de ligar antes de mexer nas configurações de acessibilidade.
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ AcessibilidadeAuto.religar(context.applicationContext) }, 20_000L)
                runCatching { ContextCompat.startForegroundService(context, Intent(context, VigiaService::class.java)) }
                // Ao ligar a multimídia, o launcher vem para a frente (algumas abrem a tela do fabricante por cima). Não na atualização do app.
                if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) { AbrirLauncher.agendar(context); TocarAoLigar.agendar(context) }
            }
        }
    }
}
