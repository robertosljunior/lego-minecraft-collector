package br.com.colecionador.montagens.ui.catalogo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.FotoColecao
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.texto.formatarData
import br.com.colecionador.montagens.ui.componentes.BarraDeTitulo
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao

/** Como contamos, de onde vêm os dados e o que fica no aparelho. */
@Composable
fun TelaFontes(repositorio: RepositorioColecao, aoVoltar: () -> Unit) {
    val foto by repositorio.foto.collectAsStateWithLifecycle(FotoColecao.VAZIA)
    val catalogo = foto.catalogo
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BarraDeTitulo(stringResource(R.string.menu_fontes), aoVoltar = aoVoltar)
            Topico(R.string.fontes_pecas_titulo, stringResource(R.string.fontes_pecas_texto))
            Topico(R.string.fontes_figuras_titulo, stringResource(R.string.fontes_figuras_texto))
            Topico(R.string.fontes_sobressalentes_titulo, stringResource(R.string.fontes_sobressalentes_texto))
            Topico(R.string.fontes_cores_titulo, stringResource(R.string.fontes_cores_texto))
            Topico(R.string.fontes_estimativa_titulo, stringResource(R.string.fontes_estimativa_texto))
            Topico(
                R.string.fontes_catalogo_titulo,
                if (catalogo == null) {
                    stringResource(R.string.fontes_sem_catalogo)
                } else {
                    stringResource(
                        R.string.fontes_catalogo_texto,
                        catalogo.fonte,
                        formatarData(catalogo.dataDaFonte),
                        catalogo.catalogId.take(12),
                    )
                },
            )
            Topico(R.string.fontes_privacidade_titulo, stringResource(R.string.fontes_privacidade_texto))
            Text(
                stringResource(R.string.fontes_vinculo),
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Topico(titulo: Int, texto: String) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TituloDeSecao(stringResource(titulo))
        Text(texto, style = MaterialTheme.typography.bodyLarge)
    }
}
