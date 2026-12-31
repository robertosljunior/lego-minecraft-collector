package br.com.colecionador.montagens.texto

import java.math.BigInteger
import java.text.NumberFormat
import java.util.Locale

val PORTUGUES_DO_BRASIL: Locale = Locale.forLanguageTag("pt-BR")

/** `1528` vira `1.528`. */
fun formatarNumero(valor: Long): String = NumberFormat.getIntegerInstance(PORTUGUES_DO_BRASIL).format(valor)

/**
 * Percentual com uma casa, truncado. Um resultado incompleto nunca aparece como 100%:
 * 9.999 de 10.000 é `99,9%`.
 */
fun formatarPercentual(parte: Long, total: Long): String {
    require(total > 0L) { "Sem total não há percentual." }
    val decimos = BigInteger.valueOf(parte).multiply(BigInteger.valueOf(1000L)).divide(BigInteger.valueOf(total)).toLong()
    return "${formatarNumero(decimos / 10)},${decimos % 10}%"
}

/** `2026-12-30` vira `30/12/2026`. Devolve o texto original se ele não for uma data completa. */
fun formatarData(aaaaMmDd: String): String {
    val partes = aaaaMmDd.split('-')
    return if (partes.size == 3) partes.reversed().joinToString("/") else aaaaMmDd
}

/** Escolhe entre singular e plural nos textos montados fora dos recursos, como a lista compartilhada. */
internal fun contar(quantidade: Long, singular: String, plural: String): String =
    "${formatarNumero(quantidade)} ${if (quantidade == 1L) singular else plural}"
