package br.com.colecionador.montagens.dados

import br.com.colecionador.core.ChavePeca
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.comparar
import br.com.colecionador.core.detalhar
import br.com.colecionador.montagens.catalogo.comoFonte
import br.com.colecionador.montagens.catalogo.lerJson
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import br.com.colecionador.montagens.catalogo.raizDoProjeto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.system.measureTimeMillis

/**
 * Percorre arquivo, leitor, Room, foto e motor com os inventários públicos. O pacote fica fora do Git, então o teste
 * só roda onde ele foi gerado.
 */
@RunWith(RobolectricTestRunner::class)
class PacoteRealTest {
    @get:Rule
    internal val colecao = ColecaoDeTeste()

    @Before
    fun importar() = teste {
        val arquivo = File(raizDoProjeto, "dados/catalogo-v1.json")
        assumeTrue("Gere dados/catalogo-v1.json com tools/catalogo.py para rodar este teste.", arquivo.exists())
        val analise = colecao.repositorio.analisarPacote { arquivo.inputStream() }
        assertTrue("$analise", analise is AnaliseDePacote.Valido)
        val pacote = (analise as AnaliseDePacote.Valido).pacote
        val importado = ResultadoImportacao.Importado(pacote.conjuntos.size)
        assertEquals(importado, colecao.repositorio.importarPacote(pacote))
        colecao.reabrir()
    }

    @Test
    fun `dez comparacoes de referencia`() = teste {
        val casos = lerJson("docs/validacao/referencia.json").getValue("cases").jsonArray.map { it.jsonObject }
        assertEquals(10, casos.size)
        for (caso in casos) {
            val copias = caso.disponiveis().flatMap { colecao.cadastrar(it) }
            val foto = colecao.foto()
            val alvo = foto.inventarioDe(foto.catalogo!!.conjuntos.single { it.setNum == caso.texto("target") })

            val resultado = comparar(foto.estoque(FiltroEstoque()), alvo, ModoCor.EXATA)

            val obtido = mapOf(
                "required" to resultado.necessarias,
                "matchedExact" to resultado.exatas,
                "missingExact" to resultado.faltamExatas,
                "missingExactKeys" to resultado.tiposEmFaltaExatos.toLong(),
                "matchedAnyColor" to resultado.atendidasQualquerCor,
                "missingAnyColor" to resultado.faltamQualquerCor,
                "requiredFigures" to resultado.figurasNecessarias,
                "matchedFigures" to resultado.figurasAtendidas,
            )
            val esperado = obtido.mapValues { (campo, _) -> caso.getValue(campo).jsonPrimitive.long }
            assertEquals("${caso.disponiveis()} para ${caso.texto("target")}", esperado, obtido)
            for (copia in copias) gravado(colecao.repositorio.removerCopia(novaOperacao(), copia))
        }
    }

    @Test
    fun `R02 mostra de onde sai cada unidade`() = teste {
        for (origem in listOf("21137-1", "21188-1", "21262-1")) colecao.cadastrar(origem)
        val foto = colecao.foto()
        val alvo = foto.inventarioDe(foto.catalogo!!.conjuntos.single { it.numero == "21113" })

        val linha = detalhar(foto.estoque(FiltroEstoque()), alvo, ModoCor.EXATA)
            .linhas.single { it.chave == ChavePeca("6141", 297) }

        val deOnde = linha.alocacoes.associate { alocacao ->
            foto.copias.single { it.id == alocacao.origem.id }.conjunto.numero to alocacao.quantidade
        }
        assertEquals(listOf(8L, 4L, 4L), listOf(linha.necessarias, linha.usadas, linha.faltam))
        assertEquals(mapOf("21137" to 4L), deOnde)
    }

    /** Tempos da JVM do computador, com oito conjuntos. Servem de referência, não de prova para o tablet. */
    @Test
    fun `tempo de conferir e de trocar o catalogo`() = teste {
        val real = File(raizDoProjeto, "dados/catalogo-v1.json").readText()
        val outro = pacoteDeDemonstracao().toString()
        val conferir = ArrayList<Long>()
        val trocar = ArrayList<Long>()
        repeat(40) { rodada ->
            // Alternar garante que toda importação tenha o que gravar. Só o pacote real é medido.
            colecao.repositorio.importarPacote(lerPacote(Json.parseToJsonElement(outro).jsonObject))
            lateinit var analise: AnaliseDePacote
            val leitura = measureTimeMillis { analise = colecao.repositorio.analisarPacote(real.comoFonte()) }
            val pacote = (analise as AnaliseDePacote.Valido).pacote
            val gravacao = measureTimeMillis {
                assertTrue(colecao.repositorio.importarPacote(pacote) is ResultadoImportacao.Importado)
            }
            if (rodada >= 10) {
                conferir += leitura
                trocar += gravacao
            }
        }
        for ((nome, tempos) in listOf("conferir" to conferir.sorted(), "gravar" to trocar.sorted())) {
            println("$nome o pacote de oito conjuntos, ${tempos.size} repetições: mediana ${tempos[14]} ms, percentil 95 ${tempos[28]} ms.")
        }
    }

    private fun JsonObject.texto(campo: String) = getValue(campo).jsonPrimitive.content

    private fun JsonObject.disponiveis() = getValue("available").jsonArray.map { it.jsonPrimitive.content }
}
