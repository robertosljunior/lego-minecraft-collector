package br.com.colecionador.montagens.catalogo

/**
 * Pacote de catálogo já validado. Só o leitor de pacotes cria instâncias, então quem recebe um [PacoteDeCatalogo]
 * pode gravá-lo sem repetir a validação. O formato está em docs/CONTRATOS.md.
 */
class PacoteDeCatalogo internal constructor(
    val catalogId: String,
    val versaoDoEsquema: Int,
    val fonte: String,
    /** Data da fonte no formato `AAAA-MM-DD`. */
    val dataDaFonte: String,
    val politica: String,
    /** SHA-256 por arquivo de entrada. */
    val hashesDaFonte: Map<String, String>,
    val categorias: List<CategoriaDoPacote>,
    val cores: List<CorDoPacote>,
    val pecas: List<PecaDoPacote>,
    val figuras: List<FiguraDoPacote>,
    val conjuntos: List<ConjuntoDoPacote>,
)

data class CategoriaDoPacote(val id: Int, val nome: String, val nomePt: String?)

data class CorDoPacote(val id: Int, val nome: String, val nomePt: String?, val rgb: String, val transparente: Boolean)

data class PecaDoPacote(val partNum: String, val nome: String, val nomePt: String?, val categoriaId: Int)

data class FiguraDoPacote(val figNum: String, val nome: String, val nomePt: String?)

data class ConjuntoDoPacote(
    val setNum: String,
    val nome: String,
    val nomePt: String?,
    val ano: Int,
    val temaId: Int,
    val totalDeclarado: Int,
    val inventarioId: Long,
    val inventarioVersao: Int,
    val itens: List<ItemDoPacote>,
    /** `null` quando a fonte não informou as figuras. */
    val figuras: List<FiguraDoConjunto>?,
)

data class ItemDoPacote(val partNum: String, val corId: Int, val quantidade: Int, val sobressalente: Boolean)

data class FiguraDoConjunto(val figNum: String, val quantidade: Int)

/** Motivos de recusa, na mesma nomenclatura de docs/CONTRATOS.md. */
enum class CodigoDeErro {
    ARQUIVO_GRANDE,
    ARQUIVO_ILEGIVEL,
    VERSAO_DESCONHECIDA,
    POLITICA_DESCONHECIDA,
    CAMPO_INVALIDO,
    QUANTIDADE_INVALIDA,
    DUPLICADO,
    REFERENCIA_QUEBRADA,
    TOTAL_DIVERGENTE,
    IDENTIFICADOR_DIVERGENTE,
    SEM_CONJUNTOS,
}

/** Primeiro problema encontrado. [mensagem] está em português e cita o código afetado. */
data class ErroDePacote(val codigo: CodigoDeErro, val mensagem: String)
