// Civic Renatin — Assistente mecânico (IA). Explica falhas (DTC), tendências e o mapa de saúde com ressalvas, fontes e
// recomendações NÃO prescritivas. A IA explica; nunca comanda sistemas do carro nem dá diagnóstico definitivo.
// Autenticação: token do aparelho (cabeçalho x-civic-token) conferido em civic_dispositivos. A chave da IA fica no segredo
// ANTHROPIC_API_KEY (nunca no app, que é público). Sem o segredo a função responde 503 "nao_configurado" e o app mostra só a explicação local.
// Limite: 20 perguntas por aparelho por dia (conta em civic_relatorios, tipo "assistente").

const URL_BASE = Deno.env.get("SUPABASE_URL")!;
const CHAVE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const IA = Deno.env.get("ANTHROPIC_API_KEY") ?? "";
const MODELO = Deno.env.get("ASSISTENTE_MODELO") ?? "claude-sonnet-5-5";
const LIMITE_DIA = 20;
const db = { apikey: CHAVE, Authorization: `Bearer ${CHAVE}`, "Content-Type": "application/json" };
const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { "Content-Type": "application/json" } });

const SISTEMA = `Você é o assistente mecânico do app Civic Renatin, em português do Brasil, para o dono de um Honda Civic (G9, 1.8 flex, 2012) e, às vezes, outros carros.
Regras:
- Você EXPLICA códigos de falha (DTC), tendências e o mapa de saúde; nunca dá diagnóstico definitivo e nunca manda "fazer" nada que dependa de validação na oficina.
- Recomendações são NÃO prescritivas: use "vale levar à oficina para verificar X", "pode indicar Y", nunca "troque a peça Z".
- Diga sempre a fonte do dado (OBD, GPS, sensor, calculado) e a confiança, como vierem no contexto. Dado "Sem dados" ou "Atrasada" NÃO é "normal": avise.
- Nunca sugira apagar códigos para "resolver", escrever na ECU, burlar vistoria ou ignorar luz de injeção/superaquecimento. Em superaquecimento, óleo, freio ou cheiro de queimado, oriente a parar em local seguro e chamar socorro.
- Use só o contexto recebido; se faltar informação, diga o que falta. Respostas curtas (até ~180 palavras), com marcadores quando ajudar, e termine com uma linha: "É indício, não diagnóstico: confirme na oficina."`;

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ erro: "metodo" }, 405);
  const tk = req.headers.get("x-civic-token") ?? "";
  if (tk.length < 16) return json({ erro: "proibido" }, 403);
  const disp = await fetch(`${URL_BASE}/rest/v1/civic_dispositivos?token=eq.${encodeURIComponent(tk)}&select=token&limit=1`, { headers: db }).then((r) => r.json()).catch(() => []);
  if (!Array.isArray(disp) || !disp[0]) return json({ erro: "proibido" }, 403);
  if (!IA) return json({ erro: "nao_configurado" }, 503);

  const corpo = await req.json().catch(() => null);
  const pergunta = String(corpo?.pergunta ?? "").slice(0, 600);
  const contexto = JSON.stringify(corpo?.contexto ?? {}).slice(0, 6000);
  if (!pergunta && contexto === "{}") return json({ erro: "vazio" }, 400);

  // Limite diário por aparelho.
  const desde = new Date(Date.now() - 24 * 3600 * 1000).toISOString();
  const usados = await fetch(`${URL_BASE}/rest/v1/civic_relatorios?dispositivo=eq.${encodeURIComponent(tk)}&tipo=eq.assistente&criado_em=gte.${desde}&select=id`, { headers: db }).then((r) => r.json()).catch(() => []);
  if (Array.isArray(usados) && usados.length >= LIMITE_DIA) return json({ erro: "limite_diario", limite: LIMITE_DIA }, 429);

  const r = await fetch("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: { "x-api-key": IA, "anthropic-version": "2023-06-01", "content-type": "application/json" },
    body: JSON.stringify({
      model: MODELO, max_tokens: 700, system: SISTEMA,
      messages: [{ role: "user", content: `Contexto do carro (JSON, dados do app com fonte e confiança):\n${contexto}\n\nPergunta do dono: ${pergunta || "Explique o que está fora do normal e o que vale verificar."}` }],
    }),
  }).catch(() => null);
  if (!r || !r.ok) return json({ erro: "ia_indisponivel", status: r?.status ?? 0 }, 502);
  const j = await r.json().catch(() => null);
  const texto = String(j?.content?.[0]?.text ?? "").trim();
  if (!texto) return json({ erro: "ia_vazia" }, 502);

  await fetch(`${URL_BASE}/rest/v1/civic_relatorios`, { method: "POST", headers: { ...db, Prefer: "return=minimal" }, body: JSON.stringify({ dispositivo: tk, tipo: "assistente", dados: { pergunta, modelo: MODELO, resposta: texto.slice(0, 2000) } }) }).catch(() => null);
  return json({ resposta: texto, modelo: MODELO });
});
