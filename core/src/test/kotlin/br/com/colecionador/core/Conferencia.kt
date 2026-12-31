package br.com.colecionador.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * Tenta todas as formas de entregar as unidades ofertadas às pedidas, uma unidade por vez, e guarda os melhores
 * resultados. Não usa o motor nem soma por chave, então só serve para estoques bem pequenos.
 */
internal class BuscaExaustiva(private val ofertadas: List<Item>, private val pedidas: List<Item>) {
    var maximoDeExatas = 0L
        private set

    /** Maior total entre as distribuições que não abrem mão de nenhuma das [maximoDeExatas]. */
    var maximoMantendoExatas = 0L
        private set

    /** Maior total quando qualquer cor vale o mesmo. */
    var maximoSemPreferencia = 0L
        private set

    private val entregue = BooleanArray(ofertadas.size)

    init {
        tentar(posicao = 0, exatas = 0L, total = 0L)
    }

    private fun tentar(posicao: Int, exatas: Long, total: Long) {
        if (posicao == pedidas.size) return registrar(exatas, total)
        val pedida = pedidas[posicao]
        tentar(posicao + 1, exatas, total)
        for (i in ofertadas.indices) {
            if (entregue[i] || !serve(ofertadas[i], pedida)) continue
            entregue[i] = true
            tentar(posicao + 1, if (ofertadas[i] == pedida) exatas + 1 else exatas, total + 1)
            entregue[i] = false
        }
    }

    private fun registrar(exatas: Long, total: Long) {
        if (exatas > maximoDeExatas) {
            maximoDeExatas = exatas
            maximoMantendoExatas = total
        } else if (exatas == maximoDeExatas) {
            maximoMantendoExatas = maxOf(maximoMantendoExatas, total)
        }
        maximoSemPreferencia = maxOf(maximoSemPreferencia, total)
    }

    private fun serve(ofertada: Item, pedida: Item): Boolean = when (ofertada) {
        is Item.Figura -> ofertada == pedida
        is Item.Peca -> pedida is Item.Peca && ofertada.chave.partNum == pedida.chave.partNum
    }
}

/** Um objeto físico que sai de uma origem para atender uma necessidade do alvo. */
internal data class Entrega(val origem: String, val ofertado: Item, val pedido: Item)

/**
 * Separa as peças como alguém faria com a regra escrita ao lado: atende os pedidos em ordem de código e cor, pega um
 * objeto por vez, avulsas antes de caixas, e só procura outra cor depois de atender todas as cores exatas.
 */
internal fun Cenario.separarUmaAUma(modo: ModoCor): List<Entrega> {
    val avulsas = lotes.map { it.id }.toSet()
    val prateleiras = unidadesLivres
        .sortedWith(compareBy({ it.origem !in avulsas }, { it.origem }))
        .groupByTo(HashMap()) { it.item.codigo }
    val pedidos = pecasDoAlvo.sortedWith(compareBy({ it.chave.partNum }, { it.chave.corId }))
        .flatMap { linha -> List(linha.quantidade.toInt()) { Item.Peca(linha.chave) } } +
        figurasDoAlvo.orEmpty().sortedBy { it.figNum }
            .flatMap { linha -> List(linha.quantidade.toInt()) { Item.Figura(linha.figNum) } }

    val entregas = ArrayList<Entrega>()
    fun entregar(pedido: Item, escolher: (List<Unidade>) -> Unidade?): Boolean {
        val prateleira = prateleiras[pedido.codigo] ?: return false
        val unidade = escolher(prateleira) ?: return false
        prateleira.remove(unidade)
        entregas += Entrega(unidade.origem, unidade.item, pedido)
        return true
    }

    val pendentes = pedidos.filterNot { pedido ->
        entregar(pedido) { livres -> livres.firstOrNull { it.item == pedido } }
    }
    if (modo == ModoCor.QUALQUER_COR) {
        // minByOrNull fica com a primeira entre cores iguais, então a ordem das origens é preservada.
        for (pedido in pendentes) entregar(pedido) { livres -> livres.minByOrNull { it.item.cor } }
    }
    // Junta as entregas de cada pedido. A ordenação é estável, então as exatas continuam antes das trocas.
    val posicao = pedidos.distinct().withIndex().associate { (i, pedido) -> pedido to i }
    return entregas.sortedBy { posicao.getValue(it.pedido) }
}

/** O prefixo impede que uma figura e uma peça com o mesmo código dividam a prateleira. */
private val Item.codigo: String
    get() = when (this) {
        is Item.Peca -> "peça ${chave.partNum}"
        is Item.Figura -> "figura $figNum"
    }

private val Item.cor: Int
    get() = when (this) {
        is Item.Peca -> chave.corId
        is Item.Figura -> 0
    }

/**
 * Confere o detalhamento deste cenário contra a entrada bruta e o devolve para verificações adicionais: totais iguais
 * aos do resumo, linhas que fecham, nenhuma unidade usada duas vezes, ordem documentada, coletas e estimativa.
 */
internal fun Cenario.conferirDetalhamento(modo: ModoCor): Detalhamento {
    val estoque = estoque()
    val alvo = alvo()
    val detalhe = detalhar(estoque, alvo, modo)

    assertEquals("O detalhe repete o resumo", comparar(estoque, alvo, modo), detalhe.resumo)
    conferirPecas(detalhe)
    conferirFiguras(detalhe)
    conferirSaldos(detalhe)
    assertEquals("Ordem de alocação", separarUmaAUma(modo), detalhe.entregas())
    conferirColetas(detalhe)
    conferirEstimativa(detalhe.resumo)
    return detalhe
}

private fun Cenario.conferirPecas(detalhe: Detalhamento) {
    val resumo = detalhe.resumo
    val linhas = detalhe.linhas
    val pedidas = pecasDoAlvo.groupBy({ it.chave }, { it.quantidade }).map { (chave, partes) -> chave to partes.sum() }
        .sortedWith(compareBy({ it.first.partNum }, { it.first.corId }))

    assertEquals("Uma linha por peça e cor", pedidas, linhas.map { it.chave to it.necessarias })
    assertEquals("Exatas", resumo.exatas, linhas.sumOf { it.usadasExatas })
    assertEquals("Substituídas", resumo.substituidas, linhas.sumOf { it.usadasOutrasCores })
    assertEquals("Faltam", resumo.faltam, linhas.sumOf { it.faltam })
    assertEquals("Tipos em falta", resumo.tiposEmFalta, linhas.count { it.faltam > 0L })
    for (linha in linhas) {
        val onde = "em ${linha.chave}"
        val (exatas, trocas) = linha.alocacoes.partition { it.ofertada == linha.chave }
        assertEquals("Disponíveis $onde", livres(Item.Peca(linha.chave)), linha.disponiveis)
        assertEquals("Exatas $onde", exatas.sumOf { it.quantidade }, linha.usadasExatas)
        assertEquals("Trocas $onde", trocas.sumOf { it.quantidade }, linha.usadasOutrasCores)
        assertEquals("Conta $onde", linha.necessarias, linha.usadas + linha.faltam)
        assertTrue("Falta negativa $onde", linha.faltam >= 0L)
        assertTrue("Alocação vazia $onde", linha.alocacoes.all { it.quantidade > 0L })
        assertTrue("Destino errado $onde", linha.alocacoes.all { it.requerida == linha.chave })
        assertTrue("Código trocado $onde", trocas.all { it.ofertada.partNum == linha.chave.partNum })
        val fontes = linha.alocacoes.map { it.origem to it.ofertada }
        assertEquals("Fonte repetida $onde", fontes.distinct(), fontes)
    }
}

private fun Cenario.conferirFiguras(detalhe: Detalhamento) {
    val resumo = detalhe.resumo
    val pedidas = figurasDoAlvo?.groupBy({ it.figNum }, { it.quantidade })
        ?.map { (figNum, partes) -> figNum to partes.sum() }
        ?.sortedBy { it.first }

    assertEquals("Uma linha por figura", pedidas, detalhe.figuras?.map { it.figNum to it.necessarias })
    assertEquals("Figuras necessárias", pedidas?.sumOf { it.second }, resumo.figurasNecessarias)
    assertEquals("Figuras em falta", detalhe.figuras?.sumOf { it.faltam }, resumo.figurasFaltantes)
    assertEquals("Figuras atendidas", detalhe.figuras.orEmpty().sumOf { it.usadas }, resumo.figurasAtendidas)
    for (linha in detalhe.figuras.orEmpty()) {
        assertEquals("Disponíveis de ${linha.figNum}", livres(Item.Figura(linha.figNum)), linha.disponiveis)
        assertTrue("Falta negativa de ${linha.figNum}", linha.faltam >= 0L)
        assertTrue("Alocação vazia de ${linha.figNum}", linha.alocacoes.all { it.quantidade > 0L })
    }
}

/** Nenhuma origem entrega mais unidades de um item do que as que estão nela. */
private fun Cenario.conferirSaldos(detalhe: Detalhamento) {
    val saldos = unidadesLivres.groupingBy { it }.eachCount()
    val usos = detalhe.entregas().groupingBy { Unidade(it.ofertado, it.origem) }.eachCount()
    for ((unidade, usadas) in usos) {
        assertTrue("$unidade fornece $usadas e tem ${saldos[unidade]}", usadas <= (saldos[unidade] ?: 0))
    }
}

/** Cada alocação aparece uma vez, na origem certa, e as origens seguem a ordem de uso. */
private fun Cenario.conferirColetas(detalhe: Detalhamento) {
    val pecas = detalhe.linhas.flatMap { it.alocacoes }
    val figuras = detalhe.figuras.orEmpty().flatMap { it.alocacoes }
    val origens = (pecas.map { it.origem } + figuras.map { it.origem }).distinct()
        .sortedWith(compareBy({ origem -> lotes.none { it.id == origem.id } }, { it.id }))
    val esperadas = origens.map { origem ->
        ColetaPorOrigem(origem, pecas.filter { it.origem == origem }, figuras.filter { it.origem == origem })
    }

    assertEquals("Coletas", esperadas, detalhe.coletas)
    assertEquals("Peças coletadas", detalhe.resumo.atendidas, detalhe.coletas.sumOf { it.totalPecas })
    assertEquals("Figuras coletadas", detalhe.resumo.figurasAtendidas, detalhe.coletas.sumOf { it.totalFiguras })
}

/** Só há estimativa quando algum objeto separado sai de uma origem que ninguém conferiu. */
private fun Cenario.conferirEstimativa(resumo: Comparacao) {
    val naoConferidas = copias.filterNot { it.conferida }.map { it.id } + lotes.filterNot { it.conferido }.map { it.id }
    val presumidas = separarUmaAUma(ModoCor.QUALQUER_COR).filter { it.origem in naoConferidas }
    val (exatas, trocas) = presumidas.filter { it.pedido is Item.Peca }.partition { it.ofertado == it.pedido }
    val figuras = presumidas.filter { it.pedido is Item.Figura }
    val emUso = if (resumo.modo == ModoCor.QUALQUER_COR) presumidas else exatas + figuras

    assertEquals("Exatas presumidas", exatas.isNotEmpty(), resumo.exatasPresumidas)
    assertEquals("Substituições presumidas", trocas.isNotEmpty(), resumo.substituicoesPresumidas)
    assertEquals("Figuras presumidas", figuras.isNotEmpty(), resumo.figurasPresumidas)
    assertEquals("Estimativa", emUso.isNotEmpty(), resumo.estimativa)
}

private fun Cenario.livres(item: Item): Long = unidadesLivres.count { it.item == item }.toLong()

/** As alocações do motor desfeitas em objetos, na ordem em que ele as devolveu. */
private fun Detalhamento.entregas(): List<Entrega> {
    val pecas = linhas.flatMap { it.alocacoes }.flatMap { alocacao ->
        val entrega = Entrega(alocacao.origem.id, Item.Peca(alocacao.ofertada), Item.Peca(alocacao.requerida))
        List(alocacao.quantidade.toInt()) { entrega }
    }
    val figuras = figuras.orEmpty().flatMap { it.alocacoes }.flatMap { alocacao ->
        val figura = Item.Figura(alocacao.figNum)
        List(alocacao.quantidade.toInt()) { Entrega(alocacao.origem.id, figura, figura) }
    }
    return pecas + figuras
}
