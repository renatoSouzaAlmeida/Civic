-- Viagens completas para a Casa Tech: nome do lugar de origem/destino, controle da geocodificação em segundo plano
-- e a view civic_viagens_detalhe (origem, destino, tempo, combustível, perfil de condução e dados da direção já calculados).

alter table public.civic_viagens
  add column if not exists local_ini text,           -- nome do lugar de saída (ex.: "Escola Anchieta"), quando o OpenStreetMap conhece
  add column if not exists local_fim text,
  add column if not exists geocodificada_em timestamptz,
  add column if not exists geocod_tentativas int not null default 0;

create index if not exists civic_viagens_pend_geocod on public.civic_viagens (inicio desc)
  where geocodificada_em is null and lat_ini is not null;

create or replace view public.civic_viagens_detalhe with (security_invoker = true) as
with base as (
  select v.*,
    nullif(v.sinais->>'tanque_inicio_pct','')::numeric as tanque_inicio_pct,
    nullif(v.sinais->>'tanque_fim_pct','')::numeric as tanque_fim_pct,
    coalesce(nullif((c.valores_app->>'capacidade_tanque')::numeric, 0), 50) as capacidade_l
  from public.civic_viagens v
  left join public.civic_configuracao c on c.dispositivo = v.dispositivo
  where not v.removida
)
select
  id, dispositivo, inicio, fim, simulado,
  -- origem e destino
  local_ini as origem_nome, endereco_ini as origem_endereco,
  coalesce(nullif(concat_ws(' · ', local_ini, endereco_ini), ''), case when lat_ini is not null then round(lat_ini::numeric, 5) || ', ' || round(lon_ini::numeric, 5) end) as origem,
  lat_ini, lon_ini,
  local_fim as destino_nome, endereco_fim as destino_endereco,
  coalesce(nullif(concat_ws(' · ', local_fim, endereco_fim), ''), case when lat_fim is not null then round(lat_fim::numeric, 5) || ', ' || round(lon_fim::numeric, 5) end) as destino,
  lat_fim, lon_fim,
  -- tempo e distância
  duracao_s, em_movimento_s, greatest(duracao_s - coalesce(em_movimento_s, 0), 0) as parado_s, coalesce(marcha_lenta_s, 0) as marcha_lenta_s,
  (duracao_s > 6 * 3600 and coalesce(em_movimento_s, 0) < duracao_s * 0.2) as duracao_suspeita,
  distancia_km, vel_media, vel_max,
  -- combustível
  consumo_km_l, tanque_inicio_pct, tanque_fim_pct,
  round(distancia_km / nullif(consumo_km_l, 0), 2) as litros_pelo_consumo,
  -- o nível do tanque oscila (balanço do combustível): em viagem curta (< 3 km) ele não é confiável e não entra
  case when distancia_km >= 3 then round(greatest(tanque_inicio_pct - tanque_fim_pct, 0) / 100 * capacidade_l, 2) end as litros_pelo_tanque,
  coalesce(round(distancia_km / nullif(consumo_km_l, 0), 2), case when distancia_km >= 3 then round(greatest(tanque_inicio_pct - tanque_fim_pct, 0) / 100 * capacidade_l, 2) end) as combustivel_litros,
  case when consumo_km_l is not null then 'consumo' when tanque_inicio_pct is not null and distancia_km >= 3 then 'tanque' end as combustivel_fonte,
  -- modo (perfil) de direção
  nota,
  case when nota is null then null when nota >= 80 then 'Tranquila' when nota >= 60 then 'Moderada' when nota >= 40 then 'Esportiva' else 'Agressiva' end as perfil_conducao,
  -- dados da direção
  rpm_max, rpm_alto, frenagens, aceleracoes, excessos, excesso_max_kmh, excesso_s,
  round(frenagens / nullif(distancia_km, 0) * 100, 1) as frenagens_100km,
  round(aceleracoes / nullif(distancia_km, 0) * 100, 1) as aceleracoes_100km,
  nullif(sinais->>'econ_s','')::int as eco_s,
  nullif(sinais->>'sem_cinto_s','')::int as sem_cinto_s,
  nullif(sinais->>'freio_s','')::int as freio_s,
  nullif(sinais->>'acelerador_medio_pct','')::numeric as acelerador_medio_pct,
  nullif(sinais->>'acelerador_max_pct','')::numeric as acelerador_max_pct,
  nullif(sinais->>'carga_media_pct','')::numeric as carga_media_pct,
  nullif(sinais->>'temp_motor_max','')::numeric as temp_motor_max,
  nullif(sinais->>'trocas_marcha','')::int as trocas_marcha,
  nullif(sinais->>'setas_esquerda','')::int as setas_esquerda,
  nullif(sinais->>'setas_direita','')::int as setas_direita,
  nullif(sinais->>'tensao_min_ligado','')::numeric as tensao_min_ligado,
  jsonb_array_length(coalesce(eventos, '[]'::jsonb)) as qtd_eventos,
  eventos, serie, sinais,
  fonte, versao_app, observacao, geocodificada_em
from base;

grant select on public.civic_viagens_detalhe to authenticated, service_role;
-- O agendamento 'civic-enderecos-viagens' foi removido (10/12/2026): o Nominatim recusa os IPs da nuvem (403).
