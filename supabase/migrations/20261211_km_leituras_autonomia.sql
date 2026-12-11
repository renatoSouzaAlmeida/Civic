-- Km informado pelo dono (botão/modal diário do app) e autonomia estimada para a tela do veículo na Casa Tech.
create table if not exists public.civic_km_leituras (
  id bigserial primary key,
  dispositivo text not null,
  km integer not null check (km > 0),
  em timestamptz not null default now(),
  origem text not null default 'app',
  unique (dispositivo, em)
);
create index if not exists civic_km_leituras_disp_em on public.civic_km_leituras (dispositivo, em desc);
alter table public.civic_km_leituras enable row level security;
create policy civic_km_app on public.civic_km_leituras for all to anon using (dispositivo = civic_token()) with check (dispositivo = civic_token());
create policy civic_km_dash on public.civic_km_leituras for all to authenticated using (dispositivo in (select civic_meus_dispositivos())) with check (dispositivo in (select civic_meus_dispositivos()));
grant select, insert, update, delete on public.civic_km_leituras to anon, authenticated;
grant usage, select on sequence public.civic_km_leituras_id_seq to anon, authenticated;

-- Autonomia: última leitura de km + o que as viagens andaram depois; combustível no tanque (%) x capacidade; consumo médio real.
create or replace view public.civic_autonomia with (security_invoker = true) as
with ult as (
  select distinct on (dispositivo) dispositivo, km, em from public.civic_km_leituras order by dispositivo, em desc
), est as (
  select distinct on (dispositivo) dispositivo, nivel_combustivel, registrado_em from public.civic_estados where nivel_combustivel is not null order by dispositivo, registrado_em desc
), cons as (
  select dispositivo, round((sum(distancia_km) / nullif(sum(distancia_km / nullif(consumo_km_l, 0)), 0))::numeric, 1) as consumo_km_l
  from (select * from public.civic_viagens where not removida and not coalesce(simulado, false) and consumo_km_l > 0 and distancia_km >= 3 order by inicio desc limit 40) t group by dispositivo
), cap as (
  select dispositivo, coalesce(nullif((valores_app->>'capacidade_tanque')::numeric, 0), 50) as capacidade_l from public.civic_configuracao
)
select u.dispositivo,
  u.km as km_informado, u.em as km_informado_em,
  u.km + coalesce((select round(sum(v.distancia_km)) from public.civic_viagens v where v.dispositivo = u.dispositivo and not v.removida and v.inicio > u.em), 0)::int as km_estimado,
  (now() - u.em) > interval '36 hours' as km_desatualizado,
  e.nivel_combustivel as tanque_pct, e.registrado_em as tanque_em,
  coalesce(c.capacidade_l, 50) as capacidade_l,
  round(e.nivel_combustivel / 100.0 * coalesce(c.capacidade_l, 50), 1) as litros_no_tanque,
  cs.consumo_km_l,
  round(e.nivel_combustivel / 100.0 * coalesce(c.capacidade_l, 50) * coalesce(cs.consumo_km_l, 10)) as autonomia_km,
  cs.consumo_km_l is null as consumo_estimado
from ult u
left join est e on e.dispositivo = u.dispositivo
left join cons cs on cs.dispositivo = u.dispositivo
left join cap c on c.dispositivo = u.dispositivo;
