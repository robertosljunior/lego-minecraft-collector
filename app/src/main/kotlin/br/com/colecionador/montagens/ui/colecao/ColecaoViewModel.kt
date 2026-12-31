package br.com.colecionador.montagens.ui.colecao

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.Item
import br.com.colecionador.core.SaldoOrigem
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.AlteracaoDeCopia
import br.com.colecionador.montagens.dados.CopiaInfo
import br.com.colecionador.montagens.dados.CorrecaoInfo
import br.com.colecionador.montagens.dados.FotoColecao
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.texto.Consulta
import br.com.colecionador.montagens.texto.normalizar
import br.com.colecionador.montagens.ui.Avisos
import br.com.colecionador.montagens.ui.CampoSalvo
import br.com.colecionador.montagens.ui.ItemDescrito
import br.com.colecionador.montagens.ui.ModeloComGravacao
import br.com.colecionador.montagens.ui.descrever
import br.com.colecionador.montagens.ui.locais
import br.com.colecionador.montagens.ui.montar.textoDeBusca
import br.com.colecionador.montagens.ui.novaOperacao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

enum class FiltroDaColecao(@param:StringRes val rotulo: Int, val aceita: (CopiaInfo) -> Boolean) {
    TODAS(R.string.filtro_todas, { true }),
    DISPONIVEIS(R.string.filtro_disponiveis, { !it.protegida }),
    PROTEGIDAS(R.string.filtro_protegidas, { it.protegida }),
    NAO_CONFERIDAS(R.string.filtro_estimativas, { !it.conferida }),
}

@Immutable
data class CopiaNaLista(
    val copia: CopiaInfo,
    /** Saldo atual, já sem as perdas. */
    val pecas: Long,
    /** `null` quando o catálogo não informou as figuras. */
    val figuras: Long?,
    val perdidas: Long,
)

@Immutable
data class ItemComQuantidade(val item: ItemDescrito, val quantidade: Long)

@Immutable
data class LinhaDoHistorico(val correcao: CorrecaoInfo, val item: ItemDescrito)

@Immutable
data class Ficha(
    val resumo: CopiaNaLista,
    val perdas: List<ItemComQuantidade>,
    /** Da correção mais recente para a mais antiga. */
    val historico: List<LinhaDoHistorico>,
    /** O que ainda está na cópia e combina com a busca. `null` fora do registro de perda. */
    val paraRegistrar: List<ItemComQuantidade>?,
) {
    val copia: CopiaInfo get() = resumo.copia
}

@Immutable
data class EstadoColecao(
    val carregando: Boolean = true,
    val vazia: Boolean = true,
    val temCopias: Boolean = false,
    val filtro: FiltroDaColecao = FiltroDaColecao.TODAS,
    val copias: List<CopiaNaLista> = emptyList(),
    val lotes: Int = 0,
    val locais: List<String> = emptyList(),
    val ficha: Ficha? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ColecaoViewModel(
    private val repositorio: RepositorioColecao,
    calculo: CoroutineDispatcher,
    avisos: Avisos,
    private val salvo: SavedStateHandle,
) : ModeloComGravacao(avisos) {
    val consulta = CampoSalvo(salvo, "consulta", "")
    val consultaDePerda = CampoSalvo(salvo, "consultaDePerda", "")
    private val filtro = CampoSalvo(salvo, "filtro", FiltroDaColecao.TODAS)
    private val registrando = CampoSalvo(salvo, "registrando", false)
    private val aberta: StateFlow<String?> = salvo.getStateFlow(CHAVE_COPIA, null)

    private val escolhas =
        combine(consulta.fluxo, filtro.fluxo, aberta, registrando.fluxo, consultaDePerda.fluxo, ::Escolhas)

    val estado: StateFlow<EstadoColecao> = combine(repositorio.foto, escolhas, ::Pair)
        .mapLatest { (foto, escolhas) -> montar(foto, escolhas) }
        .flowOn(calculo)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoColecao())

    fun filtrar(novo: FiltroDaColecao) = filtro.mudar(novo)

    fun abrir(copiaId: String) {
        fecharRegistro()
        salvo[CHAVE_COPIA] = copiaId
    }

    fun fecharFicha() {
        fecharRegistro()
        salvo[CHAVE_COPIA] = null
    }

    fun abrirRegistro() = registrando.mudar(true)

    fun fecharRegistro() {
        registrando.mudar(false)
        consultaDePerda.mudar("")
    }

    fun mudarLocal(copia: CopiaInfo, local: String) = gravar(R.string.local_salvo) {
        repositorio.alterarCopia(novaOperacao(), copia.id, AlteracaoDeCopia(localizacao = local))
    }

    fun proteger(copia: CopiaInfo, protegida: Boolean) = gravar {
        repositorio.alterarCopia(novaOperacao(), copia.id, AlteracaoDeCopia(protegida = protegida))
    }

    fun conferir(copia: CopiaInfo, conferida: Boolean) = gravar {
        repositorio.alterarCopia(novaOperacao(), copia.id, AlteracaoDeCopia(conferida = conferida))
    }

    fun remover(copia: CopiaInfo) = gravar(
        sucesso = R.string.copia_removida,
        desfazer = { repositorio.restaurarCopia(novaOperacao(), copia.id) },
        aoGravar = ::fecharFicha,
    ) { repositorio.removerCopia(novaOperacao(), copia.id) }

    /** A [operacao] nasce com o diálogo, então confirmar duas vezes registra uma perda só. */
    fun registrarPerda(operacao: String, copia: CopiaInfo, item: Item, quantidade: Int, motivo: String) = gravar(
        sucesso = R.string.perda_registrada,
        desfazer = { repositorio.estornarCorrecao(novaOperacao(), operacao) },
        aoGravar = ::fecharRegistro,
    ) { repositorio.registrarPerda(operacao, copia.id, item, quantidade, motivo) }

    fun registrarReencontro(operacao: String, copia: CopiaInfo, item: Item, quantidade: Int) = gravar(
        sucesso = R.string.reencontro_registrado,
        desfazer = { repositorio.estornarCorrecao(novaOperacao(), operacao) },
    ) { repositorio.registrarReencontro(operacao, copia.id, item, quantidade) }

    fun desfazerCorrecao(correcao: CorrecaoInfo) = gravar(R.string.correcao_desfeita) {
        repositorio.estornarCorrecao(novaOperacao(), correcao.id)
    }

    private fun montar(foto: FotoColecao, escolhas: Escolhas): EstadoColecao {
        val estoque = foto.estoque(FiltroEstoque())
        val saldos = (estoque.liberadas + estoque.retidas.map { it.saldo }).associateBy { it.origem.id }
        val correcoes = foto.correcoes.groupBy { it.copiaId }
        fun resumir(copia: CopiaInfo): CopiaNaLista {
            val saldo = saldos.getValue(copia.id)
            return CopiaNaLista(
                copia = copia,
                pecas = saldo.pecas.values.sum(),
                figuras = foto.inventarioDe(copia.conjunto).figuras?.let { saldo.figuras.values.sum() },
                perdidas = correcoes[copia.id].orEmpty().sumOf { it.perda },
            )
        }

        val consulta = Consulta(escolhas.consulta)
        val aberta = foto.copias.firstOrNull { it.id == escolhas.aberta }
        return EstadoColecao(
            carregando = false,
            vazia = foto.colecaoVazia,
            temCopias = foto.copias.isNotEmpty(),
            filtro = escolhas.filtro,
            copias = foto.copias
                .filter { escolhas.filtro.aceita(it) }
                .filter { consulta.combina("${it.conjunto.textoDeBusca()} ${normalizar(it.localizacao)}") }
                .map(::resumir),
            lotes = foto.lotes.size,
            locais = foto.locais(),
            ficha = aberta?.let {
                montarFicha(resumir(it), saldos.getValue(it.id), correcoes[it.id].orEmpty(), foto, escolhas)
            },
        )
    }

    private fun montarFicha(
        resumo: CopiaNaLista,
        saldo: SaldoOrigem,
        correcoes: List<CorrecaoInfo>,
        foto: FotoColecao,
        escolhas: Escolhas,
    ): Ficha {
        val descritos = HashMap<Item, ItemDescrito>()
        fun descrever(item: Item) = descritos.getOrPut(item) { foto.dicionario.descrever(item) }
        return Ficha(
            resumo = resumo,
            perdas = correcoes.groupBy { it.item }
                .mapValues { (_, doItem) -> doItem.sumOf { it.perda } }
                .filterValues { it > 0L }
                .map { (item, perdidas) -> ItemComQuantidade(descrever(item), perdidas) },
            historico = correcoes.sortedByDescending { it.sequencia }.map { LinhaDoHistorico(it, descrever(it.item)) },
            paraRegistrar = if (!escolhas.registrando) null else {
                val consulta = Consulta(escolhas.consultaDePerda)
                val pecas = saldo.pecas.map { (chave, quantidade) -> Item.Peca(chave) to quantidade }
                val figuras = saldo.figuras.map { (figNum, quantidade) -> Item.Figura(figNum) to quantidade }
                (pecas + figuras)
                    .map { (item, quantidade) -> ItemComQuantidade(descrever(item), quantidade) }
                    .filter { consulta.combina(it.item.textoDeBusca) }
            },
        )
    }

    private data class Escolhas(
        val consulta: String,
        val filtro: FiltroDaColecao,
        val aberta: String?,
        val registrando: Boolean,
        val consultaDePerda: String,
    )

    private companion object {
        const val CHAVE_COPIA = "copia"
    }
}
