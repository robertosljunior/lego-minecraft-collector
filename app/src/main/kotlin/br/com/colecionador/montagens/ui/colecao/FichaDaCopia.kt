package br.com.colecionador.montagens.ui.colecao

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.dados.CopiaInfo
import br.com.colecionador.montagens.ui.LinhaDeItem
import br.com.colecionador.montagens.ui.chaveDeTela
import br.com.colecionador.montagens.ui.componentes.BarraDeTitulo
import br.com.colecionador.montagens.ui.componentes.CampoDeBusca
import br.com.colecionador.montagens.ui.componentes.CampoDeLocal
import br.com.colecionador.montagens.ui.componentes.Confirmacao
import br.com.colecionador.montagens.ui.componentes.LinhaDeEscolha
import br.com.colecionador.montagens.ui.componentes.Recado
import br.com.colecionador.montagens.ui.componentes.SeletorDeQuantidade
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.novaOperacao
import br.com.colecionador.montagens.ui.plural
import br.com.colecionador.montagens.ui.titulo
import java.io.Serializable

private enum class Pergunta { LIBERAR, REMOVER }

/** Perda ou reencontro em preenchimento. Guarda só a [chave] do item, para voltar depois de um giro com o saldo atual. */
private data class Lancamento(
    val chave: String,
    val reencontro: Boolean,
    val operacao: String = novaOperacao(),
) : Serializable

/** Local, proteção, conferência e perdas de uma cópia física. */
@Composable
fun FichaDaCopia(ficha: Ficha, locais: List<String>, gravando: Boolean, modelo: ColecaoViewModel, ladoALado: Boolean) {
    val copia = ficha.copia
    var pergunta by rememberSaveable(copia.id) { mutableStateOf<Pergunta?>(null) }
    var lancamento by rememberSaveable(copia.id) { mutableStateOf<Lancamento?>(null) }

    val rolagem = rememberLazyListState()

    if (ficha.paraRegistrar != null) {
        EscolhaDaPerda(ficha.paraRegistrar, modelo) { lancamento = Lancamento(it.item.item.chaveDeTela, reencontro = false) }
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            rolagem,
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "titulo") {
                BarraDeTitulo(copia.conjunto.nome.exibido, aoVoltar = if (ladoALado) null else modelo::fecharFicha)
            }
            item(key = "resumo") { ResumoDaCopia(ficha) }
            item(key = "estado") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinhaDeEscolha(
                        titulo = stringResource(R.string.ficha_protecao),
                        texto = stringResource(if (copia.protegida) R.string.ficha_protecao_ligada else R.string.ficha_protecao_desligada),
                        ligada = copia.protegida,
                        aoMudar = { if (it) modelo.proteger(copia, true) else pergunta = Pergunta.LIBERAR },
                        habilitada = !gravando,
                    )
                    LinhaDeEscolha(
                        titulo = stringResource(R.string.ficha_conferida),
                        texto = stringResource(if (copia.conferida) R.string.ficha_conferida_ligada else R.string.ficha_conferida_desligada),
                        ligada = copia.conferida,
                        aoMudar = { modelo.conferir(copia, it) },
                        habilitada = !gravando,
                    )
                }
            }
            item(key = "local") { EdicaoDoLocal(copia, locais, gravando, modelo) }
            item(key = "perdas-titulo") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TituloDeSecao(stringResource(R.string.perdas_atuais))
                    Text(
                        if (ficha.resumo.perdidas == 0L) {
                            stringResource(R.string.ficha_sem_perdas)
                        } else {
                            plural(R.plurals.ficha_perdas, ficha.resumo.perdidas)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(modelo::abrirRegistro, Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.registrar_perda))
                    }
                    if (ficha.perdas.isNotEmpty()) {
                        Text(stringResource(R.string.reencontro_ajuda), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(ficha.perdas, key = { "perda-${it.item.item.chaveDeTela}" }) { perda ->
                val descricao = stringResource(R.string.encontrei_descricao, perda.item.titulo())
                LinhaDeItem(
                    perda.item,
                    Modifier.padding(horizontal = 16.dp),
                    detalhe = plural(R.plurals.perdidas, perda.quantidade),
                ) {
                    TextButton(
                        { lancamento = Lancamento(perda.item.item.chaveDeTela, reencontro = true) },
                        Modifier.heightIn(min = 48.dp).semantics { contentDescription = descricao },
                    ) { Text(stringResource(R.string.encontrei_a_peca)) }
                }
            }
            if (ficha.historico.isNotEmpty()) {
                item(key = "historico-titulo") {
                    TituloDeSecao(stringResource(R.string.historico), Modifier.padding(horizontal = 16.dp))
                }
                items(ficha.historico, key = { "historico-${it.correcao.id}" }) { linha ->
                    LinhaDeHistorico(linha, gravando) { modelo.desfazerCorrecao(linha.correcao) }
                }
            }
            item(key = "remover") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider()
                    TextButton({ pergunta = Pergunta.REMOVER }, Modifier.heightIn(min = 48.dp), enabled = !gravando) {
                        Icon(Icones.Remover, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                        Text(
                            stringResource(R.string.remover_copia),
                            Modifier.padding(start = 8.dp),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    when (pergunta) {
        Pergunta.LIBERAR -> Confirmacao(
            titulo = stringResource(R.string.liberar_titulo),
            texto = stringResource(R.string.liberar_texto),
            confirmar = R.string.liberar,
            aoConfirmar = {
                pergunta = null
                modelo.proteger(copia, false)
            },
            aoCancelar = { pergunta = null },
        )
        Pergunta.REMOVER -> Confirmacao(
            titulo = stringResource(R.string.remover_copia_titulo),
            texto = stringResource(R.string.remover_copia_texto, conteudoEmTexto(ficha.resumo.pecas, ficha.resumo.figuras)),
            confirmar = R.string.remover,
            aoConfirmar = {
                pergunta = null
                modelo.remover(copia)
            },
            aoCancelar = { pergunta = null },
        )
        null -> Unit
    }
    lancamento?.let { atual ->
        val motivo = stringResource(R.string.motivo_perdida)
        val linha = (if (atual.reencontro) ficha.perdas else ficha.paraRegistrar.orEmpty())
            .firstOrNull { it.item.item.chaveDeTela == atual.chave } ?: return@let
        DialogoDeQuantidade(linha, atual, aoFechar = { lancamento = null }) { quantidade ->
            lancamento = null
            val item = linha.item.item
            if (atual.reencontro) {
                modelo.registrarReencontro(atual.operacao, copia, item, quantidade)
            } else {
                modelo.registrarPerda(atual.operacao, copia, item, quantidade, motivo)
            }
        }
    }
}

@Composable
private fun ResumoDaCopia(ficha: Ficha) {
    val copia = ficha.copia
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(
                R.string.identificacao,
                copia.conjunto.setNum,
                if (copia.totalDoConjunto > 1) {
                    stringResource(R.string.copia_numerada, copia.numero, copia.totalDoConjunto)
                } else {
                    stringResource(R.string.copia_unica)
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(conteudoEmTexto(ficha.resumo.pecas, ficha.resumo.figuras), style = MaterialTheme.typography.headlineSmall)
        EtiquetasDaCopia(ficha.resumo)
        if (!copia.conjunto.noCatalogoAtivo) Recado(stringResource(R.string.revisao_anterior))
    }
}

@Composable
private fun EdicaoDoLocal(copia: CopiaInfo, locais: List<String>, gravando: Boolean, modelo: ColecaoViewModel) {
    var local by rememberSaveable(copia.id, copia.localizacao) { mutableStateOf(copia.localizacao) }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TituloDeSecao(stringResource(R.string.ficha_local))
        CampoDeLocal(local, { local = it }, locais)
        if (local.trim() != copia.localizacao) {
            Button({ modelo.mudarLocal(copia, local) }, Modifier.heightIn(min = 48.dp), enabled = !gravando) {
                Text(stringResource(R.string.salvar_local))
            }
        }
    }
}

@Composable
private fun LinhaDeHistorico(linha: LinhaDoHistorico, gravando: Boolean, aoDesfazer: () -> Unit) {
    val correcao = linha.correcao
    val acao = descreverCorrecao(correcao.perda, estorno = correcao.estornaId != null)
    val descricao = stringResource(R.string.desfazer_correcao, acao, linha.item.titulo())
    LinhaDeItem(
        linha.item,
        Modifier.padding(horizontal = 16.dp),
        detalhe = if (correcao.estornada) stringResource(R.string.identificacao, acao, stringResource(R.string.historico_desfeita)) else acao,
    ) {
        if (correcao.estornaId == null && !correcao.estornada) {
            TextButton(aoDesfazer, Modifier.heightIn(min = 48.dp).semantics { contentDescription = descricao }, enabled = !gravando) {
                Text(stringResource(R.string.desfazer))
            }
        }
    }
}

@Composable
private fun descreverCorrecao(perda: Long, estorno: Boolean): String = when {
    estorno && perda < 0L -> stringResource(R.string.historico_estorno_de_perda)
    estorno -> stringResource(R.string.historico_estorno_de_reencontro)
    perda > 0L -> plural(R.plurals.historico_perda, perda)
    else -> plural(R.plurals.historico_reencontro, -perda)
}

@Composable
private fun EscolhaDaPerda(itens: List<ItemComQuantidade>, modelo: ColecaoViewModel, aoEscolher: (ItemComQuantidade) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "titulo") {
            BarraDeTitulo(stringResource(R.string.registrar_perda), aoVoltar = modelo::fecharRegistro)
        }
        item(key = "busca") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.registrar_perda_ajuda), style = MaterialTheme.typography.bodyLarge)
                CampoDeBusca(modelo.consultaDePerda.valor, modelo.consultaDePerda::mudar, stringResource(R.string.buscar_na_copia))
            }
        }
        if (itens.isEmpty()) {
            item(key = "nada") {
                Text(stringResource(R.string.sem_resultado), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
        items(itens, key = { it.item.item.chaveDeTela }) { linha ->
            LinhaDeItem(
                linha.item,
                Modifier.fillMaxWidth().clickable { aoEscolher(linha) }.padding(horizontal = 16.dp, vertical = 8.dp),
                detalhe = plural(R.plurals.saldo_na_copia, linha.quantidade),
            ) { Icon(Icones.Avancar, contentDescription = null) }
        }
    }
}

@Composable
private fun DialogoDeQuantidade(
    linha: ItemComQuantidade,
    lancamento: Lancamento,
    aoFechar: () -> Unit,
    aoConfirmar: (Int) -> Unit,
) {
    var quantidade by rememberSaveable(lancamento.operacao) { mutableIntStateOf(1) }
    val faixa = 1..linha.quantidade.toInt()
    @StringRes val titulo = if (lancamento.reencontro) R.string.quantas_encontradas else R.string.quantas_perdidas
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(stringResource(titulo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LinhaDeItem(linha.item)
                SeletorDeQuantidade(quantidade, { quantidade = it }, faixa, R.string.quantidade)
            }
        },
        confirmButton = {
            Button({ aoConfirmar(quantidade) }, enabled = quantidade in faixa) {
                Text(stringResource(if (lancamento.reencontro) R.string.devolver_a_copia else R.string.registrar_perda))
            }
        },
        dismissButton = { TextButton(aoFechar) { Text(stringResource(R.string.cancelar)) } },
    )
}
