package br.com.colecionador.montagens.ui.catalogo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.colecionador.montagens.catalogo.PacoteDeCatalogo
import br.com.colecionador.montagens.dados.AnaliseDePacote
import br.com.colecionador.montagens.dados.CatalogoAtivo
import br.com.colecionador.montagens.dados.FonteDePacote
import br.com.colecionador.montagens.dados.MotivoRecusa
import br.com.colecionador.montagens.dados.PreviaDeImportacao
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.dados.ResultadoImportacao
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface EtapaDeImportar {
    data object Inicio : EtapaDeImportar

    data object Conferindo : EtapaDeImportar

    /** Já há um catálogo em uso: a pessoa vê o que muda antes de trocar. */
    class Previa(val pacote: PacoteDeCatalogo, val previa: PreviaDeImportacao) : EtapaDeImportar

    data object Gravando : EtapaDeImportar

    data class Pronto(val conjuntos: Int) : EtapaDeImportar

    data object SemMudanca : EtapaDeImportar

    /** O arquivo tem um problema. O texto já vem em português e cita o código afetado. */
    data class Recusado(val mensagem: String) : EtapaDeImportar

    data object SemLeitura : EtapaDeImportar

    data class NaoGravou(val motivo: MotivoRecusa) : EtapaDeImportar
}

class ImportarViewModel(private val repositorio: RepositorioColecao) : ViewModel() {
    private val atual = MutableStateFlow<EtapaDeImportar>(EtapaDeImportar.Inicio)
    val etapa: StateFlow<EtapaDeImportar> = atual.asStateFlow()

    val emUso: StateFlow<CatalogoAtivo?> = repositorio.foto.map { it.catalogo }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun conferir(fonte: FonteDePacote) {
        if (atual.value in OCUPADAS) return
        atual.value = EtapaDeImportar.Conferindo
        viewModelScope.launch {
            when (val analise = repositorio.analisarPacote(fonte)) {
                is AnaliseDePacote.Recusado -> atual.value = EtapaDeImportar.Recusado(analise.erro.mensagem)
                is AnaliseDePacote.FalhaDeLeitura -> atual.value = EtapaDeImportar.SemLeitura
                is AnaliseDePacote.Valido -> when {
                    analise.previa.jaEstaAtivo -> atual.value = EtapaDeImportar.SemMudanca
                    analise.previa.substituiCatalogo -> atual.value = EtapaDeImportar.Previa(analise.pacote, analise.previa)
                    else -> gravar(analise.pacote)
                }
            }
        }
    }

    fun confirmar() {
        val previa = atual.value as? EtapaDeImportar.Previa ?: return
        atual.value = EtapaDeImportar.Gravando
        viewModelScope.launch { gravar(previa.pacote) }
    }

    /** Sair da tela no meio não desfaz a troca: ela termina ou falha por inteiro. */
    private suspend fun gravar(pacote: PacoteDeCatalogo) {
        atual.value = EtapaDeImportar.Gravando
        atual.value = when (val resultado = withContext(NonCancellable) { repositorio.importarPacote(pacote) }) {
            is ResultadoImportacao.Importado -> EtapaDeImportar.Pronto(resultado.totalDeConjuntos)
            ResultadoImportacao.SemAlteracao -> EtapaDeImportar.SemMudanca
            is ResultadoImportacao.Falhou -> EtapaDeImportar.NaoGravou(resultado.motivo)
        }
    }

    private companion object {
        val OCUPADAS = setOf(EtapaDeImportar.Conferindo, EtapaDeImportar.Gravando)
    }
}
