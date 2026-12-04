// Civic Renatin — resumo semanal por e-mail (Resend), um único e-mail com todos os aparelhos. Chamada pelo pg_cron aos domingos (cabeçalho x-civic-cron).
//   { acao: "semanal", dias?: 7, testar?: true }  -> monta e envia o resumo (testar = só para o EMAIL_DESTINO, ignora se não houve viagem)
// Segredos da função: RESEND_API_KEY (chave do Resend), EMAIL_DESTINO (e-mail que recebe) e, opcional, EMAIL_REMETENTE
// (padrão: "Civic Renatin <onboarding@resend.dev>", o remetente de teste do Resend, que só entrega no e-mail dono da conta).
// APP_URL (opcional): endereço do botão "Abrir resumo completo" (padrão: painel da Casa Tech).

const URL_BASE = Deno.env.get("SUPABASE_URL")!;
const CHAVE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const RESEND = Deno.env.get("RESEND_API_KEY") ?? "";
const DESTINO = Deno.env.get("EMAIL_DESTINO") ?? "";
const REMETENTE = Deno.env.get("EMAIL_REMETENTE") ?? "Civic Renatin <onboarding@resend.dev>";
const APP_URL = Deno.env.get("APP_URL") ?? "https://casa-tech-renatin.vercel.app/veiculo";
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

// Viagens sem endereço gravado: busca "rua, bairro, cidade" pelas coordenadas (mesmas fontes do civic-notificar: Nominatim, Photon e
// BigDataCloud, 3 s cada) e grava de volta na viagem. Falhas vão para o log; sem resposta, o e-mail mostra as coordenadas.
async function buscarJson(url: string) {
  const r = await fetch(url, { headers: { "User-Agent": "CivicRenatin/1.2 (resumo semanal)", "Accept-Language": "pt-BR" }, signal: AbortSignal.timeout(3000) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return await r.json();
}
const junta = (...p: unknown[]) => p.map((x) => String(x ?? "").trim()).filter(Boolean).join(", ");
async function enderecoCurto(lat: unknown, lon: unknown): Promise<string | null> {
  const la = Number(lat), lo = Number(lon);
  if (!Number.isFinite(la) || !Number.isFinite(lo) || (la === 0 && lo === 0)) { console.warn(`endereço: coordenadas inválidas (${lat}, ${lon})`); return null; }
  const fontes: [string, () => Promise<string | null>][] = [
    ["nominatim", async () => { const a = (await buscarJson(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&accept-language=pt-BR&lat=${la}&lon=${lo}`))?.address;
      return a ? junta(a.road ?? a.pedestrian ?? a.neighbourhood, a.suburb ?? a.neighbourhood ?? a.city_district, a.city ?? a.town ?? a.village ?? a.municipality) || null : null; }],
    ["photon", async () => { const p = (await buscarJson(`https://photon.komoot.io/reverse?lat=${la}&lon=${lo}&limit=1`))?.features?.[0]?.properties;
      return p ? junta(p.street ?? p.name, p.district ?? p.locality, p.city) || null : null; }],
    ["bigdatacloud", async () => { const j = await buscarJson(`https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${la}&longitude=${lo}&localityLanguage=pt`);
      return junta(j?.locality, j?.city && j.city !== j.locality ? j.city : "") || null; }],
  ];
  for (const [nome, f] of fontes) {
    try { const e = await f(); if (e) return e.slice(0, 120); console.warn(`endereço: ${nome} sem resultado para ${la},${lo}`); }
    catch (err) { console.warn(`endereço: ${nome} falhou (${err instanceof Error ? err.message : err})`); }
  }
  return null;
}
// Endereços já conhecidos (estacionamentos com endereço gravado): o ponto da viagem usa o mais próximo, até 250 m. Não depende de serviço externo.
const metros = (la1: number, lo1: number, la2: number, lo2: number) => {
  const p = Math.PI / 180, a = Math.sin((la2 - la1) * p / 2) ** 2 + Math.cos(la1 * p) * Math.cos(la2 * p) * Math.sin((lo2 - lo1) * p / 2) ** 2;
  return 12742000 * Math.asin(Math.sqrt(a));
};
let externosOk = true; // se as três fontes externas recusarem a primeira consulta, não insiste nas outras
async function completarEnderecos(viagens: Linha[], tokens: string[]) {
  const conhecidos = (await consulta(`civic_estacionamentos?dispositivo=in.(${tokens.map(encodeURIComponent).join(",")})&endereco=not.is.null&select=lat,lon,endereco&order=data.desc&limit=1000`))
    .map((e) => ({ la: Number(e.lat), lo: Number(e.lon), e: String(e.endereco) })).filter((e) => Number.isFinite(e.la) && Number.isFinite(e.lo));
  const cache = new Map<string, string | null>();
  const limite = Date.now() + 45_000; // não deixa a função passar do tempo
  const busca = async (la: unknown, lo: unknown) => {
    const k = `${Number(la).toFixed(3)},${Number(lo).toFixed(3)}`;
    if (!cache.has(k)) {
      const la2 = Number(la), lo2 = Number(lo);
      let melhor: { d: number; e: string } | null = null;
      for (const c of conhecidos) { const d = metros(la2, lo2, c.la, c.lo); if (d <= 250 && (!melhor || d < melhor.d)) melhor = { d, e: c.e }; }
      let r: string | null = melhor ? melhor.e : null;
      if (!r && externosOk && Date.now() < limite) { r = await enderecoCurto(la, lo); if (!r) externosOk = false; }
      cache.set(k, r);
    }
    return cache.get(k) ?? null;
  };
  let preenchidos = 0, falhas = 0;
  for (const v of viagens) { // um de cada vez: o Nominatim aceita 1 consulta por segundo
    const mudou: Linha = {};
    if (!v.endereco_ini) { const e = await busca(v.lat_ini, v.lon_ini); if (e) mudou.endereco_ini = e; }
    if (!v.endereco_fim) { const e = await busca(v.lat_fim, v.lon_fim); if (e) mudou.endereco_fim = e; }
    Object.assign(v, mudou);
    if (!Object.keys(mudou).length) continue;
    const r = await fetch(`${URL_BASE}/rest/v1/civic_viagens?dispositivo=eq.${encodeURIComponent(v.dispositivo)}&inicio=eq.${encodeURIComponent(v.inicio)}`, { method: "PATCH", headers: db, body: JSON.stringify(mudou) }).catch((e) => { console.warn("endereço: gravação falhou", String(e)); return null; });
    if (r && r.ok) preenchidos++; else { falhas++; if (r) console.warn(`endereço: gravação recusada (HTTP ${r.status}) ${(await r.text().catch(() => "")).slice(0, 150)}`); }
  }
  console.log(`endereços: ${preenchidos} viagens atualizadas, ${falhas} falhas na gravação`);
}

// ---------- template (HTML de e-mail; segue o modelo "Seu carro em movimento") ----------
const CSS = `
    html,body{margin:0!important;padding:0!important;width:100%!important;background:#f3f5f7}
    body{font-family:Arial,Helvetica,sans-serif;color:#14202b;-webkit-font-smoothing:antialiased}
    table{border-collapse:collapse;border-spacing:0}
    a{text-decoration:none}
    .wrap{width:100%;background:#f3f5f7}
    .shell{width:100%;max-width:680px;margin:0 auto}
    .hero{background:#101b20}
    .hero-pad{padding:34px 38px 32px}
    .body-pad{padding:28px 38px 34px;background:#fff}
    .eyebrow{font-size:11px;line-height:16px;text-transform:uppercase;letter-spacing:1.7px;font-weight:700}
    .mini-card{background:#f7f8f8;border:1px solid #e8ebeb;border-radius:16px}
    .tag{display:inline-block;border-radius:99px;font-size:10px;line-height:14px;font-weight:700;letter-spacing:.7px;text-transform:uppercase}
    .bar-bg{height:6px;border-radius:99px;background:#e9edee}
    .bar-fill{height:6px;border-radius:99px;background:#67a7ff}
    .small-label{font-size:11px;line-height:16px;color:#79858a}
    .small-value{font-size:13px;line-height:18px;color:#14202b;font-weight:700}
    @media screen and (max-width:620px){
      .outer{padding:12px!important}
      .hero-pad{padding:25px 22px 24px!important}
      .body-pad{padding:22px 18px 28px!important}
      .mobile-full{display:block!important;width:100%!important;padding-left:0!important;padding-right:0!important;margin-bottom:12px!important}
      .mobile-stack{display:block!important;width:100%!important;margin-bottom:12px!important;padding:0!important}
      .hero-title{font-size:31px!important;line-height:35px!important}
      .metric-num{font-size:32px!important}
    }`;

function pagina(titulo: string, preheader: string, miolo: string): string {
  return `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="x-apple-disable-message-reformatting"><meta name="color-scheme" content="light"><title>${esc(titulo)}</title><style>${CSS}</style></head>
<body><div style="display:none;max-height:0;overflow:hidden;opacity:0;color:transparent">${esc(preheader)}</div>
<table role="presentation" class="wrap" width="100%"><tr><td class="outer" style="padding:30px 16px 44px"><table role="presentation" class="shell" width="100%">${miolo}</table></td></tr></table></body></html>`;
}

const rodape = (txt: string) => `<tr><td style="padding:21px 28px 24px;background:#e9edef;border-radius:0 0 24px 24px;text-align:center"><div style="color:#718084;font-size:11px;line-height:17px">${txt}</div></td></tr>`;
const corNota = (n: number | null) => (n === null ? "#899598" : n >= 80 ? "#2d6fb7" : n >= 60 ? "#b27613" : "#b42318");
const dataExtenso = (ms: number) => new Date(ms).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo", day: "2-digit", month: "short", year: "numeric" }).replace(/\./g, "").toUpperCase();
const dataCurta = (ms: number) => new Date(ms).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo", day: "2-digit", month: "short" }).replace(/\./g, "");
const coord = (la: unknown, lo: unknown) => (Number.isFinite(Number(la)) && Number.isFinite(Number(lo)) && Number(la) !== 0 ? `${Number(la).toFixed(4)}; ${Number(lo).toFixed(4)}` : null);
const hm2 = (s: number) => (s < 3600 ? `${Math.round(s / 60)} min` : `${Math.floor(s / 3600)}h ${String(Math.round((s % 3600) / 60)).padStart(2, "0")}`);

interface Dados {
  nome: string; online: boolean | null; desdeMs: number; fimMs: number;
  viagens: Linha[]; km: number; kmAnt: number; seg: number; notaMedia: number | null; velMax: number; velMedia: number | null;
  consMedido: number | null; consReal: number | null; custoKm: number | null;
  frenagens: number; aceleracoes: number; excessos: number; marchaLenta: number;
  abast: number; litros: number; gasto: number; precoMedio: number | null; nivel: number | null;
  tensMedia: number | null; tensMin: number | null; tempMax: number | null;
  conta: Record<string, number>; totalAlertas: number; criticos: number; manut: Linha[]; topo: [string, number][];
}

async function coletar(tks: string[], desdeMs: number, fimMs: number, dias: number): Promise<Dados> {
  const desde = new Date(desdeMs).toISOString();
  const antes = new Date(desdeMs - dias * 86400000).toISOString();
  const lista = `in.(${tks.map(encodeURIComponent).join(",")})`;
  const base = `dispositivo=${lista}&simulado=eq.false&removida=not.is.true`;
  const [nome, viagens, anteriores, abast, eventos, manut, estados, vagas, st] = await Promise.all([
    nomeVeiculo(tks[0]),
    consulta(`civic_viagens?${base}&inicio=gte.${desde}&order=inicio.asc&select=dispositivo,inicio,fim,lat_ini,lon_ini,lat_fim,lon_fim,distancia_km,duracao_s,em_movimento_s,vel_media,vel_max,rpm_max,frenagens,aceleracoes,excessos,nota,consumo_km_l,endereco_ini,endereco_fim,marcha_lenta_s`),
    consulta(`civic_viagens?${base}&inicio=gte.${antes}&inicio=lt.${desde}&select=distancia_km`),
    consulta(`civic_abastecimentos_analise?dispositivo=${lista}&data=gte.${desde}&order=data.asc&select=*`),
    consulta(`civic_eventos?dispositivo=${lista}&criado_em=gte.${desde}&select=tipo,tipo_padrao,confianca`),
    consulta(`civic_manutencao?dispositivo=${lista}&situacao=in.(Vencido,Proximo)&select=nome,situacao`),
    consulta(`civic_estados?dispositivo=${lista}&registrado_em=gte.${desde}&order=registrado_em.asc&select=tensao,temp_motor,nivel_combustivel`),
    consulta(`civic_estacionamentos?dispositivo=${lista}&data=gte.${desde}&select=endereco`),
    consulta(`civic_status_atual?dispositivo=${lista}&select=online`),
  ]);
  const soma = (l: Linha[], k: string) => l.reduce((s, x) => s + Number(x[k] ?? 0), 0);
  const km = soma(viagens, "distancia_km"), rodando = soma(viagens, "em_movimento_s");
  const notas = viagens.map((v) => Number(v.nota)).filter((n) => n > 0);
  const consV = viagens.filter((v) => Number(v.consumo_km_l) > 0 && Number(v.distancia_km) > 0);
  const consReal = abast.map((a) => Number(a.consumo_km_l)).filter((c) => c > 0);
  const comPreco = abast.filter((a) => Number(a.preco_litro) > 0);
  const gasto = soma(abast, "total_pago");
  const nivel = estados.map((e) => Number(e.nivel_combustivel)).filter((n) => n > 0);
  const tens = estados.map((e) => Number(e.tensao)).filter((t) => t > 0);
  const temps = estados.map((e) => Number(e.temp_motor)).filter((t) => t > 0);
  const conta: Record<string, number> = {}; let criticos = 0;
  for (const e of eventos) {
    const t = String(e.tipo_padrao || e.tipo);
    if (IGNORAR.has(t) || IGNORAR.has(String(e.tipo)) || e.confianca === "baixa" || t === "sos_cancelled") continue;
    if (["sos", "colisao", "sos_triggered", "collision_suspected"].includes(t)) criticos++;
    const r = ROTULOS[t] ?? t; conta[r] = (conta[r] ?? 0) + 1;
  }
  const freq: Record<string, number> = {};
  for (const v of vagas) if (v.endereco) freq[curto(v.endereco)] = (freq[curto(v.endereco)] ?? 0) + 1;
  return {
    nome, online: st.length ? st.some((s) => s.online) : null, desdeMs, fimMs, viagens, km, kmAnt: soma(anteriores, "distancia_km"), seg: soma(viagens, "duracao_s"),
    notaMedia: notas.length ? notas.reduce((s, x) => s + x, 0) / notas.length : null,
    velMax: Math.max(0, ...viagens.map((v) => Number(v.vel_max ?? 0))), velMedia: rodando > 0 ? km / (rodando / 3600) : null,
    consMedido: consV.length ? consV.reduce((s, v) => s + Number(v.consumo_km_l) * Number(v.distancia_km), 0) / consV.reduce((s, v) => s + Number(v.distancia_km), 0) : null,
    consReal: consReal.length ? consReal.reduce((s, x) => s + x, 0) / consReal.length : null,
    custoKm: abast.map((a) => Number(a.custo_por_km)).filter((c) => c > 0).slice(-1)[0] ?? (km > 0 && gasto > 0 ? gasto / km : null),
    frenagens: soma(viagens, "frenagens"), aceleracoes: soma(viagens, "aceleracoes"), excessos: soma(viagens, "excessos"), marchaLenta: soma(viagens, "marcha_lenta_s"),
    abast: abast.length, litros: soma(abast, "litros"), gasto, precoMedio: comPreco.length ? comPreco.reduce((s, a) => s + Number(a.preco_litro), 0) / comPreco.length : null,
    nivel: nivel.length ? nivel[nivel.length - 1] : null,
    tensMedia: tens.length ? tens.reduce((s, x) => s + x, 0) / tens.length : null, tensMin: tens.length ? Math.min(...tens) : null, tempMax: temps.length ? Math.max(...temps) : null,
    conta, totalAlertas: Object.values(conta).reduce((s, x) => s + x, 0), criticos, manut: manut.filter((m, i) => manut.findIndex((o) => o.nome === m.nome) === i),
    topo: Object.entries(freq).sort((a, b) => b[1] - a[1]).slice(0, 3),
  } as Dados;
}

function renderResumo(d: Dados): string {
  const periodo = `${dataCurta(d.desdeMs)} — ${dataExtenso(d.fimMs).toLowerCase()}`;
  const linha = (rot: string, val: string, extra = "") => `<tr><td class="small-label" style="padding-top:8px">${rot}</td><td align="right" class="small-value" style="padding-top:8px;${extra}">${val}</td></tr>`;
  const pct = d.kmAnt > 0 ? ((d.km - d.kmAnt) / d.kmAnt) * 100 : null;
  const frase = pct === null ? "Primeira semana com dados." : pct >= 10 ? "Uma semana mais ativa que a anterior." : pct <= -10 ? "Uma semana mais tranquila que a anterior." : "Uma semana parecida com a anterior.";
  const tagPct = pct === null ? "" : `<span class="tag" style="padding:6px 9px;background:#e8f2ff;color:#2d6fb7">${pct >= 0 ? "+" : "−"}${num(Math.abs(pct), 0)}% distância</span>`;
  const difKm = d.kmAnt > 0 ? `${d.km >= d.kmAnt ? "▲" : "▼"} ${num(Math.abs(d.km - d.kmAnt), 0)} km ${d.km >= d.kmAnt ? "a mais" : "a menos"} que na semana anterior` : "sem semana anterior para comparar";
  const fatia = d.kmAnt > 0 ? Math.round((d.km / Math.max(d.km, d.kmAnt)) * 100) : 100;
  const consNum = d.consMedido ?? d.consReal;
  const bem = d.criticos === 0;
  const MAX = 20;
  const mostrar = [...d.viagens].sort((a, b) => Number(b.distancia_km) - Number(a.distancia_km)).slice(0, MAX).sort((a, b) => a.inicio.localeCompare(b.inicio));
  const diaChave = (iso: string) => new Date(iso).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo" });
  const diaTitulo = (iso: string) => new Date(iso).toLocaleDateString("pt-BR", { timeZone: "America/Sao_Paulo", weekday: "long", day: "2-digit", month: "long" }).toUpperCase();
  let diaAtual = "";
  const jornadas = mostrar.map((v, i) => {
    const n = Number(v.nota) > 0 ? Number(v.nota) : null;
    const cor = n === null ? "#9aa7ab" : n >= 80 ? "#2d6fb7" : n >= 60 ? "#e0a030" : "#d9534f";
    const ultimo = i === mostrar.length - 1;
    const cab = diaChave(v.inicio) !== diaAtual ? (diaAtual = diaChave(v.inicio), `<tr><td width="26" align="center" valign="top" style="width:26px">${i ? `<div style="width:2px;height:46px;margin:0 auto;background:#d3dfe2;font-size:0;line-height:0">&nbsp;</div>` : ""}</td><td colspan="2" style="padding:${i ? "11px" : "0"} 0 8px 10px"><div style="display:inline-block;padding:5px 10px;background:#eef3f6;border-radius:99px;color:#5d6b70;font-size:10px;line-height:14px;letter-spacing:1px;font-weight:700">${esc(diaTitulo(v.inicio))}</div></td></tr>`) : "";
    const fim = v.fim ? hora(v.fim) : "";
    const dur = Number(v.duracao_s) > 0 ? hm2(Number(v.duracao_s)) : "";
    // Linha do tempo sem background-image (o Gmail remove): marcador + traço em divs de altura fixa; cada viagem ocupa 80 px.
    const traco = ultimo ? "" : `<div style="width:2px;height:60px;margin:0 auto;background:#d3dfe2;font-size:0;line-height:0">&nbsp;</div>`;
    return cab + `<tr>
      <td width="26" height="80" valign="top" align="center" style="width:26px;height:80px"><div style="width:10px;height:10px;margin:2px auto 2px;border-radius:50%;background:${cor};border:3px solid #fff;box-shadow:0 0 0 2px ${cor}">&nbsp;</div>${traco}</td>
      <td valign="top" style="padding:0 0 0 10px;height:80px"><div style="color:#8a979b;font-size:11px;line-height:16px;letter-spacing:.6px;font-weight:700">${hora(v.inicio)}${fim ? " → " + fim : ""}${dur ? " · " + dur : ""}</div>
        <div style="margin-top:4px;color:#14202b;font-size:14px;line-height:19px;font-weight:700">${esc(curto(v.endereco_ini ?? coord(v.lat_ini, v.lon_ini)))}</div>
        <div style="color:#6c7a7d;font-size:12px;line-height:17px">→ ${esc(curto(v.endereco_fim ?? coord(v.lat_fim, v.lon_fim)))}</div></td>
      <td valign="top" align="right" style="padding:0 0 0 8px;white-space:nowrap"><div style="color:#14202b;font-size:16px;line-height:20px;font-weight:700">${num(v.distancia_km)} <span style="font-size:11px;color:#899598;font-weight:400">km</span></div><div style="margin-top:3px;color:${cor};font-size:11px;font-weight:700">${n ? "nota " + n : "sem nota"}</div></td></tr>`;
  }).join("");
  const alerta = d.totalAlertas > 0 || d.manut.length > 0;
  const saudeTitulo = alerta ? "Saúde do carro" : "Saúde do carro";
  const saudeSub = [d.totalAlertas ? `${d.totalAlertas} alerta(s) registrado(s)` : "nenhum alerta", d.manut.length ? "revisão recomendada" : "manutenção em dia"].join(" · ");
  const tagSaude = d.manut.length ? esc(d.manut[0].nome).toUpperCase() : "EM DIA";
  const [fundo, borda, cT, cS, cTag, bgTag] = alerta ? ["#fff7e8", "#f4e4c5", "#795417", "#9a773f", "#a56d12", "#f9e9c7"] : ["#eef8f0", "#cfe8d4", "#1d5a2e", "#4d7a5a", "#1d6b35", "#d6efdc"];
  const detalhes = [
    d.tensMedia ? `Bateria ${num(d.tensMedia)} V (mín. ${num(d.tensMin)} V)` : "", d.tempMax ? `Motor até ${num(d.tempMax, 0)} °C` : "",
    d.totalAlertas ? "Alertas: " + Object.entries(d.conta).map(([k, v]) => `${esc(k)} ${v}`).join(", ") : "",
    d.manut.length > 1 ? "Também: " + d.manut.slice(1).map((m) => esc(m.nome)).join(", ") : "",
    d.topo.length ? "Mais frequentes: " + d.topo.map(([e, n]) => `${esc(e)} (${n}x)`).join("; ") : "",
  ].filter(Boolean);

  const miolo = `
<tr><td class="hero" style="border-radius:24px 24px 0 0;overflow:hidden"><table role="presentation" width="100%"><tr><td class="hero-pad">
  <table role="presentation" width="100%"><tr>
    <td valign="top"><div class="eyebrow" style="color:#67a7ff">CIVIC RENATIN <span style="color:#64747a">/ ${esc(dataExtenso(d.fimMs))}</span></div>
      <div class="hero-title" style="margin-top:16px;color:#fff;font-size:39px;line-height:43px;font-weight:700;letter-spacing:-1.2px">Seu carro<br>em movimento.</div>
      <div style="margin-top:13px;color:#aab7b9;font-size:13px;line-height:20px">Resumo de ${esc(periodo)}</div></td>
    <td align="right" valign="top" style="width:100px"><div style="width:76px;height:76px;border:1px solid #3b4b4d;border-radius:50%;background:#1b292d;text-align:center"><div style="padding-top:17px;color:#67a7ff;font-size:25px;line-height:25px;font-weight:700">${d.notaMedia === null ? "—" : num(d.notaMedia, 0)}</div><div style="color:#93a2a4;font-size:9px;line-height:13px;letter-spacing:1px;text-transform:uppercase">nota</div></div></td>
  </tr></table>
  <table role="presentation" width="100%" style="margin-top:31px"><tr><td style="padding:13px 15px;border:1px solid #304044;border-radius:13px;background:#17262a"><table role="presentation" width="100%"><tr>
    <td style="width:28px;color:${bem ? "#67a7ff" : "#ff8a7a"};font-size:18px">●</td>
    <td><div style="color:#dce6e3;font-size:12px;line-height:17px;font-weight:700">${esc(d.nome)} ${bem ? "está bem" : "teve ocorrências"}</div><div style="color:#7f9294;font-size:11px;line-height:16px">${bem ? "Sem acionamento de SOS nem colisão nesta semana" : `${d.criticos} ocorrência(s) crítica(s) nesta semana`}</div></td>
    <td align="right">${d.online === null ? "" : `<span class="tag" style="padding:5px 8px;background:${d.online ? "#24374a" : "#3a3030"};color:${d.online ? "#67a7ff" : "#c9a3a3"}">${d.online ? "ONLINE" : "OFFLINE"}</span>`}</td>
  </tr></table></td></tr></table>
</td></tr></table></td></tr>

<tr><td class="body-pad">
  <table role="presentation" width="100%"><tr><td valign="bottom"><div class="eyebrow" style="color:#8a979b">PERFORMANCE DA SEMANA</div><div style="margin-top:6px;color:#14202b;font-size:15px;line-height:22px">${frase}</div></td><td align="right" valign="bottom">${tagPct}</td></tr></table>
  <table role="presentation" width="100%" style="margin-top:20px;background:#f4f8fc;border-radius:20px;overflow:hidden"><tr>
    <td style="padding:23px 20px 21px;width:56%"><div style="color:#6c7a7d;font-size:11px;line-height:16px;text-transform:uppercase;letter-spacing:1px;font-weight:700">Distância percorrida</div>
      <div class="metric-num" style="margin-top:3px;color:#14202b;font-size:42px;line-height:45px;font-weight:700;letter-spacing:-1.5px">${num(d.km, 0)}<span style="font-size:17px;letter-spacing:0;color:#718084;font-weight:400"> km</span></div>
      <div style="margin-top:8px;color:#2d6fb7;font-size:12px;line-height:17px;font-weight:700">${difKm}</div></td>
    <td valign="middle" style="padding:16px 20px 16px 0"><div style="height:86px;width:86px;border-radius:50%;background:conic-gradient(#67a7ff 0 ${fatia}%,#dfe8f2 ${fatia}% 100%);text-align:center"><div style="display:inline-block;margin-top:10px;width:66px;height:66px;border-radius:50%;background:#f4f8fc"><div style="padding-top:18px;color:#14202b;font-size:17px;font-weight:700">${d.viagens.length}</div><div style="color:#7d8989;font-size:10px">viagens</div></div></div></td>
  </tr></table>
  <table role="presentation" width="100%" style="margin-top:12px"><tr>
    <td class="mobile-stack" width="33.33%" style="padding-right:6px"><div class="mini-card" style="padding:16px 14px"><div class="small-label">Ao volante</div><div style="margin-top:5px;font-size:20px;line-height:25px;font-weight:700">${hm2(d.seg)}</div><div class="small-label">tempo total</div></div></td>
    <td class="mobile-stack" width="33.33%" style="padding:0 3px"><div class="mini-card" style="padding:16px 14px"><div class="small-label">Consumo</div><div style="margin-top:5px;font-size:20px;line-height:25px;font-weight:700">${num(consNum)}</div><div class="small-label">km/l ${d.consMedido ? "pelo OBD" : d.consReal ? "tanque a tanque" : ""}</div></div></td>
    <td class="mobile-stack" width="33.33%" style="padding-left:6px"><div class="mini-card" style="padding:16px 14px"><div class="small-label">Gasto</div><div style="margin-top:5px;font-size:20px;line-height:25px;font-weight:700">${d.gasto ? "R$ " + num(d.gasto, 0) : "—"}</div><div class="small-label">${d.custoKm ? "R$ " + num(d.custoKm, 2) + " / km" : "sem abastecimento"}</div></div></td>
  </tr></table>

  <table role="presentation" width="100%" style="margin-top:34px"><tr><td><div class="eyebrow" style="color:#8a979b">MOVIMENTAÇÃO</div><div style="margin-top:5px;color:#14202b;font-size:21px;line-height:27px;font-weight:700">Os caminhos da semana</div></td><td align="right" valign="bottom"><a href="${esc(APP_URL)}" style="color:#2d6fb7;font-size:12px;font-weight:700">Ver tudo →</a></td></tr></table>
  <table role="presentation" width="100%" style="margin-top:20px">${jornadas}</table>
  ${d.viagens.length > mostrar.length ? `<div class="small-label" style="margin-top:10px">Mostrando as ${mostrar.length} viagens mais longas de ${d.viagens.length}.</div>` : ""}

  <table role="presentation" width="100%" style="margin-top:36px"><tr>
    <td class="mobile-full" width="50%" valign="top" style="padding-right:7px"><div class="mini-card" style="padding:19px 17px">
      <div class="eyebrow" style="color:#8a979b">CONDUÇÃO</div>
      <div style="margin-top:14px"><table role="presentation" width="100%"><tr><td class="small-label">Nota geral</td><td align="right" style="font-size:19px;font-weight:700;color:${corNota(d.notaMedia)}">${d.notaMedia === null ? "—" : num(d.notaMedia, 0) + "/100"}</td></tr></table></div>
      <div style="margin-top:13px" class="bar-bg"><div class="bar-fill" style="width:${d.notaMedia === null ? 0 : Math.round(d.notaMedia)}%"></div></div>
      <div style="margin-top:7px"><table role="presentation" width="100%">
        ${linha("Velocidade máxima", d.velMax ? d.velMax + " km/h" : "—")}${linha("Velocidade média", d.velMedia ? num(d.velMedia, 0) + " km/h" : "—")}
        ${linha("Frenagens bruscas", String(d.frenagens))}${linha("Acelerações bruscas", String(d.aceleracoes))}
        ${linha("Excessos de velocidade", String(d.excessos), d.excessos ? "color:#b27613" : "")}${linha("Marcha lenta", d.marchaLenta ? hm2(d.marchaLenta) : "—")}
      </table></div></div></td>
    <td class="mobile-full" width="50%" valign="top" style="padding-left:7px"><div class="mini-card" style="padding:19px 17px">
      <div class="eyebrow" style="color:#8a979b">COMBUSTÍVEL</div>
      <div style="margin-top:14px;color:#14202b;font-size:26px;line-height:30px;font-weight:700">${d.nivel === null ? "—" : num(d.nivel, 0)}<span style="font-size:13px;color:#899598;font-weight:400">% no tanque</span></div>
      <div style="margin-top:13px" class="bar-bg"><div class="bar-fill" style="width:${d.nivel === null ? 0 : Math.round(d.nivel)}%;background:#62c8c0"></div></div>
      <div style="margin-top:7px"><table role="presentation" width="100%">
        ${linha("Abastecimentos", d.abast ? `${d.abast} · ${num(d.litros)} L` : "nenhum")}${linha("Preço médio", d.precoMedio ? "R$ " + num(d.precoMedio, 2) + "/L" : "—")}
        ${linha("Custo total", d.gasto ? "R$ " + num(d.gasto, 2) : "—")}${linha("Tanque a tanque", d.consReal ? num(d.consReal) + " km/l" : "—")}
        ${linha("Medido pelo OBD", d.consMedido ? num(d.consMedido) + " km/l" : "—")}
      </table></div></div></td>
  </tr></table>

  <table role="presentation" width="100%" style="margin-top:13px;background:${fundo};border:1px solid ${borda};border-radius:16px"><tr><td style="padding:16px 17px"><table role="presentation" width="100%"><tr>
    <td style="width:32px;color:${cT};font-size:19px">${alerta ? "!" : "✓"}</td>
    <td><div style="color:${cT};font-size:13px;line-height:18px;font-weight:700">${saudeTitulo}</div><div style="color:${cS};font-size:11px;line-height:16px">${saudeSub}</div></td>
    <td align="right"><span class="tag" style="padding:6px 8px;background:${bgTag};color:${cTag}">${tagSaude}</span></td>
  </tr></table>${detalhes.length ? `<div style="margin-top:10px;padding-top:10px;border-top:1px solid ${borda};color:${cS};font-size:11px;line-height:17px">${detalhes.join("<br>")}</div>` : ""}</td></tr></table>

  <table role="presentation" width="100%" style="margin-top:30px"><tr><td align="center" style="padding-top:25px;border-top:1px solid #edf0f0"><a href="${esc(APP_URL)}" style="display:inline-block;padding:14px 25px;border-radius:11px;background:#14202b;color:#fff;font-size:13px;line-height:18px;font-weight:700">Abrir resumo completo <span style="color:#67a7ff">→</span></a></td></tr></table>
</td></tr>
${rodape("Resumo gerado automaticamente pelo Civic Renatin · só viagens reais (simulações e testes ficam de fora).")}`;
  return pagina(`${d.nome}: resumo semanal`, `${d.nome} percorreu ${num(d.km, 0)} km nesta semana.${d.notaMedia !== null ? " Nota de condução: " + num(d.notaMedia, 0) + "/100." : ""}`, miolo);
}

/** E-mail de alerta crítico (SOS, possível colisão, alerta crítico do motor), no mesmo visual do resumo. */
function renderCritico(titulo: string, mensagem: string, quando: Date, teste: boolean): string {
  const mapa = mensagem.match(/https:\/\/maps\.google\.com\/\?q=\S+/)?.[0];
  const texto = mensagem.split("\n").filter((l) => !l.startsWith("🗺️")).map((l) => esc(l)).join("<br>");
  const quandoTxt = quando.toLocaleString("pt-BR", { timeZone: "America/Sao_Paulo", dateStyle: "full", timeStyle: "short" });
  const miolo = `
<tr><td class="hero" style="border-radius:24px 24px 0 0;overflow:hidden"><table role="presentation" width="100%"><tr><td class="hero-pad">
  <div class="eyebrow" style="color:#ff8a7a">CIVIC RENATIN <span style="color:#64747a">/ ALERTA CRÍTICO${teste ? " / TESTE" : ""}</span></div>
  <div class="hero-title" style="margin-top:16px;color:#fff;font-size:34px;line-height:38px;font-weight:700;letter-spacing:-1px">${esc(titulo)}</div>
  <div style="margin-top:13px;color:#aab7b9;font-size:13px;line-height:20px">${esc(quandoTxt)}</div>
</td></tr></table></td></tr>
<tr><td class="body-pad">
  ${teste ? `<table role="presentation" width="100%" style="margin-bottom:18px;background:#e8f2ff;border-radius:12px"><tr><td style="padding:12px 15px;color:#2d6fb7;font-size:12px;line-height:18px;font-weight:700">Este é um e-mail de TESTE. Nenhum alarme real foi acionado.</td></tr></table>` : ""}
  <table role="presentation" width="100%" style="background:#fdf0ee;border:1px solid #f3d1cc;border-radius:16px"><tr><td style="padding:18px 19px;color:#5b1d16;font-size:15px;line-height:24px">${texto}</td></tr></table>
  ${mapa ? `<table role="presentation" width="100%" style="margin-top:22px"><tr><td align="center"><a href="${esc(mapa)}" style="display:inline-block;padding:14px 25px;border-radius:11px;background:#14202b;color:#fff;font-size:13px;line-height:18px;font-weight:700">Abrir no mapa <span style="color:#67a7ff">→</span></a></td></tr></table>` : ""}
  <div class="small-label" style="margin-top:22px">Aviso automático do launcher. A mesma ocorrência também foi enviada ao Telegram. Se for alarme falso, nada precisa ser feito.</div>
</td></tr>
${rodape("Alerta gerado automaticamente pelo Civic Renatin.")}`;
  return pagina(titulo, `${titulo}: ${mensagem.split("\n").find((l) => l && !l.startsWith("🚗")) ?? ""}`.slice(0, 140), miolo);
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

/** Mesmo resumo em texto, para o Telegram. */
function textoResumo(d: Dados): string {
  const consNum = d.consMedido ?? d.consReal;
  const linhas = [
    `🚗 ${d.nome} · resumo de ${dataCurta(d.desdeMs)} a ${dataCurta(d.fimMs)}`,
    `📏 ${num(d.km, 0)} km em ${d.viagens.length} viagens · ⏱ ${hm2(d.seg)} ao volante`,
    d.notaMedia !== null ? `⭐ Nota de condução: ${num(d.notaMedia, 0)}/100` : "",
    `🛑 Frenagens bruscas ${d.frenagens} · acelerações ${d.aceleracoes} · excessos de velocidade ${d.excessos}`,
    consNum ? `⛽ Consumo ${num(consNum)} km/l${d.gasto ? ` · gasto R$ ${num(d.gasto, 2)}` : ""}${d.abast ? ` · ${d.abast} abastecimento(s)` : ""}` : (d.gasto ? `⛽ Gasto R$ ${num(d.gasto, 2)}` : ""),
    d.nivel !== null ? `🛢 Tanque em ${num(d.nivel, 0)}%` : "",
    d.tensMedia ? `🔋 Bateria ${num(d.tensMedia)} V${d.tempMax ? ` · motor até ${num(d.tempMax, 0)} °C` : ""}` : "",
    d.totalAlertas ? "⚠️ " + Object.entries(d.conta).map(([k, v]) => `${k} ${v}`).join(", ") : "✅ Nenhum alerta",
    d.manut.length ? "🔧 Manutenção: " + d.manut.map((m) => `${m.nome}`).join(", ") : "",
  ];
  return linhas.filter(Boolean).join("\n");
}

async function resumoSemanal(dias: number, _testar: boolean) {
  const fim = Date.now(), desde = fim - dias * 86400000;
  const tokens = (await consulta("civic_dispositivos?select=token")).map((a) => String(a.token));
  if (!tokens.length) return { enviado: false, motivo: "sem aparelhos" };
  const d = await coletar(tokens, desde, fim, dias);
  if (d.viagens.length === 0) return { enviado: false, emails: 0, viagens: 0, motivo: "sem viagens na semana" };
  const mostrar = [...d.viagens].sort((a, b) => Number(b.distancia_km) - Number(a.distancia_km)).slice(0, 20);
  await completarEnderecos(mostrar, tokens);
  const r = await enviarEmail(`🚗 ${d.nome} · resumo de ${dataCurta(desde)} a ${dataCurta(fim)} · ${num(d.km, 0)} km`, renderResumo(d));
  return { enviado: r.ok, emails: r.ok ? 1 : 0, viagens: d.viagens.length, texto: textoResumo(d), ...(r.erro ? { erro: r.erro } : {}) };
}

Deno.serve(async (req) => {
  const cron = req.headers.get("x-civic-cron");
  if (!cron || req.method !== "POST" || !(await cronOk(cron))) return new Response("proibido", { status: 403 });
  // deno-lint-ignore no-explicit-any
  const corpo: any = await req.json().catch(() => ({}));
  const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { "Content-Type": "application/json" } });
  if (corpo.acao === "semanal") {
    const r = await resumoSemanal(Math.min(31, Math.max(1, Number(corpo.dias) || 7)), corpo.testar === true);
    console.log("resumo semanal:", JSON.stringify({ ...r, texto: undefined }));
    return json(r);
  }
  if (corpo.acao === "critico") {
    const tipo = String(corpo.tipo ?? "");
    const titulo = tipo === "sos" ? "SOS acionado" : tipo === "colisao" ? "Possível colisão" : "Alerta crítico do motor";
    const mensagem = String(corpo.mensagem ?? "").slice(0, 1200);
    const teste = corpo.teste === true;
    const quando = Number(corpo.ocorreu_em) > 0 ? new Date(Number(corpo.ocorreu_em)) : new Date();
    const r = await enviarEmail(`🚨 ${teste ? "TESTE · " : ""}${titulo} — ${(mensagem.split("\n").find((l) => l && !l.startsWith("🚗")) ?? "").slice(0, 80)}`, renderCritico(titulo, mensagem, quando, teste));
    console.log("alerta crítico:", JSON.stringify(r));
    return json(r);
  }
  return json({ erro: "ação desconhecida" }, 400);
});
