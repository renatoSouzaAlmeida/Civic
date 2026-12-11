# Pedido para a Casa Tech — Combustível na tela do veículo

Cole este texto no chat da Casa Tech. Todas as views abaixo já existem no banco (`security_invoker`, leitura para `anon`/`authenticated`) e respeitam o filtro por `dispositivo`. Migration: `supabase/migrations/20261211_combustivel_visoes.sql`.

## Como o consumo é calculado (3 métodos, do mais ao menos exato)

1. **Tanque a tanque (exato):** entre dois abastecimentos de tanque cheio, `km rodados ÷ litros do abastecimento seguinte`. View `civic_combustivel_ciclos`. Só fica exato a partir do 2º abastecimento cheio registrado com km.
2. **Ciclo em andamento (estimado pelo marcador):** km informado hoje − km do abastecimento; litros = (nível de referência − nível atual) ÷ nível de referência × capacidade. View `civic_combustivel_atual` (`consumo_km_l`; `consumo_km_l_nominal` usa 100% como referência).
3. **OBD (conferência):** média das viagens com consumo medido (`consumo_obd_km_l`). Cobre só parte dos km (`cobertura_viagens_pct`).

Exemplo real (abastecimento 27/11, 48,8 L; km 120.862 em 11/12; tanque ~30%): 274 km rodados, ~36–38 L consumidos, **~7,2 a 7,7 km/l**, ~18 L restantes, autonomia ~128 km, ~19 km/dia, ~6,6 dias restantes. OBD marca 8,5 km/l (cobre 65% dos km).

## Views

- **`civic_combustivel_atual`** (1 linha por veículo): `abastecimento_em/litros/km`, `km_atual`, `km_rodados`, `km_viagens`, `viagens`, `cobertura_viagens_pct`, `tanque_cheio_ref_pct`, `tanque_atual_pct`, `capacidade_l`, `litros_consumidos`, `litros_consumidos_nominal`, `consumo_km_l`, `consumo_km_l_nominal`, `consumo_obd_km_l`, `litros_restantes`, `autonomia_km`, `dias_desde_abastecimento`, `km_por_dia`, `dias_restantes`.
- **`civic_combustivel_ciclos`**: um registro por ciclo tanque a tanque: `inicio, fim, km_ini, km_fim, km_rodados, litros, consumo_km_l, litros_100km, custo, custo_por_km, dias, confiavel` (use só `confiavel = true`).
- **`civic_combustivel_diario`** (90 dias): `dia, viagens, km, consumo_obd_km_l, litros_estimados, nivel_min, nivel_max, nivel_fim, abastecido_litros`.
- **`civic_combustivel_nivel`** (30 dias): `hora, nivel_pct, leituras` (mediana por hora; o sensor oscila com o balanço do líquido).
- **`civic_abastecimentos_validos`**: abastecimentos de tanque cheio, sem as detecções automáticas falsas. **Use esta no lugar de `civic_abastecimentos`.**

## O que montar na tela do veículo

**Indicadores (cards):** Consumo do ciclo (`consumo_km_l`, com `consumo_obd_km_l` pequeno ao lado); Litros restantes e % do tanque; Autonomia (km); Km rodados desde o abastecimento; Km/dia e dias restantes; Litros consumidos; Cobertura das viagens (%).

**Gráficos:**
1. Nível do tanque nas últimas 24 h/7 dias/30 dias (linha, `civic_combustivel_nivel`), com marcador nos abastecimentos.
2. Barras de km por dia, com linha do consumo OBD (`civic_combustivel_diario`).
3. Consumo por ciclo (barras, `civic_combustivel_ciclos` onde `confiavel`), com linha da média.
4. Medidor semicircular do tanque com autonomia no centro.
5. Histórico de abastecimentos (data, litros, km, custo).

**Avisos na tela:** "Informe o km" quando `civic_autonomia.km_desatualizado`; mostrar "estimativa" no consumo enquanto não houver 2 abastecimentos cheios com km.

## Para ficar exato
Registrar o **km do painel** e o **preço** a cada abastecimento cheio (hoje `preco_litro`/`valor_total` estão nulos). Pedir na Casa Tech um formulário "Registrar abastecimento" que grave em `civic_abastecimentos` com `tanque_cheio = true`, `automatico = false`, `litros`, `km`, `preco_litro`, `valor_total`.
