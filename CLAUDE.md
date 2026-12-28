# Instruções do projeto (Civic Launcher)

## Fluxo de entrega
- Ao concluir todas as tarefas, publique **diretamente na `main`** (sem Pull Request e sem pedir confirmação).

- **Toda entrega deve devolver os links do GitHub**: o do commit publicado na `main` e o da execução do build (Actions) onde o APK pode ser baixado (em Artifacts). Confirmar antes que o build passou.
- Toda entrega também deve trazer o **link de download para a multimídia**, que sempre aponta para a versão mais nova:
  `https://github.com/renatoSouzaAlmeida/Civic/releases/latest/download/Civic-Renatin.apk`
  (e o link curto dele, quando existir).

## Idioma
- Tudo em **português do Brasil**: respostas, mensagens de commit, documentação, comentários de código e textos da interface.

## Atualização automática do APK
- Toda nova versão na `main` deve gerar um APK atualizado (build no GitHub Actions publicando uma Release).
- O aplicativo deve **identificar a nova versão sozinho e baixá-la direto na multimídia**, sem depender de pendrive (só a primeira instalação é manual).
- O `versionCode` é o número da execução do CI (`-PversionCodeCI`), então toda publicação de código na `main` é uma versão nova e comparável. **Mudanças só em `docs/`, `supabase/` ou arquivos `.md` não disparam o build** (não geram versão nem atualização na multimídia); nesse caso a entrega devolve só o link do commit.
- As versões precisam ser assinadas com a **mesma chave**. A chave nunca vai para o repositório (público): fica nos segredos do GitHub (`CIVIC_KEYSTORE_BASE64`, `CIVIC_KEYSTORE_PASSWORD`, `CIVIC_KEY_ALIAS`, `CIVIC_KEY_PASSWORD`).

## Tamanho do aplicativo
- Priorizar um app **pequeno**, para facilitar o download (a multimídia tem internet limitada fora da garagem).
- Evitar dependências e recursos desnecessários ou não otimizados: imagens/animações pesadas, bibliotecas grandes, `material-icons-extended` inteiro (usar só os ícones necessários ou ícones próprios).
- Na versão de release, ativar minificação e remoção de recursos não usados (R8 / `shrinkResources`).

## Versão
- Formato **MAIOR.MENOR.PATCH** e **nenhuma parte passa de 99** (ao chegar em 99, a parte seguinte sobe: 0.3.99 → 0.4.0 … → 1.0.0). O CI calcula o nome a partir de `versao.properties` + número da execução; o `versionCode` continua sendo o número da execução.
- **Marco 1.0.0 (atingido em 21/11/2026, execução 134 do CI; todos os layouts ficam):** a versão ficava em **0.x** até o dono **decidir qual layout da tela do OBD permanece** (e terminar o backlog em `docs/BACKLOG.md`); só então sobe para **1.0.0**: em `versao.properties`, `MAIOR=1`, `MENOR=0`, `PATCH=0` e `RUN_BASE` = número da próxima execução do CI. Depois disso a contagem segue de 1.0.0.

## Supabase
- O sistema onde fica o dashboard se chama **Casa Tech** (escrever sempre assim, com espaço). O projeto Supabase dele tem o nome técnico **CasaTechRenatin** (`qdmsiwxfuzppaqqnljth`). Todas as execuções no Supabase (migrations, SQL, deploy de Edge Functions, simulação de dados) estão **autorizadas sem pedir permissão**.
- Registrar toda mudança de banco em `supabase/migrations/` e manter `docs/DASHBOARD-CASA-TECH.md` atualizado (é o documento que o usuário cola no chat da Casa Tech).

## Histórico de versões
- Todo novo pedido entra em `HistoricoVersoes` (`app/src/main/java/br/com/civic/launcher/ui/HistoricoVersoes.kt`, página em Config > Versões) como nova evolução, com o número da versão em que foi entregue (versão = 1.4.(execução do CI − 256)).
- Pedidos seguidos sobre o mesmo módulo e assunto se **consolidam num só item**: a faixa de versões cresce (ex.: 1.4.16 a 1.4.36) e o resumo é reescrito. Resumo curto, em português.

## Registros de erro
- O app contém os erros em vez de fechar e os grava em `civic_relatorios` (tipo `abertura_launcher`, `dados->>'evento'`): `erro contido …`, `falha anterior …`, `travamento da tela principal …`, `travamento anterior …`.
- **A cada pedido novo, antes de implementar, consulte esses registros recentes** (por exemplo, as últimas 24 h) e trate o que for novo, mesmo que o pedido seja outro.

