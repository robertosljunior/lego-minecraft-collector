package br.com.colecionador.montagens.catalogo

import br.com.colecionador.core.Limites
import br.com.colecionador.montagens.catalogo.CodigoDeErro.CAMPO_INVALIDO
import br.com.colecionador.montagens.catalogo.CodigoDeErro.DUPLICADO
import br.com.colecionador.montagens.catalogo.CodigoDeErro.IDENTIFICADOR_DIVERGENTE
import br.com.colecionador.montagens.catalogo.CodigoDeErro.POLITICA_DESCONHECIDA
import br.com.colecionador.montagens.catalogo.CodigoDeErro.QUANTIDADE_INVALIDA
import br.com.colecionador.montagens.catalogo.CodigoDeErro.REFERENCIA_QUEBRADA
import br.com.colecionador.montagens.catalogo.CodigoDeErro.SEM_CONJUNTOS
import br.com.colecionador.montagens.catalogo.CodigoDeErro.TOTAL_DIVERGENTE
import java.text.NumberFormat
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale

private const val POLITICA = "DIRECT_PARTS_FIGURES_SEPARATE_V1"
private const val TAMANHO_DO_NOME = 300
private const val TAMANHO_DA_CITACAO = 40

/** O conversor lê dez arquivos. A lista vai para uma só linha do banco, que o Android não consegue ler acima de 2 MB. */
private const val ARQUIVOS_DE_ORIGEM = 100

private val CODIGO = Regex("[A-Za-z0-9._-]{1,64}")
private val SHA256 = Regex("[0-9a-f]{64}")
private val RGB = Regex("[0-9A-F]{6}")
private val DATA = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val INSTANTE_UTC = Regex("(.{10})T([01][0-9]|2[0-3]):[0-5][0-9]:[0-5][0-9]Z")

/** Interrompe a leitura no primeiro problema. [LeitorDePacote] o converte em resultado, então ninguém mais o vê. */
internal class PacoteRecusado(val erro: ErroDePacote) : Exception(erro.mensagem)

internal fun recusar(codigo: CodigoDeErro, mensagem: String): Nothing =
    throw PacoteRecusado(ErroDePacote(codigo, mensagem))

/**
 * Aplica as regras da seção 1 de docs/CONTRATOS.md e devolve tudo na ordem canônica, qualquer que seja a ordem do
 * arquivo. O identificador é conferido por último, para que um erro de conteúdo apareça com a causa e não só como
 * divergência.
 */
internal fun validar(json: PacoteJson): PacoteDeCatalogo {
    if (json.policy != POLITICA) {
        recusar(POLITICA_DESCONHECIDA, "O app não conhece a regra de contagem ${citar(json.policy)} deste catálogo.")
    }
    exigirSha256(json.catalogId, "Catálogo", "o identificador")
    exigirTexto(json.source, "Catálogo", "a fonte")
    if (!dataValida(json.sourceDate)) {
        invalido("Catálogo", "a data da fonte ${citar(json.sourceDate)} não é uma data no formato AAAA-MM-DD")
    }
    if (json.generatedAt != null && !instanteValido(json.generatedAt)) {
        invalido("Catálogo", "a hora de geração ${citar(json.generatedAt)} não está no formato AAAA-MM-DDThh:mm:ssZ")
    }
    if (json.sourceHashes.size > ARQUIVOS_DE_ORIGEM) {
        invalido("Catálogo", "a lista de arquivos de origem passa de $ARQUIVOS_DE_ORIGEM itens")
    }
    for ((arquivo, sha256) in json.sourceHashes) {
        exigirCodigo(arquivo, "Catálogo", "o nome do arquivo de origem")
        exigirSha256(sha256, "Arquivo $arquivo", "o SHA-256")
    }

    val categorias = json.categories.map(::validarCategoria).indexar({ it.id }) { "A categoria ${it.id}" }
    val cores = json.colors.map(::validarCor).indexar({ it.id }) { "A cor ${it.id}" }
    val pecas = json.parts.map { validarPeca(it, categorias) }.indexar({ it.partNum }) { "A peça ${it.partNum}" }
    val figuras = json.figures.map(::validarFigura).indexar({ it.figNum }) { "A figura ${it.figNum}" }

    if (json.sets.isEmpty()) recusar(SEM_CONJUNTOS, "O catálogo não traz nenhum conjunto.")
    val conjuntos = json.sets.map { validarConjunto(it, pecas, cores, figuras) }
        .indexar({ it.setNum }) { "O conjunto ${it.setNum}" }

    val pacote = PacoteDeCatalogo(
        catalogId = json.catalogId,
        versaoDoEsquema = json.schemaVersion.toInt(),
        fonte = json.source,
        dataDaFonte = json.sourceDate,
        politica = json.policy,
        hashesDaFonte = json.sourceHashes.toSortedMap(),
        categorias = categorias.values.sortedBy { it.id },
        cores = cores.values.sortedBy { it.id },
        pecas = pecas.values.sortedBy { it.partNum },
        figuras = figuras.values.sortedBy { it.figNum },
        conjuntos = conjuntos.values.sortedBy { it.setNum },
    )
    if (pacote.calcularIdentificador() != pacote.catalogId) {
        recusar(
            IDENTIFICADOR_DIVERGENTE,
            "O conteúdo não corresponde ao identificador ${pacote.catalogId.take(12)}… do catálogo. " +
                "O arquivo foi alterado ou está corrompido. Gere o pacote de novo.",
        )
    }
    return pacote
}

private fun dataValida(texto: String): Boolean = DATA.matches(texto) && try {
    LocalDate.parse(texto)
    true
} catch (_: DateTimeException) {
    false
}

private fun instanteValido(texto: String): Boolean =
    INSTANTE_UTC.matchEntire(texto)?.let { dataValida(it.groupValues[1]) } ?: false

private fun validarCategoria(json: CategoriaJson): CategoriaDoPacote {
    val id = exigirInteiro(json.id, Int.MIN_VALUE, "Catálogo", "o número de uma categoria")
    exigirNomes(json.name, json.namePt, "Categoria $id")
    return CategoriaDoPacote(id, json.name, json.namePt)
}

private fun validarCor(json: CorJson): CorDoPacote {
    val id = exigirInteiro(json.id, Int.MIN_VALUE, "Catálogo", "o número de uma cor")
    exigirNomes(json.name, json.namePt, "Cor $id")
    if (!RGB.matches(json.rgb)) {
        invalido("Cor $id", "o RGB ${citar(json.rgb)} não tem seis dígitos hexadecimais maiúsculos")
    }
    return CorDoPacote(id, json.name, json.namePt, json.rgb, json.isTrans)
}

private fun validarPeca(json: PecaJson, categorias: Map<Int, CategoriaDoPacote>): PecaDoPacote {
    exigirCodigo(json.partNum, "Catálogo", "o código de peça")
    val onde = "Peça ${json.partNum}"
    exigirNomes(json.name, json.namePt, onde)
    val categoriaId = exigirInteiro(json.categoryId, Int.MIN_VALUE, onde, "a categoria")
    if (categoriaId !in categorias) {
        recusar(REFERENCIA_QUEBRADA, "$onde: a categoria $categoriaId não está no catálogo.")
    }
    return PecaDoPacote(json.partNum, json.name, json.namePt, categoriaId)
}

private fun validarFigura(json: FiguraJson): FiguraDoPacote {
    exigirCodigo(json.figNum, "Catálogo", "o código de figura")
    exigirNomes(json.name, json.namePt, "Figura ${json.figNum}")
    return FiguraDoPacote(json.figNum, json.name, json.namePt)
}

private fun validarConjunto(
    json: ConjuntoJson,
    pecas: Map<String, PecaDoPacote>,
    cores: Map<Int, CorDoPacote>,
    figuras: Map<String, FiguraDoPacote>,
): ConjuntoDoPacote {
    exigirCodigo(json.setNum, "Catálogo", "o código de conjunto")
    val onde = "Conjunto ${json.setNum}"
    exigirNomes(json.name, json.namePt, onde)
    val ano = exigirInteiro(json.year, 0, onde, "o ano")
    val temaId = exigirInteiro(json.themeId, 0, onde, "o tema")
    val totalDeclarado = exigirInteiro(json.declaredParts, 0, onde, "o total declarado")
    if (json.inventoryId !in 1..<Long.MAX_VALUE) {
        invalido(onde, "o número do inventário é ${formatar(json.inventoryId)}, fora do limite")
    }
    val inventarioVersao = exigirInteiro(json.inventoryVersion, 1, onde, "a versão do inventário")

    val itens = json.parts.map { validarItem(it, onde, pecas, cores) }
    itens.indexar({ Triple(it.partNum, it.corId, it.sobressalente) }) { item ->
        "$onde: a peça ${item.partNum} na cor ${item.corId}" + if (item.sobressalente) ", sobressalente," else ""
    }
    val figurasDoConjunto = json.figures?.map { validarFiguraDoConjunto(it, onde, figuras) }
    figurasDoConjunto?.indexar({ it.figNum }) { "$onde: a figura ${it.figNum}" }

    val (sobressalentes, diretas) = itens.partition { it.sobressalente }
    conferirTotal(json.totals.parts, diretas.sumOf { it.quantidade.toLong() }, onde, "peças")
    conferirTotal(json.totals.spares, sobressalentes.sumOf { it.quantidade.toLong() }, onde, "sobressalentes")
    conferirTotal(json.totals.figures, figurasDoConjunto?.sumOf { it.quantidade.toLong() }, onde, "figuras")

    return ConjuntoDoPacote(
        setNum = json.setNum,
        nome = json.name,
        nomePt = json.namePt,
        ano = ano,
        temaId = temaId,
        totalDeclarado = totalDeclarado,
        inventarioId = json.inventoryId,
        inventarioVersao = inventarioVersao,
        itens = itens.sortedWith(compareBy({ it.partNum }, { it.corId }, { it.sobressalente })),
        figuras = figurasDoConjunto?.sortedBy { it.figNum },
    )
}

private fun validarItem(
    json: ItemJson,
    onde: String,
    pecas: Map<String, PecaDoPacote>,
    cores: Map<Int, CorDoPacote>,
): ItemDoPacote {
    val peca = pecas[json.partNum]
    if (peca == null) {
        exigirCodigo(json.partNum, onde, "o código de peça")
        recusar(REFERENCIA_QUEBRADA, "$onde: a peça ${json.partNum} não está no catálogo.")
    }
    val corId = exigirInteiro(json.colorId, Int.MIN_VALUE, onde, "a cor da peça ${peca.partNum}")
    if (corId !in cores) {
        recusar(REFERENCIA_QUEBRADA, "$onde: a cor $corId da peça ${peca.partNum} não está no catálogo.")
    }
    val quantidade = exigirQuantidade(json.quantity, onde, "a peça ${peca.partNum} na cor $corId")
    return ItemDoPacote(peca.partNum, corId, quantidade, json.isSpare)
}

private fun validarFiguraDoConjunto(
    json: FiguraDoConjuntoJson,
    onde: String,
    figuras: Map<String, FiguraDoPacote>,
): FiguraDoConjunto {
    val figura = figuras[json.figNum]
    if (figura == null) {
        exigirCodigo(json.figNum, onde, "o código de figura")
        recusar(REFERENCIA_QUEBRADA, "$onde: a figura ${json.figNum} não está no catálogo.")
    }
    return FiguraDoConjunto(figura.figNum, exigirQuantidade(json.quantity, onde, "a figura ${figura.figNum}"))
}

/** Total `null` significa figuras não verificadas, e nesse caso a lista também precisa ser `null`. */
private fun conferirTotal(informado: Long?, naLista: Long?, onde: String, unidade: String) {
    if (informado == naLista) return
    fun descrever(total: Long?) = total?.let(::formatar) ?: "não verificado"
    recusar(
        TOTAL_DIVERGENTE,
        "$onde: o total de $unidade não confere. Informado: ${descrever(informado)}. Na lista: ${descrever(naLista)}.",
    )
}

private fun exigirNomes(nome: String, nomePt: String?, onde: String) {
    exigirTexto(nome, onde, "o nome")
    if (nomePt != null) exigirTexto(nomePt, onde, "o nome em português")
}

private fun exigirTexto(valor: String, onde: String, campo: String) {
    val problema = when {
        valor.isEmpty() -> "está em branco"
        valor.codePointCount(0, valor.length) > TAMANHO_DO_NOME -> "passa de $TAMANHO_DO_NOME caracteres"
        valor.first().isWhitespace() || valor.last().isWhitespace() -> "tem espaço no começo ou no fim"
        valor.codePoints().anyMatch(::naoAceito) -> "tem caracteres não aceitos"
        else -> return
    }
    invalido(onde, "$campo ${citar(valor)} $problema")
}

/** Caracteres de controle quebrariam o texto canônico. Metade de um par substituto não existe em UTF-8. */
private fun naoAceito(ponto: Int): Boolean =
    Character.isISOControl(ponto) || ponto in Char.MIN_SURROGATE.code..Char.MAX_SURROGATE.code

private fun exigirCodigo(valor: String, onde: String, campo: String) {
    if (CODIGO.matches(valor)) return
    invalido(onde, "$campo ${citar(valor)} precisa ter de 1 a 64 letras, números, pontos, hífens ou sublinhados")
}

private fun exigirSha256(valor: String, onde: String, campo: String) {
    if (!SHA256.matches(valor)) invalido(onde, "$campo não tem 64 dígitos hexadecimais minúsculos")
}

private fun exigirInteiro(valor: Long, minimo: Int, onde: String, campo: String): Int {
    if (valor < minimo || valor > Int.MAX_VALUE) invalido(onde, "$campo é ${formatar(valor)}, fora do limite")
    return valor.toInt()
}

private fun exigirQuantidade(valor: Long, onde: String, item: String): Int {
    if (valor < 1 || valor > Limites.QUANTIDADE_MAXIMA) {
        val maxima = formatar(Limites.QUANTIDADE_MAXIMA)
        recusar(QUANTIDADE_INVALIDA, "$onde: $item tem quantidade ${formatar(valor)}. O aceito vai de 1 a $maxima.")
    }
    return valor.toInt()
}

private fun <T, K> List<T>.indexar(chave: (T) -> K, descrever: (T) -> String): Map<K, T> {
    val mapa = HashMap<K, T>(size * 2)
    for (valor in this) {
        if (mapa.put(chave(valor), valor) != null) recusar(DUPLICADO, "${descrever(valor)} aparece mais de uma vez.")
    }
    return mapa
}

private fun invalido(onde: String, problema: String): Nothing = recusar(CAMPO_INVALIDO, "$onde: $problema.")

/** Valor recusado como aparece na mensagem: curto e sem nada que quebre a linha. */
private fun citar(valor: String): String {
    val limpo = valor.take(TAMANHO_DA_CITACAO).map { if (it.isISOControl() || it.isSurrogate()) '?' else it }
    val reticencias = if (valor.length > TAMANHO_DA_CITACAO) "…" else ""
    return limpo.joinToString(separator = "", prefix = "“", postfix = "$reticencias”")
}

private fun formatar(numero: Long): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR")).format(numero)
