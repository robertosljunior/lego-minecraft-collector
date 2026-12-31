package br.com.colecionador.montagens.ui.pecas

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.Item
import br.com.colecionador.core.UnidadesNaOrigem
import br.com.colecionador.core.localizarFiguras
import br.com.colecionador.core.localizarPecas
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.CategoriaInfo
import br.com.colecionador.montagens.dados.CorInfo
import br.com.colecionador.montagens.dados.FotoColecao
import br.com.colecionador.montagens.dados.LoteInfo
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.texto.Consulta
import br.com.colecionador.montagens.ui.Avisos
import br.com.colecionador.montagens.ui.CampoSalvo
import br.com.colecionador.montagens.ui.ItemDescrito
import br.com.colecionador.montagens.ui.ModeloComGravacao
import br.com.colecionador.montagens.ui.RotuloDeOrigem
import br.com.colecionador.montagens.ui.chaveDeTela
import br.com.colecionador.montagens.ui.descrever
import br.com.colecionador.montagens.ui.novaOperacao
import br.com.colecionador.montagens.ui.rotulosDasOrigens
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** Uma peça ou figura do patrimônio, com todos os lugares em que está. */
@Immutable
data class ItemNaColecao(
    val item: ItemDescrito,
    val total: Long,
    val livres: Long,
    val unidades: List<UnidadesNaOrigem>,
) {
    val chave: String get() = item.item.chaveDeTela
}

@Immutable
data class EstadoPecas(
    val carregando: Boolean = true,
    val colecaoVazia: Boolean = true,
    val itens: List<ItemNaColecao> = emptyList(),
    /** Só o que existe na coleção aparece como opção de filtro. */
    val cores: List<CorInfo> = emptyList(),
    val formatos: List<CategoriaInfo> = emptyList(),
    val temFiguras: Boolean = false,
    val cor: Int = SEM_FILTRO,
    val formato: Int = SEM_FILTRO,
    val aberto: ItemNaColecao? = null,
    val origens: Map<String, RotuloDeOrigem> = emptyMap(),
    val lotes: Map<String, LoteInfo> = emptyMap(),
)

const val SEM_FILTRO = Int.MIN_VALUE
const val FORMATO_FIGURAS = Int.MIN_VALUE + 1

@OptIn(ExperimentalCoroutinesApi::class)
class PecasViewModel(
    private val repositorio: RepositorioColecao,
    calculo: CoroutineDispatcher,
    avisos: Avisos,
    private val salvo: SavedStateHandle,
) : ModeloComGravacao(avisos) {
    val consulta = CampoSalvo(salvo, "consulta", "")
    val cor = CampoSalvo(salvo, "cor", SEM_FILTRO)
    val formato = CampoSalvo(salvo, "formato", SEM_FILTRO)
    private val aberto: StateFlow<String?> = salvo.getStateFlow(CHAVE_ABERTO, null)
    private val escolhas = combine(consulta.fluxo, cor.fluxo, formato.fluxo, aberto, ::Escolhas)

    val estado: StateFlow<EstadoPecas> = combine(repositorio.foto, escolhas, ::Pair)
        .mapLatest { (foto, escolhas) -> montar(foto, escolhas) }
        .flowOn(calculo)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoPecas())

    fun abrir(chave: String?) {
        salvo[CHAVE_ABERTO] = chave
    }

    fun limparFiltros() {
        cor.mudar(SEM_FILTRO)
        formato.mudar(SEM_FILTRO)
    }

    fun removerLote(id: String) = gravar(
        sucesso = R.string.avulsa_removida,
        desfazer = { repositorio.restaurarLote(novaOperacao(), id) },
    ) { repositorio.removerLote(novaOperacao(), id) }

    private fun montar(foto: FotoColecao, escolhas: Escolhas): EstadoPecas {
        val estoque = foto.estoque(FiltroEstoque())
        val lotePorItem = foto.lotes.associateBy { it.item }
        fun descrever(item: Item) = foto.dicionario.descrever(item, lotePorItem[item])
        val todos = localizarFiguras(estoque).map {
            ItemNaColecao(descrever(Item.Figura(it.figNum)), it.total, it.livres, it.unidades)
        } + localizarPecas(estoque).map {
            ItemNaColecao(descrever(Item.Peca(it.chave)), it.total, it.livres, it.unidades)
        }
        val consulta = Consulta(escolhas.consulta)
        val pecas = todos.filter { it.item.item is Item.Peca }
        return EstadoPecas(
            carregando = false,
            colecaoVazia = foto.colecaoVazia,
            itens = todos.filter { escolhas.aceita(it.item) && consulta.combina(it.item.textoDeBusca) },
            cores = pecas.mapNotNull { it.item.cor }.distinct().sortedBy { it.nome.exibido },
            formatos = pecas.mapNotNull { foto.dicionario.categorias[it.item.categoriaId] }.distinct().sortedBy { it.nome.exibido },
            temFiguras = pecas.size < todos.size,
            cor = escolhas.cor,
            formato = escolhas.formato,
            aberto = todos.firstOrNull { it.chave == escolhas.aberto },
            origens = foto.rotulosDasOrigens(),
            lotes = foto.lotes.associateBy { it.id },
        )
    }

    private data class Escolhas(val consulta: String, val cor: Int, val formato: Int, val aberto: String?) {
        fun aceita(descrito: ItemDescrito): Boolean = when (descrito.item) {
            is Item.Peca -> (cor == SEM_FILTRO || cor == descrito.item.chave.corId) &&
                (formato == SEM_FILTRO || formato == descrito.categoriaId)
            is Item.Figura -> cor == SEM_FILTRO && (formato == SEM_FILTRO || formato == FORMATO_FIGURAS)
        }
    }

    private companion object {
        const val CHAVE_ABERTO = "aberto"
    }
}
