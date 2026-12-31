package br.com.colecionador.montagens.dados

import android.database.sqlite.SQLiteDatabase
import br.com.colecionador.montagens.catalogo.lerJson
import br.com.colecionador.montagens.dados.banco.BancoColecao
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EsquemaTest {
    @Test
    fun `esquema versionado corresponde ao banco que o aplicativo cria`() = teste {
        criarPeloEsquema("exportado.db")

        // Na abertura o Room confere o banco com as entidades e recusa qualquer diferença.
        for (arquivo in listOf("exportado.db", "novo.db")) lerFoto(arquivo)

        val exportada = estrutura("exportado.db")
        assertTrue("O esquema exportado não tem tabelas.", exportada.any { it.startsWith("lote_avulso") })
        assertEquals(estrutura("novo.db").joinToString("\n"), exportada.joinToString("\n"))
    }

    @Test
    fun `banco sem migracao conhecida e recusado e continua intacto`() {
        criarPeloEsquema("futuro.db") {
            it.execSQL("INSERT INTO favorito (setNum) VALUES ('DEMO-A')")
            it.version = 99
        }
        assertThrows(IllegalStateException::class.java) { teste { lerFoto("futuro.db") } }
        assertEquals(listOf("DEMO-A"), despejar("futuro.db")["favorito"])
    }

    private suspend fun lerFoto(arquivo: String) {
        val banco = BancoColecao.abrir(contexto, arquivo)
        try {
            RepositorioRoom(Escopo.PESSOAL, banco).foto.first()
        } finally {
            banco.close()
        }
    }

    /**
     * Faz o que o `MigrationTestHelper` faria. Ele procura os esquemas nos assets do aplicativo, e o Android Gradle
     * Plugin não junta os deste diretório em testes locais.
     */
    private fun criarPeloEsquema(arquivo: String, depois: (SQLiteDatabase) -> Unit = {}) {
        val esquema = lerJson("app/schemas/${BancoColecao::class.java.name}/1.json").getValue("database").jsonObject
        val caminho = contexto.getDatabasePath(arquivo).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(caminho, null).use { banco ->
            for (tabela in esquema.getValue("entities").jsonArray) {
                val indices = tabela.jsonObject["indices"]?.jsonArray.orEmpty()
                for (parte in listOf(tabela) + indices) {
                    banco.execSQL(parte.texto("createSql").replace("\${TABLE_NAME}", tabela.texto("tableName")))
                }
            }
            for (comando in esquema.getValue("setupQueries").jsonArray) banco.execSQL(comando.jsonPrimitive.content)
            banco.version = esquema.getValue("version").jsonPrimitive.int
            depois(banco)
        }
    }

    private fun JsonElement.texto(campo: String) = jsonObject.getValue(campo).jsonPrimitive.content

    private fun estrutura(arquivo: String): List<String> {
        val caminho = contexto.getDatabasePath(arquivo).path
        return SQLiteDatabase.openDatabase(caminho, null, SQLiteDatabase.OPEN_READONLY).use { banco ->
            banco.rawQuery("SELECT name, sql FROM sqlite_master ORDER BY name", null)
                .use { cursor -> cursor.linhas { "${getString(0)}: ${getString(1)}" } }
        }
    }
}
