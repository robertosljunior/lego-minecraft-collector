package br.com.colecionador.montagens.ui.componentes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

private val LARGURA_LADO_A_LADO = 720.dp

/**
 * Lista e detalhe lado a lado quando a largura útil comporta os dois; do contrário, um por vez. Letras grandes pedem
 * mais espaço, então o limite cresce junto com a fonte. Quem chama guarda a rolagem da lista, que pode sair da tela.
 *
 * O detalhe é o mesmo conteúdo nos dois arranjos, para que aba, rolagem e texto digitado sobrevivam a um giro que
 * troca um pelo outro. [chaveDoDetalhe] diz qual item está aberto, ou `null`; outro item começa do zero.
 */
@Composable
fun ListaEDetalhe(
    chaveDoDetalhe: String?,
    aoFecharDetalhe: () -> Unit,
    lista: @Composable () -> Unit,
    detalhe: @Composable (ladoALado: Boolean) -> Unit,
    semSelecao: @Composable () -> Unit,
) {
    val chave by rememberUpdatedState(chaveDoDetalhe)
    val conteudo by rememberUpdatedState(detalhe)
    val movel = remember { movableContentOf { ladoALado: Boolean -> key(chave) { conteudo(ladoALado) } } }
    val detalheAberto = chaveDoDetalhe != null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fonte = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
        if (maxWidth >= LARGURA_LADO_A_LADO * fonte) {
            val larguraDaLista = (maxWidth * 0.4f).coerceIn(340.dp, 480.dp)
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(larguraDaLista).fillMaxHeight()) { lista() }
                VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    if (detalheAberto) {
                        Box(Modifier.widthIn(max = 840.dp)) { movel(true) }
                    } else {
                        Box(Modifier.align(Alignment.Center)) { semSelecao() }
                    }
                }
            }
        } else if (detalheAberto) {
            BackHandler(onBack = aoFecharDetalhe)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 840.dp)) { movel(false) }
            }
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 840.dp)) { lista() }
            }
        }
    }
}
