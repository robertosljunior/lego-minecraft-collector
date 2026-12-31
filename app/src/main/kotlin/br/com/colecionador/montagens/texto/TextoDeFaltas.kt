package br.com.colecionador.montagens.texto

import br.com.colecionador.core.Detalhamento
import br.com.colecionador.core.ModoCor
import br.com.colecionador.montagens.dados.ConjuntoInfo
import br.com.colecionador.montagens.dados.Dicionario

/**
 * Lista de faltas em texto simples, no modo de cor do [detalhe]. Traz só o alvo, códigos, cores e quantidades.
 * Caixas, localizações e identificadores da coleção ficam de fora de propósito. Quem recebe não vê a tela, então o
 * texto diz por conta própria quando os números são de uma simulação ou de uma estimativa.
 */
fun textoDeFaltas(
    conjunto: ConjuntoInfo,
    detalhe: Detalhamento,
    dicionario: Dicionario,
    simulando: Boolean = false,
): String = buildString {
    val resumo = detalhe.resumo
    appendLine("Faltas para montar ${conjunto.nome.exibido} (${conjunto.setNum})")
    appendLine(
        when (resumo.modo) {
            ModoCor.EXATA -> "Modo: cores originais"
            ModoCor.QUALQUER_COR -> "Modo: aceitando outras cores"
        },
    )
    if (simulando) appendLine("Simulação: conta com conjuntos que continuam montados.")
    if (resumo.estimativa) appendLine("Estimativa: parte das peças vem de caixas que ninguém conferiu.")

    appendLine()
    appendLine("Peças")
    if (resumo.faltam == 0L) {
        appendLine("Nenhuma peça em falta neste modo.")
    } else {
        val tipos = contar(resumo.tiposEmFalta.toLong(), "combinação de código e cor", "combinações de código e cor")
        appendLine("${contar(resumo.faltam, "peça", "peças")} em $tipos")
        for (linha in detalhe.linhas) {
            if (linha.faltam == 0L) continue
            val peca = dicionario.pecas[linha.chave.partNum]?.nome?.exibido ?: "Peça sem descrição"
            val cor = dicionario.cores[linha.chave.corId]?.nome?.exibido ?: "sem nome"
            appendLine(
                "- ${formatarNumero(linha.faltam)} × $peca · código ${linha.chave.partNum} · cor $cor (${linha.chave.corId})",
            )
        }
    }
    if (resumo.substituidas > 0L) {
        appendLine("${contar(resumo.substituidas, "peça será usada", "peças serão usadas")} em outra cor e não ${if (resumo.substituidas == 1L) "está" else "estão"} na lista.")
    }

    appendLine()
    appendLine("Minifiguras")
    val figuras = detalhe.figuras
    when {
        figuras == null -> appendLine("Não verificadas no catálogo.")
        figuras.all { it.faltam == 0L } -> appendLine("Nenhuma minifigura em falta.")
        else -> for (linha in figuras) {
            if (linha.faltam == 0L) continue
            val nome = dicionario.figuras[linha.figNum]?.nome?.exibido ?: "Figura sem descrição"
            appendLine("- ${formatarNumero(linha.faltam)} × $nome · código ${linha.figNum}")
        }
    }

    appendLine()
    append("Contagem de peças diretas e minifiguras inteiras, sem sobressalentes.")
}
