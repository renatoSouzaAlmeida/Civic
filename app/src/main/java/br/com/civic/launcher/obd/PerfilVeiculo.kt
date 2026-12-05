package br.com.civic.launcher.obd

import android.content.Context

/**
 * Perfil do veículo: o que é específico do carro fica aqui, e o resto do app (leitor OBD, telas, análise) só pergunta ao perfil.
 * Hoje há o **Honda Civic G9** (sinais da carroceria na rede CAN: setas, luzes, freio, porta, câmbio...) e o **OBD-II genérico**
 * (qualquer carro com adaptador ELM327: só os dados padrão do OBD-II, sem sinais da carroceria). Para um carro novo, basta um novo
 * perfil com as regras CAN dele (ou nenhuma), sem mexer no leitor.
 */
object PerfilVeiculo {
    enum class Perfil(val id: String, val rotulo: String, val descricao: String) {
        CivicG9("civic_g9", "Honda Civic G9 (1.8 flex)", "Dados do OBD-II e sinais da carroceria (setas, luzes, freio, porta, câmbio) pela rede CAN do Civic."),
        Generico("generico", "OBD-II genérico", "Qualquer carro com adaptador ELM327: rotação, velocidade, temperaturas, falhas e combustível. Sem sinais da carroceria."),
    }

    @Volatile private var perfil: Perfil = Perfil.CivicG9
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("perfil_veiculo", Context.MODE_PRIVATE)

    /** Lê a escolha guardada (chamar uma vez ao abrir o app). */
    fun iniciar(ctx: Context) {
        perfil = Perfil.entries.firstOrNull { it.id == prefs(ctx).getString("perfil", null) } ?: Perfil.CivicG9
    }

    val atual: Perfil get() = perfil

    fun selecionar(ctx: Context, p: Perfil) { perfil = p; prefs(ctx).edit().putString("perfil", p.id).apply() }

    /** Regras fixas dos sinais da carroceria deste carro (vazio = o carro não tem regras conhecidas). */
    val regras: Map<SinalCan, RegraCan> get() = if (perfil == Perfil.CivicG9) RegrasCivicG9.regras else emptyMap()
    /** Regras candidatas, a conferir ao vivo. */
    val candidatas: Map<SinalCan, RegraCan> get() = if (perfil == Perfil.CivicG9) RegrasCivicG9.candidatas else emptyMap()
    /** Mensagens CAN lentas (a escuta filtrada espera mais por elas). */
    val lentas: Set<String> get() = if (perfil == Perfil.CivicG9) RegrasCivicG9.lentas else emptySet()
    /** Este perfil lê os sinais da carroceria pela rede CAN? */
    val temSinaisCan: Boolean get() = regras.isNotEmpty()
}

/** Adaptadores ELM327 conhecidos pelo nome do Bluetooth (BLE ou clássico): o app oferece qualquer um deles na busca. */
object AdaptadoresConhecidos {
    val marcas = listOf(
        "veepeak", "obd", "elm", "vlink", "v-link", "vgate", "icar", "konnwei", "kw90", "kw902", "viecar", "carista", "obdlink", "scantool",
        "foseal", "panlong", "bafx", "carly", "torque", "carscanner", "ob2", "obdii", "obd2", "mini", "ecoobd", "fixd", "bluedriver", "lelink", "wifi_obd",
    )
    fun parece(nome: String?): Boolean { val n = nome.orEmpty().lowercase(); return marcas.any { n.contains(it) } }
}
