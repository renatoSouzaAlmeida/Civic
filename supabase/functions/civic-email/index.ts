// Civic Renatin — resumo semanal por e-mail (Resend). Chamada pelo pg_cron aos domingos (cabeçalho x-civic-cron).
//   { acao: "semanal", dias?: 7, testar?: true }  -> monta e envia o resumo (testar = só para o EMAIL_DESTINO, ignora se não houve viagem)
// Segredos da função: RESEND_API_KEY (chave do Resend), EMAIL_DESTINO (e-mail que recebe) e, opcional, EMAIL_REMETENTE
// (padrão: "Civic Renatin <onboarding@resend.dev>", o remetente de teste do Resend, que só entrega no e-mail dono da conta).
// Os alertas críticos por e-mail (SOS, colisão, alerta crítico do motor) saem pela civic-notificar.

const URL_BASE = Deno.env.get("SUPABASE_URL")!;
const CHAVE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const RESEND = Deno.env.get("RESEND_API_KEY") ?? "";
const DESTINO = Deno.env.get("EMAIL_DESTINO") ?? "";
const REMETENTE = Deno.env.get("EMAIL_REMETENTE") ?? "Civic Renatin <onboarding@resend.dev>";
const db = { apikey: CHAVE, Authorization: `Bearer ${CHAVE}`, "Content-Type": "application/json" };

// deno-lint-ignore no-explicit-any
type Linha = Record<string, any>;
async function consulta(caminho: string): Promise<Linha[]> {
  const r = await fetch(`${URL_BASE}/rest/v1/${caminho}`, { headers: db });
  const j = await r.json().catch(() => null);
  return Array.isArray(j) ? j : [];
}
async function cronOk(h: string): Promise<boolean> {
  const j = await consulta("civic_config?chave=eq.cron_secret&select=valor");
  return j[0]?.valor === h;
}

const esc = (t: unknown) => String(t ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]!));
const num = (v: unknown, c = 1) => (v === null || v === undefined || v === "" || Number.isNaN(Number(v)) ? "—" : Number(v).toLocaleString("pt-BR", { minimumFractionDigits: c, maximumFractionDigits: c }));
const dinheiro = (v: number) => "R$ " + num(v, 2);
const hm = (s: number) => s < 3600 ? `${Math.round(s / 60)} min` : `${Math.floor(s / 3600)} h ${String(Math.round((s % 3600) / 60)).padStart(2, "0")} min`;
const dia = (iso: string) => new Date(iso).toLocaleString("pt-BR", { timeZone: "America/Sao_Paulo", weekday: "short", day: "2-digit", month: "2-digit" });
const hora = (iso: string) => new Date(iso).toLocaleString("pt-BR", { timeZone: "America/Sao_Paulo", hour: "2-digit", minute: "2-digit" });
const curto = (e: unknown) => { const t = String(e ?? "").split(",").slice(0, 2).join(",").trim(); return t.length > 38 ? t.slice(0, 36) + "…" : t || "—"; };

const ROTULOS: Record<string, string> = {
  engine_alert: "Alertas do motor", battery_alert: "Bateria", geofence_enter: "Entrou em área", geofence_exit: "Saiu de área", sos_triggered: "SOS",
  collision_suspected: "Possível colisão", maintenance_due: "Manutenção", dtc_cleared: "Códigos apagados", thermostat_alert: "Termostato",
  idle_irregular: "Marcha lenta irregular", engine_temp_trend: "Temperatura em alta", unusual_use: "Uso incomum", unknown_place: "Local desconhecido",
  alerta_motor: "Alertas do motor", bateria: "Bateria", geofence: "Geofence", sos: "SOS", colisao: "Possível colisão", manutencao: "Manutenção",
  uso_incomum: "Uso incomum", termostato: "Termostato", marcha_lenta: "Marcha lenta irregular", temperatura: "Temperatura em alta", codigos_apagados: "Códigos apagados",
};
const IGNORAR = new Set(["teste", "simulacao", "viagem", "estacionamento", "freeze", "sos_teste", "test", "simulation", "trip_summary", "parking_started", "freeze_frame_saved", "sos_test", "phone_notifications", "notificacoes_ativas"]);

async function nomeVeiculo(tk: string): Promise<string> {
  const c = (await consulta(`civic_configuracao?dispositivo=eq.${encodeURIComponent(tk)}&select=valores,valores_app`))[0];
  const nome = String(c?.valores?.nome_carro ?? c?.valores_app?.nome_carro ?? "").trim();
  if (nome) return nome;
  const d = (await consulta(`civic_dispositivos?token=eq.${encodeURIComponent(tk)}&select=nome`))[0];
  return String(d?.nome ?? "").trim() || "Veículo";
}

// ---------- componentes do template (HTML de e-mail: tabelas e estilos inline) ----------
const COR = { fundo: "#0b1220", cartao: "#ffffff", texto: "#0f172a", suave: "#64748b", borda: "#e2e8f0", destaque: "#2563eb", ok: "#16a34a", aviso: "#d97706", ruim: "#dc2626", faixa: "#f1f5f9" };

function kpi(rotulo: string, valor: string, sub = "", cor = COR.texto) {
  return `<td style="width:33.33%;padding:6px"><div style="background:${COR.faixa};border-radius:12px;padding:14px 12px;text-align:center">
    <div style="font-size:11px;letter-spacing:.06em;text-transform:uppercase;color:${COR.suave}">${esc(rotulo)}</div>
    <div style="font-size:24px;font-weight:700;color:${cor};margin-top:4px">${valor}</div>
    <div style="font-size:12px;color:${COR.suave};margin-top:2px">${sub || "&nbsp;"}</div></div></td>`;
}
const kpis = (itens: string[]) => {
  const linhas: string[] = [];
  for (let i = 0; i < itens.length; i += 3) linhas.push(`<tr>${itens.slice(i, i + 3).join("")}</tr>`);
  return `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="border-collapse:collapse">${linhas.join("")}</table>`;
};
const titulo = (t: string) => `<h2 style="margin:26px 0 10px;font-size:15px;color:${COR.texto};border-left:4px solid ${COR.destaque};padding-left:10px">${esc(t)}</h2>`;
const corNota = (n: number | null) => (n === null ? COR.suave : n >= 80 ? COR.ok : n >= 60 ? COR.aviso : COR.ruim);
function variacao(atual: number, anterior: number, inverso = false): string {
  if (!anterior) return "";
  const p = ((atual - anterior) / anterior) * 100;
  const bom = inverso ? p <= 0 : p >= 0;
  return `<span style="color:${Math.abs(p) < 1 ? COR.suave : bom ? COR.ok : COR.aviso}">${p >= 0 ? "▲" : "▼"} ${num(Math.abs(p), 0)}% vs. semana anterior</span>`;
}

async function secaoVeiculo(tk: string, desdeMs: number, dias: number): Promise<{ html: string; viagens: number }> {
  const desde = new Date(desdeMs).toISOString();
  const antes = new Date(desdeMs - dias * 86400000).toISOString();
  const nome = await nomeVeiculo(tk);
  const base = `dispositivo=eq.${tk}&simulado=eq.false&removida=not.is.true`;
  const viagens = await consulta(`civic_viagens?${base}&inicio=gte.${desde}&order=inicio.asc&select=inicio,fim,distancia_km,duracao_s,em_movimento_s,vel_media,vel_max,rpm_max,frenagens,aceleracoes,excessos,nota,consumo_km_l,endereco_ini,endereco_fim,marcha_lenta_s`);
  const anteriores = await consulta(`civic_viagens?${base}&inicio=gte.${antes}&inicio=lt.${desde}&select=distancia_km,duracao_s`);
  const abast = await consulta(`civic_abastecimentos_analise?dispositivo=eq.${tk}&data=gte.${desde}&order=data.asc&select=*`);
  const abastAntes = await consulta(`civic_abastecimentos_analise?dispositivo=eq.${tk}&data=gte.${antes}&data=lt.${desde}&select=total_pago`);
  const eventos = await consulta(`civic_eventos?dispositivo=eq.${tk}&criado_em=gte.${desde}&select=tipo,tipo_padrao,confianca`);
  const manut = await consulta(`civic_manutencao?dispositivo=eq.${tk}&situacao=in.(Vencido,Proximo)&select=nome,situacao`);
  const estados = await consulta(`civic_estados?dispositivo=eq.${tk}&registrado_em=gte.${desde}&select=tensao,temp_motor,nivel_combustivel,bateria_avaliacao`);
  const vagas = await consulta(`civic_estacionamentos?dispositivo=eq.${tk}&data=gte.${desde}&select=endereco`);

  const soma = (l: Linha[], k: string) => l.reduce((s, x) => s + Number(x[k] ?? 0), 0);
  const km = soma(viagens, "distancia_km"), seg = soma(viagens, "duracao_s"), kmAnt = soma(anteriores, "distancia_km");
  const notas = viagens.map((v) => Number(v.nota)).filter((n) => n > 0);
  const notaMedia = notas.length ? notas.reduce((s, x) => s + x, 0) / notas.length : null;
  const velMax = Math.max(0, ...viagens.map((v) => Number(v.vel_max ?? 0)));
  const rodando = soma(viagens, "em_movimento_s");
  const velMedia = rodando > 0 ? km / (rodando / 3600) : null;
  const consViagens = viagens.filter((v) => Number(v.consumo_km_l) > 0 && Number(v.distancia_km) > 0);
  const consMedido = consViagens.length ? consViagens.reduce((s, v) => s + Number(v.consumo_km_l) * Number(v.distancia_km), 0) / consViagens.reduce((s, v) => s + Number(v.distancia_km), 0) : null;
  const frenagens = soma(viagens, "frenagens"), aceleracoes = soma(viagens, "aceleracoes"), excessos = soma(viagens, "excessos");
  const marchaLenta = soma(viagens, "marcha_lenta_s");

  // Combustível
  const litros = soma(abast, "litros"), gasto = soma(abast, "total_pago"), gastoAnt = soma(abastAntes, "total_pago");
  const comPreco = abast.filter((a) => Number(a.preco_litro) > 0);
  const precoMedio = comPreco.length ? comPreco.reduce((s, a) => s + Number(a.preco_litro), 0) / comPreco.length : null;
  const consReal = abast.map((a) => Number(a.consumo_km_l)).filter((c) => c > 0);
  const consRealMedio = consReal.length ? consReal.reduce((s, x) => s + x, 0) / consReal.length : null;
  const custoKm = abast.map((a) => Number(a.custo_por_km)).filter((c) => c > 0).slice(-1)[0] ?? (km > 0 && gasto > 0 ? gasto / km : null); // custo por km tanque a tanque; sem ele, gasto da semana ÷ km
  const nivel = estados.map((e) => Number(e.nivel_combustivel)).filter((n) => n >= 0 && !Number.isNaN(n));
  const nivelAtual = nivel.length ? nivel[nivel.length - 1] : null;

  // Saúde
  const tensoes = estados.map((e) => Number(e.tensao)).filter((t) => t > 0);
  const temps = estados.map((e) => Number(e.temp_motor)).filter((t) => t > 0);
  const tensMin = tensoes.length ? Math.min(...tensoes) : null;
  const tensMedia = tensoes.length ? tensoes.reduce((s, x) => s + x, 0) / tensoes.length : null;
  const tempMax = temps.length ? Math.max(...temps) : null;

  // Alertas
  const conta: Record<string, number> = {};
  for (const e of eventos) {
    const t = String(e.tipo_padrao || e.tipo);
    if (IGNORAR.has(t) || IGNORAR.has(String(e.tipo)) || e.confianca === "baixa") continue;
    const r = ROTULOS[t] ?? t; conta[r] = (conta[r] ?? 0) + 1;
  }
  const totalAlertas = Object.values(conta).reduce((s, x) => s + x, 0);

  // Lugares
  const freq: Record<string, number> = {};
  for (const v of vagas) if (v.endereco) freq[curto(v.endereco)] = (freq[curto(v.endereco)] ?? 0) + 1;
  const topo = Object.entries(freq).sort((a, b) => b[1] - a[1]).slice(0, 3);

  // Tabela de viagens (as 15 mais longas, em ordem de data)
  const mostrar = [...viagens].sort((a, b) => Number(b.distancia_km) - Number(a.distancia_km)).slice(0, 15).sort((a, b) => a.inicio.localeCompare(b.inicio));
  const th = (t: string, al = "right") => `<th style="text-align:${al};padding:8px 6px;font-size:11px;color:${COR.suave};text-transform:uppercase;border-bottom:2px solid ${COR.borda}">${t}</th>`;
  const td = (t: string, al = "right", extra = "") => `<td style="text-align:${al};padding:8px 6px;font-size:13px;border-bottom:1px solid ${COR.borda};${extra}">${t}</td>`;
  const tabela = mostrar.length ? `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="border-collapse:collapse"><tr>${th("Quando", "left")}${th("Trajeto", "left")}${th("km")}${th("Tempo")}${th("Máx.")}${th("km/l")}${th("Nota")}</tr>` +
    mostrar.map((v) => {
      const n = Number(v.nota) > 0 ? Number(v.nota) : null;
      return `<tr>${td(`${esc(dia(v.inicio))}<br><span style="color:${COR.suave};font-size:11px">${hora(v.inicio)}</span>`, "left")}${td(`${esc(curto(v.endereco_ini))}<br><span style="color:${COR.suave};font-size:11px">→ ${esc(curto(v.endereco_fim))}</span>`, "left")}${td(num(v.distancia_km))}${td(hm(Number(v.duracao_s)))}${td(v.vel_max ? String(v.vel_max) : "—")}${td(num(v.consumo_km_l))}${td(n ? String(n) : "—", "right", `font-weight:700;color:${corNota(n)}`)}</tr>`;
    }).join("") + `</table>` + (viagens.length > mostrar.length ? `<div style="font-size:12px;color:${COR.suave};margin-top:6px">Mostrando as ${mostrar.length} viagens mais longas de ${viagens.length}.</div>` : "")
    : `<div style="color:${COR.suave};font-size:13px">Nenhuma viagem registrada na semana.</div>`;

  const linhaInfo = (rot: string, val: string) => `<tr><td style="padding:6px 0;font-size:13px;color:${COR.suave}">${rot}</td><td style="padding:6px 0;font-size:13px;text-align:right;font-weight:600">${val}</td></tr>`;
  const html = `
  <div style="background:${COR.cartao};border-radius:16px;padding:22px;margin:0 0 18px;border:1px solid ${COR.borda}">
    <div style="font-size:20px;font-weight:700">🚗 ${esc(nome)}</div>
    ${kpis([
      kpi("Distância", `${num(km, 0)} km`, variacao(km, kmAnt)),
      kpi("Viagens", String(viagens.length), `${hm(seg)} ao volante`),
      kpi("Nota de condução", notaMedia === null ? "—" : num(notaMedia, 0), notaMedia === null ? "sem OBD" : "média 0–100", corNota(notaMedia)),
      kpi("Consumo", `${num(consMedido ?? consRealMedio)} km/l`, consMedido ? "medido pelo OBD" : consRealMedio ? "tanque a tanque" : "sem dados"),
      kpi("Gasto", dinheiro(gasto), variacao(gasto, gastoAnt, true)),
      kpi("Custo por km", custoKm ? dinheiro(custoKm) : "—", `${abast.length} abastecimento(s)`),
    ])}
    ${titulo("Viagens da semana")}${tabela}
    ${titulo("Condução")}
    <table role="presentation" width="100%" cellpadding="0" cellspacing="0">
      ${linhaInfo("Velocidade média em movimento", velMedia ? `${num(velMedia, 0)} km/h` : "—")}
      ${linhaInfo("Velocidade máxima", velMax ? `${velMax} km/h` : "—")}
      ${linhaInfo("Frenagens bruscas", String(frenagens))}
      ${linhaInfo("Acelerações bruscas", String(aceleracoes))}
      ${linhaInfo("Excessos de velocidade", String(excessos))}
      ${linhaInfo("Tempo em marcha lenta", marchaLenta ? hm(marchaLenta) : "—")}
    </table>
    ${titulo("Combustível")}
    <table role="presentation" width="100%" cellpadding="0" cellspacing="0">
      ${linhaInfo("Abastecimentos", abast.length ? `${abast.length} · ${num(litros)} L` : "nenhum na semana")}
      ${linhaInfo("Preço médio do litro", precoMedio ? dinheiro(precoMedio) : "—")}
      ${linhaInfo("Consumo tanque a tanque", consRealMedio ? `${num(consRealMedio)} km/l` : "—")}
      ${linhaInfo("Consumo medido pelo OBD", consMedido ? `${num(consMedido)} km/l` : "—")}
      ${linhaInfo("Nível do tanque agora", nivelAtual !== null ? `${num(nivelAtual, 0)}%` : "—")}
    </table>
    ${titulo("Saúde do carro")}
    <table role="presentation" width="100%" cellpadding="0" cellspacing="0">
      ${linhaInfo("Bateria (média / mínima)", tensMedia ? `${num(tensMedia)} V / ${num(tensMin)} V` : "—")}
      ${linhaInfo("Temperatura máxima do motor", tempMax ? `${num(tempMax, 0)} °C` : "—")}
      ${linhaInfo("Alertas", totalAlertas ? `${totalAlertas} (${Object.entries(conta).map(([k, v]) => `${esc(k)} ${v}`).join(", ")})` : "nenhum")}
      ${linhaInfo("Manutenção", manut.length ? manut.map((m) => (m.situacao === "Vencido" ? "🔴 " : "🟡 ") + esc(m.nome)).join(", ") : "tudo em dia")}
    </table>
    ${topo.length ? `${titulo("Lugares mais frequentes")}<div style="font-size:13px">${topo.map(([e, n]) => `${esc(e)} <span style="color:${COR.suave}">(${n}x)</span>`).join("<br>")}</div>` : ""}
  </div>`;
  return { html, viagens: viagens.length };
}

function moldura(periodo: string, corpo: string): string {
  return `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="color-scheme" content="light"></head>
  <body style="margin:0;background:#e9eef5;font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;color:${COR.texto}">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0"><tr><td align="center" style="padding:20px 10px">
    <table role="presentation" width="640" cellpadding="0" cellspacing="0" style="max-width:640px;width:100%">
      <tr><td style="background:${COR.fundo};border-radius:16px;padding:24px 26px;color:#fff">
        <div style="font-size:12px;letter-spacing:.12em;text-transform:uppercase;color:#93c5fd">Civic Renatin</div>
        <div style="font-size:24px;font-weight:700;margin-top:4px">Resumo da semana</div>
        <div style="font-size:13px;color:#cbd5e1;margin-top:4px">${esc(periodo)}</div>
      </td></tr><tr><td style="height:16px"></td></tr>
      <tr><td>${corpo}</td></tr>
      <tr><td style="text-align:center;font-size:11px;color:${COR.suave};padding:8px 0 16px">Gerado automaticamente pelo launcher · dados de viagens reais (simulações e testes ficam de fora).</td></tr>
    </table></td></tr></table></body></html>`;
}

async function enviarEmail(assunto: string, html: string): Promise<{ ok: boolean; erro?: string }> {
  if (!RESEND || !DESTINO) return { ok: false, erro: "RESEND_API_KEY ou EMAIL_DESTINO não configurados" };
  const r = await fetch("https://api.resend.com/emails", {
    method: "POST", headers: { Authorization: `Bearer ${RESEND}`, "Content-Type": "application/json" },
    body: JSON.stringify({ from: REMETENTE, to: [DESTINO], subject: assunto, html }),
  });
  if (r.ok) return { ok: true };
  return { ok: false, erro: `Resend HTTP ${r.status} ${(await r.text().catch(() => "")).slice(0, 200)}` };
}

async function resumoSemanal(dias: number, testar: boolean) {
  const fim = Date.now(), desde = fim - dias * 86400000;
  const fmt = (ms: number) => new Date(ms).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo", day: "2-digit", month: "2-digit" });
  const aparelhos = await consulta("civic_dispositivos?select=token");
  const secoes: string[] = []; let total = 0;
  for (const a of aparelhos) {
    const s = await secaoVeiculo(a.token, desde, dias);
    if (s.viagens > 0) { secoes.push(s.html); total += s.viagens; }
  }
  if (!secoes.length && !testar) return { enviado: false, motivo: "sem viagens na semana" };
  const corpo = secoes.join("") || `<div style="background:#fff;border-radius:16px;padding:22px;font-size:14px">Nenhuma viagem real registrada neste período.</div>`;
  const r = await enviarEmail(`🚗 Resumo da semana · ${fmt(desde)} a ${fmt(fim)} · ${total} viagem(ns)`, moldura(`${fmt(desde)} a ${fmt(fim)}`, corpo));
  return { enviado: r.ok, erro: r.erro, viagens: total };
}

Deno.serve(async (req) => {
  const cron = req.headers.get("x-civic-cron");
  if (!cron || req.method !== "POST" || !(await cronOk(cron))) return new Response("proibido", { status: 403 });
  // deno-lint-ignore no-explicit-any
  const corpo: any = await req.json().catch(() => ({}));
  if (corpo.acao !== "semanal") return new Response(JSON.stringify({ erro: "ação desconhecida" }), { status: 400 });
  const r = await resumoSemanal(Math.min(31, Math.max(1, Number(corpo.dias) || 7)), corpo.testar === true);
  console.log("resumo semanal:", JSON.stringify(r));
  return new Response(JSON.stringify(r), { headers: { "Content-Type": "application/json" } });
});
