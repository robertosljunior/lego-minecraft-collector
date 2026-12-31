package br.com.colecionador.montagens.ui.adicionar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.ConjuntoInfo
import br.com.colecionador.montagens.dados.PedidoDeCopias
import br.com.colecionador.montagens.ui.colecao.conteudoEmTexto
import br.com.colecionador.montagens.ui.componentes.BarraDeTitulo
import br.com.colecionador.montagens.ui.componentes.CampoDeBusca
import br.com.colecionador.montagens.ui.componentes.CampoDeLocal
import br.com.colecionador.montagens.ui.componentes.CartaoDeLista
import br.com.colecionador.montagens.ui.componentes.EscolhaUnica
import br.com.colecionador.montagens.ui.componentes.EstadoVazio
import br.com.colecionador.montagens.ui.componentes.LinhaDeEscolha
import br.com.colecionador.montagens.ui.componentes.ListaEDetalhe
import br.com.colecionador.montagens.ui.componentes.Recado
import br.com.colecionador.montagens.ui.componentes.SeletorDeQuantidade
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao
import br.com.colecionador.montagens.ui.componentes.Tom
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.plural

@Composable
fun TelaAdicionar(modelo: AdicionarViewModel, aoVoltar: () -> Unit, aoImportar: () -> Unit, aoSairDaDemonstracao: (() -> Unit)?) {
    val estado by modelo.estado.collectAsStateWithLifecycle()
    val rolagem = rememberLazyListState()
    LaunchedEffect(modelo.concluido) { if (modelo.concluido) aoVoltar() }
    if (estado.carregando) return
    ListaEDetalhe(
        chaveDoDetalhe = estado.escolhido?.setNum,
        aoFecharDetalhe = { modelo.escolher(null) },
        lista = { BuscaDeConjunto(estado, rolagem, modelo, aoVoltar, aoImportar, aoSairDaDemonstracao) },
        detalhe = { ladoALado -> estado.escolhido?.let { DadosDasCopias(it, estado, modelo, ladoALado) } },
        semSelecao = {
            EstadoVazio(Icones.Busca, stringResource(R.string.escolha_um_alvo), stringResource(R.string.adicionar_busca_ajuda))
        },
    )
}

@Composable
private fun BuscaDeConjunto(
    estado: EstadoAdicionar,
    rolagem: LazyListState,
    modelo: AdicionarViewModel,
    aoVoltar: () -> Unit,
    aoImportar: () -> Unit,
    aoSairDaDemonstracao: (() -> Unit)?,
) {
    LazyColumn(
        state = rolagem,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "titulo") { BarraDeTitulo(stringResource(R.string.adicionar_conjunto), aoVoltar = aoVoltar) }
        if (!estado.temCatalogo) {
            item(key = "sem-catalogo") {
                EstadoVazio(Icones.Importar, stringResource(R.string.sem_catalogo), stringResource(R.string.sem_catalogo_texto)) {
                    Button(aoImportar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.importar_catalogo))
                    }
                }
            }
            return@LazyColumn
        }
        item(key = "busca") {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoDeBusca(modelo.consulta.valor, modelo.consulta::mudar, stringResource(R.string.adicionar_busca))
                Text(
                    stringResource(R.string.adicionar_busca_ajuda),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (estado.variasEdicoes) Recado(stringResource(R.string.mais_de_uma_edicao), tom = Tom.ATENCAO)
            }
        }
        if (estado.encontrados.isEmpty()) {
            item(key = "inexistente") {
                val naDemonstracao = aoSairDaDemonstracao != null
                EstadoVazio(
                    Icones.Busca,
                    stringResource(R.string.codigo_inexistente),
                    stringResource(if (naDemonstracao) R.string.codigo_inexistente_demo else R.string.codigo_inexistente_texto),
                ) {
                    Button(aoSairDaDemonstracao ?: aoImportar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(if (naDemonstracao) R.string.sair_da_demonstracao else R.string.importar_catalogo))
                    }
                }
            }
        }
        items(estado.encontrados, key = { it.setNum }) { conjunto ->
            CartaoDeLista(
                { modelo.escolher(conjunto.setNum) },
                selecionado = conjunto.setNum == estado.escolhido?.setNum,
                Modifier.padding(horizontal = 16.dp),
            ) { Identificacao(conjunto) }
        }
    }
}

@Composable
private fun Identificacao(conjunto: ConjuntoInfo) {
    Text(conjunto.nome.exibido, style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.conjunto_dados, conjunto.setNum, conjunto.ano, conjunto.setNum.substringAfterLast('-')),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(plural(R.plurals.total_da_caixa, conjunto.totalDeclarado.toLong()), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun DadosDasCopias(conjunto: ConjuntoInfo, estado: EstadoAdicionar, modelo: AdicionarViewModel, ladoALado: Boolean) {
    val gravando by modelo.gravando.collectAsStateWithLifecycle()
    val faixa = 1..PedidoDeCopias.QUANTIDADE_MAXIMA
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        BarraDeTitulo(conjunto.nome.exibido, aoVoltar = if (ladoALado) null else ({ modelo.escolher(null) }))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                Text(
                    stringResource(R.string.conjunto_dados, conjunto.setNum, conjunto.ano, conjunto.setNum.substringAfterLast('-')),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(plural(R.plurals.total_da_caixa, conjunto.totalDeclarado.toLong()), style = MaterialTheme.typography.bodyMedium)
                if (!ladoALado) {
                    TextButton({ modelo.escolher(null) }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(end = 12.dp)) {
                        Text(stringResource(R.string.trocar_conjunto))
                    }
                }
            }
            if (estado.copiasDoEscolhido > 0) {
                Recado(plural(R.plurals.ja_ha_copias, estado.copiasDoEscolhido.toLong()), icone = Icones.Colecao)
            }
            Secao(R.string.quantas_copias) {
                SeletorDeQuantidade(modelo.quantidade.valor, { modelo.preencher(modelo.quantidade, it) }, faixa, R.string.quantidade)
            }
            Secao(R.string.onde_ficam) {
                CampoDeLocal(modelo.local.valor, { modelo.preencher(modelo.local, it) }, estado.locais)
            }
            Secao(R.string.como_estao) {
                EscolhaUnica(
                    opcoes = listOf(
                        Triple(false, R.string.disponivel, R.string.disponivel_explicacao),
                        Triple(true, R.string.protegida, R.string.protegida_explicacao),
                    ),
                    escolhida = modelo.protegida.valor,
                    aoEscolher = { modelo.preencher(modelo.protegida, it) },
                )
            }
            LinhaDeEscolha(
                titulo = stringResource(R.string.conteudo_conferido),
                texto = stringResource(R.string.conteudo_conferido_texto),
                ligada = modelo.conferida.valor,
                aoMudar = { modelo.preencher(modelo.conferida, it) },
            )
            Secao(R.string.resumo) { Resumo(conjunto, modelo) }
            Button(
                modelo::salvar,
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
                enabled = !gravando && !modelo.concluido && modelo.quantidade.valor in faixa,
            ) { Text(stringResource(if (gravando) R.string.salvando else R.string.salvar)) }
        }
    }
}

@Composable
private fun Secao(titulo: Int, conteudo: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TituloDeSecao(stringResource(titulo))
        conteudo()
    }
}

@Composable
private fun Resumo(conjunto: ConjuntoInfo, modelo: AdicionarViewModel) {
    val estados = listOf(
        stringResource(if (modelo.protegida.valor) R.string.protegida else R.string.disponivel),
        modelo.local.valor.trim().ifEmpty { stringResource(R.string.sem_local) },
        stringResource(if (modelo.conferida.valor) R.string.conferida else R.string.estimativa),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(
                R.string.resumo_adicionar,
                plural(R.plurals.copias, modelo.quantidade.valor.toLong()),
                conjunto.nome.exibido,
                conjunto.setNum,
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(estados.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.resumo_conteudo, conteudoEmTexto(conjunto.totalPecas, conjunto.totalFiguras)),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (conjunto.totalSobressalentes > 0L) {
            Text(plural(R.plurals.sobressalentes, conjunto.totalSobressalentes), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
