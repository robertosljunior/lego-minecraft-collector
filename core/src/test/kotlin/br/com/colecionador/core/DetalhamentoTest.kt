package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Alocação unidade a unidade: conservação, ordem documentada e lista de coleta por origem. */
class DetalhamentoTest {
    private val preta = "3001" cor PRETO
    private val azul = "3001" cor AZUL
    private val vermelha = "3001" cor VERMELHO
    private val amarela = "3001" cor AMARELO
    private val placa = "3020" cor PRETO

    @Test
    fun `tres vermelhas atendem duas vermelhas e so uma das duas azuis`() {
        val alvo = inventario(vermelha to 2, azul to 2)
        val estoque = estoque(copias = listOf(copia("caixa", inventario(vermelha to 3))))

        val detalhe = detalhar(estoque, alvo, ModoCor.QUALQUER_COR)

        val caixa = Origem(TipoOrigem.COPIA, "caixa", conferida = true)
        assertEquals(
            listOf(
                LinhaDetalhe(
                    chave = azul,
                    necessarias = 2,
                    disponiveis = 0,
                    usadasExatas = 0,
                    usadasOutrasCores = 1,
                    alocacoes = listOf(Alocacao(caixa, ofertada = vermelha, requerida = azul, quantidade = 1)),
                ),
                LinhaDetalhe(
                    chave = vermelha,
                    necessarias = 2,
                    disponiveis = 3,
                    usadasExatas = 2,
                    usadasOutrasCores = 0,
                    alocacoes = listOf(Alocacao(caixa, ofertada = vermelha, requerida = vermelha, quantidade = 2)),
                ),
            ),
            detalhe.linhas,
        )
        assertEquals(listOf(1L, 0L), detalhe.linhas.map { it.faltam })
        assertEquals(1L, detalhe.resumo.faltam)
        assertEquals(1, detalhe.resumo.tiposEmFalta)
    }

    @Test
    fun `a cor exata de um pedido nunca e gasta para substituir outro`() {
        // A azul vem antes na ordem dos pedidos e não pode levar a única vermelha, que tem dono.
        val alvo = inventario(azul to 1, vermelha to 1)
        val estoque = estoque(copias = listOf(copia("caixa", inventario(vermelha to 1))))

        val detalhe = detalhar(estoque, alvo, ModoCor.QUALQUER_COR)

        assertEquals(listOf(azul to 0L, vermelha to 1L), detalhe.linhas.map { it.chave to it.usadas })
        assertEquals(1L to 0L, detalhe.resumo.exatas to detalhe.resumo.substituidas)
    }

    @Test
    fun `no modo de cor exata as outras cores nao sao usadas nem aparecem na coleta`() {
        val estoque = estoque(avulsas = listOf(avulsa("pote", vermelha, 5)))

        val detalhe = detalhar(estoque, inventario(azul to 1), ModoCor.EXATA)

        assertEquals(emptyList<Alocacao>(), detalhe.linhas.single().alocacoes)
        assertEquals(emptyList<ColetaPorOrigem>(), detalhe.coletas)
        assertEquals(1L, detalhe.resumo.faltam)
        assertEquals("A troca continua sugerida", 1L, detalhe.resumo.substituiveis)
    }

    @Test
    fun `exatas saem das avulsas antes das caixas e depois por identificador`() {
        val estoque = estoque(
            copias = listOf(copia("b-caixa", inventario(vermelha to 9)), copia("a-caixa", inventario(vermelha to 1))),
            avulsas = listOf(avulsa("z-pote", vermelha, 1), avulsa("y-pote", vermelha, 2)),
        )

        val linha = detalhar(estoque, inventario(vermelha to 6), ModoCor.EXATA).linhas.single()

        assertEquals(
            listOf("y-pote" to 2L, "z-pote" to 1L, "a-caixa" to 1L, "b-caixa" to 2L),
            linha.alocacoes.map { it.origem.id to it.quantidade },
        )
        assertEquals("Conta também as que sobram", 13L, linha.disponiveis)
    }

    @Test
    fun `sobras seguem cor pedida, cor ofertada, avulsa antes de caixa e identificador`() {
        val alvo = inventario(vermelha to 4, azul to 3)
        val estoque = estoque(
            copias = listOf(
                copia("b-caixa", inventario(preta to 1)),
                copia("a-caixa", inventario(amarela to 1, preta to 1)),
            ),
            avulsas = listOf(avulsa("z-pote", preta, 1), avulsa("y-pote", amarela, 2)),
        )

        val detalhe = detalhar(estoque, alvo, ModoCor.QUALQUER_COR)

        assertEquals(
            listOf(
                azul to listOf("z-pote" to preta, "a-caixa" to preta, "b-caixa" to preta),
                vermelha to listOf("y-pote" to amarela, "a-caixa" to amarela),
            ),
            detalhe.linhas.map { linha -> linha.chave to linha.alocacoes.map { it.origem.id to it.ofertada } },
        )
        assertEquals(listOf(0L, 1L), detalhe.linhas.map { it.faltam })
        assertEquals("Só a vermelha continua em falta", 1, detalhe.resumo.tiposEmFaltaQualquerCor)
        assertEquals(2, detalhe.resumo.tiposEmFaltaExatos)
    }

    @Test
    fun `a sobra de uma cor comeca depois das unidades usadas na cor exata`() {
        // As exatas gastam o pote inteiro e uma peça da caixa. Só as outras duas da caixa podem virar azuis.
        val estoque = estoque(
            copias = listOf(copia("caixa", inventario(vermelha to 3))),
            avulsas = listOf(avulsa("pote", vermelha, 2)),
        )

        val detalhe = detalhar(estoque, inventario(azul to 5, vermelha to 3), ModoCor.QUALQUER_COR)

        assertEquals(
            listOf(azul to listOf("caixa" to 2L), vermelha to listOf("pote" to 2L, "caixa" to 1L)),
            detalhe.linhas.map { linha -> linha.chave to linha.alocacoes.map { it.origem.id to it.quantidade } },
        )
        assertEquals(3L, detalhe.resumo.faltam)
    }

    @Test
    fun `coletas juntam pecas e figuras de cada origem na ordem de uso`() {
        val alvo = inventario(vermelha to 3, placa to 1, figuras = mapOf("vigia" to 2, "ovelha" to 1))
        val caixa = inventario(vermelha to 2, placa to 1, figuras = mapOf("vigia" to 1))
        val estoque = estoque(
            copias = listOf(copia("caixa", caixa)),
            avulsas = listOf(
                figuraAvulsa("vitrine", "vigia", 1),
                avulsa("sem-uso", "3020" cor AZUL, 7),
                avulsa("pote", vermelha, 1),
            ),
        )

        val detalhe = detalhar(estoque, alvo, ModoCor.EXATA)

        assertEquals(
            listOf(Triple("pote", 1L, 0L), Triple("vitrine", 0L, 1L), Triple("caixa", 3L, 1L)),
            detalhe.coletas.map { Triple(it.origem.id, it.totalPecas, it.totalFiguras) },
        )
        assertEquals(listOf("ovelha" to 1L, "vigia" to 0L), detalhe.figuras?.map { it.figNum to it.faltam })
    }

    @Test
    fun `uma figura so atende a mesma figura, nunca outra nem uma peca de codigo igual`() {
        val alvo = inventario(vermelha to 1, figuras = mapOf("vigia" to 1, "3001" to 1))
        val estoque = estoque(avulsas = listOf(figuraAvulsa("vitrine", "ovelha", 5), avulsa("pote", vermelha, 5)))

        for (modo in ModoCor.entries) {
            val resumo = detalhar(estoque, alvo, modo).resumo
            assertEquals(1L to 0L, resumo.atendidas to resumo.figurasAtendidas)
        }
    }

    @Test
    fun `figuras nao verificadas ficam sem linhas e nao gastam as figuras livres`() {
        val estoque = estoque(avulsas = listOf(figuraAvulsa("vitrine", "vigia", 1)))

        val detalhe = detalhar(estoque, inventario(placa to 1, figuras = null), ModoCor.EXATA)

        assertNull(detalhe.figuras)
        assertEquals(0L, detalhe.resumo.figurasAtendidas)
        assertEquals(emptyList<ColetaPorOrigem>(), detalhe.coletas)
    }

    @Test
    fun `invariantes valem para centenas de colecoes sorteadas nos dois modos`() {
        val gerador = GeradorDeCenarios(
            semente = 4004,
            codigos = listOf("3001", "3020", "3068b", "3068bpr0001"),
            maximoDeOrigens = 5,
            maximoDeLinhas = 10,
            maiorQuantidade = 6,
        )
        val situacoes = HashSet<Situacao>()
        var soPresumidasNaTroca = 0
        repeat(500) {
            val cenario = gerador.proximo()
            val exata = cenario.conferirDetalhamento(ModoCor.EXATA).resumo
            val qualquerCor = cenario.conferirDetalhamento(ModoCor.QUALQUER_COR).resumo

            assertEquals("O modo só muda o que está em uso", exata.copy(modo = ModoCor.QUALQUER_COR), qualquerCor)
            situacoes += listOf(exata.situacao, qualquerCor.situacao)
            if (qualquerCor.estimativa && !exata.estimativa) soPresumidasNaTroca++
        }
        assertEquals("A amostra precisa passar por todas as situações", Situacao.entries.toSet(), situacoes)
        assertTrue("A amostra precisa ter trocas presumidas: $soPresumidasNaTroca", soPresumidasNaTroca >= 20)
    }
}
