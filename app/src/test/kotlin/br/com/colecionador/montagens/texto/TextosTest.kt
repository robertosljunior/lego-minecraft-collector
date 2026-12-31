package br.com.colecionador.montagens.texto

import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.detalhar
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import br.com.colecionador.montagens.catalogo.pacoteVariado
import br.com.colecionador.montagens.dados.ColecaoDeTeste
import br.com.colecionador.montagens.dados.teste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextosTest {
    @get:Rule
    internal val colecao = ColecaoDeTeste()

    private suspend fun faltas(setNum: String, modo: ModoCor): String {
        val foto = colecao.foto()
        val alvo = foto.catalogo!!.conjuntos.single { it.setNum == setNum }
        return textoDeFaltas(alvo, detalhar(foto.estoque(FiltroEstoque()), foto.inventarioDe(alvo), modo), foto.dicionario)
    }

    /** U03: coerente com o modo, figuras à parte e nada sobre onde as peças ficam. */
    @Test
    fun `texto de faltas nos dois modos`() = teste {
        colecao.importar(pacoteDeDemonstracao())
        colecao.cadastrar("DEMO-A")

        assertEquals(
            """
            Faltas para montar Ponte pequena (DEMO-B)
            Modo: cores originais

            Peças
            2 peças em 1 combinação de código e cor
            - 2 × Bloco 2 × 4 · código 3001 · cor Azul (1)

            Minifiguras
            - 1 × Vigia · código DEMO-F

            Contagem de peças diretas e minifiguras inteiras, sem sobressalentes.
            """.trimIndent(),
            faltas("DEMO-B", ModoCor.EXATA),
        )
        val flexivel = faltas("DEMO-B", ModoCor.QUALQUER_COR)
        assertTrue(flexivel, "Modo: aceitando outras cores" in flexivel)
        assertTrue(flexivel, "- 1 × Bloco 2 × 4 · código 3001 · cor Azul (1)" in flexivel)
        assertTrue(flexivel, "1 peça será usada em outra cor e não está na lista." in flexivel)
        assertFalse(flexivel, "Caixa" in flexivel)
    }

    /** Quem recebe o texto não vê a tela, então o próprio texto diz de onde vêm os números. */
    @Test
    fun `simulacao e estimativa sao ditas no texto`() = teste {
        colecao.importar(pacoteDeDemonstracao())
        colecao.cadastrar("DEMO-A", conferida = false)
        val foto = colecao.foto()
        val alvo = foto.catalogo!!.conjuntos.single { it.setNum == "DEMO-B" }
        val detalhe = detalhar(foto.estoque(FiltroEstoque()), foto.inventarioDe(alvo), ModoCor.EXATA)
        val simulado = textoDeFaltas(alvo, detalhe, foto.dicionario, simulando = true)
        assertTrue(simulado, "Simulação: conta com conjuntos que continuam montados." in simulado)
        assertTrue(simulado, "Estimativa: parte das peças vem de caixas que ninguém conferiu." in simulado)
        assertFalse("Simulação" in textoDeFaltas(alvo, detalhe, foto.dicionario))
    }

    @Test
    fun `figuras desconhecidas sao ditas no texto`() = teste {
        colecao.importar(pacoteVariado())
        val texto = faltas("T-2", ModoCor.EXATA)
        assertTrue(texto, "Não verificadas no catálogo." in texto)
    }

    @Test
    fun `busca ignora acentos, caixa, ordem e o sinal de vezes`() {
        val placa = normalizar("3023 Placa 1 × 2 · Dourado pérola")
        for (texto in listOf("placa 1x2", "PEROLA placa", "1 X 2", "3023", "  dourado  ", "")) {
            assertTrue(texto, Consulta(texto).combina(placa))
        }
        for (texto in listOf("1x4", "laca", "023", "placa azul")) assertFalse(texto, Consulta(texto).combina(placa))
        assertTrue(Consulta("21137").combina(normalizar("21137-1 A Caverna da Montanha")))
    }

    @Test
    fun `numeros nunca arredondam para cima`() {
        assertEquals("60,0%", formatarPercentual(297, 495))
        assertEquals("99,9%", formatarPercentual(9_999, 10_000))
        assertEquals("100,0%", formatarPercentual(5, 5))
        assertEquals("1.528", formatarNumero(1528))
        assertEquals("30/12/2026", formatarData("2026-12-30"))
    }

    @Test
    fun `manual so para codigo de caixa`() {
        assertEquals("https://www.lego.com/pt-br/service/building-instructions/21137", enderecoDoManual("21137-1"))
        for (codigo in listOf("DEMO-A", "21137", "21137-1/../x", "21137-1?x=1", "")) assertNull(codigo, enderecoDoManual(codigo))
    }
}
