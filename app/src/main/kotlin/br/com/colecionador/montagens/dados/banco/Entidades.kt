package br.com.colecionador.montagens.dados.banco

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import br.com.colecionador.core.ChavePeca
import br.com.colecionador.core.Item
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.OrdemRanking

/** Metadados de um pacote importado. */
@Entity(tableName = "catalogo", indices = [Index("ativo", unique = true)])
internal data class CatalogoEntidade(
    @PrimaryKey val catalogId: String,
    val versaoDoEsquema: Int,
    val fonte: String,
    val dataDaFonte: String,
    val politica: String,
    /** SHA-256 por arquivo de entrada, em JSON. */
    val hashesDaFonte: String,
    val importadoEm: Long,
    /** `true` no catálogo em uso e `null` nos demais. O índice único aceita vários nulos e um só `true`. */
    val ativo: Boolean?,
)

/**
 * Conteúdo de um conjunto. Itens e figuras nunca mudam depois de gravados, e o número não é reaproveitado, então
 * quem guarda uma composição em memória pode confiar no [id].
 */
@Entity(tableName = "revisao_conjunto", indices = [Index("conteudoHash", unique = true), Index("setNum")])
internal data class RevisaoEntidade(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conteudoHash: String,
    val setNum: String,
    val nome: String,
    val nomePt: String?,
    val ano: Int,
    val temaId: Int,
    val totalDeclarado: Int,
    val inventarioId: Long,
    val inventarioVersao: Int,
    val totalPecas: Long,
    val totalSobressalentes: Long,
    /** `null` quando as figuras não foram verificadas. */
    val totalFiguras: Long?,
    /** Faz parte do catálogo ativo. */
    val disponivel: Boolean,
)

@Entity(
    tableName = "composicao_peca",
    primaryKeys = ["revisaoId", "partNum", "corId", "sobressalente"],
    foreignKeys = [
        ForeignKey(RevisaoEntidade::class, ["id"], ["revisaoId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(PecaEntidade::class, ["partNum"], ["partNum"]),
        ForeignKey(CorEntidade::class, ["id"], ["corId"]),
    ],
    indices = [Index("partNum", "corId"), Index("corId")],
)
internal data class ComposicaoPecaEntidade(
    val revisaoId: Long,
    val partNum: String,
    val corId: Int,
    val sobressalente: Boolean,
    val quantidade: Long,
)

@Entity(
    tableName = "composicao_figura",
    primaryKeys = ["revisaoId", "figNum"],
    foreignKeys = [
        ForeignKey(RevisaoEntidade::class, ["id"], ["revisaoId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FiguraEntidade::class, ["figNum"], ["figNum"]),
    ],
    indices = [Index("figNum")],
)
internal data class ComposicaoFiguraEntidade(val revisaoId: Long, val figNum: String, val quantidade: Long)

@Entity(tableName = "categoria")
internal data class CategoriaEntidade(@PrimaryKey val id: Int, val nome: String, val nomePt: String?)

@Entity(tableName = "cor")
internal data class CorEntidade(
    @PrimaryKey val id: Int,
    val nome: String,
    val nomePt: String?,
    val rgb: String,
    val transparente: Boolean,
)

@Entity(
    tableName = "peca",
    foreignKeys = [ForeignKey(CategoriaEntidade::class, ["id"], ["categoriaId"])],
    indices = [Index("categoriaId")],
)
internal data class PecaEntidade(
    @PrimaryKey val partNum: String,
    val nome: String,
    val nomePt: String?,
    val categoriaId: Int,
)

@Entity(tableName = "figura")
internal data class FiguraEntidade(@PrimaryKey val figNum: String, val nome: String, val nomePt: String?)

/** Exemplar físico. A chave estrangeira impede apagar a revisão enquanto a cópia existir, mesmo removida. */
@Entity(
    tableName = "copia",
    foreignKeys = [ForeignKey(RevisaoEntidade::class, ["id"], ["revisaoId"])],
    indices = [Index("id", unique = true), Index("revisaoId")],
)
internal data class CopiaEntidade(
    /** Ordem de cadastro. */
    @PrimaryKey(autoGenerate = true) val ordem: Long = 0,
    val id: String,
    val revisaoId: Long,
    val localizacao: String,
    val protegida: Boolean,
    val conferida: Boolean,
    val criadaEm: Long,
    /** Preenchido quando a pessoa remove a cópia, que ainda pode ser restaurada. */
    val removidaEm: Long? = null,
)

/** Linha do livro de correções. Nunca é alterada: um estorno é outra linha, apontando para a que desfaz. */
@Entity(
    tableName = "correcao",
    foreignKeys = [
        ForeignKey(OperacaoEntidade::class, ["id"], ["operacaoId"]),
        ForeignKey(CopiaEntidade::class, ["id"], ["copiaId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CorrecaoEntidade::class, ["operacaoId"], ["estornaId"]),
    ],
    indices = [Index("operacaoId", unique = true), Index("copiaId"), Index("estornaId", unique = true)],
)
internal data class CorrecaoEntidade(
    @PrimaryKey(autoGenerate = true) val sequencia: Long = 0,
    /** Operação que criou a linha. Serve de identificador, porque cada operação cria no máximo uma correção. */
    val operacaoId: String,
    val copiaId: String,
    @Embedded val item: ChaveDeItem,
    /** Positiva retira unidades da cópia, negativa devolve. */
    val perda: Long,
    val motivo: String,
    val estornaId: String?,
    val criadaEm: Long,
)

/** Unidades fora das cópias. Os nomes do cadastro ficam aqui para que o lote não dependa do catálogo. */
@Entity(tableName = "lote_avulso", indices = [Index("id", unique = true)])
internal data class LoteEntidade(
    /** Ordem de cadastro. */
    @PrimaryKey(autoGenerate = true) val ordem: Long = 0,
    val id: String,
    @Embedded val item: ChaveDeItem,
    val quantidade: Long,
    val localizacao: String,
    val conferido: Boolean,
    val nomeDoItem: String,
    val nomeDaCor: String?,
    val criadoEm: Long,
    /** Preenchido quando a pessoa remove o lote, que ainda pode ser restaurado. */
    val removidoEm: Long? = null,
)

/** Identificador de uma gravação já aplicada. */
@Entity(tableName = "operacao")
internal data class OperacaoEntidade(@PrimaryKey val id: String, val aplicadaEm: Long)

@Entity(tableName = "favorito")
internal data class FavoritoEntidade(@PrimaryKey val setNum: String)

/** Linha única com as escolhas de montagem deste banco. */
@Entity(tableName = "preferencia")
internal data class PreferenciaEntidade(
    val modo: ModoCor,
    val ordem: OrdemRanking,
    val ocultarCadastrados: Boolean,
    val somenteFavoritos: Boolean,
    val somenteConferidas: Boolean,
    @PrimaryKey val id: Int = 1,
)

/** Peça e cor, ou figura. Só uma das duas formas é preenchida. */
internal data class ChaveDeItem(val partNum: String?, val corId: Int?, val figNum: String?) {
    fun paraItem(): Item =
        if (figNum != null) Item.Figura(figNum) else Item.Peca(ChavePeca(checkNotNull(partNum), checkNotNull(corId)))

    companion object {
        fun de(item: Item): ChaveDeItem = when (item) {
            is Item.Peca -> ChaveDeItem(item.chave.partNum, item.chave.corId, figNum = null)
            is Item.Figura -> ChaveDeItem(partNum = null, corId = null, item.figNum)
        }
    }
}
