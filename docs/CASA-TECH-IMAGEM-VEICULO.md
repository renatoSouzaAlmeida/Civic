# Casa Tech — foto do veículo no card (pedido do dono em 09/12/2026)

Cole este texto no chat da Casa Tech, anexando a imagem `docs/designs/civic-g9-card.webp`
(https://github.com/renatoSouzaAlmeida/civic/raw/main/docs/designs/civic-g9-card.webp).

> No card do veículo (lista de veículos, "Civic Renatin · G9 · 2012", selo Online/Offline), **troque a
> ilustração azul do carro pela foto anexa do Civic** (traseira, cinza, fundo escuro).
> - A foto ocupa o topo do card, largura total, `object-fit: cover`, `object-position: center`,
>   proporção ~3:2, cantos arredondados iguais aos do card.
> - Guarde a imagem no Storage do projeto e leia a URL de uma coluna `foto_url` em `civic_veiculos`
>   (se a coluna for nula, mostre a ilustração azul antiga como padrão), para cada veículo ter a sua foto.
> - Mantenha título, subtítulo e selo Online/Offline como estão.
