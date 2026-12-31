package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.function.ThrowingRunnable

/** Quantidades fora do limite, somas grandes, saldos impossíveis e identificadores errados. */
class LimitesTest {
    private val vermelha = "3001" cor VERMELHO
    private val azul = "3001" cor AZUL
    private val torre = copia("torre", inventario(vermelha to 3, figuras = mapOf("vigia" to 1)))
    private val aceitas = listOf(1L, 1_000_000L)
    private val recusadas = listOf(0L, -1L, 1_000_001L, Long.MIN_VALUE, Long.MAX_VALUE)

    // Quantidades

    @Test
    fun `linha de peca ou figura aceita de 1 a um milhao`() {
        fun total(pecas: Long, figuras: Long) =
            Inventario.de(listOf(LinhaPeca(vermelha, pecas)), listOf(LinhaFigura("vigia", figuras)))
                .let { it.totalPecas to it.totalFiguras }

        for (quantidade in aceitas) assertEquals(quantidade to quantidade, total(quantidade, quantidade))
        for (quantidade in recusadas) {
            recusado { total(pecas = quantidade, figuras = 1) }
            recusado { total(pecas = 1, figuras = quantidade) }
        }
    }

    @Test
    fun `lote avulso aceita de 1 a um milhao`() {
        for (item in listOf(Item.Peca(vermelha), Item.Figura("vigia"))) {
            fun total(quantidade: Long): Long {
                val estoque = estoque(avulsas = listOf(LoteAvulso("pote", item, quantidade, conferido = true)))
                return estoque.totalPecas + estoque.totalFiguras
            }

            for (quantidade in aceitas) assertEquals(quantidade, total(quantidade))
            for (quantidade in recusadas) recusado { total(quantidade) }
        }
    }

    @Test
    fun `linha invalida nao se esconde na soma com outra da mesma peca`() {
        for (quantidade in listOf(0L, -1L)) {
            val linhas = listOf(LinhaPeca(vermelha, 5), LinhaPeca(vermelha, quantidade))
            recusado { Inventario.de(linhas, emptyList()) }
        }
    }

    @Test
    fun `codigos em branco sao recusados`() {
        for (codigo in listOf("", " ")) {
            assertThrows(IllegalArgumentException::class.java) { ChavePeca(codigo, VERMELHO) }
            assertThrows(IllegalArgumentException::class.java) { Item.Figura(codigo) }
        }
    }

    @Test
    fun `codigos parecidos continuam diferentes`() {
        val parecidos = listOf("03001", "3001", "3001A", "3001a", "3001pr0001")
        val todos = inventario(*parecidos.map { it cor VERMELHO to 1 }.toTypedArray())
        assertEquals("Nenhum se funde com outro", parecidos, todos.pecas.keys.map { it.partNum })

        val estoque = estoque(copias = listOf(copia("caixa", todos)))
        for (codigo in parecidos) {
            val resumo = comparar(estoque, inventario(codigo cor AZUL to 9), ModoCor.QUALQUER_COR)
            assertEquals("Só $codigo serve", 1L, resumo.atendidas)
        }
    }

    // Somas

    @Test
    fun `totais acima de 32 bits nao sao truncados`() {
        val estoque = estoque(
            avulsas = List(5_000) { LoteAvulso("pote-$it", Item.Peca(vermelha), 1_000_000, conferido = true) },
        )
        val alvo = Inventario.de(List(5_001) { LinhaPeca(vermelha, 1_000_000) } + LinhaPeca(azul, 1), emptyList())

        assertEquals(5_000_000_000L, estoque.disponivel(vermelha))
        assertEquals(5_000_000_000L, localizarPecas(estoque).single().livres)
        for (modo in ModoCor.entries) {
            val detalhe = detalhar(estoque, alvo, modo)
            assertEquals(5_001_000_001L, detalhe.resumo.necessarias)
            assertEquals(5_000_000_000L, detalhe.resumo.atendidas)
            assertEquals(1_000_001L, detalhe.resumo.faltam)
            assertEquals(5_000_000_000L, detalhe.linhas.last().usadas)
        }
    }

    @Test
    fun `soma que nao cabe em 64 bits falha em vez de dar a volta`() {
        assertEquals(Long.MAX_VALUE, somar(listOf(Long.MAX_VALUE - 1, 1L)))
        assertThrows(ArithmeticException::class.java) { somar(listOf(Long.MAX_VALUE, 1L)) }
    }

    // Saldos

    @Test
    fun `perda pode zerar um item, mas nao passar do que a copia trouxe`() {
        val vermelhas = listOf(perda("torre", vermelha, 1), perda("torre", vermelha, 2))
        val zerado = corrigir(*vermelhas.toTypedArray(), perdaDeFigura("torre", "vigia", 1))
        val saldo = zerado.liberadas.single()
        assertTrue("Um item zerado sai do saldo", saldo.pecas.isEmpty() && saldo.figuras.isEmpty())
        assertEquals(emptyList<PatrimonioPeca>(), localizarPecas(zerado))

        recusado { corrigir(perda("torre", vermelha, 4)) }
        recusado { corrigir(perda("torre", vermelha, 3), perda("torre", vermelha, 1)) }
        recusado { corrigir(perdaDeFigura("torre", "vigia", 2)) }
    }

    @Test
    fun `estorno nao devolve mais do que se perdeu`() {
        assertEquals(3L, corrigir(perda("torre", vermelha, 2), perda("torre", vermelha, -2)).totalPecas)

        recusado { corrigir(perda("torre", vermelha, -1)) }
        recusado { corrigir(perda("torre", vermelha, 2), perda("torre", vermelha, -3)) }
        recusado { corrigir(perdaDeFigura("torre", "vigia", -1)) }
    }

    @Test
    fun `perda de item que a copia nao tem e recusada`() {
        recusado { corrigir(perda("torre", azul, 1)) }
        recusado { corrigir(perdaDeFigura("torre", "ovelha", 1)) }

        val semDados = copia("sem-dados", inventario(vermelha to 1, figuras = null))
        recusado { estoque(listOf(semDados), ajustes = listOf(perdaDeFigura("sem-dados", "vigia", 1))) }
    }

    @Test
    fun `correcao fora do limite e recusada em qualquer ordem`() {
        val doisMilhoes = Inventario.de(List(2) { LinhaPeca(vermelha, 1_000_000) }, emptyList())
        fun saldo(vararg perdas: Long) =
            estoque(listOf(copia("silo", doisMilhoes)), ajustes = perdas.map { perda("silo", vermelha, it) }).totalPecas

        assertEquals("Perdas no limite", 0L, saldo(1_000_000, 1_000_000))
        assertEquals("Estorno no limite", 2_000_000L, saldo(1_000_000, -1_000_000))
        recusado { saldo(1_000_001) }
        recusado { saldo(1_000_000, 1_000_000, -1_000_001) }
        // As mesmas correções somam 1. Sem o limite, uma ordem seria aceita e a outra passaria de 64 bits.
        recusado { saldo(Long.MAX_VALUE, -Long.MAX_VALUE, 1) }
        recusado { saldo(Long.MAX_VALUE, 1, -Long.MAX_VALUE) }
    }

    // Identificadores

    @Test
    fun `identificador repetido entre copias e lotes e recusado`() {
        val pote = avulsa("torre", vermelha, 1)

        recusado { estoque(copias = listOf(torre, torre)) }
        recusado { estoque(avulsas = listOf(pote, pote)) }
        recusado { estoque(copias = listOf(torre), avulsas = listOf(pote)) }
    }

    @Test
    fun `correcao orfa e recusada, inclusive quando cita um lote`() {
        val lotes = listOf(avulsa("pote", vermelha, 5))

        recusado { estoque(listOf(torre), lotes, ajustes = listOf(perda("removida", vermelha, 1))) }
        recusado { estoque(listOf(torre), lotes, ajustes = listOf(perda("pote", vermelha, 1))) }
    }

    private fun corrigir(vararg ajustes: Ajuste): Estoque = estoque(listOf(torre), ajustes = ajustes.toList())

    private fun recusado(operacao: ThrowingRunnable) {
        assertThrows(InventarioInvalidoException::class.java, operacao)
    }
}
