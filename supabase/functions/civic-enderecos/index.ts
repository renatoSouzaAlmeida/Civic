// Civic Renatin — completa a origem e o destino das viagens (chamada pelo pg_cron a cada 2 minutos).
// O aparelho às vezes não consegue resolver o endereço (sem internet no fim da viagem, limite do geocodificador). Aqui a nuvem
// preenche o que faltar: endereço curto (rua, bairro, cidade) pelo Nominatim e o nome do lugar (escola, mercado, posto...) pelo Overpass.
// Só mexe em colunas vazias; nunca apaga o que o aparelho já mandou.

const URL_BASE = Deno.env.get("SUPABASE_URL")!;
const CHAVE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const db = { apikey: CHAVE, Authorization: `Bearer ${CHAVE}`, "Content-Type": "application/json" };
const UA = "CivicRenatin/1.2 (enderecos das viagens)";
const LOTE = 4;                 // viagens por rodada (2 consultas cada; o Nominatim aceita 1 por segundo)
const MAX_TENTATIVAS = 6;

// deno-lint-ignore no-explicit-any
async function consulta(caminho: string): Promise<any[]> {
  const r = await fetch(`${URL_BASE}/rest/v1/${caminho}`, { headers: db });
  const j = await r.json().catch(() => null);
  return Array.isArray(j) ? j : [];
}
const depuracao: string[] = [];
const esperar = (ms: number) => new Promise((r) => setTimeout(r, ms));

function distancia(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const r = 6371000, p = Math.PI / 180;
  const a = Math.sin((lat2 - lat1) * p / 2) ** 2 + Math.cos(lat1 * p) * Math.cos(lat2 * p) * Math.sin((lon2 - lon1) * p / 2) ** 2;
  return 2 * r * Math.asin(Math.sqrt(a));
}

/** "QR 405, Samambaia Norte, Brasília - DF": curto o bastante para a tabela de viagens. */
async function enderecoCurto(lat: number, lon: number): Promise<string | null> {
  try {
    const r = await fetch(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1&accept-language=pt-BR&lat=${lat}&lon=${lon}`,
      { headers: { "User-Agent": UA }, signal: AbortSignal.timeout(5000) });
    if (!r.ok) { depuracao.push(`nominatim ${r.status}`); return null; }
    const j = await r.json();
    const a = j?.address;
    if (!a) return j?.display_name ? String(j.display_name).slice(0, 200) : null;
    const rua = [a.road ?? a.pedestrian ?? a.path, a.house_number].filter(Boolean).join(", ");
    const bairro = a.suburb ?? a.neighbourhood ?? a.city_district ?? a.quarter;
    const cidade = a.city ?? a.town ?? a.municipality ?? a.village;
    const uf = String(a["ISO3166-2-lvl4"] ?? "").replace(/^BR-/, "") || a.state;
    const cidadeUf = [cidade, uf].filter(Boolean).join(" - ");
    return [rua, bairro, cidadeUf].filter(Boolean).join(", ").slice(0, 200) || (j?.display_name ? String(j.display_name).slice(0, 200) : null);
  } catch (e) { depuracao.push("nominatim erro " + String(e).slice(0, 80)); return null; }
}

/** Nome do lugar (escola, mercado, posto...): prefere o lugar que contém o ponto e, senão, o mais perto num raio de 60 m. */
async function nomeDoLugar(lat: number, lon: number): Promise<string | null> {
  const chaves = "^(amenity|shop|leisure|office|tourism|healthcare|craft)$";
  const q = `[out:json][timeout:6];is_in(${lat},${lon})->.a;(wr(pivot.a)["name"][~"${chaves}"~"."];nwr(around:60,${lat},${lon})["name"][~"${chaves}"~"."];);out tags center 40;`;
  // deno-lint-ignore no-explicit-any
  const pontuar = (e: any) => {
    const c = e.center ?? (e.lat != null ? { lat: e.lat, lon: e.lon } : null);
    const d = c ? distancia(lat, lon, Number(c.lat), Number(c.lon)) : 999;
    const contem = e.type !== "node" && d > 60;
    const ruim = ["parking", "parking_space", "bicycle_parking", "bench", "waste_basket", "toilets"].includes(e.tags?.amenity) ? 1000 : 0;
    return (contem ? 20 : d) + ruim;
  };
  for (const host of ["https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter"]) {
    try {
      const r = await fetch(host, { method: "POST", body: "data=" + encodeURIComponent(q), headers: { "Content-Type": "application/x-www-form-urlencoded", "User-Agent": UA }, signal: AbortSignal.timeout(5000) });
      if (!r.ok) continue;
      // deno-lint-ignore no-explicit-any
      const els = ((await r.json())?.elements ?? []).filter((e: any) => e.tags?.name);
      if (!els.length) return null;
      // deno-lint-ignore no-explicit-any
      els.sort((a: any, b: any) => pontuar(a) - pontuar(b));
      return String(els[0].tags.name).slice(0, 120);
    } catch (_e) { /* tenta o próximo */ }
  }
  return null;
}

async function completar(): Promise<{ viagens: number; completas: number }> {
  const pend = await consulta(
    `civic_viagens?geocodificada_em=is.null&geocod_tentativas=lt.${MAX_TENTATIVAS}&lat_ini=not.is.null&removida=eq.false` +
    `&select=id,lat_ini,lon_ini,lat_fim,lon_fim,endereco_ini,endereco_fim,local_ini,local_fim,geocod_tentativas&order=inicio.desc&limit=${LOTE}`);
  let completas = 0;
  for (const v of pend) {
    const upd: Record<string, unknown> = {};
    let falhou = false;
    const lados: [string, number | null, number | null][] = [["ini", v.lat_ini, v.lon_ini], ["fim", v.lat_fim, v.lon_fim]];
    for (const [lado, la, lo] of lados) {
      if (la == null || lo == null) continue;
      if (!v[`endereco_${lado}`]) {
        const e = await enderecoCurto(Number(la), Number(lo));
        await esperar(1100); // 1 consulta por segundo no Nominatim
        if (e) upd[`endereco_${lado}`] = e; else falhou = true;
      }
      if (!v[`local_${lado}`]) {
        const n = await nomeDoLugar(Number(la), Number(lo));
        if (n) upd[`local_${lado}`] = n; // sem nome (nada cadastrado por perto) não é falha
      }
    }
    if (falhou) upd.geocod_tentativas = Number(v.geocod_tentativas ?? 0) + 1;
    else { upd.geocodificada_em = new Date().toISOString(); completas++; }
    await fetch(`${URL_BASE}/rest/v1/civic_viagens?id=eq.${v.id}`, { method: "PATCH", headers: db, body: JSON.stringify(upd) });
  }
  return { viagens: pend.length, completas };
}

Deno.serve(async (req) => {
  const cron = req.headers.get("x-civic-cron");
  if (req.method !== "POST" || !cron) return new Response("proibido", { status: 403 });
  const segredo = (await consulta("civic_config?chave=eq.cron_secret&select=valor"))[0]?.valor;
  if (!segredo || segredo !== cron) return new Response("proibido", { status: 403 });
  const r = await completar();
  return new Response(JSON.stringify({ ok: true, ...r, depuracao }), { headers: { "Content-Type": "application/json" } });
});
