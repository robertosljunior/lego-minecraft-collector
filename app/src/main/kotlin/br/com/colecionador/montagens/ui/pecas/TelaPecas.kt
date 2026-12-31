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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.colecionador.core.Item
import br.com.colecionador.core.TipoOrigem
import br.com.colecionador.core.UnidadesNaOrigem
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.CorInfo
import br.com.colecionador.montagens.texto.formatarNumero
import br.com.colecionador.montagens.ui.LinhaDeItem
import br.com.colecionador.montagens.ui.codigos
import br.com.colecionador.montagens.ui.componentes.AmostraDeCor
import br.com.colecionador.montagens.ui.componentes.BarraDeTitulo
import br.com.colecionador.montagens.ui.componentes.BotaoDeIcone
import br.com.colecionador.montagens.ui.componentes.CampoDeBusca
import br.com.colecionador.montagens.ui.componentes.CartaoDeLista
import br.com.colecionador.montagens.ui.componentes.Confirmacao
import br.com.colecionador.montagens.ui.componentes.EstadoVazio
import br.com.colecionador.montagens.ui.componentes.Etiqueta
import br.com.colecionador.montagens.ui.componentes.ListaEDetalhe
import br.com.colecionador.montagens.ui.componentes.NadaEncontrado
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao
import br.com.colecionador.montagens.ui.componentes.Tom
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.plural
import br.com.colecionador.montagens.ui.texto
import br.com.colecionador.montagens.ui.titulo

@Composable
fun TelaPecas(
    modelo: PecasViewModel,
    aoCadastrar: (item: String?) -> Unit,
    aoEditar: (loteId: String) -> Unit,
    aoAbrirCopia: (copiaId: String) -> Unit,
) {
    val estado by modelo.estado.collectAsStateWithLifecycle()
    val rolagem = rememberLazyListState()
    if (estado.carregando) return
    if (estado.colecaoVazia) {
        Column(Modifier.fillMaxSize()) {
            BarraDeTitulo(stringResource(R.string.destino_pecas))
            EstadoVazio(Icones.Pecas, stringResource(R.string.pecas_vazio), stringResource(R.string.pecas_vazio_texto)) {
                Button({ aoCadastrar(null) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cadastrar_avulsa))
                }
            }
        }
        return
    }
    ListaEDetalhe(
        chaveDoDetalhe = estado.aberto?.chave,
        aoFecharDetalhe = { modelo.abrir(null) },
        lista = { ListaDePecas(estado, rolagem, modelo) { aoCadastrar(null) } },
        detalhe = { ladoALado ->
            estado.aberto?.let { OndeEsta(it, estado, modelo, ladoALado, aoCadastrar, aoEditar, aoAbrirCopia) }
        },
        semSelecao = {
            EstadoVazio(Icones.Pecas, stringResource(R.string.escolha_uma_peca), stringResource(R.string.escolha_uma_peca_texto))
        },
    )
}

@Composable
private fun ListaDePecas(estado: EstadoPecas, rolagem: LazyListState, modelo: PecasViewModel, aoCadastrar: () -> Unit) {
    LazyColumn(
        state = rolagem,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "titulo") {
            BarraDeTitulo(stringResource(R.string.destino_pecas)) {
                BotaoDeIcone(Icones.Adicionar, stringResource(R.string.cadastrar_avulsa), aoCadastrar)
            }
        }
        item(key = "controles") {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoDeBusca(modelo.consulta.valor, modelo.consulta::mudar, stringResource(R.string.buscar_peca))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FiltroDeCor(estado, modelo)
                    FiltroDeFormato(estado, modelo)
                }
            }
        }
        if (estado.itens.isEmpty()) {
            item(key = "sem-resultado") {
                val filtrando = modelo.cor.valor != SEM_FILTRO || modelo.formato.valor != SEM_FILTRO
                NadaEncontrado(
                    stringResource(R.string.pecas_sem_resultado_texto),
                    aoLimparFiltros = if (filtrando) modelo::limparFiltros else null,
                    aoLimparBusca = { modelo.consulta.mudar("") },
                )
            }
        }
        items(estado.itens, key = { it.chave }) { item ->
            CartaoDeLista({ modelo.abrir(item.chave) }, item.chave == estado.aberto?.chave, Modifier.padding(horizontal = 16.dp)) {
                LinhaDeItem(item.item, detalhe = quantidades(item))
            }
        }
    }
}

@Composable
private fun quantidades(item: ItemNaColecao): String {
    val presas = item.total - item.livres
    return listOfNotNull(
        plural(R.plurals.livres, item.livres),
        if (presas > 0L) plural(R.plurals.em_protegidas, presas) else null,
    ).joinToString(" · ")
}

@Composable
private fun FiltroDeCor(estado: EstadoPecas, modelo: PecasViewModel) {
    val ativa = estado.cores.firstOrNull { it.id == estado.cor }
    val rotulo = if (ativa == null) stringResource(R.string.filtro_cor) else stringResource(R.string.filtro_cor_ativo, ativa.nome.exibido)
    MenuDeFiltro(rotulo, ligado = ativa != null) { fechar ->
        DropdownMenuItem({ Text(stringResource(R.string.todas_as_cores)) }, { modelo.cor.mudar(SEM_FILTRO); fechar() })
        for (cor: CorInfo in estado.cores) {
            DropdownMenuItem(
                text = { Text(cor.nome.exibido) },
                onClick = { modelo.cor.mudar(cor.id); fechar() },
                leadingIcon = { AmostraDeCor(cor) },
            )
        }
    }
}

@Composable
private fun FiltroDeFormato(estado: EstadoPecas, modelo: PecasViewModel) {
    val figuras = stringResource(R.string.formato_minifiguras)
    val ativo = if (estado.formato == FORMATO_FIGURAS) figuras else estado.formatos.firstOrNull { it.id == estado.formato }?.nome?.exibido
    val rotulo = if (ativo == null) stringResource(R.string.filtro_formato) else stringResource(R.string.filtro_formato_ativo, ativo)
    MenuDeFiltro(rotulo, ligado = ativo != null) { fechar ->
        DropdownMenuItem({ Text(stringResource(R.string.todos_os_formatos)) }, { modelo.formato.mudar(SEM_FILTRO); fechar() })
        if (estado.temFiguras) DropdownMenuItem({ Text(figuras) }, { modelo.formato.mudar(FORMATO_FIGURAS); fechar() })
        for (formato in estado.formatos) {
            DropdownMenuItem({ Text(formato.nome.exibido) }, { modelo.formato.mudar(formato.id); fechar() })
        }
    }
}

@Composable
private fun MenuDeFiltro(rotulo: String, ligado: Boolean, opcoes: @Composable (fechar: () -> Unit) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = ligado,
            onClick = { aberto = true },
            label = { Text(rotulo) },
            modifier = Modifier.heightIn(min = 48.dp),
            trailingIcon = { Icon(Icones.Expandir, contentDescription = null, Modifier.size(18.dp)) },
        )
        DropdownMenu(aberto, onDismissRequest = { aberto = false }) { opcoes { aberto = false } }
    }
}

@Composable
private fun OndeEsta(
    aberto: ItemNaColecao,
    estado: EstadoPecas,
    modelo: PecasViewModel,
    ladoALado: Boolean,
    aoCadastrar: (String?) -> Unit,
    aoEditar: (String) -> Unit,
    aoAbrirCopia: (String) -> Unit,
) {
    val gravando by modelo.gravando.collectAsStateWithLifecycle()
    var removendo by rememberSaveable(aberto.chave) { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "titulo") {
            BarraDeTitulo(aberto.item.titulo(), aoVoltar = if (ladoALado) null else ({ modelo.abrir(null) }))
        }
        item(key = "resumo") {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(aberto.item.codigos(), style = MaterialTheme.typography.bodyLarge)
                Text(plural(R.plurals.livres, aberto.livres), style = MaterialTheme.typography.headlineMedium)
                if (aberto.total > aberto.livres) {
                    Text(plural(R.plurals.em_protegidas, aberto.total - aberto.livres), style = MaterialTheme.typography.bodyLarge)
                }
                OutlinedButton({ aoCadastrar(aberto.chave) }, Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cadastrar_avulsa))
                }
                TituloDeSecao(stringResource(R.string.onde_esta), Modifier.padding(top = 8.dp))
            }
        }
        items(aberto.unidades, key = { it.origem.id }) { unidades ->
            CartaoDaOrigem(unidades, estado, gravando, aoAbrirCopia, aoEditar) { removendo = it }
        }
    }
    val lote = removendo?.let { estado.lotes[it] } ?: return
    Confirmacao(
        titulo = stringResource(R.string.remover_avulsa_titulo),
        texto = stringResource(
            R.string.remover_avulsa_texto,
            plural(if (lote.item is Item.Peca) R.plurals.pecas else R.plurals.minifiguras, lote.quantidade),
        ),
        confirmar = R.string.remover,
        aoConfirmar = {
            removendo = null
            modelo.removerLote(lote.id)
        },
        aoCancelar = { removendo = null },
    )
}

@Composable
private fun CartaoDaOrigem(
    unidades: UnidadesNaOrigem,
    estado: EstadoPecas,
    gravando: Boolean,
    aoAbrirCopia: (String) -> Unit,
    aoEditar: (String) -> Unit,
    aoRemover: (String) -> Unit,
) {
    val origem = unidades.origem
    val onde = estado.origens[origem.id].texto()
    val avulsa = origem.tipo == TipoOrigem.AVULSA
    CartaoDeLista(
        { if (avulsa) aoEditar(origem.id) else aoAbrirCopia(origem.id) },
        selecionado = false,
        Modifier.padding(horizontal = 16.dp),
    ) {
        Text(stringResource(R.string.origem_quantidade, formatarNumero(unidades.quantidade), onde), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (origem.protegida) Etiqueta(stringResource(R.string.protegida), Icones.Escudo)
            if (!origem.conferida) Etiqueta(stringResource(R.string.estimativa), Icones.Aviso, tom = Tom.ATENCAO)
        }
        if (avulsa) {
            val editar = stringResource(R.string.editar_avulsa_em, onde)
            val remover = stringResource(R.string.remover_avulsa_em, onde)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    { aoEditar(origem.id) },
                    Modifier.heightIn(min = 48.dp).semantics { contentDescription = editar },
                ) { Text(stringResource(R.string.editar)) }
                TextButton(
                    { aoRemover(origem.id) },
                    Modifier.heightIn(min = 48.dp).semantics { contentDescription = remover },
                    enabled = !gravando,
                ) { Text(stringResource(R.string.remover)) }
            }
        }
    }
}
