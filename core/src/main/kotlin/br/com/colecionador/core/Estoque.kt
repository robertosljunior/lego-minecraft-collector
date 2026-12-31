package br.com.colecionador.core

import java.util.Collections
import java.util.TreeMap

/** Dados que violariam uma regra do inventário: saldo negativo, quantidade fora do limite ou origem repetida. */
class InventarioInvalidoException(message: String) : IllegalArgumentException(message)

/**
 * Fotografia imutável do estoque. Guarda as origens liberadas, que fornecem peças, e as retidas, que continuam
 * no patrimônio e podem ser liberadas em um cenário temporário por [com].
 */
class Estoque internal constructor(
    private val saldos: List<SaldoOrigem>,
    val filtro: FiltroEstoque,
) {
    /** Origens que fornecem peças, na ordem estável de uso: avulsas, depois cópias, por identificador. */
    val liberadas: List<SaldoOrigem>

    /** Origens do patrimônio fora do estoque livre, com o motivo. */
    val retidas: List<OrigemRetida>

    private val ofertas: Map<ChavePeca, Oferta>
    private val ofertasDeFiguras: Map<String, Oferta>
    private val ofertasPorCodigo: Map<String, OfertaCodigo>

    init {
        val livres = ArrayList<SaldoOrigem>()
        val presas = ArrayList<OrigemRetida>()
        for (saldo in saldos) {
            val motivos = motivosDeRetencao(saldo.origem, filtro)
            if (motivos.isEmpty()) livres += saldo else presas += OrigemRetida(saldo, motivos)
        }
        liberadas = Collections.unmodifiableList(livres)
        retidas = Collections.unmodifiableList(presas)
        ofertas = reunirOfertas(livres) { it.pecas }
        ofertasDeFiguras = reunirOfertas(livres) { it.figuras }
        ofertasPorCodigo = ofertas.entries
            .groupBy({ it.key.partNum }, { it.key to it.value })
            .mapValues { (_, porCor) -> OfertaCodigo(porCor.sortedBy { it.first.corId }) }
    }

    val totalPecas: Long = somar(ofertas.values.map { it.total })
    val totalFiguras: Long = somar(ofertasDeFiguras.values.map { it.total })

    /** Unidades livres nesta cor exata. */
    fun disponivel(chave: ChavePeca): Long = ofertas[chave]?.total ?: 0L

    fun figurasDisponiveis(figNum: String): Long = ofertasDeFiguras[figNum]?.total ?: 0L

    /**
     * Novo cenário a partir desta fotografia. Liberar uma cópia só remove a proteção; os demais filtros continuam
     * valendo. A coleção e este objeto não mudam.
     */
    fun com(alteracoes: AlteracoesTemporarias): Estoque = Estoque(
        saldos,
        filtro.copy(
            liberadas = filtro.liberadas + alteracoes.liberar,
            excluidas = filtro.excluidas + alteracoes.excluir,
        ),
    )

    /**
     * As mesmas origens, só com o que pode servir a [alvo]. O resultado para ele é igual, e cada cenário novo deixa de
     * reorganizar a coleção inteira.
     */
    internal fun soParaO(alvo: Inventario): Estoque {
        val codigos = alvo.pecas.keys.mapTo(HashSet()) { it.partNum }
        val recorte = saldos.map { saldo ->
            SaldoOrigem(
                saldo.origem,
                saldo.pecas.filterKeys { it.partNum in codigos },
                saldo.figuras.filterKeys { alvo.figuras?.containsKey(it) == true },
            )
        }
        return Estoque(recorte, filtro)
    }

    internal fun oferta(chave: ChavePeca): Oferta? = ofertas[chave]

    internal fun ofertaDeFigura(figNum: String): Oferta? = ofertasDeFiguras[figNum]

    internal fun ofertaDoCodigo(partNum: String): OfertaCodigo? = ofertasPorCodigo[partNum]
}

/**
 * Reúne o saldo de cada origem e aplica o filtro.
 *
 * `saldo na cópia = base − perdas` e `liberado = saldo se disponível e permitido pelo filtro, ou zero`.
 * Rejeita correções fora do limite, perdas maiores que a base, estornos maiores que as perdas e identificadores
 * repetidos.
 */
fun montarEstoque(
    copias: List<Copia>,
    ajustes: List<Ajuste>,
    avulsas: List<LoteAvulso>,
    filtro: FiltroEstoque = FiltroEstoque(),
): Estoque {
    val vistos = HashSet<String>()
    for (id in copias.map { it.id } + avulsas.map { it.id }) {
        if (!vistos.add(id)) throw InventarioInvalidoException("Origem repetida: $id.")
    }

    val ajustesPorCopia = ajustes.groupBy { it.copiaId }
    val idsDeCopias = copias.mapTo(HashSet()) { it.id }
    ajustesPorCopia.keys.firstOrNull { it !in idsDeCopias }?.let {
        throw InventarioInvalidoException("Correção de uma cópia que não está na coleção: $it.")
    }

    val saldos = ArrayList<SaldoOrigem>(copias.size + avulsas.size)
    for (lote in avulsas) saldos += saldoDoLote(lote)
    for (copia in copias) saldos += saldoDaCopia(copia, ajustesPorCopia[copia.id].orEmpty())
    saldos.sortBy { it.origem }
    // Quem chamou pode reaproveitar os conjuntos do filtro. A fotografia guarda os próprios.
    return Estoque(saldos, filtro.copy(liberadas = filtro.liberadas.toSet(), excluidas = filtro.excluidas.toSet()))
}

/** Onde estão as unidades de uma peça ou figura em todo o patrimônio, inclusive em cópias protegidas. */
data class UnidadesNaOrigem(val origem: Origem, val quantidade: Long, val motivos: Set<MotivoRetencao>) {
    val livre: Boolean get() = motivos.isEmpty()
}

data class PatrimonioPeca(val chave: ChavePeca, val unidades: List<UnidadesNaOrigem>) {
    val total: Long get() = somar(unidades.map { it.quantidade })
    val livres: Long get() = somar(unidades.filter { it.livre }.map { it.quantidade })
}

data class PatrimonioFigura(val figNum: String, val unidades: List<UnidadesNaOrigem>) {
    val total: Long get() = somar(unidades.map { it.quantidade })
    val livres: Long get() = somar(unidades.filter { it.livre }.map { it.quantidade })
}

/** Responde "onde está aquela peça?" para todo o patrimônio, em ordem estável de código e cor. */
fun localizarPecas(estoque: Estoque): List<PatrimonioPeca> =
    localizar(estoque) { it.pecas }.map { (chave, unidades) -> PatrimonioPeca(chave, unidades) }

fun localizarFiguras(estoque: Estoque): List<PatrimonioFigura> =
    localizar(estoque) { it.figuras }.map { (figNum, unidades) -> PatrimonioFigura(figNum, unidades) }

private fun <K : Comparable<K>> localizar(
    estoque: Estoque,
    conteudo: (SaldoOrigem) -> Map<K, Long>,
): Map<K, List<UnidadesNaOrigem>> {
    val porChave = TreeMap<K, MutableList<UnidadesNaOrigem>>()
    fun incluir(saldo: SaldoOrigem, motivos: Set<MotivoRetencao>) {
        for ((chave, quantidade) in conteudo(saldo)) {
            porChave.getOrPut(chave) { ArrayList() } += UnidadesNaOrigem(saldo.origem, quantidade, motivos)
        }
    }
    estoque.liberadas.forEach { incluir(it, emptySet()) }
    estoque.retidas.forEach { incluir(it.saldo, it.motivos) }
    return porChave
}

/**
 * Unidades de uma mesma chave, separadas por origem na ordem de alocação. Toda a contagem por origem passa por
 * [consumir], de modo que o resumo e o detalhe usam exatamente as mesmas unidades.
 */
internal class Oferta(private val origens: List<Origem>, private val quantidades: LongArray) {
    val total: Long = quantidades.fold(0L) { soma, quantidade -> Math.addExact(soma, quantidade) }

    /** Unidades que podem ser usadas, em ordem, antes de recorrer a uma origem não conferida. */
    val antesDaPrimeiraPresumida: Long = run {
        val primeira = origens.indexOfFirst { !it.conferida }
        if (primeira < 0) total else (0 until primeira).fold(0L) { soma, i -> soma + quantidades[i] }
    }

    /** Entrega até [limite] unidades em ordem, sem tocar nas [pular] primeiras, que já foram usadas. */
    inline fun consumir(pular: Long, limite: Long, receber: (Origem, Long) -> Unit) {
        var aPular = pular
        var restante = limite
        for (i in origens.indices) {
            if (restante <= 0L) return
            var livre = quantidades[i]
            if (aPular >= livre) {
                aPular -= livre
                continue
            }
            livre -= aPular
            aPular = 0L
            val usadas = minOf(livre, restante)
            receber(origens[i], usadas)
            restante -= usadas
        }
    }
}

/** Todas as cores livres de um código, em ordem crescente de cor. */
internal class OfertaCodigo(val porCor: List<Pair<ChavePeca, Oferta>>) {
    val total: Long = porCor.fold(0L) { soma, (_, oferta) -> Math.addExact(soma, oferta.total) }
}

private fun <K> reunirOfertas(saldos: List<SaldoOrigem>, conteudo: (SaldoOrigem) -> Map<K, Long>): Map<K, Oferta> {
    val origens = HashMap<K, MutableList<Origem>>()
    val quantidades = HashMap<K, MutableList<Long>>()
    for (saldo in saldos) {
        for ((chave, quantidade) in conteudo(saldo)) {
            origens.getOrPut(chave) { ArrayList(2) } += saldo.origem
            quantidades.getOrPut(chave) { ArrayList(2) } += quantidade
        }
    }
    return origens.mapValues { (chave, lista) -> Oferta(lista, quantidades.getValue(chave).toLongArray()) }
}

private fun motivosDeRetencao(origem: Origem, filtro: FiltroEstoque): Set<MotivoRetencao> {
    val motivos = LinkedHashSet<MotivoRetencao>(3)
    if (origem.protegida && origem.id !in filtro.liberadas) motivos += MotivoRetencao.PROTEGIDA
    if (filtro.somenteConferidas && !origem.conferida) motivos += MotivoRetencao.NAO_CONFERIDA
    if (origem.id in filtro.excluidas) motivos += MotivoRetencao.EXCLUIDA
    return motivos
}

private fun saldoDoLote(lote: LoteAvulso): SaldoOrigem {
    exigirQuantidade(lote.quantidade) { "no lote avulso ${lote.id}" }
    val origem = Origem(TipoOrigem.AVULSA, lote.id, lote.conferido)
    return when (val item = lote.item) {
        is Item.Peca -> SaldoOrigem(origem, mapOf(item.chave to lote.quantidade), emptyMap())
        is Item.Figura -> SaldoOrigem(origem, emptyMap(), mapOf(item.figNum to lote.quantidade))
    }
}

private fun saldoDaCopia(copia: Copia, ajustes: List<Ajuste>): SaldoOrigem {
    val perdas = HashMap<Item, Long>()
    for (ajuste in ajustes) {
        if (ajuste.perda !in -Limites.QUANTIDADE_MAXIMA..Limites.QUANTIDADE_MAXIMA) {
            throw InventarioInvalidoException(
                "Perda de ${ajuste.perda} em ${descrever(ajuste.item)}, fora do limite, na cópia ${copia.id}.",
            )
        }
        perdas.merge(ajuste.item, ajuste.perda, Math::addExact)
    }

    fun <K> descontar(base: Map<K, Long>, item: (K) -> Item): Map<K, Long> {
        val saldo = LinkedHashMap<K, Long>(base.size * 2)
        for ((chave, quantidade) in base) {
            val perda = perdas.remove(item(chave)) ?: 0L
            if (perda < 0L || perda > quantidade) {
                throw InventarioInvalidoException(
                    "Perda de $perda em ${descrever(item(chave))}, que tem $quantidade na cópia ${copia.id}.",
                )
            }
            if (perda < quantidade) saldo[chave] = quantidade - perda
        }
        return Collections.unmodifiableMap(saldo)
    }

    val pecas = descontar(copia.inventario.pecas) { Item.Peca(it) }
    val figuras = descontar(copia.inventario.figuras.orEmpty()) { Item.Figura(it) }
    perdas.entries.firstOrNull { it.value != 0L }?.let { (item, perda) ->
        throw InventarioInvalidoException("Perda de $perda em ${descrever(item)}, que não existe na cópia ${copia.id}.")
    }
    return SaldoOrigem(Origem(TipoOrigem.COPIA, copia.id, copia.conferida, copia.protegida), pecas, figuras)
}

private fun descrever(item: Item): String = when (item) {
    is Item.Peca -> "peça ${item.chave.partNum}, cor ${item.chave.corId}"
    is Item.Figura -> "figura ${item.figNum}"
}

internal inline fun exigirQuantidade(quantidade: Long, onde: () -> String) {
    if (quantidade < 1L || quantidade > Limites.QUANTIDADE_MAXIMA) {
        throw InventarioInvalidoException("Quantidade fora do limite ${onde()}: $quantidade.")
    }
}

internal fun somar(valores: Iterable<Long>): Long = valores.fold(0L) { soma, valor -> Math.addExact(soma, valor) }

/** Soma linhas repetidas da mesma chave e devolve um mapa somente leitura em ordem crescente de chave. */
internal inline fun <T, K : Comparable<K>> agruparOrdenado(
    linhas: Iterable<T>,
    chave: (T) -> K,
    quantidade: (T) -> Long,
): Map<K, Long> {
    val soma = TreeMap<K, Long>()
    for (linha in linhas) {
        val chaveDaLinha = chave(linha)
        val quantidadeDaLinha = quantidade(linha)
        exigirQuantidade(quantidadeDaLinha) { "em $chaveDaLinha" }
        soma.merge(chaveDaLinha, quantidadeDaLinha, Math::addExact)
    }
    return Collections.unmodifiableMap(LinkedHashMap(soma))
}
