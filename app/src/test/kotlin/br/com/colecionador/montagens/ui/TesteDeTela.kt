package br.com.colecionador.montagens.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import br.com.colecionador.montagens.Dependencias
import br.com.colecionador.montagens.MainActivity
import br.com.colecionador.montagens.MontagensApp
import br.com.colecionador.montagens.catalogo.LeitorDePacote
import br.com.colecionador.montagens.catalogo.LeituraDePacote
import br.com.colecionador.montagens.catalogo.comoFonte
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import br.com.colecionador.montagens.catalogo.raizDoProjeto
import br.com.colecionador.montagens.dados.Escopo
import br.com.colecionador.montagens.dados.FonteDePacote
import br.com.colecionador.montagens.dados.FotoColecao
import br.com.colecionador.montagens.dados.PedidoDeCopias
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.dados.gravado
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

internal const val CELULAR = "w411dp-h891dp-port-notnight-xhdpi"
internal const val CELULAR_ESCURO = "w411dp-h891dp-port-night-xhdpi"
internal const val CELULAR_DEITADO = "w891dp-h411dp-land-notnight-xhdpi"
internal const val JANELA_ESTREITA = "w320dp-h640dp-port-notnight-xhdpi"
internal const val TABLET = "w1280dp-h800dp-land-notnight-mdpi"

/** Itens da barra ou do trilho têm estado de seleção; abas da ficha também, mas ficam dentro da lista que rola. */
internal val naBarra = SemanticsMatcher("na barra de destinos") { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab } and
    !hasAnyAncestor(hasScrollToNodeAction())
internal val naFicha = hasAnyAncestor(hasScrollToNodeAction())

/** Troca as dependências por outras sobre os mesmos arquivos, como faria um processo novo. */
class AplicativoDeTeste : MontagensApp() {
    private var atuais: Dependencias? = null
    override val dependencias: Dependencias get() = atuais ?: Dependencias(this).also { atuais = it }

    fun encerrar() {
        atuais?.close()
        atuais = null
    }
}

/** Abre o aplicativo inteiro, com bancos em arquivo e sem rede, e o opera pelo que está escrito na tela. */
@RunWith(RobolectricTestRunner::class)
@Config(application = AplicativoDeTeste::class)
abstract class TesteDeTela {
    @get:Rule
    val tela = createEmptyComposeRule()

    protected var cenario: ActivityScenario<MainActivity>? = null
        private set

    protected val aplicativo: AplicativoDeTeste get() = ApplicationProvider.getApplicationContext()

    protected fun repositorio(escopo: Escopo): RepositorioColecao = aplicativo.dependencias.repositorio(escopo)

    protected fun foto(escopo: Escopo): FotoColecao = runBlocking { repositorio(escopo).foto.first() }

    protected fun abrir() {
        cenario = ActivityScenario.launch(MainActivity::class.java)
    }

    /** Fecha a tela e o processo. O que não foi gravado se perde. */
    protected fun reabrir() {
        encerrar()
        abrir()
    }

    /** O sistema recria a tela com a nova configuração, como em um giro real. */
    protected fun girar(qualificadores: String) {
        RuntimeEnvironment.setQualifiers(qualificadores)
        cenario!!.recreate()
    }

    @After
    fun encerrar() {
        cenario?.close()
        cenario = null
        aplicativo.encerrar()
    }

    protected fun importarNaPessoal(fonte: FonteDePacote) = runBlocking {
        val leitura = LeitorDePacote().ler(fonte)
        repositorio(Escopo.PESSOAL).importarPacote((leitura as LeituraDePacote.Valida).pacote)
    }

    protected fun cadastrarNaPessoal(
        setNum: String,
        local: String,
        quantidade: Int = 1,
        protegida: Boolean = false,
        conferida: Boolean = true,
    ) = runBlocking {
        val revisao = foto(Escopo.PESSOAL).catalogo!!.conjuntos.single { it.setNum == setNum }.revisaoId
        val pedido = PedidoDeCopias(revisao, quantidade, local, protegida, conferida)
        gravado(repositorio(Escopo.PESSOAL).adicionarCopias(novaOperacao(), pedido))
    }

    /** Espera o nó existir. As contas e o banco rodam em outras threads, então nada aparece no mesmo instante. */
    protected fun esperar(condicao: SemanticsMatcher): SemanticsNodeInteraction {
        try {
            tela.waitUntil(20_000) { existe(condicao) || rolarAte(condicao) }
        } catch (e: Throwable) {
            throw AssertionError("Não apareceu: ${condicao.description}\nNa tela: ${textosNaTela()}", e)
        }
        return tela.onAllNodes(condicao)[0]
    }

    protected fun esperar(texto: String) = esperar(hasText(texto))

    protected fun esperarSumir(condicao: SemanticsMatcher) = tela.waitUntil(20_000) { !existe(condicao) }

    protected fun tocar(texto: String) = tocar(hasText(texto) or hasContentDescription(texto))

    protected fun tocar(condicao: SemanticsMatcher) {
        val no = esperar(condicao)
        try {
            no.performScrollTo()
        } catch (_: AssertionError) {
            // Fora de uma área rolável, o nó já está visível.
        }
        no.performClick()
        tela.waitForIdle()
    }

    protected val dialogo = hasAnyAncestor(isDialog())

    protected fun ir(destino: String) = tocar(hasText(destino) and hasClickAction() and naBarra)

    protected fun comExemplos() = importarNaPessoal(pacoteDeDemonstracao().comoFonte())

    protected fun escolherArquivo(conteudo: String, botao: String = "Escolher arquivo") {
        val endereco = Uri.parse("content://teste/${conteudo.hashCode()}")
        shadowOf(aplicativo.contentResolver).registerInputStreamSupplier(endereco) { conteudo.byteInputStream() }
        tocar(botao)
        cenario!!.onActivity {
            val pedido = shadowOf(it).nextStartedActivityForResult.intent
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, pedido.action)
            shadowOf(it).receiveResult(pedido, Activity.RESULT_OK, Intent().setData(endereco))
        }
    }

    protected fun tocarDuasVezes(texto: String) = tocarDuasVezes(hasText(texto))

    /** Os dois toques chegam antes de a tela reagir ao primeiro. */
    protected fun tocarDuasVezes(condicao: SemanticsMatcher) {
        val acao = esperar(condicao).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        tela.runOnUiThread { repeat(2) { check(acao()) } }
    }

    protected fun existe(condicao: SemanticsMatcher): Boolean =
        tela.onAllNodes(condicao).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    private fun rolarAte(condicao: SemanticsMatcher): Boolean {
        val listas = tela.onAllNodes(hasScrollToNodeAction())
        for (i in listas.fetchSemanticsNodes(atLeastOneRootRequired = false).indices) {
            try {
                listas[i].performScrollToNode(condicao)
                return true
            } catch (_: AssertionError) {
                // Não está nesta lista.
            }
        }
        return false
    }

    /** Número grande da ficha do alvo, junto do modo de cor a que ele se refere. */
    protected fun esperarCobertura(numero: String, modo: String) =
        esperar(hasText(numero) and hasText(modo, substring = true))

    protected fun textosNaTela(): List<String> = nos().flatMap { no ->
        no.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            no.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }

    private fun nos(unificados: Boolean = true): List<SemanticsNode> {
        fun SemanticsNode.todos(): List<SemanticsNode> = listOf(this) + children.flatMap { it.todos() }
        return tela.onAllNodes(isRoot(), useUnmergedTree = !unificados)
            .fetchSemanticsNodes(atLeastOneRootRequired = false).flatMap { it.todos() }
    }

    /** Todo alvo de toque tem pelo menos 48 dp e um rótulo, e nenhum texto está cortado. */
    protected fun conferirAcessibilidade(onde: String) {
        tela.waitForIdle()
        val problemas = ArrayList<String>()
        for (no in nos()) {
            val toca = SemanticsActions.OnClick in no.config
            // O que rolou para fora da tela tem área vazia.
            if (!toca || SemanticsProperties.Disabled in no.config || no.boundsInRoot.isEmpty) continue
            val rotulo = no.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text } +
                no.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() +
                no.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            val densidade = no.layoutInfo.density.density
            // A área de toque é recortada na borda da lista; o tamanho do nó, não.
            val largura = maxOf(no.touchBoundsInRoot.width, no.size.width.toFloat()) / densidade
            val altura = maxOf(no.touchBoundsInRoot.height, no.size.height.toFloat()) / densidade
            if (rotulo.isBlank()) problemas += "sem rótulo: ${no.config}"
            if (largura < 47.5f || altura < 47.5f) problemas += "alvo de $largura x $altura dp: $rotulo"
        }
        for (no in nos(unificados = false)) {
            val ler = no.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: continue
            val medidas = ArrayList<TextLayoutResult>()
            if (!ler(medidas)) continue
            // Nas abas que rolam a medida é refeita com outra largura; elas foram conferidas nas imagens.
            if (generateSequence(no) { it.parent }.any { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }) continue
            medidas.mapNotNull(::corte).firstOrNull()?.let {
                problemas += "texto cortado ($it): ${no.config.getOrNull(SemanticsProperties.Text)}"
            }
        }
        assertTrue("$onde:\n${problemas.joinToString("\n")}", problemas.isEmpty())
    }

    /** O que ficou de fora, ou `null`. Meio dp cobre o arredondamento entre a medida do texto e o espaço reservado. */
    private fun corte(medida: TextLayoutResult): String? {
        val tolerancia = medida.layoutInput.density.density / 2 + 1
        val linhas = 0 until medida.lineCount
        val largura = linhas.maxOfOrNull { medida.getLineRight(it) - medida.getLineLeft(it) } ?: 0f
        return when {
            medida.multiParagraph.didExceedMaxLines || linhas.any { medida.isLineEllipsized(it) } -> "linhas demais"
            medida.multiParagraph.height > medida.size.height + tolerancia ->
                "altura ${medida.multiParagraph.height} em ${medida.size.height}"
            largura > medida.size.width + tolerancia -> "largura $largura em ${medida.size.width}"
            else -> null
        }
    }

    /** Guarda a tela em `app/build/telas` para conferência visual. */
    protected fun capturar(nome: String) {
        tela.waitForIdle()
        cenario!!.onActivity { atividade ->
            val janela = atividade.window.decorView
            val imagem = Bitmap.createBitmap(janela.width, janela.height, Bitmap.Config.ARGB_8888)
            janela.draw(Canvas(imagem))
            val arquivo = File(raizDoProjeto, "app/build/telas/$nome.png").apply { parentFile!!.mkdirs() }
            arquivo.outputStream().use { imagem.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
