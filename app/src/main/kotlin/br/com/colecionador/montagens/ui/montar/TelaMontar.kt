package br.com.colecionador.montagens.ui.montar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.OrdemRanking
import br.com.colecionador.core.Situacao
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.PreferenciasMontagem
import br.com.colecionador.montagens.texto.formatarNumero
import br.com.colecionador.montagens.texto.formatarPercentual
import br.com.colecionador.montagens.ui.componentes.BarraDeCobertura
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
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao
import br.com.colecionador.montagens.ui.componentes.Tom
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.plural

/** Saídas da tela Montar para o resto do aplicativo. */
class AcoesDeMontar(
    val adicionar: () -> Unit,
    val importar: () -> Unit,
    /** `null` quando a demonstração já está aberta. */
    val abrirDemonstracao: (() -> Unit)?,
    /** Cadastra a torre de exemplo em um toque. `null` fora da demonstração. */
    val adicionarExemplo: (() -> Unit)?,
    val abrirCopia: (String) -> Unit,
)

@Composable
fun TelaMontar(modelo: MontarViewModel, acoes: AcoesDeMontar) {
    val estado by modelo.estado.collectAsStateWithLifecycle()
    val rolagem = rememberLazyListState()

    when (estado.situacao) {
        SituacaoDaLista.CARREGANDO -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val carregando = stringResource(R.string.carregando)
            CircularProgressIndicator(Modifier.semantics { contentDescription = carregando })
        }
        SituacaoDaLista.SEM_ESTOQUE -> Inicio(estado.temCatalogo, acoes)
        else -> ListaEDetalhe(
            chaveDoDetalhe = estado.alvo?.setNum,
            aoFecharDetalhe = modelo::fecharAlvo,
            lista = { ListaDeAlvos(estado, rolagem, modelo, acoes) },
            detalhe = { ladoALado ->
                estado.alvo?.let { TelaAlvo(it, estado.preferencias.modo, modelo, acoes, ladoALado) }
            },
            semSelecao = {
                EstadoVazio(Icones.Montar, stringResource(R.string.escolha_um_alvo), stringResource(R.string.escolha_um_alvo_texto))
            },
        )
    }
}

@Composable
private fun Inicio(temCatalogo: Boolean, acoes: AcoesDeMontar) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
    ) {
        if (acoes.adicionarExemplo != null) {
            EstadoVazio(Icones.Exemplo, stringResource(R.string.demo_inicio), stringResource(R.string.demo_inicio_texto)) {
                Button(acoes.adicionarExemplo, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.demo_adicionar_torre))
                }
                OutlinedButton(acoes.adicionar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.demo_escolher_outro))
                }
            }
        } else {
            EstadoVazio(Icones.Montar, stringResource(R.string.o_que_vamos_montar), stringResource(R.string.inicio_texto)) {
                Button(acoes.adicionar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.adicionar_conjunto))
                }
                if (acoes.abrirDemonstracao != null) {
                    OutlinedButton(acoes.abrirDemonstracao, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.experimentar_com_exemplos))
                    }
                }
                TextButton(acoes.importar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.importar_catalogo))
                }
                if (!temCatalogo) {
                    Text(
                        stringResource(R.string.sem_catalogo_inicio),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ListaDeAlvos(
    estado: EstadoMontar,
    rolagem: LazyListState,
    modelo: MontarViewModel,
    acoes: AcoesDeMontar,
) {
    LazyColumn(
        state = rolagem,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "titulo") {
            BarraDeTitulo(stringResource(R.string.o_que_vamos_montar)) {
                BotaoDeIcone(Icones.Adicionar, stringResource(R.string.adicionar_conjunto), acoes.adicionar)
            }
        }
        if (estado.situacao == SituacaoDaLista.SO_PROTEGIDAS) {
            item(key = "so-protegidas") {
                EstadoVazio(
                    Icones.Escudo,
                    plural(R.plurals.so_protegidas, estado.copiasProtegidas.toLong()),
                    stringResource(R.string.so_protegidas_texto),
                ) {
                    Button({ modelo.simularTudo(true) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.simular_desmontagem))
                    }
                }
            }
            return@LazyColumn
        }
        item(key = "controles") {
            Controles(estado, modelo, Modifier.padding(horizontal = 16.dp))
        }
        if (estado.situacao == SituacaoDaLista.FILTRO_SEM_ESTOQUE) {
            item(key = "filtro-sem-estoque") {
                EstadoVazio(
                    Icones.Filtro,
                    stringResource(R.string.sem_estoque_livre),
                    stringResource(R.string.sem_estoque_livre_texto),
                ) {
                    Button(modelo::limparFiltros, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.limpar_filtros))
                    }
                }
            }
            return@LazyColumn
        }
        if (estado.semResultado) {
            item(key = "sem-resultado") {
                NadaEncontrado(
                    stringResource(R.string.sem_resultado_texto),
                    aoLimparFiltros = if (estado.filtrosAtivos > 0) modelo::limparFiltros else null,
                    aoLimparBusca = { modelo.consulta.mudar("") },
                )
            }
        }
        items(estado.itens, key = { it.conjunto.setNum }) { alvo ->
            CartaoDoAlvo(alvo, selecionado = estado.alvo?.setNum == alvo.conjunto.setNum, modelo)
        }
        if (estado.figurasNaoVerificadas.isNotEmpty()) {
            item(key = "secao-figuras") {
                Secao(R.string.secao_figuras_nao_verificadas, R.string.secao_figuras_nao_verificadas_texto)
            }
            items(estado.figurasNaoVerificadas, key = { it.conjunto.setNum }) { alvo ->
                CartaoDoAlvo(alvo, selecionado = estado.alvo?.setNum == alvo.conjunto.setNum, modelo)
            }
        }
        if (estado.semInventario.isNotEmpty()) {
            item(key = "secao-sem-inventario") {
                Secao(R.string.secao_sem_inventario, R.string.secao_sem_inventario_texto)
            }
            items(estado.semInventario, key = { it.setNum }) { conjunto ->
                CartaoDeLista({ modelo.abrir(conjunto.setNum) }, false, Modifier.padding(horizontal = 16.dp)) {
                    Text(conjunto.nome.exibido, style = MaterialTheme.typography.titleMedium)
                    Text(conjunto.setNum, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item(key = "alcance") {
            Text(
                plural(R.plurals.cobre_catalogo, estado.conjuntosNoCatalogo.toLong()),
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Secao(titulo: Int, texto: Int) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TituloDeSecao(stringResource(titulo))
        Text(
            stringResource(texto),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Controles(estado: EstadoMontar, modelo: MontarViewModel, modifier: Modifier) {
    val preferencias = estado.preferencias
    var aberto by rememberSaveable { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CampoDeBusca(modelo.consulta.valor, modelo.consulta::mudar, stringResource(R.string.buscar_montagem))
        SeletorDeModo(preferencias.modo) { modo -> modelo.mudarPreferencias { it.copy(modo = modo) } }
        if (estado.simulandoTudo) {
            Recado(
                plural(R.plurals.simulacao_geral, estado.copiasProtegidas.toLong()),
                icone = Icones.Escudo,
                tom = Tom.ATENCAO,
                anunciar = true,
            ) {
                TextButton({ modelo.simularTudo(false) }) { Text(stringResource(R.string.encerrar_simulacao)) }
            }
        }
        val resumo = resumoDosFiltros(preferencias)
        TextButton(
            { aberto = !aberto },
            Modifier.heightIn(min = 48.dp).semantics { stateDescription = resumo },
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Icon(Icones.Filtro, contentDescription = null, Modifier.size(20.dp))
            Text(resumo, Modifier.padding(horizontal = 8.dp).weight(1f, fill = false))
            Icon(
                if (aberto) Icones.Recolher else Icones.Expandir,
                stringResource(R.string.ordem_e_filtros),
                Modifier.size(20.dp),
            )
        }
        if (aberto) OrdemEFiltros(preferencias, modelo)
    }
}

@Composable
private fun resumoDosFiltros(preferencias: PreferenciasMontagem): String = listOfNotNull(
    stringResource(preferencias.ordem.rotulo),
    stringResource(R.string.filtro_favoritos).takeIf { preferencias.somenteFavoritos },
    stringResource(R.string.filtro_ocultar_cadastrados).takeIf { preferencias.ocultarCadastrados },
    stringResource(R.string.filtro_so_conferidas).takeIf { preferencias.somenteConferidas },
).joinToString(" · ")

private val OrdemRanking.rotulo: Int
    get() = when (this) {
        OrdemRanking.MENOS_FALTAS -> R.string.ordem_menos_faltas
        OrdemRanking.MAIOR_COBERTURA -> R.string.ordem_maior_cobertura
    }

@Composable
private fun OrdemEFiltros(preferencias: PreferenciasMontagem, modelo: MontarViewModel) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (ordem in OrdemRanking.entries) {
            Opcao(ordem.rotulo, preferencias.ordem == ordem) { modelo.mudarPreferencias { it.copy(ordem = ordem) } }
        }
        Opcao(R.string.filtro_favoritos, preferencias.somenteFavoritos) {
            modelo.mudarPreferencias { it.copy(somenteFavoritos = !preferencias.somenteFavoritos) }
        }
        Opcao(R.string.filtro_ocultar_cadastrados, preferencias.ocultarCadastrados) {
            modelo.mudarPreferencias { it.copy(ocultarCadastrados = !preferencias.ocultarCadastrados) }
        }
        Opcao(R.string.filtro_so_conferidas, preferencias.somenteConferidas) {
            modelo.mudarPreferencias { it.copy(somenteConferidas = !preferencias.somenteConferidas) }
        }
    }
}

@Composable
fun SeletorDeModo(modo: ModoCor, aoMudar: (ModoCor) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ModoCor.entries.forEachIndexed { i, opcao ->
                SegmentedButton(
                    selected = modo == opcao,
                    onClick = { aoMudar(opcao) },
                    shape = SegmentedButtonDefaults.itemShape(i, ModoCor.entries.size),
                    modifier = Modifier.heightIn(min = 48.dp),
                    // A frase logo abaixo diz o modo ativo. Um ícone aqui aperta o texto com letras grandes.
                    icon = {},
                ) {
                    Text(
                        stringResource(if (opcao == ModoCor.EXATA) R.string.modo_exato else R.string.modo_qualquer_cor),
                        Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        }
        Text(
            stringResource(if (modo == ModoCor.EXATA) R.string.modo_ativo_exato else R.string.modo_ativo_qualquer_cor),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CartaoDoAlvo(alvo: AlvoNaLista, selecionado: Boolean, modelo: MontarViewModel) {
    val comparacao = alvo.comparacao
    val nome = alvo.conjunto.nome.exibido
    Box(Modifier.padding(horizontal = 16.dp)) {
        CartaoDeLista({ modelo.abrir(alvo.conjunto.setNum) }, selecionado) {
            Column(Modifier.padding(end = 40.dp)) {
                Text(nome, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.identificacao, alvo.conjunto.setNum, alvo.conjunto.ano.toString()),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                if (comparacao.faltam == 0L) {
                    stringResource(R.string.nenhuma_falta)
                } else {
                    plural(R.plurals.faltam_pecas, comparacao.faltam)
                },
                style = MaterialTheme.typography.headlineSmall,
            )
            BarraDeCobertura(comparacao, legenda = false)
            Text(
                stringResource(
                    R.string.cartao_cobertura,
                    formatarNumero(comparacao.atendidas),
                    formatarNumero(comparacao.necessarias),
                    formatarPercentual(comparacao.atendidas, comparacao.necessarias),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            val figuras = comparacao.figurasFaltantes
            if (figuras == null) {
                Text(stringResource(R.string.figuras_nao_verificadas), style = MaterialTheme.typography.bodyMedium)
            } else if (figuras > 0L) {
                Text(plural(R.plurals.faltam_minifiguras, figuras), style = MaterialTheme.typography.bodyMedium)
            }
            Marcas(alvo)
        }
        BotaoDeIcone(
            if (alvo.favorito) Icones.FavoritoMarcado else Icones.Favorito,
            stringResource(if (alvo.favorito) R.string.desfavoritar else R.string.favoritar, nome),
            { modelo.favoritar(alvo.conjunto.setNum, !alvo.favorito) },
            Modifier.align(Alignment.TopEnd).padding(4.dp),
        )
    }
}

@Composable
private fun Marcas(alvo: AlvoNaLista) {
    val completo = situacaoEmUmaFrase(alvo.comparacao).takeIf { alvo.comparacao.situacao in SITUACOES_POSITIVAS }
    if (completo == null && !alvo.comparacao.estimativa && !alvo.contaComPropriaCopia) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (completo != null) Etiqueta(completo, Icones.Conferir, tom = Tom.POSITIVO)
        if (alvo.comparacao.estimativa) Etiqueta(stringResource(R.string.estimativa), Icones.Aviso, tom = Tom.ATENCAO)
        if (alvo.contaComPropriaCopia) Etiqueta(stringResource(R.string.inclui_propria_copia), Icones.Colecao)
    }
}

private val SITUACOES_POSITIVAS = setOf(
    Situacao.COMPLETO_COM_OUTRAS_CORES,
    Situacao.PROVAVELMENTE_COMPLETO,
    Situacao.COMPLETO_NAS_CORES_ORIGINAIS,
)
