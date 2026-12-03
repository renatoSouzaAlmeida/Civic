-- Dados que só existiam no aparelho e agora chegam à Casa Tech (itens B1 a B4 de docs/CASA-TECH-EVOLUCAO.md).
--  B1  civic_partidas: cada partida (repouso, mínima no arranque, carga do alternador) + achados em civic_estados.eletrica
--  B2  civic_estados.saude: mapa de saúde (subsistema, estado, observado, fonte, confiança)
--  B3  civic_estados.qualidade: fonte, idade e estado de cada leitura do OBD + leituras impossíveis descartadas
--  B4  civic_status.sincronizacao: fila pendente, falhas seguidas e último envio
alter table public.civic_estados
  add column if not exists saude jsonb,
  add column if not exists qualidade jsonb,
  add column if not exists eletrica jsonb;
alter table public.civic_status add column if not exists sincronizacao jsonb;

create table if not exists public.civic_partidas (
  id bigint generated always as identity primary key,
  dispositivo text not null references public.civic_dispositivos(token) on delete cascade,
  partida_em timestamptz not null,
  repouso numeric(4,1) not null,
  minima numeric(4,1) not null,
  carga numeric(4,1),
  avaliacao text,
  criado_em timestamptz not null default now(),
  unique (dispositivo, partida_em)
);
create index if not exists civic_partidas_disp_idx on public.civic_partidas (dispositivo, partida_em desc);
alter table public.civic_partidas enable row level security;
create policy civic_partidas_inserir on public.civic_partidas for insert to anon with check (dispositivo = public.civic_token());
create policy civic_partidas_atualizar on public.civic_partidas for update to anon using (dispositivo = public.civic_token()) with check (dispositivo = public.civic_token());
create policy civic_partidas_ler on public.civic_partidas for select to anon using (dispositivo = public.civic_token());
create policy civic_dash_partidas on public.civic_partidas for select to authenticated using (dispositivo in (select public.civic_meus_dispositivos()));
revoke delete on public.civic_partidas from anon, authenticated;
comment on table public.civic_partidas is 'Partidas do motor: tensão em repouso, menor tensão no arranque e carga do alternador 20 s depois (sem demonstração).';
comment on column public.civic_estados.saude is 'Mapa de saúde do veículo: [{nome, nivel, observado, fonte, confianca, idade}]. Indício, não diagnóstico.';
comment on column public.civic_estados.qualidade is 'Qualidade dos dados do OBD: {leituras:[{campo, valor, unidade, fonte, estado, idade_s}], descartadas:{campo:n}}.';
comment on column public.civic_estados.eletrica is 'Análise de carga elétrica: {partidas, achados:[{titulo, texto, nivel}]}.';
comment on column public.civic_status.sincronizacao is 'Estado da sincronização do aparelho: {fila:{rotulo:n}, falhas, ultimo_ok_s}.';
