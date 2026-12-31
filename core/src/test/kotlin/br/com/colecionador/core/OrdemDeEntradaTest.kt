package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** M02. A ordem em que o banco devolve caixas, lotes, correções e linhas não pode aparecer no resultado. */
class OrdemDeEntradaTest {
    private val gerador = GeradorDeCenarios(
        semente = 2002,
        codigos = listOf("3001", "3020", "3068b", "3068bpr0001"),
        maximoDeOrigens = 5,
        maximoDeLinhas = 8,
        maiorQuantidade = 4,
    )

    @Test
    fun `M02 embaralhar a entrada nao muda totais nem alocacoes`() {
        val sorteio = Random(2003)
        var comDisputa = 0
        repeat(120) {
            val cenario = gerador.proximo()
            val esperado = cenario.resultados()
            repeat(6) { assertEquals(esperado, cenario.embaralhado(sorteio).resultados()) }

            val detalhe = detalhar(cenario.estoque(), cenario.alvo(), ModoCor.QUALQUER_COR)
            if (detalhe.coletas.size >= 3 && detalhe.resumo.substituidas > 0) comDisputa++
        }
        assertTrue("A amostra precisa ter várias origens com trocas: $comDisputa", comDisputa >= 20)
    }

    @Test
    fun `M02 linhas repetidas valem o mesmo que uma linha somada`() {
        val somado = inventario("3001" cor VERMELHO to 5, "3020" cor PRETO to 1, figuras = mapOf("fig-1" to 3))
        val repetido = Inventario.de(
            pecas = listOf(
                LinhaPeca("3001" cor VERMELHO, 2),
                LinhaPeca("3020" cor PRETO, 1),
                LinhaPeca("3001" cor VERMELHO, 3),
            ),
            figuras = listOf(LinhaFigura("fig-1", 1), LinhaFigura("fig-1", 2)),
        )

        assertEquals(somado, repetido)
        assertEquals(somado.hashCode(), repetido.hashCode())
        assertEquals(6L, repetido.totalPecas)
        assertEquals(3L, repetido.totalFiguras)
    }

    /** Tudo o que as telas recebem, com a ordem das listas. */
    private fun Cenario.resultados(): List<Any?> {
        val estoque = estoque()
        val alvo = alvo()
        val porModo = ModoCor.entries.flatMap { modo ->
            val detalhe = detalhar(estoque, alvo, modo)
            val ganhos = ganhosPorLiberacao(estoque, alvo, modo)
            listOf(detalhe.resumo, detalhe.linhas, detalhe.figuras, detalhe.coletas, ganhos)
        }
        return porModo + listOf(
            estoque.liberadas.map { it.origem },
            estoque.retidas.map { it.origem to it.motivos },
            localizarPecas(estoque),
            localizarFiguras(estoque),
        )
    }
}
