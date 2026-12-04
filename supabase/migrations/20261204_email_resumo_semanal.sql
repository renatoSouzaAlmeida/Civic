-- Resumo semanal por e-mail (Resend): função civic-email, chamada aos domingos às 19h05 (Brasília = 22:05 UTC).
-- Segredos da função (painel do Supabase > Edge Functions > Secrets, nunca no repositório): RESEND_API_KEY, EMAIL_DESTINO e, opcional, EMAIL_REMETENTE.
select cron.schedule('civic-email-semanal', '5 22 * * 0', $$select public.civic_cron_chamar('civic-email', '{"acao":"semanal"}'::jsonb)$$);
