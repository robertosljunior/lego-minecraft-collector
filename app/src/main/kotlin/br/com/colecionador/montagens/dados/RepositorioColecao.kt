package br.com.colecionador.montagens.dados

import br.com.colecionador.core.Item
import br.com.colecionador.montagens.catalogo.ErroDePacote
import br.com.colecionador.montagens.catalogo.PacoteDeCatalogo
import kotlinx.coroutines.flow.Flow
import java.io.InputStream

/**
 * Leitura e escrita de uma única coleção. A pessoal e a de demonstração têm instâncias e bancos separados.
 *
 * Toda escrita recebe um `operacaoId` criado antes da gravação. Repetir a chamada com o mesmo identificador devolve
 * [ResultadoEscrita.JaGravado] e não altera nada, o que cobre toque duplo, nova tentativa e reinício do processo.
 */
interface RepositorioColecao {
    val escopo: Escopo

    /**
     * Emite uma fotografia consistente a cada mudança. Nunca mistura dados de antes e depois de uma gravação.
     *
     * Cada coleta começa por uma leitura nova. Se o banco não puder ser lido, o fluxo termina com a exceção do SQLite.
     */
    val foto: Flow<FotoColecao>

    val preferencias: Flow<PreferenciasMontagem>

    /** Cadastra todas as cópias pedidas em uma única transação. */
    suspend fun adicionarCopias(operacaoId: String, pedido: PedidoDeCopias): ResultadoEscrita

    suspend fun alterarCopia(operacaoId: String, copiaId: String, alteracao: AlteracaoDeCopia): ResultadoEscrita

    /** Tira a cópia da coleção. Pode ser desfeito por [restaurarCopia]. */
    suspend fun removerCopia(operacaoId: String, copiaId: String): ResultadoEscrita

    /**
     * Traz de volta uma cópia removida, com as correções que ela tinha. Importar um catálogo descarta de vez as que
     * foram removidas há mais de 30 dias.
     */
    suspend fun restaurarCopia(operacaoId: String, copiaId: String): ResultadoEscrita

    /**
     * Registra unidades perdidas de uma cópia. Recusa quantidade maior que o saldo atual e item que a revisão da cópia
     * não tem ou só tem como sobressalente. A correção criada tem o `operacaoId` como identificador.
     */
    suspend fun registrarPerda(
        operacaoId: String,
        copiaId: String,
        item: Item,
        quantidade: Int,
        motivo: String,
    ): ResultadoEscrita

    /** Devolve à cópia unidades perdidas que foram encontradas. Recusa quantidade maior que as perdas atuais. */
    suspend fun registrarReencontro(
        operacaoId: String,
        copiaId: String,
        item: Item,
        quantidade: Int,
    ): ResultadoEscrita

    /**
     * Desfaz uma correção específica com outra de sinal contrário. Cada correção só pode ser estornada uma vez, e um
     * estorno não pode ser estornado: para voltar atrás, registre de novo a perda ou o reencontro.
     */
    suspend fun estornarCorrecao(operacaoId: String, correcaoId: String): ResultadoEscrita

    /**
     * Registra unidades que não pertencem a nenhuma cópia cadastrada. O item precisa estar no catálogo. O lote criado
     * tem o `operacaoId` como identificador.
     */
    suspend fun adicionarLote(operacaoId: String, pedido: PedidoDeLote): ResultadoEscrita

    suspend fun alterarLote(operacaoId: String, loteId: String, alteracao: AlteracaoDeLote): ResultadoEscrita

    suspend fun removerLote(operacaoId: String, loteId: String): ResultadoEscrita

    /** Traz de volta um lote removido, com o mesmo prazo de [restaurarCopia]. */
    suspend fun restaurarLote(operacaoId: String, loteId: String): ResultadoEscrita

    /** Se não houver como gravar, a escolha anterior continua valendo, como em [salvarPreferencias]. */
    suspend fun definirFavorito(setNum: String, favorito: Boolean)

    suspend fun salvarPreferencias(preferencias: PreferenciasMontagem)

    /** Lê e valida um pacote sem gravar nada. */
    suspend fun analisarPacote(fonte: FonteDePacote): AnaliseDePacote

    /** Ativa um pacote já validado em uma única transação. Repetir o mesmo pacote não tem efeito. */
    suspend fun importarPacote(pacote: PacoteDeCatalogo): ResultadoImportacao
}

enum class Escopo { PESSOAL, DEMONSTRACAO }

/** Abre o conteúdo do pacote. Pode ser chamado mais de uma vez; quem lê fecha o fluxo. */
fun interface FonteDePacote {
    fun abrir(): InputStream
}

data class PedidoDeCopias(
    val revisaoId: Long,
    val quantidade: Int,
    val localizacao: String,
    val protegida: Boolean,
    val conferida: Boolean,
) {
    companion object {
        /** Maior quantidade aceita em um pedido. Evita que um número digitado errado encha a coleção. */
        const val QUANTIDADE_MAXIMA = 100
    }
}

/** Campos nulos ficam como estão. */
data class AlteracaoDeCopia(
    val localizacao: String? = null,
    val protegida: Boolean? = null,
    val conferida: Boolean? = null,
)

data class PedidoDeLote(
    val item: Item,
    val quantidade: Int,
    val localizacao: String,
    val conferido: Boolean,
)

/** Campos nulos ficam como estão. */
data class AlteracaoDeLote(
    val quantidade: Int? = null,
    val localizacao: String? = null,
    val conferido: Boolean? = null,
)

sealed interface ResultadoEscrita {
    data object Gravado : ResultadoEscrita

    /** A mesma operação já estava gravada. Para a tela equivale a sucesso. */
    data object JaGravado : ResultadoEscrita

    /** Nada foi alterado. */
    data class Recusado(val motivo: MotivoRecusa) : ResultadoEscrita
}

enum class MotivoRecusa {
    /** A cópia, o lote, a correção ou a revisão não existe mais, ou o item não está na cópia ou no catálogo. */
    NAO_ENCONTRADO,
    QUANTIDADE_INVALIDA,

    /** A perda deixaria o saldo negativo. */
    SALDO_INSUFICIENTE,

    /** O reencontro ou o estorno devolveria mais do que foi perdido. */
    DEVOLUCAO_MAIOR_QUE_PERDA,

    /** A correção já foi desfeita ou é ela mesma um estorno. */
    JA_ESTORNADA,
    SEM_ESPACO,
    FALHA_DE_GRAVACAO,
}

sealed interface AnaliseDePacote {
    data class Valido(val pacote: PacoteDeCatalogo, val previa: PreviaDeImportacao) : AnaliseDePacote

    data class Recusado(val erro: ErroDePacote) : AnaliseDePacote

    /** O arquivo não pôde ser lido, por exemplo porque o acesso foi revogado, ou a coleção não pôde ser consultada. */
    data class FalhaDeLeitura(val detalhe: String) : AnaliseDePacote
}

/** O que muda ao ativar o pacote. As cópias, perdas e lotes presentes nunca mudam. */
data class PreviaDeImportacao(
    val jaEstaAtivo: Boolean,
    val substituiCatalogo: Boolean,
    val totalDeConjuntos: Int,
    /** Códigos que ainda não estavam no catálogo ativo. */
    val novos: List<String>,
    /** Presentes nos dois catálogos, com outra lista de peças ou figuras. */
    val revisados: List<String>,
    /** Estão no catálogo ativo e não aparecem no pacote novo. */
    val ausentes: List<String>,
    /** Cópias que continuarão na revisão original, porque o pacote traz outro conteúdo para o conjunto delas. */
    val copiasEmRevisaoAnterior: Int,
)

sealed interface ResultadoImportacao {
    data class Importado(val totalDeConjuntos: Int) : ResultadoImportacao

    data object SemAlteracao : ResultadoImportacao

    /** A transação foi desfeita e o catálogo anterior continua ativo. */
    data class Falhou(val motivo: MotivoRecusa) : ResultadoImportacao
}
