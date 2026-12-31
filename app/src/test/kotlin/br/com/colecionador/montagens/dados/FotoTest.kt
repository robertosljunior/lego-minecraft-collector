package br.com.colecionador.montagens.dados

import androidx.room.Room
import br.com.colecionador.core.Candidato
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.montagens.catalogo.assinado
import br.com.colecionador.montagens.catalogo.com
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import br.com.colecionador.montagens.dados.banco.BancoColecao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class FotoTest {
    @get:Rule
    internal val colecao = ColecaoDeTeste()

    private val repositorio get() = colecao.repositorio

    @Test
    fun `banco novo tem uma foto vazia`() = teste {
        val foto = colecao.foto()
        assertNull(foto.catalogo)
        assertTrue(foto.colecaoVazia)
        assertEquals(Dicionario.VAZIO, foto.dicionario)
        assertEquals(emptyList<Candidato>(), foto.candidatos())
        assertEquals(0L, foto.estoque(FiltroEstoque()).totalPecas)
    }

    @Test
    fun `foto e reemitida a cada mudanca`() = teste {
        val fotos = Channel<FotoColecao>(Channel.UNLIMITED)
        val coleta = launch { repositorio.foto.collect(fotos::send) }
        suspend fun aguardar(condicao: suspend (FotoColecao) -> Boolean) = fotos.receiveAsFlow().first(condicao)

        aguardar { it.catalogo == null }
        colecao.importar(pacoteDeDemonstracao())
        aguardar { it.catalogo?.conjuntos?.size == 2 }
        val (torre) = colecao.cadastrar("DEMO-A")
        aguardar { it.copias.size == 1 }
        gravado(repositorio.registrarPerda(novaOperacao(), torre, peca("3001", 4), 1, ""))
        aguardar { it.correcoes.size == 1 }
        gravado(repositorio.adicionarLote(novaOperacao(), PedidoDeLote(peca("3001", 1), 1, "", conferido = true)))
        aguardar { it.lotes.size == 1 }
        repositorio.definirFavorito("DEMO-A", true)
        aguardar { it.favoritos == setOf("DEMO-A") }
        colecao.importar(pacoteDeDemonstracao().com("parts/0/namePt", "Bloco grande").assinado())
        aguardar { it.dicionario.pecas.getValue("3001").nome.exibido == "Bloco grande" }
        gravado(repositorio.removerCopia(novaOperacao(), torre))
        val ultima = aguardar { it.copias.isEmpty() }

        assertEquals(1L, ultima.estoque(FiltroEstoque()).totalPecas)
        coleta.cancelAndJoin()
    }

    @Test
    fun `foto nunca mostra uma gravacao pela metade`() = teste {
        colecao.importar(pacoteDeDemonstracao())
        val pedido = PedidoDeCopias(colecao.revisaoDe("DEMO-A"), 7, "", protegida = false, conferida = true)
        val totais = Channel<Int>(Channel.UNLIMITED)
        val coleta = launch(Dispatchers.Default) { repositorio.foto.collect { totais.send(it.copias.size) } }

        List(10) { async(Dispatchers.Default) { repositorio.adicionarCopias(novaOperacao(), pedido) } }.awaitAll()

        val vistos = totais.receiveAsFlow().transformWhile { emit(it); it < 70 }.toList()
        assertEquals(emptyList<Int>(), vistos.filter { it % pedido.quantidade != 0 })
        assertEquals(vistos.sorted(), vistos)
        coleta.cancelAndJoin()
    }

    @Test
    fun `gravacao no meio da leitura fica para a foto seguinte`() = teste {
        lateinit var repositorio: RepositorioRoom
        val renomeado = lerPacote(pacoteDeDemonstracao().com("parts/0/namePt", "Bloco grande").assinado())
        var gravacao: Thread? = null
        var interferir = false
        val banco = bancoObservado { sql ->
            if (interferir && "FROM catalogo" in sql) {
                interferir = false
                gravacao = thread { runBlocking { repositorio.importarPacote(renomeado) } }
                // Sem a transação, a gravação terminaria neste intervalo e a foto misturaria os dois catálogos.
                gravacao.join(500)
            }
        }
        repositorio = RepositorioRoom(Escopo.PESSOAL, banco)
        suspend fun catalogoENome() = repositorio.foto.first().let { foto ->
            foto.catalogo!!.catalogId to foto.dicionario.pecas.getValue("3001").nome.exibido
        }
        repositorio.importarPacote(lerPacote(pacoteDeDemonstracao()))
        val antes = catalogoENome()
        interferir = true

        assertEquals(antes, catalogoENome())
        checkNotNull(gravacao).join()
        assertEquals(renomeado.catalogId to "Bloco grande", catalogoENome())
        banco.close()
    }

    @Test
    fun `composicao vem em lote e so uma vez por revisao`() = teste {
        val consultas = CopyOnWriteArrayList<String>()
        val banco = bancoObservado { consultas += it }
        val repositorio = RepositorioRoom(Escopo.PESSOAL, banco)
        suspend fun consultasDaFoto(): Pair<Int, Int> {
            consultas.clear()
            val foto = repositorio.foto.first()
            for (conjunto in foto.catalogo!!.conjuntos) {
                assertEquals(conjunto.totalPecas, foto.inventarioDe(conjunto).totalPecas)
                assertEquals(conjunto.totalFiguras, foto.inventarioDe(conjunto).totalFiguras)
            }
            return consultas.count { "FROM composicao_" in it } to consultas.size
        }
        repositorio.importarPacote(lerPacote(pacoteComConjuntos(250)))

        val (composicoes, total) = consultasDaFoto()
        assertEquals("Três lotes de até cem revisões, para peças e figuras.", 6, composicoes)
        assertEquals("As revisões conhecidas não voltam ao banco.", 0 to total - 6, consultasDaFoto())

        val revisao = repositorio.foto.first().catalogo!!.conjuntos.first().revisaoId
        val pedido = PedidoDeCopias(revisao, 100, "", protegida = false, conferida = true)
        gravado(repositorio.adicionarCopias(novaOperacao(), pedido))
        assertEquals("O número de consultas não depende do de cópias.", 0 to total - 6, consultasDaFoto())

        val revisado = pacoteComConjuntos(250).com("sets/7/parts/1/quantity", 9).com("sets/7/totals/parts", 10)
        repositorio.importarPacote(lerPacote(revisado.assinado()))
        assertEquals("Só a revisão nova é consultada.", 2 to total - 4, consultasDaFoto())
        banco.close()
    }

    /** Banco que avisa antes de cada consulta do aplicativo. */
    private fun bancoObservado(aoConsultar: (String) -> Unit): BancoColecao =
        Room.databaseBuilder(contexto, BancoColecao::class.java, "observado.db")
            .setQueryCallback(
                { sql, _ ->
                    // O rastreador de mudanças do Room também faz consultas, em outro momento.
                    if (sql.startsWith("SELECT") && "room_table_modification_log" !in sql) aoConsultar(sql)
                },
                Runnable::run,
            )
            .build()

    /** Conjuntos fictícios com o conteúdo da torre de demonstração. */
    private fun pacoteComConjuntos(total: Int): JsonObject {
        val demonstracao = pacoteDeDemonstracao()
        val torre = demonstracao.getValue("sets").jsonArray.first().jsonObject
        return demonstracao.com("sets", JsonArray(List(total) { torre.com("setNum", "LOTE-$it") })).assinado()
    }
}
