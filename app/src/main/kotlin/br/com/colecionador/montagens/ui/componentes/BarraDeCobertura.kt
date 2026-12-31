package br.com.colecionador.montagens.ui.componentes

import androidx.annotation.PluralsRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import br.com.colecionador.core.Comparacao
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.ui.plural

/**
 * Proporção entre exatas, outras cores e faltantes no modo ativo. Cada parte tem textura própria, e a [legenda]
 * repete tudo em texto. Sem legenda, quem chama precisa mostrar os números ao lado, porque a barra não é lida pelo
 * TalkBack.
 */
@Composable
fun BarraDeCobertura(comparacao: Comparacao, modifier: Modifier = Modifier, legenda: Boolean = true) {
    val cores = CoresDaBarra(
        exatas = MaterialTheme.colorScheme.primary,
        outrasCores = MaterialTheme.colorScheme.tertiary,
        faltam = MaterialTheme.colorScheme.outline,
        fundo = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(if (legenda) 14.dp else 8.dp).clearAndSetSemantics {}) {
            desenharBarra(comparacao, cores)
        }
        if (legenda) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Item(R.plurals.barra_exatas, comparacao.exatas) { desenharExatas(cores) }
                if (comparacao.substituidas > 0L) {
                    Item(R.plurals.barra_outras_cores, comparacao.substituidas) { desenharOutrasCores(cores) }
                }
                if (comparacao.faltam > 0L) {
                    Item(R.plurals.barra_faltam, comparacao.faltam) { desenharFaltam(cores) }
                }
            }
        }
    }
}

private class CoresDaBarra(val exatas: Color, val outrasCores: Color, val faltam: Color, val fundo: Color)

@Composable
private fun Item(@PluralsRes plural: Int, quantidade: Long, amostra: DrawScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(12.dp).clipToBounds()) { amostra() }
        Text(
            plural(plural, quantidade),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private fun DrawScope.desenharBarra(comparacao: Comparacao, cores: CoresDaBarra) {
    val contorno = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(4.dp.toPx()))) }
    clipPath(contorno) {
        desenharFaltam(cores)
        if (comparacao.necessarias == 0L) return@clipPath
        val porUnidade = size.width / comparacao.necessarias
        // Um resultado incompleto sempre deixa um trecho visível de falta.
        val limite = if (comparacao.faltam > 0L) size.width - 3.dp.toPx() else size.width
        val fimExatas = (comparacao.exatas * porUnidade).coerceAtMost(limite)
        val fimAtendidas = (comparacao.atendidas * porUnidade).coerceAtMost(limite)
        clipRect(right = fimExatas) { desenharExatas(cores) }
        clipRect(left = fimExatas, right = fimAtendidas) { desenharOutrasCores(cores) }
    }
}

private fun DrawScope.desenharExatas(cores: CoresDaBarra) = drawRect(cores.exatas)

private fun DrawScope.desenharOutrasCores(cores: CoresDaBarra) {
    drawRect(cores.fundo)
    val passo = 5.dp.toPx()
    var x = -size.height
    while (x < size.width) {
        drawLine(cores.outrasCores, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 2.5f.dp.toPx())
        x += passo
    }
}

private fun DrawScope.desenharFaltam(cores: CoresDaBarra) {
    val borda = 1.dp.toPx()
    drawRect(cores.fundo)
    drawRoundRect(
        cores.faltam,
        topLeft = Offset(borda / 2, borda / 2),
        size = Size(size.width - borda, size.height - borda),
        cornerRadius = CornerRadius(4.dp.toPx()),
        style = Stroke(borda),
    )
}
