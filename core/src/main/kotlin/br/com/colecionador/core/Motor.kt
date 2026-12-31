package br.com.colecionador.core

import java.math.BigInteger

/**
 * Compara um alvo com o estoque. As duas políticas de cor são calculadas sempre; [modo] só escolhe a ativa.
 *
 * Custo proporcional às linhas do alvo, sem consultas por peça ao banco. Não monta a alocação por origem.
 */
fun comparar(estoque: Estoque, alvo: Inventario, modo: ModoCor): Comparacao {
    var exatas = 0L
    var substituiveis = 0L
    var tiposExatos = 0
    var tiposQualquerCor = 0
    var exatasPresumidas = false
    var substituicoesPresumidas = false

    for (demanda in alvo.demandasPorCodigo) {
        val casamento = casarCodigo(estoque, demanda)
        exatas = Math.addExact(exatas, casamento.totalExatas)
        substituiveis = Math.addExact(substituiveis, casamento.trocas)
        tiposExatos += casamento.tiposPendentes(trocas = 0L)
        tiposQualquerCor += casamento.tiposPendentes(casamento.trocas)
        exatasPresumidas = exatasPresumidas || casamento.exatasPresumidas
        if (!substituicoesPresumidas && casamento.trocas > 0L) {
            var usadas = 0L
            casamento.percorrerSobras { origem, _, quantidade ->
                if (usadas < casamento.trocas && !origem.conferida) substituicoesPresumidas = true
                usadas += quantidade
            }
        }
    }

    var figurasAtendidas = 0L
    var figurasPresumidas = false
    for ((figNum, necessarias) in alvo.figuras.orEmpty()) {
        val oferta = estoque.ofertaDeFigura(figNum) ?: continue
        val usadas = minOf(necessarias, oferta.total)
        figurasAtendidas = Math.addExact(figurasAtendidas, usadas)
        figurasPresumidas = figurasPresumidas || usadas > oferta.antesDaPrimeiraPresumida
    }

    return Comparacao(
        modo = modo,
        necessarias = alvo.totalPecas,
        exatas = exatas,
        substituiveis = substituiveis,
        tiposEmFaltaExatos = tiposExatos,
        tiposEmFaltaQualquerCor = tiposQualquerCor,
        figurasNecessarias = alvo.totalFiguras,
        figurasAtendidas = figurasAtendidas,
        exatasPresumidas = exatasPresumidas,
        substituicoesPresumidas = substituicoesPresumidas,
        figurasPresumidas = figurasPresumidas,
    )
}

/**
 * Alocação unidade a unidade para o alvo aberto na tela. Primeiro atende todas as cores exatas do código e só então
 * distribui as sobras, na ordem: cor pedida, cor ofertada, avulsas antes de cópias, identificador da origem.
 */
fun detalhar(estoque: Estoque, alvo: Inventario, modo: ModoCor): Detalhamento {
    val linhas = ArrayList<LinhaDetalhe>(alvo.pecas.size)
    for (demanda in alvo.demandasPorCodigo) {
        val casamento = casarCodigo(estoque, demanda)
        val alocacoes = List(demanda.chaves.size) { ArrayList<Alocacao>(1) }

        for (i in demanda.chaves.indices) {
            val chave = demanda.chaves[i]
            estoque.oferta(chave)?.consumir(pular = 0L, limite = casamento.exatas[i]) { origem, quantidade ->
                alocacoes[i] += Alocacao(origem, ofertada = chave, requerida = chave, quantidade = quantidade)
            }
        }

        val pendencias = LongArray(demanda.chaves.size) { demanda.quantidades[it] - casamento.exatas[it] }
        if (modo == ModoCor.QUALQUER_COR && casamento.trocas > 0L) {
            var i = 0
            casamento.percorrerSobras { origem, ofertada, quantidade ->
                var livre = quantidade
                while (livre > 0L && i < pendencias.size) {
                    if (pendencias[i] == 0L) {
                        i++
                        continue
                    }
                    val usadas = minOf(livre, pendencias[i])
                    alocacoes[i] += Alocacao(origem, ofertada, requerida = demanda.chaves[i], quantidade = usadas)
                    pendencias[i] -= usadas
                    livre -= usadas
                }
            }
        }

        for (i in demanda.chaves.indices) {
            linhas += LinhaDetalhe(
                chave = demanda.chaves[i],
                necessarias = demanda.quantidades[i],
                disponiveis = estoque.disponivel(demanda.chaves[i]),
                usadasExatas = casamento.exatas[i],
                usadasOutrasCores = demanda.quantidades[i] - casamento.exatas[i] - pendencias[i],
                alocacoes = alocacoes[i],
            )
        }
    }

    val figuras = alvo.figuras?.map { (figNum, necessarias) ->
        val oferta = estoque.ofertaDeFigura(figNum)
        val alocacoes = ArrayList<AlocacaoFigura>(1)
        oferta?.consumir(pular = 0L, limite = necessarias) { origem, quantidade ->
            alocacoes += AlocacaoFigura(origem, figNum, quantidade)
        }
        LinhaFiguraDetalhe(figNum, necessarias, oferta?.total ?: 0L, alocacoes)
    }
    return Detalhamento(comparar(estoque, alvo, modo), linhas, figuras)
}

/** Resultado antes e depois de um cenário temporário, sem alterar [estoqueBase] nem a coleção. */
fun simular(
    estoqueBase: Estoque,
    alteracoes: AlteracoesTemporarias,
    alvo: Inventario,
    modo: ModoCor,
): Simulacao {
    val simulado = estoqueBase.com(alteracoes)
    return Simulacao(comparar(estoqueBase, alvo, modo), comparar(simulado, alvo, modo), simulado)
}

/**
 * Ganho individual de liberar cada cópia protegida, do maior para o menor. Cada valor é recalculado sobre o estoque
 * atual; para saber o efeito de liberar várias, use [simular] com o grupo inteiro.
 */
fun ganhosPorLiberacao(estoque: Estoque, alvo: Inventario, modo: ModoCor): List<GanhoLiberacao> {
    val recorte = estoque.soParaO(alvo)
    val antes = comparar(recorte, alvo, modo)
    return recorte.retidas
        .filter { MotivoRetencao.PROTEGIDA in it.motivos }
        .map { retida ->
            val depois = comparar(recorte.com(AlteracoesTemporarias(setOf(retida.origem.id))), alvo, modo)
            GanhoLiberacao(
                origem = retida.origem,
                ganhoPecas = antes.faltam - depois.faltam,
                ganhoFiguras = depois.figurasAtendidas - antes.figurasAtendidas,
            )
        }
        .sortedWith(
            compareByDescending<GanhoLiberacao> { it.ganhoPecas }
                .thenByDescending { it.ganhoFiguras }
                .thenBy { it.origem },
        )
}

/** Ordena os candidatos contra a mesma fotografia do estoque. A ordem não depende da ordem de entrada. */
fun classificar(estoque: Estoque, candidatos: List<Candidato>, filtros: FiltrosRanking): Classificacao {
    val visiveis = candidatos.filter { candidato ->
        (!filtros.ocultarCadastrados || candidato.copiasCadastradas == 0) &&
            (!filtros.somenteFavoritos || candidato.favorito)
    }
    val (comInventario, semInventario) = visiveis.partition { it.inventario.totalPecas > 0L }
    val (verificados, naoVerificados) = comInventario
        .map { ItemRanking(it, comparar(estoque, it.inventario, filtros.modo)) }
        .sortedWith(comparadorDoRanking(filtros.ordem))
        .partition { it.comparacao.figurasVerificadas }
    return Classificacao(verificados, naoVerificados, semInventario.sortedBy { it.setNum })
}

private fun comparadorDoRanking(ordem: OrdemRanking): Comparator<ItemRanking> {
    val porFaltas = compareBy<ItemRanking> { it.comparacao.faltam }
    val porFiguras = compareBy<ItemRanking> { it.comparacao.figurasFaltantes ?: 0L }
    val porCobertura = Comparator<ItemRanking> { a, b -> compararCoberturas(b.comparacao, a.comparacao) }
    val porCodigo = compareBy<ItemRanking> { it.candidato.setNum }
    return when (ordem) {
        OrdemRanking.MENOS_FALTAS -> porFaltas.then(porFiguras).then(porCobertura).then(porCodigo)
        OrdemRanking.MAIOR_COBERTURA -> porCobertura.then(porFaltas).then(porFiguras).then(porCodigo)
    }
}

/** Compara `a.atendidas / a.necessarias` com `b.atendidas / b.necessarias` por multiplicação cruzada, sem arredondar. */
private fun compararCoberturas(a: Comparacao, b: Comparacao): Int {
    val esquerda = BigInteger.valueOf(a.atendidas).multiply(BigInteger.valueOf(b.necessarias))
    val direita = BigInteger.valueOf(b.atendidas).multiply(BigInteger.valueOf(a.necessarias))
    return esquerda.compareTo(direita)
}

/** Demanda de um mesmo código, com as cores em ordem crescente. */
internal class DemandaCodigo(val partNum: String, val chaves: List<ChavePeca>, val quantidades: LongArray)

/** Resultado da regra de cores para um único código. Fonte única para o resumo e para o detalhe. */
private class CasamentoCodigo(
    private val demanda: DemandaCodigo,
    private val oferta: OfertaCodigo?,
    /** Unidades exatas por cor pedida, na ordem de [demanda]. */
    val exatas: LongArray,
    val exatasPresumidas: Boolean,
) {
    val totalExatas: Long = exatas.fold(0L) { soma, quantidade -> Math.addExact(soma, quantidade) }

    /** O menor valor entre o que ainda falta do código e o que sobra dele em todas as cores. */
    val trocas: Long = run {
        val pedidas = demanda.quantidades.fold(0L) { soma, quantidade -> Math.addExact(soma, quantidade) }
        minOf(pedidas - totalExatas, (oferta?.total ?: 0L) - totalExatas)
    }

    /** Cores pedidas que continuam com falta depois de distribuir [trocas] unidades em ordem. */
    fun tiposPendentes(trocas: Long): Int {
        var restantes = trocas
        var tipos = 0
        for (i in exatas.indices) {
            val pendencia = demanda.quantidades[i] - exatas[i]
            if (pendencia == 0L) continue
            val usadas = minOf(pendencia, restantes)
            restantes -= usadas
            if (usadas < pendencia) tipos++
        }
        return tipos
    }

    /** Sobras do código em ordem de cor ofertada e origem, já sem as unidades usadas na cor exata. */
    inline fun percorrerSobras(receber: (Origem, ChavePeca, Long) -> Unit) {
        for ((chave, ofertaDaCor) in oferta?.porCor.orEmpty()) {
            val i = demanda.chaves.binarySearch(chave)
            val jaUsadas = if (i >= 0) exatas[i] else 0L
            ofertaDaCor.consumir(pular = jaUsadas, limite = ofertaDaCor.total - jaUsadas) { origem, quantidade ->
                receber(origem, chave, quantidade)
            }
        }
    }
}

private fun casarCodigo(estoque: Estoque, demanda: DemandaCodigo): CasamentoCodigo {
    var presumidas = false
    val exatas = LongArray(demanda.chaves.size) { i ->
        val oferta = estoque.oferta(demanda.chaves[i])
        val usadas = minOf(demanda.quantidades[i], oferta?.total ?: 0L)
        if (oferta != null && usadas > oferta.antesDaPrimeiraPresumida) presumidas = true
        usadas
    }
    return CasamentoCodigo(demanda, estoque.ofertaDoCodigo(demanda.partNum), exatas, presumidas)
}
