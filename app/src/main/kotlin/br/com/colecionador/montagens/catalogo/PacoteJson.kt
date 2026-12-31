package br.com.colecionador.montagens.catalogo

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/** Só o que decide se este app entende o restante do arquivo. */
@Serializable
internal class CabecalhoJson(val schemaVersion: Inteiro)

/** Espelho do arquivo da versão 1. Campo sem valor padrão é obrigatório, mesmo quando aceita `null`. */
@Serializable
internal class PacoteJson(
    val schemaVersion: Inteiro,
    val catalogId: String,
    val source: String,
    val sourceDate: String,
    val policy: String,
    val sourceHashes: Map<String, String>,
    val generatedAt: String? = null,
    val categories: List<CategoriaJson>,
    val colors: List<CorJson>,
    val parts: List<PecaJson>,
    val figures: List<FiguraJson>,
    val sets: List<ConjuntoJson>,
)

@Serializable
internal class CategoriaJson(val id: Inteiro, val name: String, val namePt: String? = null)

@Serializable
internal class CorJson(
    val id: Inteiro,
    val name: String,
    val namePt: String? = null,
    val rgb: String,
    val isTrans: Logico,
)

@Serializable
internal class PecaJson(
    val partNum: String,
    val name: String,
    val namePt: String? = null,
    val categoryId: Inteiro,
)

@Serializable
internal class FiguraJson(val figNum: String, val name: String, val namePt: String? = null)

@Serializable
internal class ConjuntoJson(
    val setNum: String,
    val name: String,
    val namePt: String? = null,
    val year: Inteiro,
    val themeId: Inteiro,
    val declaredParts: Inteiro,
    val inventoryId: Inteiro,
    val inventoryVersion: Inteiro,
    val totals: TotaisJson,
    val parts: List<ItemJson>,
    val figures: List<FiguraDoConjuntoJson>?,
)

@Serializable
internal class TotaisJson(val parts: Inteiro, val spares: Inteiro, val figures: Inteiro?)

@Serializable
internal class ItemJson(val partNum: String, val colorId: Inteiro, val quantity: Inteiro, val isSpare: Logico)

@Serializable
internal class FiguraDoConjuntoJson(val figNum: String, val quantity: Inteiro)

internal typealias Inteiro = @Serializable(InteiroEstrito::class) Long

internal typealias Logico = @Serializable(LogicoEstrito::class) Boolean

/**
 * A biblioteca aceita números entre aspas, com expoente e com zeros à esquerda. Aqui só vale o inteiro escrito como
 * tal. O que não cabe em [Long] vira o extremo mais próximo, para ser recusado como número fora do limite e não como
 * arquivo ilegível.
 */
internal object InteiroEstrito : KSerializer<Long> {
    private val FORMATO = Regex("-?(0|[1-9][0-9]*)")

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("InteiroEstrito", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long {
        val texto = decoder.lerLiteral()
        if (!FORMATO.matches(texto)) decoder.recusarTipo()
        return texto.toLongOrNull() ?: if (texto.startsWith('-')) Long.MIN_VALUE else Long.MAX_VALUE
    }

    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeLong(value)
}

/** Aceita só `true` e `false`, sem aspas. */
internal object LogicoEstrito : KSerializer<Boolean> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LogicoEstrito", PrimitiveKind.BOOLEAN)

    override fun deserialize(decoder: Decoder): Boolean = when (decoder.lerLiteral()) {
        "true" -> true
        "false" -> false
        else -> decoder.recusarTipo()
    }

    override fun serialize(encoder: Encoder, value: Boolean) = encoder.encodeBoolean(value)
}

private fun Decoder.lerLiteral(): String {
    val valor = (this as JsonDecoder).decodeJsonElement()
    return if (valor is JsonPrimitive && !valor.isString) valor.content else recusarTipo()
}

/**
 * Só a biblioteca conhece o caminho do campo em leitura. Com o valor já consumido, pedir um número faz com que ela
 * recuse o símbolo seguinte e informe esse caminho na própria exceção.
 */
private fun Decoder.recusarTipo(): Nothing {
    val _ = decodeLong()
    throw SerializationException("Valor de outro tipo.")
}
