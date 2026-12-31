package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** M03. O motor contra todas as distribuições possíveis, testadas uma unidade por vez em estoques pequenos. */
class BuscaExaustivaTest {
    private val gerador = GeradorDeCenarios(
        semente = 3003,
        codigos = listOf("3001", "3020"),
        maximoDeOrigens = 3,
        maximoDeLinhas = 4,
        maiorQuantidade = 2,
    )

    private val cenarios = generateSequence { gerador.proximo() }
        .filter { it.unidadesLivres.size in 1..8 && it.pecasPedidas().size in 1..6 }
        .take(600)
        .toList()

    @Test
    fun `M03 nenhuma distribuicao entrega mais do que o motor`() {
        var comTroca = 0
        var comSobraInsuficiente = 0
        for (cenario in cenarios) {
            val resumo = comparar(cenario.estoque(), cenario.alvo(), ModoCor.QUALQUER_COR)
            val melhor = BuscaExaustiva(cenario.unidadesLivres.map { it.item }, cenario.pecasPedidas())

            assertEquals("Exatas em $cenario", melhor.maximoDeExatas, resumo.exatas)
            assertEquals("Com outras cores em $cenario", melhor.maximoMantendoExatas, resumo.atendidas)
            assertEquals("Priorizar a cor exata não custa peças", melhor.maximoSemPreferencia, resumo.atendidas)
            assertEquals("Demanda de $cenario", cenario.pecasPedidas().size.toLong(), resumo.necessarias)
            assertTrue("Exatas ≤ flexíveis em $cenario", resumo.exatas <= resumo.atendidas)
            assertTrue("Flexíveis ≤ demanda em $cenario", resumo.atendidas <= resumo.necessarias)
            if (resumo.substituidas > 0) comTroca++
            if (resumo.substituidas > 0 && resumo.faltam > 0) comSobraInsuficiente++
        }
        assertTrue("A amostra precisa ter trocas: $comTroca", comTroca >= 100)
        assertTrue("A amostra precisa ter sobras insuficientes: $comSobraInsuficiente", comSobraInsuficiente >= 40)
    }

    @Test
    fun `M03 nenhuma distribuicao entrega mais figuras do que o motor`() {
        var comFiguras = 0
        for (cenario in cenarios) {
            val resumo = comparar(cenario.estoque(), cenario.alvo(), ModoCor.EXATA)
            val pedidas = cenario.figurasDoAlvo.orEmpty()
                .flatMap { linha -> List(linha.quantidade.toInt()) { Item.Figura(linha.figNum) } }
            val melhor = BuscaExaustiva(cenario.unidadesLivres.map { it.item }, pedidas)

            assertEquals("Figuras em $cenario", melhor.maximoDeExatas, resumo.figurasAtendidas)
            if (resumo.figurasAtendidas > 0) comFiguras++
        }
        assertTrue("A amostra precisa ter figuras atendidas: $comFiguras", comFiguras >= 40)
    }

    @Test
    fun `M03 nenhuma origem fornece alem do saldo`() {
        for (cenario in cenarios) {
            for (modo in ModoCor.entries) cenario.conferirDetalhamento(modo)
        }
    }

    @Test
    fun `M03 com todas as trocas o total e o menor entre oferta e demanda de cada codigo`() {
        for (cenario in cenarios) {
            val oferta = cenario.unidadesLivres.mapNotNull { it.item as? Item.Peca }
                .groupingBy { it.chave.partNum }.eachCount()
            val demanda = cenario.pecasPedidas().groupingBy { it.chave.partNum }.eachCount()
            val esperado = demanda.entries.sumOf { (codigo, pedidas) -> minOf(pedidas, oferta[codigo] ?: 0) }

            val resumo = comparar(cenario.estoque(), cenario.alvo(), ModoCor.QUALQUER_COR)
            assertEquals("$cenario", esperado.toLong(), resumo.atendidas)
        }
    }

    private fun Cenario.pecasPedidas(): List<Item.Peca> =
        pecasDoAlvo.flatMap { linha -> List(linha.quantidade.toInt()) { Item.Peca(linha.chave) } }
}
