package br.com.colecionador.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import kotlin.random.Random

// Cores dos exemplos, com os mesmos códigos dos casos publicados.
internal const val PRETO = 0
internal const val AZUL = 1
internal const val VERMELHO = 4
internal const val AMARELO = 14

internal infix fun String.cor(corId: Int): ChavePeca = ChavePeca(this, corId)

internal fun inventario(vararg pecas: Pair<ChavePeca, Int>, figuras: Map<String, Int>? = emptyMap()): Inventario =
    Inventario.de(
        pecas = pecas.map { (chave, quantidade) -> LinhaPeca(chave, quantidade.toLong()) },
        figuras = figuras?.map { (figNum, quantidade) -> LinhaFigura(figNum, quantidade.toLong()) },
    )

internal fun copia(
    id: String,
    inventario: Inventario,
    protegida: Boolean = false,
    conferida: Boolean = true,
): Copia = Copia(id, inventario, protegida, conferida)

internal fun avulsa(id: String, chave: ChavePeca, quantidade: Int, conferida: Boolean = true): LoteAvulso =
    LoteAvulso(id, Item.Peca(chave), quantidade.toLong(), conferida)

internal fun figuraAvulsa(id: String, figNum: String, quantidade: Int, conferida: Boolean = true): LoteAvulso =
    LoteAvulso(id, Item.Figura(figNum), quantidade.toLong(), conferida)

internal fun perda(copiaId: String, chave: ChavePeca, unidades: Long): Ajuste =
    Ajuste(copiaId, Item.Peca(chave), unidades)

internal fun perdaDeFigura(copiaId: String, figNum: String, unidades: Long): Ajuste =
    Ajuste(copiaId, Item.Figura(figNum), unidades)

internal fun estoque(
    copias: List<Copia> = emptyList(),
    avulsas: List<LoteAvulso> = emptyList(),
    ajustes: List<Ajuste> = emptyList(),
    filtro: FiltroEstoque = FiltroEstoque(),
): Estoque = montarEstoque(copias, ajustes, avulsas, filtro)

internal fun liberando(vararg ids: String) = AlteracoesTemporarias(liberar = ids.toSet())

internal fun excluindo(vararg ids: String) = AlteracoesTemporarias(excluir = ids.toSet())

/** Pasta do projeto, informada pelo Gradle. */
internal val raizDoProjeto = File(
    checkNotNull(System.getProperty("projeto.raiz")) { "Falta a propriedade projeto.raiz. Execute pelo Gradle." },
)

internal fun lerJson(arquivo: File): JsonObject = Json.parseToJsonElement(arquivo.readText()).jsonObject

internal fun JsonObject.texto(campo: String): String = getValue(campo).jsonPrimitive.content

internal fun JsonObject.inteiro(campo: String): Long = getValue(campo).jsonPrimitive.long

internal fun JsonObject.lista(campo: String): List<JsonElement> = getValue(campo).jsonArray

/** Linhas `[partNum, colorId, quantity]` dos casos publicados. */
internal fun JsonObject.pecas(campo: String): List<LinhaPeca> = lista(campo).map {
    val (partNum, corId, quantidade) = it.jsonArray
    LinhaPeca(partNum.jsonPrimitive.content cor corId.jsonPrimitive.long.toInt(), quantidade.jsonPrimitive.long)
}

/** Linhas `[figNum, quantity]` dos casos publicados. */
internal fun JsonObject.figuras(campo: String): List<LinhaFigura> = lista(campo).map {
    val (figNum, quantidade) = it.jsonArray
    LinhaFigura(figNum.jsonPrimitive.content, quantidade.jsonPrimitive.long)
}

/** Cópia ainda em linhas soltas, como chegam do catálogo. */
internal data class CopiaBruta(
    val id: String,
    val pecas: List<LinhaPeca>,
    val figuras: List<LinhaFigura>?,
    val protegida: Boolean = false,
    val conferida: Boolean = true,
)

/** Uma peça ou figura física, identificada por onde está guardada. */
internal data class Unidade(val item: Item, val origem: String)

/**
 * Entrada bruta de uma comparação. O motor recebe [estoque] e [alvo]. As conferências partem das linhas originais e
 * de [unidadesLivres], que não passam por nenhuma conta do motor.
 */
internal data class Cenario(
    val pecasDoAlvo: List<LinhaPeca>,
    val figurasDoAlvo: List<LinhaFigura>?,
    val copias: List<CopiaBruta> = emptyList(),
    val lotes: List<LoteAvulso> = emptyList(),
    val ajustes: List<Ajuste> = emptyList(),
    val filtro: FiltroEstoque = FiltroEstoque(),
) {
    /** O estoque livre contado objeto por objeto: abre cada caixa permitida e tira dela o que se perdeu. */
    val unidadesLivres: List<Unidade> by lazy {
        val dosLotes = lotes.filter { fornece(it.id, protegida = false, it.conferido) }
            .flatMap { unidades(it.item, it.quantidade, it.id) }
        dosLotes + copias.filter { fornece(it.id, it.protegida, it.conferida) }.flatMap(::abrir)
    }

    fun estoque(): Estoque = montarEstoque(
        copias = copias.map { Copia(it.id, Inventario.de(it.pecas, it.figuras), it.protegida, it.conferida) },
        ajustes = ajustes,
        avulsas = lotes,
        filtro = filtro,
    )

    fun alvo(): Inventario = Inventario.de(pecasDoAlvo, figurasDoAlvo)

    /** Mesmo conteúdo em outra ordem de chegada, inclusive dentro de cada caixa. */
    fun embaralhado(sorteio: Random): Cenario = copy(
        pecasDoAlvo = pecasDoAlvo.shuffled(sorteio),
        figurasDoAlvo = figurasDoAlvo?.shuffled(sorteio),
        copias = copias
            .map { it.copy(pecas = it.pecas.shuffled(sorteio), figuras = it.figuras?.shuffled(sorteio)) }
            .shuffled(sorteio),
        lotes = lotes.shuffled(sorteio),
        ajustes = ajustes.shuffled(sorteio),
    )

    private fun fornece(id: String, protegida: Boolean, conferida: Boolean): Boolean {
        if (id in filtro.excluidas) return false
        if (filtro.somenteConferidas && !conferida) return false
        return !protegida || id in filtro.liberadas
    }

    private fun abrir(copia: CopiaBruta): List<Unidade> {
        val naCaixa = ArrayList<Unidade>()
        for (linha in copia.pecas) naCaixa += unidades(Item.Peca(linha.chave), linha.quantidade, copia.id)
        for (linha in copia.figuras.orEmpty()) {
            naCaixa += unidades(Item.Figura(linha.figNum), linha.quantidade, copia.id)
        }
        // Uma unidade só volta depois de ter saído, qualquer que seja a ordem do livro.
        for (ajuste in ajustes.filter { it.copiaId == copia.id }.sortedByDescending { it.perda }) {
            val unidade = Unidade(ajuste.item, copia.id)
            repeat(ajuste.perda.toInt()) { check(naCaixa.remove(unidade)) { "O cenário perde o que não existe." } }
            repeat(-ajuste.perda.toInt()) { naCaixa += unidade }
        }
        return naCaixa
    }

    private fun unidades(item: Item, quantidade: Long, origem: String): List<Unidade> =
        List(quantidade.toInt()) { Unidade(item, origem) }
}

/**
 * Coleções e alvos sorteados com semente fixa. Mistura caixas e lotes, perdas e estornos, proteção, conferência,
 * liberações, exclusões, linhas repetidas e figuras desconhecidas.
 */
internal class GeradorDeCenarios(
    semente: Int,
    private val codigos: List<String>,
    private val maximoDeOrigens: Int,
    private val maximoDeLinhas: Int,
    private val maiorQuantidade: Int,
) {
    private val sorteio = Random(semente)

    fun proximo(): Cenario {
        // Identificadores fora da ordem de cadastro, para que ela não coincida por acaso com a ordem de alocação.
        val ids = ('a'..'z').map { it.toString() }.shuffled(sorteio).iterator()
        val copias = List(sorteio.nextInt(maximoDeOrigens + 1)) {
            CopiaBruta(
                id = ids.next(),
                pecas = linhasDePecas(),
                figuras = linhasDeFiguras().takeIf { chance(85) },
                protegida = chance(35),
                conferida = chance(60),
            )
        }
        val lotes = List(sorteio.nextInt(maximoDeOrigens + 1)) {
            val item = if (chance(80)) Item.Peca(chave()) else Item.Figura(FIGURAS.random(sorteio))
            LoteAvulso(ids.next(), item, quantidade(), conferido = chance(60))
        }
        return Cenario(
            pecasDoAlvo = linhasDePecas(),
            figurasDoAlvo = linhasDeFiguras().takeIf { chance(85) },
            copias = copias,
            lotes = lotes,
            ajustes = copias.flatMap(::correcoes),
            filtro = FiltroEstoque(
                somenteConferidas = chance(25),
                liberadas = copias.map { it.id }.filterTo(HashSet()) { chance(40) },
                excluidas = (copias.map { it.id } + lotes.map { it.id }).filterTo(HashSet()) { chance(10) },
            ),
        )
    }

    /** Perdas em parte dos itens. Algumas vêm em excesso e são estornadas, sem passar do que havia na caixa. */
    private fun correcoes(copia: CopiaBruta): List<Ajuste> {
        val linhas = copia.pecas.map { Item.Peca(it.chave) to it.quantidade } +
            copia.figuras.orEmpty().map { Item.Figura(it.figNum) to it.quantidade }
        val itens = linhas.groupBy({ it.first }, { it.second }).mapValues { (_, quantidades) -> quantidades.sum() }
        return itens.filter { chance(35) }.flatMap { (item, quantidade) ->
            val perdida = sorteio.nextLong(quantidade + 1)
            val devolvida = sorteio.nextLong(quantidade - perdida + 1)
            listOf(perdida + devolvida, -devolvida).filter { it != 0L }.map { Ajuste(copia.id, item, it) }
        }
    }

    private fun linhasDePecas() = List(sorteio.nextInt(maximoDeLinhas + 1)) { LinhaPeca(chave(), quantidade()) }

    private fun linhasDeFiguras() = List(sorteio.nextInt(3)) { LinhaFigura(FIGURAS.random(sorteio), quantidade()) }

    private fun chave() = codigos.random(sorteio) cor CORES.random(sorteio)

    private fun quantidade() = sorteio.nextLong(1, maiorQuantidade + 1L)

    private fun chance(porCento: Int) = sorteio.nextInt(100) < porCento

    private companion object {
        val CORES = listOf(PRETO, AZUL, VERMELHO, AMARELO)
        val FIGURAS = listOf("fig-1", "fig-2")
    }
}
