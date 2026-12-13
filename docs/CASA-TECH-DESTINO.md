# Pedido para a Casa Tech — Destino das viagens

O Waze não informa o destino ao launcher. Por isso o launcher registra o destino de três formas e grava em `civic_viagens`:

- `destino_informado` (texto): nome do destino, ex.: "Casa", "Trabalho", "Academia".
- `destino_informado_origem`: como foi obtido — `atalho` (o dono tocou num atalho de lugar), `perguntado` (respondeu "Para onde você vai?") ou `reconhecido` (o carro chegou num lugar conhecido, sem o dono informar).

Ambas as colunas estão na view **`civic_viagens_detalhe`** (nulas quando não há destino). Não confundir com `destino`, `destino_nome` e `destino_endereco`, que são o local de **chegada detectado pelo GPS**.

## Pedido
1. **Lista de viagens:** mostre `destino_informado` como destino principal ("Casa → Trabalho"); se for nulo, use `destino` (endereço do GPS). Um selo pequeno indica a origem: atalho/perguntado = "informado", reconhecido = "reconhecido ao chegar".
2. **Detalhe da viagem (Análise de condução):** no cabeçalho, "Destino: <destino_informado>" com o selo da origem.
3. **Filtro** por destino na lista de viagens (lista dos valores distintos de `destino_informado`).
4. **Card "Trajetos frequentes"** na tela do veículo: agrupar por `destino_informado` e mostrar, por destino: nº de viagens, km médio, duração média, consumo médio (`consumo_km_l`) e nota média de condução. Ordenar pelo mais frequente.
5. **Gráfico** de viagens por destino nos últimos 30 dias (barras) e consumo médio por destino.
6. **Aviso de cobertura:** % de viagens com `destino_informado` preenchido, para o dono saber quanto falta.

Consulta de apoio:
```sql
select destino_informado, count(*) viagens, round(avg(distancia_km),1) km_medio,
       round(avg(duracao_s)/60) min_medio, round(avg(consumo_km_l),1) consumo, round(avg(nota)) nota
from civic_viagens_detalhe
where destino_informado is not null and not simulado
group by 1 order by viagens desc;
```
