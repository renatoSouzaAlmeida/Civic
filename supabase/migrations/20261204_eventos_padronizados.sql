-- Camada de eventos (conclusão): tipo padronizado, confiança, estado de sincronização e identificador estável em todos os eventos.
-- Tipos padronizados (tipo_padrao): geofence_enter/exit, overspeed_started, obd_disconnected, sos_triggered/cancelled/test, collision_suspected,
-- harsh_braking, harsh_acceleration, high_rpm, parking_started, trip_started, trip_summary, engine_on/off, headunit_on/off, blackbox_saved,
-- engine_alert, battery_alert, dtc_cleared, freeze_frame_saved, maintenance_due, unusual_use, unknown_place, simulation, test...

-- Avisos (civic_eventos)
alter table public.civic_eventos
  add column if not exists tipo_padrao text,
  add column if not exists confianca text check (confianca in ('alta','media','baixa')),
  add column if not exists sync_status text not null default 'synced' check (sync_status in ('pending','synced','failed')),
  add column if not exists via_fila boolean not null default false,
  add column if not exists atraso_s integer;
comment on column public.civic_eventos.tipo_padrao is 'Tipo padronizado do evento (ex.: geofence_enter, sos_triggered). O campo tipo guarda o rótulo antigo do app.';
comment on column public.civic_eventos.confianca is 'alta = medição direta ou ação do motorista; media = regra sobre medição ou sinal indireto; baixa = estimativa, simulação ou teste.';
comment on column public.civic_eventos.sync_status is 'Na nuvem é sempre synced (pending e failed existem só no aparelho: fila sem internet e descarte depois de 48 h).';
comment on column public.civic_eventos.via_fila is 'true quando o aviso ficou na fila do aparelho (sem internet) e subiu depois.';
comment on column public.civic_eventos.atraso_s is 'Segundos entre ocorreu_em (aparelho) e a chegada à nuvem; nulo se menor que 30 s.';
create index if not exists civic_eventos_tipo_padrao_idx on public.civic_eventos (dispositivo, tipo_padrao, criado_em desc);

-- Ignição
alter table public.civic_ignicao
  add column if not exists event_id uuid,
  add column if not exists tipo_padrao text,
  add column if not exists fonte text,
  add column if not exists confianca text check (confianca in ('alta','media','baixa'));
create unique index if not exists civic_ignicao_event_id_uq on public.civic_ignicao (dispositivo, event_id);
comment on column public.civic_ignicao.event_id is 'UUID estável (derivado de aparelho, tipo e hora): o mesmo evento reenviado tem o mesmo id.';

-- Caixa-preta (o id já é o event_id do evento)
alter table public.civic_caixa_preta
  add column if not exists tipo_padrao text,
  add column if not exists fonte text,
  add column if not exists confianca text check (confianca in ('alta','media','baixa'));
comment on column public.civic_caixa_preta.id is 'Identificador do evento (UUID gerado no aparelho).';

comment on column public.civic_viagens.eventos is 'Linha do tempo da viagem: [{id (UUID estável), em (ISO UTC), tipo, tipo_padrao, fonte, confianca, texto}], em ordem de hora. Viagens antigas não têm id, tipo_padrao, fonte e confianca.';
