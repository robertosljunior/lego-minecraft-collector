package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Onde está cada item, inclusive o que não fornece peças agora, e a fotografia que sustenta os cálculos. */
class PatrimonioTest {
    private val vermelha = "3001" cor VERMELHO
    private val azul = "3001" cor AZUL
    private val placa = "3020" cor PRETO
    private val torre = inventario(vermelha to 3, placa to 1, figuras = mapOf("vigia" to 1))

    @Test
    fun `localizar mostra livres e retidas, com o motivo e ja sem as perdas`() {
        val estoque = estoque(
            copias = listOf(
                copia("livre", torre),
                copia("estante", torre, protegida = true),
                copia("presumida", inventario(vermelha to 1), protegida = true, conferida = false),
            ),
            avulsas = listOf(
                avulsa("pote", azul, 2),
                avulsa("lata", vermelha, 1),
                figuraAvulsa("vitrine", "ovelha", 1),
            ),
            ajustes = listOf(
                perda("livre", vermelha, 1),
                perda("estante", placa, 1),
                perdaDeFigura("livre", "vigia", 1),
            ),
            filtro = FiltroEstoque(somenteConferidas = true, excluidas = setOf("lata")),
        )

        val pecas = localizarPecas(estoque)
        assertEquals(
            listOf(Triple(azul, 2L, 2L), Triple(vermelha, 7L, 2L), Triple(placa, 1L, 1L)),
            pecas.map { Triple(it.chave, it.total, it.livres) },
        )
        assertEquals(
            listOf(
                Triple("livre", 2L, emptySet()),
                Triple("lata", 1L, setOf(MotivoRetencao.EXCLUIDA)),
                Triple("estante", 3L, setOf(MotivoRetencao.PROTEGIDA)),
                Triple("presumida", 1L, setOf(MotivoRetencao.PROTEGIDA, MotivoRetencao.NAO_CONFERIDA)),
            ),
            pecas.single { it.chave == vermelha }.unidades.map { Triple(it.origem.id, it.quantidade, it.motivos) },
        )
        assertEquals(
            listOf(Triple("ovelha", 1L, 1L), Triple("vigia", 1L, 0L)),
            localizarFiguras(estoque).map { Triple(it.figNum, it.total, it.livres) },
        )
        assertEquals(2L to 0L, estoque.disponivel(vermelha) to estoque.disponivel("3001" cor PRETO))
        assertEquals(1L to 0L, estoque.figurasDisponiveis("ovelha") to estoque.figurasDisponiveis("vigia"))
    }

    @Test
    fun `em colecoes sorteadas o patrimonio soma tudo e as livres batem com o estoque`() {
        val gerador = GeradorDeCenarios(
            semente = 6006,
            codigos = listOf("3001", "3020", "3068b"),
            maximoDeOrigens = 5,
            maximoDeLinhas = 8,
            maiorQuantidade = 4,
        )
        repeat(200) {
            val cenario = gerador.proximo()
            val estoque = cenario.estoque()
            val pecas = localizarPecas(estoque)
            val figuras = localizarFiguras(estoque)
            val tudo = cenario.copy(filtro = FiltroEstoque(liberadas = cenario.copias.map { it.id }.toSet()))

            assertEquals(tudo.contar<Item.Peca>(), pecas.associate { Item.Peca(it.chave) to it.total })
            assertEquals(tudo.contar<Item.Figura>(), figuras.associate { Item.Figura(it.figNum) to it.total })
            assertEquals(
                cenario.contar<Item.Peca>(),
                pecas.filter { it.livres > 0 }.associate { Item.Peca(it.chave) to it.livres },
            )
            assertEquals(
                cenario.contar<Item.Figura>(),
                figuras.filter { it.livres > 0 }.associate { Item.Figura(it.figNum) to it.livres },
            )
            assertEquals(cenario.unidadesLivres.size.toLong(), estoque.totalPecas + estoque.totalFiguras)
        }
    }

    @Test
    fun `a fotografia nao acompanha mudancas nas colecoes que a formaram`() {
        val copias = mutableListOf(copia("estante", torre, protegida = true), copia("livre", torre))
        val lotes = mutableListOf(avulsa("pote", azul, 1))
        val ajustes = mutableListOf(perda("livre", vermelha, 1))
        val liberadas = mutableSetOf("estante")
        val excluidas = mutableSetOf("pote")
        val estoque = montarEstoque(copias, ajustes, lotes, FiltroEstoque(liberadas = liberadas, excluidas = excluidas))
        val antes = localizarPecas(estoque)

        copias.clear()
        lotes.clear()
        ajustes.clear()
        liberadas.clear()
        excluidas += "livre"

        assertEquals(antes, localizarPecas(estoque))
        val simulacao = simular(estoque, AlteracoesTemporarias(), torre, ModoCor.EXATA)
        assertEquals("Simular sem alterações não muda nada", simulacao.antes, simulacao.depois)
        assertEquals(antes, localizarPecas(simulacao.estoqueSimulado))
    }

    private inline fun <reified T : Item> Cenario.contar(): Map<Item, Long> =
        unidadesLivres.map { it.item }.filter { it is T }.groupingBy { it }.eachCount().mapValues { it.value.toLong() }
}
