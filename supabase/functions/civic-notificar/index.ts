// Civic Renatin — envia notificações do carro para o Telegram.
// A autenticação é feita pelo token do aparelho (cabeçalho x-civic-token), conferido na tabela
// civic_dispositivos. O token do bot fica no segredo TELEGRAM_BOT_TOKEN (nunca no app, que é público).
//
// Ações (POST JSON):
//   { acao: "info" }                    -> nome do bot e se o aparelho já está vinculado
//   { acao: "relatorio", dias? }        -> envia o resumo semanal por e-mail e Telegram (botão do launcher)
//   { acao: "vincular" }                -> procura o código do aparelho nas mensagens do bot e grava o chat
//   { acao: "enviar", tipo, mensagem }  -> registra o evento e envia ao Telegram (se vinculado)
//       Todo evento pode trazer event_id (UUID do aparelho), ocorreu_em (ms), fonte, confianca, tipo_padrao, via_fila, versao_app e payload_versao:
//       com o mesmo event_id o reenvio é reconhecido (duplicado: true) e não repete o Telegram nem a linha.
//       Todo aviso com o link do mapa (coordenadas) sai também com o endereço completo (linha 🏠).
//   { acao: "localizacao", tipo, mensagem, lat, lon, data?, endereco?, idade_gps_s?, origem?, desconhecido? }
//       -> envia o texto e o pino do mapa (onde parei o carro) e grava no histórico civic_estacionamentos
//          (desconhecido = true quando o carro estacionou fora dos lugares de costume)

const URL_BASE = Deno.env.get("SUPABASE_URL")!;
const CHAVE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const BOT = Deno.env.get("TELEGRAM_BOT_TOKEN") ?? "";

const cabecalhosDb = { apikey: CHAVE, Authorization: `Bearer ${CHAVE}`, "Content-Type": "application/json" };

function resposta(corpo: unknown, status = 200) {
  return new Response(JSON.stringify(corpo), { status, headers: { "Content-Type": "application/json" } });
}


// deno-lint-ignore no-explicit-any
async function consulta(caminho: string): Promise<any[]> {
  const r = await fetch(`${URL_BASE}/rest/v1/${caminho}`, { headers: cabecalhosDb });
  const j = await r.json().catch(() => null);
  return Array.isArray(j) ? j : [];
}

/** Nome do veículo para abrir toda mensagem do Telegram: o editado na Casa Tech, senão o do app, senão o do cadastro do aparelho. */
async function nomeVeiculo(tk: string): Promise<string> {
  const c = (await consulta(`civic_configuracao?dispositivo=eq.${encodeURIComponent(tk)}&select=valores,valores_app`))[0];
  const nome = String(c?.valores?.nome_carro ?? c?.valores_app?.nome_carro ?? "").trim();
  if (nome) return nome;
  const d = (await consulta(`civic_dispositivos?token=eq.${encodeURIComponent(tk)}&select=nome`))[0];
  return String(d?.nome ?? "").trim() || "Veículo";
}
const comNome = async (tk: string, texto: string) => `🚗 ${await nomeVeiculo(tk)}\n${texto}`;

async function dispositivo(token: string) {
  const r = await fetch(`${URL_BASE}/rest/v1/civic_dispositivos?token=eq.${encodeURIComponent(token)}&select=*`, { headers: cabecalhosDb });
  const lista = await r.json();
  return Array.isArray(lista) && lista.length ? lista[0] : null;
}

async function telegram(metodo: string, corpo: unknown) {
  const r = await fetch(`https://api.telegram.org/bot${BOT}/${metodo}`, {
    method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(corpo),
  });
  return await r.json();
}

// Campos de confiabilidade que o app manda em cada evento: event_id (UUID gerado no aparelho), ocorreu_em (ms), fonte, versao_app, payload_versao.
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
function idDoEvento(corpo: Record<string, unknown>): string | null {
  const id = String(corpo.event_id ?? "").toLowerCase();
  return UUID.test(id) ? id : null;
}

// Evento já registrado? Então é um reenvio (resposta perdida ou fila sem internet): não manda o Telegram de novo.
async function eventoJaRegistrado(token: string, id: string | null) {
  if (!id) return null;
  const r = await fetch(`${URL_BASE}/rest/v1/civic_eventos?dispositivo=eq.${encodeURIComponent(token)}&event_id=eq.${id}&select=enviado&limit=1`, { headers: cabecalhosDb });
  const j = await r.json().catch(() => null);
  return Array.isArray(j) && j.length ? j[0] : null;
}

async function gravarEvento(token: string, corpo: Record<string, unknown>, tipo: string, mensagem: string, enviado: boolean) {
  const id = idDoEvento(corpo);
  const quando = Number(corpo.ocorreu_em);
  const fontes = ["app", "obd", "gps", "sensor", "usuario", "nuvem"];
  const r = await fetch(`${URL_BASE}/rest/v1/civic_eventos${id ? "?on_conflict=dispositivo,event_id" : ""}`, {
    method: "POST", headers: id ? { ...cabecalhosDb, Prefer: "resolution=ignore-duplicates" } : cabecalhosDb,
    body: JSON.stringify({
      dispositivo: token, tipo, mensagem, enviado, event_id: id,
      ocorreu_em: Number.isFinite(quando) && quando > 0 ? new Date(quando).toISOString() : null,
      fonte: fontes.includes(String(corpo.fonte)) ? String(corpo.fonte) : null,
      versao_app: corpo.versao_app ? String(corpo.versao_app).slice(0, 40) : null,
      payload_versao: Number.isFinite(Number(corpo.payload_versao)) ? Number(corpo.payload_versao) : null,
      // Camada de eventos: tipo padronizado, confiança, se veio da fila do aparelho (sem internet) e o atraso da chegada.
      tipo_padrao: corpo.tipo_padrao ? String(corpo.tipo_padrao).slice(0, 40) : null,
      confianca: ["alta", "media", "baixa"].includes(String(corpo.confianca)) ? String(corpo.confianca) : null,
      sync_status: "synced",
      via_fila: corpo.via_fila === true,
      atraso_s: Number.isFinite(quando) && quando > 0 && Date.now() - quando > 30_000 ? Math.round((Date.now() - quando) / 1000) : null,
    }),
  });
  if (!r.ok) console.warn(`civic_eventos: gravação recusada (HTTP ${r.status}) ${await r.text().catch(() => "")}`.slice(0, 300));
}

// ---------- e-mail só para os eventos críticos: SOS, possível colisão e alerta crítico do motor ----------
// O envio (Resend) e o visual ficam na função civic-email (ação "critico"); aqui só decidimos se o evento é crítico e chamamos.
function ehCritico(tipo: string, corpo: Record<string, unknown>, mensagem: string): boolean {
  if (mensagem.includes("SIMULAÇÃO") || String(corpo.tipo_padrao) === "sos_cancelled") return false;
  return tipo === "sos" || tipo === "colisao" || (tipo === "alerta_motor" && mensagem.includes("🚨"));
}

async function emailCritico(_token: string, mensagem: string, corpo: Record<string, unknown>) {
  const base = Deno.env.get("SUPABASE_URL")!, chave = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  const cfg = await (await fetch(`${base}/rest/v1/civic_config?chave=eq.cron_secret&select=valor`, { headers: { apikey: chave, Authorization: `Bearer ${chave}` } })).json().catch(() => []);
  const segredo = Array.isArray(cfg) ? cfg[0]?.valor : null;
  if (!segredo) return console.warn("e-mail crítico: cron_secret ausente");
  const r = await fetch(`${base}/functions/v1/civic-email`, {
    method: "POST", headers: { "x-civic-cron": segredo, "Content-Type": "application/json" },
    body: JSON.stringify({ acao: "critico", tipo: String(corpo.tipo ?? ""), mensagem, ocorreu_em: corpo.ocorreu_em }),
  });
  if (!r.ok) console.warn(`e-mail crítico recusado (HTTP ${r.status}) ${await r.text().catch(() => "")}`.slice(0, 300));
}

// Endereço completo em todo aviso com coordenadas: se o texto tem o link do mapa e o app ainda não pôs o endereço (linha 🏠),
// tenta, nesta ordem, OpenStreetMap (Nominatim), Photon e BigDataCloud, cada um com até 3 s. Sem resposta, o aviso sai sem endereço.
async function buscarJson(url: string, ms = 3000) {
  const r = await fetch(url, { headers: { "User-Agent": "CivicRenatin/1.2 (avisos do carro)", "Accept-Language": "pt-BR" }, signal: AbortSignal.timeout(ms) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return await r.json();
}

async function enderecoDe(lat: string, lon: string): Promise<string | null> {
  const tentativas: [string, () => Promise<string | null>][] = [
    ["nominatim", async () => {
      const j = await buscarJson(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&accept-language=pt-BR&lat=${lat}&lon=${lon}`);
      return j?.display_name ? String(j.display_name) : null;
    }],
    ["photon", async () => {
      const p = (await buscarJson(`https://photon.komoot.io/reverse?lat=${lat}&lon=${lon}&limit=1`))?.features?.[0]?.properties;
      if (!p) return null;
      const rua = [p.street ?? p.name, p.housenumber].filter(Boolean).join(", ");
      const resto = [p.district ?? p.locality, [p.city, p.state].filter(Boolean).join(" - "), p.postcode, p.country].filter(Boolean).join(", ");
      return [rua, resto].filter(Boolean).join(" - ") || null;
    }],
    ["bigdatacloud", async () => {
      const j = await buscarJson(`https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${lat}&longitude=${lon}&localityLanguage=pt`);
      const t = [j?.locality, [j?.city, j?.principalSubdivision].filter(Boolean).join(" - "), j?.postcode, j?.countryName].filter(Boolean).join(", ");
      return t || null;
    }],
  ];
  for (const [nome, f] of tentativas) {
    try { const e = await f(); if (e) return e.slice(0, 300); console.warn(`endereço: ${nome} sem resultado`); }
    catch (err) { console.warn(`endereço: ${nome} falhou (${err instanceof Error ? err.message : err})`); }
  }
  return null;
}

function distancia(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const r = 6371000, p = Math.PI / 180;
  const a = Math.sin((lat2 - lat1) * p / 2) ** 2 + Math.cos(lat1 * p) * Math.cos(lat2 * p) * Math.sin((lon2 - lon1) * p / 2) ** 2;
  return 2 * r * Math.asin(Math.sqrt(a));
}

// A nuvem (civic-vigia) já avisou esta vaga quando o carro parou de dar sinal? Então o aviso atrasado da multimídia (ao religar) não repete.
async function vagaJaAvisadaPelaNuvem(token: string, lat: number, lon: number, quando: number): Promise<boolean> {
  const ref = Number.isFinite(quando) && quando > 0 ? quando : Date.now();
  const desde = new Date(ref - 6 * 3600_000).toISOString();
  const r = await fetch(`${URL_BASE}/rest/v1/civic_estacionamentos?dispositivo=eq.${encodeURIComponent(token)}&origem=eq.nuvem&data=gte.${desde}&select=lat,lon`, { headers: cabecalhosDb });
  const j = await r.json().catch(() => null);
  return Array.isArray(j) && j.some((v) => distancia(Number(v.lat), Number(v.lon), lat, lon) < 200);
}


// Nome do lugar (escola, mercado, posto...) pelas coordenadas, no OpenStreetMap (Overpass): prefere o lugar que contém o ponto
// (ex.: o terreno da escola) e, senão, o mais perto num raio de 60 m. Sem resposta em 4 s, o aviso sai sem o nome.
async function nomeDoLugar(lat: number, lon: number): Promise<string | null> {
  const chaves = "^(amenity|shop|leisure|office|tourism|healthcare|craft)$";
  const q = `[out:json][timeout:6];is_in(${lat},${lon})->.a;(wr(pivot.a)["name"][~"${chaves}"~"."];nwr(around:60,${lat},${lon})["name"][~"${chaves}"~"."];);out tags center 40;`;
  const pontuar = (e: any) => {
    const t = e.tags ?? {};
    const c = e.center ?? (e.lat != null ? { lat: e.lat, lon: e.lon } : null);
    const d = c ? distancia(lat, lon, Number(c.lat), Number(c.lon)) : 999;
    const contem = e.type !== "node" && d > 60; // área maior que o raio: o ponto está dentro dela
    const ruim = ["parking", "parking_space", "bicycle_parking", "bench", "waste_basket", "toilets"].includes(t.amenity) ? 1000 : 0;
    return (contem ? 20 : d) + ruim;
  };
  for (const host of ["https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter"]) {
    try {
      const r = await fetch(host, { method: "POST", body: "data=" + encodeURIComponent(q), headers: { "Content-Type": "application/x-www-form-urlencoded", "User-Agent": "CivicRenatin/1.2 (avisos do carro)" }, signal: AbortSignal.timeout(4000) });
      if (!r.ok) continue;
      const els = ((await r.json())?.elements ?? []).filter((e: any) => e.tags?.name);
      if (!els.length) return null;
      els.sort((a: any, b: any) => pontuar(a) - pontuar(b));
      return String(els[0].tags.name).slice(0, 120);
    } catch (_e) { /* tenta o próximo */ }
  }
  return null;
}

async function comEndereco(mensagem: string): Promise<{ texto: string; endereco: string | null; lugar: string | null }> {
  const m = mensagem.match(/maps\.google\.com\/\?q=(-?\d+\.\d+),(-?\d+\.\d+)/);
  if (!m) return { texto: mensagem, endereco: null, lugar: null };
  const [lugar, endereco] = await Promise.all([
    mensagem.includes("📌") ? null : nomeDoLugar(Number(m[1]), Number(m[2])).catch(() => null),
    mensagem.includes("🏠") ? null : enderecoDe(m[1], m[2]),
  ]);
  let texto = mensagem;
  if (endereco) texto = texto.replace("🗺️", `🏠 ${endereco}\n🗺️`);
  if (lugar) texto = texto.replace(/🏠|🗺️/u, (x) => `📌 ${lugar}\n${x}`);
  return { texto, endereco, lugar };
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return resposta({ erro: "use POST" }, 405);
  const token = req.headers.get("x-civic-token") ?? "";
  if (token.length < 32) return resposta({ erro: "token inválido" }, 401);
  const disp = await dispositivo(token);
  if (!disp) return resposta({ erro: "aparelho não cadastrado" }, 401);

  let corpo: Record<string, unknown> = {};
  try { corpo = await req.json(); } catch { /* corpo vazio */ }
  const acao = String(corpo.acao ?? "");

  // Botão "Enviar relatório" do launcher: manda o resumo por e-mail (civic-email) e o mesmo resumo em texto ao Telegram.
  if (acao === "relatorio") {
    const dias = Math.min(31, Math.max(1, Number(corpo.dias) || 7));
    const cfg = await consulta("civic_config?chave=eq.cron_secret&select=valor");
    const segredo = cfg[0]?.valor;
    if (!segredo) return resposta({ email: false, telegram: false, vinculado: !!disp.telegram_chat_id, erro_email: "cron_secret ausente" });
    const r = await fetch(`${URL_BASE}/functions/v1/civic-email`, {
      method: "POST", headers: { "x-civic-cron": segredo, "Content-Type": "application/json" }, body: JSON.stringify({ acao: "semanal", dias }),
    });
    const j = await r.json().catch(() => ({} as Record<string, unknown>));
    let telegramOk = false;
    if (BOT && disp.telegram_chat_id && typeof j.texto === "string" && j.texto) {
      telegramOk = !!(await telegram("sendMessage", { chat_id: disp.telegram_chat_id, text: j.texto }))?.ok;
    }
    return resposta({ email: j.enviado === true, telegram: telegramOk, vinculado: !!disp.telegram_chat_id, viagens: j.viagens ?? 0, motivo: j.motivo ?? null, erro_email: j.erro ?? null });
  }

  if (!BOT) return resposta({ configurado: false, erro: "bot do Telegram não configurado (segredo TELEGRAM_BOT_TOKEN)" });

  if (acao === "info") {
    const eu = await telegram("getMe", {});
    return resposta({ configurado: true, bot: eu?.result?.username ?? null, vinculado: !!disp.telegram_chat_id, codigo: disp.codigo_vinculo });
  }

  // Liga o webhook do bot (comandos /onde, /status...) e o menu de comandos. O app chama isto quando está vinculado.
  if (acao === "registrar_bot") {
    const h = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(BOT + "|civic-bot"));
    const segredo = Array.from(new Uint8Array(h)).map((b) => b.toString(16).padStart(2, "0")).join("");
    const r = await telegram("setWebhook", { url: `${URL_BASE}/functions/v1/civic-bot`, secret_token: segredo, allowed_updates: ["message"] });
    await telegram("setMyCommands", { commands: [
      { command: "onde", description: "Onde o carro está ou onde parou" },
      { command: "status", description: "Resumo do carro agora" },
      { command: "bateria", description: "Tensão e saúde da bateria" },
      { command: "consumo", description: "Consumo, custo e abastecimentos" },
      { command: "manutencao", description: "Itens vencidos e próximos" },
      { command: "resumo", description: "Resumo dos últimos 7 dias" },
      { command: "ajuda", description: "Lista de comandos" },
    ] });
    return resposta({ registrado: !!r?.ok, descricao: r?.description ?? null });
  }

  // Preço médio da ANP (gasolina, aditivada e etanol) do município; se não houver, a média do estado.
  if (acao === "preco_anp") {
    const norm = (t: unknown) => String(t ?? "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toUpperCase().trim();
    const mun = norm(corpo.municipio), uf = norm(corpo.estado);
    if (!uf) return resposta({ erro: "informe o estado" }, 400);
    const buscar = async (m: string) => {
      const r = await fetch(`${URL_BASE}/rest/v1/civic_precos_anp?municipio=eq.${encodeURIComponent(m)}&uf=eq.${encodeURIComponent(uf)}&order=semana_inicio.desc&limit=6&select=*`, { headers: cabecalhosDb });
      const j = await r.json();
      if (!Array.isArray(j) || !j.length) return null;
      return j.filter((x) => x.semana_inicio === j[0].semana_inicio);
    };
    let linhas = mun ? await buscar(mun) : null;
    let fonte = "municipio";
    if (!linhas) { linhas = await buscar("(ESTADO)"); fonte = "estado"; }
    if (!linhas) return resposta({ encontrado: false });
    const p = (nome: string) => linhas!.find((x) => x.produto === nome)?.preco_medio ?? null;
    return resposta({ encontrado: true, fonte, local: fonte === "municipio" ? mun : uf, semana_inicio: linhas[0].semana_inicio, semana_fim: linhas[0].semana_fim,
      gasolina: p("GASOLINA COMUM"), aditivada: p("GASOLINA ADITIVADA"), etanol: p("ETANOL HIDRATADO"), postos: linhas[0].postos });
  }

  if (acao === "vincular") {
    // Com o webhook do bot ligado, a vinculação acontece no civic-bot quando o código chega; aqui só conferimos.
    if (disp.telegram_chat_id) return resposta({ vinculado: true });
    const atualizacoes = await telegram("getUpdates", { limit: 100, timeout: 0 });
    if (atualizacoes && atualizacoes.ok === false) return resposta({ vinculado: false, motivo: "envie o código ao bot e toque em Vincular de novo" });
    const codigo = String(disp.codigo_vinculo).toUpperCase();
    // deno-lint-ignore no-explicit-any
    const achou = (atualizacoes?.result ?? []).reverse().find((u: any) =>
      String(u?.message?.text ?? "").toUpperCase().includes(codigo));
    if (!achou) return resposta({ vinculado: false, motivo: "código não encontrado; envie o código para o bot e tente de novo" });
    const chat = achou.message.chat.id;
    await fetch(`${URL_BASE}/rest/v1/civic_dispositivos?token=eq.${encodeURIComponent(token)}`, {
      method: "PATCH", headers: cabecalhosDb, body: JSON.stringify({ telegram_chat_id: chat }),
    });
    await telegram("sendMessage", { chat_id: chat, text: await comNome(token, "✅ Civic Renatin vinculado! Você vai receber aqui os avisos do carro.") });
    return resposta({ vinculado: true });
  }

  if (acao === "enviar") {
    const tipo = String(corpo.tipo ?? "aviso").slice(0, 40);
    const mensagem = String(corpo.mensagem ?? "").slice(0, 1000);
    if (!mensagem) return resposta({ erro: "mensagem vazia" }, 400);
    const repetido = await eventoJaRegistrado(token, idDoEvento(corpo));
    if (repetido) return resposta({ enviado: !!repetido.enviado, vinculado: !!disp.telegram_chat_id, duplicado: true });
    const { texto: msgFinalSemNome } = await comEndereco(mensagem);
    const msgFinal = await comNome(token, msgFinalSemNome);
    let enviado = false;
    if (disp.telegram_chat_id) {
      const r = await telegram("sendMessage", { chat_id: disp.telegram_chat_id, text: msgFinal });
      enviado = !!r?.ok;
    }
    await gravarEvento(token, corpo, tipo, msgFinal, enviado);
    if (ehCritico(tipo, corpo, mensagem)) await emailCritico(token, msgFinal, corpo).catch((e) => console.warn("e-mail crítico falhou", e));
    return resposta({ enviado, vinculado: !!disp.telegram_chat_id });
  }

  if (acao === "localizacao") {
    const lat = Number(corpo.lat);
    const lon = Number(corpo.lon);
    if (!Number.isFinite(lat) || !Number.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) {
      return resposta({ erro: "coordenadas inválidas" }, 400);
    }
    const tipo = String(corpo.tipo ?? "estacionamento").slice(0, 40);
    const mensagem = String(corpo.mensagem ?? "").slice(0, 1000);
    const repetido = await eventoJaRegistrado(token, idDoEvento(corpo));
    if (repetido) return resposta({ enviado: !!repetido.enviado, vinculado: !!disp.telegram_chat_id, historico: true, duplicado: true });
    if (tipo === "estacionamento" && String(corpo.origem) === "auto" && await vagaJaAvisadaPelaNuvem(token, lat, lon, Number(corpo.data))) {
      return resposta({ enviado: true, vinculado: !!disp.telegram_chat_id, historico: true, duplicado: true, avisado_pela_nuvem: true });
    }
    const { texto: msgFinalSemNome, endereco: enderecoNuvem, lugar } = await comEndereco(mensagem);
    const msgFinal = await comNome(token, msgFinalSemNome);
    let enviado = false;
    if (disp.telegram_chat_id) {
      const r = await telegram("sendMessage", { chat_id: disp.telegram_chat_id, text: msgFinal, disable_web_page_preview: true });
      await telegram("sendLocation", { chat_id: disp.telegram_chat_id, latitude: lat, longitude: lon });
      enviado = !!r?.ok;
    }
    await gravarEvento(token, corpo, tipo, msgFinal, enviado);
    if (ehCritico(tipo, corpo, mensagem)) await emailCritico(token, msgFinal, corpo).catch((e) => console.warn("e-mail crítico falhou", e));
    // Só o estacionamento (auto, manual ou simulado pela demonstração) entra no histórico; colisão e uso incomum só avisam.
    if (!["auto", "manual", "simulado"].includes(String(corpo.origem))) return resposta({ enviado, vinculado: !!disp.telegram_chat_id, historico: false });
    // Histórico de estacionamentos (alimenta o dashboard da Casa Tech) na mesma chamada do Telegram.
    const quando = Number(corpo.data);
    const idade = Number(corpo.idade_gps_s);
    const gravou = await fetch(`${URL_BASE}/rest/v1/civic_estacionamentos?on_conflict=dispositivo,data`, {
      method: "POST", headers: { ...cabecalhosDb, Prefer: "resolution=ignore-duplicates" }, // reenvio do mesmo aviso não duplica
      body: JSON.stringify({
        dispositivo: token, lat, lon,
        data: Number.isFinite(quando) && quando > 0 ? new Date(quando).toISOString() : new Date().toISOString(),
        endereco: [lugar, corpo.endereco ? String(corpo.endereco) : enderecoNuvem].filter(Boolean).join(" · ").slice(0, 300) || null,
        idade_gps_s: Number.isFinite(idade) && idade >= 0 ? Math.round(idade) : null,
        origem: ["manual", "simulado"].includes(String(corpo.origem)) ? String(corpo.origem) : "auto",
        desconhecido: corpo.desconhecido === true,
      }),
    }).then((x) => x.ok).catch(() => false);
    return resposta({ enviado, vinculado: !!disp.telegram_chat_id, historico: gravou });
  }

  return resposta({ erro: "ação desconhecida" }, 400);
});
