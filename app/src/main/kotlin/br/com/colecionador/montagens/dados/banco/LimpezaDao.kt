package br.com.colecionador.montagens.dados.banco

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction

/** Apaga o conteúdo de um banco inteiro. Usado só para reiniciar a demonstração. */
@Dao
internal abstract class LimpezaDao {
    /** Quem cita vem antes de quem é citado. Correções e composições saem pelas chaves estrangeiras. */
    @Transaction
    open suspend fun apagarTudo() {
        copias()
        lotes()
        operacoes()
        favoritos()
        preferencias()
        revisoes()
        pecas()
        categorias()
        cores()
        figuras()
        catalogos()
    }

    @Query("DELETE FROM copia")
    protected abstract suspend fun copias()

    @Query("DELETE FROM lote_avulso")
    protected abstract suspend fun lotes()

    @Query("DELETE FROM operacao")
    protected abstract suspend fun operacoes()

    @Query("DELETE FROM favorito")
    protected abstract suspend fun favoritos()

    @Query("DELETE FROM preferencia")
    protected abstract suspend fun preferencias()

    @Query("DELETE FROM revisao_conjunto")
    protected abstract suspend fun revisoes()

    @Query("DELETE FROM peca")
    protected abstract suspend fun pecas()

    @Query("DELETE FROM categoria")
    protected abstract suspend fun categorias()

    @Query("DELETE FROM cor")
    protected abstract suspend fun cores()

    @Query("DELETE FROM figura")
    protected abstract suspend fun figuras()

    @Query("DELETE FROM catalogo")
    protected abstract suspend fun catalogos()
}
