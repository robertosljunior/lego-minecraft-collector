package br.com.colecionador.montagens.dados.banco

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

/** O que a pessoa possui: cópias, correções e lotes avulsos. */
@Dao
internal interface ColecaoDao {
    /** Devolve -1 se a operação já tinha sido aplicada. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun registrarOperacao(operacao: OperacaoEntidade): Long

    // Cópias

    @Insert
    suspend fun inserirCopias(copias: List<CopiaEntidade>)

    @Update
    suspend fun atualizarCopia(copia: CopiaEntidade)

    /** Inclusive se tiver sido removida. */
    @Query("SELECT * FROM copia WHERE id = :id")
    suspend fun copia(id: String): CopiaEntidade?

    @Query("SELECT * FROM copia WHERE removidaEm IS NULL ORDER BY ordem")
    suspend fun copias(): List<CopiaEntidade>

    /** As correções saem junto, pela chave estrangeira. */
    @Query("DELETE FROM copia WHERE removidaEm < :limite")
    suspend fun descartarCopiasRemovidasAntesDe(limite: Long)

    // Correções

    @Insert
    suspend fun inserirCorrecao(correcao: CorrecaoEntidade)

    @Query("SELECT * FROM correcao WHERE operacaoId = :id")
    suspend fun correcao(id: String): CorrecaoEntidade?

    @Query("SELECT EXISTS(SELECT 1 FROM correcao WHERE estornaId = :id)")
    suspend fun foiEstornada(id: String): Boolean

    @Query(
        """
        SELECT correcao.* FROM correcao JOIN copia ON copia.id = correcao.copiaId
        WHERE copia.removidaEm IS NULL ORDER BY correcao.sequencia
        """,
    )
    suspend fun correcoes(): List<CorrecaoEntidade>

    /** Unidades perdidas de um item, já descontado o que voltou. */
    @Query(
        """
        SELECT COALESCE(SUM(perda), 0) FROM correcao
        WHERE copiaId = :copiaId AND partNum IS :partNum AND corId IS :corId AND figNum IS :figNum
        """,
    )
    suspend fun perdas(copiaId: String, partNum: String?, corId: Int?, figNum: String?): Long

    // Lotes avulsos

    @Insert
    suspend fun inserirLote(lote: LoteEntidade)

    @Update
    suspend fun atualizarLote(lote: LoteEntidade)

    /** Inclusive se tiver sido removido. */
    @Query("SELECT * FROM lote_avulso WHERE id = :id")
    suspend fun lote(id: String): LoteEntidade?

    @Query("SELECT * FROM lote_avulso WHERE removidoEm IS NULL ORDER BY ordem")
    suspend fun lotes(): List<LoteEntidade>

    @Query("DELETE FROM lote_avulso WHERE removidoEm < :limite")
    suspend fun descartarLotesRemovidosAntesDe(limite: Long)
}
