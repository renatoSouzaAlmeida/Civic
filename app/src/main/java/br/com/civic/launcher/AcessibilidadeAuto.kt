package br.com.civic.launcher

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/**
 * A multimídia desliga o serviço de acessibilidade sempre que é desligada. Com a permissão WRITE_SECURE_SETTINGS (concedida uma vez por adb)
 * o app o liga de novo sozinho; sem ela, não faz nada e o aviso do launcher leva o dono à tela de ligar.
 */
object AcessibilidadeAuto {
    private fun nome(ctx: Context) = ComponentName(ctx, DivisorTelaService::class.java).flattenToString()

    fun ligada(ctx: Context): Boolean =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { it.equals(nome(ctx), true) }

    fun temPermissao(ctx: Context) = ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Liga o serviço se estiver desligado e houver permissão. Devolve true se ele está ligado ao final. */
    fun religar(ctx: Context): Boolean {
        if (ligada(ctx)) return true
        if (!temPermissao(ctx)) return false
        return runCatching {
            val atual = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val novo = if (atual.isBlank()) nome(ctx) else "$atual:${nome(ctx)}"
            Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, novo)
            Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            Abertura.registrar(ctx, "acessibilidade religada sozinha")
            true
        }.getOrDefault(false)
    }
}
