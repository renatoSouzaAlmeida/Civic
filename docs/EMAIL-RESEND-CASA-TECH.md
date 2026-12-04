# Enviar e-mail pelo Resend (módulo do veículo na Casa Tech)

Este documento explica como o módulo do veículo na **Casa Tech** pode enviar e-mails manualmente, sempre que precisar, reaproveitando o que o Civic Renatin já usa (Supabase + Resend).

## Como funciona hoje

- O envio é feito pela Edge Function **`civic-email`** (projeto Supabase `CasaTechRenatin`, `qdmsiwxfuzppaqqnljth`).
- Ela fala com a API do **Resend** e entrega no e-mail guardado no segredo `EMAIL_DESTINO`.
- Segredos da função (Supabase > Edge Functions > Secrets):

| Segredo | Para quê |
|---|---|
| `RESEND_API_KEY` | Chave da API do Resend (obrigatória) |
| `EMAIL_DESTINO` | E-mail que recebe (obrigatório) |
| `EMAIL_REMETENTE` | Remetente (opcional; padrão `Civic Renatin <onboarding@resend.dev>`) |
| `APP_URL` | Endereço do botão "Abrir resumo completo" (opcional) |

- **Remetente de teste:** `onboarding@resend.dev` só entrega no e-mail dono da conta do Resend. Para enviar a outras pessoas, é preciso verificar um domínio no Resend e definir `EMAIL_REMETENTE` com um endereço desse domínio.
- A função só aceita chamadas com o cabeçalho **`x-civic-cron`** igual ao valor da chave `cron_secret` da tabela `civic_config`. Esse valor é secreto: nunca vai para o navegador nem para o app; só a Casa Tech no **servidor** (rota de API) ou o SQL do Supabase usam.

## O que a função envia

| Ação | Corpo (JSON) | Resultado |
|---|---|---|
| `semanal` | `{"acao":"semanal","dias":7,"testar":true}` | Resumo dos últimos `dias` (1 a 31, padrão 7) em **um único e-mail** com todos os aparelhos: distância, viagens (timeline por dia), condução, combustível e saúde. Sem viagens no período, não envia. |
| `critico` | `{"acao":"critico","tipo":"sos","mensagem":"...","teste":true,"ocorreu_em":1764850000000}` | Alerta no visual do resumo. `tipo`: `sos` (SOS acionado), `colisao` (Possível colisão) ou qualquer outro (Alerta crítico do motor). Se a mensagem tiver o link `https://maps.google.com/?q=lat,lon`, vira o botão "Abrir no mapa". `teste:true` coloca a faixa "e-mail de TESTE". |

Resposta: `{"enviado":true,"emails":1,"viagens":44}` (semanal) ou `{"ok":true}` (crítico); em erro, vem o campo `erro`.

## Opção 1: botão "Enviar resumo agora" na Casa Tech (recomendado)

Crie uma **rota de servidor** (não chame do navegador) e um botão no módulo do veículo que chama essa rota.

Variáveis de ambiente da Casa Tech (Vercel), só no servidor: `CIVIC_EMAIL_URL` (`https://qdmsiwxfuzppaqqnljth.supabase.co/functions/v1/civic-email`) e `CIVIC_CRON_SECRET` (o valor de `cron_secret`; consulte no Supabase com `select valor from civic_config where chave='cron_secret'`).

```ts
// app/api/veiculo/email/route.ts  (exemplo; ajuste ao padrão da Casa Tech e proteja com a sua autenticação)
export async function POST(req: Request) {
  const { acao = "semanal", dias = 7 } = await req.json().catch(() => ({}));
  const r = await fetch(process.env.CIVIC_EMAIL_URL!, {
    method: "POST",
    headers: { "x-civic-cron": process.env.CIVIC_CRON_SECRET!, "Content-Type": "application/json" },
    body: JSON.stringify({ acao, dias, teste: true }),
  });
  return new Response(await r.text(), { status: r.status, headers: { "Content-Type": "application/json" } });
}
```

No botão: `fetch("/api/veiculo/email", { method: "POST", body: JSON.stringify({ acao: "semanal", dias: 7 }) })` e mostre `enviado` / `erro` na tela. Importante: só deixe usuário logado e autorizado chamar essa rota.

## Opção 2: pelo SQL do Supabase (sem código)

No SQL Editor do projeto:

```sql
-- resumo semanal agora
select public.civic_cron_chamar('civic-email', '{"acao":"semanal"}'::jsonb);

-- resumo dos últimos 14 dias
select public.civic_cron_chamar('civic-email', '{"acao":"semanal","dias":14}'::jsonb);

-- alerta de teste
select public.civic_cron_chamar('civic-email', '{"acao":"critico","tipo":"sos","teste":true,"mensagem":"🚗 Civic Renatin\n🆘 SOS acionado (TESTE)\n🗺️ https://maps.google.com/?q=-23.5614,-46.6559"}'::jsonb);
```

A função `civic_cron_chamar` já coloca o cabeçalho `x-civic-cron`. O retorno é só o número da requisição; o resultado aparece em Edge Functions > `civic-email` > Logs ("resumo semanal: …" / "alerta crítico: …"), com 30 a 60 s de atraso.

## Opção 3: e-mail livre (texto/HTML próprio) direto no Resend

Para um e-mail avulso que não seja o resumo nem um alerta, a Casa Tech pode chamar o Resend no servidor com a mesma chave (guarde `RESEND_API_KEY` como variável de servidor da Casa Tech; nunca no navegador):

```ts
await fetch("https://api.resend.com/emails", {
  method: "POST",
  headers: { Authorization: `Bearer ${process.env.RESEND_API_KEY}`, "Content-Type": "application/json" },
  body: JSON.stringify({
    from: "Civic Renatin <onboarding@resend.dev>",
    to: ["seu-email@exemplo.com"],   // com o remetente de teste, só o e-mail dono da conta
    subject: "Assunto",
    html: "<p>Conteúdo</p>",
  }),
});
```

## Botão no launcher

A tela inicial do launcher tem o botão **Enviar relatório** (ícone de envelope). Ele chama a `civic-notificar` (ação `relatorio`, com o token do aparelho), que dispara o resumo semanal por e-mail (`civic-email`) e envia o mesmo resumo em texto ao **Telegram** (se o aparelho estiver vinculado). Períodos: últimos 7 ou 30 dias. A resposta traz `email`, `telegram`, `vinculado`, `viagens`, `motivo` e `erro_email`.

## Envio automático

- **Resumo semanal:** todo domingo às 19h05 (Brasília), pelo agendamento `civic-email-semanal` (pg_cron).
- **Alertas críticos:** na hora, junto com o Telegram, para SOS, possível colisão e alerta crítico do motor (simulações e SOS cancelado não enviam). A `civic-notificar` chama a `civic-email`.

## Problemas comuns

- `RESEND_API_KEY ou EMAIL_DESTINO não configurados`: faltou criar o segredo na função (Supabase > Edge Functions > Secrets).
- `Resend HTTP 403`/`422` com `onboarding@resend.dev`: o destino não é o e-mail dono da conta do Resend; verifique um domínio e ajuste `EMAIL_REMETENTE`.
- `proibido` (403 da função): cabeçalho `x-civic-cron` ausente ou diferente do `cron_secret`.
- Resposta `sem viagens na semana`: não há viagem real no período (simulações ficam de fora); aumente `dias`.
- Chegou em "Spam": marque como não spam; com domínio próprio verificado isso melhora.
