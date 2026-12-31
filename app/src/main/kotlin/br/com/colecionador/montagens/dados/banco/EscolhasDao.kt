package br.com.colecionador.montagens.dados.banco

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Favoritos e preferências de montagem deste banco. */
@Dao
internal interface EscolhasDao {
    @Query("SELECT setNum FROM favorito")
    suspend fun favoritos(): List<String>

    @Upsert
    suspend fun marcarFavorito(favorito: FavoritoEntidade)

    @Query("DELETE FROM favorito WHERE setNum = :setNum")
    suspend fun desmarcarFavorito(setNum: String)

    @Query("SELECT * FROM preferencia")
    fun preferencia(): Flow<PreferenciaEntidade?>

    @Upsert
    suspend fun gravarPreferencia(preferencia: PreferenciaEntidade)
}
