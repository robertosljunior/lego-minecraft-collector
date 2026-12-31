package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tabela "Como dizer que está pronto" de MOTOR.md e a marca de estimativa. */
class SituacaoTest {
    private val vermelha = "3001" cor VERMELHO
    private val azul = "3001" cor AZUL
    private val preta = "3001" cor PRETO
    private val placa = "3020" cor PRETO
    private val umVigia = mapOf("vigia" to 1)
    private val alvo = inventario(vermelha to 2, placa to 1, figuras = umVigia)

    // Uma linha da tabela por teste

    @Test
    fun `faltam pecas diretas, com as figuras contadas a parte`() {
        val resumo = comparar(comCaixa(vermelha to 1, placa to 1, figuras = umVigia), alvo, ModoCor.EXATA)

        assertEquals(Situacao.FALTAM_PECAS, resumo.situacao)
        assertEquals(1L to 0L, resumo.faltam to resumo.figurasFaltantes)
    }

    @Test
    fun `pecas em ordem e figuras em falta, com ou sem troca de cor`() {
        val exatas = comparar(comCaixa(vermelha to 2, placa to 1), alvo, ModoCor.EXATA)
        val trocadas = comparar(comCaixa(azul to 2, placa to 1), alvo, ModoCor.QUALQUER_COR)

        for (resumo in listOf(exatas, trocadas)) {
            assertEquals(Situacao.FALTAM_FIGURAS, resumo.situacao)
            assertEquals(0L to 1L, resumo.faltam to resumo.figurasFaltantes)
        }
        assertEquals(2L, trocadas.substituidas)
    }

    @Test
    fun `pecas e figuras disponiveis com troca de cor`() {
        val estoque = comCaixa(vermelha to 1, azul to 1, placa to 1, figuras = umVigia)

        assertEquals(Situacao.COMPLETO_COM_OUTRAS_CORES, comparar(estoque, alvo, ModoCor.QUALQUER_COR).situacao)
        assertEquals("Na cor exata, falta", Situacao.FALTAM_PECAS, comparar(estoque, alvo, ModoCor.EXATA).situacao)
    }

    @Test
    fun `tudo exato com origem nao conferida e so provavel`() {
        val estoque = comCaixa(vermelha to 2, placa to 1, figuras = umVigia, conferida = false)

        for (modo in ModoCor.entries) {
            assertEquals(Situacao.PROVAVELMENTE_COMPLETO, comparar(estoque, alvo, modo).situacao)
        }
    }

    @Test
    fun `tudo exato e conferido e completo nas cores originais, mesmo com sobras de outra cor`() {
        val estoque = comCaixa(vermelha to 9, azul to 9, placa to 1, figuras = umVigia)

        for (modo in ModoCor.entries) {
            val resumo = comparar(estoque, alvo, modo)
            assertEquals(Situacao.COMPLETO_NAS_CORES_ORIGINAIS, resumo.situacao)
            assertFalse(resumo.estimativa)
        }
    }

    // Nenhuma completude sem prova

    @Test
    fun `figuras desconhecidas nunca viram montagem completa`() {
        val semFiguras = inventario(vermelha to 2, placa to 1, figuras = null)
        val estoques = listOf(
            comCaixa(vermelha to 2, placa to 1, figuras = mapOf("vigia" to 9)),
            comCaixa(vermelha to 2, placa to 1, conferida = false),
            comCaixa(azul to 2, placa to 1),
        )

        for (estoque in estoques) {
            val resumo = comparar(estoque, semFiguras, ModoCor.QUALQUER_COR)
            assertEquals(0L, resumo.faltam)
            assertEquals(Situacao.FIGURAS_NAO_VERIFICADAS, resumo.situacao)
            assertFalse(resumo.figurasVerificadas)
            assertNull(resumo.figurasNecessarias)
            assertNull(resumo.figurasFaltantes)
        }
    }

    @Test
    fun `lista vazia afirma que o alvo nao tem figuras`() {
        val resumo = comparar(comCaixa(placa to 1), inventario(placa to 1, figuras = emptyMap()), ModoCor.EXATA)

        assertTrue(resumo.figurasVerificadas)
        assertEquals(0L, resumo.figurasFaltantes)
        assertEquals(Situacao.COMPLETO_NAS_CORES_ORIGINAIS, resumo.situacao)
    }

    @Test
    fun `figuras desconhecidas de uma caixa nao fornecem unidades`() {
        val estoque = comCaixa(vermelha to 2, placa to 1, figuras = null)

        assertEquals(0L, estoque.totalFiguras)
        assertEquals(Situacao.FALTAM_FIGURAS, comparar(estoque, alvo, ModoCor.EXATA).situacao)
    }

    @Test
    fun `alvo sem pecas diretas nunca e completo, com figuras, sem figuras ou sem saber`() {
        val estoque = comCaixa(vermelha to 1, figuras = umVigia)

        for (figuras in listOf(umVigia, emptyMap(), null)) {
            for (modo in ModoCor.entries) {
                assertEquals(Situacao.SEM_INVENTARIO, comparar(estoque, inventario(figuras = figuras), modo).situacao)
            }
        }
    }

    @Test
    fun `9999 de 10000 nao e completo em nenhum modo`() {
        for (modo in ModoCor.entries) {
            val resumo = comparar(comCaixa(vermelha to 9_999), inventario(vermelha to 10_000), modo)

            assertEquals(Situacao.FALTAM_PECAS, resumo.situacao)
            assertEquals(1L to 1, resumo.faltam to resumo.tiposEmFalta)
        }
    }

    @Test
    fun `estoque vazio deixa tudo em falta e nao e estimativa`() {
        val resumo = comparar(estoque(), alvo, ModoCor.QUALQUER_COR)

        assertEquals(Situacao.FALTAM_PECAS, resumo.situacao)
        assertEquals(3L to 2, resumo.faltam to resumo.tiposEmFalta)
        assertEquals(1L, resumo.figurasFaltantes)
        assertFalse(resumo.estimativa)
    }

    // Estimativa só quando uma unidade usada vem de origem não conferida

    @Test
    fun `caixa presumida que nao cede nenhuma peca nao gera estimativa`() {
        val completa = inventario(vermelha to 2, azul to 2, placa to 1, figuras = umVigia)
        val estoque = estoque(listOf(copia("a-conferida", completa), copia("b-presumida", completa, conferida = false)))

        for (modo in ModoCor.entries) {
            val resumo = comparar(estoque, alvo, modo)
            assertFalse(resumo.estimativa)
            assertEquals(Situacao.COMPLETO_NAS_CORES_ORIGINAIS, resumo.situacao)
        }
    }

    @Test
    fun `basta uma peca exata de caixa presumida para haver estimativa`() {
        val estoque = estoque(
            copias = listOf(copia("presumida", inventario(vermelha to 2), conferida = false)),
            avulsas = listOf(
                avulsa("pote", vermelha, 1),
                avulsa("lata", placa, 1),
                figuraAvulsa("vitrine", "vigia", 1),
            ),
        )

        val resumo = comparar(estoque, alvo, ModoCor.EXATA)

        assertTrue(resumo.exatasPresumidas)
        assertFalse(resumo.figurasPresumidas)
        assertEquals(Situacao.PROVAVELMENTE_COMPLETO, resumo.situacao)
    }

    @Test
    fun `basta uma figura presumida para haver estimativa`() {
        val estoque = estoque(
            copias = listOf(copia("caixa", inventario(vermelha to 2, placa to 1))),
            avulsas = listOf(figuraAvulsa("vitrine", "vigia", 1, conferida = false)),
        )

        val resumo = comparar(estoque, alvo, ModoCor.EXATA)

        assertTrue(resumo.figurasPresumidas)
        assertFalse(resumo.exatasPresumidas)
        assertEquals(Situacao.PROVAVELMENTE_COMPLETO, resumo.situacao)
    }

    @Test
    fun `avulsa presumida e usada antes da caixa conferida, entao ha estimativa`() {
        val estoque = estoque(
            copias = listOf(copia("caixa", inventario(vermelha to 2, placa to 1))),
            avulsas = listOf(avulsa("pote", vermelha, 1, conferida = false)),
        )

        assertTrue(comparar(estoque, alvo, ModoCor.EXATA).estimativa)
        val semAvulsa = estoque.com(excluindo("pote"))
        assertFalse("Sem ela, a caixa conferida basta", comparar(semAvulsa, alvo, ModoCor.EXATA).estimativa)
    }

    @Test
    fun `substituicao presumida gera estimativa so no modo que aceita outras cores`() {
        val estoque = estoque(
            copias = listOf(copia("caixa", inventario(vermelha to 1, placa to 1, figuras = umVigia))),
            avulsas = listOf(avulsa("pote", azul, 1, conferida = false)),
        )

        val exata = comparar(estoque, alvo, ModoCor.EXATA)
        val qualquerCor = comparar(estoque, alvo, ModoCor.QUALQUER_COR)

        assertFalse(exata.estimativa)
        assertTrue(qualquerCor.substituicoesPresumidas)
        assertTrue(qualquerCor.estimativa)
        assertEquals(Situacao.COMPLETO_COM_OUTRAS_CORES, qualquerCor.situacao)
    }

    @Test
    fun `sobra presumida que nao chega a ser usada nao gera estimativa`() {
        // Falta uma vermelha. A preta conferida vem antes da azul presumida e já resolve.
        val estoque = estoque(
            copias = listOf(copia("caixa", inventario(vermelha to 1, preta to 1, placa to 1))),
            avulsas = listOf(avulsa("pote", azul, 5, conferida = false)),
        )

        val resumo = comparar(estoque, alvo, ModoCor.QUALQUER_COR)

        assertEquals(1L, resumo.substituidas)
        assertFalse(resumo.substituicoesPresumidas)
        assertFalse(resumo.estimativa)
    }

    @Test
    fun `a sobra e presumida quando a parte conferida da cor foi gasta na cor exata`() {
        // As duas azuis conferidas atendem as azuis pedidas. A que sobra para virar vermelha é a presumida.
        val conferida = copia("a-conferida", inventario(azul to 2))
        val presumida = copia("b-presumida", inventario(azul to 1), conferida = false)

        val resumo = comparar(
            estoque(listOf(conferida, presumida)),
            inventario(vermelha to 1, azul to 2),
            ModoCor.QUALQUER_COR,
        )

        assertEquals(0L, resumo.faltam)
        assertFalse(resumo.exatasPresumidas)
        assertTrue(resumo.substituicoesPresumidas)
    }

    @Test
    fun `ha estimativa mesmo quando ainda faltam pecas`() {
        val resumo = comparar(comCaixa(vermelha to 1, conferida = false), alvo, ModoCor.EXATA)

        assertEquals(Situacao.FALTAM_PECAS, resumo.situacao)
        assertTrue(resumo.estimativa)
    }

    private fun comCaixa(
        vararg pecas: Pair<ChavePeca, Int>,
        figuras: Map<String, Int>? = emptyMap(),
        conferida: Boolean = true,
    ): Estoque = estoque(copias = listOf(copia("caixa", inventario(*pecas, figuras = figuras), conferida = conferida)))
}
