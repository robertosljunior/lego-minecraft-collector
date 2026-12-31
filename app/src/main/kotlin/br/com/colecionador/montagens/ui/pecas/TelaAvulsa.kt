package br.com.colecionador.montagens.ui.pecas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.CorInfo
import br.com.colecionador.montagens.ui.LinhaDeItem
import br.com.colecionador.montagens.ui.codigos
import br.com.colecionador.montagens.ui.componentes.AmostraDeCor
import br.com.colecionador.montagens.ui.componentes.BarraDeTitulo
import br.com.colecionador.montagens.ui.componentes.CampoDeBusca
import br.com.colecionador.montagens.ui.componentes.CampoDeLocal
import br.com.colecionador.montagens.ui.componentes.CartaoDeLista
import br.com.colecionador.montagens.ui.componentes.EstadoVazio
import br.com.colecionador.montagens.ui.componentes.IconeDeForma
import br.com.colecionador.montagens.ui.componentes.LinhaDeEscolha
import br.com.colecionador.montagens.ui.componentes.Opcao
import br.com.colecionador.montagens.ui.componentes.Recado
import br.com.colecionador.montagens.ui.componentes.SeletorDeQuantidade
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao
import br.com.colecionador.montagens.ui.icones.Icones

/** Cadastro e edição de unidades que não pertencem a nenhuma cópia registrada. */
@Composable
fun TelaAvulsa(modelo: AvulsaViewModel, aoVoltar: () -> Unit, aoImportar: (() -> Unit)?) {
    val estado by modelo.estado.collectAsStateWithLifecycle()
    LaunchedEffect(modelo.concluido) { if (modelo.concluido) aoVoltar() }
    if (estado.carregando) return
    val rolagemDaBusca = rememberLazyListState()
    val podeTrocar = estado.escolhido != null && !modelo.editando && !modelo.itemVeioPronto
    BackHandler(enabled = podeTrocar, onBack = modelo::trocarItem)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 840.dp).fillMaxSize()) {
            BarraDeTitulo(
                stringResource(if (modelo.editando) R.string.editar_avulsa else R.string.cadastrar_avulsa),
                aoVoltar = { if (podeTrocar) modelo.trocarItem() else aoVoltar() },
            )
            when {
                !estado.temCatalogo && !modelo.editando -> SemCatalogo(aoImportar)
                estado.escolhido == null -> LazyColumn(
                    state = rolagemDaBusca,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "busca") { BuscaDeItem(modelo) }
                    if (estado.encontrados.isEmpty()) {
                        item(key = "nada") { Text(stringResource(R.string.sem_resultado), style = MaterialTheme.typography.bodyLarge) }
                    }
                    items(estado.encontrados, key = { it.codigo }) { encontrado ->
                        CartaoDeLista({ modelo.escolher(encontrado) }, selecionado = false) { NomeSemCor(encontrado) }
                    }
                    if (estado.haMais) {
                        item(key = "mais") {
                            Text(
                                stringResource(R.string.mais_resultados, AvulsaViewModel.MAXIMO_DE_RESULTADOS),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                else -> DadosDoLote(estado, modelo)
            }
        }
    }
}

@Composable
private fun SemCatalogo(aoImportar: (() -> Unit)?) {
    EstadoVazio(Icones.Importar, stringResource(R.string.sem_catalogo), stringResource(R.string.sem_catalogo_texto)) {
        if (aoImportar != null) {
            Button(aoImportar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.importar_catalogo)) }
        }
    }
}

@Composable
private fun BuscaDeItem(modelo: AvulsaViewModel) {
    val figura = modelo.figura.valor
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Recado(stringResource(R.string.avulsa_aviso))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Opcao(R.string.avulsa_tipo_peca, !figura) { modelo.mudarTipo(false) }
            Opcao(R.string.avulsa_tipo_figura, figura) { modelo.mudarTipo(true) }
        }
        TituloDeSecao(stringResource(if (figura) R.string.escolha_a_figura else R.string.escolha_a_peca))
        CampoDeBusca(modelo.consulta.valor, modelo.consulta::mudar, stringResource(R.string.buscar_peca))
    }
}

/** Na busca a cor ainda não foi escolhida, então a linha mostra só formato, nome e código. */
@Composable
private fun NomeSemCor(encontrado: Encontrado) {
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconeDeForma(encontrado.descrito.categoriaId)
        Column {
            Text(encontrado.descrito.nome ?: stringResource(R.string.peca_sem_descricao), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.codigo, encontrado.codigo), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DadosDoLote(estado: EstadoAvulsa, modelo: AvulsaViewModel) {
    val escolhido = estado.escolhido ?: return
    val gravando by modelo.gravando.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (estado.faltaCor) {
            Column {
                Text(escolhido.nome ?: stringResource(R.string.peca_sem_descricao), style = MaterialTheme.typography.titleMedium)
                BotaoTrocar { modelo.trocarItem() }
            }
            EscolhaDeCor(estado, modelo)
            return@Column
        }
        Column {
            LinhaDeItem(escolhido)
            if (!modelo.editando) BotaoTrocar { modelo.trocarItem() }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TituloDeSecao(stringResource(R.string.quantas_unidades))
            SeletorDeQuantidade(
                modelo.quantidade.valor,
                { modelo.preencher(modelo.quantidade, it) },
                AvulsaViewModel.FAIXA_DE_LOTE,
                R.string.quantidade,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TituloDeSecao(stringResource(R.string.onde_fica))
            CampoDeLocal(modelo.local.valor, { modelo.preencher(modelo.local, it) }, estado.locais)
        }
        LinhaDeEscolha(
            titulo = stringResource(R.string.ja_conferi),
            texto = null,
            ligada = modelo.conferido.valor,
            aoMudar = { modelo.preencher(modelo.conferido, it) },
        )
        if (!modelo.editando) Recado(stringResource(R.string.avulsa_aviso))
        Button(
            modelo::salvar,
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            enabled = !gravando && !modelo.concluido && modelo.quantidade.valor in AvulsaViewModel.FAIXA_DE_LOTE,
        ) { Text(stringResource(if (gravando) R.string.salvando else R.string.salvar)) }
    }
}

@Composable
private fun BotaoTrocar(aoTocar: () -> Unit) {
    TextButton(aoTocar, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(end = 12.dp)) {
        Text(stringResource(R.string.trocar))
    }
}

@Composable
private fun EscolhaDeCor(estado: EstadoAvulsa, modelo: AvulsaViewModel) {
    var todas by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TituloDeSecao(stringResource(R.string.escolha_a_cor))
        Cores(estado.coresConhecidas, modelo)
        if (todas || estado.coresConhecidas.isEmpty()) {
            Cores(estado.outrasCores, modelo)
        } else if (estado.outrasCores.isNotEmpty()) {
            TextButton({ todas = true }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.outra_cor)) }
        }
    }
}

@Composable
private fun Cores(cores: List<CorInfo>, modelo: AvulsaViewModel) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (cor in cores) {
            FilterChip(
                selected = false,
                onClick = { modelo.escolherCor(cor.id) },
                label = { Text(cor.nome.exibido) },
                modifier = Modifier.heightIn(min = 48.dp),
                leadingIcon = { AmostraDeCor(cor, tamanho = 20.dp) },
            )
        }
    }
}
