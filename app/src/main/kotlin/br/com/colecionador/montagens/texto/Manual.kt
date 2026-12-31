package br.com.colecionador.montagens.texto

private val CODIGO_DE_CAIXA = Regex("(\\d{4,7})-\\d{1,2}")

/**
 * Página oficial de manuais para um conjunto real, como `21137-1`. Devolve `null` para códigos fictícios ou fora do
 * formato, que não podem virar endereço.
 */
fun enderecoDoManual(setNum: String): String? =
    CODIGO_DE_CAIXA.matchEntire(setNum)?.let { "https://www.lego.com/pt-br/service/building-instructions/${it.groupValues[1]}" }
