package br.com.civic.launcher

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Acesso às notificações da multimídia (Configurações > Acesso às notificações). Serve para o MediaMonitor ler as sessões
 * de mídia (capa do Spotify) e para o NotificacoesSistema mostrar e enviar à nuvem as notificações que esta multimídia
 * não deixa ver (ex.: o ⚠ da barra de status).
 */
class MediaListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        instancia = this
        NotificacoesSistema.obter(this).recarregar(enviarRetrato = true)
    }

    override fun onListenerDisconnected() { if (instancia === this) instancia = null }

    override fun onNotificationPosted(sbn: StatusBarNotification) { NotificacoesSistema.obter(this).chegou(sbn) }

    override fun onNotificationRemoved(sbn: StatusBarNotification) { NotificacoesSistema.obter(this).removida(sbn) }

    companion object {
        @Volatile var instancia: MediaListenerService? = null
            private set
    }
}
