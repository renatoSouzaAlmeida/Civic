package br.com.civic.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

private const val SPOTIFY = "com.spotify.music"

fun Context.abrir(pacote: String) {
    val intent = packageManager.getLaunchIntentForPackage(pacote)
    GuardaInicio.permitir(pacote)
    if (intent != null) startActivity(intent)
    else Toast.makeText(this, "App não instalado: $pacote", Toast.LENGTH_SHORT).show()
}

fun Context.abrirSpotify() = abrir(SPOTIFY)

/** Abre o app de navegação escolhido em Config. (Waze ou Google Maps). */
fun Context.abrirNavegacao() = abrir(Configuracoes.obter(this).mapa.pacote)

/** Liga o painel de direção (sobre o mapa). Na 1ª vez pede a permissão "Sobrepor a outros apps". */
private fun Context.iniciarPainel(): Boolean {
    if (!Settings.canDrawOverlays(this)) {
        Toast.makeText(this, "Permita \"Sobrepor a outros apps\" para o painel de direção e toque de novo", Toast.LENGTH_LONG).show()
        runCatching {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        return false
    }
    startService(Intent(this, PainelService::class.java))
    return true
}

private fun Context.emTelaDividida() = Configuracoes.obter(this).modoDirecao == ModoDirecao.Dividido

/** Se o dono escolheu um destino nas últimas 3 h (Casa, Trabalho, lugar ou busca), devolve a intenção que manda o mapa navegar até ele. */
private fun Context.intentDestinoEscolhido(): Intent? {
    val p = getSharedPreferences("destinos", Context.MODE_PRIVATE)
    val nome = p.getString("escolhido", null) ?: return null
    if (System.currentTimeMillis() - p.getLong("escolhido_em", 0L) > 3 * 3_600_000L) return null
    val lat = p.getString("escolhido_lat", null)?.toDoubleOrNull(); val lon = p.getString("escolhido_lon", null)?.toDoubleOrNull()
    Destino.carregar(this)
    val config = Configuracoes.obter(this)
    val mapa = config.mapa
    val lugar = Destino.lugares.firstOrNull { it.nome.equals(nome, true) }
    val endereco = when {
        nome.equals("Casa", true) -> config.enderecoCasa
        nome.equals("Trabalho", true) -> config.enderecoTrabalho
        else -> lugar?.endereco.orEmpty()
    }
    val la = lat ?: lugar?.lat; val lo = lon ?: lugar?.lon
    val uri = when {
        la != null && lo != null -> if (mapa == MapaPreferido.Waze) "waze://?ll=$la,$lo&navigate=yes" else "google.navigation:q=$la,$lo"
        endereco.isNotBlank() -> if (mapa == MapaPreferido.Waze) "waze://?q=${Uri.encode(endereco)}&navigate=yes" else "google.navigation:q=${Uri.encode(endereco)}"
        mapa == MapaPreferido.Waze && (nome.equals("Casa", true) || nome.equals("Trabalho", true)) -> "waze://?favorite=${if (nome.equals("Casa", true)) "Home" else "Work"}&navigate=yes"
        else -> return null
    }
    return Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(mapa.pacote)
}

fun Context.abrirNavegacaoComPainel() {
    val destino = intentDestinoEscolhido()
    if (emTelaDividida()) Direcao.iniciar(this, destino)
    else if (iniciarPainel()) { if (destino != null) runCatching { startActivity(destino.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { abrirNavegacao() } else abrirNavegacao() }
}

/**
 * Navega para Casa ("Home") ou Trabalho ("Work"). Com endereço cadastrado em Config., usa o endereço
 * (funciona nos dois mapas); sem endereço, o Waze usa os favoritos dele. O Google Maps precisa do endereço.
 */
/** Navega até um endereço ou nome de local digitado (rotina diária), no mapa escolhido em Config. */
fun Context.navegarPara(destino: String) {
    if (!emTelaDividida() && !iniciarPainel()) return
    val mapa = Configuracoes.obter(this).mapa
    // Local salvo pelo GPS ("Escola (-15.800000,-47.900000)"): navega pelas coordenadas, que os dois mapas entendem.
    val coord = Regex("(-?\\d+\\.\\d+),\\s*(-?\\d+\\.\\d+)").find(destino)?.let { "${it.groupValues[1]},${it.groupValues[2]}" }
    val intent = when (mapa) {
        MapaPreferido.Waze ->
            if (coord != null) Intent(Intent.ACTION_VIEW, Uri.parse("waze://?ll=$coord&navigate=yes"))
            else Intent(Intent.ACTION_VIEW, Uri.parse("waze://?q=${Uri.encode(destino)}&navigate=yes"))
        else -> Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(coord ?: destino)}"))
    }
    if (emTelaDividida()) Direcao.iniciar(this, intent.setPackage(mapa.pacote))
    else runCatching { startActivity(intent.setPackage(mapa.pacote)) }.onFailure { abrirNavegacao() }
}

fun Context.navegarFavorito(destino: String) {
    Destino.escolher(this, if (destino == "Home") "Casa" else "Trabalho")
    if (!emTelaDividida() && !iniciarPainel()) return
    val config = Configuracoes.obter(this)
    val mapa = config.mapa
    val endereco = if (destino == "Home") config.enderecoCasa else config.enderecoTrabalho
    val intent = when {
        mapa == MapaPreferido.Waze && endereco.isNotBlank() ->
            Intent(Intent.ACTION_VIEW, Uri.parse("waze://?q=${Uri.encode(endereco)}&navigate=yes"))
        mapa == MapaPreferido.Waze ->
            Intent(Intent.ACTION_VIEW, Uri.parse("waze://?favorite=$destino&navigate=yes"))
        endereco.isNotBlank() ->
            Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(endereco)}"))
        else -> null
    }
    if (intent == null) {
        Toast.makeText(this, "Cadastre o endereço em Config. para usar Casa e Trabalho no Google Maps", Toast.LENGTH_LONG).show()
        abrirNavegacao()
        return
    }
    if (emTelaDividida()) Direcao.iniciar(this, intent.setPackage(mapa.pacote))
    else runCatching { startActivity(intent.setPackage(mapa.pacote)) }.onFailure { abrirNavegacao() }
}

/** Navega até um lugar cadastrado nos atalhos e registra o destino da viagem. */
fun Context.navegarLugar(lugar: Lugar) {
    if (!emTelaDividida() && !iniciarPainel()) return
    Destino.escolher(this, lugar.nome)
    val mapa = Configuracoes.obter(this).mapa
    val intent = if (mapa == MapaPreferido.Waze) Intent(Intent.ACTION_VIEW, Uri.parse("waze://?q=${Uri.encode(lugar.endereco)}&navigate=yes"))
    else Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(lugar.endereco)}"))
    if (emTelaDividida()) Direcao.iniciar(this, intent.setPackage(mapa.pacote))
    else runCatching { startActivity(intent.setPackage(mapa.pacote)) }.onFailure { abrirNavegacao() }
}
