package br.com.colecionador.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * R01 e R02. O motor contra os resultados agregados de conjuntos reais. As listas de peças só existem no pacote local,
 * que o Git ignora. Sem ele, ou com outra revisão dos conjuntos, os testes são pulados.
 */
class ReferenciaRealTest {
    private val referencia = lerJson(raizDoProjeto.resolve("docs/validacao/referencia.json"))
    private val casos = referencia.lista("cases").map { it.jsonObject }
    private lateinit var conjuntos: Map<String, JsonObject>

    @Before
    fun lerPacoteLocal() {
        val arquivo = raizDoProjeto.resolve("dados/catalogo-v1.json")
        assumeTrue("R01 e R02 precisam de dados/catalogo-v1.json. Gere o pacote com tools/catalogo.py.", arquivo.isFile)
        conjuntos = lerJson(arquivo).lista("sets").map { it.jsonObject }.associateBy { it.texto("setNum") }

        val esperadas = referencia.getValue("inventoryId").jsonObject
            .mapValues { (_, inventario) -> inventario.jsonPrimitive.content to referencia.texto("inventoryVersion") }
        val presentes = esperadas.keys.mapNotNull { conjuntos[it] }
            .associate { it.texto("setNum") to (it.texto("inventoryId") to it.texto("inventoryVersion")) }
        assumeTrue("O pacote local não tem as revisões da referência. Encontradas: $presentes.", presentes == esperadas)
    }

    @Test
    fun `R01 os dez resultados reais batem campo a campo`() {
        assertEquals(10, casos.size)
        for (caso in casos) assertEquals(caso, medir(caso, cenario(caso)))
    }

    @Test
    fun `R01 proteger 21137 equivale a nao ter a caixa e simular a liberacao mostra o ganho`() {
        val todas = listOf("21137-1", "21188-1", "21262-1")
        val comTodas = casos.filter { it.origens() == todas }.associateBy { it.texto("target") }
        val semCaverna = casos.filter { it.origens() == todas - "21137-1" }.associateBy { it.texto("target") }
        assertEquals(5, comTodas.size)
        assertEquals(comTodas.keys, semCaverna.keys)

        for ((alvo, esperado) in semCaverna) {
            val livre = comTodas.getValue(alvo)
            val protegido = cenario(livre).protegendo("21137-1")
            assertEquals(esperado, medir(esperado, protegido))

            for ((modo, campo) in listOf(ModoCor.EXATA to "matchedExact", ModoCor.QUALQUER_COR to "matchedAnyColor")) {
                val simulacao = simular(protegido.estoque(), liberando("21137-1"), protegido.alvo(), modo)
                assertEquals("Depois em $alvo", livre.inteiro(campo), simulacao.depois.atendidas)
                assertEquals("Ganho em $alvo", livre.inteiro(campo) - esperado.inteiro(campo), simulacao.ganhoPecas)
            }
        }
    }

    @Test
    fun `R01 o detalhe de conjuntos reais bate com a separacao de uma peca por vez`() {
        for (caso in casos) {
            for (modo in ModoCor.entries) cenario(caso).conferirDetalhamento(modo)
        }
    }

    @Test
    fun `R02 das oito placas redondas douradas de 21113, quatro saem de 21137 e quatro faltam`() {
        val cenario = cenario(casos.first { it.texto("target") == "21113-1" && "21137-1" in it.origens() })
        val detalhe = detalhar(cenario.estoque(), cenario.alvo(), ModoCor.EXATA)

        val linha = detalhe.linhas.single { it.chave == "6141" cor 297 }

        assertEquals(listOf(8L, 4L, 4L, 4L), listOf(linha.necessarias, linha.disponiveis, linha.usadas, linha.faltam))
        assertEquals(listOf("21137-1" to 4L), linha.alocacoes.map { it.origem.id to it.quantidade })
    }

    /** Repete a identificação do caso e calcula o restante, para que um campo desconhecido apareça como diferença. */
    private fun medir(caso: JsonObject, cenario: Cenario): JsonObject {
        val estoque = cenario.estoque()
        val exata = comparar(estoque, cenario.alvo(), ModoCor.EXATA)
        val qualquerCor = comparar(estoque, cenario.alvo(), ModoCor.QUALQUER_COR)
        return buildJsonObject {
            put("available", caso.getValue("available"))
            put("target", caso.getValue("target"))
            put("required", exata.necessarias)
            put("matchedExact", exata.atendidas)
            put("missingExact", exata.faltam)
            put("missingExactKeys", exata.tiposEmFalta)
            put("matchedAnyColor", qualquerCor.atendidas)
            put("missingAnyColor", qualquerCor.faltam)
            put("requiredFigures", exata.figurasNecessarias)
            put("matchedFigures", exata.figurasAtendidas)
        }
    }

    /** Uma cópia completa e disponível de cada origem do caso. */
    private fun cenario(caso: JsonObject): Cenario {
        val alvo = caixa(caso.texto("target"))
        return Cenario(alvo.pecas, alvo.figuras, copias = caso.origens().map(::caixa))
    }

    private fun Cenario.protegendo(id: String) = copy(copias = copias.map { it.copy(protegida = it.id == id) })

    private fun JsonObject.origens(): List<String> = lista("available").map { it.jsonPrimitive.content }

    private fun caixa(setNum: String): CopiaBruta {
        val conjunto = conjuntos.getValue(setNum)
        val diretas = conjunto.lista("parts").map { it.jsonObject }
            .filterNot { it.getValue("isSpare").jsonPrimitive.boolean }
        val figuras = conjunto.getValue("figures").takeUnless { it is JsonNull }?.jsonArray?.map { it.jsonObject }
        return CopiaBruta(
            id = setNum,
            pecas = diretas.map {
                LinhaPeca(it.texto("partNum") cor it.inteiro("colorId").toInt(), it.inteiro("quantity"))
            },
            figuras = figuras?.map { LinhaFigura(it.texto("figNum"), it.inteiro("quantity")) },
        )
    }
}
