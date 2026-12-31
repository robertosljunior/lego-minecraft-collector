package br.com.colecionador.montagens.dados.banco

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert

/** Catálogo ativo, revisões de conjunto e nomes. */
@Dao
internal interface CatalogoDao {
    @Query("SELECT * FROM catalogo WHERE ativo = 1")
    suspend fun ativo(): CatalogoEntidade?

    @Query("UPDATE catalogo SET ativo = NULL WHERE ativo = 1")
    suspend fun desativar()

    @Upsert
    suspend fun gravar(catalogo: CatalogoEntidade)

    // Revisões

    /** As do catálogo ativo e as que alguma cópia presente cita. */
    @Query(
        """
        SELECT * FROM revisao_conjunto
        WHERE disponivel = 1 OR id IN (SELECT revisaoId FROM copia WHERE removidaEm IS NULL)
        ORDER BY setNum, id
        """,
    )
    suspend fun revisoesEmUso(): List<RevisaoEntidade>

    @Query("SELECT id, setNum, conteudoHash, disponivel FROM revisao_conjunto")
    suspend fun identidades(): List<IdentidadeDaRevisao>

    @Query("SELECT EXISTS(SELECT 1 FROM revisao_conjunto WHERE id = :revisaoId)")
    suspend fun existeRevisao(revisaoId: Long): Boolean

    @Insert
    suspend fun inserirRevisao(revisao: RevisaoEntidade): Long

    @Insert
    suspend fun inserirPecas(linhas: List<ComposicaoPecaEntidade>)

    @Insert
    suspend fun inserirFiguras(linhas: List<ComposicaoFiguraEntidade>)

    @Query("UPDATE revisao_conjunto SET disponivel = 0 WHERE disponivel = 1")
    suspend fun retirarTodasDoCatalogo()

    @Query("UPDATE revisao_conjunto SET disponivel = 1 WHERE id = :revisaoId")
    suspend fun publicar(revisaoId: Long)

    /** Vale para todas as revisões do conjunto, porque são a mesma caixa com listas de peças diferentes. */
    @Query(
        """
        UPDATE revisao_conjunto
        SET nome = :nome, nomePt = :nomePt, ano = :ano, temaId = :temaId, totalDeclarado = :totalDeclarado
        WHERE setNum = :setNum
        """,
    )
    suspend fun atualizarDescricao(
        setNum: String,
        nome: String,
        nomePt: String?,
        ano: Int,
        temaId: Int,
        totalDeclarado: Int,
    )

    @Query(
        "DELETE FROM revisao_conjunto WHERE disponivel = 0 AND NOT EXISTS " +
            "(SELECT 1 FROM copia WHERE copia.revisaoId = revisao_conjunto.id)",
    )
    suspend fun apagarRevisoesSemUso()

    // Composição, sempre de várias revisões por vez

    @Query("SELECT * FROM composicao_peca WHERE sobressalente = 0 AND revisaoId IN (:revisoes)")
    suspend fun pecasDiretas(revisoes: List<Long>): List<ComposicaoPecaEntidade>

    @Query("SELECT * FROM composicao_figura WHERE revisaoId IN (:revisoes)")
    suspend fun figurasDasRevisoes(revisoes: List<Long>): List<ComposicaoFiguraEntidade>

    @Query(
        """
        SELECT quantidade FROM composicao_peca
        WHERE revisaoId = :revisaoId AND partNum = :partNum AND corId = :corId AND sobressalente = 0
        """,
    )
    suspend fun quantidadeDaPeca(revisaoId: Long, partNum: String, corId: Int): Long?

    @Query("SELECT quantidade FROM composicao_figura WHERE revisaoId = :revisaoId AND figNum = :figNum")
    suspend fun quantidadeDaFigura(revisaoId: Long, figNum: String): Long?

    // Nomes

    @Upsert
    suspend fun gravarCategorias(categorias: List<CategoriaEntidade>)

    @Upsert
    suspend fun gravarCores(cores: List<CorEntidade>)

    @Upsert
    suspend fun gravarPecas(pecas: List<PecaEntidade>)

    @Upsert
    suspend fun gravarFiguras(figuras: List<FiguraEntidade>)

    @Query("SELECT * FROM categoria")
    suspend fun categorias(): List<CategoriaEntidade>

    @Query("SELECT * FROM cor")
    suspend fun cores(): List<CorEntidade>

    @Query("SELECT * FROM peca")
    suspend fun pecas(): List<PecaEntidade>

    @Query("SELECT * FROM figura")
    suspend fun figuras(): List<FiguraEntidade>

    @Query("SELECT * FROM cor WHERE id = :id")
    suspend fun cor(id: Int): CorEntidade?

    @Query("SELECT * FROM peca WHERE partNum = :partNum")
    suspend fun peca(partNum: String): PecaEntidade?

    @Query("SELECT * FROM figura WHERE figNum = :figNum")
    suspend fun figura(figNum: String): FiguraEntidade?
}

internal data class IdentidadeDaRevisao(
    val id: Long,
    val setNum: String,
    val conteudoHash: String,
    val disponivel: Boolean,
)
