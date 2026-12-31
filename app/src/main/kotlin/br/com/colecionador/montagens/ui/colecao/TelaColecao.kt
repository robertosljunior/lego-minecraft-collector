package br.com.colecionador.montagens.ui.colecao

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.ui.componentes.BarraDeTitulo
import br.com.colecionador.montagens.ui.componentes.BotaoDeIcone
import br.com.colecionador.montagens.ui.componentes.CampoDeBusca
import br.com.colecionador.montagens.ui.componentes.CartaoDeLista
import br.com.colecionador.montagens.ui.componentes.EstadoVazio
import br.com.colecionador.montagens.ui.componentes.Etiqueta
import br.com.colecionador.montagens.ui.componentes.ListaEDetalhe
import br.com.colecionador.montagens.ui.componentes.NadaEncontrado
import br.com.colecionador.montagens.ui.componentes.Opcao
import br.com.colecionador.montagens.ui.componentes.Recado
import br.com.colecionador.montagens.ui.componentes.Tom
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.plural

class AcoesDaColecao(
    val adicionar: () -> Unit,
    val verPecas: () -> Unit,
    val cadastrarAvulsa: () -> Unit,
    /** `null` na demonstração, que não aceita catálogos reais. */
    val importar: (() -> Unit)?,
    val verFontes: () -> Unit,
    /** `null` quando a demonstração já está aberta. */
    val abrirDemonstracao: (() -> Unit)?,
)

@Composable
fun TelaColecao(modelo: ColecaoViewModel, acoes: AcoesDaColecao) {
    val estado by modelo.estado.collectAsStateWithLifecycle()
    val gravando by modelo.gravando.collectAsStateWithLifecycle()
    val rolagem = rememberLazyListState()
    if (estado.carregando) return
    if (estado.vazia) {
        Column(Modifier.fillMaxSize()) {
            BarraDaColecao(acoes)
            EstadoVazio(Icones.Colecao, stringResource(R.string.colecao_vazia), stringResource(R.string.colecao_vazia_texto)) {
                Button(acoes.adicionar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.adicionar_conjunto))
                }
                OutlinedButton(acoes.cadastrarAvulsa, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cadastrar_avulsa))
                }
            }
        }
        return
    }
    ListaEDetalhe(
        chaveDoDetalhe = estado.ficha?.copia?.id,
        aoFecharDetalhe = { if (estado.ficha?.paraRegistrar != null) modelo.fecharRegistro() else modelo.fecharFicha() },
        lista = { ListaDeCopias(estado, rolagem, modelo, acoes) },
        detalhe = { ladoALado ->
            estado.ficha?.let { FichaDaCopia(it, estado.locais, gravando, modelo, ladoALado) }
        },
        semSelecao = {
            EstadoVazio(
                Icones.Colecao,
                stringResource(R.string.escolha_uma_copia),
                stringResource(R.string.escolha_uma_copia_texto),
            )
        },
    )
}

@Composable
private fun ListaDeCopias(estado: EstadoColecao, rolagem: LazyListState, modelo: ColecaoViewModel, acoes: AcoesDaColecao) {
    LazyColumn(
        state = rolagem,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "titulo") { BarraDaColecao(acoes) }
        if (estado.temCopias) {
            item(key = "controles") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CampoDeBusca(modelo.consulta.valor, modelo.consulta::mudar, stringResource(R.string.buscar_na_colecao))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (filtro in FiltroDaColecao.entries) {
                            Opcao(filtro.rotulo, filtro == estado.filtro) { modelo.filtrar(filtro) }
                        }
                    }
                }
            }
        }
        items(estado.copias, key = { it.copia.id }) { copia ->
            CartaoDaCopia(copia, selecionado = estado.ficha?.copia?.id == copia.copia.id) { modelo.abrir(copia.copia.id) }
        }
        if (estado.temCopias && estado.copias.isEmpty()) {
            item(key = "sem-resultado") {
                val filtrando = estado.filtro != FiltroDaColecao.TODAS
                NadaEncontrado(
                    stringResource(R.string.sem_copias_no_filtro),
                    aoLimparFiltros = if (filtrando) ({ modelo.filtrar(FiltroDaColecao.TODAS) }) else null,
                    aoLimparBusca = { modelo.consulta.mudar("") },
                )
            }
        }
        if (estado.lotes > 0) {
            item(key = "avulsas") {
                Recado(
                    plural(R.plurals.avulsas_na_colecao, estado.lotes.toLong()),
                    Modifier.padding(horizontal = 16.dp),
                    icone = Icones.Pecas,
                ) { TextButton(acoes.verPecas) { Text(stringResource(R.string.ver_em_pecas)) } }
            }
        }
    }
}

@Composable
private fun BarraDaColecao(acoes: AcoesDaColecao) {
    var menuAberto by remember { mutableStateOf(false) }
    BarraDeTitulo(stringResource(R.string.destino_colecao)) {
        BotaoDeIcone(Icones.Adicionar, stringResource(R.string.adicionar_conjunto), acoes.adicionar)
        Box {
            BotaoDeIcone(Icones.MaisOpcoes, stringResource(R.string.mais_opcoes), { menuAberto = true })
            DropdownMenu(menuAberto, onDismissRequest = { menuAberto = false }) {
                fun fechando(acao: () -> Unit): () -> Unit = {
                    menuAberto = false
                    acao()
                }
                acoes.importar?.let { ItemDeMenu(R.string.importar_catalogo, Icones.Importar, fechando(it)) }
                ItemDeMenu(R.string.menu_fontes, Icones.Aviso, fechando(acoes.verFontes))
                acoes.abrirDemonstracao?.let { ItemDeMenu(R.string.menu_demonstracao, Icones.Exemplo, fechando(it)) }
            }
        }
    }
}

@Composable
private fun ItemDeMenu(rotulo: Int, icone: ImageVector, aoTocar: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(rotulo)) },
        onClick = aoTocar,
        leadingIcon = { Icon(icone, contentDescription = null) },
    )
}

@Composable
private fun CartaoDaCopia(resumo: CopiaNaLista, selecionado: Boolean, aoTocar: () -> Unit) {
    val copia = resumo.copia
    CartaoDeLista(aoTocar, selecionado, Modifier.padding(horizontal = 16.dp)) {
        Column {
            Text(copia.conjunto.nome.exibido, style = MaterialTheme.typography.titleMedium)
            Text(
                if (copia.totalDoConjunto > 1) {
                    stringResource(
                        R.string.identificacao,
                        copia.conjunto.setNum,
                        stringResource(R.string.copia_numerada, copia.numero, copia.totalDoConjunto),
                    )
                } else {
                    copia.conjunto.setNum
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(copia.localizacao.ifBlank { stringResource(R.string.sem_local) }, style = MaterialTheme.typography.bodyLarge)
        Text(conteudoEmTexto(resumo.pecas, resumo.figuras), style = MaterialTheme.typography.bodyMedium)
        EtiquetasDaCopia(resumo)
    }
}

/** `495 peças e 2 minifiguras`. Figuras desconhecidas são ditas, não omitidas. */
@Composable
fun conteudoEmTexto(pecas: Long, figuras: Long?): String {
    val emPecas = plural(R.plurals.pecas, pecas)
    return when (figuras) {
        null -> stringResource(R.string.identificacao, emPecas, stringResource(R.string.figuras_nao_verificadas).lowercase())
        0L -> emPecas
        else -> stringResource(R.string.duas_partes, emPecas, plural(R.plurals.minifiguras, figuras))
    }
}

@Composable
fun EtiquetasDaCopia(resumo: CopiaNaLista) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (resumo.copia.protegida) {
            Etiqueta(stringResource(R.string.protegida), Icones.Escudo)
        } else {
            Etiqueta(stringResource(R.string.disponivel), Icones.Montar, tom = Tom.POSITIVO)
        }
        if (resumo.copia.conferida) {
            Etiqueta(stringResource(R.string.conferida), Icones.Conferir)
        } else {
            Etiqueta(stringResource(R.string.estimativa), Icones.Aviso, tom = Tom.ATENCAO)
        }
        if (resumo.perdidas > 0L) {
            Etiqueta(plural(R.plurals.perdidas, resumo.perdidas), Icones.Aviso, tom = Tom.ATENCAO)
        }
    }
}
