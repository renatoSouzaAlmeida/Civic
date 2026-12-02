package br.com.civic.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import br.com.civic.launcher.obd.EstadoObd
import br.com.civic.launcher.obd.ObdMonitor
import br.com.civic.launcher.ui.ModoTema
import kotlinx.coroutines.delay
import java.util.Calendar
import br.com.civic.launcher.ui.CivicTheme
import br.com.civic.launcher.ui.HomeScreen

class MainActivity : ComponentActivity() {
    private lateinit var monitor: MediaMonitor
    private lateinit var atualizador: Atualizador
    private lateinit var sensores: Sensores
    private lateinit var obd: ObdMonitor
    private var modoTema by mutableStateOf(ModoTema.Automatico)

    // Localização (velocidade/clima), telefone (sinal da rede) e Bluetooth (ícone de status).
    private val pedirPermissoes =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            sensores.iniciar()
            obd.iniciar()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MonitorTravamento.iniciar(this)
        Abertura.registrar(this, if (savedInstanceState == null) "launcher aberto (${intent?.categories?.joinToString { it.substringAfterLast('.') } ?: "sem categoria"})" else "launcher recriado")
        enableEdgeToEdge()
        monitor = MediaMonitor(this)
        atualizador = Atualizador(this)
        sensores = Sensores(this)
        obd = ObdMonitor.obter(this)
        runCatching { androidx.core.content.ContextCompat.startForegroundService(this, Intent(this, VigiaService::class.java)) }
        Telemetria.obter(this) // eventos de ignição, trajeto e status online para o dashboard
        modoTema = ModoTema.ler(this)
        setContent {
            // Reavalia a cada minuto para o modo automático trocar sozinho ao amanhecer/anoitecer.
            val hora by produceState(horaAtual()) {
                while (true) {
                    delay(60_000)
                    value = horaAtual()
                }
            }
            // No automático, a lanterna acesa (sinal do carro) também ativa o tema escuro, além do horário.
            val lanterna = obd.estado == EstadoObd.Conectado && obd.dados.farolete == true
            CivicTheme(modoTema.escuro(hora) || (modoTema == ModoTema.Automatico && lanterna)) {
                HomeScreen(monitor, atualizador, sensores, obd, modoTema) { alternarTema() }
            }
        }

        val faltando = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            }
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (faltando.isNotEmpty()) pedirPermissoes.launch(faltando.toTypedArray())
    }

    private fun horaAtual() = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    private fun alternarTema() {
        modoTema = modoTema.proximo()
        ModoTema.salvar(this, modoTema)
    }

    // Reinicia ao voltar das Configurações (onde o acesso às notificações é concedido).
    override fun onStart() {
        super.onStart()
        visivel = true
        // O painel de direção só aparece sobre o Waze; ao voltar para o launcher ele sai.
        stopService(Intent(this, PainelService::class.java))
        monitor.iniciar()
        sensores.iniciar()
        obd.iniciar()
        atualizador.verificar()
        // Baixa a manutenção da nuvem (fica com o mais recente), envia de volta e avisa no celular o que estiver vencendo.
        Nuvem.obter(this).baixarESincronizar(Veiculo.obter(this))
    }

    override fun onStop() {
        visivel = false
        monitor.parar()
        sensores.parar()
        super.onStop()
    }

    companion object {
        /** O launcher está na frente (para não reabrir por cima de si mesmo). */
        @Volatile var visivel = false
    }
}
