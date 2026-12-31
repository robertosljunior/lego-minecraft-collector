package br.com.colecionador.montagens.dados.banco

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction

/** Esquema único da coleção pessoal e da demonstração, cada uma no seu arquivo. */
@Database(
    entities = [
        CatalogoEntidade::class,
        RevisaoEntidade::class,
        ComposicaoPecaEntidade::class,
        ComposicaoFiguraEntidade::class,
        CategoriaEntidade::class,
        CorEntidade::class,
        PecaEntidade::class,
        FiguraEntidade::class,
        CopiaEntidade::class,
        CorrecaoEntidade::class,
        LoteEntidade::class,
        OperacaoEntidade::class,
        FavoritoEntidade::class,
        PreferenciaEntidade::class,
    ],
    version = 1,
    exportSchema = true,
)
internal abstract class BancoColecao : RoomDatabase() {
    abstract fun catalogo(): CatalogoDao

    abstract fun colecao(): ColecaoDao

    abstract fun escolhas(): EscolhasDao

    abstract fun limpeza(): LimpezaDao

    companion object {
        /**
         * Não habilita recriação destrutiva. Se um dia faltar uma migração, abrir o banco falha e a coleção continua
         * no arquivo.
         */
        fun abrir(contexto: Context, nome: String): BancoColecao =
            Room.databaseBuilder(contexto, BancoColecao::class.java, nome).build()
    }
}

/**
 * Transação que preserva a causa da falha. Quando acaba o espaço, o SQLite pode desfazer a transação por conta
 * própria. O `ROLLBACK` seguinte então falha, e o erro dele tomaria o lugar do original.
 */
internal suspend fun <R> BancoColecao.emTransacao(acao: suspend () -> R): R {
    var causa: Throwable? = null
    try {
        return withTransaction {
            try {
                acao()
            } catch (e: Throwable) {
                causa = e
                throw e
            }
        }
    } catch (e: SQLiteException) {
        throw causa ?: e
    }
}
