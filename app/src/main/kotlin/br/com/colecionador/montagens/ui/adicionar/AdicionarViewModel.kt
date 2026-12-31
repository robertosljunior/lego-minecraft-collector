package br.com.colecionador.montagens.ui.adicionar

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.ConjuntoInfo
import br.com.colecionador.montagens.dados.FotoColecao
import br.com.colecionador.montagens.dados.PedidoDeCopias
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.texto.Consulta
import br.com.colecionador.montagens.ui.Avisos
import br.com.colecionador.montagens.ui.CampoSalvo
import br.com.colecionador.montagens.ui.ModeloComGravacao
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

@Immutable
data class EstadoAdicionar(
    val carregando: Boolean = true,
    val temCatalogo: Boolean = false,
    val encontrados: List<ConjuntoInfo> = emptyList(),
    /** O número buscado tem mais de uma edição, então a pessoa precisa conferir o código da caixa. */
    val variasEdicoes: Boolean = false,
    val escolhido: ConjuntoInfo? = null,
    val copiasDoEscolhido: Int = 0,
    val locais: List<String> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class AdicionarViewModel(
    private val repositorio: RepositorioColecao,
    calculo: CoroutineDispatcher,
    avisos: Avisos,
    private val salvo: SavedStateHandle,
) : ModeloComGravacao(avisos) {
    val consulta = CampoSalvo(salvo, "consulta", "")
    val quantidade = CampoSalvo(salvo, "quantidade", 1)
    val local = CampoSalvo(salvo, "local", "")
    val protegida = CampoSalvo(salvo, "protegida", false)
    val conferida = CampoSalvo(salvo, "conferida", false)
    private val escolhido: StateFlow<String?> = salvo.getStateFlow(CHAVE_ESCOLHIDO, null)

    /** O cadastro terminou e a tela pode fechar. */
    var concluido by mutableStateOf(false)
        private set

    val estado: StateFlow<EstadoAdicionar> = combine(repositorio.foto, consulta.fluxo, escolhido, ::Triple)
        .mapLatest { (foto, consulta, escolhido) -> montar(foto, consulta, escolhido) }
        .flowOn(calculo)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoAdicionar())

    fun escolher(setNum: String?) {
        novoPedido()
        salvo[CHAVE_ESCOLHIDO] = setNum
    }

    fun <T : Any> preencher(campo: CampoSalvo<T>, valor: T) {
        novoPedido()
        campo.mudar(valor)
    }

    /**
     * O identificador acompanha o pedido, inclusive se o processo terminar antes da resposta. Salvar de novo o mesmo
     * pedido não cria outra cópia; mudar qualquer campo é um pedido novo.
     */
    fun salvar() {
        val conjunto = estado.value.escolhido ?: return
        if (concluido || quantidade.valor !in 1..PedidoDeCopias.QUANTIDADE_MAXIMA) return
        val operacao = salvo.get<String>(CHAVE_OPERACAO) ?: novaOperacao().also { salvo[CHAVE_OPERACAO] = it }
        val pedido = PedidoDeCopias(conjunto.revisaoId, quantidade.valor, local.valor, protegida.valor, conferida.valor)
        gravar(aoGravar = {
            concluido = true
            avisos.mostrarQuantidade(R.plurals.copias_salvas, pedido.quantidade.toLong())
        }) { repositorio.adicionarCopias(operacao, pedido) }
    }

    private fun novoPedido() {
        salvo.remove<String>(CHAVE_OPERACAO)
    }

    private fun montar(foto: FotoColecao, texto: String, setNum: String?): EstadoAdicionar {
        val consulta = Consulta(texto)
        val conjuntos = foto.catalogo?.conjuntos.orEmpty()
        val encontrados = conjuntos.filter { consulta.combina(it.textoDeBusca()) }.sortedBy { it.setNum }
        return EstadoAdicionar(
            carregando = false,
            temCatalogo = foto.catalogo != null,
            encontrados = encontrados,
            variasEdicoes = encontrados.groupingBy { it.numero }.eachCount().values.any { it > 1 },
            escolhido = conjuntos.firstOrNull { it.setNum == setNum },
            copiasDoEscolhido = foto.copias.count { it.conjunto.setNum == setNum },
            locais = foto.locais(),
        )
    }

    private companion object {
        const val CHAVE_ESCOLHIDO = "escolhido"
        const val CHAVE_OPERACAO = "operacao"
    }
}
