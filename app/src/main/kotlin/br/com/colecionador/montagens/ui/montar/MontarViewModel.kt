package br.com.colecionador.montagens.ui.montar

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import br.com.colecionador.core.AlteracoesTemporarias
import br.com.colecionador.core.Classificacao
import br.com.colecionador.core.Comparacao
import br.com.colecionador.core.Detalhamento
import br.com.colecionador.core.Estoque
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.FiltrosRanking
import br.com.colecionador.core.ItemRanking
import br.com.colecionador.core.TipoOrigem
import br.com.colecionador.core.classificar
import br.com.colecionador.core.detalhar
import br.com.colecionador.core.ganhosPorLiberacao
import br.com.colecionador.core.simular
import br.com.colecionador.montagens.dados.ConjuntoInfo
import br.com.colecionador.montagens.dados.CopiaInfo
import br.com.colecionador.montagens.dados.Dicionario
import br.com.colecionador.montagens.dados.FotoColecao
import br.com.colecionador.montagens.dados.MotivoRecusa
import br.com.colecionador.montagens.dados.PedidoDeCopias
import br.com.colecionador.montagens.dados.PreferenciasMontagem
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.dados.ResultadoEscrita
import br.com.colecionador.montagens.texto.Consulta
import br.com.colecionador.montagens.texto.normalizar
import br.com.colecionador.montagens.texto.textoDeFaltas
import br.com.colecionador.montagens.ui.Avisos
import br.com.colecionador.montagens.ui.CampoSalvo
import br.com.colecionador.montagens.ui.ModeloComGravacao
import br.com.colecionador.montagens.ui.RotuloDeOrigem
import br.com.colecionador.montagens.ui.novaOperacao
import br.com.colecionador.montagens.ui.rotulosDasOrigens
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Cenário temporário. Vive só na memória da tela e nunca é gravado. */
@Immutable
data class Cenario(
    /** Cópias protegidas liberadas na simulação. */
    val liberadas: Set<String> = emptySet(),
    /** Responde "consigo montar mais um?" sem as cópias do próprio alvo. */
    val semCopiasDoAlvo: Boolean = false,
)

@Immutable
data class AlvoNaLista(
    val conjunto: ConjuntoInfo,
    val comparacao: Comparacao,
    val favorito: Boolean,
    val contaComPropriaCopia: Boolean,
)

enum class SituacaoDaLista { CARREGANDO, SEM_ESTOQUE, SO_PROTEGIDAS, FILTRO_SEM_ESTOQUE, COM_RANKING }

@Immutable
data class EstadoMontar(
    val situacao: SituacaoDaLista = SituacaoDaLista.CARREGANDO,
    val temCatalogo: Boolean = false,
    val conjuntosNoCatalogo: Int = 0,
    val preferencias: PreferenciasMontagem = PreferenciasMontagem(),
    val itens: List<AlvoNaLista> = emptyList(),
    val figurasNaoVerificadas: List<AlvoNaLista> = emptyList(),
    val semInventario: List<ConjuntoInfo> = emptyList(),
    val copiasProtegidas: Int = 0,
    /** O ranking conta com todas as cópias protegidas, a pedido, sem alterar a coleção. */
    val simulandoTudo: Boolean = false,
    val alvo: EstadoAlvo? = null,
) {
    val semResultado: Boolean
        get() = itens.isEmpty() && figurasNaoVerificadas.isEmpty() && semInventario.isEmpty()
    val filtrosAtivos: Int
        get() = listOf(preferencias.somenteFavoritos, preferencias.ocultarCadastrados, preferencias.somenteConferidas)
            .count { it }
}

@Immutable
data class ProtegidaNaSimulacao(
    val copia: CopiaInfo,
    val liberada: Boolean,
    /** Efeito adicional de liberar esta cópia sobre o cenário atual. */
    val ganhoPecas: Long,
    val ganhoFiguras: Long,
)

@Immutable
data class EstadoAlvo(
    val setNum: String,
    /** `null` se o conjunto saiu do catálogo enquanto a ficha estava aberta. */
    val conteudo: ConteudoDoAlvo?,
)

@Immutable
data class ConteudoDoAlvo(
    val conjunto: ConjuntoInfo,
    val favorito: Boolean,
    /** Resultado sem a simulação de desmontagem. */
    val antes: Comparacao,
    /** Resultado do cenário ativo, igual a [antes] quando não há simulação. */
    val detalhe: Detalhamento,
    val cenario: Cenario,
    val protegidas: List<ProtegidaNaSimulacao>,
    val simulacaoLimitadaPeloFiltro: Boolean,
    /** Cópias do próprio conjunto que fornecem peças, ou forneceriam se não estivessem fora da conta. */
    val copiasProprias: Int,
    val dicionario: Dicionario,
    val origens: Map<String, RotuloDeOrigem>,
    val textoDeFaltas: String,
) {
    val simulando: Boolean get() = cenario.liberadas.isNotEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class MontarViewModel(
    private val repositorio: RepositorioColecao,
    calculo: CoroutineDispatcher,
    avisos: Avisos,
    private val salvo: SavedStateHandle,
) : ModeloComGravacao(avisos) {
    val consulta = CampoSalvo(salvo, "consulta", "")
    private val alvo: StateFlow<String?> = salvo.getStateFlow(CHAVE_ALVO, null)
    private val cenario = MutableStateFlow(Cenario())
    private val simulandoTudo = MutableStateFlow(false)
    private val escolhendo = Mutex()

    private val escolhas = combine(consulta.fluxo, alvo, cenario, simulandoTudo, ::Escolhas)

    /** Um cálculo novo cancela o anterior, e cada estado leva junto os filtros que o produziram. */
    val estado: StateFlow<EstadoMontar> = combine(repositorio.foto, repositorio.preferencias, escolhas, ::Triple)
        .mapLatest { (foto, preferencias, escolhas) -> calcular(foto, preferencias, escolhas) }
        .flowOn(calculo)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoMontar())

    fun abrir(setNum: String) {
        if (alvo.value == setNum) return
        cenario.value = Cenario(liberadas = if (simulandoTudo.value) idsProtegidos() else emptySet())
        salvo[CHAVE_ALVO] = setNum
    }

    /** Fechar a ficha descarta a simulação. */
    fun fecharAlvo() {
        salvo[CHAVE_ALVO] = null
        cenario.value = Cenario()
    }

    fun mudarPreferencias(mudanca: (PreferenciasMontagem) -> PreferenciasMontagem) {
        viewModelScope.launch {
            // Uma mudança por vez, sempre sobre a anterior: dois toques rápidos não apagam um ao outro.
            escolhendo.withLock { repositorio.salvarPreferencias(mudanca(repositorio.preferencias.first())) }
        }
    }

    fun limparFiltros() {
        mudarPreferencias {
            it.copy(somenteFavoritos = false, ocultarCadastrados = false, somenteConferidas = false)
        }
    }

    fun favoritar(setNum: String, favorito: Boolean) {
        viewModelScope.launch { repositorio.definirFavorito(setNum, favorito) }
    }

    /** Só a primeira cópia vem deste atalho: com a coleção já iniciada, um segundo toque não faz nada. */
    fun adicionarExemplo(local: String) = gravar {
        val foto = repositorio.foto.first()
        val torre = foto.catalogo?.conjuntos?.firstOrNull()
        when {
            !foto.colecaoVazia -> ResultadoEscrita.JaGravado
            torre == null -> ResultadoEscrita.Recusado(MotivoRecusa.NAO_ENCONTRADO)
            else -> repositorio.adicionarCopias(
                novaOperacao(),
                PedidoDeCopias(torre.revisaoId, quantidade = 1, localizacao = local, protegida = false, conferida = true),
            )
        }
    }

    fun simularTudo(ligado: Boolean) {
        simulandoTudo.value = ligado
        cenario.update { it.copy(liberadas = if (ligado && alvo.value != null) idsProtegidos() else emptySet()) }
    }

    fun liberarNaSimulacao(copiaId: String, liberada: Boolean) = cenario.update {
        it.copy(liberadas = if (liberada) it.liberadas + copiaId else it.liberadas - copiaId)
    }

    fun encerrarSimulacao() = cenario.update { it.copy(liberadas = emptySet()) }

    fun contarCopiasDoAlvo(contar: Boolean) = cenario.update { it.copy(semCopiasDoAlvo = !contar) }

    private fun idsProtegidos(): Set<String> = idsProtegidosAtuais

    @Volatile
    private var idsProtegidosAtuais: Set<String> = emptySet()

    private fun calcular(foto: FotoColecao, preferencias: PreferenciasMontagem, escolhas: Escolhas): EstadoMontar {
        val protegidas = foto.copias.filter { it.protegida }.mapTo(HashSet()) { it.id }
        idsProtegidosAtuais = protegidas
        // Uma cópia liberada de verdade sai da simulação. Se for protegida de novo, não volta a contar sozinha.
        if (protegidas.isEmpty()) simulandoTudo.value = false
        cenario.update { it.copy(liberadas = it.liberadas intersect protegidas) }
        val real = foto.estoque(FiltroEstoque(somenteConferidas = preferencias.somenteConferidas))
        val simulandoTudo = escolhas.simulandoTudo && protegidas.isNotEmpty()
        val doRanking = if (simulandoTudo) real.com(AlteracoesTemporarias(liberar = protegidas)) else real

        val situacao = when {
            foto.colecaoVazia -> SituacaoDaLista.SEM_ESTOQUE
            doRanking.totalPecas + doRanking.totalFiguras > 0L -> SituacaoDaLista.COM_RANKING
            foto.lotes.isEmpty() && protegidas.size == foto.copias.size && !simulandoTudo -> SituacaoDaLista.SO_PROTEGIDAS
            preferencias.somenteConferidas -> SituacaoDaLista.FILTRO_SEM_ESTOQUE
            // Há cópias livres, mas sem nenhuma peça: todos os alvos aparecem com tudo em falta.
            else -> SituacaoDaLista.COM_RANKING
        }
        val base = EstadoMontar(
            situacao = situacao,
            temCatalogo = foto.catalogo != null,
            conjuntosNoCatalogo = foto.catalogo?.conjuntos?.size ?: 0,
            preferencias = preferencias,
            copiasProtegidas = protegidas.size,
            simulandoTudo = simulandoTudo,
            alvo = escolhas.alvo?.let { detalharAlvo(it, foto, real, preferencias, escolhas.cenario) },
        )
        if (situacao != SituacaoDaLista.COM_RANKING) return base

        val porCodigo = foto.catalogo?.conjuntos.orEmpty().associateBy { it.setNum }
        val consulta = Consulta(escolhas.consulta)
        val candidatos = foto.candidatos().filter { consulta.combina(porCodigo.getValue(it.setNum).textoDeBusca()) }
        val proprias = foto.setsQueFornecem(doRanking)
        val ranking = classificar(doRanking, candidatos, preferencias.paraRanking())
        fun naLista(item: ItemRanking) = AlvoNaLista(
            conjunto = porCodigo.getValue(item.candidato.setNum),
            comparacao = item.comparacao,
            favorito = item.candidato.favorito,
            contaComPropriaCopia = item.candidato.setNum in proprias,
        )
        return base.comRanking(ranking, ::naLista, porCodigo)
    }

    private fun EstadoMontar.comRanking(
        ranking: Classificacao,
        naLista: (ItemRanking) -> AlvoNaLista,
        porCodigo: Map<String, ConjuntoInfo>,
    ) = copy(
        itens = ranking.itens.map(naLista),
        figurasNaoVerificadas = ranking.figurasNaoVerificadas.map(naLista),
        semInventario = ranking.semInventario.map { porCodigo.getValue(it.setNum) },
    )

    private fun detalharAlvo(
        setNum: String,
        foto: FotoColecao,
        real: Estoque,
        preferencias: PreferenciasMontagem,
        cenario: Cenario,
    ): EstadoAlvo {
        val conjunto = foto.catalogo?.conjuntos?.firstOrNull { it.setNum == setNum } ?: return EstadoAlvo(setNum, null)
        val inventario = foto.inventarioDe(conjunto)
        val idsProprios = foto.copias.filter { it.conjunto.setNum == setNum }.mapTo(HashSet()) { it.id }
        val base = if (cenario.semCopiasDoAlvo) real.com(AlteracoesTemporarias(excluir = idsProprios)) else real

        val simulaveis = foto.copias.filter { it.protegida && !(cenario.semCopiasDoAlvo && it.id in idsProprios) }
        val liberadas = cenario.liberadas intersect simulaveis.mapTo(HashSet()) { it.id }
        val simulacao = simular(base, AlteracoesTemporarias(liberar = liberadas), inventario, preferencias.modo)
        val ganhos = ganhosPorLiberacao(simulacao.estoqueSimulado, inventario, preferencias.modo)
            .associateBy { it.origem.id }
        val detalhe = detalhar(simulacao.estoqueSimulado, inventario, preferencias.modo)
        val fornecem = simulacao.estoqueSimulado.liberadas.mapTo(HashSet()) { it.origem.id }
        return EstadoAlvo(
            setNum,
            ConteudoDoAlvo(
                conjunto = conjunto,
                favorito = setNum in foto.favoritos,
                antes = simulacao.antes,
                detalhe = detalhe,
                cenario = cenario.copy(liberadas = liberadas),
                protegidas = simulaveis.map { copia ->
                    val ganho = ganhos[copia.id]
                    ProtegidaNaSimulacao(copia, copia.id in liberadas, ganho?.ganhoPecas ?: 0L, ganho?.ganhoFiguras ?: 0L)
                },
                simulacaoLimitadaPeloFiltro = preferencias.somenteConferidas && simulaveis.any { !it.conferida },
                copiasProprias = if (cenario.semCopiasDoAlvo) idsProprios.size else idsProprios.count { it in fornecem },
                dicionario = foto.dicionario,
                origens = foto.rotulosDasOrigens(),
                textoDeFaltas = textoDeFaltas(conjunto, detalhe, foto.dicionario, simulando = liberadas.isNotEmpty()),
            ),
        )
    }

    private fun FotoColecao.setsQueFornecem(estoque: Estoque): Set<String> {
        val ids = estoque.liberadas.filter { it.origem.tipo == TipoOrigem.COPIA }.mapTo(HashSet()) { it.origem.id }
        return copias.filter { it.id in ids }.mapTo(HashSet()) { it.conjunto.setNum }
    }

    private data class Escolhas(
        val consulta: String,
        val alvo: String?,
        val cenario: Cenario,
        val simulandoTudo: Boolean,
    )

    private companion object {
        const val CHAVE_ALVO = "alvo"
    }
}

/** Texto em que a busca por número, nome em português ou nome original procura. */
fun ConjuntoInfo.textoDeBusca(): String = normalizar("$setNum ${nome.exibido} ${nome.original}")

private fun PreferenciasMontagem.paraRanking() = FiltrosRanking(modo, ordem, ocultarCadastrados, somenteFavoritos)
