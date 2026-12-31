package br.com.colecionador.montagens.texto

import java.text.Normalizer
import java.util.Locale

private val MARCAS = Regex("\\p{Mn}+")
private val DIMENSAO = Regex("(\\d)\\s*x\\s*(?=\\d)")
private val SEPARADORES = Regex("[^a-z0-9._/-]+")

/**
 * Forma comparável de um texto: minúsculas, sem acentos nem pontuação, com `×` igual a `x`.
 * `Placa redonda 1 × 1` e `placa redonda 1x1` ficam iguais.
 */
fun normalizar(texto: String): String =
    Normalizer.normalize(texto, Normalizer.Form.NFD)
        .replace(MARCAS, "")
        .lowercase(Locale.ROOT)
        .replace('×', 'x')
        .replace(DIMENSAO, "$1x")
        .replace(SEPARADORES, " ")
        .trim()

/** Consulta digitada, pronta para ser comparada com muitos textos já normalizados. */
class Consulta(texto: String) {
    private val termos = normalizar(texto).split(' ').filter { it.isNotEmpty() }

    val vazia: Boolean get() = termos.isEmpty()

    /** Todos os termos precisam começar uma palavra de [textoNormalizado], em qualquer ordem. */
    fun combina(textoNormalizado: String): Boolean {
        if (vazia) return true
        val comInicio = " $textoNormalizado"
        return termos.all { " $it" in comInicio }
    }
}
