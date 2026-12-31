package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.ceil
import kotlin.random.Random
import kotlin.system.measureNanoTime

/**
 * Carga sintética, sem relação com conjuntos reais. Os tempos impressos valem para a JVM do computador em que o teste
 * rodou. A meta de 500 ms é do tablet de referência e só pode ser medida nele.
 */
class DesempenhoTest {
    private val sorteio = Random(9009)
    private val codigos = List(1_500) { "s%04d".format(it) }

    @Test
    fun `recalcular o ranking de 200 alvos sinteticos fica longe do teto`() {
        val candidatos = List(200) { Candidato("S-$it", conjuntoSintetico()) }
        val copias = List(40) { copia("caixa-$it", conjuntoSintetico(), conferida = it % 3 > 0) }
        val lotes = List(20) { avulsa("pote-$it", chaveSintetica(), 5) }
        val filtros = FiltrosRanking(ModoCor.QUALQUER_COR, OrdemRanking.MAIOR_COBERTURA)
        val estoque = estoque(copias, lotes)
        val esperado = classificar(estoque, candidatos, filtros)
        val comTroca = esperado.itens.count { it.comparacao.substituidas > 0 }
        assertTrue("A carga precisa exercitar as trocas de cor: $comTroca", comTroca > 150)

        val linhas = candidatos.sumOf { it.inventario.pecas.size }
        println("Carga sintética: ${candidatos.size} alvos com $linhas linhas e ${copias.size + lotes.size} origens.")
        medir("montarEstoque") { estoque(copias, lotes) }
        val percentil95 = medir("classificar") { classificar(estoque, candidatos, filtros) }
        medir("detalhar um alvo") { detalhar(estoque, candidatos.first().inventario, filtros.modo).coletas }
        val comEstante = estoque(copias.mapIndexed { i, it -> it.copy(protegida = i % 2 == 0) }, lotes)
        medir("ganho de liberar cada uma de 20 cópias") {
            ganhosPorLiberacao(comEstante, candidatos.first().inventario, filtros.modo)
        }

        assertEquals("Repetir não muda o resultado", esperado, classificar(estoque, candidatos, filtros))
        assertTrue("Percentil 95 de $percentil95 ms", percentil95 < TETO_MS)
    }

    /** Aquece, repete e imprime a mediana e o percentil 95. Devolve o percentil 95 em milissegundos. */
    private fun medir(nome: String, operacao: () -> Unit): Double {
        repeat(AQUECIMENTO) { operacao() }
        val tempos = List(REPETICOES) { measureNanoTime(operacao) / 1e6 }.sorted()
        val mediana = (tempos[(REPETICOES - 1) / 2] + tempos[REPETICOES / 2]) / 2
        val percentil95 = tempos[ceil(REPETICOES * 0.95).toInt() - 1]
        println("$nome, $REPETICOES repetições: mediana ${emMs(mediana)}, percentil 95 ${emMs(percentil95)}.")
        return percentil95
    }

    private fun emMs(valor: Double) = "%.1f ms".format(Locale.forLanguageTag("pt-BR"), valor)

    private fun conjuntoSintetico(): Inventario = Inventario.de(
        pecas = List(300) { LinhaPeca(chaveSintetica(), sorteio.nextLong(1, 12)) },
        figuras = List(3) { LinhaFigura("f${sorteio.nextInt(80)}", 1) },
    )

    private fun chaveSintetica() = codigos.random(sorteio) cor sorteio.nextInt(60)

    private companion object {
        const val AQUECIMENTO = 40
        const val REPETICOES = 60

        /** Muito acima do esperado, para só acusar uma mudança de ordem de grandeza. */
        const val TETO_MS = 3_000.0
    }
}
