package br.com.civic.launcher.obd

/**
 * Aprende sozinho, a partir do teste guiado, qual mensagem da rede CAN corresponde a cada sinal do carro (setas, faróis,
 * freio, cinto, porta e marchas). Para cada sinal: os passos em que ele está ligado (principais), os que podem tê-lo ligado
 * junto (relacionados) e todos os outros, em que ele tem de estar desligado. Procura um byte cujo padrão de bits nos passos
 * principais nunca aparece nos outros passos, com o menor número de bits possível (contadores e checksums ficam de fora).
 * Setas e pisca-alerta piscam: basta o padrão aparecer em parte da captura.
 */
object AprendizadoCan {
    /** contra = só esses passos contam como "desligado" (para sinais que podiam estar ligados nos outros passos, como o A/C). */
    private class Spec(val sinal: SinalCan, val principais: List<PassoAnalise>, val relacionados: Set<PassoAnalise>, val pisca: Boolean, val contra: Set<PassoAnalise>? = null)

    private val specs = listOf(
        Spec(SinalCan.SetaEsquerda, listOf(PassoAnalise.SetaEsquerda), setOf(PassoAnalise.SetaEsquerda, PassoAnalise.Alerta), true),
        Spec(SinalCan.SetaDireita, listOf(PassoAnalise.SetaDireita), setOf(PassoAnalise.SetaDireita, PassoAnalise.Alerta), true),
        // Chave de luzes em sequência (lanterna → farol → neblina): em cada posição as anteriores também estão ligadas.
        Spec(SinalCan.Farolete, listOf(PassoAnalise.Farolete), setOf(PassoAnalise.Farolete, PassoAnalise.FarolBaixo, PassoAnalise.BaseFarol, PassoAnalise.FarolAlto, PassoAnalise.Neblina), false),
        Spec(SinalCan.Farol, listOf(PassoAnalise.FarolBaixo), setOf(PassoAnalise.FarolBaixo, PassoAnalise.BaseFarol, PassoAnalise.FarolAlto, PassoAnalise.Neblina), false),
        // Neblina só funciona com o farol baixo ligado: compara só com o passo do farol baixo.
        Spec(SinalCan.Neblina, listOf(PassoAnalise.Neblina), setOf(PassoAnalise.Neblina), false),
        // Farol alto só funciona com o farol baixo ligado: compara só com o passo do farol baixo.
        // Compara com a "Base com farol" (mesmo farol ligado, sem o alto); se ela não existir, com o passo do farol baixo.
        // O farol alto está desligado em todos os outros passos: compara com todos (evita pegar um byte que só varia).
        Spec(SinalCan.FarolAlto, listOf(PassoAnalise.FarolAlto), setOf(PassoAnalise.FarolAlto), false),
        // Pisca-alerta: o botão não mexe nos bits das setas; procura a mensagem própria.
        Spec(SinalCan.Alerta, listOf(PassoAnalise.Alerta), setOf(PassoAnalise.Alerta), true),
        Spec(SinalCan.Freio, listOf(PassoAnalise.Freio), setOf(PassoAnalise.Freio, PassoAnalise.MarchaR, PassoAnalise.MarchaN, PassoAnalise.MarchaD, PassoAnalise.MarchaP), false),
        Spec(SinalCan.Porta, listOf(PassoAnalise.Porta), setOf(PassoAnalise.Porta), false),
        Spec(SinalCan.Cinto, listOf(PassoAnalise.Cinto), setOf(PassoAnalise.Cinto), false),
        Spec(SinalCan.MarchaR, listOf(PassoAnalise.MarchaR), setOf(PassoAnalise.MarchaR), false),
        Spec(SinalCan.MarchaN, listOf(PassoAnalise.MarchaN), setOf(PassoAnalise.MarchaN), false),
        Spec(SinalCan.MarchaD, listOf(PassoAnalise.MarchaD), setOf(PassoAnalise.MarchaD), false),
        Spec(SinalCan.MarchaS, listOf(PassoAnalise.MarchaS), setOf(PassoAnalise.MarchaS), false),
        // A/C: nos outros passos ele podia estar ligado ou não; compara só "A/C ligado" com "A/C desligado".
        Spec(SinalCan.ArCondicionado, listOf(PassoAnalise.ArLigado), setOf(PassoAnalise.ArLigado), false, contra = setOf(PassoAnalise.ArDesligado)),
        // ECON e VSA: ficam ligados ou desligados nos outros passos sem aviso: compara só o par ligado × desligado.
        Spec(SinalCan.Econ, listOf(PassoAnalise.EconLigado), setOf(PassoAnalise.EconLigado), false, contra = setOf(PassoAnalise.EconDesligado)),
        Spec(SinalCan.VsaOff, listOf(PassoAnalise.VsaDesligado), setOf(PassoAnalise.VsaDesligado), false, contra = setOf(PassoAnalise.VsaAtivo)),
        // Piloto automático (botão principal): desligado em todos os outros passos.
        Spec(SinalCan.Piloto, listOf(PassoAnalise.Cruzeiro), setOf(PassoAnalise.Cruzeiro), false),
        // Reserva: compara com a Base (tanque normal, aviso apagado).
        Spec(SinalCan.Reserva, listOf(PassoAnalise.Reserva), setOf(PassoAnalise.Reserva), false, contra = setOf(PassoAnalise.Base)),
        // P: todos os passos foram feitos em P, menos R, N e D.
        Spec(SinalCan.MarchaP, listOf(PassoAnalise.Base, PassoAnalise.MarchaP),
            PassoAnalise.entries.toSet() - setOf(PassoAnalise.MarchaR, PassoAnalise.MarchaN, PassoAnalise.MarchaD, PassoAnalise.MarchaS), false),
    )

    private fun ehDiagnostico(id: String) = id.length == 8 && id.startsWith("18DA")

    /**
     * Marcha em que um passo foi de fato capturado, pela mensagem 0x188 do câmbio deste Civic (análises de 29 e 30/11):
     * byte 2 com o bit 80 = D; byte 0 com o bit 04 = R; senão P ou N. Null = a captura não tem essa mensagem.
     */
    fun marchaDoPasso(cap: Map<String, List<Set<Int>>>?): Char? {
        // Byte 3 da 0x188 = posição da alavanca: 01 P, 02 R, 04 N, 08 D, 10 S (N fica junto com P nos grupos de comparação).
        val b3 = cap?.get("188")?.getOrNull(3)?.singleOrNull() ?: return null
        return when (b3 and 0x1F) { 0x02 -> 'R'; 0x08 -> 'D'; 0x10 -> 'S'; else -> 'P' }
    }

    fun marchaEsperada(p: PassoAnalise): Char = when (p) { PassoAnalise.MarchaR -> 'R'; PassoAnalise.MarchaD -> 'D'; PassoAnalise.MarchaS -> 'S'; else -> 'P' }

    /** Passos feitos numa marcha diferente da pedida (ex.: o passo do cinto feito em D). */
    fun foraDaMarcha(capturas: Map<PassoAnalise, Map<String, List<Set<Int>>>>): Map<PassoAnalise, Char> =
        capturas.mapNotNull { (p, c) -> marchaDoPasso(c)?.takeIf { it != marchaEsperada(p) }?.let { p to it } }.toMap()

    /**
     * Devolve a melhor regra encontrada para cada sinal (só os que deu para identificar com segurança). Cada passo é
     * comparado só com passos feitos na mesma marcha (um passo feito em D por engano não confunde o resto: ele é comparado
     * com os outros passos em D). Capturas vazias são ignoradas.
     */
    fun aprender(capturasTodas: Map<PassoAnalise, Map<String, List<Set<Int>>>>): Map<SinalCan, RegraCan> {
        val capturas = capturasTodas.filterValues { it.isNotEmpty() }
        if (capturas.isEmpty()) return emptyMap()
        fun grupo(p: PassoAnalise) = marchaDoPasso(capturas[p]) ?: marchaEsperada(p)
        val saida = LinkedHashMap<SinalCan, RegraCan>()
        for (spec in specs) {
            val marchas = setOf(SinalCan.MarchaP, SinalCan.MarchaR, SinalCan.MarchaD, SinalCan.MarchaN, SinalCan.MarchaS)
            val (principais, inativos) = if (spec.sinal in marchas && spec.sinal != SinalCan.MarchaN) {
                // Marchas: todos os passos feitos naquela marcha contra todos os feitos nas outras.
                val alvo = when (spec.sinal) { SinalCan.MarchaR -> 'R'; SinalCan.MarchaD -> 'D'; SinalCan.MarchaS -> 'S'; else -> 'P' }
                capturas.filterKeys { grupo(it) == alvo }.values.toList() to capturas.filterKeys { grupo(it) != alvo }.values.toList()
            } else {
                val prin = spec.principais.filter { capturas[it] != null }
                if (prin.isEmpty()) continue
                val g = grupo(prin.first())
                prin.filter { grupo(it) == g }.mapNotNull { capturas[it] } to
                    capturas.filterKeys { k -> grupo(k) == g && (if (spec.contra != null) k in spec.contra else k !in spec.relacionados) }.values.toList()
            }
            if (principais.isEmpty() || inativos.isEmpty()) continue
            regra(spec, principais, inativos)?.let { saida[spec.sinal] = it }
        }
        return saida
    }

    private fun regra(spec: Spec, principais: List<Map<String, List<Set<Int>>>>, inativos: List<Map<String, List<Set<Int>>>>): RegraCan? {
        val ids = principais.map { it.keys }.reduce { a, b -> a intersect b }.filterNot { ehDiagnostico(it) }
        val achados = ArrayList<Pair<RegraCan, Int>>() // regra e "custo" (bits usados)
        for (id in ids) {
            val emInativos = inativos.mapNotNull { it[id] }
            // ID que só aparece com o sinal ligado: regra de presença (precisa sumir em todos os outros passos).
            if (emInativos.isEmpty()) { achados += RegraCan(id, 0, 0, 0) to 9; continue }
            val tam = principais.minOf { it.getValue(id).size }
            for (pos in 0 until tam) {
                val u = emInativos.flatMap { it.getOrNull(pos) ?: emptySet() }.toSet()
                if (u.isEmpty()) continue
                // Byte que assume muitos valores diferentes nos outros passos é contador ou valor analógico, não um comando.
                if (u.size > 8) continue
                val w = principais.flatMap { it.getValue(id)[pos] }.toSet()
                if (!spec.pisca && w.size > 4) continue
                // Pisca: os valores "ligado" são os que nunca aparecem com o sinal desligado.
                val a = if (spec.pisca) w - u else w
                if (a.isEmpty()) continue
                if (!spec.pisca && w.any { it in u }) continue
                var cA = 0xFF
                for (bit in 0..7) { val m = 1 shl bit; if (a.map { it and m }.distinct().size > 1) cA = cA and m.inv() }
                cA = cA and 0xFF
                val valA = a.first() and cA
                if (cA == 0 || u.any { (it and cA) == valA }) continue
                // Menor conjunto de bits que ainda separa de todos os valores "desligado" (cobertura gulosa).
                var resto = u.toList()
                var escolhidos = 0
                while (resto.isNotEmpty()) {
                    val melhor = (0..7).filter { cA and (1 shl it) != 0 && escolhidos and (1 shl it) == 0 }
                        .maxByOrNull { b -> resto.count { ((it xor valA) and (1 shl b)) != 0 } } ?: break
                    escolhidos = escolhidos or (1 shl melhor)
                    resto = resto.filter { ((it xor valA) and escolhidos) == 0 }
                }
                if (resto.isNotEmpty()) continue
                achados += RegraCan(id, pos, escolhidos, valA and escolhidos) to Integer.bitCount(escolhidos)
            }
        }
        // Preferência: menos bits; empate, IDs de 11 bits (tráfego do carro) antes dos de 29 bits.
        return achados.minWithOrNull(compareBy({ it.second }, { if (it.first.id.length == 3) 0 else 1 }, { it.first.id }, { it.first.posicao }))?.first
    }
}
