package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** M04 e M05. Entradas, perdas e estornos em cópias independentes. */
class CorrecoesTest {
    private val vermelha = "3001" cor VERMELHO
    private val azul = "3001" cor AZUL
    private val placa = "3020" cor PRETO
    private val torre = inventario(vermelha to 3, placa to 1, figuras = mapOf("vigia" to 1))
    private val ponte = inventario(vermelha to 2, azul to 2, placa to 1, figuras = mapOf("vigia" to 2))

    // M04

    @Test
    fun `M04 adicionar uma peca de cor compativel, perder uma e estornar`() {
        val caixas = listOf(copia("torre", torre))
        val nova = listOf(avulsa("nova", azul, 1))
        val perda = perda("torre", vermelha, 1)

        val antes = estoque(caixas)
        val comEntrada = estoque(caixas, nova)
        val comPerda = estoque(caixas, nova, listOf(perda))
        val comEstorno = estoque(caixas, nova, listOf(perda, perda.copy(perda = -1)))

        assertEquals(3L to 4L, antes.exatasEFlexiveis())
        assertEquals(4L to 5L, comEntrada.exatasEFlexiveis())
        assertEquals("Sem a terceira vermelha, nada sobra para a segunda azul", 4L to 4L, comPerda.exatasEFlexiveis())
        assertEquals(4L to 5L, comEstorno.exatasEFlexiveis())
        assertEquals(localizarPecas(comEntrada), localizarPecas(comEstorno))
    }

    @Test
    fun `M04 perder e reencontrar uma figura muda so as figuras`() {
        fun resumo(vararg perdas: Long): Comparacao {
            val ajustes = perdas.map { perdaDeFigura("torre", "vigia", it) }
            return comparar(estoque(listOf(copia("torre", torre)), ajustes = ajustes), ponte, ModoCor.EXATA)
        }

        assertEquals(3L to 1L, resumo().let { it.exatas to it.figurasAtendidas })
        assertEquals(3L to 0L, resumo(1).let { it.exatas to it.figurasAtendidas })
        assertEquals(resumo(), resumo(1, -1))
    }

    @Test
    fun `M04 em colecoes sorteadas entrada nao reduz, perda nao eleva e estorno restaura`() {
        val gerador = GeradorDeCenarios(
            semente = 4404,
            codigos = listOf("3001", "3020"),
            maximoDeOrigens = 3,
            maximoDeLinhas = 5,
            maiorQuantidade = 3,
        )
        var entradasUteis = 0
        var perdasSentidas = 0
        repeat(150) {
            val cenario = gerador.proximo()
            val antes = cenario.atendidas()
            for (item in cenario.itensDoAlvo()) {
                val lote = LoteAvulso("entrada", item, quantidade = 1, conferido = true)
                val depois = cenario.copy(lotes = cenario.lotes + lote).atendidas()
                assertTrue("Entrada de $item em $cenario", antes.zip(depois).all { (a, b) -> b - a in 0..1 })
                if (depois != antes) entradasUteis++
            }
            for (unidade in cenario.unidadesNasCaixas()) {
                val perda = Ajuste(unidade.origem, unidade.item, perda = 1)
                val comPerda = cenario.copy(ajustes = cenario.ajustes + perda)
                val depois = comPerda.atendidas()
                assertTrue("Perda de $unidade em $cenario", antes.zip(depois).all { (a, b) -> a - b in 0..1 })
                if (depois != antes) perdasSentidas++

                val estornado = comPerda.copy(ajustes = comPerda.ajustes + perda.copy(perda = -1))
                assertEquals("Estorno de $unidade em $cenario", cenario.alocacoes(), estornado.alocacoes())
            }
        }
        assertTrue("A amostra precisa ter entradas úteis: $entradasUteis", entradasUteis >= 100)
        assertTrue("A amostra precisa ter perdas sentidas: $perdasSentidas", perdasSentidas >= 50)
    }

    // M05

    @Test
    fun `M05 de duas copias iguais so a livre fornece, ja descontada a perda`() {
        val estoque = estoque(
            copias = listOf(copia("estante", torre, protegida = true), copia("livre", torre)),
            ajustes = listOf(perda("livre", vermelha, 1)),
        )

        assertEquals(listOf("livre"), estoque.liberadas.map { it.origem.id })
        val retida = estoque.retidas.single()
        assertEquals("estante" to setOf(MotivoRetencao.PROTEGIDA), retida.origem.id to retida.motivos)
        assertEquals(2L, estoque.disponivel(vermelha))
        assertEquals(3L, estoque.totalPecas)

        val detalhe = detalhar(estoque, torre, ModoCor.QUALQUER_COR)
        assertEquals(3L to 1L, detalhe.resumo.atendidas to detalhe.resumo.faltam)
        assertEquals(listOf("livre"), detalhe.coletas.map { it.origem.id })
    }

    @Test
    fun `M05 a perda de uma copia nao desconta da outra`() {
        val estoque = estoque(
            copias = listOf(copia("estante", torre, protegida = true), copia("livre", torre)),
            ajustes = listOf(perda("estante", vermelha, 3)),
        )

        assertEquals(3L, estoque.disponivel(vermelha))
        val comAsDuas = estoque.com(liberando("estante"))
        assertEquals(3L to 2L, comAsDuas.disponivel(vermelha) to comAsDuas.disponivel(placa))
    }

    @Test
    fun `M05 a copia igual nao cobre um saldo negativo`() {
        val copias = listOf(copia("estante", torre), copia("livre", torre))
        val ajustes = listOf(perda("livre", vermelha, 3), perda("livre", vermelha, 1))

        val erro = assertThrows(InventarioInvalidoException::class.java) { estoque(copias, ajustes = ajustes) }

        assertEquals("Perda de 4 em peça 3001, cor 4, que tem 3 na cópia livre.", erro.message)
    }

    private fun Estoque.exatasEFlexiveis(): Pair<Long, Long> =
        comparar(this, ponte, ModoCor.EXATA).let { it.exatas to it.atendidasQualquerCor }

    /** Exatas, com outras cores e figuras. */
    private fun Cenario.atendidas(): List<Long> =
        comparar(estoque(), alvo(), ModoCor.QUALQUER_COR).let { listOf(it.exatas, it.atendidas, it.figurasAtendidas) }

    private fun Cenario.alocacoes(): List<Any?> =
        detalhar(estoque(), alvo(), ModoCor.QUALQUER_COR).let { listOf(it.resumo, it.linhas, it.figuras) }

    /** Cada peça e figura do alvo, mais uma cor que só serve como troca. */
    private fun Cenario.itensDoAlvo(): List<Item> =
        (pecasDoAlvo.map { it.chave } + ("3001" cor 99)).distinct().map { Item.Peca(it) } +
            figurasDoAlvo.orEmpty().map { it.figNum }.distinct().map { Item.Figura(it) }

    /** Uma unidade de cada item que ainda está em alguma caixa, inclusive nas que não fornecem peças agora. */
    private fun Cenario.unidadesNasCaixas(): Set<Unidade> {
        val todasLivres = FiltroEstoque(liberadas = copias.map { it.id }.toSet())
        return copy(lotes = emptyList(), filtro = todasLivres).unidadesLivres.toSet()
    }
}
