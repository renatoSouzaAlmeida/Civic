-- Visões de combustível (11/12/2026): ciclos tanque a tanque, ciclo atual (consumo, litros e autonomia), série diária e nível do tanque por hora.
-- Abastecimento válido = tanque cheio informado pelo dono OU detecção automática com salto de nível de pelo menos 30 pontos
-- (a detecção automática, sozinha, confunde balanço do combustível com abastecimento: 16 dos 17 registros eram falsos).

create or replace view public.civic_abastecimentos_validos with (security_invoker = true) as
select * from public.civic_abastecimentos
where tanque_cheio and (not coalesce(automatico, false) or coalesce(nivel_depois - nivel_antes, 0) >= 30);

-- Um ciclo = de um tanque cheio até o próximo. Consumo exato: km rodados / litros do abastecimento seguinte.
create or replace view public.civic_combustivel_ciclos with (security_invoker = true) as
with o as (
  select dispositivo, data, km, litros, valor_total, preco_litro,
    lead(data) over w as fim, lead(km) over w as km_fim, lead(litros) over w as litros_fim, lead(valor_total) over w as valor_fim
  from public.civic_abastecimentos_validos window w as (partition by dispositivo order by data)
)
select dispositivo, data as inicio, fim, km as km_ini, km_fim,
  km_fim - km as km_rodados, round(litros_fim::numeric, 1) as litros,
  round(((km_fim - km) / nullif(litros_fim, 0))::numeric, 2) as consumo_km_l,
  round((litros_fim / nullif(km_fim - km, 0) * 100)::numeric, 1) as litros_100km,
  valor_fim as custo, round((valor_fim / nullif(km_fim - km, 0))::numeric, 3) as custo_por_km,
  round(extract(epoch from fim - data) / 86400.0, 1) as dias,
  -- ciclo só é confiável com km plausível (o km do abastecimento vem do app até o dono informar o do painel)
  (km_fim - km between 50 and 900 and (km_fim - km) / nullif(litros_fim, 0) between 4 and 20) as confiavel
from o where fim is not null;

-- Ciclo atual: do último tanque cheio até agora.
create or replace view public.civic_combustivel_atual with (security_invoker = true) as
with u as (
  select distinct on (dispositivo) dispositivo, data, km, litros from public.civic_abastecimentos_validos order by dispositivo, data desc
), k as (
  select distinct on (dispositivo) dispositivo, km, em from public.civic_km_leituras order by dispositivo, em desc
), cheio as (
  select u.dispositivo, coalesce(max(e.nivel_combustivel), 100) as pct
  from u left join public.civic_estados e on e.dispositivo = u.dispositivo and e.registrado_em between u.data and u.data + interval '24 hours' and e.nivel_combustivel is not null
  group by u.dispositivo
), atual as (
  select u.dispositivo, coalesce(
    (select percentile_cont(0.5) within group (order by nivel_combustivel) from public.civic_estados e where e.dispositivo = u.dispositivo and e.nivel_combustivel is not null and e.registrado_em > now() - interval '6 hours'),
    (select nivel_combustivel from public.civic_estados e where e.dispositivo = u.dispositivo and e.nivel_combustivel is not null order by registrado_em desc limit 1)) as pct
  from u
), v as (
  select u.dispositivo, count(*) as viagens, coalesce(sum(t.distancia_km), 0) as km,
    sum(t.distancia_km) filter (where t.consumo_km_l > 0) / nullif(sum(t.distancia_km / nullif(t.consumo_km_l, 0)) filter (where t.consumo_km_l > 0), 0) as kml_obd
  from u join public.civic_viagens t on t.dispositivo = u.dispositivo and t.inicio >= u.data and not t.removida and not coalesce(t.simulado, false) group by u.dispositivo
), cap as (
  select dispositivo, coalesce(nullif((valores_app->>'capacidade_tanque')::numeric, 0), 50) as l from public.civic_configuracao
), base as (
  select u.dispositivo, u.data as abastecimento_em, u.litros as abastecimento_litros, u.km as abastecimento_km,
    k.km as km_atual, k.em as km_atual_em, k.km - u.km as km_rodados,
    round(coalesce(v.km, 0)::numeric, 1) as km_viagens, coalesce(v.viagens, 0) as viagens,
    cheio.pct as tanque_cheio_ref_pct, round(a.pct) as tanque_atual_pct, coalesce(cap.l, 50) as capacidade_l, round(v.kml_obd::numeric, 2) as consumo_obd_km_l,
    greatest(cheio.pct - a.pct, 0) / nullif(cheio.pct, 0) * coalesce(cap.l, 50) as l_cal,
    greatest(cheio.pct - a.pct, 0) / 100.0 * coalesce(cap.l, 50) as l_nom,
    a.pct / nullif(cheio.pct, 0) * coalesce(cap.l, 50) as l_rest,
    extract(epoch from now() - u.data) / 86400.0 as dias
  from u left join k on k.dispositivo = u.dispositivo left join cheio on cheio.dispositivo = u.dispositivo left join atual a on a.dispositivo = u.dispositivo
  left join v on v.dispositivo = u.dispositivo left join cap on cap.dispositivo = u.dispositivo
)
select dispositivo, abastecimento_em, round(abastecimento_litros::numeric, 1) as abastecimento_litros, abastecimento_km, km_atual, km_atual_em, km_rodados, km_viagens, viagens,
  round(km_viagens / nullif(km_rodados, 0) * 100) as cobertura_viagens_pct,
  tanque_cheio_ref_pct, tanque_atual_pct, capacidade_l,
  round(l_cal::numeric, 1) as litros_consumidos, round(l_nom::numeric, 1) as litros_consumidos_nominal,
  round((km_rodados / nullif(l_cal, 0))::numeric, 2) as consumo_km_l,
  round((km_rodados / nullif(l_nom, 0))::numeric, 2) as consumo_km_l_nominal,
  consumo_obd_km_l,
  round(l_rest::numeric, 1) as litros_restantes,
  round((l_rest * coalesce(km_rodados / nullif(l_cal, 0), consumo_obd_km_l))::numeric) as autonomia_km,
  round(dias::numeric, 1) as dias_desde_abastecimento,
  round((km_rodados / nullif(dias, 0))::numeric, 1) as km_por_dia,
  round((l_rest * coalesce(km_rodados / nullif(l_cal, 0), consumo_obd_km_l) / nullif(km_rodados / nullif(dias, 0), 0))::numeric, 1) as dias_restantes
from base;

-- Série diária (últimos 90 dias): km, consumo medido pelo OBD, nível do tanque e abastecimentos do dia.
create or replace view public.civic_combustivel_diario with (security_invoker = true) as
with d as (
  select dispositivo, (inicio at time zone 'America/Sao_Paulo')::date as dia, count(*) as viagens, sum(distancia_km) as km,
    sum(distancia_km) filter (where consumo_km_l > 0) / nullif(sum(distancia_km / nullif(consumo_km_l, 0)) filter (where consumo_km_l > 0), 0) as kml
  from public.civic_viagens where not removida and not coalesce(simulado, false) and inicio > now() - interval '90 days' group by 1, 2
), n as (
  select dispositivo, (registrado_em at time zone 'America/Sao_Paulo')::date as dia, min(nivel_combustivel) as nivel_min, max(nivel_combustivel) as nivel_max,
    (array_agg(nivel_combustivel order by registrado_em desc))[1] as nivel_fim
  from public.civic_estados where nivel_combustivel is not null and registrado_em > now() - interval '90 days' group by 1, 2
), a as (
  select dispositivo, (data at time zone 'America/Sao_Paulo')::date as dia, sum(litros) as litros from public.civic_abastecimentos_validos group by 1, 2
)
select coalesce(d.dispositivo, n.dispositivo, a.dispositivo) as dispositivo, coalesce(d.dia, n.dia, a.dia) as dia,
  coalesce(d.viagens, 0) as viagens, round(coalesce(d.km, 0)::numeric, 1) as km, round(d.kml::numeric, 1) as consumo_obd_km_l,
  round((d.km / nullif(d.kml, 0))::numeric, 1) as litros_estimados,
  n.nivel_min, n.nivel_max, n.nivel_fim, round(a.litros::numeric, 1) as abastecido_litros
from d full join n on n.dispositivo = d.dispositivo and n.dia = d.dia full join a on a.dispositivo = coalesce(d.dispositivo, n.dispositivo) and a.dia = coalesce(d.dia, n.dia);

-- Nível do tanque por hora (mediana, tira o balanço do combustível) nos últimos 30 dias: gráfico "tanque ao longo do tempo".
create or replace view public.civic_combustivel_nivel with (security_invoker = true) as
select dispositivo, date_trunc('hour', registrado_em) as hora, round((percentile_cont(0.5) within group (order by nivel_combustivel))::numeric) as nivel_pct, count(*) as leituras
from public.civic_estados where nivel_combustivel is not null and registrado_em > now() - interval '30 days' group by 1, 2;

grant select on public.civic_abastecimentos_validos, public.civic_combustivel_ciclos, public.civic_combustivel_atual, public.civic_combustivel_diario, public.civic_combustivel_nivel to anon, authenticated;
