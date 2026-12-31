package br.com.colecionador.montagens.ui.montar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.colecionador.core.Alocacao
import br.com.colecionador.core.ChavePeca
import br.com.colecionador.core.LinhaDetalhe
import br.com.colecionador.core.LinhaFiguraDetalhe
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.Dicionario
import br.com.colecionador.montagens.texto.formatarNumero
import br.com.colecionador.montagens.ui.componentes.AmostraDeCor
import br.com.colecionador.montagens.ui.componentes.IconeDeForma
import br.com.colecionador.montagens.ui.componentes.Opcao
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.plural
import br.com.colecionador.montagens.ui.texto

/** Linhas da aba Peças. Tocar em uma linha mostra de quais caixas saem as unidades. */
fun LazyListScope.linhasDePecas(alvo: ConteudoDoAlvo, soFaltantes: Boolean, aoFiltrar: (Boolean) -> Unit) {
    item(key = "filtro-faltantes") {
        Row(Modifier.padding(horizontal = 16.dp)) {
            Opcao(R.string.so_faltantes, soFaltantes) { aoFiltrar(!soFaltantes) }
        }
    }
    val linhas = if (soFaltantes) alvo.detalhe.linhas.filter { it.faltam > 0L } else alvo.detalhe.linhas
    if (linhas.isEmpty()) item(key = "nenhum-faltante") { Nota(R.string.nenhum_faltante) }
    items(linhas, key = { "peca-${it.chave.partNum}-${it.chave.corId}" }, contentType = { "peca" }) { linha ->
        LinhaDePeca(linha, alvo)
    }
}

fun LazyListScope.linhasDeColeta(alvo: ConteudoDoAlvo) {
    val coletas = alvo.detalhe.coletas
    if (coletas.isEmpty()) {
        item(key = "sem-coletas") {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TituloDeSecao(stringResource(R.string.nada_a_procurar))
                Text(stringResource(R.string.nada_a_procurar_texto), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    for (coleta in coletas) {
        val id = coleta.origem.id
        item(key = "origem-$id") {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).semantics(mergeDescendants = true) {}) {
                TituloDeSecao(alvo.origens[id].texto())
                val partes = listOfNotNull(
                    if (coleta.totalPecas > 0L) plural(R.plurals.pecas, coleta.totalPecas) else null,
                    if (coleta.totalFiguras > 0L) plural(R.plurals.minifiguras, coleta.totalFiguras) else null,
                )
                Text(partes.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
        }
        items(coleta.pecas, key = { "coleta-$id-${it.ofertada}-${it.requerida}" }, contentType = { "coleta" }) {
            LinhaDeColeta(it, alvo.dicionario)
        }
        items(coleta.figuras, key = { "coleta-$id-${it.figNum}" }, contentType = { "coleta-figura" }) { figura ->
            Row(
                Modifier.padding(horizontal = 16.dp).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Quantidade(figura.quantidade)
                Icon(Icones.Figura, contentDescription = null)
                Text(alvo.dicionario.nomeDaFigura(figura.figNum), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

fun LazyListScope.linhasDeFiguras(alvo: ConteudoDoAlvo) {
    val figuras = alvo.detalhe.figuras
    val resumo = alvo.detalhe.resumo
    when {
        figuras == null -> item(key = "figuras-desconhecidas") { Nota(R.string.figuras_nao_verificadas_texto) }
        figuras.isEmpty() -> item(key = "sem-figuras") { Nota(R.string.sem_minifiguras) }
        else -> {
            item(key = "progresso-figuras") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(
                            R.string.progresso_minifiguras,
                            formatarNumero(resumo.figurasAtendidas),
                            formatarNumero(resumo.figurasNecessarias ?: 0L),
                        ),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(stringResource(R.string.minifiguras_explicacao), style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(figuras, key = { "figura-${it.figNum}" }) { LinhaDeFigura(it, alvo) }
        }
    }
}

@Composable
private fun Nota(texto: Int) {
    Text(stringResource(texto), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun LinhaDePeca(linha: LinhaDetalhe, alvo: ConteudoDoAlvo) {
    val chave = linha.chave
    var aberta by rememberSaveable(alvo.conjunto.setNum, chave.partNum, chave.corId) { mutableStateOf(false) }
    val peca = alvo.dicionario.pecas[chave.partNum]
    val cor = alvo.dicionario.cores[chave.corId]
    val nome = peca?.nome?.exibido ?: stringResource(R.string.peca_sem_descricao)
    val nomeDaCor = cor?.nome?.exibido ?: stringResource(R.string.cor_desconhecida)
    val falada = stringResource(
        R.string.linha_falada,
        nome, nomeDaCor, chave.partNum, chave.corId,
        formatarNumero(linha.necessarias), formatarNumero(linha.disponiveis),
        formatarNumero(linha.usadas), formatarNumero(linha.faltam),
    )
    // "Temos" conta só a cor original. Sem esta frase, uma unidade usada de outra cor pareceria erro de conta.
    val trocadas = if (linha.usadasOutrasCores > 0L) plural(R.plurals.usadas_de_outra_cor, linha.usadasOutrasCores) else null
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(if (aberta) R.string.ocultar_origens else R.string.mostrar_origens),
                onClick = { aberta = !aberta },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().clearAndSetSemantics {
                contentDescription = listOfNotNull(falada, trocadas).joinToString(" ")
            },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmostraDeCor(cor)
                IconeDeForma(peca?.categoriaId)
                Column(Modifier.weight(1f)) {
                    Text("$nome · $nomeDaCor", style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.codigo_e_cor, chave.partNum, chave.corId),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(if (aberta) Icones.Recolher else Icones.Expandir, contentDescription = null)
            }
            Contagens(linha.necessarias, linha.disponiveis, linha.usadas, linha.faltam)
            if (trocadas != null) Text(trocadas, style = MaterialTheme.typography.bodyMedium)
        }
        if (aberta) OrigensDaLinha(linha, alvo)
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun OrigensDaLinha(linha: LinhaDetalhe, alvo: ConteudoDoAlvo) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (linha.alocacoes.isEmpty()) {
            Text(stringResource(R.string.nenhuma_origem), style = MaterialTheme.typography.bodyMedium)
        }
        for (alocacao in linha.alocacoes) {
            val onde = stringResource(
                R.string.origem_quantidade,
                formatarNumero(alocacao.quantidade),
                alvo.origens[alocacao.origem.id].texto(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!alocacao.exata) AmostraDeCor(alvo.dicionario.cores[alocacao.ofertada.corId], tamanho = 16.dp)
                Text(
                    if (alocacao.exata) onde else "$onde · ${alvo.dicionario.troca(alocacao)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun LinhaDeColeta(alocacao: Alocacao, dicionario: Dicionario) {
    val peca = dicionario.pecas[alocacao.ofertada.partNum]
    val cor = dicionario.cores[alocacao.ofertada.corId]
    Row(
        Modifier.padding(horizontal = 16.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Quantidade(alocacao.quantidade)
        AmostraDeCor(cor)
        Column(Modifier.weight(1f)) {
            Text(
                peca?.nome?.exibido ?: stringResource(R.string.peca_sem_descricao),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                if (alocacao.exata) dicionario.nomeDaCor(alocacao.ofertada) else dicionario.troca(alocacao),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.codigo_e_cor, alocacao.ofertada.partNum, alocacao.ofertada.corId),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LinhaDeFigura(linha: LinhaFiguraDetalhe, alvo: ConteudoDoAlvo) {
    val nome = alvo.dicionario.nomeDaFigura(linha.figNum)
    val falada = stringResource(
        R.string.linha_figura_falada,
        nome, linha.figNum, formatarNumero(linha.necessarias), formatarNumero(linha.disponiveis), formatarNumero(linha.faltam),
    )
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = falada },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icones.Figura, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text(nome, style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.codigo, linha.figNum),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Contagens(linha.necessarias, linha.disponiveis, linha.usadas, linha.faltam)
        }
        for (alocacao in linha.alocacoes) {
            Text(
                stringResource(
                    R.string.origem_quantidade,
                    formatarNumero(alocacao.quantidade),
                    alvo.origens[alocacao.origem.id].texto(),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        HorizontalDivider()
    }
}

@Composable
private fun Contagens(necessarias: Long, disponiveis: Long, usadas: Long, faltam: Long) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Contagem(R.string.necessarias, necessarias, destaque = false)
        Contagem(R.string.disponiveis, disponiveis, destaque = false)
        Contagem(R.string.usadas, usadas, destaque = false)
        Contagem(R.string.faltam, faltam, destaque = faltam > 0L)
    }
}

@Composable
private fun Contagem(rotulo: Int, valor: Long, destaque: Boolean) {
    Column {
        Text(
            stringResource(rotulo),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            formatarNumero(valor),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (destaque) FontWeight.Bold else FontWeight.Normal,
            color = if (destaque) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Quantidade(valor: Long) {
    Text("${formatarNumero(valor)} ×", style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Dicionario.nomeDaCor(chave: ChavePeca): String =
    cores[chave.corId]?.nome?.exibido ?: stringResource(R.string.cor_desconhecida)

@Composable
private fun Dicionario.troca(alocacao: Alocacao): String =
    stringResource(R.string.no_lugar_de, nomeDaCor(alocacao.ofertada), nomeDaCor(alocacao.requerida))

@Composable
fun Dicionario.nomeDaFigura(figNum: String): String =
    figuras[figNum]?.nome?.exibido ?: stringResource(R.string.figura_sem_descricao)
