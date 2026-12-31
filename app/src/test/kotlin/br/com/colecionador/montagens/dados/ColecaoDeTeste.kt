package br.com.colecionador.montagens.dados

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import br.com.colecionador.core.ChavePeca
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.Item
import br.com.colecionador.montagens.catalogo.LeitorDePacote
import br.com.colecionador.montagens.catalogo.LeituraDePacote
import br.com.colecionador.montagens.catalogo.PacoteDeCatalogo
import br.com.colecionador.montagens.catalogo.comoFonte
import br.com.colecionador.montagens.dados.banco.BancoColecao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.rules.ExternalResource
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

internal val contexto: Context get() = ApplicationProvider.getApplicationContext()

/**
 * Coleção em um banco em arquivo. [reabrir] fecha o banco e cria outras instâncias sobre o mesmo arquivo, o que
 * equivale a encerrar e reiniciar o processo.
 */
internal class ColecaoDeTeste(private val arquivo: String = "teste.db") : ExternalResource() {
    /** Hora que o repositório enxerga. */
    var agora = 1_800_000_000_000L

    /** Chamado dentro da transação de importação, depois de cada etapa. */
    var aoConcluirEtapa: suspend (EtapaDaImportacao) -> Unit = {}

    lateinit var banco: BancoColecao
        private set
    lateinit var repositorio: RepositorioRoom
        private set

    override fun before() = abrir()

    override fun after() = banco.close()

    fun reabrir() {
        banco.close()
        abrir()
    }

    private fun abrir() {
        banco = BancoColecao.abrir(contexto, arquivo)
        repositorio = RepositorioRoom(
            escopo = Escopo.PESSOAL,
            banco = banco,
            relogio = { agora },
            aoConcluirEtapa = { aoConcluirEtapa(it) },
        )
    }

    suspend fun foto(): FotoColecao = repositorio.foto.first()

    suspend fun importar(pacote: JsonObject): ResultadoImportacao = repositorio.importarPacote(lerPacote(pacote))

    suspend fun revisaoDe(setNum: String): Long = foto().catalogo!!.conjuntos.single { it.setNum == setNum }.revisaoId

    /** Cadastra cópias da revisão ativa e devolve os identificadores, na ordem de cadastro. */
    suspend fun cadastrar(
        setNum: String,
        quantidade: Int = 1,
        protegida: Boolean = false,
        conferida: Boolean = true,
    ): List<String> {
        val antes = foto().copias.map { it.id }
        val pedido = PedidoDeCopias(revisaoDe(setNum), quantidade, "Caixa azul", protegida, conferida)
        gravado(repositorio.adicionarCopias(novaOperacao(), pedido))
        return foto().copias.map { it.id } - antes.toSet()
    }

    /** Tudo o que está no arquivo, lido por outra conexão e sem passar pelo Room. */
    fun conteudo(): Map<String, List<String>> = despejar(arquivo)
}

internal fun despejar(arquivo: String): Map<String, List<String>> {
    val caminho = contexto.getDatabasePath(arquivo).path
    return SQLiteDatabase.openDatabase(caminho, null, SQLiteDatabase.OPEN_READONLY).use { banco ->
        val tabelas = banco.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name", null)
            .use { cursor -> cursor.linhas { getString(0) } }
        tabelas.associateWith { tabela ->
            banco.rawQuery("SELECT * FROM `$tabela`", null).use { cursor ->
                cursor.linhas { (0 until columnCount).joinToString("|") { getString(it).orEmpty() } }.sorted()
            }
        }
    }
}

internal fun <T> Cursor.linhas(ler: Cursor.() -> T): List<T> = buildList { while (moveToNext()) add(ler()) }

internal fun lerPacote(pacote: JsonObject): PacoteDeCatalogo =
    (LeitorDePacote().ler(pacote.comoFonte()) as LeituraDePacote.Valida).pacote

/** Banco e transações rodam em threads reais, então o tempo limite também é real. */
internal fun teste(bloco: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(60.seconds, bloco) }

internal fun novaOperacao(): String = UUID.randomUUID().toString()

internal fun peca(partNum: String, corId: Int): Item = Item.Peca(ChavePeca(partNum, corId))

internal fun figura(figNum: String): Item = Item.Figura(figNum)

internal fun gravado(resultado: ResultadoEscrita) = assertEquals(ResultadoEscrita.Gravado, resultado)

internal fun jaGravado(resultado: ResultadoEscrita) = assertEquals(ResultadoEscrita.JaGravado, resultado)

internal fun recusado(motivo: MotivoRecusa, resultado: ResultadoEscrita) =
    assertEquals(ResultadoEscrita.Recusado(motivo), resultado)

/** Unidades que a cópia ainda fornece, segundo o motor. */
internal fun FotoColecao.saldo(copiaId: String, item: Item): Long {
    val estoque = estoque(FiltroEstoque(liberadas = setOf(copiaId)))
    val saldo = estoque.liberadas.single { it.origem.id == copiaId }
    return when (item) {
        is Item.Peca -> saldo.pecas[item.chave]
        is Item.Figura -> saldo.figuras[item.figNum]
    } ?: 0L
}
