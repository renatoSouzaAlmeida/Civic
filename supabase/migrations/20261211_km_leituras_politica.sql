-- 11/12/2026: a política civic_km_leituras_dash (role public, inclui anon) chamava civic_meus_dispositivos(), que o anon não executa:
-- toda gravação do launcher falhava com 42501 "permission denied for function civic_meus_dispositivos". A civic_km_dash (authenticated) já cobre a Casa Tech.
drop policy if exists civic_km_leituras_dash on public.civic_km_leituras;
