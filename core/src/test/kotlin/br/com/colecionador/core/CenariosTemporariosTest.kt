package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** M06, M07 e M08. Excluir a própria caixa, simular desmontagens e combinar liberações sem mexer na coleção. */
class CenariosTemporariosTest {
    private val vermelha = "3001" cor VERMELHO
    private val azul = "3001" cor AZUL
    private val placa = "3020" cor PRETO
    private val torre = inventario(vermelha to 3, placa to 1, figuras = mapOf("vigia" to 1))

    // M06

    @Test
    fun `M06 montar mais um exclui so a propria caixa`() {
        val estoque = estoque(
            copias = listOf(copia("torre-1", torre), copia("torre-2", torre)),
            avulsas = listOf(avulsa("pote", vermelha, 1)),
            ajustes = listOf(perda("torre-2", vermelha, 2)),
        )
        assertEquals(Situacao.COMPLETO_NAS_CORES_ORIGINAIS, comparar(estoque, torre, ModoCor.EXATA).situacao)

        val maisUm = estoque.com(excluindo("torre-1"))

        assertEquals(listOf("pote", "torre-2"), maisUm.liberadas.map { it.origem.id })
        assertEquals(mapOf("torre-1" to setOf(MotivoRetencao.EXCLUIDA)), maisUm.motivos())
        val resumo = comparar(maisUm, torre, ModoCor.EXATA)
        assertEquals(listOf(3L, 1L, 1L), listOf(resumo.exatas, resumo.faltam, resumo.figurasAtendidas))
    }

    @Test
    fun `M06 a exclusao tambem vale quando ja chega no filtro e para lotes avulsos`() {
        val estoque = estoque(
            copias = listOf(copia("torre-1", torre)),
            avulsas = listOf(avulsa("pote", vermelha, 1), avulsa("lata", vermelha, 1)),
            filtro = FiltroEstoque(excluidas = setOf("torre-1", "pote")),
        )

        assertEquals(listOf("lata"), estoque.liberadas.map { it.origem.id })
        assertEquals(1L, comparar(estoque, torre, ModoCor.EXATA).exatas)
    }

    @Test
    fun `M06 no ranking um alvo usa cada unidade uma vez e nao disputa com os outros alvos`() {
        val estoque = estoque(avulsas = listOf(avulsa("pote", vermelha, 1)))
        val duasCores = Candidato("A-1", inventario(vermelha to 1, azul to 1))
        val soVermelha = Candidato("B-1", inventario(vermelha to 1))

        val ranking = classificar(estoque, listOf(duasCores, soVermelha), FiltrosRanking(ModoCor.QUALQUER_COR))

        assertEquals(
            listOf(Triple("B-1", 1L, 0L), Triple("A-1", 1L, 1L)),
            ranking.itens.map { Triple(it.candidato.setNum, it.comparacao.atendidas, it.comparacao.faltam) },
        )
    }

    // M07

    @Test
    fun `M07 liberar na simulacao tira a protecao, mas so conferidas continua valendo`() {
        val base = estoque(
            copias = listOf(
                copia("conferida", torre, protegida = true),
                copia("presumida", torre, protegida = true, conferida = false),
            ),
            avulsas = listOf(avulsa("pote", vermelha, 1), avulsa("lata", vermelha, 5, conferida = false)),
            filtro = FiltroEstoque(somenteConferidas = true),
        )
        assertEquals(listOf("pote"), base.liberadas.map { it.origem.id })
        assertEquals(
            mapOf(
                "lata" to setOf(MotivoRetencao.NAO_CONFERIDA),
                "conferida" to setOf(MotivoRetencao.PROTEGIDA),
                "presumida" to setOf(MotivoRetencao.PROTEGIDA, MotivoRetencao.NAO_CONFERIDA),
            ),
            base.motivos(),
        )

        val comPresumida = simular(base, liberando("presumida"), torre, ModoCor.EXATA)
        assertEquals(0L to 0L, comPresumida.ganhoPecas to comPresumida.ganhoFiguras)
        assertEquals(setOf(MotivoRetencao.NAO_CONFERIDA), comPresumida.estoqueSimulado.motivos()["presumida"])

        val comConferida = simular(base, liberando("conferida"), torre, ModoCor.EXATA)
        assertEquals(3L to 1L, comConferida.ganhoPecas to comConferida.ganhoFiguras)
        assertFalse(comConferida.depois.estimativa)
    }

    @Test
    fun `M07 alternar simulacoes mostra so o ultimo cenario e nao altera a fotografia`() {
        val base = estoque(
            copias = listOf(copia("a", torre, protegida = true), copia("b", inventario(azul to 2), protegida = true)),
            avulsas = listOf(avulsa("pote", placa, 1)),
        )
        val alvo = inventario(vermelha to 3, azul to 2, placa to 1)
        val antes = base.retrato(alvo)

        fun exatas(alteracoes: AlteracoesTemporarias) = simular(base, alteracoes, alvo, ModoCor.EXATA).depois.exatas
        val alternadas = List(6) { exatas(liberando(if (it % 2 == 0) "a" else "b")) }

        // Se a simulação anterior vazasse para a seguinte, o segundo valor já seria 6.
        assertEquals(listOf(4L, 3L, 4L, 3L, 4L, 3L), alternadas)
        assertEquals("Cancelar volta ao que era", 1L, exatas(AlteracoesTemporarias()))
        assertEquals(antes, base.retrato(alvo))
    }

    @Test
    fun `M07 a mesma fotografia serve varias simulacoes ao mesmo tempo`() {
        val alvo = inventario(vermelha to 6, azul to 6, placa to 2, figuras = mapOf("vigia" to 2))
        val base = estoque(
            copias = List(5) {
                copia("caixa-$it", inventario(vermelha to it + 1, azul to 1, placa to 1), protegida = true)
            },
            avulsas = listOf(avulsa("pote", "3001" cor AMARELO, 1)),
        )
        fun simularCaixa(i: Int) = simular(base, liberando("caixa-$i"), alvo, ModoCor.QUALQUER_COR).depois
        val esperadas = List(5, ::simularCaixa)
        assertEquals(listOf(4L, 5L, 6L, 7L, 8L), esperadas.map { it.atendidas })
        val antes = base.retrato(alvo)

        val executor = Executors.newFixedThreadPool(4)
        try {
            val obtidas = executor.invokeAll(List(400) { i -> Callable { simularCaixa(i % 5) } }).map { it.get() }
            assertEquals(List(400) { esperadas[it % 5] }, obtidas)
        } finally {
            executor.shutdown()
        }
        assertEquals(antes, base.retrato(alvo))
    }

    @Test
    fun `M07 liberar ou excluir uma caixa que ja nao existe nao tem efeito`() {
        val base = estoque(
            copias = listOf(copia("torre", torre)),
            filtro = FiltroEstoque(liberadas = setOf("removida"), excluidas = setOf("removida")),
        )
        assertEquals(4L, base.totalPecas)

        val sumidas = AlteracoesTemporarias(liberar = setOf("sumiu"), excluir = setOf("sumiu-tambem"))
        val simulacao = simular(base, sumidas, torre, ModoCor.EXATA)

        assertEquals(simulacao.antes, simulacao.depois)
        assertEquals(base.retrato(torre), simulacao.estoqueSimulado.retrato(torre))
    }

    @Test
    fun `excluir uma caixa na simulacao aparece como ganho negativo`() {
        val base = estoque(copias = listOf(copia("torre", torre)))

        val simulacao = simular(base, excluindo("torre"), torre, ModoCor.EXATA)

        assertEquals(-4L to -1L, simulacao.ganhoPecas to simulacao.ganhoFiguras)
        assertEquals("Liberar não desfaz a exclusão", 0L, simulacao.estoqueSimulado.com(liberando("torre")).totalPecas)
    }

    // M08

    @Test
    fun `M08 duas caixas que suprem a mesma falta ganham juntas so o que faltava`() {
        val alvo = inventario(vermelha to 5, figuras = mapOf("vigia" to 1))
        val base = estoque(
            copias = listOf(copia("a", torre, protegida = true), copia("b", torre, protegida = true)),
            avulsas = listOf(avulsa("pote", vermelha, 1)),
        )
        fun ganho(vararg ids: String) =
            simular(base, liberando(*ids), alvo, ModoCor.EXATA).let { it.ganhoPecas to it.ganhoFiguras }

        assertEquals(3L to 1L, ganho("a"))
        assertEquals(3L to 1L, ganho("b"))
        assertEquals("Faltavam 4 peças e 1 figura", 4L to 1L, ganho("a", "b"))

        val emDuasEtapas = simular(base.com(liberando("a")), liberando("b"), alvo, ModoCor.EXATA)
        assertEquals(1L to 0L, emDuasEtapas.ganhoPecas to emDuasEtapas.ganhoFiguras)
        assertEquals(simular(base, liberando("a", "b"), alvo, ModoCor.EXATA).depois, emDuasEtapas.depois)
    }

    @Test
    fun `M08 com outras cores o ganho do grupo tambem respeita a demanda restante`() {
        val base = estoque(
            copias = listOf(
                copia("a", inventario(vermelha to 2), protegida = true),
                copia("b", inventario("3001" cor AMARELO to 2), protegida = true),
            ),
        )
        fun ganhos(modo: ModoCor) = listOf(liberando("a"), liberando("b"), liberando("a", "b"))
            .map { simular(base, it, inventario(azul to 3), modo).ganhoPecas }

        assertEquals(listOf(2L, 2L, 3L), ganhos(ModoCor.QUALQUER_COR))
        assertEquals(listOf(0L, 0L, 0L), ganhos(ModoCor.EXATA))
    }

    @Test
    fun `M08 em colecoes sorteadas o ganho do grupo nunca passa do que faltava nem da soma`() {
        val gerador = GeradorDeCenarios(
            semente = 8008,
            codigos = listOf("3001", "3020"),
            maximoDeOrigens = 4,
            maximoDeLinhas = 6,
            maiorQuantidade = 4,
        )
        var comDisputa = 0
        repeat(300) {
            val sorteado = gerador.proximo()
            val cenario = sorteado.copy(
                copias = sorteado.copias.map { it.copy(protegida = true) },
                filtro = sorteado.filtro.copy(liberadas = emptySet()),
            )
            val base = cenario.estoque()
            for (modo in ModoCor.entries) {
                val individuais = ganhosPorLiberacao(base, cenario.alvo(), modo)
                val todas = AlteracoesTemporarias(liberar = individuais.map { it.origem.id }.toSet())
                val grupo = simular(base, todas, cenario.alvo(), modo)
                val soma = individuais.sumOf { it.ganhoPecas }

                assertTrue("$cenario", individuais.all { it.ganhoPecas in 0..grupo.ganhoPecas })
                for (ganho in individuais) {
                    val sozinha = simular(base, liberando(ganho.origem.id), cenario.alvo(), modo)
                    assertEquals("$cenario", sozinha.ganhoPecas, ganho.ganhoPecas)
                    assertEquals("$cenario", sozinha.ganhoFiguras, ganho.ganhoFiguras)
                }
                assertTrue("$cenario", grupo.ganhoPecas <= minOf(soma, grupo.antes.faltam))
                if (grupo.ganhoPecas < soma) comDisputa++
            }
        }
        assertTrue("A amostra precisa ter caixas que suprem a mesma falta: $comDisputa", comDisputa >= 100)
    }

    @Test
    fun `ganhos individuais vem do maior para o menor, so de protegidas e recalculados a cada fotografia`() {
        val alvo = inventario(vermelha to 4, placa to 1, figuras = mapOf("vigia" to 1))
        val base = estoque(
            copias = listOf(
                copia("d-igual", inventario(vermelha to 2), protegida = true),
                copia("c-igual", inventario(vermelha to 2), protegida = true),
                copia("b-com-figura", inventario(vermelha to 2, figuras = mapOf("vigia" to 1)), protegida = true),
                copia("a-inutil", inventario(azul to 9), protegida = true),
                copia("e-maior", torre, protegida = true),
                copia("livre", inventario(vermelha to 1)),
            ),
            avulsas = listOf(avulsa("pote", azul, 1)),
        )
        fun Estoque.ganhos() =
            ganhosPorLiberacao(this, alvo, ModoCor.EXATA).map { Triple(it.origem.id, it.ganhoPecas, it.ganhoFiguras) }

        assertEquals(
            listOf(
                Triple("e-maior", 4L, 1L),
                Triple("b-com-figura", 2L, 1L),
                Triple("c-igual", 2L, 0L),
                Triple("d-igual", 2L, 0L),
                Triple("a-inutil", 0L, 0L),
            ),
            base.ganhos(),
        )
        assertEquals(
            "Com a maior liberada nada mais falta, então as outras não ajudam",
            listOf("a-inutil", "b-com-figura", "c-igual", "d-igual").map { Triple(it, 0L, 0L) },
            base.com(liberando("e-maior")).ganhos(),
        )
    }

    private fun Estoque.motivos(): Map<String, Set<MotivoRetencao>> = retidas.associate { it.origem.id to it.motivos }

    /** Tudo o que a coleção mostra a partir desta fotografia. */
    private fun Estoque.retrato(alvo: Inventario): List<Any?> {
        val detalhes = ModoCor.entries.map { detalhar(this, alvo, it) }
        return listOf(
            localizarPecas(this),
            localizarFiguras(this),
            motivos(),
            detalhes.map { listOf(it.resumo, it.linhas, it.figuras) },
        )
    }
}
