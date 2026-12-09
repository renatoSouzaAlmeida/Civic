package br.com.civic.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import br.com.civic.launcher.ui.CivicTheme
import br.com.civic.launcher.ui.DialogoConfigDirecao

/** Modal das opções do modo Direção por cima do mapa (o painel flutuante é uma janela pequena e não comporta um diálogo). */
class ConfigDirecaoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CivicTheme(true) { DialogoConfigDirecao { finish() } } }
    }

    // Ao fechar, o painel é refeito para já valer o novo tamanho, estilo e fundo.
    override fun onDestroy() {
        if (isFinishing && Direcao.painelAberto) runCatching { startService(Intent(this, PainelService::class.java)) }
        super.onDestroy()
    }
}
