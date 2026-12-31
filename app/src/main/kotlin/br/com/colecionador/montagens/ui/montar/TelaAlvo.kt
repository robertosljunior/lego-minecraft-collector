package br.com.colecionador.montagens.ui.montar

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import br.com.colecionador.core.Comparacao
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.Situacao
import br.com.colecionador.montagens.R
import br.com.colecionador.montagens.texto.enderecoDoManual
import br.com.colecionador.montagens.texto.formatarNumero
import br.com.colecionador.montagens.texto.formatarPercentual
import br.com.colecionador.montagens.ui.LocalAvisos
import br.com.colecionador.montagens.ui.componentes.BarraDeCobertura
import br.com.colecionador.montagens.ui.componentes.BarraDeTitulo
import br.com.colecionador.montagens.ui.componentes.BotaoDeIcone
import br.com.colecionador.montagens.ui.componentes.EstadoVazio
import br.com.colecionador.montagens.ui.componentes.Etiqueta
import br.com.colecionador.montagens.ui.componentes.LinhaDeEscolha
import br.com.colecionador.montagens.ui.componentes.Recado
import br.com.colecionador.montagens.ui.componentes.TituloDeSecao
import br.com.colecionador.montagens.ui.componentes.Tom
import br.com.colecionador.montagens.ui.icones.Icones
import br.com.colecionador.montagens.ui.plural
import br.com.colecionador.montagens.ui.rotulo
import br.com.colecionador.montagens.ui.texto

/** Ficha que resolve a decisão: o que dá para montar, o que falta e o que muda ao desmontar algo. */
@Composable
fun TelaAlvo(estado: EstadoAlvo, modo: ModoCor, modelo: MontarViewModel, acoes: AcoesDeMontar, ladoALado: Boolean) {
    val voltar = if (ladoALado) null else modelo::fecharAlvo
    val alvo = estado.conteudo
    if (alvo == null) {
        Column {
            BarraDeTitulo(estado.setNum, aoVoltar = voltar)
            EstadoVazio(Icones.Aviso, stringResource(R.string.alvo_ausente), null)
        }
        return
    }

    var aba by rememberSaveable(estado.setNum) { mutableStateOf(AbaDoAlvo.PECAS) }
    var soFaltantes by rememberSaveable(estado.setNum) { mutableStateOf(false) }
    var simulacaoAberta by rememberSaveable(estado.setNum) { mutableStateOf(alvo.simulando) }
    var compartilhando by rememberSaveable(estado.setNum) { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "titulo") {
            BarraDeTitulo(alvo.conjunto.nome.exibido, aoVoltar = voltar) {
                BotaoDeIcone(
                    if (alvo.favorito) Icones.FavoritoMarcado else Icones.Favorito,
                    stringResource(if (alvo.favorito) R.string.desfavoritar else R.string.favoritar, alvo.conjunto.nome.exibido),
                    { modelo.favoritar(estado.setNum, !alvo.favorito) },
                )
            }
        }
        item(key = "resumo") { Resumo(alvo, modo, modelo) }
        if (alvo.detalhe.resumo.situacao != Situacao.SEM_INVENTARIO) {
            item(key = "acoes") {
                Acoes(
                    alvo = alvo,
                    simulacaoAberta = simulacaoAberta,
                    aoSimular = {
                        simulacaoAberta = !simulacaoAberta
                        if (!simulacaoAberta) modelo.encerrarSimulacao()
                    },
                    aoCompartilhar = { compartilhando = true },
                )
            }
            if (simulacaoAberta) {
                item(key = "simulacao") {
                    PainelDeSimulacao(alvo, modelo, acoes) {
                        simulacaoAberta = false
                        modelo.encerrarSimulacao()
                    }
                }
            }
            item(key = "abas") {
                Abas(aba) { aba = it }
            }
            when (aba) {
                AbaDoAlvo.PECAS -> linhasDePecas(alvo, soFaltantes) { soFaltantes = it }
                AbaDoAlvo.ONDE -> linhasDeColeta(alvo)
                AbaDoAlvo.MINIFIGURAS -> linhasDeFiguras(alvo)
            }
        }
    }
    if (compartilhando) PreviaDeCompartilhamento(alvo) { compartilhando = false }
}

enum class AbaDoAlvo(val rotulo: Int) {
    PECAS(R.string.aba_pecas),
    ONDE(R.string.aba_onde),
    MINIFIGURAS(R.string.aba_minifiguras),
}

/** Com letras grandes as abas rolam na horizontal, para não quebrar uma palavra no meio. */
@Composable
private fun Abas(ativa: AbaDoAlvo, aoEscolher: (AbaDoAlvo) -> Unit) {
    val abas = @Composable {
        for (opcao in AbaDoAlvo.entries) {
            Tab(
                selected = ativa == opcao,
                onClick = { aoEscolher(opcao) },
                modifier = Modifier.heightIn(min = 48.dp),
                text = { Text(stringResource(opcao.rotulo)) },
            )
        }
    }
    if (LocalDensity.current.fontScale > 1.3f) {
        PrimaryScrollableTabRow(selectedTabIndex = ativa.ordinal, edgePadding = 0.dp, tabs = abas)
    } else {
        PrimaryTabRow(selectedTabIndex = ativa.ordinal, tabs = abas)
    }
}

@Composable
private fun Resumo(alvo: ConteudoDoAlvo, modo: ModoCor, modelo: MontarViewModel) {
    val resumo = alvo.detalhe.resumo
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.identificacao, alvo.conjunto.setNum, alvo.conjunto.ano.toString()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (resumo.situacao == Situacao.SEM_INVENTARIO) {
            Recado(stringResource(R.string.situacao_sem_inventario_texto), tom = Tom.ATENCAO)
            return@Column
        }
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(
                stringResource(R.string.numero_de_total, formatarNumero(resumo.atendidas), formatarNumero(resumo.necessarias)),
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                stringResource(
                    if (resumo.modo == ModoCor.EXATA) R.string.pecas_cores_originais else R.string.pecas_outras_cores,
                    formatarPercentual(resumo.atendidas, resumo.necessarias),
                ),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (alvo.simulando) Etiqueta(stringResource(R.string.numeros_da_simulacao), Icones.Escudo, tom = Tom.ATENCAO)
        BarraDeCobertura(resumo)
        FrasesDeFalta(resumo)
        SeletorDeModo(modo) { novo -> modelo.mudarPreferencias { it.copy(modo = novo) } }
        FraseDeOutrasCores(resumo)
        if (resumo.estimativa && resumo.situacao != Situacao.PROVAVELMENTE_COMPLETO) {
            Recado(stringResource(R.string.estimativa_alvo), tom = Tom.ATENCAO)
        }
        if (alvo.copiasProprias > 0) {
            LinhaDeEscolha(
                titulo = plural(R.plurals.nao_contar_propria, alvo.copiasProprias.toLong()),
                texto = stringResource(R.string.nao_contar_propria_texto),
                ligada = alvo.cenario.semCopiasDoAlvo,
                aoMudar = { modelo.contarCopiasDoAlvo(!it) },
            )
        }
    }
}

@Composable
private fun FrasesDeFalta(resumo: Comparacao) {
    val frase = situacaoEmUmaFrase(resumo)
    if (frase != null) {
        val completa = resumo.situacao == Situacao.COMPLETO_NAS_CORES_ORIGINAIS ||
            resumo.situacao == Situacao.COMPLETO_COM_OUTRAS_CORES
        Recado(
            frase,
            icone = if (completa) Icones.Conferir else Icones.Aviso,
            tom = if (completa) Tom.POSITIVO else Tom.ATENCAO,
            anunciar = true,
        )
        return
    }
    val figuras = resumo.figurasFaltantes
    val pecas = plural(R.plurals.ainda_faltam_pecas, resumo.faltam, plural(R.plurals.tipos_e_cores, resumo.tiposEmFalta.toLong()))
    val daFigura = when {
        figuras == null -> stringResource(R.string.figuras_nao_verificadas) + "."
        figuras > 0L -> plural(R.plurals.faltam_tambem_minifiguras, figuras)
        else -> null
    }
    Text(listOfNotNull(pecas, daFigura).joinToString(" "), style = MaterialTheme.typography.bodyLarge)
}

/** Mensagem da tabela "Como dizer que está pronto". `null` quando faltam peças, caso em que os números falam. */
@Composable
fun situacaoEmUmaFrase(resumo: Comparacao): String? = when (resumo.situacao) {
    Situacao.SEM_INVENTARIO -> stringResource(R.string.situacao_sem_inventario)
    Situacao.FALTAM_PECAS -> null
    Situacao.FIGURAS_NAO_VERIFICADAS -> stringResource(R.string.situacao_figuras_nao_verificadas)
    Situacao.FALTAM_FIGURAS -> plural(R.plurals.situacao_faltam_figuras, resumo.figurasFaltantes ?: 0L)
    Situacao.COMPLETO_COM_OUTRAS_CORES -> stringResource(R.string.situacao_outras_cores)
    Situacao.PROVAVELMENTE_COMPLETO -> stringResource(R.string.situacao_provavel)
    Situacao.COMPLETO_NAS_CORES_ORIGINAIS -> stringResource(R.string.situacao_completo)
}

@Composable
private fun FraseDeOutrasCores(resumo: Comparacao) {
    val texto = when {
        resumo.modo == ModoCor.QUALQUER_COR ->
            if (resumo.substituidas > 0L) plural(R.plurals.outras_cores_em_uso, resumo.substituidas) else null
        resumo.faltamExatas == 0L -> null
        resumo.substituiveis == 0L -> stringResource(R.string.outras_cores_nao_ajuda)
        else -> {
            val depois = if (resumo.faltamQualquerCor == 0L) {
                stringResource(R.string.outras_cores_completa)
            } else {
                plural(R.plurals.ainda_faltara, resumo.faltamQualquerCor)
            }
            plural(R.plurals.outras_cores_aproveita, resumo.substituiveis) + " " + depois
        }
    } ?: return
    Text(texto, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Acoes(alvo: ConteudoDoAlvo, simulacaoAberta: Boolean, aoSimular: () -> Unit, aoCompartilhar: () -> Unit) {
    val contexto = LocalContext.current
    val avisos = LocalAvisos.current
    val manual = enderecoDoManual(alvo.conjunto.setNum)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(aoCompartilhar, Modifier.heightIn(min = 48.dp)) {
                Icon(Icones.Compartilhar, null, Modifier.size(18.dp))
                Text(stringResource(R.string.compartilhar_faltas), Modifier.padding(start = 8.dp))
            }
            OutlinedButton(aoSimular, Modifier.heightIn(min = 48.dp)) {
                Icon(Icones.Escudo, null, Modifier.size(18.dp))
                Text(
                    stringResource(if (simulacaoAberta) R.string.encerrar_simulacao else R.string.simular_desmontagem),
                    Modifier.padding(start = 8.dp),
                )
            }
            if (manual != null) {
                OutlinedButton(
                    {
                        try {
                            contexto.startActivity(Intent(Intent.ACTION_VIEW, manual.toUri()))
                        } catch (_: ActivityNotFoundException) {
                            avisos.mostrar(R.string.sem_navegador)
                        }
                    },
                    Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icones.Manual, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.abrir_manual), Modifier.padding(start = 8.dp))
                }
            }
        }
        if (manual != null) {
            Text(
                stringResource(R.string.abrir_manual_aviso),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PainelDeSimulacao(alvo: ConteudoDoAlvo, modelo: MontarViewModel, acoes: AcoesDeMontar, aoEncerrar: () -> Unit) {
    Surface(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TituloDeSecao(stringResource(R.string.simulacao_titulo))
            if (alvo.protegidas.isEmpty()) {
                Text(stringResource(R.string.simulacao_sem_protegidas), style = MaterialTheme.typography.bodyMedium)
                TextButton(aoEncerrar) { Text(stringResource(R.string.fechar)) }
                return@Column
            }
            Text(stringResource(R.string.simulacao_escolha), style = MaterialTheme.typography.bodyMedium)
            for (protegida in alvo.protegidas) {
                EscolhaDeCopia(protegida, modelo, acoes)
            }
            if (alvo.simulacaoLimitadaPeloFiltro) {
                Text(stringResource(R.string.simulacao_filtrada), style = MaterialTheme.typography.bodyMedium)
            }
            if (alvo.simulando) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSecondaryContainer)
                FlowRow(
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Momento(R.string.simulacao_antes, alvo.antes)
                    Momento(R.string.simulacao_depois, alvo.detalhe.resumo)
                }
            }
            Text(stringResource(R.string.simulacao_aviso), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun EscolhaDeCopia(protegida: ProtegidaNaSimulacao, modelo: MontarViewModel, acoes: AcoesDeMontar) {
    val copia = protegida.copia
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .toggleable(protegida.liberada, role = Role.Checkbox) { modelo.liberarNaSimulacao(copia.id, it) },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(protegida.liberada, onCheckedChange = null)
            Column {
                Text(copia.conjunto.nome.exibido, style = MaterialTheme.typography.titleSmall)
                Text(copia.rotulo().texto(), style = MaterialTheme.typography.bodyMedium)
                Text(ganhoEmTexto(protegida), style = MaterialTheme.typography.bodyMedium)
            }
        }
        BotaoDeIcone(
            Icones.Avancar,
            stringResource(R.string.abrir_ficha_de, copia.conjunto.nome.exibido, copia.rotulo().texto()),
            { acoes.abrirCopia(copia.id) },
        )
    }
}

@Composable
private fun ganhoEmTexto(protegida: ProtegidaNaSimulacao): String {
    if (protegida.liberada) return stringResource(R.string.liberada_na_simulacao)
    val partes = listOfNotNull(
        if (protegida.ganhoPecas > 0L) plural(R.plurals.ganho_pecas, protegida.ganhoPecas) else null,
        if (protegida.ganhoFiguras > 0L) plural(R.plurals.ganho_minifiguras, protegida.ganhoFiguras) else null,
    )
    return if (partes.isEmpty()) stringResource(R.string.ganho_nenhum) else partes.joinToString(" · ")
}

@Composable
private fun Momento(rotulo: Int, comparacao: Comparacao) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(stringResource(rotulo), style = MaterialTheme.typography.labelLarge)
        Text(
            stringResource(R.string.numero_de_total, formatarNumero(comparacao.atendidas), formatarNumero(comparacao.necessarias)),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            if (comparacao.faltam == 0L) stringResource(R.string.nenhuma_falta) else plural(R.plurals.faltam_pecas, comparacao.faltam),
            style = MaterialTheme.typography.bodyMedium,
        )
        val figuras = comparacao.figurasNecessarias
        if (figuras != null && figuras > 0L) {
            Text(
                stringResource(
                    R.string.progresso_minifiguras,
                    formatarNumero(comparacao.figurasAtendidas),
                    formatarNumero(figuras),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun PreviaDeCompartilhamento(alvo: ConteudoDoAlvo, aoFechar: () -> Unit) {
    val contexto = LocalContext.current
    val avisos = LocalAvisos.current
    val titulo = stringResource(R.string.compartilhar_faltas)
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(stringResource(R.string.previa_compartilhar)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (alvo.simulando) {
                    Text(stringResource(R.string.previa_compartilhar_simulacao), style = MaterialTheme.typography.titleSmall)
                }
                SelectionContainer { Text(alvo.textoDeFaltas, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = {
            Button({
                val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, alvo.textoDeFaltas)
                try {
                    contexto.startActivity(Intent.createChooser(envio, titulo))
                } catch (_: ActivityNotFoundException) {
                    avisos.mostrar(R.string.sem_app_para_compartilhar)
                }
                aoFechar()
            }) { Text(stringResource(R.string.compartilhar)) }
        },
        dismissButton = { TextButton(aoFechar) { Text(stringResource(R.string.cancelar)) } },
    )
}
