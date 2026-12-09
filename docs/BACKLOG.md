# Backlog — Civic Renatin

> **Marco 1.0.0 atingido em 21/11/2026.** Regra original: depois da escolha do layout da tela do OBD e quando todos os itens abaixo estiverem concluídos, a versão do app sobe para 1.0.0 (ver `versao.properties` e CLAUDE.md). Nenhuma parte da versão passa de 99.

Itens combinados e ainda não feitos. Ao concluir um item, remova daqui (ou marque como feito).

## OBD
- [x] **Tela de falhas (DTC) no OBD** — listar os códigos de falha lidos pelo adaptador (modo 03),
  com descrição em português, luz de injeção (MIL) acesa ou não e opção de apagar os códigos (modo 04),
  com confirmação. Acessível a partir da tela do OBD.

- [x] **Combustível** (validado no carro em 21/11/2026) — lê os PIDs suportados (0100/0120/0140); nível do tanque
  pelo PID 012F se o carro informar; consumo médio e instantâneo pela vazão de ar (MAF 0110) ou, sem MAF, estimado
  pelo MAP (010B) + temperatura do ar + rpm. Estimativa com gasolina brasileira (~13,2:1); etanol puro e aceleração
  forte podem desviar. Se o Civic/Fit não informar esses PIDs, os campos ficam em "—" e o item pode ser descontinuado.

- [x] **Luzes-espia reais pelo CAN** (pronto, experimental) — Config. > "Luzes-espia pelo CAN": captura guiada com o
  modo monitor do ELM327 (ATMA), com a luz apagada e acesa, mostra os bits que mudaram e grava a regra por luz.
  Depois o app lê essas regras sozinho. Se a tomada OBD do carro não deixar passar os quadros da carroceria,
  a captura volta vazia e o recurso pode ser descontinuado.

## Funcionalidades de especialista (ordem de prioridade)
1. [x] **Alertas inteligentes** (sobre qualquer tela): motor frio (< 70 °C) com giro alto (> 3.000 rpm);
   superaquecimento (> 105 °C); alternador sem carga (< 13,2 V com motor ligado); bateria fraca (< 12,2 V desligado).
2. [x] **Tela de falhas (DTC)** — ver item acima, em OBD.
3. [x] **Registro de abastecimentos** — consumo real (tanque cheio a tanque cheio), gasto no mês, custo por km.
4. [x] **Etanol ou gasolina?** — com a proporção do consumo real deste carro (ou 70%).
5. [x] **Computador de bordo** — viagem atual (distância, tempo, média, máxima, consumo e custo) e histórico de viagens.
6. [x] **Odômetro do app** — km informado + distância somada pela velocidade (o Civic 2012 não informa o odômetro no OBD).
   Hoje o km vem do último abastecimento ou do valor digitado na tela de manutenção.
7. [x] **Lembretes de manutenção** — plano padrão do Civic G9 1.8 (óleo, filtros, rodízio, alinhamento, fluido de freio,
   pastilhas, arrefecimento, velas, ATF), vence pelo que chegar primeiro (km ou tempo); histórico do último feito.
8. [x] **Notificações no celular + Supabase** — sincronizar abastecimentos, manutenção e alertas numa base Supabase e
   avisar no celular (manutenção vencendo, alertas do motor, falhas DTC).
9. [x] **Saúde da bateria na partida** — queda de tensão ao dar partida (< 9,6 V = bateria no fim).
10. [x] **Correção de combustível (fuel trims)** — STFT/LTFT altos e persistentes indicam entrada falsa de ar, sonda ou bico.
11. [x] **Volume automático pela velocidade** — compensa o ruído da estrada.
12. [x] **Rotina diária** — sugestões de destino por período, local e dias da semana (Config.), com faixa "Ir agora".
    Também retoma o Spotify de onde parou quando o motor liga (Config. > Música ao ligar o carro).
13. [x] **"Onde parei o carro"** — salva o ponto de GPS ao desligar.

## Propostas de engenharia (por área)
Decididas em conversa. O bloqueio de telas em movimento foi retirado da lista por decisão do dono.

### Segurança e direção (primeira leva — validada no carro em 21/11/2026)
- [x] **Alertas falados** — voz em português para alertas de aviso e críticos (superaquecimento, alternador, falha, fadiga). Liga/desliga em Config. > Segurança.
- [x] **Fadiga** — 2 h sem pausa de 15 min, ou dirigindo de madrugada (0h–5h por 30 min): faixa + voz + Telegram.
- [x] **Frenagem e aceleração bruscas** — contadas pela variação da velocidade do OBD; nota de condução 0–100 no resumo da viagem (Telegram).
- [x] **Possível colisão** — queda de 30 km/h ou mais em até 3 s (partindo de 35+) seguida do motor apagando: contagem de 30 s com "Estou bem"; sem resposta, manda aviso e localização ao Telegram. Botão de teste (10 s) em Config.
- [x] **Movimento suspeito** — partida do motor em horário em que o carro nunca é usado (aprende com as últimas 60 partidas) e "Vigia total" opcional (toda partida avisa).

### OBD (engenharia do motor) — validado no carro em 21/11/2026 (ver docs/VALIDACAO.md)
- [x] **Monitores de prontidão** (modo 01, PID 01) — mostra quantos monitores de emissões estão prontos e quais faltam (aparece em Config. > Status do app). O aviso de "códigos apagados" também foi feito (PID 0131).
- [x] **Freeze frame** — validado no carro em 21/11/2026: guardado automaticamente quando surge um código novo (modo 02), com aviso no Telegram; lista em OBD > Falhas.
- [x] **Saúde do termostato** — validado no carro em 21/11/2026: mede sozinho o tempo até 80 °C em partidas a frio (até 45 °C); avisa se demorar mais de 1,6x o normal ou não chegar a 80 °C em 25 min.
- [x] **Sondas lambda e catalisador** — validado no carro em 21/11/2026: botão "Testar catalisador (45 s)" em OBD > Falhas; compara a oscilação da sonda de antes e de depois (usa 0114 ou 0124 e 0115).
- [x] **Dreno de bateria** — validado no carro em 21/11/2026: compara a tensão ao desligar (1 h depois) com a da próxima partida; avisa se a queda passar de 20 mV/h ou se estiver abaixo de 12,2 V depois de 6 h parado.
- [x] **Marcha lenta irregular** — validado no carro em 21/11/2026: mede sozinha com o carro parado e quente (desvio acima de 45 rpm ou faixa acima de 180 rpm, 3 vezes seguidas avisa). Modo 06 em botão, com resultado bruto por teste.
- [x] **Temperatura do fluido do câmbio** — validado no carro em 21/11/2026: PID personalizado (cabeçalho, comando, bytes, multiplicador e deslocamento) em OBD > Falhas; alerta a partir de 110 °C. Depende de descobrir o PID certo do Civic.

### Integrações e notificações
- [x] **Comandos no bot do Telegram** — validado no carro em 21/11/2026: /onde, /status, /bateria, /consumo, /manutencao e /ajuda, respondendo com dados do Supabase (função civic-bot). Só responde a chats vinculados.
- [x] **Resumo semanal no Telegram** — validado no carro em 21/11/2026: automático aos domingos às 19h (pg_cron) e sob demanda com /resumo.
- [x] **Chuva onde o carro está parado** — validado no carro em 21/11/2026: checagem a cada 20 min na nuvem (pg_cron + Open-Meteo); um aviso por vaga.
- [x] **Preço da ANP** — validado no carro em 21/11/2026: planilha semanal da ANP lida todo dia às 11h (nuvem); aparece em Veículo > "Etanol ou gasolina?".

### Interface e usabilidade
- [x] **Tela "Status do app"** — em Config., no topo: OBD, nível do tanque e MAF suportados, monitores de emissões, GPS, localização o tempo todo, nuvem, Telegram, Vigia, painel, Spotify, Bluetooth e voz, com botão para corrigir cada permissão.
- [x] **Modo HUD** — validado no carro em 21/11/2026: velocímetro da barra do topo ou Config. > Segurança; espelhado por padrão.
- [x] **Comando de voz curto** — validado no carro em 21/11/2026: microfone da barra do topo; depende de reconhecimento de voz no aparelho.

## Layout da tela do OBD (decidido)
- [x] **Decidido: todos os layouts ficam** (Esportivo, Cockpit e Modular), escolhidos pelo botão "Layout". Proposta original: **Comparar 3 propostas novas com a atual** — OBD > botão "Layout": Esportivo (o atual), Cockpit e Modular (só o corpo das imagens; sem cabeçalho nem menu). Órbitas foi descartado.
  Testar com a demonstração do OBD e escolher quais ficam; as demais serão removidas. A versão segue 0.x até essa decisão.

## Layout da Tela Início (decidido)
- [x] **Decidido: todos os layouts ficam** (Padrão, Caixas e Painel), escolhidos pela pílula "Início". Proposta original: **Comparar 3 propostas** — pílula "Início: …" no alto da Tela Início: Padrão (a atual), Caixas (clara, caixas separadas e mapa menor)
  e Painel (proposta escura, segue o tema). Escolher qual fica; as demais e a pílula serão removidas.

## Abastecimento automático
- [x] **Pelo nível do tanque** — validado no carro em 21/11/2026: o app cadastra o abastecimento quando o nível sobe 10 pontos ou mais
  (gasolina, tanque cheio, litros pela capacidade do tanque em Config.), avisa no Telegram, e o valor pago (total OU preço por litro)
  e a opção aditivada são informados depois no histórico. Depende de o Civic informar o nível pelo OBD (PID 012F); se não informar,
  o lançamento continua manual.

## Integração com a Casa Tech (painel fora do carro)
- [x] **Dashboard do veículo dentro da Casa Tech** (pronto, montado na Casa Tech) — uma tela dedicada, isolada do resto da Casa Tech, para consultar
  de fora do carro tudo que o launcher captura. Acesso próprio (login/senha ou autorização separada da conta
  principal) e **somente leitura**, sem acesso aos demais módulos da Casa Tech.
  - Dados a mostrar: dados do veículo (nome, modelo, ano, placa, odômetro do app); manutenção (plano, vencidos e
    próximos, histórico); alertas gerados (motor, bateria, falhas DTC); pontos onde o carro ficou estacionado
    (mapa e histórico, hoje só o último fica guardado); abastecimentos e consumo; viagens (computador de bordo);
    saúde da bateria e correção de combustível.
  - Possível caminho: o launcher já sincroniza com o Supabase (`supabase/`); a Casa Tech lê dessa base por uma
    função/API própria com chave de leitura restrita (RLS), sem expor as tabelas diretamente.
  - **Decidido:** autenticação da Casa Tech via OAuth do Supabase (login dedicado, só leitura, políticas RLS por usuário).
  - **Decidido:** guardar na nuvem o **histórico completo de estacionamentos** (hoje só o último fica no aparelho):
    data, posição, endereço, idade do sinal de GPS.
  - **Decidido:** capturar e salvar **todo indicador possível** — quanto mais dados, melhor. Além do que já existe:
    posição ao vivo e trajeto das viagens, status online/última comunicação do carro, tensão da bateria ao longo do
    tempo, temperatura, rpm, velocidade, fuel trims, falhas DTC com histórico, eventos de ignição (ligou/desligou),
    consumo, versão do app. Respeitar tamanho do app e uso de dados (envio em lote, só com internet).
  - **Decidido — como enviar (pouco dado, sem lote):**
    - Tudo é gravado **localmente** no aparelho durante o uso (sem depender de internet).
    - Ao **ligar o carro**, o app envia ao Supabase só o **último estado salvo** (resumo da viagem anterior,
      indicadores finais, status), um envio pequeno e único, sem fila em lote.
    - **Estacionamento:** a função da nuvem que já manda o Telegram (`civic-notificar`) também **grava a linha no
      histórico de estacionamentos** na mesma chamada. Um envio só serve aos dois; o app não precisa mandar duas vezes.
    - Se estiver sem internet na hora, o dado fica guardado e sai no próximo envio.
  - **Feito:** envio do último estado ao ligar o carro (tabela `civic_estados`: motor, bateria, combustível, falhas, viagem e
    última posição). Também feito: posição ao vivo e trajeto (`civic_posicoes`), status online (`civic_status_atual`) e eventos de ignição (`civic_ignicao`),
    com dados simulados para validar o dash.
  - **Decidido (21/11/2026): o histórico fica permanente no banco; nada é apagado.** (Trajeto ponto a ponto ≈ 30 MB por ano com uso diário.)
  - A definir: o desenho das telas do dashboard (aba Viagens ainda a montar na Casa Tech).

## Honda Fit
- [x] Modo leve / perfil do Fit — chave "Desempenho" em Config.: sem animações contínuas nem vibração ao tocar.
  (Fit: Android 12, 1280x720, 4 GB de RAM, 8 núcleos; o launcher já rodava bem, o modo leve é reserva para aparelhos mais simples.)

> **Validação (21/11/2026):** o dono confirmou que tudo que estava marcado como "falta validar no carro" (inclusive condução por GPS no Fit, Driving Score, excesso de velocidade e aviso de OBD sem resposta) foi validado.

## Correções de 21/11/2026 (relato do Fit: aviso de estacionamento não chegou)
- **Início automático (Fit/CarPlay):** o Vigia (GPS, estacionamento, telemetria) só iniciava ao abrir a tela do launcher; no Fit o CarPlay abre direto e nada era monitorado. Agora um `BootReceiver` liga o Vigia ao ligar o aparelho e depois de atualizar o app, e o Vigia também inicia o OBD.
- **Fila de avisos sem internet:** avisos (estacionamento, alertas, SOS) que falham por falta de internet ficam guardados e são reenviados (a cada 30 s), com a observação "enviado com atraso".
- **Banco (RLS):** gravações de `civic_ignicao`, `civic_posicoes`, `civic_estados`, `civic_viagens` e `civic_areas` voltavam 401 (faltava a regra de leitura das próprias linhas); por isso a Casa Tech só tinha dados simulados. Corrigido; os dados guardados nos aparelhos sobem na próxima conexão.
- **Atualização (o dono informou que o launcher abre primeiro e depois o CarPlay):** a causa mais provável é o Android cortar o GPS do app em segundo plano. Correções: serviço do Vigia declarado como tipo *location*; aviso no app pedindo a permissão "localização o tempo todo"; lotes de ignição/viagens com os mesmos campos (o banco recusava com erro 400).
- **Identificação dos aparelhos (21/11/2026):** cada aparelho envia modelo, versão do Android e nome do carro a cada sinal de vida (`civic_status`, views `civic_veiculos` e `civic_status_atual`); Config. > Status do app mostra "Este aparelho" com o ID de 8 letras, o mesmo que aparece na Casa Tech.
- **Pendente de apuração:** o Fit (versão 1.1.4, segundo o dono) não aparece no banco com versão 1.1.x; verificar se tem internet própria. A junção dos aparelhos duplicados no banco (script de limpeza) aguarda confirmação.

## Modo Direção em tela dividida (pedido do dono em 21/11/2026; a multimídia do Civic tem chip e aceita tela dividida)
- [x] **Mapa de um lado e cockpit do outro** — *feito, experimental, a validar na multimídia do Civic:* Config. > Painel de direção > Modo Direção: *Painel flutuante* (padrão, como sempre) ou *Tela dividida*. Em tela dividida, Direção, o cartão do mapa, Casa/Trabalho e a rotina abrem o **cockpit** (velocímetro do OBD Modular com setas, farol e RPM, leituras de motor/bateria/tanque/consumo e Spotify) e o mapa **ao lado** (`FLAG_ACTIVITY_LAUNCH_ADJACENT`). Para dividir sozinho existe um serviço de **Acessibilidade opcional** que só pede ao Android "alternar tela dividida" (não lê a tela); sem ele, o dono divide pelo botão da multimídia e toca em Direção.
  **Validado em 21/11/2026 (fotos do dono): a divisão funciona, mapa à esquerda e launcher à direita.** Ajustes feitos na 1.1.6: velocímetro grande com RPM em faixa fina no cockpit; tela do OBD compacta para meia tela (os três layouts quebravam).
  **Validado pelo dono (03/12/2026): a multimídia aceita tela dividida com o Waze e o Google Maps, de qualquer lado.**

## Entrada de dados na Casa Tech (pedido do dono em 21/11/2026)
- [x] **CRUD completo da Casa Tech, por veículo** — *app e banco prontos (1.1.11), testados no banco como usuário da Casa Tech:* abastecimentos e valores de combustível, plano e **histórico de manutenção** (custo e oficina; lançar atualiza o plano), quilometragem, **despesas** (seguro, IPVA, multas...), **vencimentos e lembretes** com aviso diário no Telegram (renovam sozinhos), **áreas do geofence**, **contatos do SOS**, **configuração do veículo** (nome, modelo, placa, tanque, endereços, limite de velocidade, vigia, pressão ideal...), anotações em viagens, estacionamentos e eventos, e renomear/arquivar veículo. Sincronização de mão dupla; vale o editado por último; apagar = marcar removido. Views `civic_custos_mensal` e `civic_lembretes_proximos`. Catálogo completo em `docs/DASHBOARD-CASA-TECH.md`. **Falta a tela da central de lançamentos e o ditado na Casa Tech** (tarefa 9 do pedido único).

## Decisões do dono (21/11/2026)
- **Sem perfis de motorista:** o launcher se comporta igual para qualquer pessoa que o use.
- **A Casa Tech (painel do carro) é só do dono:** um único usuário tem acesso; por isso o vínculo automático de todos os aparelhos ao usuário do dashboard é adequado e não precisa de controle por pessoa.

## Decisões tomadas por padrão (21/11/2026, "execute o restante")
O dono pediu para executar o que faltava sem responder às perguntas; foram adotadas as recomendações abaixo (reversíveis; diga se quiser outra):
- **P-1 CI:** mudanças só em `docs/`, `supabase/` e `.md` **não geram versão** (feito em `build-apk.yml` e CLAUDE.md).
- **P-2 Limite de velocidade:** mantido o limite único configurável (Desligado/80/100/110/120). Perfis por via ficam para depois (exigem mapa com licença).
- **P-3 SOS:** Telegram vinculado + SMS aos contatos **se a multimídia tiver telefonia**; sem telefonia o app avisa e usa só o Telegram. Contatos por Telegram além do dono: colocar o bot num grupo com eles.
- **P-4 Geofence:** áreas livres (Casa, Trabalho ou nome próprio), raios 100/300/500/1000 m, **avisa saída e entrada**, Telegram e faixa ligáveis separadamente.
- **Retenção do histórico:** permanente (decidido pelo dono em 21/11/2026).
- **TPMS:** voltou a pedido do dono, **desligado por padrão** (ver "TPMS" abaixo).
- **P-5 Room/SQLite:** **não migrado**; reavaliar na 1.3.0 (caixa-preta).

## Roadmap pós-1.0.0 — do documento "Projeto Civic Renatin: Roadmap de Desenvolvimento" (21/11/2026)

Diretriz central: **plataforma automotiva independente do OBD** (o adaptador é uma fonte de dados; GPS, sensores Android e nuvem continuam úteis sem ele — caso do Fit com CarPlay).
Pilares: Condução · Segurança · Diagnóstico · Inteligência. Princípios: segurança e legibilidade na condução (sem interação complexa em movimento), funções essenciais locais e tolerantes à falta de internet,
**mostrar a origem e a confiança de cada dado** (OBD, GPS, sensor Android, nuvem), não apresentar estimativa como medição, projetar para várias resoluções e paisagem/retrato.
Observação: o documento foi escrito com base no inventário textual (RECURSOS.md de antes do Driving Score); o estado atual de cada item está marcado abaixo. Prioridade: P0 = essencial para a release; P1 = importante.

### Release 1.1.0 — Segurança (entregue em 21/11/2026; ver o que falta validar no carro em cada item)
- [x] **CR-101 (P0) Geofence: cadastro e persistência (validado pelo dono em 21/11/2026)** *(feito; criar na posição atual, ativar/pausar, remover; guardado no aparelho e em `civic_areas`; editar nome/raio e mover o centro sem recriar: feito em 21/11/2026 — toque no nome da área em Config. > Geofence)* — criar, editar, ativar/desativar e remover áreas circulares (nome, centro e raio; casos iniciais Casa, Trabalho e local personalizado); guardar no aparelho e sincronizar com o Supabase quando houver internet. Funciona por GPS, sem OBD.
- [x] **CR-102 (P0) Geofence: entrada e saída** *(feito)* — detectar transições reais com tolerância à imprecisão e à oscilação do GPS (histerese, confirmação por mais de uma leitura, intervalo mínimo); **perda de sinal de GPS não conta como saída**; um evento por transição.
- [x] **CR-103 (P1) Geofence: avisos no app e no Telegram** *(feito; falta o registro de entrega na tela)* — faixa visual e Telegram conforme preferências; cooldown; registro da entrega.
- [x] **CR-104 (P0) Excesso de velocidade** — *feito e validado em 21/11/2026:* limite configurável (Config. > Segurança), tolerância de 2 km/h, **5 s mínimos** acima do limite, cooldown de 30 s, faixa + voz (sem Telegram), registro por viagem de contagem, **maior velocidade e tempo acima do limite**, fonte (OBD ou GPS) em `civic_viagens`. Pendente: limite manual por viagem e limite por tipo de via (só com fonte confiável e licença adequada).
- [~] **CR-105 (P0) Desconexão do OBD e reconexão** — *parcial (21/11/2026):* alerta (faixa + voz + Telegram a cada 30 min) quando o adaptador para de responder **com o carro andando a 15 km/h ou mais** (isso descarta ignição desligada); só vale para quem já usou o OBD (o Fit não recebe); a reconexão automática já existia (tentativa a cada 15 s). *Feito depois (21/11/2026): Status do app mostra os estados "conectado", "sem resposta há X (ignição desligada ou adaptador sem energia)" e "indisponível/desconectado", com a idade e as últimas leituras (motor, tensão, rpm) em vez de "—"; backoff na reconexão (15 s, 30 s, 60 s, máx. 2 min, volta a 15 s ao conectar).* *Feito em 04/12/2026: a pílula do adaptador nas telas do OBD mostra "Conectado", "Sem resposta há X", "Procurando…" ou "Desconectado", atualizada a cada segundo.* Texto original do item: hoje o app detecta a queda mas não avisa. Estados explícitos: conectado, conectando, desconectado, **sem resposta** e **indisponível por ignição/energia**; detectar por timeout e falhas consecutivas (não por uma leitura perdida); em movimento, faixa e voz (Telegram conforme configuração); **reconexão automática com backoff** e estado visível; marcar leituras antigas como **desatualizadas** (com idade) em vez de zerá-las. Aceite: falha do adaptador não é confundida com motor desligado.
- [x] **CR-106 (P1) SOS multi-contato** *(Telegram VALIDADO pelo dono em 21/11/2026; SMS ainda não testado, só dá para testar na multimídia do Civic, que tem chip; feito: botão SOS, contagem 5 s, SMS + Telegram, resultado com confirmação, teste e nova tentativa; o SMS só funciona se a multimídia tiver telefonia)* — contatos de emergência (Telegram e/ou SMS, conforme permissões); botão acessível com **confirmação curta** contra acionamento acidental; envia localização, horário, link do mapa, identificação do veículo e dados disponíveis; anexa DTCs e eventos recentes **sem afirmar colisão sem evidência**; registra acionamento, destinatários, resultado do envio e cancelamento; avisa quando o canal estiver indisponível e **não indica envio concluído antes da confirmação**; oferece teste seguro dos contatos.
- [x] **CR-107 (P1) Driving Score persistido** — *feito em 21/11/2026:* cartão visual, nota e fatores por viagem (frenagens, acelerações, excessos, RPM elevado, consumo), persistência local e envio à Casa Tech (`civic_viagens`). Validado no carro em 21/11/2026. Falta só a **tela do dashboard na Casa Tech** (pedido já enviado).
- [~] **CR-108 (P0) Testes no tablet e na multimídia TS18** *(validação anterior confirmada pelo dono; a 1.1.0 nova — geofence, SOS e local desconhecido — precisa ser validada: GPS oscilando na borda de uma área, SOS com e sem rede, teste dos contatos)* — energia (ACC desligando, suspensão profunda, retomada), rede, OBD, GPS, tela e regressão; ver "Plano de testes" abaixo.

### Release 1.2.0 — Análise
- [x] **Comparador de viagens** (feito em 21/11/2026) — no app: Veículo > Viagem, toque em duas viagens e veja lado a lado distância, duração, velocidades, consumo, nota e eventos, com o melhor em verde. No banco: view `civic_viagens_comparativo` (nota vs média das 10 anteriores e ranking). A tela no dashboard fica na Casa Tech.
- [~] **Relatórios** e **tendências de consumo e condução** — banco pronto (21/11/2026): views `civic_viagens_semanal` e `civic_estados_diario`; faltam as telas na Casa Tech.
- [~] **Tendências de diagnóstico** (Muito alta; view `civic_estados_diario` pronta, falta a tela e depender dos primeiros estados reais) — detectar alterações persistentes em temperatura, fuel trims, tensão, marcha lenta e consumo (base: `civic_estados` e séries do OBD).
- [x] **Análise de carga elétrica** (Alta) — *feito em 21/11/2026 (a validar no carro):* Bateria > "Análise de carga elétrica" procura padrões repetidos nas partidas reais: alternador com carga baixa/alta (últimas 6 partidas), queda de tensão na partida piorando (3 recentes contra 3 anteriores), bateria em repouso baixa; cada achado mostra a confiança (baixa/média/alta pelo nº de partidas) e a origem (OBD). Alternador fraco persistente avisa no Telegram (no máx. 1 vez por semana). É indício, não diagnóstico. Falta enviar à Casa Tech.

### Release 1.3.0 — Caixa-preta
- [x] **Caixa-preta digital** (feito em 21/11/2026, versão 1.1.12; falta validar no carro e a tela na Casa Tech — tarefa 10 do pedido único). Contínuo de 1 amostra/s só com o carro em uso (velocidade OBD ou GPS, rpm, posição, pico de aceleração do sensor, temperatura e tensão); dispara em frenagem brusca, possível colisão, SOS e alerta crítico; salva antes e depois (15/30/60 s e 10/15/30 s configuráveis), mantém 30 eventos no aparelho (exportar e apagar) e envia à Casa Tech (`civic_caixa_preta`) com fila sem internet; registra origem, frequência e lacunas. Texto original do item: — buffer circular de telemetria com janela configurável (velocidade, aceleração, GPS, RPM e parâmetros disponíveis); captura disparada por frenagem brusca, possível colisão, falha crítica ou SOS; persistir janela **pré e pós-evento** com timestamp e horário local; registrar origem, frequência e qualidade de cada sinal (aceitar lacunas quando o OBD desconectar); definir retenção, exportação explícita e política de localização. **Limite:** diário técnico de eventos, não é caixa-preta certificada nem EDR homologado.
- [~] **Linha do tempo da viagem** — *feito no app (21/11/2026):* Veículo > Viagem mostra, com a hora de cada um, partida, frenagens e acelerações bruscas, excessos de velocidade, RPM elevado, possível colisão, SOS, alertas críticos e estacionamento (até 80 eventos por viagem; viagens antigas não têm). *Também enviada à Casa Tech (coluna `civic_viagens.eventos`, migration aplicada; falta a tela no dashboard).* **Falta:** a tela de **Segurança** com mapa, geofence e eventos.
- [x] **Mapa de saúde do veículo** (Alta) — *feito em 21/11/2026 (a validar no carro):* Diagnóstico > aba **Saúde**: um cartão por subsistema (injeção e falhas, arrefecimento, mistura, bateria e alternador, câmbio, marcha lenta e pneus quando o TPMS está ativo) com estado (Normal, Atenção, Alerta ou **Sem dados**, que nunca é tratado como normal), dado observado, fonte, confiança e idade da última leitura se o adaptador caiu. É indício, não diagnóstico. Falta enviar à Casa Tech.

### Release 1.4.0 — Assistente
- [x] **Assistente mecânico (IA)** (Alta) — *feito em 05/12/2026 (a validar no carro; falta ligar a chave da IA):* Diagnóstico > aba **Assistente** com três perguntas ("O que está fora do normal?", "Explicar as falhas", "Posso seguir viagem?"). Manda à função `civic-assistente` só dados do carro (falhas com descrição, mapa de saúde fora do normal, leituras com estado; **sem posição nem nome**); a IA explica com fonte e confiança, **não prescreve**, nunca manda apagar código nem comanda o carro, e termina com "é indício, não diagnóstico". Limite de 20 perguntas por dia por aparelho. **Ligar:** criar o segredo `ANTHROPIC_API_KEY` em Supabase > Edge Functions > Secrets (opcional `ASSISTENTE_MODELO`, padrão `claude-sonnet-5-5`); enquanto não existir, o app mostra só a explicação local (descrição dos códigos e estado dos subsistemas).

### Release 2.0.0 — Plataforma
- [—] **Perfis de motorista** — **descartado pelo dono (21/11/2026):** todo mundo que usar o launcher tem o mesmo comportamento; não haverá estrutura de perfis nem Driving Score por condutor.
- [x] **Suporte ampliado a outros veículos e adaptadores** — *feito em 05/12/2026:* `PerfilVeiculo` (Diagnóstico > Falhas > Análise... em Diagnóstico avançado > "Veículo (perfil)"): **Honda Civic G9** (com os sinais da carroceria pela rede CAN) ou **OBD-II genérico** (qualquer carro com ELM327, sem sinais da carroceria); lista de marcas de adaptador reconhecidas na busca (Veepeak, Vgate, Konnwei, Viecar, OBDLink, iCar, BlueDriver, Carista e outros). Um carro novo é um perfil novo. Sensores opcionais além do TPMS ficam para quando houver o hardware.
- [x] **TPMS** (feito em 21/11/2026, **experimental e desligado por padrão**; o dono ativa quando tiver os sensores). Config. > "TPMS (pressão dos pneus)": chave Ativado/Desativado, varredura BLE, lista de sensores achados com **dados brutos (hex)**, atribuição a DE/DD/TE/TD, pressão ideal (padrão 32 psi) e unidade psi/bar; alerta (faixa + voz + Telegram a cada 6 h) abaixo de 85% / acima de 125% do ideal ou acima de 85 °C; cartão dos 4 pneus em Veículo; último estado em `civic_estados.pneus`. **Pendente quando os sensores chegarem:** conferir/ajustar o leitor ao formato real do sensor (o leitor atual cobre o formato BLE mais comum e não foi testado com hardware). Texto original do item: — só com sensores compatíveis. *Atenção: o TPMS tinha sido retirado do backlog por decisão do dono; só volta se você decidir.*

### Arquitetura e dados (orientações do documento)
- [x] **Camada de eventos confiável** — *concluída em 04/12/2026 (a validar no carro).* Todo evento do app (avisos do Telegram e do sininho, ignição, linha do tempo da viagem e caixa-preta) tem: **identificador estável** (`event_id`: UUID do aparelho nos avisos, derivado de aparelho+tipo+hora na ignição e na linha do tempo, `id` da caixa-preta); **tipo padronizado** `tipo_padrao` (`geofence_enter/exit`, `sos_triggered/cancelled/test`, `collision_suspected`, `harsh_braking`, `engine_on/off`, `blackbox_saved`, `parking_started`... mapa único em `TiposEvento.kt`, sem trocar o rótulo antigo `tipo`); **fonte** (obd, gps, sensor, usuario, app) e **confiança** (alta, média, baixa; teste e simulação são baixa); e **estado de sincronização** (`sync_status`: pending na fila do aparelho, synced na nuvem, failed = aviso descartado depois de 48 h, contado em Status > Sincronização). A nuvem também grava `via_fila` e `atraso_s` (chegada depois da ocorrência). Migration `20261204_eventos_padronizados.sql` e `civic-notificar` v16, já aplicadas. Eventos antigos ficam com os campos novos nulos. **Fora do escopo:** `overspeed_started/ended` e `obd_disconnected/reconnected` hoje só mostram faixa/voz (sem evento na nuvem), então entram nos tipos mas ainda não são enviados. Catálogo em `docs/DASHBOARD-CASA-TECH.md`.
  Estender as tabelas atuais (`civic_eventos`, `civic_viagens`...) de forma retrocompatível, com migrações versionadas e RLS.
- [~] **Camada de qualidade/origem dos dados** — *feita para o OBD em 22/11/2026:* cada leitura tem valor, unidade, **fonte** (OBD, GPS, sensor, calculado, informado), hora da última resposta do PID, validade (10 s, 90 s ou 5 min conforme o PID) e estado **Atual / Atrasada / Indisponível** (Diagnóstico > Saúde > "Qualidade dos dados do OBD"); valores impossíveis (ex.: 300 °C no motor, 40 V) são **descartados e contados** antes de chegar aos alertas e às telas. *Feito em 04/12/2026 também para o GPS e o sensor de movimento (`QualidadeMovimento`): precisão, velocidade pelo GPS e pico do acelerômetro com fonte, idade e estado em Diagnóstico > Saúde; fix impossível (acima de 300 km/h ou precisão pior que 500 m) e ruído do sensor (acima de ~8 g) são descartados e contados; o sensor parado aparece como Indisponível sem ser falha.* *Idade nos layouts do OBD (04/12/2026): selo no canto superior direito de todos os layouts ("Dados atuais · há 2 s" em verde, "Dados desatualizados · há 40 s" em âmbar, "Sem dados do carro" ou "Demonstração").* *Fonte e qualidade enviadas à Casa Tech (04/12/2026): `civic_estados.qualidade` agora traz OBD, GPS e sensor de movimento; a tela é da Casa Tech.* Texto original: valor, unidade, origem, timestamp e validade em cada leitura; separar OBD, GPS e sensores.
- [x] **Persistência local** — *feita em 04/12/2026 (a validar no carro), em SQLite nativo e não em Room:* o Room acrescentaria tamanho ao app (regra do projeto) e um passo de compilação para o mesmo resultado; o SQLite do Android não custa nada. `BancoLocal` (tabela `fila(chave, valor, atualizado_em)`, arquivo `civic.db`) guarda cada fila como uma linha: só ela é lida e regravada, de forma atômica, com a gravação fora da thread da tela. **Migradas, sozinhas e uma vez, do SharedPreferences:** pontos do trajeto e eventos de ignição da telemetria e a fila de relatórios. Status do app mostra o tamanho. **Segunda leva (05/12/2026):** viagens (fila de envio e histórico), fila de avisos sem internet, abastecimentos, manutenção, partidas da bateria, histórico de falhas (DTC) e vagas do estacionamento também migraram, sozinhas e uma vez. Leitura logo depois de gravar em segundo plano enxerga o valor novo (cache de gravações em andamento). **Ficam como estão de propósito:** a caixa-preta (um arquivo por evento, já atômico e com amostras grandes), a viagem em andamento e as configurações pequenas (áreas, contatos, estado do geofence), que são poucos bytes e lidas de uma vez. O `BancoLocal` aceita tabelas novas (consultas por data) se alguma fila precisar de filtro.
- [~] **Sincronização** — *feita em 22/11/2026:* IDs gerados no aparelho (`event_id` nos avisos; ignição, trajeto, viagens e caixa-preta já tinham chave única) e gravações idempotentes; **tentativas graduais** por canal (30 s, 1, 2, 4 e no máx. 5 min; qualquer envio que dá certo zera a espera de todos); **estado visível** em Status > Sincronização (último envio, falhas seguidas, o que está na fila e quando tenta de novo); **retenção** (pontos do trajeto 24 h, eventos de ignição 7 dias, avisos 48 h, viagens e caixa-preta até subirem). A telemetria frequente (pontos) e os eventos importantes já saem em pedidos separados. *Feito em 04/12/2026: botão "Enviar agora" em Config. > Status do app > Sincronização (zera as esperas e sobe avisos, viagens, caixa-preta e relatórios).* **Falta:** migrar a fila para um armazenamento próprio se o tamanho do app permitir (item de persistência local). Texto original: IDs gerados no aparelho, gravações idempotentes, fila local com tentativas graduais e estado visível, separar telemetria frequente de eventos importantes, política de retenção para trajetos, coordenadas e eventos.
- [x] **Privacidade** — *decisão do dono (22/11/2026):* o **administrador (dono) tem acesso a todos os dados**, e só pela página da **Minha Casa Tech**, com **autenticação separada do próprio módulo** (já criada); não se restringe esse acesso. **Ninguém mais vai acessar esse módulo: existe um único acesso, o do dono.** Por isso não há perfis, convites nem permissões por usuário a construir (o que já existir no banco para isso fica como está, sem uso). O objetivo da privacidade é só garantir que **ninguém além do aparelho e do administrador** alcance os dados. *Auditoria de 22/11/2026 (nada a corrigir no app):*
  - **Banco:** as 22 tabelas `civic_*` têm RLS ligado. O aparelho (papel `anon`) só lê e grava as linhas do próprio token (`civic_token()`); a Casa Tech (papel `authenticated`) só vê os aparelhos do próprio administrador (`civic_meus_dispositivos()`). `civic_avisos_chuva` e `civic_config` têm RLS sem política de propósito (só a função da nuvem, com a chave de serviço, acessa). A view `civic_veiculos` é *security definer* de propósito (esconde token e chat do Telegram) e filtra pelos aparelhos do administrador; o `anon` não tem acesso. As funções *security definer* só são executáveis pelo `authenticated`, nunca pelo `anon`.
  - **App:** nenhuma chave de serviço, segredo ou token do bot no código (só a chave pública, como deve ser); `allowBackup="false"` (o token do aparelho não vai para backup); nenhum tráfego sem criptografia (HTTP) e nenhum registro (log) de posição ou token; só o serviço de notificações é exportado e ele exige a permissão do sistema.
  - **Pendente só do lado da Casa Tech (fora do launcher):** ativar a *proteção contra senhas vazadas* no Supabase Auth (Authentication > Providers/Password; é um ajuste de painel) para o login do administrador.
  - Controles de exportação e exclusão no launcher ficam como estão (limpar histórico em cada tela); a exportação e a exclusão completas dos dados são do administrador na Casa Tech.
- [~] **Separação em camadas** — *fronteira lógica feita em 05/12/2026* (`docs/ARQUITETURA.md`: camadas, onde cada arquivo mora e regras de dependência; `PerfilVeiculo`, `BancoLocal`, qualidade dos dados e `Assistente` como fronteiras). **Falta** a divisão física em módulos Gradle (`:nucleo`, `:obd`, `:dados`, `:app`), que mexe em quase todos os imports e é melhor numa entrega própria validada no carro.

### Requisitos da multimídia e cuidados automotivos (valem para todas as entregas)
- Validar: inicialização como HOME e retomada após reinício/atualização; **energia** (ACC desligando, suspensão profunda, evitar serviços desnecessários); OBD (compatibilidade, reconexão, latência, timeouts, taxas de consulta); GPS (precisão em movimento, perda em garagem/túnel, rede como reserva); tela (2000×1200 paisagem, retrato, brilho, modo noturno, áreas de toque); áudio (foco, alertas falados, Spotify e navegação juntos, volume automático); permissões (Bluetooth, localização, notificações, microfone e SMS se adotado); estabilidade (teste prolongado, aquecimento, memória, vazamentos, perda de internet).
- **Matriz por fonte:** velocidade (OBD ou GPS), RPM/temperatura do motor (só OBD, se o PID existir), viagem/distância (GPS; OBD opcional), geofence (GPS; nuvem opcional), movimento (OBD opcional, GPS, sensor Android), DTC/freeze frame (OBD, conforme ECU), Telegram/dashboard (internet; localização pode compor).
- **Cuidados:** não escrever na ECU nem apagar DTC ou executar comandos proprietários automaticamente; não assumir que o adaptador OBD fica alimentado com o carro desligado; pressão de óleo, TPMS e PIDs proprietários da Honda dependem de hardware/PIDs específicos; alertas críticos exigem limites validados e não concluem diagnóstico com um único sensor; não induzir o motorista a usar menus complexos dirigindo.

### Plano de testes e qualidade
- Cenários: sem internet durante a viagem (eventos ficam em fila e sincronizam depois **sem duplicar**); OBD desconecta em movimento (dados marcados como desatualizados, alerta e reconexão); GPS oscila na borda da geofence (sem entradas/saídas falsas); velocidade oscila perto do limite (sem alertas repetidos); SOS sem rede móvel (informa a falha, mantém registro local e permite nova tentativa); multimídia entra em suspensão (serviços respeitam a energia e o estado é recuperado); app atualizado (assinatura preservada, banco migra sem perda); **veículo sem OBD** (viagem, localização, geofence e GPS seguem disponíveis).
- Métricas: taxa de reconexão do OBD e tempo médio para recuperar a sessão; falsos positivos de geofence, excesso de velocidade e colisão; **eventos duplicados após sincronização offline = zero**; tempo de inicialização e retomada na TS18; memória e estabilidade em execução prolongada; percentual de eventos com fonte, timestamp e qualidade registrados.

### Outros itens ainda abertos (fora do documento)
- [x] **Aviso de local desconhecido** *(feito em 21/11/2026: depois de 5 vagas aprendidas, estacionar a mais de 250 m de todas e fora das áreas do geofence avisa no Telegram)* — — aprender as vagas de costume e avisar quando o carro parar ou andar fora delas (GPS). Combina com a geofence (CR-101 a CR-103).
- [x] **Versionamento** — *05/12/2026:* a versão passou a **1.4.0** (release do Assistente; as entregas 1.1 a 1.3, segurança, análise e caixa-preta, já estavam no app): `MENOR=4`, `PATCH=0`, `RUN_BASE=256` em `versao.properties`.

**Ordem recomendada pelo documento:** consolidar a 1.1.0 nas lacunas identificadas, estabelecer a **camada de eventos confiável** e só então avançar para caixa-preta, tendências e assistente. Passos: inspecionar o repositório, confirmar esquema/RLS/Edge Functions, implementar o modelo comum de eventos e a camada de qualidade/origem, construir geofence e excesso de velocidade como regras independentes do OBD, completar o estado de conexão OBD, adicionar SOS multi-contato, e testar em tablet e TS18.

## Casa Tech — página de indicadores para embutir no launcher (pedido do dono em 21/11/2026)
Decisão do dono: **a Casa Tech fica por último, quando todo o resto do launcher estiver pronto.**
- [~] **Página simples de indicadores, autenticada, para embutir (embed) no launcher** — *lado do launcher feito em 22/11/2026:* Veículo > aba **Painel** abre `https://casa-tech-renatin.vercel.app/veiculo/launcher` numa WebView travada nesse endereço, com a ponte nativa `CivicLauncher.acesso()` que troca o token do aparelho por um acesso curto (15 min, só leitura) pela função `civic-painel`, renova antes de vencer e mostra "Sem conexão" (tentando de novo a cada 15 s) sem internet; guia em `docs/LAUNCHER-PAINEL.md`. O que falta evoluir na Casa Tech está em `docs/CASA-TECH-EVOLUCAO.md`. Texto original do pedido: — uma página enxuta da Casa Tech (poucos números grandes e legíveis: estado do carro, última viagem e nota, bateria, estacionamento, alertas) pensada para abrir dentro do launcher (WebView), com **login/autenticação** (sem expor dados a quem tiver o link; nunca embutir chave de serviço no app), layout para a tela da multimídia (paisagem, 2000×1200) e do tablet, modo escuro/claro do launcher e funcionamento tolerante à falta de internet (mostrar "sem conexão" em vez de erro). No launcher: um cartão/atalho que abre a página e mantém a sessão. Antes de pedir, listar quais indicadores o launcher já envia e os que faltam.

## Avisos com endereço completo (pedido do dono em 22/11/2026)
- [x] **Todo aviso do Telegram que leva coordenadas (link do mapa) leva também o endereço completo** (linha 🏠: rua, número, bairro, cidade, estado e CEP) — estacionamento, geofence, SOS, colisão, uso incomum e local desconhecido. O app tenta o geocodificador do aparelho (até 4 s, para não atrasar um SOS); se o aparelho não tiver ou não achar, a função `civic-notificar` (v12) busca no OpenStreetMap (Nominatim, até 3,5 s). Se nenhum responder, o aviso sai só com as coordenadas, sem atraso. O endereço também vai para `civic_estacionamentos.endereco` e `civic_eventos.mensagem`. Os coordenadas dos avisos passam a ser consultadas no OpenStreetMap só quando o aparelho não resolve o endereço sozinho.

## Botão "Estacionado" (pedido do dono em 22/11/2026)
- [x] **Botão "Estacionado" na Home (todas as opções), no OBD e na Direção** — *feito, a validar no carro:* marca a posição de agora como a vaga, guarda o endereço em "Onde parei" e manda o aviso ao Telegram com as coordenadas e o endereço completo. **Só aparece com o carro parado** (velocidade abaixo de 1 km/h pelo OBD ou, sem ele, pelo GPS; sem velocidade conhecida não aparece). Fica no canto inferior direito da Home e do OBD, na Direção em tela dividida e no painel flutuante da Direção (na faixa fina de 64 dp não cabe). Toques repetidos em menos de 10 s são ignorados; sem posição de GPS avisa na tela.

## Início "Spotify + Esportivo" (pedido do dono em 08/12/2026)
- [x] **Novo layout de Início** (pílula "Início": **Spotify + Esportivo**), *feito, a validar no carro:* à esquerda, **1/3 da tela** só com o Spotify no lugar da foto do carro: **capa do álbum em tela cheia**, título, artista, barra de progresso e controles grandes (anterior, tocar/pausar, próxima); sem capa, o logo do Spotify sobre fundo azul. À direita, um **painel esportivo que segue o tema do launcher (claro ou escuro)** com a velocidade grande, o rpm com **24 luzes de troca de marcha** (verde, âmbar e vermelho; fundo de escala 7.000 rpm), etiquetas (marcha, ECON, VSA OFF, CRUISE, falhas, farol e setas) e **todas as leituras que o carro informa agora**: °C motor, °C ar, V, % combustível, km/l média e, quando o carro informa, km/l agora, % carga, % pedal, kPa coletor, ° avanço, correções de combustível curta e longa e °C câmbio (alerta em vermelho ou âmbar quando fora do normal). Embaixo, o **tempo** e a **navegação** (Maps, Waze, Casa, Trabalho e Iniciar direção). Em tela dividida usa a versão compacta do layout Painel. **Ajuste (08/12/2026, foto do dono):** os botões de notificação, vídeo, e-mail e análise geral (canto inferior esquerdo) cobriam os controles do Spotify: texto e controles agora ficam acima deles; o contador de tempo mostrava um valor absurdo (base de tempo errada, corrigida para a mesma do cartão do Spotify); Spotify mais esportivo: borda neon, etiqueta SPOTIFY com equalizador animado, título em itálico maiúsculo, progresso em segmentos (como as luzes de rpm) e botões com anel neon. **Ajuste (08/12/2026):** o painel do veículo estava sempre escuro; agora usa as cores do tema do launcher (fundo, texto, destaque, verde/âmbar/vermelho de estado); o cartão do Spotify continua escuro de propósito, porque fica sobre a capa do álbum.

## Home em tela dividida e placa discreta (pedido do dono em 22/11/2026)
- [x] **Itens cortados na Home em tela dividida** — *feito, a validar na multimídia:* os cartões (carro, resumo do OBD, leituras, Spotify, clima e resumo da Ousada) agora são montados numa altura de projeto e, se o espaço real for menor (meia tela), **encolhem por igual para caber inteiros** em vez de serem cortados embaixo; com espaço de sobra nada muda. Vale para os layouts Padrão, Caixas, Painel, Ousada, Esportiva e Nova linha na versão dividida e na tela cheia (`Modifier.escalarSeMenorQue`).
- [x] **Placa discreta e escura** — a placa configurada deixou de ser branca com barra azul: agora tem fundo grafite quase opaco, borda fina, faixa "BRASIL" apagada e caracteres em cinza-claro, integrada à foto do carro, em todas as telas da Home (cena escura, recorte e foto cinza), na tela dividida e na cheia.

## Análise de condução por viagem (pedido do dono em 22/11/2026)
- [x] **Tela de viagem com a proposta "Análise de Condução"** — *feito, a validar no carro:* Veículo > Viagem mostra, para a **viagem escolhida na lista** (toque; por padrão a em andamento ou a última), os indicadores de aceleração média, RPM médio e consumo, o cartão da nota com barra e selo, o resumo (velocidade média, distância, duração, marcha lenta), os gráficos (aceleração, tempo em cada faixa de rpm com a zona eficiente, temperatura) e a coluna "Eventos da viagem"; a linha do tempo da viagem escolhida vem logo abaixo. "Comparar" virou um botão na linha de cada viagem. Para isso cada viagem passou a guardar uma **série** (uma amostra a cada ~10 s, até 240 pontos) e o **tempo em marcha lenta**; vão para `civic_viagens.serie` e `marcha_lenta_s` (migration aplicada). Viagens antigas não têm gráficos. Sem OBD (só GPS) aceleração, rpm, temperatura e consumo ficam "—" e o gráfico mostra a velocidade.
- [ ] **Mesma análise na Casa Tech** — pedido pronto em `docs/CASA-TECH-ANALISE-CONDUCAO.md` (com a imagem em `docs/designs/analise-conducao.png`); o dono vai pedir na Casa Tech.

## Calendário com o Ponte Aérea (pedido do dono em 23/11/2026)
- [x] **Ícone Calendário** no menu (Início, OBD, Favorito, Spotify, Veículo, **Calendário**, Apps, Config.): abre um calendário padrão (grade do mês, domingo a sábado, hoje destacado, navegar por mês, botão Hoje). O botão **Ponte Aérea** liga os eventos do calendário do Ponte Aérea por cima da grade (pontos coloridos por tipo e a lista do dia escolhido: voos, viagens, feriados, eventos, presencial e dias com as filhas), com o próximo voo, filtro de passageiro (só voos), "atualizado às HH:MM" e mensagens claras para token recusado, limite de consultas e falta de internet (mostra o que foi guardado). API somente leitura `GET /api/launcher/calendario` (versão 1; guia em `docs/LAUNCHER-API-CALENDARIO.md`), com ETag (304), cache da última resposta, atualização a cada 15 min e sem repetir na hora em 401/429.
- **Decisão de segurança:** o guia sugere embutir o token no APK (`BuildConfig`), mas o APK deste projeto sai numa **Release pública do GitHub**, e o próprio guia diz que o APK com o token não pode ser distribuído. Por isso o token **não vai no build**: é informado uma vez em Config. > Calendário (campo ou "Colar") e fica só no aparelho (SharedPreferences, como o token do aparelho). Limitação aceita: quem tiver acesso físico ao aparelho desbloqueado pode ver os dados do calendário; se o aparelho se perder, remova o hash na Vercel. Cada aparelho (Civic, Fit, tablet) precisa do token informado uma vez.

### Calendário: ajustes de 23/11/2026
- [x] **Filtro de passageiro** — mostra **todos** os passageiros (os da API e os que aparecem nos voos), em linhas que quebram, em vez de só três espremidos.
- [x] **Dia escolhido** — tocar num dia mostra os eventos dele; tocar de novo no mesmo dia limpa a escolha. **Trocar de filtro ou de mês limpa a escolha** e a lista mostra todos os eventos do mês (agrupados por data), então o filtro nunca mostra "nada" só porque o dia escolhido não tem aquela pessoa.
- [x] **Cartão de embarque** — tocar num voo abre o cartão no padrão do Ponte Aérea, com o que a API do Launcher entrega (guia atualizado em `docs/LAUNCHER-API-CALENDARIO.md`): companhia, data e reserva, origem e destino (com nome do aeroporto e cidade dos códigos mais comuns), número do voo e horários, situação, trecho, objetivo, nacional/internacional, passageiro, escala, reserva (com copiar), assento, vaga de garagem, bilhete e observações. **Sem** valor pago, pontos, custos, clima nem código da compra (a API não envia), **sem Editar** e **sem adicionar ao calendário**. Atenção: o localizador (reserva) passa a aparecer na tela do carro, como o guia avisa.

## 4 layouts novos do OBD (pedido do dono em 23/11/2026; proposta em `docs/designs/obd-4-propostas-novas.png`)
- [x] **Somados aos atuais** (Esportivo, Cockpit, Modular), na lista "Layout" do OBD e no "Mais" das abas: **01 · Esportivo (novo)** (conta-giros neon central com a velocidade, estrada com luzes azuis, traseira do carro, leituras dos dois lados, farol e setas verdes, ECO Assist), **02 · Cockpit digital** (conta-giros e velocímetro neon, Civic no centro com aura azul no piso, marcha, ECO/NORMAL/SPORT, 7 leituras embaixo), **03 · Técnico / Diagnóstico** (menu, carro em raio-X com o motor aceso e os sensores, tabela de 12 leituras, Sistema OK / Monitores / Readiness / MIL) e **04 · Direção simplificada** (velocidade enorme sob arco neon, cidade e estrada ao fundo, ECO Assist, 6 leituras grandes). Tema escuro e claro seguem o tema do app.
- Cada layout é montado numa **prancheta de 1280 dp** (como a proposta) e escalado por igual para caber inteiro, em tela cheia ou dividida.
- Abas: Direção (este layout), Viagem e Gráficos → Veículo > Viagem (análise de condução), Sensores → layout Técnico, Diagnóstico → tela de diagnóstico, Mais → lista de layouts; a engrenagem do cabeçalho escolhe o adaptador.
- **Limites honestos:** o OBD não informa a marcha: o selo mostra "D" com o motor ligado e o carro andando e "P" parado (estimativa). ECO/NORMAL/SPORT e o ECO Assist seguem o nível de consumo calculado pelo app (não são modos do carro). Não há logo da Honda nem foto em raio-X: o "H" é desenhado e o raio-X é o recorte do Civic com filtro azul e o motor aceso desenhado. O ícone de assistente de faixa do layout 04 não foi incluído (o carro não informa).

### Ajustes de 23/11/2026 (pedido do dono)
- [x] **Calendário:** o filtro de passageiros virou um **combo** (uma linha, com todos os nomes na lista).
- [x] **4 layouts novos do OBD:** sem o cabeçalho próprio (o app já tem) e **ocupando a tela toda** (a prancheta agora estica para preencher; a linha de botões Layout/Demo/Adaptador saiu e foi para o "Mais"). **Controle do Spotify** nos quatro. Esportivo e Direção simplificada: farol, setas e ECO Assist maiores. Cockpit digital: setas entre o conta-giros e o velocímetro. Técnico: setas acima do carro e o menu com as opções da tela de diagnóstico (**Falhas, Bateria, Mistura e Saúde**, abrindo direto na aba certa), além de "Mais". Direção simplificada ganhou o botão "⋯" (layout, demonstração e adaptador).
- [x] **Ajuste (23/11/2026):** os 4 layouts novos voltaram a ter a linha de troca de layout (Layout, Demo e Adaptador) em cima e ocupam o mesmo espaço dos demais (Esportivo, Cockpit e Modular).
- [x] **Ajuste (23/11/2026):** o controle do Spotify dos 4 layouts novos ficou maior, com a **capa do álbum em 72 dp** (sem capa, o logo do Spotify no mesmo espaço), texto e botões maiores; o rodapé do Cockpit digital ficou mais alto para caber.

### Endereço nos avisos — correção de 24/11/2026
- **Causa:** o endereço de reserva era buscado no servidor (função `civic-notificar`), mas os serviços gratuitos recusam chamadas de servidor: OpenStreetMap/Nominatim e Photon respondem 403 e BigDataCloud 400 (conferido nos logs da função). A multimídia também não tem o geocodificador do Android. Além disso, o aviso que ficava na fila sem internet era reenviado sem tentar o endereço de novo.
- **Correção:** a busca agora é feita **no aparelho** (geocodificador do Android → Nominatim → Photon, no máximo ~7 s no total) e é **refeita quando o aviso sai da fila sem internet**. A função continua tentando no servidor como última reserva (falha rápido, sem atrasar).
- **Bug corrigido junto:** desde a camada de eventos confiável, os avisos com `event_id` não eram gravados em `civic_eventos` (o índice único parcial não serve para o `on_conflict`); trocado por restrição única normal (migration `20261124_eventos_event_id_unico.sql`). Testado: grava e reconhece o reenvio como duplicado.
- **Fora desta entrega:** a resposta do comando `/onde` do bot mostra a posição atual só com coordenadas (a última vaga já vem com endereço).
- [x] **Ajuste (26/11/2026):** Cockpit em tela dividida com o Spotify maior (capa do álbum em 80 dp); a mini música de todos os layouts antigos passou a mostrar a capa quando o Spotify informa.

- [x] **Ajuste (26/11/2026):** Modular em tela dividida com o Spotify maior (capa do álbum em 80 dp), igual ao Cockpit.

- [x] **Validação (26/11/2026):** o dono validou o launcher no Civic, na multimídia de tela maior.


## Civic com a multimídia nova (validação do dono em 26/11/2026)
- [x] **Estacionamento avisado pela nuvem (vigia do silêncio).** *Causa:* a multimídia nova (`sprd s9863a1h10_Natv`) apaga na hora em que a chave é desligada: sem energia e sem internet, nenhum aviso consegue sair; o "Carro estacionado" só saía 15 s depois de ela religar (confirmado no banco). *Solução:* ao parar, o app manda na hora o ponto e o status com o **endereço resolvido no aparelho** (`civic_status.endereco`); a função **`civic-vigia`** (pg_cron a cada minuto) vê o carro que **parou de dar sinal parado por mais de 3 min** com o motor ligado no último status e manda no Telegram "🅿️ Carro estacionado (a multimídia desligou por volta das HH:MM)" com coordenadas, endereço, link e pino; grava a vaga com `origem = 'nuvem'`. Se sumiu andando (acima de 8 km/h), não avisa (mais provável falta de internet). O aviso atrasado que a multimídia manda ao religar é reconhecido pela `civic-notificar` (v14) e **não repete** no Telegram. Aviso em até ~4 min depois de desligar.
- [x] **Launcher abre sozinho ao ligar a multimídia.** A multimídia abre a tela do fabricante por cima mesmo com o launcher como padrão do Android. Agora o app traz o launcher para a frente ao ligar (aos 3 s e aos 10 s) e ao acordar da suspensão (tela apagada por mais de 1 min). Precisa da permissão "Sobrepor a outros apps"; chave em Config. > "Ao ligar a multimídia" (no Fit com CarPlay, desligar).
- [x] **Ajustes do OBD (26/11/2026):** todos os layouts do OBD (Esportivo, Cockpit, Modular e os 4 novos) usam o mesmo **Spotify grande** do Esportivo: capa grande, música, artista e controles **sempre visíveis** (estreito, como na tela dividida, empilha capa em cima e controles embaixo; antes o espaço estreito escondia os controles). Botão/cartão do **Diagnóstico menor** no Esportivo, Cockpit e Modular. Direção simplificada: km/l, combustível e autonomia **alinhados à direita**.
- [x] **Carro real nas cenas do OBD** (26/11/2026): Esportivo, 01 Esportivo novo e Direção simplificada usam a **traseira real do Civic** enviada pelo dono (recortada sem o fundo, os logos e a aura; 720 x 575, WebP de 59 KB), com o tamanho ajustado em cada tela. Falta a traseira do Fit (hoje o Fit também mostra a do Civic).
- [x] **Ajuste (26/11/2026):** 01 Esportivo com consumo, autonomia, trip e ECO Assist alinhados à direita.

- [x] **Ajuste (26/11/2026):** Direção simplificada: carro menor e velocidade um pouco mais alta, para a traseira real do Civic não cobrir o "km/h".

- [!] **Revertido (27/11/2026):** a mudança "launcher principal de verdade" (papel de tela inicial, `stateNotNeeded`, filtros de tela inicial e do ícone separados, abrir sempre como Início) deixou a multimídia com **tela preta e uma barra ao lado ao abrir qualquer app** (Waze e Spotify rodando por trás). Desfeita por inteiro para voltar ao comportamento anterior. Investigar com calma antes de tentar de novo (provável conflito da multimídia com o launcher como tela inicial + tela dividida).

## Painel de direção evoluído (pedido do dono em 27/11/2026)
- [x] **Mantido o painel de sempre (estilo Clássico)** e acrescentados, em Config. > Painel de direção:
  - **Dois estilos novos:** **Completo** (velocímetro grande na cor do modo de condução, setas e farol, selo ECO, leituras do carro e da viagem e o Spotify com a capa) e **Cartões** (velocidade em destaque e tudo em cartões: rpm, motor, tensão, combustível, consumo, autonomia, viagem, média, clima e Spotify).
  - **Fundo:** transparente (o mapa aparece por trás, como sempre) ou **escuro** (opaco, mais legível ao sol).
  - **Largura:** 22%, 28%, **30%**, 36%, **40%** e **50%** da tela (o botão de tamanho da barra do painel percorre todas). Nos estilos novos, **quanto mais largo, mais informações**: estreito mostra o essencial; a partir de ~400 dp entram rpm, viagem, média e o selo ECO; a partir de ~520 dp, 3 colunas com tensão, tempo de viagem e clima.
  - Em faixa (topo/baixo), velocidade, setas e farol, leituras e Spotify lado a lado.
- Observação: o painel fica **por cima** do Waze (o Waze continua em tela cheia por trás); o Waze não encolhe para a outra metade, porque isso só a tela dividida do sistema faz.
- [x] **Validação do OBD real (27/11/2026):** o Veepeak OBDCheck BLE+ conectou sozinho no Civic, sem parear e sem configurar; temperatura do motor e rotação chegaram na hora, com o carro parado.
- [x] **Análise do adaptador (27/11/2026):** nova aba **Análise** em Diagnóstico. (1) **Varredura:** pergunta todos os PIDs que o carro diz suportar (0100…01E0) com o valor traduzido, mais **marcha (01A4)** e **hodômetro (01A6)** mesmo fora da lista, VIN/calibração/módulo (modo 09), versão e protocolo do ELM327, tensão e o tráfego CAN da tomada. (2) **Teste guiado:** Base (tudo desligado, em P), setas, pisca-alerta, lanterna, farol baixo/alto, freio, marchas R/N/D/P, porta e cinto; cada passo escuta o CAN por 5 s e mostra os bytes que mudaram em relação à base. (3) **Enviar relatório** grava tudo em `civic_relatorios` para análise. Próximo: com o relatório, ligar setas/farol automáticos e **estacionar sozinho quando a marcha for para P**.

## Notificações do celular na launcher via Bluetooth (pedido do dono em 27/11/2026)
- [—] **Descartado pelo dono (04/12/2026): o celular dele é iPhone.** A proposta abaixo dependia de um app companheiro Android com `NotificationListenerService`, que não existe no iOS (nenhum app lê as notificações de outros apps). A alternativa seria o ANCS (notificações do iPhone por Bluetooth LE a um acessório), mas exige pareamento BLE à parte, é trabalhosa, limitada para responder e pode conflitar com o adaptador de CarPlay da multimídia. Além disso, o próprio CarPlay já mostra avisos de mensagens e ligações e o Siri lê e responde por voz. Só reavaliar se o dono passar a usar Android, ou como teste pequeno de leitura do ANCS. Análise original, mantida como registro:
Ideia: o celular conectado por Bluetooth à multimídia manda para a launcher as notificações que recebe (WhatsApp, Telegram, SMS, ligações, apps de banco…), e a launcher mostra um aviso discreto.

**Viabilidade no Android: alta.**
- O Android não envia as notificações de outros apps sozinho pelo Bluetooth. O perfil de carro MAP envia só SMS/MMS, e muitas centrais nem o usam. Por isso precisa de um **app companheiro no celular** (pequeno, nosso).
- O companheiro usa o **acesso às notificações** (`NotificationListenerService`, o mesmo que a launcher já usa para a capa do Spotify) e manda app, título, texto e hora para a multimídia.
- **Transporte:** Bluetooth clássico (RFCOMM/SPP) ou BLE, com a launcher como servidor. Funciona ao mesmo tempo que a ligação de áudio/viva-voz já pareada e **não depende de internet**, o que é bom para a multimídia, que tem internet limitada fora da garagem. Plano B: pela nuvem (Supabase), quando houver internet.
- Dá também para **responder ou descartar** pela launcher (ações da notificação, como a "Resposta rápida" do WhatsApp) e para filtrar os apps que aparecem.
- Cuidados:
  - No Android 13+ um app instalado fora da Play Store precisa de "Permitir configurações restritas" para ganhar o acesso às notificações. É um passo único, a explicar na instalação.
  - Otimização de bateria: o companheiro roda como serviço com a notificação fixa.
  - Conexão automática quando o celular se aproxima do carro.

**Viabilidade no iPhone (iOS): média, com limites.**
- No iOS nenhum app consegue ler as notificações de outros apps: um companheiro como o do Android **não é possível**.
- O caminho oficial é o **ANCS** (Apple Notification Center Service), o serviço por BLE que os relógios inteligentes usam. O iPhone envia **todas as notificações** (app, título, texto) a um acessório BLE pareado, e dá para responder com as ações positiva/negativa (atender, recusar, marcar como lida).
- Na multimídia isso exige que a launcher funcione como acessório BLE: anunciar o pedido do serviço ANCS e parear com o iPhone. Riscos:
  - o chip Bluetooth da multimídia (Spreadtrum/Unisoc) precisa permitir o **modo periférico BLE** (anunciar). Muitos rádios genéricos não permitem;
  - a solicitação de serviço no anúncio só tem API pública a partir do Android 12;
  - o pareamento BLE é separado do pareamento de áudio já existente.
- Alternativa limitada: o perfil MAP do iPhone envia SMS/iMessage para centrais compatíveis (só mensagens, sem WhatsApp).
- Responder por texto no iPhone não é possível por nenhum desses caminhos.

**Passos sugeridos:**
1. **Diagnóstico de Bluetooth** na launcher: versão do Android da multimídia, suporte a anúncio BLE (`isMultipleAdvertisementSupported`, `bluetoothLeAdvertiser`), Bluetooth clássico e perfis já conectados. Relatório na nuvem, como na análise do adaptador.
2. **MVP Android:** companheiro com o acesso às notificações enviando pelo RFCOMM. A launcher mostra um aviso no topo (ícone do app, remetente, 1 linha) e uma lista na central de avisos (sino).
3. **iPhone (se o diagnóstico permitir anúncio BLE):** cliente ANCS na launcher.
4. **Segurança ao dirigir:** com o carro em movimento, mostrar só app e remetente (texto escondido ou lido em voz alta), sem teclado. Texto completo e respostas só parado ou em P (quando a marcha vier do OBD). Lista de apps permitidos e modo "não perturbe" no modo direção.
- [x] **OBD parou de conectar + aviso ⚠ escondido (28/11/2026):** (1) **Registro da conexão do OBD** em Diagnóstico > Análise: cada tentativa com o motivo (Bluetooth desligado, adaptador não visto na busca, erro 133/8/19, sem resposta ao ATZ…), botões **Reconectar agora** e **Esquecer e procurar**; vigia de 30 s para a conexão não ficar presa em "conectando"; a cada 4 tentativas faz uma busca para ver se o adaptador está anunciando; após 4 falhas seguidas o registro vai sozinho para a nuvem (`civic_relatorios`, tipo `conexao_obd`). (2) **Leitor das notificações da multimídia** (a central não mostra a gaveta): lista as ativas e as que saíram em Diagnóstico > Análise e em Configurações, e envia as novas para a nuvem (tipos `notificacoes_ativas` e `notificacao_sistema`).
- [x] **Causa do OBD parado (28/11/2026):** o registro enviado mostrou **"Bluetooth DESLIGADO na multimídia"**: o Bluetooth do Android da central estava desligado. O ícone da barra da central pode continuar aceso, porque o viva-voz usa outro módulo. Agora o app **tenta religar o Bluetooth sozinho** (no máximo a cada 2 min). O botão **Adaptador** da tela do OBD virou o painel **Adaptador OBD**: mostra o motivo, tem os botões **Ligar Bluetooth**, **Reconectar agora** e **Procurar adaptadores**, e as últimas linhas do registro. A investigar: o que desliga o Bluetooth (suspeitos: Tlink5/zlink do CarPlay/Android Auto sem fio e o CarMate). Visto também: aviso do Play Protect sobre o app "Car Choose" da central.
- [x] **Tela lenta enquanto o OBD conectava (28/11/2026):** o registro mostrou o Bluetooth religado pelo app às 13:20 e várias buscas sem o Veepeak; só apareceram outros aparelhos (fita de LED ELK-BLEDOM, relógio Amazfit). O adaptador demorou 1 a 2 min para acordar e anunciar. A lentidão vinha da busca: a cada anúncio Bluetooth recebido (dezenas por segundo), o app perguntava ao sistema o nome do aparelho na thread da tela. Agora usa só o nome do próprio anúncio, trata cada aparelho uma vez por busca e busca no modo equilibrado. O endereço do adaptador passa a ser **guardado ao conectar**, então nas próximas vezes conecta direto, sem busca.
- [x] **Reconexão automática do OBD tão rápida quanto o botão (28/11/2026):** o automático demorava porque as tentativas espaçavam (15 s → 30 s → 60 s → 2 min) enquanto o Bluetooth estava desligado e o adaptador dormia. O botão zerava isso. Agora:
  - na abertura do app o Bluetooth é ligado na hora;
  - quando o Bluetooth liga, a tela acende ou uma conexão boa cai, o app entra no **modo rápido**: tenta a cada 5 s por 5 min, conectando direto no endereço guardado (como o botão).
  - O painel **Adaptador OBD** ganhou o atalho **Analisar o que o carro informa** (vai direto para Diagnóstico > Análise).
  - **Medidor de travamentos:** se a tela ficar presa por mais de 1 s, o app registra a duração e o trecho de código que travou e envia para a nuvem (tipo `travamento`), para a correção ser certeira.
- [x] **OBD não conectava na 1.1.60 (28/11/2026), corrigido:** o registro mostrou que o app **nunca tinha o endereço do Veepeak guardado** (as versões antigas não guardavam o endereço quando achavam o adaptador pela busca, e o "Esquecer" apagou o resto). Por isso ele dependia só da busca. No modo rápido a busca recomeçava a cada 5 s, mas o Android **bloqueia em silêncio** quem inicia mais de 5 buscas em 30 s, e um temporizador antigo encerrava a busca nova antes da hora. Resultado: buscas vazias ("nenhum aparelho com nome"). Correções:
  - endereço guardado ao conectar; com ele, **conexão automática do sistema** (autoConnect): o Android conecta sozinho no instante em que o adaptador liga, sem busca, e a launcher já abre "aguardando" o OBD;
  - sem endereço, tenta primeiro os aparelhos pareados com nome de OBD, depois a busca: no mínimo 25 s entre buscas, 12 s cada, temporizador corrigido, nome do sistema quando o anúncio não traz nome, e o registro conta os aparelhos sem nome;
  - Bluetooth desligando descarta a conexão pendente, e ela recomeça quando o Bluetooth religa.
- [x] **OBD pelo Bluetooth clássico + diagnóstico da abertura automática (28/11/2026):**
  - O Veepeak passou a aparecer **pareado no Android** ("VEEPEAK 66:1E:87:05:19:7C"), e o app só falava BLE: dava tempo esgotado e erro 133. O app agora também conecta pelo **Bluetooth clássico (porta serial SPP)**, o mesmo caminho do Car Scanner e do Torque, numa thread separada que não trava a tela. Com o adaptador pareado, alterna clássico e BLE; na lista "Procurar adaptadores", um aparelho pareado conecta pelo clássico.
  - **Abertura automática:** em Configurações > "Ao ligar a multimídia" aparecem a tela inicial padrão do Android (com o botão **Escolher o Civic Renatin como tela inicial**, que é como os launchers da Play Store abrem sozinhos), a permissão "Sobrepor a outros apps" e as últimas aberturas. Cada evento vai para a nuvem (tipo `abertura_launcher`: multimídia ligou ou acordou, app aberto, há quanto tempo a multimídia e o app estavam ligados), para saber se a central reinicia ou só suspende e se o app sobrevive.
- [x] **Home: Notificações e Análise geral (28/11/2026):** dois botões no canto inferior esquerdo da Home.
  - **Notificações** (ícone com contador): janela com as não lidas, os avisos do Civic Renatin e as notificações da multimídia agrupadas por app (ícone, título, texto, "há 5 min"), e o botão **Limpar todas** (apaga os avisos e as notificações da multimídia que podem ser apagadas).
  - **Análise geral**: um clique lê tudo e grava um relatório único (`civic_relatorios`, tipo `analise_geral`):
    - multimídia: modelo, Android, memória, disco, tempo ligada;
    - app: versão e travamentos;
    - launcher: tela inicial padrão, sobrepor, acesso às notificações, permissões, serviço, economia de bateria, aberturas;
    - rede e nuvem;
    - Bluetooth: ligado e aparelhos pareados;
    - OBD: situação, registro, dados e, se conectado, a varredura completa (marcha, hodômetro, VIN, CAN);
    - notificações.
    - Mostra o resultado com ✓/⚠/✗.
- [x] **Resultado da Análise geral (28/11/2026, 18:43):**
  - **OBD conectou** pelo BLE (ELM327 v2.2, protocolo CAN 29 bits 500k). O Bluetooth clássico falhou porque o Veepeak não está mais pareado.
  - **Launcher:** é a tela inicial padrão e abriu sozinha como Início às 19:06. A central não reinicia (estava ligada havia 71 h): só "dorme" e fecha os apps ao desligar a chave.
  - **Carro (39 leituras):** nível do tanque, **% de etanol (0152)**, combustível "flex rodando com etanol", OBD Brasil (OBDBr-2), tensão do módulo, MAF, pedal, calibração da central 37805-R2A-M710 (PCM).
  - **Não informa:** marcha (01A4), hodômetro (01A6) e chassi/VIN (0902 fora da lista do modo 09).
  - **Teste guiado: 0 quadros** em todos os passos. O monitor do CAN só lia IDs de 11 bits no protocolo do carro (29 bits). Corrigido: agora escuta em 11 bits/500k e no protocolo do carro, e lê IDs de 11 e 29 bits. **Repetir o teste guiado.**
  - Ruído removido: a central repete o aviso "Bluetooth ligou" a cada ~2 min mesmo ligado; agora só é registrado sem o OBD conectado.
- [x] **OBD mais rápido e notificações novas (29/11/2026):**
  - **OBD:** a conexão com o adaptador conhecido usava a conexão automática do Android (autoConnect), que procura em modo de economia e podia levar minutos. Agora, nos primeiros 5 min depois de abrir o app, ligar o Bluetooth ou acender a tela, faz **conexão direta** (1 a 3 s com o adaptador ligado), com nova tentativa a cada ~12 s. A automática fica só para depois. O registro mostra "OBD pronto em X s" e vai para a nuvem a cada conexão.
  - **Notificações:** painel lateral que entra pela direita, com:
    - chips de filtro por app (com ícone e contagem);
    - seções Hoje / Ontem / Anteriores;
    - cartões com o ícone do app (avisos do Civic com ícone por tipo: vaga, manutenção, combustível, alerta), hora relativa e X para dispensar cada uma;
    - "Limpar todas" no topo e tela "Tudo em dia" quando não há nada.
- [x] **Launcher na frente ao ligar o carro (29/11/2026):** mesmo como tela inicial padrão, ao ligar o carro aparecia a tela do fabricante. A central fecha os apps ao desligar a chave e, ao ligar, abre a tela dela direto, sem passar pelo "Início". Os registros mostram a central ligada há dias (só dorme) e o app recriado do zero. Correções:
  - **Abertura garantida pela acessibilidade:** o serviço "Civic Renatin: abrir sempre o launcher" percebe quando a janela de outro launcher aparece (usa só o nome do app) e traz o Civic Renatin para a frente. Abrir o launcher do fabricante pela lista de Apps é respeitado por 10 min. O sistema religa esse serviço quando a central acorda, e ao religar ele também abre o launcher.
  - Processo recriado com a tela acesa depois de mais de 1 min apagada abre o launcher (antes isso só funcionava se o app tivesse ficado vivo).
  - Config. > Ao ligar a multimídia mostra a situação da acessibilidade com o botão para ligar; a Análise geral confere esse item.
- [x] **Teste guiado perdido + OBD rápido confirmado (29/11/2026):**
  - O teste guiado de 12:21 capturou sinais (ex.: na lanterna, IDs 039, 091 e 13C mudaram), mas **o relatório não chegou ao banco**: a atualização instalada às 12:24 reiniciou o app e as capturas só existiam na memória.
  - Agora as capturas e a varredura **ficam gravadas no aparelho** (sobrevivem a atualização e ao desligar do carro) e **vão sozinhas para a nuvem** 20 s depois da última captura.
  - Confirmado no registro: "OBD pronto em 2 s".
- [x] **Alerta falso de alternador (29/11/2026):** o Civic G9 tem carga inteligente: com a bateria cheia e pouco consumo (parado, em marcha lenta), o alternador quase para e a tensão fica em 12,5 a 12,9 V, o que é normal. Rodando, sobe para ~14,1 a 14,3 V (visto na Análise geral). O alerta disparava abaixo de 13,2 V em 30 s; agora só abaixo de 12,3 V (a bateria descarregando de verdade) por 3 min seguidos.
- [x] **Sinais do carro no histórico da viagem + estacionar pelo P (29/11/2026):**
  - **Aprendizado automático:** a cada passo do teste guiado, o app descobre sozinho qual mensagem da rede do carro é cada sinal: setas, lanterna, farol baixo e alto, freio, porta, cinto e marchas P/R/N/D. Ele compara cada passo com a Base e com todos os outros. Os sinais encontrados passam a ser lidos durante as viagens; a seção "Sinais aprendidos" da Análise mostra o resultado.
  - **Histórico da viagem:** `civic_viagens.sinais` traz setas por lado, pisca-alerta, faróis, cinto do motorista, porta, freio, tempo em cada marcha, ré, trocas e os dados do motor (temperaturas, tensão, tanque, carga, acelerador, correção de combustível, códigos de falha). Eventos novos na linha do tempo: pisca-alerta, andando sem cinto, porta aberta andando, código de falha, câmbio em P.
  - **Câmbio em P:** P por 15 s com o carro parado marca a vaga, encerra a viagem e envia tudo para o banco. A próxima viagem só começa ao sair do P ou andar.
  - **Passageiros:** o Civic 2012 só tem o aviso de cinto do motorista, então o dos passageiros não deve estar na rede. Se o teste mostrar algo, entra depois.
  - **Depende de refazer o teste guiado** (o de 29/11 se perdeu na atualização).
- [x] **Fim da viagem pelo câmbio em P ou N (29/11/2026):** a viagem vai do motor ligado até o instante em que a alavanca vai para **P ou N** com o carro parado: o tempo e os km param ali. Como a central apaga segundos depois de desligar a chave (sequência do dono: N, freio de mão, P, desliga), tudo é enviado **na hora**:
  - a viagem sai sem os endereços (fila gravada em disco na hora) e é reenviada em seguida com os endereços (o banco sobrescreve a mesma viagem);
  - a vaga: em **P na hora**, em **N depois de 5 s** (um N no semáforo não vira estacionamento);
  - se o carro voltar a andar em até 3 min, a viagem é **retomada** (era só uma parada), sem abrir outra;
  - parado, o app confere a alavanca a cada volta da leitura (antes, a cada 3).
- [x] **Teste guiado de 30/11 gravado + conferência ao vivo (30/11/2026):**
  - Relatório no banco (`civic_relatorios` id 103) com os 14 passos e 12 sinais aprendidos.
  - **Qualidade baixa:** sem filtro, a 500k o ELM327 perde mensagens ao acaso (vários IDs "somem" e "aparecem" entre passos sem relação com o comando; a seta direita teve só 4 IDs). Parte das regras aprendidas pode ser coincidência (ex.: P em ID 156, que parece um valor que varia com o tempo).
  - **Correções:**
    - captura nova: descobre os IDs e lê **cada um com o filtro do adaptador** (leitura completa, ~15 s por passo); linhas emendadas pelo Bluetooth são descartadas;
    - leitura dos sinais na viagem também por ID filtrado;
    - nova **conferência ao vivo** na Análise: indicador aceso ou apagado de cada sinal e botões **Confere / Errado**.
  - Só os sinais **conferidos** vão para o histórico e encerram a viagem em P/N, para evitar aviso de estacionamento falso num semáforo.
- [x] **A/C e piloto automático (30/11/2026):** três passos novos no teste guiado: **A/C ligado**, **A/C desligado** e **Piloto automático** (botão CRUISE MAIN). O A/C é aprendido só comparando "ligado" com "desligado", porque nos outros passos ele podia estar ligado. Os dois entram na conferência ao vivo e, depois de conferidos, no histórico da viagem: `ar_condicionado_s`, `piloto_automatico_s` e `piloto_automatico_vezes`.
- [x] **Dados piscando e travamentos (30/11/2026):** os registros da nuvem mostraram:
  - **Travamentos de 30 s e 29 s** logo depois de ligar a central: a viagem em andamento (com a série de até 240 pontos) era transformada em texto e gravada **a cada leitura do OBD**, na thread da tela. Agora grava no máximo a cada 15 s, fora da tela.
  - **Chamadas ao sistema de áudio** (volume automático) a cada leitura travavam de 6 a 9 s com a central ocupada: agora no máximo a cada 2 s.
  - **Rpm piscando para 0 com o carro andando** (e, com ele, o consumo): depois de escutar a rede do carro, o app voltava ao protocolo com busca automática ("A7"), a leitura seguinte falhava e o rpm virava 0. Correções:
    - volta ao protocolo fixo, com uma consulta de aquecimento;
    - uma falha isolada mantém o último rpm (só 3 seguidas = motor desligado);
    - no uso normal, a rede só é escutada para os sinais já conferidos.
  - **Conferência ao vivo:** lê todos os sinais só com a tela da Análise aberta. Cada sinal mostra a avaliação da análise de 30/11 (provável, possível, duvidoso, provavelmente errado), para conferir sem refazer o teste: marcar Confere ou Errado e refazer só os errados.
- [x] **Análise: Salvar na nuvem e Limpar teste à vista (30/11/2026):** barra fixa no topo da aba Análise, que não rola, com:
  - a situação: "⚠ Há capturas ainda não salvas na nuvem" ou "✓ Salvo na nuvem: relatório nº X de dd/MM às HH:mm" (lido de volta do banco, não só "enviado"), e quantos passos foram capturados;
  - o botão **Salvar na nuvem**, que envia e confere no banco;
  - o botão **Limpar teste**, que pede confirmação e avisa se há algo não salvo. Os sinais já conferidos continuam valendo.
  - O envio automático continua e também confere no banco.
- [x] **Passos feitos em D e teste ao vivo guiado (30/11/2026):**
  - No relatório nº 115, a mensagem 0x188 do câmbio mostra que os passos **Cinto, Porta, A/C ligado e A/C desligado foram feitos em D**. As capturas de **Marcha D e Marcha N vieram vazias**.
  - O aprendizado agora **compara cada passo só com os feitos na mesma marcha**: os passos em D não confundem o resto, sem precisar refazer. As capturas vazias são ignoradas, e as marchas são aprendidas por todos os passos feitos em cada uma.
  - A lista de passos marca "(em D)" e "(vazio)". Só os vazios precisam ser refeitos.
  - **Teste ao vivo guiado:** botão **Testar** em cada sinal. O app pede o comando ("Ligue a seta para a ESQUERDA"), espera o sinal acender, pede para desfazer e espera apagar. Ao fim diz se está **certo** ou **errado** (e o que mais mudou junto) e marca com um toque.
- [x] **Conferência aos poucos (30/11/2026):** cada sinal é testado sozinho (botão Testar), com a linha de progresso "X certos · Y errados · Z a testar" e o próximo sugerido. Cada resultado fica no aparelho e vai na hora para a nuvem (`civic_relatorios`, tipo `sinais_conferidos`, com a lista de certos, errados e as regras), mesmo sem capturas no aparelho. Dá para continuar outro dia de onde parou.

## Câmera do carro AZDOME M550 Pro (pedido do dono em 01/12/2026, em andamento)
- [x] **Etapa 1: sondagem.** A câmera usa chip Novatek. Câmeras Novatek costumam ter uma API HTTP em 192.168.1.254 (`/?custom=1&cmd=...`, resposta em XML) e às vezes vídeo ao vivo por RTSP (`rtsp://192.168.1.254/liveRTSP/av4`). O manual da M550 Pro, porém, diz que o Wi-Fi é só para baixar vídeos e que o app não mostra ao vivo. Na Análise (e em Config.), **"Testar a câmera"** conecta a multimídia no Wi-Fi da câmera só durante o teste (a internet segue pelos dados móveis) e testa:
  - o endereço da câmera e as portas abertas (80, 554, 8192, 3333…);
  - os comandos HTTP 3016 (viva), 3012 (versão), 3014 (estado), 3017 (espaço), 3015 (lista de arquivos) e 2016;
  - os caminhos RTSP do vídeo ao vivo.
  - O resultado vai para a nuvem (tipo `camera`).
- [~] **Etapa 2 (parcial, 04/12/2026):** *feito:* **atalho na Home** (ícone de câmera ao lado das notificações) que abre o vídeo ao vivo direto, e botão **Foto** no vídeo ao vivo (copia o quadro da tela e salva em Imagens/Civic Câmera; sem permissão extra no Android 10+). *Sondagem ampliada* (mais portas, como FTP 21, 8080, 8899, 5000, e mais caminhos HTTP) para achar como a câmera lista e entrega os vídeos. **Falta (depende de descobrir a API da câmera, ver o item "Comandos HTTP" abaixo):** lista e download dos vídeos (ex.: trecho de colisão ou SOS) e situação da câmera (gravando, espaço livre). Rodar "Testar a câmera" de novo no carro e olhar o relatório `camera`.
- [x] **Gravação do vídeo da câmera em situação de perigo (04/12/2026, experimental, a validar no carro):** Config. > Câmera: "Gravar nos eventos" (desligado por padrão). Quando a caixa-preta dispara (frenagem brusca, possível colisão, SOS, alerta crítico), o app entra no Wi-Fi da câmera, lê o RTSP da câmera 1 e grava um MP4 só com imagem (20, 30 ou 45 s) em Filmes/Civic Câmera, guardando os 12 mais recentes; botão de teste na mesma tela. **Limites:** grava só o *depois* do evento (o *antes* é do gravador de ciclo da própria câmera, que trava o arquivo no sensor de impacto); a conexão no Wi-Fi leva de 5 a 20 s e usar o Wi-Fi da central pode derrubar o CarPlay sem fio; sem áudio; depende da caixa-preta estar ligada.
- [x] **Câmera: não conectou (01/12/2026).** Três tentativas no Wi-Fi 5G (`M550Pro_065f38_5G`) terminaram em "não conectou". A sondagem agora registra:
  - se a central tem Wi-Fi 5 GHz e se enxerga a rede da câmera (faixa e sinal);
  - quanto tempo levou para falhar.
  - Ela também usa a conexão feita à mão: se a central já estiver no Wi-Fi da câmera, testa direto.
  - A tela diz o motivo provável: sem 5 GHz, trocar a câmera para 2,4G; recusa na hora, ligar à mão.
- [x] **Sinais identificados com certeza (01/12/2026):** as capturas filtradas do relatório nº 115 vieram limpas e seguem o padrão das mensagens da Honda:
  - **setas:** 0x294 byte 0 (esquerda 0x20, direita 0x40);
  - **luzes:** 0x1A6 byte 0 (lanterna = 1, farol baixo = 2);
  - **A/C:** 0x1A6 byte 2 bit 0x40;
  - **piloto automático (botão principal):** 0x1A6 byte 5 bit 0x80;
  - **freio:** 0x17C byte 4 bit 0x01;
  - **porta do motorista:** 0x405 byte 1 bit 0x02 (mensagem lenta, ~1 por segundo);
  - **câmbio:** 0x188 byte 3 (01 P, 02 R, 04 N, 08 D).
  - Ficam fixos (`RegrasCivicG9`); o aprendizado não os troca. **Ainda sem sinal:** cinto (0x305 não mudou ao afivelar) e farol alto. O pisca-alerta sai das duas setas acesas juntas.
  - **Por que o teste ao vivo acusava outros itens:** a leitura tratava "mensagem não apareceu na escuta" como "desligado", e mensagens lentas, como a do cinto e a da porta, ficavam piscando sozinhas. Além disso, regras aprendidas erradas (cinto em 0x42D, piloto em 0x3D7) mudavam com ruído. Correções:
    - sem leitura nova, o sinal mantém o valor anterior;
    - mensagens lentas são escutadas por mais tempo;
    - no teste, "mudou junto" só conta para sinais confiáveis e quando se repete em 2 leituras seguidas.
- [x] **Câmera: conectou e tem vídeo ao vivo (01/12/2026).** Sondagem de 07:53 (relatório nº 149):
  - a central tem Wi-Fi 5 GHz e enxerga a câmera (−51 dBm); a câmera fica em **192.168.1.1**, com as portas 80 (HTTP) e 554 (RTSP);
  - **vídeo ao vivo funciona**: `rtsp://192.168.1.1/liveRTSP/av4` (câmera 1, H.264 com áudio) e `liveRTSP/av5` (câmera 2), servidor LIVE555;
  - os comandos HTTP foram bloqueados pelo próprio Android (HTTP sem criptografia é proibido por padrão).
  - **Correções:**
    - HTTP liberado só para os endereços da câmera (`res/xml/rede_segura.xml`; o resto continua só HTTPS);
    - botão **Ver ao vivo**: câmera 1 ou 2, player Media3 só com o RTSP, pela rede da câmera, com a internet seguindo pelos dados móveis.
  - Próximo: rodar a sondagem de novo para ler os comandos HTTP (lista de vídeos, espaço, estado) e decidir atalho na Home, vídeo na colisão/SOS e download.
- [x] **Alternador, abastecimentos falsos e farol alto (01/12/2026):**
  - **Alternador (12,2 V):** falso positivo. Parado em marcha lenta, a carga inteligente do Honda baixa a tensão para 12,2 a 12,9 V, ainda mais com A/C, multimídia, câmera e Wi-Fi ligados; rodando, ela volta a ~14,1 V, como mostrou a Análise geral. O alerta agora só dispara **abaixo de 12,0 V por 5 min seguidos**.
  - **Abastecimentos falsos:** 10 lançamentos automáticos de 28/11 a 01/12 eram oscilação do sensor do tanque com o carro parado (leituras de 67% a 94% no mesmo tanque, sem abastecer). Foram marcados como removidos na nuvem e o app os apaga do aparelho uma vez. Detecção nova:
    - só conta leituras com o carro andando (acima de 15 km/h);
    - usa a mediana de 9 leituras;
    - exige subida de 12 pontos ou mais;
    - a subida vira um candidato, e o abastecimento só é registrado se o nível continuar alto **depois de 3 km rodados**.
  - **Farol alto:** só funciona com o farol baixo ligado. O passo do teste guiado e o teste ao vivo agora pedem o farol baixo primeiro, e o aprendizado compara só com o passo do farol baixo.
- [x] **Launcher com CarPlay / Android Auto (01/12/2026):** o monitoramento roda em segundo plano (serviço fixo com GPS, OBD, viagem, estacionamento, telemetria e vigia da nuvem), então continua com o CarPlay/AA na frente. Ajustes:
  - a "abertura garantida" (acessibilidade) **nunca tira o CarPlay/Android Auto da frente** (Tlink/zlink, Carlinkit, Autokit, AutoLink, Android Auto…), mesmo que eles se declarem tela inicial;
  - botão **"Liberar da economia de bateria"** em Config. > Ao ligar a multimídia, para o Android não fechar o app depois de horas em segundo plano.
  - **Limite:** o "Ver ao vivo" da câmera usa o Wi-Fi da central, que o CarPlay/AA sem fio também usa: os dois juntos podem derrubar o CarPlay.
- [x] **Câmera ao vivo funcionando, mas lenta para abrir (01/12/2026, 12:46):** as duas câmeras abriram com imagem. A conexão no Wi-Fi da câmera levou de 5 a 20 s (a primeira tentativa de 12:44 falhou e a segunda conectou). O app agora:
  - mede cada etapa (Wi-Fi conectado, player criado, primeiro quadro) e envia à nuvem (`civic_relatorios`, tipo `camera_ao_vivo`), para ver onde a demora está;
  - reduz o buffer inicial do player (o padrão esperava ~2,5 s antes do primeiro quadro);
  - avisa na tela em qual etapa está.
- [!] **Comandos HTTP da câmera:** o servidor da câmera (192.168.1.1:80) responde **404 a todos os caminhos** testados (`/?custom=1&cmd=…`, `/DCIM/`…). Ela não usa a API padrão das câmeras Novatek. Ver lista de vídeos, espaço livre e trocar a senha do Wi-Fi pelo app dependem de descobrir a API dela (por exemplo, analisando o tráfego do app da AZDOME); o vídeo ao vivo já funciona.
- [x] **Layout OBD "Modular + Comandos" e sinais mais rápidos (01/12/2026):**
  - Novo layout no seletor do OBD (**Layout › Modular + Comandos**): a cara do Modular (velocímetro, leituras, Spotify) com um painel **"Comandos do carro"** com todos os sinais monitorados: seta esquerda e direita, pisca-alerta, lanterna, farol baixo e alto, freio, cinto, porta, ar-condicionado, piloto automático e câmbio P/R/N/D.
  - Cada comando mostra verde quando ligado, cinza quando desligado, "sem leitura" ou "não mapeado" (ainda sem mensagem identificada), e se já foi conferido (✓) ou está "a conferir". À direita, contadores da viagem (setas, pisca-alerta, freadas). **Pedal do acelerador (06/12/2026):** cartão com barra 0 a 100 % ao lado do Freio (PID 0149 se o carro informar, senão a borboleta 0111; lido a toda volta com esta tela aberta) e, na viagem, `pedal_pisado_s`, `pedal_max_pct`, `pedal_medio_pct`, `pedal_fundo_vezes` e `pedal_e_freio_s`; contador "Acelerador a fundo" ao lado de "Freadas". A caixa-preta ainda não grava o pedal.
  - **Latência das setas (4 a 5 s):** a cada volta o leitor trocava de protocolo, lia cada mensagem e voltava ao protocolo do motor. Agora, com essa tela (ou a Análise) aberta e o carro parado, ele fica em **rajada de escuta**: lê a seta (0x294) toda volta e os outros IDs em rodízio, sem voltar ao motor a cada volta (~1 s por volta). Andando, o comportamento é o de antes (só sinais conferidos).
- [x] **Chave de luzes em sequência e farol de neblina (01/12/2026):** na chave do Civic G9 o anel de luzes passa por lanterna → farol baixo, e um segundo anel liga a neblina. Mudanças:
  - com o **farol baixo ligado, a lanterna também aparece ligada** (a chave passa por ela);
  - novo sinal **Farol de neblina**: passo novo no teste guiado ("com o farol baixo ligado, gire o outro anel para a neblina"), tile no layout Modular + Comandos, teste ao vivo e histórico da viagem (`neblina_s`);
  - os passos de lanterna e farol baixo agora pedem para girar o anel até a posição e parar ali; no aprendizado, os passos de neblina e farol alto contam como "farol ligado" (não confundem a lanterna nem o farol).
- [x] **Refazer só o que ficou errado + farol alto e cinto (01/12/2026):**
  - Sinais marcados como **errados ou sem identificação** agora têm o botão **Refazer**, que abre só os passos daquele sinal, cada um com a instrução e o botão Capturar. Quando o app identifica o sinal, aparece a regra e dá para tocar em Testar. Não precisa limpar o teste.
  - **Farol alto:** a captura de 01/12 (relatório nº 195) veio **vazia**. Novo passo **"Base com farol"** (farol baixo já ligado, em automático ou na posição de farol, sem o alto); o passo do farol alto compara só com ele, como o dono pediu: o único movimento é ligar o farol alto.
  - **Cinto:** nas capturas de 01/12, a mensagem 0x405 byte 2 teve o bit 0x04 ligado com o cinto desafivelado (base e porta) e desligado com o cinto afivelado. Entrou como **candidata** (a conferir): o app marca "afivelado" quando esse bit está desligado. A tela já deixa testar.
  - A captura do teste guiado agora lê sempre as mensagens lentas (cinto e porta, 0x305 e 0x405), tenta duas vezes a descoberta quando vem vazia e passa a ler até 60 IDs (antes 40). Na tela de comandos, porta e cinto são lidos a cada 3 voltas (antes 5).
- [x] **Farol alto invertido, câmbio S, pisca-alerta e cinto (01/12/2026, 15:13):**
  - **Farol alto (e neblina) "ligados" sem estarem:** o aprendizado tinha pegado a mesma regra (0x156 byte 1) para os dois, um byte que só varia de valor (nos outros passos ele assume mais de 10 valores diferentes). Agora:
    - byte com mais de 8 valores nos outros passos (contador ou valor analógico) nunca vira regra;
    - farol alto e neblina são comparados com **todos** os outros passos (nos outros eles estão desligados);
    - regra aprendida que o aprendizado deixa de propor e que ninguém conferiu **sai sozinha**;
    - nas capturas de 01/12 (relatório nº 210) **não há nenhum byte que separe o farol alto**: ele pode não passar pela tomada do OBD. Fica "não mapeado" até aparecer evidência.
  - **Câmbio S:** novo passo **Marcha S** no teste guiado, sinal no layout (P R N D S), teste ao vivo e histórico (`marcha_s_s`). Regra candidata (0x188 byte 3 bit 0x10), a conferir.
  - **Pisca-alerta:** o botão não mexe nos bits das setas (0x294 byte 0 fica em 0), então não dá para deduzir pelas setas: agora ele tem aprendizado próprio. Nas capturas atuais só a mensagem 0x324 mudou, e com valores de contador: sem evidência até recapturar.
  - **Cinto:** a regra candidata (0x405 byte 2 bit 0x04 desligado = afivelado) tinha sido trocada pelo aprendizado por uma regra de ruído (0x156). Candidatas em uso agora ficam protegidas do aprendizado, e a candidata do cinto voltou. Na captura de 01/12 o bit ficou ligado em base, porta, base com farol e farol alto, e desligado em cinto e neblina.
- [x] **Setas mais rápidas, também andando (01/12/2026):** a seta levava ~8 s porque, andando, o leitor só olhava os sinais a cada 3 voltas e, em cada vez, trocava de protocolo, lia e voltava ao motor; e mesmo na rajada, o ciclo gastava ~1 s em trocas de protocolo e várias consultas pesadas do motor entre as rajadas. Agora, com a tela **Modular + Comandos** aberta (parado ou andando):
  - a rajada de sinais roda sempre, de 2,5 s, com a seta (0x294) em toda volta;
  - cada leitura usa 110 ms (as mensagens chegam 13 a 20 vezes por segundo; as lentas, 500 ms);
  - entrar na escuta não pergunta mais o protocolo toda vez, e sair não faz mais a consulta de aquecimento (o protocolo fixo reabre sozinho);
  - as leituras pesadas do motor (temperaturas, carga, acelerador) caem para a cada 8 voltas; rpm e velocidade continuam a cada volta;
  - andando, só os sinais já conferidos são lidos.
  - A tela mostra "leitura a cada X s" (média real da volta), para ajustar.
- [x] **Revisão da volta de 01/12 (viagem 105, v1.1.89) e correções (02/12/2026):**
  - **Achado e corrigido (viagem retomada perdia os tempos):** os tempos em cada marcha, freio, ar, lanterna, piloto etc. só contavam o **último trecho** (D 67 s + R 33 s + N 2 s = 102 s, igual ao último trecho, e não os ~590 s da viagem). Ao retomar, o acumulador lia os tempos (em segundos) com o nome errado (em ms) e os sobrescrevia. Agora converte de volta.
  - **Duração:** a parada em P/N entre trechos (91 s e 24 s nessa volta) contava na duração. Agora é descontada (`pausaMs`); a viagem 105 teria ~588 s.
  - **Tensão mínima 10,7 V:** era a partida (motor de arranque). Só conta depois de 20 s de motor ligado.
  - **Aviso de viagem repetido (3 mensagens para 1 viagem):** viagem encerrada em N (pode ser só um semáforo) agora espera o P (ou 90 s) para enviar o aviso do Telegram, e não envia se o carro seguir. O fim em P continua imediato.
  - **Endereço do fim em branco (viagem e vaga):** o geocodificador falhou uma vez; a viagem agora tenta 3 vezes (a cada 15 s). A vaga em P/N sai só com coordenadas (pela pressa da central apagar): ainda sem endereço na vaga rápida.
  - **Pendente:** 2 avisos de "Carro estacionado" falsos vieram da **nuvem** (vigia): 23:28 UTC (carro andando, sem internet no trecho: GPS de 278 min atrás e posição da saída) e 00:38 UTC (GPS de 61 min). A vigia deveria ignorar posição com GPS antigo demais.
- [x] **Offline na garagem + ECON + VSA (02/12/2026):**
  - **Sem internet (garagem sem rede):** o teste dos comandos (Testar, Confere/Errado e os passos do teste guiado) sempre funcionou só com o OBD, mas o envio dos resultados exigia internet e se perdia. Agora todo relatório (análise, conferências, conexão, câmera, análise geral, notificações, travamentos) vai para uma **fila no aparelho** (`FilaRelatorios`, até 40 itens) e sobe sozinho quando houver conexão (nova tentativa a cada 30 s e logo ao sair da garagem). Relatórios do mesmo tipo de estado (análise, conferência, conexão, câmera, notificações) guardam só o mais novo. A tela mostra "⏳ N relatório(s) guardado(s)". Viagens, avisos e eventos já tinham fila própria.
  - **Modo ECON e VSA (assistente de estabilidade):** dois sinais novos, com 4 passos no teste guiado (ECON ligado/desligado, VSA ativo/desligado, comparados em par porque ficam como o dono deixou), testes ao vivo que partem do estado atual, tiles na faixa do câmbio do layout Modular + Comandos e histórico da viagem (`econ_s`, `vsa_desligado_s`, `vsa_desligado_vezes`). **ECON validado no carro pelo dono (06/12/2026): funciona.** **Marcha S (06/12/2026):** não funcionou no primeiro teste, provavelmente porque o S só se alcança passando por P, R, N e D; o passo do teste guiado e do teste ao vivo agora pede isso e a captura só no S. Regra candidata segue em 0x188 byte 3 bit 0x10; se o S não mudar essa mensagem, pode não passar pela tomada do OBD. O "assistente de direção" foi entendido como o VSA (botão VSA OFF visto na foto do volante).
- Porta aberta falsa fora do P: quadros truncados descartados, porta/cinto só mudam após 2 leituras iguais e o evento exige 2 s de porta aberta andando.
- Tile do VSA renomeado para Controle de tração (VSA).
- Tile do VSA com o ícone do painel (carro com marcas de derrapagem e OFF).
- Vigia da nuvem (civic-vigia v2) ignora vaga quando o último ponto de GPS é mais de 10 min mais antigo que o último sinal do carro (evita "Carro estacionado" falso).
- Vaga rápida em P/N: depois do aviso com coordenadas, sai um complemento "Endereço da vaga" quando houver rede.
- Tema automático também fica escuro com a lanterna acesa (sinal do carro), além do horário.
- **Tendências (feito):** bateria — novo achado "Repouso: tensão caindo" (3 partidas recentes contra as 3 anteriores, queda de 0,3 V ou mais); temperatura — o app registra a temperatura de trabalho (média e máxima) de cada ligada com 5 min ou mais de motor quente, mostra em Diagnóstico e avisa no Telegram (no máx. 1x por semana) se as 3 últimas subirem 4 °C ou mais contra as 10 anteriores (precisa de 8 ligadas).
- [~] **Tela de partida mais rápida** — *feito em 04/12/2026 (a medir no carro):* o OBD começa a conectar já no início da criação da tela, antes de montar o resto; a verificação de atualização do app e a sincronização com a nuvem esperam o OBD conectar (ou 8 s) para não disputar rede e disco com a conexão do adaptador; as filas grandes saíram do SharedPreferences (leitura inteira do XML na abertura) para o `BancoLocal`. O app agora **mede sozinho** e manda para a nuvem (`abertura_launcher`): "Home pronta em X ms". **Falta:** comparar esse tempo e o "OBD pronto em X s" antes e depois no carro (e, se precisar, `adb shell am start -W`) e adiar mais o que atrasar (clima, câmera).

## Entrega de 03/12/2026 (pedido "faça todos os itens pendentes")
- [x] **Itens B1 a B4 da Casa Tech enviados** (migration `20261203_saude_qualidade_partidas_sincronizacao.sql`, já aplicada): `civic_partidas`, `civic_estados.saude`/`qualidade`/`eletrica` e `civic_status.sincronizacao`. Catálogo em `docs/DASHBOARD-CASA-TECH.md`. As telas ficam na Casa Tech.
- [x] **Sincronização:** a fila de pontos e de eventos também tem limite em bytes (~150 KB e ~60 KB), além da contagem.
- Continuam abertos por dependerem do carro, de decisão ou de uma entrega grande à parte: validações no carro (CR-108, SMS do SOS, CR-105), câmera etapa 2 (depende da sondagem conectar), medição da partida (domingo), tipos de evento padronizados/`confidence`, qualidade de GPS e sensor, Room/SQLite, camadas, outros veículos e o assistente de IA (1.4.0).

## Nome do veículo no início de todo aviso do Telegram (pedido do dono em 03/12/2026)
- [x] **Toda mensagem do Telegram abre com `🚗 <nome do veículo>`** (ex.: "Bala de Prata" ou "Civic Renatinho"), para saber de cara se o aviso é do Civic ou do Fit. O nome vem de `civic_configuracao` (o editado na Casa Tech, senão o do app) e, na falta, do nome do cadastro do aparelho. Vale para os avisos do app (`civic-notificar`: alertas, estacionamento, SOS, colisão, geofence), a vigia da nuvem (`civic-vigia`), os lembretes (`civic-lembretes`) e o bot (`civic-bot`: comandos, resumo semanal, chuva e vinculação). A mensagem gravada em `civic_eventos` também leva o nome. Só funções da nuvem (publicadas no Supabase); o app não precisou mudar. Para mudar o nome que aparece, edite o nome do carro em Config. do app ou na Casa Tech.

## E-mail pelo Resend (pedido do dono em 04/12/2026)
- [x] **Alertas críticos e resumo semanal por e-mail** — *segredos configurados e testados em 04/12/2026; template novo "Seu carro em movimento" (enviado pelo dono) no ar na `civic-email` v3.* O resumo sai em **um único e-mail** juntando todos os aparelhos (viagens reais); a timeline marca cada viagem com um ponto (cor pela nota), agrupada por dia, com horário de início→fim, duração e distância; viagens sem endereço gravado recebem bairro/cidade pelas coordenadas (BigDataCloud) e o endereço é salvo na viagem; a ação `critico` da `civic-email` usa o mesmo visual (prévia em `docs/designs/email-alerta-critico.png`). `APP_URL` (opcional) define o botão "Abrir resumo completo". A `civic-notificar` (v20) agora delega o e-mail crítico real à ação `critico` da `civic-email`, então SOS, colisão e alerta crítico do motor usam o mesmo visual. **Alertas críticos** (SOS, possível colisão e alerta crítico do motor; simulações, testes e SOS cancelado ficam de fora) saem por e-mail pela `civic-notificar` (v18), junto com o Telegram, com o link do mapa. **Resumo semanal** pela nova função `civic-email`, aos domingos às 19h05 (pg_cron `civic-email-semanal`): distância, viagens, tempo, nota de condução, consumo, gasto e custo por km (com a variação contra a semana anterior), tabela das viagens (até 15), condução (frenagens, acelerações, excessos, marcha lenta), combustível (abastecimentos, preço do litro, consumo tanque a tanque e do OBD, nível do tanque), saúde (bateria, temperatura, alertas, manutenção) e lugares mais frequentes; um bloco por veículo que teve viagem real. Prévia em `docs/designs/email-resumo-semanal.png`. **Segredos (Supabase > Edge Functions > Secrets):** `RESEND_API_KEY` e `EMAIL_DESTINO`; `EMAIL_REMETENTE` é opcional (padrão: `Civic Renatin <onboarding@resend.dev>`, o remetente de teste, que só entrega no e-mail dono da conta do Resend). Sem os segredos nada é enviado e o resto segue igual.
- [x] **Botão "Enviar relatório" no launcher** — *04/12/2026.* Na tela inicial, o botão de envelope abre a janela "Enviar relatório" (últimos 7 ou 30 dias) e dispara a ação `relatorio` da `civic-notificar` (v21): manda o resumo por e-mail (`civic-email` v8) e o mesmo resumo em texto ao Telegram (se vinculado). A janela mostra o resultado de cada canal; a leitura da resposta espera até 75 s.

## Velocidade e prioridade do OBD (pedido do dono em 08/12/2026)
- [x] **Velocidade num só lugar** (`VelocidadeVeiculo`): se o adaptador está calado (“sem resposta há X”, > 10 s), a última velocidade do OBD é descartada e a tela usa o GPS. Antes, todas as telas misturavam OBD velho com GPS. Observação: o GPS dá a velocidade real; o painel do Civic marca ~3–8 % a mais (45 vs 49 km/h é compatível). **Feito em 08/12/2026:** Config. > Segurança > “Igualar ao painel do carro” (ajuste de 0 a 20 %, só na exibição; vale para OBD e GPS).
- [x] **Outros aparelhos Bluetooth (ex.: fita de LED ELK-BLEDOM):** o app não pode derrubar a conexão de outro app, mas agora detecta aparelhos BLE já conectados, avisa na situação do adaptador (“Atenção: … pode atrapalhar o OBD”) e registra no relatório de conexão enviado à Casa Tech. O OBD já conecta primeiro na abertura. Recomendação: desvincular/fechar o app da fita ou só ligá-la depois do OBD conectar.

## Atualização que não aparecia (08/12/2026)
- [x] **Atualizador:** falha ao baixar deixava o estado "Baixando" para sempre (o toque na versão não fazia nada) e erros eram mudos. Agora o estado volta ao normal, a tela mostra "verificando…" e o motivo da falha ao lado da versão, e, se a API do GitHub falhar (limite/bloqueio), usa a página `releases/latest` como plano B.

## Reserva de combustível (08/12/2026)
- [x] **Sinalização de reserva** (`obd/Reserva.kt`): o app avisa quando o carro entra na reserva — voz, Telegram/sino (`reserva`, no máx. 1 a cada 2 h) e ícone amarelo "Reserva" no topo da Home. Fontes: (1) o aviso do próprio carro (2 pontinhos + luz), lido do CAN **depois que o teste guiado aprender** o novo passo "Reserva de combustível" (capture só quando o aviso acender de verdade, com motor ligado e em P); (2) enquanto isso, o nível do tanque pelo OBD (PID 012F) abaixo de 12 % por 10 s, se o carro informar. Sai da reserva quando o aviso apaga ou o nível passa de 18 % por 30 s.
- [ ] **Validar no carro:** na primeira reserva, abrir Análise do adaptador e capturar o passo "Reserva de combustível"; depois reabastecer e conferir que o ícone some.

- [x] **Início "Spotify + Esportivo" com o Spotify em 50 % da tela** (08/12/2026; antes 1/3). O painel esportivo ficou na outra metade, com leituras em fileiras de 4 e fontes um pouco menores.

## Quilometragem e tempo da viagem (pedido do dono em 08/12/2026)
- [x] **Distância e tempo subcontados:** o computador de bordo cortava cada intervalo entre amostras do OBD em 5 s, mas a volta de leituras do OBD leva de 1 a 10 s, então perdia parte do km e do tempo em movimento. Agora aceita até 20 s com OBD vivo e integra pela média das velocidades (trapézio). O ajuste "igualar ao painel do carro" também vale para o km (o odômetro do painel marca a mais, como o velocímetro); consumo e alertas seguem com o valor real.
- [x] **GPS parado:** velocidade abaixo de 4 km/h vira 0 (o GPS oscilava até 7 km/h com o carro parado) e a velocidade do GPS só vale por 5 s sem novo fix.
- [ ] **Validar no carro:** comparar a viagem do app com o hodômetro parcial do painel (zerar os dois no mesmo ponto) e ajustar o percentual em Config. se preciso.

- [x] **Início "Spotify + Esportivo": Spotify em 40 % da tela** (09/12/2026; antes 50 %). A capa agora ocupa a largura toda sem esticar (proporção original) e o título, a barra de progresso e os comandos (voltar, play/pausa, próxima) ficam juntos embaixo, sobre o degradê.

## Pedido de conexão da câmera (pedido do dono em 09/12/2026)
- [x] **O Android não pergunta mais à toa:** (1) o app só pede a conexão ao Wi-Fi da câmera se a rede dela aparecer na lista de redes (a câmera não liga o Wi-Fi sozinha); no vídeo ao vivo, procura por até 4 s e, se não achar, mostra "Wi-Fi da câmera não encontrado" em vez de abrir a janela; (2) a gravação por evento (frenagem, colisão…) que pedia sozinha agora, ao ser cancelada, **pausa os pedidos automáticos** e só volta a pedir quando o dono aciona a câmera (ao vivo, testar ou gravar um trecho).

- [x] **Conexão automática com a câmera (WifiNetworkSuggestion)** (09/12/2026): Config. > Câmera > "Ligar conexão automática". O Android pede a permissão uma única vez; depois conecta sozinho no Wi-Fi da câmera sempre que ela estiver no ar (sem a janela Cancelar/Conectar). O vídeo ao vivo espera até 8 s a conexão automática antes de pedir manualmente; a gravação por evento já usa a rede quando conectada. Risco: pode derrubar o Wi-Fi da multimídia (CarPlay/Android Auto sem fio). **Validar no carro.**
