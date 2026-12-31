package br.com.colecionador.montagens.dados

import android.content.Context
import androidx.core.content.edit
import br.com.colecionador.core.AlteracoesTemporarias
import br.com.colecionador.core.Comparacao
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.Item
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.comparar
import br.com.colecionador.core.simular
import br.com.colecionador.montagens.ArquivosLocais
import br.com.colecionador.montagens.Dependencias
import br.com.colecionador.montagens.Despachantes
import br.com.colecionador.montagens.MontagensApp
import br.com.colecionador.montagens.catalogo.pacoteVariado
import br.com.colecionador.montagens.dependencias
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DependenciasTest {
    private lateinit var dependencias: Dependencias

    private val pessoal get() = dependencias.repositorio(Escopo.PESSOAL)
    private val demonstracao get() = dependencias.repositorio(Escopo.DEMONSTRACAO)
    private val azul = peca("3001", 1)
    private val vermelha = peca("3001", 4)

    @Before
    fun abrir() {
        dependencias = Dependencias(contexto)
    }

    @After
    fun fechar() = dependencias.close()

    private fun reabrir() {
        fechar()
        abrir()
    }

    @Test
    fun `demonstracao com duas caixas do inicio ao fim`() = teste {
        assertEquals(ResultadoImportacao.Importado(2), dependencias.entrarNaDemonstracao())
        val inicial = demonstracao.foto.first()
        assertTrue(inicial.colecaoVazia)
        assertEquals(listOf("DEMO-A", "DEMO-B"), inicial.catalogo!!.conjuntos.map { it.setNum })

        val pedido = PedidoDeCopias(revisaoDaTorre(), 1, "", protegida = false, conferida = true)
        gravado(demonstracao.adicionarCopias(novaOperacao(), pedido))
        assertEquals("3/5 4/5 1/2", consultarPonte())

        gravado(demonstracao.adicionarLote(novaOperacao(), PedidoDeLote(azul, 1, "", conferido = true)))
        assertEquals("4/5 5/5 1/2", consultarPonte())

        val torre = demonstracao.foto.first().copias.single().id
        gravado(demonstracao.alterarCopia(novaOperacao(), torre, AlteracaoDeCopia(protegida = true)))
        assertEquals("1/5 1/5 0/2", consultarPonte())

        assertEquals("4/5 5/5 1/2", consultarPonte(AlteracoesTemporarias(liberar = setOf(torre))))

        reabrir()
        assertEquals(Escopo.DEMONSTRACAO, dependencias.escopoAtual.value)
        assertEquals("1/5 1/5 0/2", consultarPonte())
    }

    private suspend fun revisaoDaTorre() = demonstracao.foto.first().catalogo!!.conjuntos.first().revisaoId

    /** Exatas, com outras cores e figuras, na coleção que o aplicativo está mostrando. */
    private suspend fun consultarPonte(alteracoes: AlteracoesTemporarias = AlteracoesTemporarias()): String {
        val foto = dependencias.repositorio(dependencias.escopoAtual.value).foto.first()
        val ponte = foto.inventarioDe(foto.catalogo!!.conjuntos.single { it.setNum == "DEMO-B" })
        val estoque = foto.estoque(FiltroEstoque())
        fun Comparacao.resumo() = "$exatas/$necessarias $atendidasQualquerCor/$necessarias " +
            "$figurasAtendidas/$figurasNecessarias"
        val simulacao = simular(estoque, alteracoes, ponte, ModoCor.EXATA)
        assertEquals(comparar(estoque, ponte, ModoCor.EXATA).resumo(), simulacao.antes.resumo())
        return simulacao.depois.resumo()
    }

    @Test
    fun `usar, reiniciar e sair da demonstracao nao muda a colecao pessoal`() = teste {
        montarColecaoPessoal()
        val antes = pessoal.foto.first()
        val preferencias = pessoal.preferencias.first()
        fechar()
        val conteudo = despejar("pessoal.db")
        val arquivos = arquivosPessoais()
        assertTrue("pessoal.db" in arquivos)
        abrir()

        dependencias.entrarNaDemonstracao()
        usarDemonstracao()
        assertEquals(ResultadoImportacao.Importado(2), dependencias.reiniciarDemonstracao())
        usarDemonstracao()
        dependencias.sairDaDemonstracao()

        assertEquals(Escopo.PESSOAL, dependencias.escopoAtual.value)
        assertEquals("O banco pessoal nem chegou a ser aberto.", arquivos, arquivosPessoais())
        val depois = pessoal.foto.first()
        assertEquals(antes.copias, depois.copias)
        assertEquals(antes.correcoes, depois.correcoes)
        assertEquals(antes.lotes, depois.lotes)
        assertEquals(antes.favoritos, depois.favoritos)
        assertEquals(antes.catalogo, depois.catalogo)
        assertEquals(preferencias, pessoal.preferencias.first())
        assertEquals(conteudo, despejar("pessoal.db"))
        assertEquals("A demonstração continua como foi deixada.", 1, demonstracao.foto.first().copias.size)
    }

    private suspend fun montarColecaoPessoal() {
        assertEquals(ResultadoImportacao.Importado(3), pessoal.importarPacote(lerPacote(pacoteVariado())))
        val conjunto = pessoal.foto.first().catalogo!!.conjuntos.first()
        val pedido = PedidoDeCopias(conjunto.revisaoId, 2, "Estante", protegida = true, conferida = true)
        gravado(pessoal.adicionarCopias(novaOperacao(), pedido))
        val foto = pessoal.foto.first()
        val item = Item.Peca(foto.inventarioDe(conjunto).pecas.keys.first())
        gravado(pessoal.registrarPerda(novaOperacao(), foto.copias.first().id, item, 1, "caiu"))
        gravado(pessoal.adicionarLote(novaOperacao(), PedidoDeLote(item, 3, "Pote", conferido = false)))
        pessoal.definirFavorito(conjunto.setNum, true)
        pessoal.salvarPreferencias(PreferenciasMontagem(modo = ModoCor.QUALQUER_COR))
    }

    private suspend fun usarDemonstracao() {
        val pedido = PedidoDeCopias(revisaoDaTorre(), 1, "", protegida = false, conferida = false)
        gravado(demonstracao.adicionarCopias(novaOperacao(), pedido))
        val torre = demonstracao.foto.first().copias.single().id
        val perda = novaOperacao()
        gravado(demonstracao.registrarPerda(perda, torre, vermelha, 1, ""))
        gravado(demonstracao.estornarCorrecao(novaOperacao(), perda))
        gravado(demonstracao.adicionarLote(novaOperacao(), PedidoDeLote(azul, 2, "", conferido = true)))
        demonstracao.definirFavorito("DEMO-B", true)
        demonstracao.salvarPreferencias(PreferenciasMontagem(somenteConferidas = true))
    }

    private fun arquivosPessoais(): Map<String, Int> {
        val pasta = checkNotNull(contexto.getDatabasePath("pessoal.db").parentFile)
        return pasta.listFiles { arquivo -> arquivo.name.startsWith("pessoal") }.orEmpty()
            .associate { it.name to it.readBytes().contentHashCode() }
    }

    @Test
    fun `reiniciar volta ao estado inicial e avisa quem ja observava`() = teste {
        dependencias.entrarNaDemonstracao()
        usarDemonstracao()
        val usada = CompletableDeferred<FotoColecao>()
        val recomecada = CompletableDeferred<FotoColecao>()
        val coleta = launch {
            demonstracao.foto.collect { if (it.colecaoVazia) recomecada.complete(it) else usada.complete(it) }
        }
        usada.await()

        assertEquals(ResultadoImportacao.Importado(2), dependencias.reiniciarDemonstracao())

        val foto = recomecada.await()
        coleta.cancelAndJoin()
        assertEquals(emptyList<CorrecaoInfo>(), foto.correcoes)
        assertEquals(emptySet<String>(), foto.favoritos)
        assertEquals(listOf("DEMO-A", "DEMO-B"), foto.catalogo!!.conjuntos.map { it.setNum })
        assertEquals(PreferenciasMontagem(), demonstracao.preferencias.first())
        assertEquals(Escopo.DEMONSTRACAO, dependencias.escopoAtual.value)
        assertEquals("0/5 0/5 0/2", consultarPonte())
    }

    @Test
    fun `entrar de novo mantem o que ja foi feito na demonstracao`() = teste {
        val entradas = List(4) { async(Dispatchers.Default) { dependencias.entrarNaDemonstracao() } }.awaitAll()
        assertEquals(1, entradas.count { it == ResultadoImportacao.Importado(2) })
        assertEquals(3, entradas.count { it == ResultadoImportacao.SemAlteracao })
        usarDemonstracao()
        dependencias.sairDaDemonstracao()
        reabrir()
        assertEquals(Escopo.PESSOAL, dependencias.escopoAtual.value)

        assertEquals(ResultadoImportacao.SemAlteracao, dependencias.entrarNaDemonstracao())
        assertEquals(1, demonstracao.foto.first().copias.size)
    }

    @Test
    fun `falha ao gravar os exemplos mantem o escopo atual`() = teste {
        val caminho = contexto.getDatabasePath("demonstracao.db")
        assertTrue(caminho.mkdirs())

        val falhou = ResultadoImportacao.Falhou(MotivoRecusa.FALHA_DE_GRAVACAO)
        assertEquals(falhou, dependencias.entrarNaDemonstracao())
        assertEquals(falhou, dependencias.reiniciarDemonstracao())
        assertEquals(Escopo.PESSOAL, dependencias.escopoAtual.value)

        assertTrue(caminho.delete())
        assertEquals(ResultadoImportacao.Importado(2), dependencias.entrarNaDemonstracao())
        assertEquals(Escopo.DEMONSTRACAO, dependencias.escopoAtual.value)
    }

    @Test
    fun `escopo gravado que o aplicativo nao conhece volta para a colecao pessoal`() {
        contexto.getSharedPreferences("montagens", Context.MODE_PRIVATE).edit { putString("escopo", "OUTRO") }
        reabrir()
        assertEquals(Escopo.PESSOAL, dependencias.escopoAtual.value)
    }

    @Test
    fun `cada escopo tem um so repositorio`() {
        assertSame(pessoal, pessoal)
        assertSame(demonstracao, demonstracao)
        assertNotSame(pessoal, demonstracao)
        assertEquals(listOf(Escopo.PESSOAL, Escopo.DEMONSTRACAO), listOf(pessoal.escopo, demonstracao.escopo))
    }

    @Test
    fun `aplicativo do manifesto entrega as dependencias`() {
        val doAplicativo = contexto.dependencias
        assertSame((contexto as MontagensApp).dependencias, doAplicativo)
        doAplicativo.close()
    }

    @Test
    @Config(application = AplicativoDeTeste::class)
    fun `teste de tela troca as dependencias pelo aplicativo`() = teste {
        contexto.dependencias.use {
            assertEquals(ResultadoImportacao.Importado(2), it.entrarNaDemonstracao())
        }
        assertEquals(listOf("outra-demonstracao.db"), contexto.databaseList().filter { it.endsWith(".db") })
    }

    class AplicativoDeTeste : MontagensApp() {
        override val dependencias by lazy {
            Dependencias(
                contexto = this,
                despachantes = Despachantes(io = Dispatchers.Default, calculo = Dispatchers.Unconfined),
                arquivos = ArquivosLocais("outra-pessoal.db", "outra-demonstracao.db", "outras-preferencias"),
            )
        }
    }
}
