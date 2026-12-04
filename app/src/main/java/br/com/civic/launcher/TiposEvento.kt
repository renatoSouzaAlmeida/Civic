package br.com.civic.launcher

import java.util.UUID

/**
 * Camada de eventos: todo evento do launcher (aviso, ignição, linha do tempo da viagem, caixa-preta) tem
 *  - **identificador estável** (`event_id`, UUID): reenviar o mesmo evento nunca duplica;
 *  - **tipo padronizado** (`tipo_padrao`, ex.: `geofence_enter`, `overspeed_started`, `sos_triggered`), independente do rótulo antigo (`tipo`);
 *  - **fonte** (`obd`, `gps`, `sensor`, `usuario`, `app`) e **confiança** (`alta`, `media`, `baixa`): alta = medição direta ou ação do motorista;
 *    média = regra sobre uma medição ou sinal indireto; baixa = estimativa, simulação ou teste;
 *  - **estado de sincronização** (`sync_status`: pending = na fila do aparelho, synced = na nuvem, failed = descartado depois de 48 h sem internet).
 */
object TiposEvento {
    data class Info(val padrao: String, val fonte: String, val confianca: String)

    private val avisos = mapOf(
        "alerta_motor" to Info("engine_alert", "obd", "alta"),
        "bateria" to Info("battery_alert", "obd", "media"),
        "catalisador" to Info("catalyst_test", "obd", "media"),
        "codigos_apagados" to Info("dtc_cleared", "obd", "alta"),
        "freeze" to Info("freeze_frame_saved", "obd", "alta"),
        "estacionamento" to Info("parking_started", "gps", "alta"),
        "geofence" to Info("geofence_transition", "gps", "alta"),
        "manutencao" to Info("maintenance_due", "app", "alta"),
        "marcha_lenta" to Info("idle_irregular", "obd", "media"),
        "temperatura" to Info("engine_temp_trend", "obd", "media"),
        "termostato" to Info("thermostat_alert", "obd", "media"),
        "viagem" to Info("trip_summary", "app", "alta"),
        "sos" to Info("sos_triggered", "usuario", "alta"),
        "sos_teste" to Info("sos_test", "usuario", "baixa"),
        "colisao" to Info("collision_suspected", "sensor", "media"),
        "uso_incomum" to Info("unusual_use", "app", "media"),
        "local_desconhecido" to Info("unknown_place", "gps", "media"),
        "simulacao" to Info("simulation", "app", "baixa"),
        "teste" to Info("test", "app", "baixa"),
        "notificacoes_ativas" to Info("phone_notifications", "app", "baixa"),
        "obd_desconectado" to Info("obd_disconnected", "obd", "media"),
        "excesso_velocidade" to Info("overspeed_started", "gps", "media"),
    )

    private val linhaDoTempo = mapOf(
        "partida" to Info("trip_started", "app", "alta"),
        "frenagem" to Info("harsh_braking", "obd", "media"),
        "aceleracao" to Info("harsh_acceleration", "obd", "media"),
        "excesso" to Info("overspeed_started", "gps", "media"),
        "rpm" to Info("high_rpm", "obd", "alta"),
        "colisao" to Info("collision_suspected", "sensor", "media"),
        "sos" to Info("sos_triggered", "usuario", "alta"),
        "alerta" to Info("engine_alert", "obd", "alta"),
        "estacionou" to Info("parking_started", "gps", "alta"),
    )

    private val ignicao = mapOf(
        "motor_ligou" to Info("engine_on", "obd", "alta"),
        "motor_desligou" to Info("engine_off", "obd", "alta"),
        "multimidia_ligou" to Info("headunit_on", "app", "alta"),
        "multimidia_desligou" to Info("headunit_off", "app", "alta"),
    )

    private val caixaPreta = mapOf(
        "frenagem_brusca" to Info("blackbox_saved", "obd", "media"),
        "possivel_colisao" to Info("blackbox_saved", "sensor", "media"),
        "sos" to Info("blackbox_saved", "usuario", "alta"),
        "teste" to Info("blackbox_saved", "app", "baixa"),
    )

    private val desconhecido = Info("", "app", "media")

    /** Tipo de um aviso do Telegram/sininho (o rótulo antigo, ex.: "alerta_motor"). */
    fun aviso(tipo: String): Info = avisos[tipo]?.let { it } ?: desconhecido.copy(padrao = tipo)
    fun linhaDoTempo(tipo: String): Info = linhaDoTempo[tipo] ?: desconhecido.copy(padrao = tipo)
    fun ignicao(tipo: String): Info = ignicao[tipo] ?: desconhecido.copy(padrao = tipo)
    /** Motivo da caixa-preta (pode juntar vários, separados por vírgula): vale o primeiro. */
    fun caixaPreta(motivo: String): Info {
        val m = motivo.substringBefore(',')
        return if (m.startsWith("alerta_critico")) Info("blackbox_saved", "obd", "alta") else caixaPreta[m] ?: desconhecido.copy(padrao = "blackbox_saved")
    }

    /** UUID estável a partir de partes (ex.: aparelho, tipo, hora): o mesmo evento sempre dá o mesmo identificador, mesmo reenviado. */
    fun idEstavel(vararg partes: Any?): String = UUID.nameUUIDFromBytes(partes.joinToString("|").toByteArray()).toString()
}
