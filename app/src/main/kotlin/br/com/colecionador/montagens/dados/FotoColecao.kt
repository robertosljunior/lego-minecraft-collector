package br.com.colecionador.montagens.dados

import br.com.colecionador.core.Ajuste
import br.com.colecionador.core.Candidato
import br.com.colecionador.core.Copia
import br.com.colecionador.core.Estoque
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.Inventario
import br.com.colecionador.core.Item
import br.com.colecionador.core.LoteAvulso
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.OrdemRanking
import br.com.colecionador.core.montarEstoque

/** Nome da fonte e, quando existe, a versão em português. */
data class Nome(val original: String, val pt: String?) {
    val exibido: String get() = pt ?: original
}

/** Revisão de um conjunto: identidade, metadados e totais de conferência. */
data class ConjuntoInfo(
    val revisaoId: Long,
    val setNum: String,
    val nome: Nome,
    val ano: Int,
    /** Total impresso na caixa. Não é usado em nenhuma conta. */
    val totalDeclarado: Int,
    val inventarioVersao: Int,
    val totalPecas: Long,
    val totalSobressalentes: Long,
    /** `null` quando as figuras não foram verificadas. */
    val totalFiguras: Long?,
    /** `false` para revisões mantidas só porque alguma cópia ainda as usa. */
    val noCatalogoAtivo: Boolean,
) {
    /** Número impresso na caixa, sem a edição. `21137-1` vira `21137`. */
    val numero: String get() = setNum.substringBeforeLast('-', setNum)
}

data class CategoriaInfo(val id: Int, val nome: Nome)

data class CorInfo(val id: Int, val nome: Nome, val rgb: String, val transparente: Boolean)

data class PecaInfo(val partNum: String, val nome: Nome, val categoriaId: Int)

data class FiguraInfo(val figNum: String, val nome: Nome)

/** Nomes de tudo o que o catálogo e a coleção citam. */
data class Dicionario(
    val categorias: Map<Int, CategoriaInfo>,
    val cores: Map<Int, CorInfo>,
    val pecas: Map<String, PecaInfo>,
    val figuras: Map<String, FiguraInfo>,
) {
    companion object {
        val VAZIO = Dicionario(emptyMap(), emptyMap(), emptyMap(), emptyMap())
    }
}

data class CatalogoAtivo(
    val catalogId: String,
    val fonte: String,
    val dataDaFonte: String,
    val politica: String,
    val importadoEm: Long,
    /** Conjuntos do catálogo ativo, por código. */
    val conjuntos: List<ConjuntoInfo>,
)

data class CopiaInfo(
    val id: String,
    val conjunto: ConjuntoInfo,
    val localizacao: String,
    val protegida: Boolean,
    val conferida: Boolean,
    val criadaEm: Long,
    /** Posição entre as cópias do mesmo conjunto, a partir de 1, em ordem de cadastro. */
    val numero: Int,
    val totalDoConjunto: Int,
)

/** Uma linha do livro de correções. [perda] positiva retira unidades da cópia, negativa devolve. */
data class CorrecaoInfo(
    val id: String,
    val copiaId: String,
    val item: Item,
    val perda: Long,
    val motivo: String,
    val sequencia: Long,
    /** Correção que esta linha desfez, se for um estorno. */
    val estornaId: String?,
    /** `true` quando outra linha já desfez esta. */
    val estornada: Boolean,
    val criadaEm: Long,
)

data class LoteInfo(
    val id: String,
    val item: Item,
    val quantidade: Long,
    val localizacao: String,
    val conferido: Boolean,
    /** Nomes guardados no cadastro, usados se o catálogo atual não conhecer mais o item. */
    val nomeDoItem: String,
    val nomeDaCor: String?,
    val criadoEm: Long,
)

data class PreferenciasMontagem(
    val modo: ModoCor = ModoCor.EXATA,
    val ordem: OrdemRanking = OrdemRanking.MENOS_FALTAS,
    val ocultarCadastrados: Boolean = false,
    val somenteFavoritos: Boolean = false,
    val somenteConferidas: Boolean = false,
)

/**
 * Tudo o que as telas precisam, lido de uma vez. Os cálculos partem sempre da mesma fotografia, então ranking,
 * detalhe e simulação nunca divergem por causa de uma gravação no meio do caminho.
 */
class FotoColecao(
    /** `null` enquanto nenhum catálogo foi importado. */
    val catalogo: CatalogoAtivo?,
    val dicionario: Dicionario,
    /** Cópias da coleção, sem as removidas, por conjunto e ordem de cadastro. */
    val copias: List<CopiaInfo>,
    /** Correções das cópias presentes, em ordem de registro. */
    val correcoes: List<CorrecaoInfo>,
    /** Lotes avulsos, sem os removidos. */
    val lotes: List<LoteInfo>,
    val favoritos: Set<String>,
    /** Conteúdo sem sobressalentes por revisão: todas as do catálogo ativo e todas as citadas por cópias. */
    val inventarios: Map<Long, Inventario>,
) {
    val colecaoVazia: Boolean get() = copias.isEmpty() && lotes.isEmpty()

    fun estoque(filtro: FiltroEstoque): Estoque = montarEstoque(
        copias = copias.map { Copia(it.id, inventarioDe(it.conjunto), it.protegida, it.conferida) },
        ajustes = correcoes.map { Ajuste(it.copiaId, it.item, it.perda) },
        avulsas = lotes.map { LoteAvulso(it.id, it.item, it.quantidade, it.conferido) },
        filtro = filtro,
    )

    /** Conjuntos do catálogo ativo como candidatos do ranking. */
    fun candidatos(): List<Candidato> {
        val cadastradas = copias.groupingBy { it.conjunto.setNum }.eachCount()
        return catalogo?.conjuntos.orEmpty().map { conjunto ->
            Candidato(
                setNum = conjunto.setNum,
                inventario = inventarioDe(conjunto),
                copiasCadastradas = cadastradas[conjunto.setNum] ?: 0,
                favorito = conjunto.setNum in favoritos,
            )
        }
    }

    fun inventarioDe(conjunto: ConjuntoInfo): Inventario = inventarios.getValue(conjunto.revisaoId)

    companion object {
        val VAZIA = FotoColecao(null, Dicionario.VAZIO, emptyList(), emptyList(), emptyList(), emptySet(), emptyMap())
    }
}
