package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Critérios, desempates, separações e filtros do ranking. */
class RankingTest {
    private val vermelha = "3001" cor VERMELHO
    private val azul = "3001" cor AZUL
    private val placa = "3020" cor PRETO
    private val menosFaltas = FiltrosRanking(ordem = OrdemRanking.MENOS_FALTAS)
    private val maiorCobertura = FiltrosRanking(ordem = OrdemRanking.MAIOR_COBERTURA)

    /** Dez vermelhas e dois vigias livres. Nenhuma placa. */
    private val estoque = estoque(
        avulsas = listOf(avulsa("pote", vermelha, 10), figuraAvulsa("vitrine", "vigia", 2)),
    )

    // Critérios

    @Test
    fun `menos faltas e maior cobertura respondem perguntas diferentes`() {
        val pequeno = Candidato("Z-1", inventario(vermelha to 1, placa to 1))
        val grande = Candidato("A-1", inventario(vermelha to 10, placa to 2))

        assertEquals("1 falta contra 2", listOf("Z-1", "A-1"), ordem(menosFaltas, grande, pequeno))
        assertEquals("10/12 contra 1/2", listOf("A-1", "Z-1"), ordem(maiorCobertura, pequeno, grande))
    }

    @Test
    fun `o modo de cor escolhido vale para faltas e cobertura`() {
        val emOutraCor = Candidato("A-1", inventario(azul to 4))
        val quaseExato = Candidato("B-1", inventario(vermelha to 3, placa to 1))

        for (criterio in OrdemRanking.entries) {
            val exata = FiltrosRanking(ModoCor.EXATA, criterio)
            val qualquerCor = FiltrosRanking(ModoCor.QUALQUER_COR, criterio)
            assertEquals(listOf("B-1", "A-1"), ordem(exata, emOutraCor, quaseExato))
            assertEquals(listOf("A-1", "B-1"), ordem(qualquerCor, emOutraCor, quaseExato))
        }
    }

    @Test
    fun `cada posicao do ranking repete a comparacao do alvo`() {
        val candidatos = listOf(
            Candidato("A-1", inventario(vermelha to 12)),
            Candidato("B-1", inventario(azul to 2, figuras = null)),
        )

        for (modo in ModoCor.entries) {
            val ranking = classificar(estoque, candidatos, FiltrosRanking(modo))
            for (item in ranking.itens + ranking.figurasNaoVerificadas) {
                assertEquals(comparar(estoque, item.candidato.inventario, modo), item.comparacao)
            }
        }
    }

    // Desempates

    @Test
    fun `menos faltas desempata por figuras, cobertura e codigo`() {
        // Falta uma placa em todos.
        val faltaFigura = Candidato("A-1", inventario(vermelha to 9, placa to 1, figuras = mapOf("vigia" to 3)))
        val menorCobertura = Candidato("B-1", inventario(vermelha to 3, placa to 1))
        val codigoMenor = Candidato("C-1", inventario(vermelha to 4, placa to 1, figuras = mapOf("vigia" to 2)))
        val codigoMaior = Candidato("D-1", inventario(vermelha to 4, placa to 1))

        assertEquals(
            listOf("C-1", "D-1", "B-1", "A-1"),
            ordem(menosFaltas, faltaFigura, menorCobertura, codigoMaior, codigoMenor),
        )
    }

    @Test
    fun `maior cobertura desempata por faltas, figuras e codigo`() {
        // Todos têm metade das peças, em 1/2 ou em 2/4.
        val duasFaltas = Candidato("A-1", inventario(vermelha to 2, placa to 2))
        val faltaFigura = Candidato("B-1", inventario(vermelha to 1, placa to 1, figuras = mapOf("vigia" to 3)))
        val codigoMenor = Candidato("C-1", inventario(vermelha to 1, placa to 1, figuras = mapOf("vigia" to 1)))
        val codigoMaior = Candidato("D-1", inventario(vermelha to 1, placa to 1))

        assertEquals(
            listOf("C-1", "D-1", "B-1", "A-1"),
            ordem(maiorCobertura, duasFaltas, faltaFigura, codigoMaior, codigoMenor),
        )
    }

    @Test
    fun `a ordem de entrada dos candidatos nao muda o ranking`() {
        val sorteio = Random(5005)
        // Quantidades pequenas de propósito, para que quase tudo termine em algum desempate.
        val candidatos = List(60) { i ->
            val pecas = listOf(vermelha, azul, placa).filter { sorteio.nextBoolean() }
                .map { it to sorteio.nextInt(1, 4) }
            val figuras = mapOf("vigia" to sorteio.nextInt(1, 4)).takeIf { sorteio.nextInt(4) > 0 }
            Candidato("S-$i", inventario(*pecas.toTypedArray(), figuras = figuras))
        }

        for (modo in ModoCor.entries) {
            for (criterio in OrdemRanking.entries) {
                val filtros = FiltrosRanking(modo, criterio)
                val esperado = classificar(estoque, candidatos, filtros)
                val listas = listOf(esperado.itens, esperado.figurasNaoVerificadas, esperado.semInventario)
                assertTrue("As três listas precisam ter o que ordenar", listas.all { it.size > 1 })
                repeat(10) { assertEquals(esperado, classificar(estoque, candidatos.shuffled(sorteio), filtros)) }
            }
        }
    }

    // Frações

    @Test
    fun `coberturas que um double confundiria continuam distintas`() {
        val n = 4_000_000_000L
        assertEquals("O par só serve se um double não o distinguir", n.toDouble() / (n + 1), (n + 1.0) / (n + 2), 0.0)
        val estoque = estoque(copias = listOf(copia("caixa", emMassa(vermelha to n, placa to n + 1))))
        // Falta uma peça em cada um. O de menor cobertura tem o menor código e venceria se houvesse empate.
        val menor = Candidato("A-1", emMassa(vermelha to n + 1))
        val maior = Candidato("B-1", emMassa(placa to n + 2))

        for (filtros in listOf(menosFaltas, maiorCobertura)) {
            assertEquals(listOf("B-1", "A-1"), classificar(estoque, listOf(menor, maior), filtros).codigos())
        }
    }

    @Test
    fun `comparar coberturas enormes nao estoura 64 bits`() {
        // Em uma conta de 64 bits, 3,1 bilhões ao quadrado vira um número negativo e o completo ficaria por último.
        val total = 3_100_000_000L
        val estoque = estoque(copias = listOf(copia("caixa", emMassa(vermelha to total, placa to 2_900_000_000L))))
        val completo = Candidato("B-1", emMassa(vermelha to total))
        val incompleto = Candidato("A-1", emMassa(placa to total))

        assertEquals(listOf("B-1", "A-1"), classificar(estoque, listOf(incompleto, completo), maiorCobertura).codigos())
    }

    // Separações

    @Test
    fun `figuras nao verificadas ficam em lista propria, na mesma ordem do ranking`() {
        val completoSemProva = Candidato("B-1", inventario(vermelha to 1, figuras = null))
        val incompletoSemProva = Candidato("A-1", inventario(vermelha to 1, placa to 1, figuras = null))
        val verificado = Candidato("C-1", inventario(vermelha to 1, placa to 5))

        val ranking = classificar(estoque, listOf(incompletoSemProva, verificado, completoSemProva), menosFaltas)

        assertEquals(listOf("C-1"), ranking.codigos())
        assertEquals(
            listOf("B-1" to Situacao.FIGURAS_NAO_VERIFICADAS, "A-1" to Situacao.FALTAM_PECAS),
            ranking.figurasNaoVerificadas.map { it.candidato.setNum to it.comparacao.situacao },
        )
    }

    @Test
    fun `alvos sem pecas ficam fora do ranking, por codigo`() {
        val vazio = Candidato("C-1", inventario())
        val soFiguras = Candidato("B-1", inventario(figuras = mapOf("vigia" to 1)))
        val desconhecido = Candidato("A-1", inventario(figuras = null))
        val comPecas = Candidato("D-1", inventario(placa to 9))

        val ranking = classificar(estoque, listOf(vazio, comPecas, desconhecido, soFiguras), maiorCobertura)

        assertEquals(listOf("D-1"), ranking.codigos())
        assertEquals(listOf(desconhecido, soFiguras, vazio), ranking.semInventario)
        assertEquals(emptyList<ItemRanking>(), ranking.figurasNaoVerificadas)
    }

    // Filtros

    @Test
    fun `filtros de cadastrados e favoritos valem para as tres listas`() {
        val conteudos = listOf(inventario(vermelha to 1), inventario(vermelha to 1, figuras = null), inventario())
        val candidatos = conteudos.flatMapIndexed { i, conteudo ->
            listOf(
                Candidato("$i-comum", conteudo),
                Candidato("$i-favorito", conteudo, favorito = true),
                Candidato("$i-cadastrado", conteudo, copiasCadastradas = 2),
                Candidato("$i-ambos", conteudo, copiasCadastradas = 1, favorito = true),
            )
        }
        fun conferir(ocultarCadastrados: Boolean, somenteFavoritos: Boolean, vararg visiveis: String) {
            val filtros = FiltrosRanking(ocultarCadastrados = ocultarCadastrados, somenteFavoritos = somenteFavoritos)
            val ranking = classificar(estoque, candidatos, filtros)
            assertEquals(visiveis.map { "0-$it" }, ranking.codigos())
            assertEquals(visiveis.map { "1-$it" }, ranking.figurasNaoVerificadas.map { it.candidato.setNum })
            assertEquals(visiveis.map { "2-$it" }, ranking.semInventario.map { it.setNum })
        }

        conferir(ocultarCadastrados = false, somenteFavoritos = false, "ambos", "cadastrado", "comum", "favorito")
        conferir(ocultarCadastrados = true, somenteFavoritos = false, "comum", "favorito")
        conferir(ocultarCadastrados = false, somenteFavoritos = true, "ambos", "favorito")
        conferir(ocultarCadastrados = true, somenteFavoritos = true, "favorito")
    }

    private fun ordem(filtros: FiltrosRanking, vararg candidatos: Candidato): List<String> =
        classificar(estoque, candidatos.toList(), filtros).codigos()

    private fun Classificacao.codigos(): List<String> = itens.map { it.candidato.setNum }

    /** Quantidades acima do limite de uma linha, repartidas em linhas repetidas da mesma peça. */
    private fun emMassa(vararg pecas: Pair<ChavePeca, Long>): Inventario {
        val linhas = pecas.flatMap { (chave, total) ->
            val cheias = List((total / Limites.QUANTIDADE_MAXIMA).toInt()) { Limites.QUANTIDADE_MAXIMA }
            (cheias + total % Limites.QUANTIDADE_MAXIMA).filter { it > 0L }.map { LinhaPeca(chave, it) }
        }
        return Inventario.de(linhas, figuras = emptyList())
    }
}
