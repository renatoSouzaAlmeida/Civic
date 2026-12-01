# Tela Início do Civic Renatin: como é montada (guia para propor um layout novo)

Este documento descreve a tela inicial (Home) do launcher **Civic Renatin** como ela existe hoje no código. Serve para pedir
uma proposta de layout em outro chat: se a proposta seguir este padrão (área útil, grade, cores, componentes e dados
disponíveis), ela pode ser construída direto, sem adaptação.

---

## 1. Aparelho e área útil

| Item | Valor |
|---|---|
| Aparelho principal | Multimídia do Civic G9 (Android 13, chip Unisoc), tela **2000 × 1200 px a 240 dpi** |
| Em dp (unidade do layout) | **1333 × 800 dp**, paisagem |
| Outros aparelhos | Tablet e o Fit (outras proporções): o layout tem de esticar ou encolher, sem medidas fixas em px |
| Tela dividida | A Home também aparece em **meia tela** (≈ 660 × 800 dp), ao lado do mapa: cada layout tem uma versão **compacta** |
| Uso | Dentro do carro, de dia (sol na tela) e de noite; toque com o carro parado ou rápido no trânsito |

**Divisão vertical da tela (de cima para baixo):**

```
┌───────────────────────────────────────────────────────────────────────────────┐
│ Barras do Android (voltar, início, recentes, relógio do sistema)  ~40 dp       │  ← do sistema, não mexemos
├───────────────────────────────────────────────────────────────────────────────┤
│ BARRA DO TOPO (52 dp): logo · hora/data │ nome do app │ versão · OBD · BT ·   │  ← fixa, igual em todas as telas
│                        Wi-Fi · tema · volume · SOS · microfone · sino          │
├───────────────────────────────────────────────────────────────────────────────┤
│ [Início: Esportiva ▾]  ← seletor de layout (chip pequeno, canto superior esq.) │
│                                                                               │
│                  ÁREA DO LAYOUT  (≈ 1305 × 600 dp)                             │  ← é isto que a proposta desenha
│                                                                               │
│ [🔔][Análise geral]                                     [📍 Estacionado]       │  ← botões flutuantes (cantos de baixo)
├───────────────────────────────────────────────────────────────────────────────┤
│ MENU: barra fina embaixo (≈ 64 dp) ou dock flutuante no centro (64 dp)        │  ← fixo
└───────────────────────────────────────────────────────────────────────────────┘
```

- Margens da tela: **14 dp** nas laterais, 4 dp no topo e 12 dp embaixo.
- **Área do layout:** o que sobra entre o seletor de layout e o menu, cerca de **1305 × 600 dp** na multimídia. A proposta deve usar
  proporções (pesos) e não alturas fixas.
- **Zonas reservadas sobre o layout** (não colocar informação essencial embaixo delas):
  - canto **inferior esquerdo**: botão redondo de **Notificações** (52 dp) e o botão **Análise geral** (52 dp de altura);
  - canto **inferior direito**: botão **Estacionado** (só com o carro parado);
  - **topo central**: faixa de **alerta** do motor (laranja ou vermelha, 70% da largura), que aparece por cima quando há alerta.

---

## 2. Grade e regras de montagem

- O layout é uma **linha (Row) de 2 a 4 colunas**, e cada coluna é uma **pilha (Column) de cartões**. Tudo por **pesos**
  (ex.: colunas 1 : 1,05 : 0,9; cartões 1,45 : 0,75), para caber em qualquer tela.
- **Espaço entre cartões:** 14 a 18 dp (o mesmo valor na horizontal e na vertical).
- **Cartão:** cantos arredondados de **22 a 28 dp**, fundo `CartaoSolido`, borda fina de 1 dp (`Borda`) e sombra suave.
- **Toque:** alvo mínimo de **48 dp**; os botões principais têm 52 a 64 dp.
- **Textos:**
  - nada abaixo de **12 sp**;
  - número principal (velocidade, rpm, km/l) de **30 a 40 sp**, extra negrito;
  - rótulo embaixo do número em 13 a 16 sp, cor `TextoSuave`;
  - título de cartão em 15 a 18 sp, negrito.
- **Fonte de títulos:** *Audiowide* (só o nome do app no topo e títulos de destaque). O resto usa a fonte padrão do Android (Roboto).
- **Ícones:** Material Icons (Filled ou Outlined). Ícones próprios disponíveis: farol, farolete, seta, pisca-alerta, piloto automático,
  motor (injeção) e Spotify.
- **Valor desconhecido:** mostra "—", nunca "0", quando o OBD não informou.
- **Tema claro e escuro:** toda cor vem da paleta abaixo; nada de cor fixa, exceto em fotos e degradês de destaque.
- **Versão compacta (tela dividida, ≈ 660 dp de largura):** no máximo 2 colunas e menos cartões; a proposta deve dizer o que fica e o que sai.

---

## 3. Paleta (tokens de cor)

| Token | Escuro | Claro | Uso |
|---|---|---|---|
| `Fundo` / `FundoB` | `#0A1530` / `#08122A` | `#F1F4FA` / `#E2E9F4` | Fundo da tela (degradê de `Fundo` para `FundoB`) |
| `CartaoSolido` | `#0F1D3D` | `#FFFFFF` | Fundo dos cartões |
| `Cartao` | branco 12% | branco 88% | Cartão translúcido sobre foto |
| `CartaoAlto` | `#1B2A52` | `#E3E8F0` | Cartão em destaque, trilhos |
| `Borda` | branco 18% | `#FFFFFF` | Borda de 1 dp dos cartões |
| `Chip` / `ChipBorda` | `#0A142D` 60% / branco 18% | `#F1F5F9` / `#E2E8F0` | Chips e botões secundários |
| `Destaque` | `#3D8BFF` | `#0A84FF` | Cor principal (ícones, botão ativo, ponteiros) |
| `Ok` | `#43E8A0` | `#12B76A` | Tudo certo, OBD conectado |
| `Amarelo` | `#FFC043` | `#C98200` | Atenção |
| `Vermelho` | `#FF6A6A` | `#F04438` | Falha, alerta, SOS |
| `Texto` / `TextoSuave` | `#F1F6FF` / `#9FB6E0` | `#0F172A` / `#64748B` | Texto principal e secundário |
| `Spotify` / `Waze` | `#1DB954` / `#33CCFF` | `#148A3F` / `#0A86B8` | Marcas |

---

## 4. Cartões (componentes) que já existem

Estes cartões estão prontos e podem ser combinados num layout novo. Quanto mais a proposta reaproveitar, mais rápido fica.

| Cartão | O que mostra | Tamanho bom |
|---|---|---|
| **Carro (cena)** | Foto do Civic (recorte sem fundo no tema claro; cena escura no tema escuro), nome do carro, modelo e ano, placa | Alto (≥ 40% da altura); bom em coluna inteira |
| **Carro com giros** | Foto, rpm em degraus e situação do OBD | Médio ou alto |
| **Spotify (linha)** | Capa do álbum, música, artista e anterior / tocar-pausar / próxima | Largo e baixo (≥ 120 dp de altura) |
| **Spotify (grande)** | Capa grande com os controles; vira capa em cima e controles embaixo quando estreito | Quadrado ou alto |
| **Clima** | Temperatura, condição, máxima e mínima, sensação, umidade, chuva prevista e as próximas horas | Médio (≥ 180 dp de altura) |
| **Navegação** | Botões Waze / Google Maps (o escolhido vira o preferido), favoritos Casa e Trabalho, "Iniciar direção" | Médio |
| **Mapa (Waze)** | Mapa ilustrado, velocidade e atalho para o Waze | Médio |
| **Leituras do OBD** | Números grandes com rótulo: km/h, rpm, °C motor, °C ar, tensão, % do tanque, km/l, falhas | Faixa larga ou grade 2×3 |
| **Luzes do carro** | Chips "Farol ligado" e "Setas desligadas" (seta, farol, farolete, alerta, piloto) | Faixa baixa (≈ 60 dp) |
| **Falhas** | Chip "Sem falhas" (verde) ou "N falhas" (vermelho) | Chip |
| **Sinais / rede** | Internet, GPS, Bluetooth, OBD | Médio |
| **Consumo médio** | "6,9 km/l, média de combustível" | Pequeno |

**Layouts atuais** (o dono escolhe no seletor "Início: …"):
- **Padrão:** carro, mapa + sinais, Spotify + clima.
- **Caixas:** caixas soltas com sombra.
- **Painel:** grade de leituras.
- **Ousada:** carro grande, leituras compactas.
- **Esportiva:** 3 colunas; mostrada abaixo como exemplo.
- **Nova linha:** carro alto à esquerda; à direita uma faixa de leituras, navegação, Spotify e clima.

Exemplo, o layout **Esportiva** (pesos entre parênteses):

```
┌─────────────── coluna 1 (1,0) ──────────────┐┌──────────── coluna 2 (1,05) ────────────┐┌──────── coluna 3 (0,9) ───────┐
│ Carro (cena) com nome, modelo e ano  (1,45)  ││ Spotify linha                    (0,85)  ││ Clima completo        (1,2)   │
│                                              │├──────────────────────────────────────────┤│                               │
│                                              ││ km/h · RPM · eco                 (1,05)  ││                               │
├──────────────────────────────────────────────┤│ °C motor · % tanque · falhas             │├───────────────────────────────┤
│ Navegação: Maps / Waze               (0,75)  │├──────────────────────────────────────────┤│ Consumo médio km/l    (0,8)   │
│                                              ││ Luzes: farol · setas             (0,5)   ││                               │
└──────────────────────────────────────────────┘└──────────────────────────────────────────┘└───────────────────────────────┘
```

---

## 5. Dados disponíveis para mostrar

- **OBD, ao vivo:**
  - motor: velocidade, rpm, temperatura do motor e do ar de admissão, tensão, carga do motor, acelerador, pressão do coletor, avanço;
  - combustível: % do tanque, % de etanol, consumo instantâneo e médio, correção de combustível;
  - diagnóstico: códigos de falha e luz de injeção;
  - situação da conexão do OBD.
- **Sinais do carro (rede CAN):** setas esquerda e direita, lanterna, farol baixo, freio, porta do motorista, câmbio
  (P/R/N/D), ar-condicionado, piloto automático. Ainda em conferência: farol alto e cinto.
- **Viagem:** distância, tempo, velocidade média e máxima, nota de condução, consumo da viagem.
- **Veículo:** nome do carro, modelo, ano, placa, km atual, próximas manutenções, último abastecimento.
- **Clima:** cidade, temperatura, condição, máxima e mínima, sensação, umidade, chuva prevista e próximas horas.
- **Mídia:** Spotify (capa, música, artista, tocando ou pausado, controles).
- **Navegação:** Waze ou Maps, favoritos Casa e Trabalho, endereço de onde o carro está estacionado.
- **Agenda:** próximos compromissos do calendário (e cartão de embarque de voo).
- **Câmera do carro (AZDOME):** vídeo ao vivo da câmera 1 (frente) e da câmera 2, que pode virar um cartão ou um atalho.
- **Sistema:** notificações não lidas, saudação ("Boa tarde, Renato"), hora.

---

## 6. O que pedir na proposta (formato da resposta)

Para eu construir direto, a proposta deve trazer:

1. **Nome do layout** (aparece no seletor "Início: …").
2. **Desenho da grade** em texto (como o exemplo acima), com as **colunas e os pesos** e, dentro de cada coluna, os
   **cartões e os pesos**.
3. **Para cada cartão:** o que mostra, em que ordem, o tamanho dos números e textos (em sp) e o que acontece ao tocar.
4. **Versão compacta** (tela dividida, ≈ 660 dp): o que fica e como reorganiza.
5. **Tema claro e escuro:** usando só os tokens da seção 3; se precisar de cor nova, dizer o nome do token e os dois valores.
6. Opcional: um **mockup em HTML/imagem de 1333 × 800 dp**, com a barra do topo de 52 dp e o menu embaixo de 64 dp,
   respeitando as zonas reservadas (botões dos cantos de baixo e a faixa de alerta no topo).

Regras que a proposta não pode quebrar:
- Respeitar a área útil e as zonas reservadas.
- Textos com no mínimo 12 sp, alvos de toque com no mínimo 48 dp.
- Valor desconhecido aparece como "—".
- Nenhuma informação essencial só por cor: usar também ícone ou texto.
- O app precisa continuar **pequeno**: sem imagens pesadas nem animações em vídeo. Fotos só as que já existem (cena e recorte do Civic, carro do Fit) ou uma nova em WebP com menos de 100 KB.
