package br.com.colecionador.montagens.ui.componentes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.texto.formatarNumero
import br.com.colecionador.montagens.ui.icones.Icones

private const val TAMANHO_DO_LOCAL = 60
private const val SUGESTOES_DE_LOCAL = 6

/**
 * Quantidade por botões ou digitada. Zero aparece como campo vazio e fica fora de qualquer [faixa] aceita. A largura do
 * campo é fixa: com peso, a janela de um diálogo nunca terminava de se medir.
 */
@Composable
fun SeletorDeQuantidade(
    valor: Int,
    aoMudar: (Int) -> Unit,
    faixa: IntRange,
    @StringRes rotulo: Int,
    modifier: Modifier = Modifier,
) {
    val teclado = LocalSoftwareKeyboardController.current
    val nome = stringResource(rotulo)
    // O foco do leitor de tela fica no botão, então é ele que informa o novo valor a cada toque.
    val atual = Modifier.size(48.dp).semantics { stateDescription = formatarNumero(valor.toLong()) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedIconButton({ aoMudar((valor - 1).coerceIn(faixa)) }, atual, enabled = valor > faixa.first) {
                Icon(Icones.Menos, stringResource(R.string.diminuir))
            }
            OutlinedTextField(
                value = if (valor == 0) "" else valor.toString(),
                onValueChange = { digitado -> aoMudar(digitado.filter { it in '0'..'9' }.take(7).toIntOrNull() ?: 0) },
                modifier = Modifier.width(112.dp).semantics { contentDescription = nome },
                textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                isError = valor !in faixa,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { teclado?.hide() }),
            )
            OutlinedIconButton({ aoMudar((valor + 1).coerceIn(faixa)) }, atual, enabled = valor < faixa.last) {
                Icon(Icones.Adicionar, stringResource(R.string.aumentar))
            }
        }
        if (valor !in faixa) {
            Text(
                stringResource(
                    R.string.faixa_de_quantidade,
                    formatarNumero(faixa.first.toLong()),
                    formatarNumero(faixa.last.toLong()),
                ),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Local em texto livre, com atalhos para os lugares já usados e alguns nomes comuns. */
@Composable
fun CampoDeLocal(valor: String, aoMudar: (String) -> Unit, usados: List<String>, modifier: Modifier = Modifier) {
    val teclado = LocalSoftwareKeyboardController.current
    val comuns = listOf(R.string.sugestao_caixa_azul, R.string.sugestao_estante, R.string.sugestao_gaveta, R.string.sugestao_armario)
        .map { stringResource(it) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = valor,
            onValueChange = { aoMudar(it.take(TAMANHO_DO_LOCAL)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.local_exemplo)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { teclado?.hide() }),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (sugestao in (usados + comuns).distinctBy { it.lowercase() }.take(SUGESTOES_DE_LOCAL)) {
                FilterChip(
                    selected = sugestao == valor.trim(),
                    onClick = { aoMudar(sugestao) },
                    label = { Text(sugestao) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

/** Pergunta antes de uma ação que tira algo da conta ou muda a coleção. */
@Composable
fun Confirmacao(
    titulo: String,
    texto: String,
    @StringRes confirmar: Int,
    aoConfirmar: () -> Unit,
    aoCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = aoCancelar,
        title = { Text(titulo) },
        text = { Text(texto) },
        confirmButton = { Button(aoConfirmar) { Text(stringResource(confirmar)) } },
        dismissButton = { TextButton(aoCancelar) { Text(stringResource(R.string.cancelar)) } },
    )
}

/** Escolha entre alternativas, cada uma com rótulo e explicação. */
@Composable
fun <T> EscolhaUnica(opcoes: List<Triple<T, Int, Int?>>, escolhida: T, aoEscolher: (T) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.selectableGroup()) {
        for ((valor, rotulo, explicacao) in opcoes) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(valor == escolhida, role = Role.RadioButton) { aoEscolher(valor) }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(valor == escolhida, onClick = null)
                Column {
                    Text(stringResource(rotulo), style = MaterialTheme.typography.titleSmall)
                    if (explicacao != null) {
                        Text(
                            stringResource(explicacao),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
