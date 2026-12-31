package br.com.colecionador.core

/** Limites aplicados a qualquer quantidade recebida pelo domínio. */
object Limites {
    /** Maior quantidade aceita em uma única linha de inventário, perda ou lote. */
    const val QUANTIDADE_MAXIMA: Long = 1_000_000L
}

/**
 * Chave exata de uma peça direta. Preserva letras, zeros iniciais, variantes e estampas:
 * `3068b`, `3068bpr0001`, `3001` e `003001` são peças diferentes. A cor `0` é válida.
 */
data class ChavePeca(val partNum: String, val corId: Int) : Comparable<ChavePeca> {
    init {
        require(partNum.isNotBlank()) { "O código da peça não pode ser vazio." }
    }

    override fun compareTo(other: ChavePeca): Int {
        val porCodigo = partNum.compareTo(other.partNum)
        return if (porCodigo != 0) porCodigo else corId.compareTo(other.corId)
    }
}

/** Item físico que pode estar em uma cópia ou em um lote avulso. Figuras são sempre inteiras. */
sealed interface Item {
    data class Peca(val chave: ChavePeca) : Item

    data class Figura(val figNum: String) : Item {
        init {
            require(figNum.isNotBlank()) { "O código da figura não pode ser vazio." }
        }
    }
}

/** Unidades de uma peça em uma linha de inventário. Linhas repetidas da mesma chave são somadas. */
data class LinhaPeca(val chave: ChavePeca, val quantidade: Long)

/** Unidades de uma figura inteira em uma linha de inventário. */
data class LinhaFigura(val figNum: String, val quantidade: Long)

/**
 * Conteúdo de um conjunto, já sem sobressalentes. Serve como demanda de um alvo e como base de uma cópia.
 *
 * @property pecas unidades por chave exata, em ordem estável de código e cor.
 * @property figuras unidades por figura inteira, ou `null` quando a fonte não informou as figuras.
 *   Uma lista vazia afirma que não há figuras. `null` significa "não verificadas".
 */
class Inventario private constructor(
    val pecas: Map<ChavePeca, Long>,
    val figuras: Map<String, Long>?,
) {
    val totalPecas: Long = somar(pecas.values)
    val totalFiguras: Long? = figuras?.let { somar(it.values) }

    /** As mesmas peças agrupadas por código. Calculado uma vez e reaproveitado em cada recomputação do ranking. */
    internal val demandasPorCodigo: List<DemandaCodigo> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        pecas.entries.groupBy { it.key.partNum }.map { (partNum, linhas) ->
            DemandaCodigo(partNum, linhas.map { it.key }, LongArray(linhas.size) { linhas[it].value })
        }
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is Inventario && pecas == other.pecas && figuras == other.figuras)

    override fun hashCode(): Int = 31 * pecas.hashCode() + (figuras?.hashCode() ?: 0)

    override fun toString(): String = "Inventario(pecas=$totalPecas, figuras=${totalFiguras ?: "não verificadas"})"

    companion object {
        /** Agrupa linhas repetidas e valida as quantidades. Passe `figuras = null` se elas forem desconhecidas. */
        fun de(pecas: Iterable<LinhaPeca>, figuras: Iterable<LinhaFigura>?): Inventario = Inventario(
            pecas = agruparOrdenado(pecas, { it.chave }, { it.quantidade }),
            figuras = figuras?.let { linhas -> agruparOrdenado(linhas, { it.figNum }, { it.quantidade }) },
        )
    }
}

/**
 * Exemplar físico com identidade própria.
 *
 * @property inventario conteúdo da revisão exata à qual a cópia está vinculada.
 * @property protegida montada na estante. Não fornece peças, mas continua no patrimônio.
 * @property conferida `false` quando a cópia foi cadastrada por suposição de estar completa.
 */
data class Copia(
    val id: String,
    val inventario: Inventario,
    val protegida: Boolean,
    val conferida: Boolean,
)

/**
 * Correção de quantidade em uma cópia. [perda] positiva retira unidades, negativa devolve (estorno ou reencontro).
 * A soma das correções de um item precisa ficar entre zero e a quantidade original da cópia.
 */
data class Ajuste(val copiaId: String, val item: Item, val perda: Long)

/** Unidades físicas que não pertencem a nenhuma cópia cadastrada. */
data class LoteAvulso(val id: String, val item: Item, val quantidade: Long, val conferido: Boolean)

/** Critérios que definem quais origens entram no estoque livre. Não alteram a coleção. */
data class FiltroEstoque(
    /** Considera só cópias e lotes conferidos. */
    val somenteConferidas: Boolean = false,
    /** Cópias protegidas liberadas apenas neste cenário. */
    val liberadas: Set<String> = emptySet(),
    /** Origens ignoradas, por exemplo a própria cópia do alvo em "consigo montar mais um?". */
    val excluidas: Set<String> = emptySet(),
)

/** Alterações de um cenário temporário. Identificadores que já não existem são ignorados. */
data class AlteracoesTemporarias(
    val liberar: Set<String> = emptySet(),
    val excluir: Set<String> = emptySet(),
)

/** A ordem de declaração é a ordem de uso: lotes avulsos são consumidos antes das cópias. */
enum class TipoOrigem { AVULSA, COPIA }

/** De onde vêm as unidades. A ordenação define a ordem estável de alocação. */
data class Origem(
    val tipo: TipoOrigem,
    val id: String,
    val conferida: Boolean,
    val protegida: Boolean = false,
) : Comparable<Origem> {
    override fun compareTo(other: Origem): Int {
        val porTipo = tipo.compareTo(other.tipo)
        return if (porTipo != 0) porTipo else id.compareTo(other.id)
    }
}

enum class MotivoRetencao { PROTEGIDA, NAO_CONFERIDA, EXCLUIDA }

/** Saldo de uma origem depois das perdas. Só contém quantidades positivas. */
class SaldoOrigem internal constructor(
    val origem: Origem,
    val pecas: Map<ChavePeca, Long>,
    val figuras: Map<String, Long>,
)

/** Origem que pertence ao patrimônio e não entra no estoque livre deste cenário. */
class OrigemRetida internal constructor(val saldo: SaldoOrigem, val motivos: Set<MotivoRetencao>) {
    val origem: Origem get() = saldo.origem
}

enum class ModoCor {
    /** Aceita somente a cor pedida. */
    EXATA,

    /** Depois de atender todas as cores exatas, aproveita sobras do mesmo código em outras cores. */
    QUALQUER_COR,
}

/** O que se pode afirmar sobre a montagem, sempre decidido com inteiros. */
enum class Situacao {
    /** O alvo não tem peças diretas. Nada pode ser afirmado. */
    SEM_INVENTARIO,
    FALTAM_PECAS,

    /** Peças em ordem, mas a fonte não informou as figuras. Não é uma montagem completa. */
    FIGURAS_NAO_VERIFICADAS,
    FALTAM_FIGURAS,
    COMPLETO_COM_OUTRAS_CORES,

    /** Tudo nas cores exatas, contando com alguma origem que ninguém conferiu. */
    PROVAVELMENTE_COMPLETO,
    COMPLETO_NAS_CORES_ORIGINAIS,
}

/**
 * Resultado resumido de um alvo contra uma fotografia do estoque. Os dois modos de cor são sempre calculados;
 * [modo] indica qual deles vale para [atendidas], [faltam], [tiposEmFalta], [estimativa] e [situacao].
 */
data class Comparacao(
    val modo: ModoCor,
    val necessarias: Long,
    val exatas: Long,
    /** Unidades de outras cores aproveitáveis além das exatas, já descontadas as sobras usadas. */
    val substituiveis: Long,
    /** Pares de código e cor com falta na cor exata. */
    val tiposEmFaltaExatos: Int,
    /** Pares de código e cor que continuam com falta mesmo aceitando outras cores. */
    val tiposEmFaltaQualquerCor: Int,
    /** `null` quando as figuras do alvo não foram verificadas. */
    val figurasNecessarias: Long?,
    val figurasAtendidas: Long,
    /** Alguma unidade exata contada vem de origem não conferida. */
    val exatasPresumidas: Boolean,
    /** Alguma substituição contada vem de origem não conferida. */
    val substituicoesPresumidas: Boolean,
    /** Alguma figura contada vem de origem não conferida. */
    val figurasPresumidas: Boolean,
) {
    val faltamExatas: Long get() = necessarias - exatas
    val atendidasQualquerCor: Long get() = exatas + substituiveis
    val faltamQualquerCor: Long get() = necessarias - atendidasQualquerCor

    /** Substituições em uso no modo ativo. */
    val substituidas: Long get() = if (modo == ModoCor.QUALQUER_COR) substituiveis else 0L
    val atendidas: Long get() = exatas + substituidas
    val faltam: Long get() = necessarias - atendidas
    val tiposEmFalta: Int get() = if (modo == ModoCor.QUALQUER_COR) tiposEmFaltaQualquerCor else tiposEmFaltaExatos

    val figurasVerificadas: Boolean get() = figurasNecessarias != null

    /** Figuras inteiras em falta, ou `null` quando não foram verificadas. */
    val figurasFaltantes: Long? get() = figurasNecessarias?.let { it - figurasAtendidas }

    /** A parcela contabilizada no modo ativo usa alguma origem não conferida. */
    val estimativa: Boolean
        get() = exatasPresumidas || figurasPresumidas || (modo == ModoCor.QUALQUER_COR && substituicoesPresumidas)

    val situacao: Situacao
        get() {
            val figurasEmFalta = figurasFaltantes
            return when {
                necessarias == 0L -> Situacao.SEM_INVENTARIO
                faltam > 0L -> Situacao.FALTAM_PECAS
                figurasEmFalta == null -> Situacao.FIGURAS_NAO_VERIFICADAS
                figurasEmFalta > 0L -> Situacao.FALTAM_FIGURAS
                substituidas > 0L -> Situacao.COMPLETO_COM_OUTRAS_CORES
                estimativa -> Situacao.PROVAVELMENTE_COMPLETO
                else -> Situacao.COMPLETO_NAS_CORES_ORIGINAIS
            }
        }
}

/** Unidades que saem de uma origem para atender uma necessidade do alvo. */
data class Alocacao(
    val origem: Origem,
    val ofertada: ChavePeca,
    val requerida: ChavePeca,
    val quantidade: Long,
) {
    val exata: Boolean get() = ofertada == requerida
}

data class AlocacaoFigura(val origem: Origem, val figNum: String, val quantidade: Long)

/** Uma peça pedida pelo alvo, com o que existe, o que será usado e o que falta. */
data class LinhaDetalhe(
    val chave: ChavePeca,
    val necessarias: Long,
    /** Unidades livres nesta cor exata, inclusive as que sobram. */
    val disponiveis: Long,
    val usadasExatas: Long,
    val usadasOutrasCores: Long,
    val alocacoes: List<Alocacao>,
) {
    val usadas: Long get() = usadasExatas + usadasOutrasCores
    val faltam: Long get() = necessarias - usadas
}

data class LinhaFiguraDetalhe(
    val figNum: String,
    val necessarias: Long,
    val disponiveis: Long,
    val alocacoes: List<AlocacaoFigura>,
) {
    val usadas: Long get() = alocacoes.fold(0L) { soma, a -> Math.addExact(soma, a.quantidade) }
    val faltam: Long get() = necessarias - usadas
}

/** Tudo o que se busca em uma mesma origem para montar o alvo. */
data class ColetaPorOrigem(
    val origem: Origem,
    val pecas: List<Alocacao>,
    val figuras: List<AlocacaoFigura>,
) {
    val totalPecas: Long get() = pecas.fold(0L) { soma, a -> Math.addExact(soma, a.quantidade) }
    val totalFiguras: Long get() = figuras.fold(0L) { soma, a -> Math.addExact(soma, a.quantidade) }
}

/**
 * Alocação unidade a unidade. Os totais coincidem com [resumo].
 *
 * @property figuras linhas por figura, ou `null` quando as figuras do alvo não foram verificadas.
 */
class Detalhamento internal constructor(
    val resumo: Comparacao,
    val linhas: List<LinhaDetalhe>,
    val figuras: List<LinhaFiguraDetalhe>?,
) {
    /** Onde procurar: agrupa as alocações por origem, na ordem estável de uso. */
    val coletas: List<ColetaPorOrigem> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val pecas = linhas.flatMap { it.alocacoes }.groupBy { it.origem }
        val porFigura = figuras.orEmpty().flatMap { it.alocacoes }.groupBy { it.origem }
        (pecas.keys + porFigura.keys).sorted().map { origem ->
            ColetaPorOrigem(origem, pecas[origem].orEmpty(), porFigura[origem].orEmpty())
        }
    }
}

/** Antes e depois de um cenário temporário. Nada é gravado. */
class Simulacao internal constructor(
    val antes: Comparacao,
    val depois: Comparacao,
    val estoqueSimulado: Estoque,
) {
    /** Peças que deixam de faltar. Negativo se o cenário também retirou origens. */
    val ganhoPecas: Long get() = antes.faltam - depois.faltam
    val ganhoFiguras: Long get() = depois.figurasAtendidas - antes.figurasAtendidas
}

/** Efeito de liberar somente esta cópia. Os ganhos de várias cópias não podem ser somados. */
data class GanhoLiberacao(val origem: Origem, val ganhoPecas: Long, val ganhoFiguras: Long)

/** Conjunto que pode ser escolhido como próxima montagem. */
data class Candidato(
    val setNum: String,
    val inventario: Inventario,
    /** Cópias do mesmo conjunto no patrimônio, protegidas ou não. */
    val copiasCadastradas: Int = 0,
    val favorito: Boolean = false,
)

enum class OrdemRanking { MENOS_FALTAS, MAIOR_COBERTURA }

data class FiltrosRanking(
    val modo: ModoCor = ModoCor.EXATA,
    val ordem: OrdemRanking = OrdemRanking.MENOS_FALTAS,
    val ocultarCadastrados: Boolean = false,
    val somenteFavoritos: Boolean = false,
)

data class ItemRanking(val candidato: Candidato, val comparacao: Comparacao)

/** Ranking determinístico. Cada alvo é comparado isoladamente com o mesmo estoque. */
data class Classificacao(
    val itens: List<ItemRanking>,
    /** Têm peças, mas as figuras não foram verificadas. Nunca aparecem como completos. */
    val figurasNaoVerificadas: List<ItemRanking>,
    /** Sem peças diretas no catálogo. Ficam fora do ranking. */
    val semInventario: List<Candidato>,
)
