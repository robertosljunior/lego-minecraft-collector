package br.com.colecionador.montagens.ui

import android.content.res.Resources
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.colecionador.montagens.Dependencias
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.Escopo
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.dados.ResultadoImportacao
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Qual coleção está aberta e os avisos, enquanto o aplicativo estiver na tela. */
class SessaoViewModel(
    private val dependencias: Dependencias,
    recursos: Resources,
    private val salvo: SavedStateHandle,
) : ViewModel() {
    val avisos = Avisos(recursos, viewModelScope)
    val escopo = dependencias.escopoAtual

    /** Muda quando a demonstração recomeça ou depois de uma falha de leitura, para que as telas voltem ao início. */
    val reinicios: StateFlow<Int> = salvo.getStateFlow(CHAVE_REINICIOS, 0)

    private val emAndamento = MutableStateFlow(false)
    val trocando: StateFlow<Boolean> = emAndamento.asStateFlow()

    private val falha = MutableStateFlow<Escopo?>(null)

    /** Coleção que não pôde ser lida, ou `null`. */
    val semLeitura: StateFlow<Escopo?> = falha.asStateFlow()

    fun repositorio(escopo: Escopo): RepositorioColecao = RepositorioVigiado(dependencias.repositorio(escopo)) { erro ->
        Log.e("Montagens", "A coleção $escopo não pôde ser lida.", erro)
        falha.value = escopo
    }

    fun tentarDeNovo() = recomecar()

    private fun recomecar() {
        salvo[CHAVE_REINICIOS] = reinicios.value + 1
        falha.value = null
    }

    fun entrarNaDemonstracao() = trocar { dependencias.entrarNaDemonstracao() }

    fun reiniciarDemonstracao() = trocar {
        val resultado = dependencias.reiniciarDemonstracao()
        if (resultado !is ResultadoImportacao.Falhou) {
            recomecar()
            avisos.mostrar(R.string.demo_reiniciada)
        }
        resultado
    }

    fun sairDaDemonstracao() {
        avisos.fechar()
        dependencias.sairDaDemonstracao()
    }

    private fun trocar(acao: suspend () -> ResultadoImportacao) {
        if (!emAndamento.compareAndSet(expect = false, update = true)) return
        avisos.fechar()
        viewModelScope.launch {
            try {
                val resultado = withContext(NonCancellable) { acao() }
                if (resultado is ResultadoImportacao.Falhou) avisos.mostrar(R.string.demo_falhou)
            } finally {
                emAndamento.value = false
            }
        }
    }

    private companion object {
        const val CHAVE_REINICIOS = "reinicios"
    }
}

/**
 * A mesma coleção, mas uma falha de leitura chega a [aoFalhar] em vez de encerrar o aplicativo por uma exceção em cada
 * tela. O fluxo fica parado até as telas recomeçarem.
 */
private class RepositorioVigiado(
    original: RepositorioColecao,
    private val aoFalhar: (Throwable) -> Unit,
) : RepositorioColecao by original {
    override val foto = original.foto.vigiado()
    override val preferencias = original.preferencias.vigiado()

    private fun <T> Flow<T>.vigiado(): Flow<T> = catch { erro ->
        aoFalhar(erro)
        awaitCancellation()
    }
}
