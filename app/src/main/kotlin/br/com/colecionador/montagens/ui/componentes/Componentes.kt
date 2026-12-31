package br.com.colecionador.montagens.ui.componentes

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.CorInfo
import br.com.colecionador.montagens.ui.icones.Icones

/** Ícone clicável de 48 dp. A [descricao] é obrigatória porque o desenho sozinho não é lido. */
@Composable
fun BotaoDeIcone(
    icone: ImageVector,
    descricao: String,
    aoTocar: () -> Unit,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
) {
    IconButton(onClick = aoTocar, modifier = modifier.size(48.dp), enabled = habilitado) {
        Icon(icone, contentDescription = descricao)
    }
}

/** Título de seção, marcado como cabeçalho para a navegação do TalkBack. */
@Composable
fun TituloDeSecao(texto: String, modifier: Modifier = Modifier) {
    Text(texto, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

enum class Tom { NEUTRO, POSITIVO, ATENCAO }

/** Estado curto com ícone e texto, como Protegida ou Estimativa. Nunca depende só da cor. */
@Composable
fun Etiqueta(texto: String, icone: ImageVector?, modifier: Modifier = Modifier, tom: Tom = Tom.NEUTRO) {
    val esquema = MaterialTheme.colorScheme
    val (fundo, frente) = when (tom) {
        Tom.NEUTRO -> esquema.surfaceContainerHighest to esquema.onSurface
        Tom.POSITIVO -> esquema.primaryContainer to esquema.onPrimaryContainer
        Tom.ATENCAO -> esquema.tertiaryContainer to esquema.onTertiaryContainer
    }
    Surface(modifier, shape = MaterialTheme.shapes.small, color = fundo, contentColor = frente) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icone != null) Icon(icone, contentDescription = null, Modifier.size(16.dp))
            Text(texto, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Mensagem dentro do conteúdo, com ação opcional. Use [anunciar] quando ela surge por causa de um toque. */
@Composable
fun Recado(
    texto: String,
    modifier: Modifier = Modifier,
    icone: ImageVector = Icones.Aviso,
    tom: Tom = Tom.NEUTRO,
    anunciar: Boolean = false,
    acao: (@Composable () -> Unit)? = null,
) {
    val esquema = MaterialTheme.colorScheme
    val (fundo, frente) = when (tom) {
        Tom.NEUTRO -> esquema.surfaceContainer to esquema.onSurface
        Tom.POSITIVO -> esquema.primaryContainer to esquema.onPrimaryContainer
        Tom.ATENCAO -> esquema.tertiaryContainer to esquema.onTertiaryContainer
    }
    Surface(
        modifier.fillMaxWidth().semantics { if (anunciar) liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        color = fundo,
        contentColor = frente,
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icone, contentDescription = null, Modifier.size(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(texto, style = MaterialTheme.typography.bodyMedium)
                acao?.invoke()
            }
        }
    }
}

/** Tela ou painel sem conteúdo, com explicação e próximas ações. */
@Composable
fun EstadoVazio(
    icone: ImageVector,
    titulo: String,
    texto: String?,
    modifier: Modifier = Modifier,
    acoes: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icone, contentDescription = null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(titulo, Modifier.semantics { heading() }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        if (texto != null) {
            Text(
                texto,
                Modifier.widthIn(max = 480.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            Modifier.widthIn(max = 360.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = acoes,
        )
    }
}

/** Busca ou filtro sem resultado. Limpa primeiro os filtros, para que a pessoa não perca o que digitou. */
@Composable
fun NadaEncontrado(texto: String, aoLimparFiltros: (() -> Unit)?, aoLimparBusca: () -> Unit) {
    EstadoVazio(Icones.Busca, stringResource(R.string.sem_resultado), texto) {
        Button(aoLimparFiltros ?: aoLimparBusca, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(if (aoLimparFiltros != null) R.string.limpar_filtros else R.string.limpar_busca))
        }
    }
}

/** Busca de uma linha. Limpar aparece só quando há texto. */
@Composable
fun CampoDeBusca(
    valor: String,
    aoMudar: (String) -> Unit,
    rotulo: String,
    modifier: Modifier = Modifier,
) {
    val teclado = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = valor,
        onValueChange = aoMudar,
        modifier = modifier.fillMaxWidth(),
        label = { Text(rotulo) },
        singleLine = true,
        leadingIcon = { Icon(Icones.Busca, contentDescription = null) },
        trailingIcon = if (valor.isEmpty()) null else {
            { BotaoDeIcone(Icones.Fechar, stringResource(R.string.limpar_busca), { aoMudar("") }) }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { teclado?.hide() }),
    )
}

/** Amostra com borda, para que cores claras apareçam no fundo claro. O xadrez marca as transparentes. */
@Composable
fun AmostraDeCor(cor: CorInfo?, modifier: Modifier = Modifier, tamanho: Dp = 24.dp) {
    val borda = MaterialTheme.colorScheme.outline
    val claro = Color.White
    val preenchimento = cor?.let { Color(0xFF000000 or it.rgb.toLong(16)) }
    Canvas(modifier.size(tamanho)) {
        val canto = CornerRadius(5.dp.toPx())
        val espessura = 1.dp.toPx()
        when {
            preenchimento == null -> drawLine(borda, Offset(0f, size.height), Offset(size.width, 0f), espessura)
            cor.transparente -> {
                drawRoundRect(claro, cornerRadius = canto)
                val lado = size.minDimension / 4
                for (linha in 0 until 4) for (coluna in 0 until 4) {
                    if ((linha + coluna) % 2 == 0) {
                        drawRect(Color(0xFFBDBDBD), Offset(coluna * lado, linha * lado), Size(lado, lado))
                    }
                }
                drawRoundRect(preenchimento.copy(alpha = 0.6f), cornerRadius = canto)
            }
            else -> drawRoundRect(preenchimento, cornerRadius = canto)
        }
        drawRoundRect(borda, cornerRadius = canto, style = Stroke(espessura))
    }
}

/** Desenho genérico do formato, escolhido pela categoria da fonte. Serve de pista enquanto não há imagem. */
@Composable
fun IconeDeForma(categoriaId: Int?, modifier: Modifier = Modifier) {
    val icone = when (categoriaId) {
        5, 6, 7, 11, 16, 23, 34 -> Icones.FormaBloco
        9, 14, 49 -> Icones.FormaPlaca
        15, 19 -> Icones.FormaLisa
        3, 37 -> Icones.FormaInclinada
        20, 21, 67 -> Icones.FormaRedonda
        8, 12, 22, 26, 45, 46, 51, 52, 53, 54, 55 -> Icones.FormaTechnic
        28, 76 -> Icones.FormaPlanta
        13, 27, 59, 60, 61, 65, 70, 71, 73 -> Icones.Figura
        else -> Icones.FormaOutra
    }
    Icon(icone, contentDescription = null, modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Superfície clicável de uma linha de lista, destacada quando é a selecionada no modo lado a lado. */
@Composable
fun CartaoDeLista(
    aoTocar: () -> Unit,
    selecionado: Boolean,
    modifier: Modifier = Modifier,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    val esquema = MaterialTheme.colorScheme
    Surface(
        onClick = aoTocar,
        modifier = modifier.fillMaxWidth().semantics { if (selecionado) selected = true },
        shape = MaterialTheme.shapes.medium,
        color = if (selecionado) esquema.primaryContainer else esquema.surfaceContainerLowest,
        contentColor = if (selecionado) esquema.onPrimaryContainer else esquema.onSurface,
        border = BorderStroke(if (selecionado) 2.dp else 1.dp, if (selecionado) esquema.primary else esquema.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = conteudo)
    }
}

/** Filtro de ligar e desligar. A marca de conferido acompanha a cor para não depender dela. */
@Composable
fun Opcao(@StringRes rotulo: Int, ligada: Boolean, aoTocar: () -> Unit) {
    FilterChip(
        selected = ligada,
        onClick = aoTocar,
        label = { Text(stringResource(rotulo)) },
        modifier = Modifier.heightIn(min = 48.dp),
        leadingIcon = if (ligada) {
            { Icon(Icones.Conferir, contentDescription = null, Modifier.size(18.dp)) }
        } else {
            null
        },
    )
}

/** Linha inteira clicável com interruptor. O estado é lido junto com o título. */
@Composable
fun LinhaDeEscolha(titulo: String, texto: String?, ligada: Boolean, aoMudar: (Boolean) -> Unit, habilitada: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(ligada, enabled = habilitada, role = Role.Switch, onValueChange = aoMudar)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall)
            if (texto != null) {
                Text(
                    texto,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(ligada, onCheckedChange = null, enabled = habilitada)
    }
}
