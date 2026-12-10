package br.com.civic.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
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

open class MainActivity : ComponentActivity() {
    private lateinit var monitor: MediaMonitor
    private lateinit var atualizador: Atualizador
    private lateinit var sensores: Sensores
    private lateinit var obd: ObdMonitor
    private var modoTema by mutableStateOf(ModoTema.Automatico)
    private val principal = Handler(Looper.getMainLooper())
    private var inicioMs = 0L
    private var pendentesRede = false

    /** Atualização do app e sincronização com a nuvem esperam o OBD conectar (ou 8 s): a rede e o disco não disputam com a conexão do adaptador. */
    private val aposObd = object : Runnable {
        var tentativas = 0
        override fun run() {
            if (!visivel) return
            if (obd.estado == EstadoObd.Conectado || ++tentativas >= 16) { executarPendentesRede(); return }
            principal.postDelayed(this, 500)
        }
    }

    private fun executarPendentesRede() {
        if (pendentesRede) return
        pendentesRede = true
        atualizador.verificar()
        // Baixa a manutenção da nuvem (fica com o mais recente), envia de volta e avisa no celular o que estiver vencendo.
        Nuvem.obter(this).baixarESincronizar(Veiculo.obter(this))
    }

    // Localização (velocidade/clima), telefone (sinal da rede) e Bluetooth (ícone de status).
    private val pedirPermissoes =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            sensores.iniciar()
            obd.iniciar()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        inicioMs = SystemClock.elapsedRealtime()
        conferirTamanho(resources.configuration)
        br.com.civic.launcher.obd.PerfilVeiculo.iniciar(this)
        // O OBD é o que mais demora para ficar pronto: começa a conectar antes de montar o resto.
        obd = ObdMonitor.obter(this)
        obd.iniciar()
        MonitorTravamento.iniciar(this)
        Abertura.registrar(this, if (savedInstanceState == null) "launcher aberto (${intent?.categories?.joinToString { it.substringAfterLast('.') } ?: "sem categoria"})" else "launcher recriado")
        enableEdgeToEdge()
        monitor = MediaMonitor(this)
        atualizador = Atualizador(this)
        sensores = Sensores(this)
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
            // Mede a abertura (vai para a nuvem junto com o registro de aberturas): tempo da criação da tela até a Home desenhada.
            if (savedInstanceState == null) LaunchedEffect(Unit) { Abertura.registrar(this@MainActivity, "Home pronta em ${SystemClock.elapsedRealtime() - inicioMs} ms") }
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

    // Tela dividida: a janela muda de tamanho sem recriar a Activity (configChanges) e algumas multimídias deixam a Home com o layout antigo
    // (cortada, com faixa vazia). Ao mudar o tamanho de verdade, a Activity é recriada para medir tudo de novo na janela certa.
    private var larguraDp = 0
    private var alturaDp = 0
    // Diagnóstico da tela dividida: geometria da janela a cada mudança (vai para civic_relatorios, tipo abertura_launcher).
    private var ultimaGeometria = ""
    private fun registrarJanela(motivo: String) {
        window.decorView.post {
            runCatching {
                val c = resources.configuration
                val d = resources.displayMetrics.density
                val real = android.util.DisplayMetrics()
                @Suppress("DEPRECATION") windowManager.defaultDisplay.getRealMetrics(real)
                val pos = IntArray(2).also { window.decorView.getLocationOnScreen(it) }
                val ins = androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                val janela = if (Build.VERSION.SDK_INT >= 30) windowManager.currentWindowMetrics.bounds.flattenToString() else "?"
                val g = "janela[$motivo] cfg=${c.screenWidthDp}x${c.screenHeightDp}dp dens=$d real=${real.widthPixels}x${real.heightPixels}px " +
                    "decor=${window.decorView.width}x${window.decorView.height}@${pos[0]},${pos[1]} bounds=$janela " +
                    "multi=$isInMultiWindowMode insets=${ins?.top},${ins?.bottom},${ins?.left},${ins?.right} ${this::class.java.simpleName}"
                if (g.substringAfter("] ") != ultimaGeometria) { ultimaGeometria = g.substringAfter("] "); Abertura.registrar(this, g) }
            }
        }
    }

    private fun conferirTamanho(c: android.content.res.Configuration) {
        registrarJanela("config")
        if (larguraDp == 0) { larguraDp = c.screenWidthDp; alturaDp = c.screenHeightDp; return }
        if (kotlin.math.abs(c.screenWidthDp - larguraDp) < 40 && kotlin.math.abs(c.screenHeightDp - alturaDp) < 40) return
        larguraDp = c.screenWidthDp; alturaDp = c.screenHeightDp
        principal.removeCallbacks(recriar)
        principal.postDelayed(recriar, 400)
    }
    private val recriar = Runnable { if (!isFinishing && !isDestroyed) recreate() }
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        conferirTamanho(newConfig)
    }
    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        conferirTamanho(newConfig)
    }

    private fun horaAtual() = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    private fun alternarTema() {
        modoTema = modoTema.proximo()
        ModoTema.salvar(this, modoTema)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) registrarJanela("foco")
    }

    // Reinicia ao voltar das Configurações (onde o acesso às notificações é concedido).
    override fun onStart() {
        super.onStart()
        visivel = true
        // O painel de direção só aparece sobre o Waze; ao voltar para o launcher ele sai.
        stopService(Intent(this, PainelService::class.java))
        obd.iniciar()
        monitor.iniciar()
        sensores.iniciar()
        pendentesRede = false
        aposObd.tentativas = 0
        principal.postDelayed(aposObd, 500)
    }

    override fun onStop() {
        visivel = false
        principal.removeCallbacks(aposObd)
        monitor.parar()
        sensores.parar()
        super.onStop()
    }

    companion object {
        /** O launcher está na frente (para não reabrir por cima de si mesmo). */
        @Volatile var visivel = false
    }
}
