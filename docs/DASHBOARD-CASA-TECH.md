# Civic Renatin — tabelas para o dashboard da Casa Tech

Banco: projeto Supabase **CasaTechRenatin**, schema `public`. Todas as tabelas do carro têm o prefixo `civic_`.
O dashboard lê com o login OAuth do Supabase (papel `authenticated`) e **só enxerga os aparelhos vinculados ao usuário**
em `civic_acessos`. O dashboard é somente leitura, **exceto na entrada de dados** (valores de combustível, manutenção e quilometragem: ver a seção "Entrada de dados na Casa Tech"). Quem grava o resto é o app do carro (e a função `civic-notificar`).

Chave de ligação entre as tabelas: a coluna **`dispositivo`** (identifica o aparelho/multimídia).

## Tabelas

| Tabela | Para que serve | Colunas principais | Uso sugerido no dash |
|---|---|---|---|
| `civic_veiculos` (view) | Lista os aparelhos/carros do usuário logado, sem expor segredos. **Cada aparelho se identifica**: modelo, Android e nome do carro | `dispositivo`, `nome`, `criado_em`, **`aparelho`** (ex.: `Samsung SM-T295`), **`android_versao`** (ex.: `Android 12 (API 31)`), **`nome_carro`** (nome · modelo · ano configurados no app, ex.: `Dona Quiqui · Fit · 2018`), `versao_app`, `ultimo_sinal` | Seletor de veículo mostrando "nome do carro · aparelho · Android" para distinguir Civic e Fit; selo "sem sinal há X" por `ultimo_sinal` |
| `civic_estacionamentos` | **Histórico de onde o carro ficou estacionado** (um registro por vez que parou) | `data`, `lat`, `lon`, `endereco`, `idade_gps_s` (0 = posição fresca; alto = GPS defasado), `origem` (`auto`, `manual` ou `simulado` = teste com a demonstração do OBD) | Mapa com o último ponto e trilha de vagas; lista "onde parei" por data; destacar pontos com GPS defasado |
| `civic_eventos` | Alertas e avisos gerados pelo app (motor, bateria, falhas, manutenção, estacionamento) | `tipo`, `mensagem`, `enviado` (foi ao Telegram), `criado_em` | Linha do tempo de alertas; contagem por tipo; filtro por período |
| `civic_manutencao` | Plano de manutenção e situação de cada item | `id`, `nome`, `intervalo_km`, `intervalo_meses`, `ultimo_km`, `ultima_data`, `situacao` (vencido/próximo/ok), `atualizado_em` | Cartões de manutenção com semáforo; itens vencidos no topo |
| `civic_abastecimentos` | Registro de abastecimentos | `data`, `km`, `litros`, `preco_litro`, `combustivel`, `tanque_cheio` | Consumo km/l (tanque cheio a tanque cheio), gasto por mês, custo por km, preço do litro ao longo do tempo |
| `civic_estados` | **Resumo do último uso do carro**, enviado quando o carro liga de novo (um registro por uso) | `registrado_em` (quando foi o último uso), `enviado_em`, `versao_app`; motor: `tensao`, `temp_motor`, `temp_admissao`, `vel_max`, `rpm_max`, `stft`, `ltft`; combustível: `nivel_combustivel`, `consumo_medio`; falhas: `luz_motor`, `dtc`, `dtc_pendentes` (listas de códigos); viagem: `viagem_km`, `viagem_duracao_s`, `viagem_vel_media`; posição: `lat`, `lon`, `gps_em`; bateria: `bateria_repouso`, `bateria_minima`, `bateria_avaliacao` (Boa/Atencao/Fraca); **saúde do motor (OBD avançado):** `termostato_s` (segundos até 80 °C a frio), `catalisador_razao` (0 a 1; abaixo de 0,35 bom, acima de 0,65 suspeito), `marcha_lenta_desvio` (rpm; acima de 45 irregular), `dreno_v_h` (V/h de queda parado; acima de 0,02 suspeito), `km_desde_apagar` (km desde que os códigos foram apagados), `temp_cambio` (°C, se configurado), `freeze_frames` (jsonb: lista de {codigo, em, itens}), **`pneus` (TPMS, jsonb, só quando o dono ativa os sensores; nulo se não houver)**: `{"DE":{"psi":32.1,"c":28.5,"bat":90,"em":ms}, "DD":…, "TE":…, "TD":…}` (dianteiro/traseiro × esquerdo/direito; `psi` pressão, `c` °C, `bat` % da bateria do sensor) | Cartão "Estado atual" com o último registro; gráficos de tensão, temperatura, consumo e bateria ao longo do tempo; lista de falhas (DTC) por data; mapa da última posição. **Novos (03/12/2026):** `saude` (jsonb, mapa de saúde: lista de `{nome, nivel (SemDados/Ok/Atencao/Alerta), observado, fonte, confianca, idade}`), `qualidade` (jsonb: `leituras` = `[{campo, valor, unidade, fonte, estado (Atual/Atrasada/Indisponivel), idade_s, descartadas}]` e `descartadas` = leituras impossíveis por campo) — **desde 04/12/2026 `leituras` também traz o GPS e o sensor de movimento** (campos "Precisão do GPS" em m, "Velocidade pelo GPS" em km/h e "Sensor de movimento (pico)" em g; `fonte` = `GPS` ou `Sensor do aparelho`; GPS atual = leitura de até 10 s com precisão de 50 m ou melhor; o sensor fica Indisponivel com o carro parado porque só liga com o carro em uso) e `descartadas` conta fix de GPS e ruído do sensor impossíveis. Sem mudança de banco (mesma coluna jsonb). Mostrar a `fonte` e o `estado` (Atual/Atrasada/Indisponivel) com a `idade_s` em cada leitura e `eletrica` (jsonb: `partidas` e `achados` = `[{titulo, texto, nivel 0/1/2}]`, a análise de carga elétrica). Campos podem vir vazios (o carro nem sempre informa tudo) |
| `civic_status_atual` (view) | **Status online do carro**: uma linha por veículo, atualizada a cada 60 s com o motor ligado (5 min desligado) | `atualizado_em`, `online` (true se avisou há menos de 2,5 batidas), `motor_ligado`, `lat`, `lon`, `vel` (km/h), `tensao`, `viagem`, `versao_app`, `heartbeat_s` | Selo "Online / Offline há X min"; mapa com a posição ao vivo; assine por Realtime em `civic_status` para atualizar sem recarregar |
| `civic_status_atual.posicao_fonte` | `gps` ou `rede`: de onde veio a posição do status. Com `rede` a posição é aproximada (aparelho sem GPS) | — | Mostrar "posição aproximada" no mapa quando for `rede` |
| `civic_posicoes` | **Trajeto**: um ponto a cada 15 s com o motor ligado ou andando | `em`, `lat`, `lon`, `vel` (km/h), `viagem` (id da viagem = hora em que o motor ligou, em ms; agrupa os pontos) | Desenhar a linha da viagem no mapa (filtre por `viagem`, ordene por `em`); velocidade ao longo do trajeto; replay da viagem. Realtime em `civic_posicoes` acompanha a viagem em curso |
| `civic_ignicao` | **Eventos de ignição**: linha do tempo de liga/desliga | `tipo` (`motor_ligou`, `motor_desligou`, `multimidia_ligou`, `multimidia_desligou`), `em`, `lat`, `lon`, `tensao`, `viagem` | Linha do tempo do dia; duração do uso (`motor_ligou` até `motor_desligou` da mesma `viagem`); horários típicos de saída e chegada |
| `civic_viagens` | **Viagens com modo de condução (Driving Score)**: uma linha por viagem, enviada quando ela termina. **Funciona com OBD ou só com GPS** (Honda Fit com CarPlay/Android Auto na frente, sem OBD). Sem internet, o app guarda e envia depois | `inicio`, `fim`, `duracao_s`, `em_movimento_s`, `distancia_km`, `vel_media`, `vel_max`; **condução:** `nota` (0 a 100: 90+ Muito bom, 75+ Bom, 55+ Atenção, abaixo Precisa melhorar), `frenagens`, `aceleracoes`, `excessos` (vezes acima do limite de velocidade configurado no app, por pelo menos 5 s), `excesso_max_kmh` (maior velocidade acima do limite) e `excesso_s` (tempo total acima do limite), `rpm_alto` e `rpm_max` e `consumo_km_l` (**só com OBD**; nulos quando `fonte = 'gps'`); **por onde andou:** `lat_ini`, `lon_ini`, `lat_fim`, `lon_fim`, `endereco_ini`, `endereco_fim`; `fonte` (`obd` ou `gps`), `simulado`, `versao_app`; **`serie`** (jsonb, série da viagem para os gráficos da análise de condução: `[t_s, vel, rpm, acelerador_pct, temp_motor_c, consumo_x10]`, `-1` = sem leitura) e **`marcha_lenta_s`** (só OBD); ver `CASA-TECH-ANALISE-CONDUCAO.md`; **`eventos`** (jsonb, **linha do tempo da viagem**: lista ordenada `[{em, tipo, texto}]`, com `tipo` = `partida`, `frenagem`, `aceleracao`, `excesso`, `rpm`, `colisao`, `sos`, `alerta` ou `estacionou`; nulo em viagens antigas) | **Aba Viagens:** na viagem escolhida, mostre a **linha do tempo** vertical com hora, ícone e texto de cada evento (`colisao` e `sos` em vermelho, `alerta` em amarelo);  lista com origem → destino, nota em anel colorido, km, duração; cartão "Resumo da condução" da viagem escolhida (anel com a nota, selo, frenagens, acelerações, excessos, RPM elevado, consumo); evolução da nota ao longo dos dias; ranking das melhores e piores viagens; **por onde o carro anda quando o dono não está**: trajeto no mapa (junte com `civic_posicoes` pela faixa `inicio`–`fim`) e lugares mais frequentes. Mostre "—" nos campos nulos e o selo "Só GPS" quando `fonte = 'gps'` |
| `civic_areas` | **Áreas do geofence** cadastradas no app (Casa, Trabalho...). Quem sai/entra gera um aviso em `civic_eventos` com `tipo = 'geofence'` | `id`, `nome`, `lat`, `lon`, `raio_m`, `ativa`, `removida` (true = apagada no app; ignore), `atualizado_em` | Mapa com os círculos das áreas; linha do tempo de entradas e saídas (eventos `geofence`); destacar viagens que saem das áreas fora do horário |
| `civic_relatorios` | Relatórios técnicos enviados pelo app (tipos: `analise_adaptador`, `conexao_obd` (registro das tentativas de conexão do OBD), `notificacoes_ativas` e `notificacao_sistema` (notificações do sistema da multimídia); a análise do adaptador traz a análise do adaptador OBD: PIDs suportados, marcha, hodômetro, VIN e capturas do CAN por passo: setas, faróis, freio, marchas) | `tipo`, `criado_em`, `dados` (JSON com `varredura`, `capturas`, `diferencas`) | Página técnica (só ADM): último relatório, lista do que o carro informa e o que mudou em cada passo |
| `civic_eventos` (tipos novos) | Alem dos alertas já listados: `geofence` (saiu/entrou de área), `sos` e `sos_teste` (botão SOS acionado ou testado, com localização e dados do carro), `local_desconhecido` aparece dentro do texto do estacionamento | `tipo`, `mensagem`, `criado_em` | Cartão "Segurança": últimos SOS (em vermelho), saídas de área e estacionamentos em local desconhecido |
| **Camada de eventos** (04/12/2026) | Todo evento tem tipo padronizado, confiança e identificador estável. `civic_eventos`: `tipo_padrao`, `confianca`, `fonte`, `sync_status` (sempre `synced` na nuvem), `via_fila` (ficou sem internet e subiu depois), `atraso_s` (segundos entre `ocorreu_em` e a chegada; nulo se menor que 30 s), `event_id`. `civic_ignicao`: `event_id`, `tipo_padrao`, `fonte`, `confianca`. `civic_caixa_preta`: `tipo_padrao`, `fonte`, `confianca` (o `id` já é o event_id). `civic_viagens.eventos[]`: `id`, `tipo_padrao`, `fonte`, `confianca`. **Tipos padronizados:** `geofence_enter`, `geofence_exit`, `overspeed_started`, `obd_disconnected`, `sos_triggered`, `sos_cancelled`, `sos_test`, `collision_suspected`, `harsh_braking`, `harsh_acceleration`, `high_rpm`, `trip_started`, `trip_summary`, `parking_started`, `engine_on`, `engine_off`, `headunit_on`, `headunit_off`, `blackbox_saved`, `engine_alert`, `battery_alert`, `dtc_cleared`, `freeze_frame_saved`, `maintenance_due`, `idle_irregular`, `engine_temp_trend`, `thermostat_alert`, `catalyst_test`, `unusual_use`, `unknown_place`, `simulation`, `test`. **Confiança:** `alta` = medição direta ou ação do motorista; `media` = regra sobre medição ou sinal indireto; `baixa` = estimativa, simulação ou teste. Eventos antigos têm esses campos nulos. | `tipo_padrao`, `confianca`, `fonte`, `via_fila`, `atraso_s` | Filtro por tipo padronizado e por confiança; selo "enviado com atraso" quando `via_fila` ou `atraso_s`; ignorar a confiança `baixa` nas estatísticas |
| `civic_caixa_preta` | **Caixa-preta digital**: um registro por evento (frenagem brusca, possível colisão, SOS, alerta crítico ou teste) com a janela de telemetria de **antes e depois**. Diário técnico: **não é caixa-preta certificada nem substitui um EDR homologado** (mostrar esse aviso na tela). Em Realtime | `ocorreu_em`, `motivo` (pode juntar vários separados por vírgula; `alerta_critico:<Tipo>`), `detalhe`, `janela_pre_s`, `janela_pos_s`, **`amostras`** (jsonb: `s` segundos em relação ao evento, negativo = antes; `v` km/h; `f` origem da velocidade `obd` ou `gps`; `r` rpm; `la`/`lo` posição; `g` pico de aceleração do aparelho em g; `tm` °C do motor; `tv` tensão), **`resumo`** (`vel_antes`, `vel_min`, `vel_max`, `desaceleracao_max_kmh_s`, `g_max`, `fontes`, `frequencia_hz`, `lacunas_s`), `lat`/`lon`, `simulado` (teste), `observacao` (única coluna editável na Casa Tech) | Linha do tempo de eventos de segurança por veículo (use a view leve `civic_caixa_preta_resumo`); ao abrir um evento: gráfico de velocidade e rpm de −pre a +pos segundos com a linha do evento em 0, mapa do ponto, origem de cada sinal (OBD ou GPS), qualidade (`frequencia_hz`, `lacunas_s`) e campo de anotação. Destacar `possivel_colisao` e `sos` em vermelho; esconder `simulado` por padrão. Alerta em tempo real (Realtime) quando chegar `possivel_colisao` ou `sos` |
| `civic_abastecimentos_analise` (view) | **Histórico de abastecimentos com análise pronta** (use esta view em vez da tabela). Um abastecimento é criado **automaticamente** quando o nível do tanque sobe; o valor pago entra depois | `data`, `km`, `litros`, `combustivel`, `aditivada`, `tanque_cheio`, `automatico`, `nivel_antes`, `nivel_depois`; valores: `total_pago`, `preco_litro` (pode ser calculado do total), `aguardando_valor` (true = o app ainda não recebeu o valor pago); análise: `km_rodados`, `dias_desde_anterior`, `consumo_km_l`, `custo_por_km` | Nº de abastecimentos; consumo médio e por abastecimento; custo por km; preço pago por litro ao longo do tempo; gasto por mês; km por tanque; dias entre abastecimentos; nível do tanque ao abastecer; comparar aditivada x comum; selo "Aguardando valor" |
| `civic_abastecimentos` | Tabela base. **Escrita pela Casa Tech** (ver Entrada de dados): `atualizado_em` e `removido` (apagar = `removido = true`) | `preco_litro` e `valor_total` podem ser nulos (o dono informa só um dos dois, ou nenhum ainda) | Só se precisar de algum campo cru |
| `civic_ajustes` | **Quilometragem por veículo** (escrita pela Casa Tech; ver Entrada de dados) | `dispositivo`, `km_app`, `km_app_em` (app), `km_casa_tech`, `km_casa_tech_em` (Casa Tech) | Mostrar o km atual; campo para lançar o km real |
| `civic_acessos` | Quais aparelhos o usuário do dashboard pode ver (preenchida sozinha para aparelhos novos) | `user_id`, `dispositivo` | Só administração; o dash não precisa consultar |

Não use `civic_dispositivos` no dash (tem token e chat do Telegram; o usuário logado não tem acesso a ela).

## Visões de análise e ajustes de 21/11/2026 (para a Casa Tech usar)
- **`civic_viagens_comparativo`** (view): todas as colunas de `civic_viagens` + `nota_media_anteriores` (média das 10 viagens anteriores do mesmo aparelho), `nota_vs_media` (diferença), `ranking_nota` e `total_viagens`. Serve para "esta viagem ficou X pontos acima/abaixo da média" e para o ranking de melhores e piores.
- **`civic_viagens_semanal`** (view): por aparelho e semana (segunda a domingo, horário de São Paulo): `viagens`, `km`, `horas`, `nota_media`, `frenagens`, `aceleracoes`, `excessos`, `consumo_medio`, `vel_max`, `so_simulado`. Serve para relatórios e a evolução semanal.
- **`civic_estados_diario`** (view): por aparelho e dia: `usos`, `tensao_media`, `bateria_minima`, `temp_motor_max`, `consumo_medio`, `stft_medio`, `ltft_medio`, `termostato_s`, `marcha_lenta_desvio`, `dreno_v_h`. Serve para as tendências de diagnóstico (alterações persistentes).
- **`civic_estacionamentos.desconhecido`** (boolean): true quando o carro estacionou fora dos lugares de costume (depois de 5 vagas aprendidas e fora das áreas do geofence). Destacar na lista e no mapa.
- **Vínculo automático:** todo aparelho novo é vinculado sozinho aos usuários do dashboard (antes 8 de 11 aparelhos ficavam invisíveis). A Casa Tech passa a ver todos os aparelhos reais.
- **Tempo real:** `civic_eventos` entrou no Realtime (SOS, geofence, colisão, uso incomum chegam na hora). Assine com filtro por `dispositivo` e destaque `tipo = 'sos'`.

## Entrada de dados na Casa Tech — CRUD completo, por veículo
A Casa Tech deixa de ser só leitura **nestes cadastros**. Toda gravação é **por veículo cadastrado** (o seletor de veículo define o `dispositivo`; o banco só aceita veículos do dono). O launcher baixa o que foi lançado **em até 5 minutos** (e ao abrir o app) e as edições feitas no launcher sobem também. **Vale o registro editado por último** (`atualizado_em`): a Casa Tech não envia essa data, o banco carimba a hora da edição. **Nada é apagado de verdade:** "apagar" = marcar `removido = true` (ou `removida`), e as telas escondem esses registros.

| Cadastro | Tabela | Criar / Editar / Apagar | O que o launcher faz com isso |
|---|---|---|---|
| **Veículo** (nome e situação) | `civic_dispositivos` via funções | `rpc('civic_renomear_veiculo', {p_dispositivo, p_nome})` e `rpc('civic_arquivar_veiculo', {p_dispositivo, p_arquivar})` (arquivar esconde cadastros antigos; `civic_veiculos.arquivado`) | Nada (é organização da Casa Tech) |
| **Configuração do veículo** | `civic_configuracao` | *upsert* por `dispositivo` em `valores` (jsonb) | Aplica no aparelho uma vez por edição. Chaves permitidas (o banco recusa as outras): `nome_carro`, `modelo`, `ano`, `placa`, `imagem_carro` (`Civic` ou `Fit`), `capacidade_tanque` (litros), `endereco_casa`, `endereco_trabalho`, `mapa` (`Waze` ou `GoogleMaps`), `limite_velocidade` (km/h; 0 = desligado), `vigia_total`, `voz_alertas`, `geofence_telegram`, `geofence_faixa` (verdadeiro/falso), `tpms_ideal_psi`. **Mostre `valores_app` (retrato do que está no aparelho) como valor inicial do formulário** |
| **Abastecimentos e valores de combustível** | `civic_abastecimentos` | Criar: `INSERT` (sem `id`) com `data`, `km`, `litros`, `combustivel` (`Gasolina`, `Etanol`, `Diesel`), `tanque_cheio`, `preco_litro` **ou** `valor_total`, `aditivada`. Editar: `UPDATE` por (`dispositivo`, `id`); principalmente completar os que estão "aguardando valor". Apagar: `removido = true` | Mostra no histórico e recalcula consumo, custo por km e o preço usado nas estimativas |
| **Plano de manutenção** | `civic_manutencao` | Editar: `ultimo_km`, `ultima_data`, `intervalo_km`, `intervalo_meses`, `nome`. Item novo: `INSERT` com `id` curto sem espaços. Ids padrão: `oleo`, `filtro_ar`, `filtro_cabine`, `rodizio`, `alinhamento`, `freio_fluido`, `pastilhas`, `arrefecimento`, `velas`, `atf`, `filtro_combustivel`, `bicos`, `bateria`, `amortecedores`, `correia_auxiliar` | Passa a controlar e avisar (Telegram) pelo plano editado. `situacao` é recalculada pelo launcher; para mostrar na hora: **Vencido** se `ultimo_km + intervalo_km` passou do km atual ou a data + meses passou; **Próximo** se faltam 1.000 km ou menos, ou 30 dias ou menos |
| **Histórico de manutenção** (custo, oficina) | `civic_manutencao_historico` | `INSERT` com `item_id` (id do plano), `feito_em` (data), `km`, `valor`, `oficina`, `observacao`; editar; apagar = `removido = true` | **Lançar aqui já atualiza o plano** (último feito) sozinho |
| **Quilometragem** | `civic_ajustes` | *upsert* por `dispositivo`: `km_casa_tech` e `km_casa_tech_em = now()`. Ler `km_app` (odômetro do launcher). Sugestão: confirmar se for menor que `km_app` | Aplica uma vez por lançamento e passa a contar a distância a partir dele |
| **Despesas** (seguro, IPVA, licenciamento, multa, pedágio, estacionamento, lavagem, pneus, acessório, outros) | `civic_despesas` | CRUD: `data`, `categoria`, `descricao`, `valor`, `km`, `observacao`; apagar = `removido = true` | Só Casa Tech. Entra em `civic_custos_mensal` |
| **Vencimentos e lembretes** (IPVA, licenciamento, seguro, revisão, CNH, multa) | `civic_lembretes` | CRUD: `titulo`, `tipo`, `vencimento`, `avisar_dias`, `valor`, `repetir_meses`, `observacao`. Marcar `feito = true`: se tem `repetir_meses` o banco **renova** o vencimento e reabre sozinho | **Telegram todo dia às 8h** (função `civic-lembretes`): a cada 7 dias até faltarem 3 dias e todo dia de 3 dias antes até 7 dias depois de vencido. View `civic_lembretes_proximos` com `dias_restantes` e `situacao` (`vencido`, `proximo`, `em_dia`) |
| **Áreas do geofence** | `civic_areas` | CRUD: `nome`, `lat`, `lon`, `raio_m` (20 a 50.000), `ativa`; apagar = `removida = true`. Criar clicando no mapa; "transformar este estacionamento em área" evita o aviso de local desconhecido | Cria, atualiza e remove no aparelho |
| **Contatos do SOS** | `civic_contatos_sos` | CRUD: `id` (texto livre curto), `nome`, `telefone` (só dígitos, com DDD, opcional `+`), `ativo` (pausar sem apagar); apagar = `removido = true` | Passa a enviar o SOS (SMS e Telegram) para eles |
| **Anotações e correções do que o carro grava** | `civic_viagens`, `civic_estacionamentos`, `civic_eventos` | Só estas colunas: viagens `observacao`, `removida` (esconde a viagem das análises, ex.: teste); estacionamentos `apelido`, `observacao`, `endereco`, e apagar; eventos `resolvido`, `nota`, e apagar | Nada (só Casa Tech) |

**Dados medidos que NÃO se editam** (o banco recusa): posições, ignição, status, estados do carro e os números das viagens (km, tempo, velocidades, nota).
**Fica só no launcher** (não faz sentido remoto): tema, layouts, modelo do menu, modo leve, volume automático, HUD, modo Direção, rotina diária, adaptador OBD e as chaves do TPMS.

**Ditado.** Em todos os formulários a Casa Tech oferece um campo de ditado (reconhecimento de voz do navegador, pt-BR) que **preenche o formulário e só grava depois da confirmação**. Exemplos: "abasteci quarenta litros de gasolina a seis e setenta e um" (litros 40, Gasolina, R$ 6,71 o litro); "troquei o óleo a cento e vinte mil quilômetros, quatrocentos reais" (histórico do item `oleo`, km 120000, valor 400); "o carro está com cento e vinte mil e quinhentos" (km 120500); "IPVA vence trinta e um de dezembro, repete todo ano" (lembrete); "paguei cento e oitenta de seguro" (despesa).

**Views novas de apoio:** `civic_custos_mensal` (por veículo, mês e categoria: combustível + manutenção + despesas) e `civic_lembretes_proximos` (vencimentos abertos com `dias_restantes` e `situacao`).

## Como o modo de condução (viagens) é gravado
O launcher mede a condução **pelo GPS do serviço Vigia**, então vale mesmo com CarPlay ou Android Auto na frente e sem OBD:
frenagem brusca (queda de 11 km/h por segundo ou mais), aceleração brusca (subida de 9 km/h por segundo ou mais), excesso de velocidade
(acima do limite escolhido em Config. > Segurança; padrão 110 km/h) e fadiga. Com OBD entram também o RPM elevado (4.500 rpm ou mais) e o consumo.
A nota é `100 − (6 × frenagens + 4 × acelerações + 3 × excessos + 2 × RPM elevado)`, diluída em viagens longas (a partir de 10 km), de 0 a 100.
A viagem começa quando o carro anda (ou o motor liga) e termina após 5 min parado; ao terminar o app grava uma linha em `civic_viagens`
(origem e destino com endereço, sem duplicar: chave `dispositivo + inicio`). O trajeto ponto a ponto continua em `civic_posicoes` e a ignição em `civic_ignicao`.
Quando outra pessoa usa o carro: a partida detectada pelo GPS passa pela checagem de "uso incomum" (aviso no Telegram) e o status online mostra a posição ao vivo.

## Como o histórico de estacionamento é gravado
O app avisa quando o carro estaciona (ignição desliga, motor para ou multimídia desliga). A função `civic-notificar`
manda o Telegram e **grava a linha em `civic_estacionamentos` na mesma chamada**. Reenvio do mesmo aviso não duplica
(chave única `dispositivo + data`). Se não houver posição de GPS, só o aviso de texto sai (em `civic_eventos`) e nada é
gravado em `civic_estacionamentos`, pois lat/lon são obrigatórios.

## Acesso ao dashboard
A Casa Tech é **só do dono** (um único usuário, login OAuth do Supabase). Todo aparelho real novo é **vinculado automaticamente** a esse usuário (gatilho no banco), então não há mais vínculo manual:
os aparelhos aparecem em `civic_veiculos` assim que se cadastram. Só o aparelho simulado precisa de vínculo manual (SQL na seção "Dados simulados").

## Exemplos de consulta (supabase-js)
```js
// veículos do usuário
const { data: veiculos } = await supabase.from('civic_veiculos').select('*')

// últimas 20 vagas
const { data: vagas } = await supabase.from('civic_estacionamentos')
  .select('data,lat,lon,endereco,idade_gps_s,origem').eq('dispositivo', dispositivo)
  .order('data', { ascending: false }).limit(20)

// alertas dos últimos 30 dias
const { data: alertas } = await supabase.from('civic_eventos')
  .select('tipo,mensagem,criado_em').eq('dispositivo', dispositivo)
  .gte('criado_em', new Date(Date.now() - 30*864e5).toISOString()).order('criado_em', { ascending: false })

// manutenção vencida ou próxima
const { data: manut } = await supabase.from('civic_manutencao')
  .select('*').eq('dispositivo', dispositivo).in('situacao', ['Vencido','Proximo'])
```

## Dados de simulação (demonstração do OBD)
Ao parar a demonstração do OBD no app, ele grava como teste: uma vaga em `civic_estacionamentos` com `origem = 'simulado'`,
um resumo em `civic_estados` com `versao_app` terminando em "(simulação)" e o par `motor_ligou`/`motor_desligou` em
`civic_ignicao`. O dash pode mostrar esses itens com um selo "Simulação" ou filtrá-los.

## Como o estado do carro é gravado
Durante o uso o app guarda o resumo no aparelho (a cada 30 s e quando o motor desliga). **Quando o carro liga de novo**, envia
o último resumo ao Supabase (uma linha em `civic_estados`). Sem internet, fica pendente e tenta de novo a cada 5 min com o
motor ligado. Então o dash mostra o estado **do último uso**, não ao vivo: `registrado_em` diz de quando é. Reenvio não duplica.

## Como o abastecimento é registrado
O app lê o nível do tanque pelo OBD (se o carro informar). O nível só desce com o uso: uma **subida firme (10 pontos ou mais,
medida pela mediana de 5 leituras)** significa abastecimento. O app cadastra na hora: gasolina, tanque cheio, litros estimados
(`(nível depois − antes) × capacidade do tanque`, capacidade ajustável em Config.) e km do odômetro do app, e avisa no Telegram.
Depois o dono informa o **valor total pago** OU o **preço por litro** (basta um) e marca se foi **aditivada**. Enquanto isso,
`aguardando_valor = true` e `total_pago`/`preco_litro` vêm nulos: o dash deve mostrar o selo "Aguardando valor" e não somar o item
nos gastos. O consumo usa o método tanque cheio a tanque cheio: `km_rodados ÷ litros`.

## Como a telemetria é enviada
Posição, ignição e status ficam primeiro no aparelho e saem em pacotes pequenos a cada 30 s (sem internet, ficam na fila e saem
depois). Cada ponto é gravado uma única vez (chave única). "Online" não é um campo gravado: é calculado na view
`civic_status_atual` pelo horário do último aviso.

## Dados simulados para validar o dash
O banco tem um veículo fictício **"Civic (simulado)"** com 30 dias de uso (59 viagens, **cada uma com nota de condução em `civic_viagens`**, ~7.600 pontos de trajeto, 3 abastecimentos, ignição, estacionamentos,
estados, alertas, abastecimentos e manutenção). Para vê-lo no dash, vincule o seu usuário a ele:

```sql
insert into public.civic_acessos (user_id, dispositivo)
select '<ID_DO_USUARIO>', token from public.civic_dispositivos where nome = 'Civic (simulado)';
```

Regerar (dados sempre recentes, já com os campos de saúde do motor): `select public.civic_simular_completo(30);` — apagar: `delete from public.civic_dispositivos where nome = 'Civic (simulado)';`.
O script está em `supabase/simulacao.sql`. O veículo simulado aparece em `civic_veiculos` com o nome "Civic (simulado)", separado do carro real.

## Sinais do carro por viagem (civic_viagens.sinais, desde 29/11/2026)
Cada viagem traz `sinais` (JSON) com o que o OBD e os sinais aprendidos no teste guiado informaram:
- **Setas e pisca-alerta:** `setas_esquerda`, `setas_direita` (vezes), `pisca_alerta_vezes`, `pisca_alerta_s`.
- **Faróis:** `farol_baixo_s`, `farol_alto_s`, `farol_alto_vezes`, `lanterna_s`, `andando_sem_farol_s`.
- **Segurança:** `sem_cinto_s` (motorista andando sem cinto), `porta_aberta_andando`.
- **Ar-condicionado e piloto automático:** `ar_condicionado_s`, `piloto_automatico_s`, `piloto_automatico_vezes`.
- **Pedal do acelerador (06/12/2026, ao lado do freio; OBD, PID 0149 ou, sem ele, a borboleta 0111):** `pedal_pisado_s` (tempo com o pedal acima de 5%), `pedal_max_pct`, `pedal_medio_pct`, `pedal_fundo_vezes` (vezes com 80% ou mais) e `pedal_e_freio_s` (tempo com os dois pés ao mesmo tempo, pedal acima de 10%). `disponiveis` traz `pedal` quando foi lido. Mostrar junto do freio na análise de condução.
- **Freio e câmbio:** `freadas`, `freio_s`, `marcha_p_s`, `marcha_r_s`, `marcha_n_s`, `marcha_d_s`, `re_vezes`, `trocas_marcha`.
- **Motor:** `temp_motor_max`/`temp_motor_min`, `temp_admissao_max`, `tensao_min_ligado`, `tensao_max`, `tanque_inicio_pct`/`tanque_fim_pct`, `carga_media_pct`, `acelerador_medio_pct`/`acelerador_max_pct`, `stft_medio`, `ltft_medio`, `map_max_kpa`, `codigos_falha`, `luz_injecao`.
- `disponiveis`: lista dos sinais que o carro informou nessa viagem (o que não estiver nela não foi medido).
- Viagem encerrada pelo câmbio em P tem o evento `marcha_p` em `eventos`.

Sugestão de tela: no detalhe da viagem, um cartão "Sinais do carro" com setas por lado, tempo de farol, tempo sem cinto e tempo em cada marcha.


## Novidades de 03/12/2026 (itens B1 a B4 da evolução)
- **`civic_partidas`** (tabela): uma linha por partida real do motor (sem demonstração): `partida_em`, `repouso` (V antes de ligar), `minima` (menor tensão no arranque), `carga` (V do alternador 20 s depois, pode ser nulo), `avaliacao` (`Boa`/`Atencao`/`Fraca`). Única por `dispositivo + partida_em`; o app reenvia as últimas 30 e só atualiza a mesma linha. Leitura pela Casa Tech pela política `civic_dash_partidas`.
- **`civic_status.sincronizacao`** (jsonb): `{fila: {"pontos do trajeto": n, "viagens": n, ...}, falhas, ultimo_ok_s}`. Fila vazia e `falhas` 0 = tudo enviado; `ultimo_ok_s` nulo = nenhum envio desde que o app abriu.
- Tudo é indício para conversar com a oficina, não diagnóstico; "Sem dados" nunca deve ser mostrado como "normal".

## Viagens detalhadas (view `civic_viagens_detalhe`, desde 10/12/2026)

**Pedido para colar no chat da Casa Tech:** no módulo **Veículo > Viagens**, passe a ler da view **`civic_viagens_detalhe`** (em vez de `civic_viagens`) e mostre cada viagem completa:

- **Origem → Destino:** `origem_nome` (nome do lugar, ex.: "Escola Anchieta") em destaque e `origem_endereco` / `destino_endereco` (endereço curto "rua, bairro, cidade - UF") embaixo. `origem` e `destino` já vêm prontos (nome · endereço, ou coordenadas se ainda não houver endereço; o endereço é preenchido sozinho em alguns minutos). Não mostrar o endereço gigante: usar estes campos.
- **Tempo:** `inicio`, `fim`, `duracao_s`, `em_movimento_s`, `parado_s`, `marcha_lenta_s`. Se `duracao_suspeita = true`, mostrar selo "Duração suspeita" e não somar nas estatísticas.
- **Distância e velocidade:** `distancia_km`, `vel_media`, `vel_max`.
- **Combustível gasto:** `combustivel_litros` com a origem do cálculo em `combustivel_fonte` (`consumo` = km ÷ km/l do OBD; `tanque` = queda do nível, só em viagens de 3 km ou mais); também `consumo_km_l`, `tanque_inicio_pct`, `tanque_fim_pct`. Sem dado: "—".
- **Modo de direção:** `perfil_conducao` (Tranquila / Moderada / Esportiva / Agressiva) e `nota` em anel colorido.
- **Dados da direção:** `rpm_max`, `rpm_alto`, `frenagens` e `frenagens_100km`, `aceleracoes` e `aceleracoes_100km`, `excessos`, `excesso_max_kmh`, `excesso_s`, `eco_s`, `sem_cinto_s`, `freio_s`, `acelerador_medio_pct`, `acelerador_max_pct`, `carga_media_pct`, `temp_motor_max`, `trocas_marcha`, `setas_esquerda`, `setas_direita`, `tensao_min_ligado`.
- **Detalhe da viagem:** linha do tempo com `eventos` (`qtd_eventos`), gráficos com `serie` (`[t_s, vel, rpm, acelerador_pct, temp_motor_c, consumo_x10]`, `-1` = sem leitura; ignorar `t_s` negativo) e mapa com `lat_ini/lon_ini` → `lat_fim/lon_fim`.
- Selo "Só GPS" quando `fonte = 'gps'`; `simulado` e `observacao` como já são tratados.

Endereço curto e nome do lugar vêm do app (que consulta o OpenStreetMap no celular). O servidor não consegue preencher o que faltar: o Nominatim recusa (403) os IPs da nuvem; a função `civic-enderecos` ficou pronta, mas o agendamento está desligado. Viagens sem endereço mostram as coordenadas em `origem`/`destino`.

## Km informado e autonomia (desde 11/12/2026)

O app tem o botão **Km** na Home, um atalho no ícone do app (pressione e segure) e uma janela que pergunta **uma vez por dia**, com o carro parado, quanto marca o odômetro do painel.

- **`civic_km_leituras`** (tabela): `dispositivo`, `km`, `em`, `origem` (`app`). Uma linha por vez que o dono informou o km. A Casa Tech também pode gravar nela (`origem = 'casa_tech'`); o último valor vale.
- **`civic_autonomia`** (view, uma linha por veículo): `km_informado` e `km_informado_em`; `km_estimado` (o informado + o que as viagens andaram depois); `km_desatualizado` (true = sem informar há mais de 36 h: peça o km); `tanque_pct`, `capacidade_l`, `litros_no_tanque`; `consumo_km_l` (média real das últimas 40 viagens com OBD de 3 km ou mais; se nulo, `consumo_estimado = true` e usa 10 km/l); **`autonomia_km`** = litros no tanque x consumo.

**Pedido para colar no chat da Casa Tech:** na tela do veículo, mostre o card "Autonomia" lendo `civic_autonomia`: autonomia em km (grande), litros no tanque e %, consumo médio, km estimado com a data da última leitura e um aviso "Informe o km" quando `km_desatualizado`. Inclua um campo para lançar o km (insere em `civic_km_leituras`). Use o nível do tanque mais recente do veículo (`civic_estados.nivel_combustivel`) se for mais novo que `tanque_em`.
