package br.com.colecionador.montagens.ui.catalogo

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.CatalogoAtivo
import br.com.colecionador.montagens.dados.FonteDePacote
import br.com.colecionador.montagens.dados.PreviaDeImportacao
import br.com.colecionador.montagens.texto.formatarData
import br.com.colecionador.montagens.ui.LocalAvisos
import br.com.colecionador.montagens.ui.componentes.BarraDeTitulo
import br.com.colecionador.montagens.ui.componentes.EstadoVazio
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.mensagem
import br.com.colecionador.montagens.ui.plural
import java.io.FileNotFoundException

/** Os aplicativos de arquivos divergem sobre o tipo de um .json, então o leitor é quem decide se ele serve. */
private val TIPOS_ACEITOS = arrayOf("application/json", "text/*", "application/octet-stream")

@Composable
fun TelaImportar(modelo: ImportarViewModel, aoVoltar: () -> Unit, aoAdicionar: () -> Unit) {
    val etapa by modelo.etapa.collectAsStateWithLifecycle()
    val emUso by modelo.emUso.collectAsStateWithLifecycle()
    val conteudo = LocalContext.current.applicationContext.contentResolver
    val seletor = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { endereco ->
        if (endereco != null) {
            modelo.conferir(FonteDePacote { conteudo.openInputStream(endereco) ?: throw FileNotFoundException() })
        }
    }
    val avisos = LocalAvisos.current
    val escolher = {
        try {
            seletor.launch(TIPOS_ACEITOS)
        } catch (_: ActivityNotFoundException) {
            avisos.mostrar(R.string.sem_app_de_arquivos)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState())) {
            BarraDeTitulo(stringResource(R.string.importar_catalogo), aoVoltar = aoVoltar)
            // A região viva fica sempre na tela, para que o leitor anuncie cada troca de etapa.
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                when (val agora = etapa) {
                    EtapaDeImportar.Inicio -> Instrucoes(emUso, escolher)
                    EtapaDeImportar.Conferindo -> Espera(R.string.conferindo_arquivo)
                    EtapaDeImportar.Gravando -> Espera(R.string.gravando_catalogo)
                    is EtapaDeImportar.Previa -> Previa(agora.previa, modelo::confirmar, escolher)
                    is EtapaDeImportar.Pronto -> EstadoVazio(
                        Icones.Conferir,
                        stringResource(R.string.importado),
                        plural(R.plurals.importado_texto, agora.conjuntos.toLong()),
                    ) {
                        Botao(R.string.adicionar_conjunto, aoAdicionar)
                        TextButton(aoVoltar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.voltar)) }
                    }
                    EtapaDeImportar.SemMudanca -> EstadoVazio(
                        Icones.Conferir,
                        stringResource(R.string.importado_igual),
                        stringResource(R.string.importado_igual_texto),
                    ) { Botao(R.string.voltar, aoVoltar) }
                    is EtapaDeImportar.Recusado -> Recusa(agora.mensagem, escolher)
                    EtapaDeImportar.SemLeitura -> Recusa(stringResource(R.string.importar_falha_leitura), escolher)
                    is EtapaDeImportar.NaoGravou -> Recusa(stringResource(agora.motivo.mensagem), escolher)
                }
            }
        }
    }
}

@Composable
private fun Instrucoes(emUso: CatalogoAtivo?, aoEscolher: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.importar_texto), style = MaterialTheme.typography.bodyLarge)
        listOf(R.string.importar_passo_1, R.string.importar_passo_2, R.string.importar_passo_3).forEachIndexed { i, passo ->
            Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(passo), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (emUso != null) {
            Text(
                stringResource(
                    R.string.catalogo_atual,
                    plural(R.plurals.conjuntos, emUso.conjuntos.size.toLong()),
                    formatarData(emUso.dataDaFonte),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Botao(R.string.escolher_arquivo, aoEscolher)
    }
}

@Composable
private fun Espera(texto: Int) {
    Row(
        Modifier.fillMaxWidth().padding(24.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator()
        Text(stringResource(texto), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Previa(previa: PreviaDeImportacao, aoConfirmar: () -> Unit, aoEscolher: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TituloDeSecao(stringResource(R.string.importar_previa))
        Text(plural(R.plurals.previa_total, previa.totalDeConjuntos.toLong()), style = MaterialTheme.typography.bodyLarge)
        Lista(R.string.previa_novos, previa.novos)
        Lista(R.string.previa_revisados, previa.revisados)
        Lista(R.string.previa_ausentes, previa.ausentes)
        Text(stringResource(R.string.previa_colecao), style = MaterialTheme.typography.bodyLarge)
        if (previa.copiasEmRevisaoAnterior > 0) {
            Text(
                plural(R.plurals.previa_copias_antigas, previa.copiasEmRevisaoAnterior.toLong()),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Botao(R.string.trocar_catalogo, aoConfirmar)
        OutlinedButton(aoEscolher, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.escolher_outro)) }
    }
}

/** Mostra os primeiros códigos e quantos ficaram de fora, para que um catálogo grande caiba na tela. */
@Composable
private fun Lista(rotulo: Int, codigos: List<String>) {
    if (codigos.isEmpty()) return
    val visiveis = codigos.take(CODIGOS_VISIVEIS).joinToString(", ")
    val resto = codigos.size - CODIGOS_VISIVEIS
    val texto = if (resto <= 0) visiveis else stringResource(R.string.duas_partes, visiveis, plural(R.plurals.mais_conjuntos, resto.toLong()))
    Text(stringResource(rotulo, texto), style = MaterialTheme.typography.bodyLarge)
}

private const val CODIGOS_VISIVEIS = 12

@Composable
private fun Recusa(mensagem: String, aoEscolher: () -> Unit) {
    EstadoVazio(Icones.Aviso, stringResource(R.string.importar_recusado), mensagem) {
        Text(
            stringResource(R.string.importar_preservado),
            Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
        Botao(R.string.escolher_outro, aoEscolher)
    }
}

@Composable
private fun Botao(rotulo: Int, aoTocar: () -> Unit) {
    Button(aoTocar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(rotulo)) }
}
