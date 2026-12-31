package br.com.colecionador.montagens.catalogo

import java.security.MessageDigest

/**
 * Identificador do catálogo, conforme o texto canônico de docs/CONTRATOS.md. Espera as listas já na ordem canônica,
 * que é como [validar] as entrega.
 */
internal fun PacoteDeCatalogo.calcularIdentificador(): String {
    val resumo = ResumoCanonico()
    resumo.linha("pacote", versaoDoEsquema, politica, fonte, dataDaFonte)
    for ((arquivo, sha256) in hashesDaFonte) resumo.linha("hash", arquivo, sha256)
    for (categoria in categorias) with(categoria) { resumo.linha("categoria", id, nome, nomePt) }
    for (cor in cores) with(cor) { resumo.linha("cor", id, nome, nomePt, rgb, transparente) }
    for (peca in pecas) with(peca) { resumo.linha("peca", partNum, nome, nomePt, categoriaId) }
    for (figura in figuras) with(figura) { resumo.linha("figura", figNum, nome, nomePt) }
    for (conjunto in conjuntos) {
        with(conjunto) {
            resumo.linha(
                "conjunto", setNum, nome, nomePt, ano, temaId, totalDeclarado, inventarioId, inventarioVersao,
            )
        }
        resumo.conteudo(conjunto)
    }
    return resumo.concluir()
}

/**
 * Identidade do conteúdo de um conjunto, gravada em `revisao_conjunto.conteudoHash`. Nomes, ano, tema e total da
 * caixa ficam de fora: quando só eles mudam, a revisão continua a mesma.
 */
internal fun ConjuntoDoPacote.calcularConteudoHash(): String {
    val resumo = ResumoCanonico()
    resumo.linha("conteudo", setNum, inventarioId, inventarioVersao)
    resumo.conteudo(this)
    return resumo.concluir()
}

/** Alimenta o SHA-256 linha a linha, sem montar o texto inteiro na memória. */
private class ResumoCanonico {
    private val sha256 = MessageDigest.getInstance("SHA-256")

    fun linha(vararg campos: Any?) {
        val texto = campos.joinToString(separator = "\t", postfix = "\n") { campo ->
            when (campo) {
                null -> ""
                is Boolean -> if (campo) "1" else "0"
                else -> campo.toString()
            }
        }
        sha256.update(texto.toByteArray())
    }

    fun conteudo(conjunto: ConjuntoDoPacote) {
        val setNum = conjunto.setNum
        for (item in conjunto.itens) {
            linha("item", setNum, item.partNum, item.corId, item.sobressalente, item.quantidade)
        }
        if (conjunto.figuras == null) {
            linha("minifiguras-desconhecidas", setNum)
        } else {
            for (figura in conjunto.figuras) linha("minifigura", setNum, figura.figNum, figura.quantidade)
        }
    }

    fun concluir(): String = sha256.digest().toHexString()
}
