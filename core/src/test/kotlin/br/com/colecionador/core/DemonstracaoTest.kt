package br.com.colecionador.core

import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tabela "Demonstração com duas caixas" de TESTES.md, linha a linha, com os conjuntos fictícios publicados. */
class DemonstracaoTest {
    private val catalogo = lerJson(raizDoProjeto.resolve("docs/validacao/casos.json")).lista("catalog")
        .map { it.jsonObject }
        .associateBy { it.texto("name") }

    private val torre = conjunto("Torre de vigia")
    private val ponte = conjunto("Ponte pequena")
    private val blocoAzul = "3001" cor AZUL

    @Test
    fun `consultar a ponte`() = conferir(abrir(protegida = false, avulsa = false), "3/5", "4/5", "1/2")

    @Test
    fun `adicionar uma peca 3001 azul avulsa`() =
        conferir(abrir(protegida = false, avulsa = true), "4/5", "5/5", "1/2")

    @Test
    fun `proteger a torre, mantendo a avulsa`() =
        conferir(abrir(protegida = true, avulsa = true), "1/5", "1/5", "0/2")

    @Test
    fun `simular liberar a torre`() =
        conferir(abrir(protegida = true, avulsa = true).com(liberando("torre")), "4/5", "5/5", "1/2")

    @Test
    fun `cancelar a simulacao e reabrir o aplicativo`() {
        val base = abrir(protegida = true, avulsa = true)
        val simulacao = simular(base, liberando("torre"), ponte, ModoCor.QUALQUER_COR)
        assertEquals(4L to 1L, simulacao.ganhoPecas to simulacao.ganhoFiguras)

        conferir(base, "1/5", "1/5", "0/2")
        conferir(abrir(protegida = true, avulsa = true), "1/5", "1/5", "0/2")
    }

    @Test
    fun `o bloco azul sobressalente da torre nao entra no estoque`() {
        assertEquals(listOf(LinhaPeca(blocoAzul, 1)), catalogo.getValue("Torre de vigia").pecas("spares"))

        val estoque = abrir(protegida = false, avulsa = false)
        assertEquals(0L, estoque.disponivel(blocoAzul))
        assertEquals(4L, estoque.totalPecas)
    }

    /** O estoque montado do zero com o que está gravado na coleção. */
    private fun abrir(protegida: Boolean, avulsa: Boolean): Estoque = estoque(
        copias = listOf(copia("torre", torre, protegida = protegida)),
        avulsas = listOf(avulsa("avulsa", blocoAzul, 1)).filter { avulsa },
    )

    /** Nas mesmas colunas da tabela: exatas, com outras cores e figuras atendidas. */
    private fun conferir(estoque: Estoque, exatas: String, comOutrasCores: String, figuras: String) {
        val exata = comparar(estoque, ponte, ModoCor.EXATA)
        val qualquerCor = comparar(estoque, ponte, ModoCor.QUALQUER_COR)
        assertEquals("Exatas", exatas, "${exata.atendidas}/${exata.necessarias}")
        assertEquals("Com outras cores", comOutrasCores, "${qualquerCor.atendidas}/${qualquerCor.necessarias}")
        assertEquals("Figuras", figuras, "${exata.figurasAtendidas}/${exata.figurasNecessarias}")
    }

    private fun conjunto(nome: String): Inventario =
        catalogo.getValue(nome).let { Inventario.de(it.pecas("parts"), it.figuras("figures")) }
}
