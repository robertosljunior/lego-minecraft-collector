package br.com.colecionador.montagens.ui

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import br.com.colecionador.montagens.Dependencias
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.Escopo
import br.com.colecionador.montagens.ui.adicionar.AdicionarViewModel
import br.com.colecionador.montagens.ui.adicionar.TelaAdicionar
import br.com.colecionador.montagens.ui.catalogo.ImportarViewModel
import br.com.colecionador.montagens.ui.catalogo.TelaFontes
import br.com.colecionador.montagens.ui.catalogo.TelaImportar
import br.com.colecionador.montagens.ui.colecao.AcoesDaColecao
import br.com.colecionador.montagens.ui.colecao.ColecaoViewModel
import br.com.colecionador.montagens.ui.colecao.TelaColecao
import br.com.colecionador.montagens.ui.componentes.Confirmacao
import br.com.colecionador.montagens.ui.componentes.EstadoVazio
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.montar.AcoesDeMontar
import br.com.colecionador.montagens.ui.montar.MontarViewModel
import br.com.colecionador.montagens.ui.montar.TelaMontar
import br.com.colecionador.montagens.ui.pecas.AvulsaViewModel
import br.com.colecionador.montagens.ui.pecas.PecasViewModel
import br.com.colecionador.montagens.ui.pecas.TelaAvulsa
import br.com.colecionador.montagens.ui.pecas.TelaPecas
import br.com.colecionador.montagens.ui.tema.TemaMontagens

private val LARGURA_DO_TRILHO = 600.dp

private enum class Destino(val rota: String, @param:StringRes val rotulo: Int, val icone: ImageVector) {
    MONTAR("montar", R.string.destino_montar, Icones.Montar),
    COLECAO("colecao", R.string.destino_colecao, Icones.Colecao),
    PECAS("pecas", R.string.destino_pecas, Icones.Pecas),
}

/** Telas de uma tarefa, sem a barra de destinos. Os argumentos chegam ao ViewModel pelo SavedStateHandle. */
private object Rotas {
    const val COPIA = "copia"
    const val ITEM = "item"
    const val LOTE = "lote"
    val COLECAO = "${Destino.COLECAO.rota}?$COPIA={$COPIA}"
    const val ADICIONAR = "adicionar"
    const val AVULSA = "avulsa?$ITEM={$ITEM}&$LOTE={$LOTE}"
    const val IMPORTAR = "importar"
    const val FONTES = "fontes"

    fun colecao(copiaId: String) = "${Destino.COLECAO.rota}?$COPIA=${Uri.encode(copiaId)}"
    fun avulsa(item: String?) = if (item == null) "avulsa" else "avulsa?$ITEM=${Uri.encode(item)}"
    fun editarLote(loteId: String) = "avulsa?$LOTE=${Uri.encode(loteId)}"
}

@Composable
fun AppMontagens(dependencias: Dependencias) {
    val recursos = LocalResources.current
    val sessao = viewModel { SessaoViewModel(dependencias, recursos, createSavedStateHandle()) }
    val escopo by sessao.escopo.collectAsStateWithLifecycle()
    val reinicios by sessao.reinicios.collectAsStateWithLifecycle()
    TemaMontagens {
        CompositionLocalProvider(LocalAvisos provides sessao.avisos) {
            // Cada coleção tem navegação e estado próprios, descartados ao trocar para a outra.
            key(escopo, reinicios) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner()) {
                    Casca(dependencias, escopo, sessao)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Casca(dependencias: Dependencias, escopo: Escopo, sessao: SessaoViewModel) {
    val navegacao = rememberNavController()
    val entrada by navegacao.currentBackStackEntryAsState()
    val semLeitura by sessao.semLeitura.collectAsStateWithLifecycle()
    val falhou = semLeitura == escopo
    val atual = Destino.entries.firstOrNull { !falhou && it.rota == entrada?.destination?.route?.substringBefore('?') }
    val irPara = { destino: Destino -> navegacao.irPara(destino.rota) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val comTrilho = maxWidth >= LARGURA_DO_TRILHO
        Scaffold(
            snackbarHost = { SnackbarHost(sessao.avisos.host) },
            bottomBar = {
                if (!comTrilho && atual != null && !WindowInsets.isImeVisible) BarraInferior(atual, irPara)
            },
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { margens ->
            Row(Modifier.fillMaxSize().padding(margens).consumeWindowInsets(margens)) {
                if (comTrilho && atual != null) Trilho(atual, irPara)
                Column(Modifier.weight(1f)) {
                    if (escopo == Escopo.DEMONSTRACAO) FaixaDaDemonstracao(sessao)
                    if (falhou) SemLeitura(sessao::tentarDeNovo) else Destinos(navegacao, dependencias, escopo, sessao)
                }
            }
        }
    }
}

@Composable
private fun Destinos(navegacao: NavHostController, dependencias: Dependencias, escopo: Escopo, sessao: SessaoViewModel) {
    val repositorio = remember(sessao, escopo) { sessao.repositorio(escopo) }
    val calculo = dependencias.despachantes.calculo
    val avisos = sessao.avisos
    val naDemonstracao = escopo == Escopo.DEMONSTRACAO
    val adicionar = { navegacao.navigate(Rotas.ADICIONAR) { launchSingleTop = true } }
    val importar = { navegacao.navigate(Rotas.IMPORTAR) { launchSingleTop = true } }
    val abrirCopia = { id: String ->
        // Sem isto, a Coleção guardada de uma visita anterior voltaria no lugar desta cópia.
        navegacao.clearBackStack(Rotas.COLECAO)
        navegacao.irPara(Rotas.colecao(id), restaurar = false)
    }
    val abrirDemonstracao = if (naDemonstracao) null else sessao::entrarNaDemonstracao

    NavHost(navegacao, startDestination = Destino.MONTAR.rota, Modifier.fillMaxSize()) {
        composable(Destino.MONTAR.rota) {
            val modelo = viewModel { MontarViewModel(repositorio, calculo, avisos, createSavedStateHandle()) }
            val localDoExemplo = stringResource(R.string.demo_local)
            TelaMontar(
                modelo,
                AcoesDeMontar(
                    adicionar = adicionar,
                    importar = importar,
                    abrirDemonstracao = abrirDemonstracao,
                    adicionarExemplo = if (naDemonstracao) ({ modelo.adicionarExemplo(localDoExemplo) }) else null,
                    abrirCopia = abrirCopia,
                ),
            )
        }
        composable(Rotas.COLECAO, listOf(argumentoOpcional(Rotas.COPIA))) {
            val modelo = viewModel { ColecaoViewModel(repositorio, calculo, avisos, createSavedStateHandle()) }
            TelaColecao(
                modelo,
                AcoesDaColecao(
                    adicionar = adicionar,
                    verPecas = { navegacao.irPara(Destino.PECAS.rota) },
                    cadastrarAvulsa = { navegacao.navigate(Rotas.avulsa(null)) { launchSingleTop = true } },
                    importar = if (naDemonstracao) null else importar,
                    verFontes = { navegacao.navigate(Rotas.FONTES) { launchSingleTop = true } },
                    abrirDemonstracao = abrirDemonstracao,
                ),
            )
        }
        composable(Destino.PECAS.rota) {
            val modelo = viewModel { PecasViewModel(repositorio, calculo, avisos, createSavedStateHandle()) }
            TelaPecas(
                modelo,
                aoCadastrar = { item -> navegacao.navigate(Rotas.avulsa(item)) { launchSingleTop = true } },
                aoEditar = { lote -> navegacao.navigate(Rotas.editarLote(lote)) { launchSingleTop = true } },
                aoAbrirCopia = abrirCopia,
            )
        }
        composable(Rotas.ADICIONAR) { entrada ->
            val modelo = viewModel { AdicionarViewModel(repositorio, calculo, avisos, createSavedStateHandle()) }
            TelaAdicionar(modelo, { navegacao.fechar(entrada) }, importar, if (naDemonstracao) sessao::sairDaDemonstracao else null)
        }
        composable(Rotas.AVULSA, listOf(argumentoOpcional(Rotas.ITEM), argumentoOpcional(Rotas.LOTE))) { entrada ->
            val modelo = viewModel { AvulsaViewModel(repositorio, calculo, avisos, createSavedStateHandle()) }
            TelaAvulsa(modelo, { navegacao.fechar(entrada) }, if (naDemonstracao) null else importar)
        }
        composable(Rotas.IMPORTAR) { entrada ->
            val modelo = viewModel { ImportarViewModel(repositorio) }
            TelaImportar(modelo, { navegacao.fechar(entrada) }, aoAdicionar = {
                navegacao.navigate(Rotas.ADICIONAR) {
                    popUpTo(Rotas.IMPORTAR) { inclusive = true }
                    // Quem veio de Adicionar volta para a mesma tela, com a busca que tinha digitado.
                    launchSingleTop = true
                }
            })
        }
        composable(Rotas.FONTES) { entrada -> TelaFontes(repositorio) { navegacao.fechar(entrada) } }
    }
}

private fun argumentoOpcional(nome: String) = navArgument(nome) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

/** Um segundo toque em Voltar, com a tela já saindo, não pode fechar também a de baixo. */
private fun NavHostController.fechar(entrada: NavBackStackEntry) {
    if (currentBackStackEntry == entrada) popBackStack()
}

/** Troca de destino sem empilhar telas. Cada destino volta como estava, a menos que se peça um conteúdo específico. */
private fun NavHostController.irPara(rota: String, restaurar: Boolean = true) = navigate(rota) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = restaurar
}

@Composable
private fun SemLeitura(aoTentar: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
        EstadoVazio(Icones.Aviso, stringResource(R.string.sem_leitura), stringResource(R.string.sem_leitura_texto)) {
            Button(aoTentar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.tentar_de_novo)) }
        }
    }
}

@Composable
private fun BarraInferior(atual: Destino, aoEscolher: (Destino) -> Unit) {
    NavigationBar {
        for (destino in Destino.entries) {
            NavigationBarItem(
                selected = destino == atual,
                onClick = { aoEscolher(destino) },
                icon = { Icon(destino.icone, contentDescription = null) },
                label = { Text(stringResource(destino.rotulo)) },
            )
        }
    }
}

@Composable
private fun Trilho(atual: Destino, aoEscolher: (Destino) -> Unit) {
    NavigationRail(windowInsets = WindowInsets()) {
        for (destino in Destino.entries) {
            NavigationRailItem(
                selected = destino == atual,
                onClick = { aoEscolher(destino) },
                icon = { Icon(destino.icone, contentDescription = null) },
                label = { Text(stringResource(destino.rotulo)) },
            )
        }
    }
}

/** Sempre visível na demonstração, para que ninguém confunda os exemplos com a própria coleção. */
@Composable
private fun FaixaDaDemonstracao(sessao: SessaoViewModel) {
    val trocando by sessao.trocando.collectAsStateWithLifecycle()
    var confirmando by rememberSaveable { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.demo_faixa), Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
            Row {
                TextButton({ confirmando = true }, Modifier.heightIn(min = 48.dp), enabled = !trocando) {
                    Text(stringResource(R.string.demo_reiniciar), color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
                TextButton(sessao::sairDaDemonstracao, Modifier.heightIn(min = 48.dp), enabled = !trocando) {
                    Text(stringResource(R.string.demo_sair), color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
        }
    }
    if (confirmando) {
        Confirmacao(
            titulo = stringResource(R.string.demo_reiniciar_titulo),
            texto = stringResource(R.string.demo_reiniciar_texto),
            confirmar = R.string.demo_reiniciar,
            aoConfirmar = {
                confirmando = false
                sessao.reiniciarDemonstracao()
            },
            aoCancelar = { confirmando = false },
        )
    }
}
