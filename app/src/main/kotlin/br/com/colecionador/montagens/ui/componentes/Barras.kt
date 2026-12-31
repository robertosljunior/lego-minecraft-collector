package br.com.colecionador.montagens.ui.componentes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.ui.icones.Icones

/**
 * Cabeçalho de tela que cresce com a fonte. A barra superior do Material tem altura fixa e corta títulos longos a 200%.
 */
@Composable
fun BarraDeTitulo(
    titulo: String,
    modifier: Modifier = Modifier,
    aoVoltar: (() -> Unit)? = null,
    acoes: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (aoVoltar == null) 16.dp else 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (aoVoltar != null) BotaoDeIcone(Icones.Voltar, stringResource(R.string.voltar), aoVoltar)
        Text(
            titulo,
            Modifier.weight(1f).padding(vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        acoes()
    }
}
