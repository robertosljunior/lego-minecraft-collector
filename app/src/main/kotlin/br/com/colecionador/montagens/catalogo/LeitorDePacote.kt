package br.com.colecionador.montagens.catalogo

import br.com.colecionador.montagens.catalogo.CodigoDeErro.ARQUIVO_GRANDE
import br.com.colecionador.montagens.catalogo.CodigoDeErro.ARQUIVO_ILEGIVEL
import br.com.colecionador.montagens.catalogo.CodigoDeErro.VERSAO_DESCONHECIDA
import br.com.colecionador.montagens.dados.FonteDePacote
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.MissingFieldException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecodingException
import kotlinx.serialization.json.decodeFromStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import kotlin.coroutines.cancellation.CancellationException

/** Resultado de uma leitura. Falha de arquivo ou de conteúdo nunca chega como exceção a quem chamou. */
sealed interface LeituraDePacote {
    data class Valida(val pacote: PacoteDeCatalogo) : LeituraDePacote

    data class Recusada(val erro: ErroDePacote) : LeituraDePacote

    /** O arquivo não pôde ser aberto ou parou de responder. Nada se sabe do conteúdo. */
    data class SemAcesso(val detalhe: String) : LeituraDePacote
}

/**
 * Lê e valida um pacote sem confiar em nada do que o arquivo declara. As regras estão na seção 1 de
 * docs/CONTRATOS.md. Bloqueia durante a leitura, então quem chama escolhe a thread.
 */
@OptIn(ExperimentalSerializationApi::class)
class LeitorDePacote {
    private val soVersao = Json { ignoreUnknownKeys = true }

    fun ler(fonte: FonteDePacote): LeituraDePacote = try {
        val conteudo = try {
            fonte.abrir().use(::lerAteOLimite)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            return LeituraDePacote.SemAcesso(SEM_ACESSO)
        } catch (_: RuntimeException) {
            // Quem entrega o arquivo é outro app. Permissão revogada e defeito dele chegam como exceções variadas.
            return LeituraDePacote.SemAcesso(SEM_ACESSO)
        }
        LeituraDePacote.Valida(validar(decodificar(conteudo)))
    } catch (e: PacoteRecusado) {
        LeituraDePacote.Recusada(e.erro)
    } catch (_: OutOfMemoryError) {
        LeituraDePacote.Recusada(ErroDePacote(ARQUIVO_GRANDE, "Falta memória neste aparelho para ler o catálogo."))
    }

    /** Pede no máximo um byte além do limite, sem consultar o tamanho que a fonte diz ter. */
    private fun lerAteOLimite(fluxo: InputStream): ByteArray {
        val lidos = ByteArrayOutputStream()
        val bloco = ByteArray(TAMANHO_DO_BLOCO)
        while (true) {
            val quantidade = fluxo.read(bloco, 0, minOf(bloco.size, LIMITE_EM_BYTES + 1 - lidos.size()))
            if (quantidade < 0) return lidos.toByteArray()
            lidos.write(bloco, 0, quantidade)
            if (lidos.size() > LIMITE_EM_BYTES) {
                recusar(ARQUIVO_GRANDE, "O arquivo passa de 10 MiB, o limite de um catálogo.")
            }
        }
    }

    /** A versão é lida antes e à parte, porque um formato futuro pode ter campos que a leitura estrita recusaria. */
    private fun decodificar(conteudo: ByteArray): PacoteJson {
        if (conteudo.isEmpty()) ilegivel("O arquivo está vazio.")
        exigirUtf8(conteudo)
        limitarValores(conteudo)
        val versao = try {
            soVersao.decodeFromStream<CabecalhoJson>(conteudo.inputStream()).schemaVersion
        } catch (_: MissingFieldException) {
            ilegivel("Falta o campo schemaVersion, que diz qual é a versão do formato.")
        } catch (_: SerializationException) {
            ilegivel("O arquivo está incompleto ou não é um catálogo.")
        }
        if (versao != VERSAO_CONHECIDA) {
            recusar(
                VERSAO_DESCONHECIDA,
                "O catálogo usa a versão $versao do formato e este app só lê a versão $VERSAO_CONHECIDA.",
            )
        }
        return try {
            Json.decodeFromStream<PacoteJson>(conteudo.inputStream())
        } catch (e: SerializationException) {
            ilegivel(explicar(e))
        }
    }

    /** A biblioteca trocaria bytes inválidos por outro caractere, e o erro só apareceria no identificador. */
    private fun exigirUtf8(conteudo: ByteArray) {
        val decodificador = Charsets.UTF_8.newDecoder()
        val entrada = ByteBuffer.wrap(conteudo)
        val descarte = CharBuffer.allocate(TAMANHO_DO_BLOCO)
        do {
            descarte.clear()
            val resultado = decodificador.decode(entrada, descarte, true)
            if (resultado.isError) ilegivel("O arquivo está corrompido ou não é um texto em UTF-8.")
        } while (resultado.isOverflow)
    }

    /**
     * Uma lista enorme no lugar de um número seria montada inteira antes de ser recusada, com dezenas de vezes o
     * tamanho do arquivo. Contar as vírgulas fora dos textos limita isso sem interpretar nada.
     */
    private fun limitarValores(conteudo: ByteArray) {
        var valores = 1
        var emTexto = false
        var i = 0
        while (i < conteudo.size) {
            when (conteudo[i].toInt().toChar()) {
                '"' -> emTexto = !emTexto
                '\\' -> if (emTexto) i++
                ',' -> if (!emTexto) valores++
            }
            i++
        }
        if (valores > LIMITE_DE_VALORES) recusar(ARQUIVO_GRANDE, "O arquivo traz mais dados do que um catálogo pode ter.")
    }

    private fun explicar(falha: SerializationException): String {
        val caminho = when (falha) {
            is JsonDecodingException -> falha.path
            else -> falha.message?.substringAfterLast(" at path: ", missingDelimiterValue = "")
        }
        val onde = caminho.orEmpty().removePrefix("$").removePrefix(".")
        val problema = if (falha is MissingFieldException) {
            "Falta o campo ${falha.missingFields.joinToString()}"
        } else {
            "O arquivo está incompleto ou não segue o formato da versão $VERSAO_CONHECIDA"
        }
        return if (onde.isEmpty()) "$problema." else "$problema. O problema está em $onde."
    }

    private fun ilegivel(mensagem: String): Nothing = recusar(ARQUIVO_ILEGIVEL, mensagem)

    companion object {
        const val LIMITE_EM_BYTES = 10 * 1024 * 1024

        /** Um pacote do conversor com 10 MiB fica abaixo de 750 mil. */
        const val LIMITE_DE_VALORES = 1_000_000

        private const val VERSAO_CONHECIDA = 1L
        private const val TAMANHO_DO_BLOCO = 64 * 1024
        private const val SEM_ACESSO = "Não foi possível ler o arquivo. Escolha-o de novo ou copie-o para o aparelho."
    }
}
