package br.com.colecionador.montagens.ui

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.CopiaInfo
import br.com.colecionador.montagens.dados.FotoColecao
import br.com.colecionador.montagens.dados.MotivoRecusa
import br.com.colecionador.montagens.dados.ResultadoEscrita
import br.com.colecionador.montagens.texto.formatarNumero
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

fun novaOperacao(): String = UUID.randomUUID().toString()

/** Texto no plural com a quantidade formatada como primeiro argumento. */
@Composable
fun plural(@PluralsRes id: Int, quantidade: Long, vararg outros: Any): String =
    pluralStringResource(id, quantidade.paraPlural(), formatarNumero(quantidade), *outros)

/** O português trata zero como singular ("0 peça") nas regras do Android. Aqui ele segue o plural, como se fala. */
fun Long.paraPlural(): Int = if (this == 1L) 1 else 2

/** Como a tela chama uma origem: o lugar e, se for uma cópia, de qual conjunto. */
data class RotuloDeOrigem(val local: String, val setNum: String?, val numeroDaCopia: Int?)

fun FotoColecao.rotulosDasOrigens(): Map<String, RotuloDeOrigem> =
    copias.associate { it.id to it.rotulo() } + lotes.associate { it.id to RotuloDeOrigem(it.localizacao, null, null) }

fun CopiaInfo.rotulo() = RotuloDeOrigem(localizacao, conjunto.setNum, numero.takeIf { totalDoConjunto > 1 })

@Composable
fun RotuloDeOrigem?.texto(): String {
    val local = this?.local?.ifBlank { null } ?: stringResource(R.string.sem_local)
    return when {
        this?.setNum == null -> stringResource(R.string.origem_avulsa, local)
        numeroDaCopia == null -> stringResource(R.string.origem_copia, local, setNum)
        else -> stringResource(R.string.origem_copia_numerada, local, setNum, numeroDaCopia)
    }
}

/** Lugares já usados na coleção, dos mais frequentes para os menos. */
fun FotoColecao.locais(): List<String> = (copias.map { it.localizacao } + lotes.map { it.localizacao })
    .filter { it.isNotBlank() }
    .groupingBy { it }.eachCount().entries
    .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    .map { it.key }

/**
 * Campo de formulário que sobrevive ao fim do processo. A tela lê [valor], que muda no mesmo instante do toque, e os
 * cálculos seguem [fluxo]. Um campo de texto ligado direto a um fluxo perde letras quando se digita rápido.
 */
class CampoSalvo<T : Any>(private val salvo: SavedStateHandle, private val chave: String, inicial: T) {
    val fluxo: StateFlow<T> = salvo.getStateFlow(chave, inicial)

    var valor: T by mutableStateOf(fluxo.value)
        private set

    fun mudar(novo: T) {
        valor = novo
        salvo[chave] = novo
    }
}

/** Base dos ViewModels que gravam. Uma gravação por vez: um toque repetido enquanto grava é ignorado. */
abstract class ModeloComGravacao(protected val avisos: Avisos) : ViewModel() {
    private val emAndamento = MutableStateFlow(false)
    val gravando: StateFlow<Boolean> = emAndamento.asStateFlow()

    /** A gravação termina mesmo que a pessoa saia da tela logo depois do toque. */
    protected fun gravar(
        @StringRes sucesso: Int? = null,
        desfazer: (suspend () -> ResultadoEscrita)? = null,
        aoGravar: () -> Unit = {},
        operacao: suspend () -> ResultadoEscrita,
    ) {
        if (!emAndamento.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                when (val resultado = withContext(NonCancellable) { operacao() }) {
                    ResultadoEscrita.Gravado, ResultadoEscrita.JaGravado -> {
                        aoGravar()
                        if (sucesso != null) avisos.mostrar(sucesso, desfazer = desfazer)
                    }
                    is ResultadoEscrita.Recusado -> avisos.mostrar(resultado.motivo.mensagem)
                }
            } finally {
                emAndamento.value = false
            }
        }
    }
}

@get:StringRes
val MotivoRecusa.mensagem: Int
    get() = when (this) {
        MotivoRecusa.NAO_ENCONTRADO -> R.string.recusa_nao_encontrado
        MotivoRecusa.QUANTIDADE_INVALIDA -> R.string.recusa_quantidade
        MotivoRecusa.SALDO_INSUFICIENTE -> R.string.recusa_saldo
        MotivoRecusa.DEVOLUCAO_MAIOR_QUE_PERDA -> R.string.recusa_devolucao
        MotivoRecusa.JA_ESTORNADA -> R.string.recusa_ja_estornada
        MotivoRecusa.SEM_ESPACO -> R.string.recusa_sem_espaco
        MotivoRecusa.FALHA_DE_GRAVACAO -> R.string.recusa_falha
    }

/**
 * Avisos na base da tela. Pertencem à sessão, e não a cada tela, para que Desfazer continue ao alcance depois de girar
 * o aparelho ou trocar de destino. O mais novo substitui o anterior.
 */
class Avisos(private val recursos: Resources, private val escopo: CoroutineScope) {
    val host = SnackbarHostState()

    fun mostrar(@StringRes texto: Int, desfazer: (suspend () -> ResultadoEscrita)? = null) =
        mostrar(recursos.getString(texto), desfazer)

    fun mostrarQuantidade(@PluralsRes texto: Int, quantidade: Long) =
        mostrar(recursos.getQuantityString(texto, quantidade.paraPlural(), formatarNumero(quantidade)), null)

    private fun mostrar(texto: String, desfazer: (suspend () -> ResultadoEscrita)?) {
        escopo.launch {
            fechar()
            val resposta = host.showSnackbar(
                message = texto,
                actionLabel = desfazer?.let { recursos.getString(R.string.desfazer) },
                duration = if (desfazer == null) SnackbarDuration.Short else SnackbarDuration.Long,
            )
            if (desfazer == null || resposta != SnackbarResult.ActionPerformed) return@launch
            val resultado = desfazer()
            if (resultado is ResultadoEscrita.Recusado) mostrar(resultado.motivo.mensagem, desfazer)
        }
    }

    fun fechar() {
        host.currentSnackbarData?.dismiss()
    }
}

val LocalAvisos = staticCompositionLocalOf<Avisos> { error("Sem avisos nesta árvore.") }
