package br.com.colecionador.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test

/** M01. Os valores esperados vêm do arquivo. Um campo novo, ou ausente, aparece como diferença na comparação. */
class CasosPublicadosTest {
    private val documento = lerJson(raizDoProjeto.resolve("docs/validacao/casos.json"))
    private val casos = documento.lista("cases").map { it.jsonObject }

    @Test
    fun `M01 o arquivo traz dez casos no formato que este teste conhece`() {
        assertEquals(1L, documento.inteiro("schema"))
        assertEquals("DIRECT_PARTS_FIGURES_SEPARATE_V1", documento.texto("policy"))
        assertEquals(10, casos.map { it.texto("id") }.distinct().size)
        val campos = setOf("id", "availableParts", "requiredParts", "availableFigures", "requiredFigures", "expected")
        for (caso in casos) assertEquals(caso.texto("id"), campos, caso.keys)
    }

    @Test
    fun `M01 todos os campos esperados batem com o estoque em uma unica caixa`() = conferir { emUmaCaixa(it) }

    @Test
    fun `M01 todos os campos esperados batem com cada linha em um lote avulso`() = conferir { emLotesAvulsos(it) }

    @Test
    fun `M01 cada unidade dos casos publicados e usada no maximo uma vez`() {
        for (caso in casos) {
            for (modo in ModoCor.entries) {
                emUmaCaixa(caso).conferirDetalhamento(modo)
                emLotesAvulsos(caso).conferirDetalhamento(modo)
            }
        }
    }

    private fun conferir(preparar: (JsonObject) -> Cenario) {
        val esperado = casos.associate { it.texto("id") to it.getValue("expected") }
        assertEquals(esperado, casos.associate { it.texto("id") to medir(preparar(it)) })
    }

    private fun medir(cenario: Cenario): JsonElement {
        val estoque = cenario.estoque()
        val candidato = Candidato("alvo", cenario.alvo())
        val exata = comparar(estoque, candidato.inventario, ModoCor.EXATA)
        val qualquerCor = comparar(estoque, candidato.inventario, ModoCor.QUALQUER_COR)
        val ranking = classificar(estoque, listOf(candidato), FiltrosRanking())

        if (exata.situacao == Situacao.SEM_INVENTARIO) {
            assertEquals(Situacao.SEM_INVENTARIO, qualquerCor.situacao)
            assertEquals(Classificacao(emptyList(), emptyList(), listOf(candidato)), ranking)
            return buildJsonObject { put("status", "NO_DIRECT_INVENTORY") }
        }
        assertEquals(Classificacao(listOf(ItemRanking(candidato, exata)), emptyList(), emptyList()), ranking)
        assertEquals("O modo só muda o que está em uso", qualquerCor, exata.copy(modo = ModoCor.QUALQUER_COR))
        return buildJsonObject {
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

    private fun emUmaCaixa(caso: JsonObject) = Cenario(
        pecasDoAlvo = caso.pecas("requiredParts"),
        figurasDoAlvo = caso.figuras("requiredFigures"),
        copias = listOf(CopiaBruta("caixa", caso.pecas("availableParts"), caso.figuras("availableFigures"))),
    )

    private fun emLotesAvulsos(caso: JsonObject) = Cenario(
        pecasDoAlvo = caso.pecas("requiredParts"),
        figurasDoAlvo = caso.figuras("requiredFigures"),
        lotes = caso.pecas("availableParts").mapIndexed { i, linha ->
            LoteAvulso("peças-$i", Item.Peca(linha.chave), linha.quantidade, conferido = true)
        } + caso.figuras("availableFigures").mapIndexed { i, linha ->
            LoteAvulso("figuras-$i", Item.Figura(linha.figNum), linha.quantidade, conferido = true)
        },
    )
}
