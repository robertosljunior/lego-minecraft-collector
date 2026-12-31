package br.com.colecionador.montagens.ui.pecas

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import br.com.colecionador.core.ChavePeca
import br.com.colecionador.core.Item
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.AlteracaoDeLote
import br.com.colecionador.montagens.dados.CorInfo
import br.com.colecionador.montagens.dados.FotoColecao
import br.com.colecionador.montagens.dados.PedidoDeLote
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.texto.Consulta
import br.com.colecionador.montagens.ui.Avisos
import br.com.colecionador.montagens.ui.CampoSalvo
import br.com.colecionador.montagens.ui.ItemDescrito
import br.com.colecionador.montagens.ui.ModeloComGravacao
import br.com.colecionador.montagens.ui.descrever
import br.com.colecionador.montagens.ui.itemDaChaveDeTela
import br.com.colecionador.montagens.ui.locais
import br.com.colecionador.montagens.ui.novaOperacao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Resultado da busca: uma peça ainda sem cor ou uma minifigura. */
@Immutable
data class Encontrado(val codigo: String, val figura: Boolean, val descrito: ItemDescrito)

@Immutable
data class EstadoAvulsa(
    val carregando: Boolean = true,
    val temCatalogo: Boolean = false,
    val encontrados: List<Encontrado> = emptyList(),
    val haMais: Boolean = false,
    /** Peça ou figura escolhida, já com a cor quando ela foi definida. */
    val escolhido: ItemDescrito? = null,
    val faltaCor: Boolean = false,
    /** Cores em que o catálogo traz a peça escolhida. */
    val coresConhecidas: List<CorInfo> = emptyList(),
    val outrasCores: List<CorInfo> = emptyList(),
    val locais: List<String> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class AvulsaViewModel(
    private val repositorio: RepositorioColecao,
    calculo: CoroutineDispatcher,
    avisos: Avisos,
    private val salvo: SavedStateHandle,
) : ModeloComGravacao(avisos) {
    private val loteId: String? = salvo["lote"]
    val editando: Boolean = loteId != null

    val consulta = CampoSalvo(salvo, "consulta", "")
    val figura = CampoSalvo(salvo, "figura", false)
    val quantidade = CampoSalvo(salvo, "quantidade", 1)
    val local = CampoSalvo(salvo, "local", "")
    val conferido = CampoSalvo(salvo, "conferido", true)
    private val codigo: StateFlow<String?> = salvo.getStateFlow(CHAVE_CODIGO, null)
    private val cor: StateFlow<Int?> = salvo.getStateFlow(CHAVE_COR, null)

    /** O item já veio da ficha dele. Enquanto ninguém o troca, Voltar sai da tela em vez de abrir a busca. */
    val itemVeioPronto: Boolean get() = salvo.get<String>("item") != null && salvo.get<Boolean>(CHAVE_TROCOU) != true

    var concluido by mutableStateOf(false)
        private set

    private val escolhas = combine(consulta.fluxo, figura.fluxo, codigo, cor, ::Escolhas)

    val estado: StateFlow<EstadoAvulsa> = combine(repositorio.foto, escolhas, ::Pair)
        .mapLatest { (foto, escolhas) -> montar(foto, escolhas) }
        .flowOn(calculo)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoAvulsa())

    init {
        // Depois de restaurado, vale o que a pessoa já tinha mudado, e não o ponto de partida.
        if (salvo.get<Boolean>(CHAVE_INICIADO) != true) viewModelScope.launch { iniciar() }
    }

    private suspend fun iniciar() {
        if (loteId != null) {
            val lote = repositorio.foto.first().lotes.firstOrNull { it.id == loteId }
            if (lote == null) {
                avisos.mostrar(R.string.recusa_nao_encontrado)
                concluido = true
                return
            }
            escolher(lote.item)
            quantidade.mudar(lote.quantidade.toInt())
            local.mudar(lote.localizacao)
            conferido.mudar(lote.conferido)
        } else {
            salvo.get<String>("item")?.let(::itemDaChaveDeTela)?.let(::escolher)
        }
        salvo[CHAVE_INICIADO] = true
    }

    private fun escolher(item: Item) {
        figura.mudar(item is Item.Figura)
        salvo[CHAVE_CODIGO] = when (item) {
            is Item.Peca -> item.chave.partNum
            is Item.Figura -> item.figNum
        }
        salvo[CHAVE_COR] = (item as? Item.Peca)?.chave?.corId
    }

    fun mudarTipo(paraFigura: Boolean) {
        if (paraFigura == figura.valor) return
        trocarItem()
        figura.mudar(paraFigura)
    }

    fun escolher(encontrado: Encontrado) {
        novoPedido()
        salvo[CHAVE_CODIGO] = encontrado.codigo
        salvo[CHAVE_COR] = null
    }

    fun escolherCor(id: Int?) {
        novoPedido()
        salvo[CHAVE_COR] = id
    }

    fun trocarItem() {
        novoPedido()
        salvo[CHAVE_TROCOU] = true
        salvo[CHAVE_CODIGO] = null
        salvo[CHAVE_COR] = null
    }

    fun <T : Any> preencher(campo: CampoSalvo<T>, valor: T) {
        novoPedido()
        campo.mudar(valor)
    }

    /** Repetir o mesmo pedido não cadastra de novo. Mudar qualquer campo é um pedido novo. */
    fun salvar() {
        val item = estado.value.escolhido?.item ?: return
        if (concluido || estado.value.faltaCor || quantidade.valor !in FAIXA_DE_LOTE) return
        val operacao = salvo.get<String>(CHAVE_OPERACAO) ?: novaOperacao().also { salvo[CHAVE_OPERACAO] = it }
        gravar(
            sucesso = if (editando) R.string.avulsa_atualizada else R.string.avulsa_salva,
            aoGravar = { concluido = true },
        ) {
            if (loteId != null) {
                repositorio.alterarLote(operacao, loteId, AlteracaoDeLote(quantidade.valor, local.valor, conferido.valor))
            } else {
                repositorio.adicionarLote(operacao, PedidoDeLote(item, quantidade.valor, local.valor, conferido.valor))
            }
        }
    }

    private fun novoPedido() {
        salvo.remove<String>(CHAVE_OPERACAO)
    }

    private fun montar(foto: FotoColecao, escolhas: Escolhas): EstadoAvulsa {
        val dicionario = foto.dicionario
        val lote = foto.lotes.firstOrNull { it.id == loteId }
        val base = EstadoAvulsa(carregando = false, temCatalogo = foto.catalogo != null, locais = foto.locais())
        if (escolhas.codigo != null) {
            if (escolhas.figura) {
                return base.copy(escolhido = dicionario.descrever(Item.Figura(escolhas.codigo), lote))
            }
            val conhecidas = foto.inventarios.values.asSequence()
                .flatMap { it.pecas.keys }
                .filter { it.partNum == escolhas.codigo }
                .mapNotNullTo(HashSet()) { dicionario.cores[it.corId] }
            val porNome = compareBy<CorInfo> { it.nome.exibido }
            return base.copy(
                escolhido = dicionario.descrever(Item.Peca(ChavePeca(escolhas.codigo, escolhas.cor ?: SEM_COR)), lote),
                faltaCor = escolhas.cor == null,
                coresConhecidas = conhecidas.sortedWith(porNome),
                outrasCores = dicionario.cores.values.filter { it !in conhecidas }.sortedWith(porNome),
            )
        }
        val consulta = Consulta(escolhas.consulta)
        val todos = if (escolhas.figura) {
            dicionario.figuras.keys.map { Encontrado(it, true, dicionario.descrever(Item.Figura(it))) }
        } else {
            dicionario.pecas.keys.map { Encontrado(it, false, dicionario.descrever(Item.Peca(ChavePeca(it, SEM_COR)))) }
        }
        val encontrados = todos.filter { consulta.combina(it.descrito.textoDeBusca) }
            .sortedWith(compareBy({ it.descrito.nome ?: "" }, { it.codigo }))
        return base.copy(
            encontrados = encontrados.take(MAXIMO_DE_RESULTADOS),
            haMais = encontrados.size > MAXIMO_DE_RESULTADOS,
        )
    }

    private data class Escolhas(val consulta: String, val figura: Boolean, val codigo: String?, val cor: Int?)

    companion object {
        const val MAXIMO_DE_RESULTADOS = 50
        val FAIXA_DE_LOTE = 1..9_999
        private const val SEM_COR = Int.MIN_VALUE
        private const val CHAVE_CODIGO = "codigo"
        private const val CHAVE_COR = "cor"
        private const val CHAVE_INICIADO = "iniciado"
        private const val CHAVE_TROCOU = "trocou"
        private const val CHAVE_OPERACAO = "operacao"
    }
}
