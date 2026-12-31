package br.com.colecionador.montagens.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.colecionador.core.ChavePeca
import br.com.colecionador.core.Item
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.CorInfo
import br.com.colecionador.montagens.dados.Dicionario
import br.com.colecionador.montagens.dados.LoteInfo
import br.com.colecionador.montagens.texto.normalizar
import br.com.colecionador.montagens.ui.componentes.AmostraDeCor
import br.com.colecionador.montagens.ui.componentes.IconeDeForma

/** Categoria usada só na tela para o desenho de minifigura. Não existe na fonte. */
private const val CATEGORIA_DE_FIGURA = 13

/** Peça ou figura com tudo o que a tela mostra dela. */
@Immutable
data class ItemDescrito(
    val item: Item,
    val nome: String?,
    val nomeOriginal: String?,
    val cor: CorInfo?,
    val nomeDaCor: String?,
    val categoriaId: Int?,
) {
    /** Texto em que a busca por código, descrição ou cor procura. */
    val textoDeBusca: String = normalizar(listOfNotNull(codigo, nome, nomeOriginal, nomeDaCor).joinToString(" "))
}

val ItemDescrito.codigo: String
    get() = when (item) {
        is Item.Peca -> item.chave.partNum
        is Item.Figura -> item.figNum
    }

/** Chave estável para listas e para guardar a seleção. */
val Item.chaveDeTela: String
    get() = when (this) {
        is Item.Peca -> "p/${chave.corId}/${chave.partNum}"
        is Item.Figura -> "f/$figNum"
    }

/** Inverso de [chaveDeTela], ou `null` se o texto não vier dela. */
fun itemDaChaveDeTela(chave: String): Item? {
    val partes = chave.split('/', limit = 3)
    return when {
        partes.size == 2 && partes[0] == "f" -> Item.Figura(partes[1])
        partes.size == 3 && partes[0] == "p" -> partes[1].toIntOrNull()?.let { Item.Peca(ChavePeca(partes[2], it)) }
        else -> null
    }
}

/** Se o catálogo atual não conhece mais o item, vale o nome guardado no [lote]. */
fun Dicionario.descrever(item: Item, lote: LoteInfo? = null): ItemDescrito = when (item) {
    is Item.Peca -> {
        val peca = pecas[item.chave.partNum]
        val cor = cores[item.chave.corId]
        ItemDescrito(
            item = item,
            nome = peca?.nome?.exibido ?: lote?.nomeDoItem,
            nomeOriginal = peca?.nome?.original,
            cor = cor,
            nomeDaCor = cor?.nome?.exibido ?: lote?.nomeDaCor,
            categoriaId = peca?.categoriaId,
        )
    }
    is Item.Figura -> {
        val figura = figuras[item.figNum]
        ItemDescrito(item, figura?.nome?.exibido ?: lote?.nomeDoItem, figura?.nome?.original, null, null, CATEGORIA_DE_FIGURA)
    }
}

/** `Placa 2 × 4 · Preto`, ou só o nome da figura. */
@Composable
fun ItemDescrito.titulo(): String = when (item) {
    is Item.Peca -> {
        val peca = nome ?: stringResource(R.string.peca_sem_descricao)
        "$peca · ${nomeDaCor ?: stringResource(R.string.cor_desconhecida)}"
    }
    is Item.Figura -> nome ?: stringResource(R.string.figura_sem_descricao)
}

@Composable
fun ItemDescrito.codigos(): String = when (item) {
    is Item.Peca -> stringResource(R.string.codigo_e_cor, item.chave.partNum, item.chave.corId)
    is Item.Figura -> stringResource(R.string.codigo, item.figNum)
}

/** Amostra, formato, nome e códigos de um item, com [detalhe] abaixo e [fim] à direita. */
@Composable
fun LinhaDeItem(
    item: ItemDescrito,
    modifier: Modifier = Modifier,
    detalhe: String? = null,
    fim: @Composable () -> Unit = {},
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (item.item is Item.Peca) AmostraDeCor(item.cor)
        IconeDeForma(item.categoriaId)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.titulo(), style = MaterialTheme.typography.titleSmall)
            Text(
                item.codigos(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (detalhe != null) Text(detalhe, style = MaterialTheme.typography.bodyMedium)
        }
        fim()
    }
}
