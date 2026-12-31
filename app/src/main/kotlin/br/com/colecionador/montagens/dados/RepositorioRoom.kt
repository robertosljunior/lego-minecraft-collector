package br.com.colecionador.montagens.dados

import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import android.util.Log
import br.com.colecionador.core.Item
import br.com.colecionador.core.Limites
import br.com.colecionador.montagens.catalogo.LeitorDePacote
import br.com.colecionador.montagens.catalogo.LeituraDePacote
import br.com.colecionador.montagens.catalogo.PacoteDeCatalogo
import br.com.colecionador.montagens.dados.banco.BancoColecao
import br.com.colecionador.montagens.dados.banco.ChaveDeItem
import br.com.colecionador.montagens.dados.banco.CopiaEntidade
import br.com.colecionador.montagens.dados.banco.CorrecaoEntidade
import br.com.colecionador.montagens.dados.banco.FavoritoEntidade
import br.com.colecionador.montagens.dados.banco.LoteEntidade
import br.com.colecionador.montagens.dados.banco.OperacaoEntidade
import br.com.colecionador.montagens.dados.banco.PreferenciaEntidade
import br.com.colecionador.montagens.dados.banco.emTransacao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Coleção guardada em um banco Room. Precisa haver uma única instância por banco, porque ela mantém em memória o
 * conteúdo das revisões em uso.
 */
internal class RepositorioRoom(
    override val escopo: Escopo,
    private val banco: BancoColecao,
    private val despachante: CoroutineDispatcher = Dispatchers.IO,
    private val relogio: () -> Long = System::currentTimeMillis,
    aoConcluirEtapa: suspend (EtapaDaImportacao) -> Unit = {},
) : RepositorioColecao {
    private val catalogo = banco.catalogo()
    private val colecao = banco.colecao()
    private val escolhas = banco.escolhas()
    private val leitorDePacote = LeitorDePacote()
    private val leitorDaFoto = LeitorDaFoto(banco)
    private val importador = ImportadorDeCatalogo(banco, relogio, aoConcluirEtapa)

    override val foto: Flow<FotoColecao> = banco.invalidationTracker
        .createFlow(*TABELAS_DA_FOTO)
        .map { leitorDaFoto.ler() }
        .flowOn(despachante)
        .conflate()

    override val preferencias: Flow<PreferenciasMontagem> = escolhas.preferencia()
        .map { it?.paraPreferencias() ?: PreferenciasMontagem() }
        .distinctUntilChanged()

    // Cópias

    override suspend fun adicionarCopias(operacaoId: String, pedido: PedidoDeCopias): ResultadoEscrita =
        gravar(operacaoId) {
            if (pedido.quantidade !in 1..PedidoDeCopias.QUANTIDADE_MAXIMA) recusar(MotivoRecusa.QUANTIDADE_INVALIDA)
            if (!catalogo.existeRevisao(pedido.revisaoId)) recusar(MotivoRecusa.NAO_ENCONTRADO)
            val agora = relogio()
            colecao.inserirCopias(
                List(pedido.quantidade) {
                    CopiaEntidade(
                        id = UUID.randomUUID().toString(),
                        revisaoId = pedido.revisaoId,
                        localizacao = pedido.localizacao.trim(),
                        protegida = pedido.protegida,
                        conferida = pedido.conferida,
                        criadaEm = agora,
                    )
                },
            )
        }

    override suspend fun alterarCopia(
        operacaoId: String,
        copiaId: String,
        alteracao: AlteracaoDeCopia,
    ): ResultadoEscrita = gravar(operacaoId) {
        val copia = copiaPresente(copiaId)
        colecao.atualizarCopia(
            copia.copy(
                localizacao = alteracao.localizacao?.trim() ?: copia.localizacao,
                protegida = alteracao.protegida ?: copia.protegida,
                conferida = alteracao.conferida ?: copia.conferida,
            ),
        )
    }

    override suspend fun removerCopia(operacaoId: String, copiaId: String): ResultadoEscrita = gravar(operacaoId) {
        colecao.atualizarCopia(copiaPresente(copiaId).copy(removidaEm = relogio()))
    }

    override suspend fun restaurarCopia(operacaoId: String, copiaId: String): ResultadoEscrita = gravar(operacaoId) {
        val copia = colecao.copia(copiaId) ?: recusar(MotivoRecusa.NAO_ENCONTRADO)
        colecao.atualizarCopia(copia.copy(removidaEm = null))
    }

    // Livro de correções

    override suspend fun registrarPerda(
        operacaoId: String,
        copiaId: String,
        item: Item,
        quantidade: Int,
        motivo: String,
    ): ResultadoEscrita = gravar(operacaoId) {
        exigirQuantidade(quantidade)
        lancar(operacaoId, copiaPresente(copiaId), ChaveDeItem.de(item), quantidade.toLong(), motivo.trim())
    }

    override suspend fun registrarReencontro(
        operacaoId: String,
        copiaId: String,
        item: Item,
        quantidade: Int,
    ): ResultadoEscrita = gravar(operacaoId) {
        exigirQuantidade(quantidade)
        lancar(operacaoId, copiaPresente(copiaId), ChaveDeItem.de(item), -quantidade.toLong(), motivo = "Reencontro")
    }

    override suspend fun estornarCorrecao(operacaoId: String, correcaoId: String): ResultadoEscrita =
        gravar(operacaoId) {
            val correcao = colecao.correcao(correcaoId) ?: recusar(MotivoRecusa.NAO_ENCONTRADO)
            val copia = copiaPresente(correcao.copiaId)
            if (correcao.estornaId != null || colecao.foiEstornada(correcaoId)) recusar(MotivoRecusa.JA_ESTORNADA)
            lancar(operacaoId, copia, correcao.item, -correcao.perda, motivo = "Estorno", estornaId = correcaoId)
        }

    /** Única porta de entrada do livro: o total perdido de um item fica sempre entre zero e o que a revisão traz. */
    private suspend fun lancar(
        operacaoId: String,
        copia: CopiaEntidade,
        item: ChaveDeItem,
        perda: Long,
        motivo: String,
        estornaId: String? = null,
    ) {
        val base = quantidadeNaRevisao(copia.revisaoId, item) ?: recusar(MotivoRecusa.NAO_ENCONTRADO)
        val perdidas = colecao.perdas(copia.id, item.partNum, item.corId, item.figNum) + perda
        if (perdidas > base) recusar(MotivoRecusa.SALDO_INSUFICIENTE)
        if (perdidas < 0) recusar(MotivoRecusa.DEVOLUCAO_MAIOR_QUE_PERDA)
        colecao.inserirCorrecao(
            CorrecaoEntidade(
                operacaoId = operacaoId,
                copiaId = copia.id,
                item = item,
                perda = perda,
                motivo = motivo,
                estornaId = estornaId,
                criadaEm = relogio(),
            ),
        )
    }

    private suspend fun quantidadeNaRevisao(revisaoId: Long, item: ChaveDeItem): Long? =
        when (val chave = item.paraItem()) {
            is Item.Peca -> catalogo.quantidadeDaPeca(revisaoId, chave.chave.partNum, chave.chave.corId)
            is Item.Figura -> catalogo.quantidadeDaFigura(revisaoId, chave.figNum)
        }

    // Lotes avulsos

    override suspend fun adicionarLote(operacaoId: String, pedido: PedidoDeLote): ResultadoEscrita =
        gravar(operacaoId) {
            exigirQuantidade(pedido.quantidade)
            val (nomeDoItem, nomeDaCor) = nomesAtuais(pedido.item) ?: recusar(MotivoRecusa.NAO_ENCONTRADO)
            colecao.inserirLote(
                LoteEntidade(
                    id = operacaoId,
                    item = ChaveDeItem.de(pedido.item),
                    quantidade = pedido.quantidade.toLong(),
                    localizacao = pedido.localizacao.trim(),
                    conferido = pedido.conferido,
                    nomeDoItem = nomeDoItem,
                    nomeDaCor = nomeDaCor,
                    criadoEm = relogio(),
                ),
            )
        }

    override suspend fun alterarLote(
        operacaoId: String,
        loteId: String,
        alteracao: AlteracaoDeLote,
    ): ResultadoEscrita = gravar(operacaoId) {
        alteracao.quantidade?.let(::exigirQuantidade)
        val lote = lotePresente(loteId)
        colecao.atualizarLote(
            lote.copy(
                quantidade = alteracao.quantidade?.toLong() ?: lote.quantidade,
                localizacao = alteracao.localizacao?.trim() ?: lote.localizacao,
                conferido = alteracao.conferido ?: lote.conferido,
            ),
        )
    }

    override suspend fun removerLote(operacaoId: String, loteId: String): ResultadoEscrita = gravar(operacaoId) {
        colecao.atualizarLote(lotePresente(loteId).copy(removidoEm = relogio()))
    }

    override suspend fun restaurarLote(operacaoId: String, loteId: String): ResultadoEscrita = gravar(operacaoId) {
        val lote = colecao.lote(loteId) ?: recusar(MotivoRecusa.NAO_ENCONTRADO)
        colecao.atualizarLote(lote.copy(removidoEm = null))
    }

    /** Nome do item e da cor como a pessoa os vê hoje, ou `null` se o catálogo não conhece um dos dois. */
    private suspend fun nomesAtuais(item: Item): Pair<String, String?>? = when (item) {
        is Item.Peca -> {
            val peca = catalogo.peca(item.chave.partNum)
            val cor = catalogo.cor(item.chave.corId)
            if (peca == null || cor == null) null else Pair(peca.nomePt ?: peca.nome, cor.nomePt ?: cor.nome)
        }
        is Item.Figura -> catalogo.figura(item.figNum)?.let { Pair(it.nomePt ?: it.nome, null) }
    }

    // Escolhas de montagem

    override suspend fun definirFavorito(setNum: String, favorito: Boolean) = gravarEscolha {
        if (favorito) escolhas.marcarFavorito(FavoritoEntidade(setNum)) else escolhas.desmarcarFavorito(setNum)
    }

    override suspend fun salvarPreferencias(preferencias: PreferenciasMontagem) = gravarEscolha {
        escolhas.gravarPreferencia(preferencias.paraEntidade())
    }

    /** Um favorito que não pôde ser gravado não justifica interromper a pessoa. Continua valendo a escolha anterior. */
    private suspend fun gravarEscolha(gravacao: suspend () -> Unit) =
        traduzirFalhas<Unit>(aoFalhar = { Log.w("RepositorioRoom", "Escolha não gravada: $it") }, gravacao)

    // Catálogo

    override suspend fun analisarPacote(fonte: FonteDePacote): AnaliseDePacote = withContext(despachante) {
        when (val leitura = leitorDePacote.ler(fonte)) {
            is LeituraDePacote.Valida -> traduzirFalhas<AnaliseDePacote>(
                aoFalhar = { AnaliseDePacote.FalhaDeLeitura("Não foi possível consultar a coleção deste aparelho.") },
            ) { AnaliseDePacote.Valido(leitura.pacote, importador.prever(leitura.pacote)) }
            is LeituraDePacote.Recusada -> AnaliseDePacote.Recusado(leitura.erro)
            is LeituraDePacote.SemAcesso -> AnaliseDePacote.FalhaDeLeitura(leitura.detalhe)
        }
    }

    override suspend fun importarPacote(pacote: PacoteDeCatalogo): ResultadoImportacao =
        importar { importador.importar(pacote) }

    suspend fun importarSeVazio(pacote: PacoteDeCatalogo): ResultadoImportacao =
        importar { importador.importarSeVazio(pacote) }

    /** Apaga tudo e recomeça com o pacote. Recusa a coleção pessoal, que nunca pode ser apagada assim. */
    suspend fun recomecar(pacote: PacoteDeCatalogo): ResultadoImportacao {
        check(escopo == Escopo.DEMONSTRACAO) { "Só a demonstração pode ser reiniciada." }
        return importar { importador.recomecar(pacote) }
    }

    private suspend fun importar(gravacao: suspend () -> ResultadoImportacao): ResultadoImportacao =
        traduzirFalhas(aoFalhar = { ResultadoImportacao.Falhou(it) }, gravacao)

    // Transação e falhas

    /**
     * Aplica a ação uma única vez por operação. O identificador é gravado junto com o efeito, na mesma transação, e
     * uma recusa desfaz os dois, então a operação pode ser tentada de novo.
     */
    private suspend fun gravar(operacaoId: String, acao: suspend () -> Unit): ResultadoEscrita {
        require(operacaoId.isNotBlank()) { "Toda gravação precisa do identificador da operação." }
        return traduzirFalhas(aoFalhar = { ResultadoEscrita.Recusado(it) }) {
            try {
                banco.emTransacao {
                    val nova = colecao.registrarOperacao(OperacaoEntidade(operacaoId, relogio())) != JA_REGISTRADA
                    if (nova) acao()
                    if (nova) ResultadoEscrita.Gravado else ResultadoEscrita.JaGravado
                }
            } catch (e: OperacaoRecusada) {
                ResultadoEscrita.Recusado(e.motivo)
            }
        }
    }

    /** Só falhas do SQLite viram resultado. Cancelamento e defeitos do app seguem como exceção. */
    private suspend fun <R> traduzirFalhas(aoFalhar: (MotivoRecusa) -> R, gravacao: suspend () -> R): R = try {
        gravacao()
    } catch (_: SQLiteFullException) {
        aoFalhar(MotivoRecusa.SEM_ESPACO)
    } catch (_: SQLiteException) {
        aoFalhar(MotivoRecusa.FALHA_DE_GRAVACAO)
    }

    private suspend fun copiaPresente(id: String): CopiaEntidade =
        colecao.copia(id)?.takeIf { it.removidaEm == null } ?: recusar(MotivoRecusa.NAO_ENCONTRADO)

    private suspend fun lotePresente(id: String): LoteEntidade =
        colecao.lote(id)?.takeIf { it.removidoEm == null } ?: recusar(MotivoRecusa.NAO_ENCONTRADO)

    private fun exigirQuantidade(quantidade: Int) {
        if (quantidade !in 1..Limites.QUANTIDADE_MAXIMA) recusar(MotivoRecusa.QUANTIDADE_INVALIDA)
    }

    private fun recusar(motivo: MotivoRecusa): Nothing = throw OperacaoRecusada(motivo)

    /** Desfaz a transação em andamento. Não sai de [gravar]. */
    private class OperacaoRecusada(val motivo: MotivoRecusa) : Exception(motivo.name)

    private companion object {
        const val JA_REGISTRADA = -1L

        /** As composições ficam de fora porque só mudam junto com `revisao_conjunto`. */
        val TABELAS_DA_FOTO = arrayOf(
            "catalogo", "revisao_conjunto", "categoria", "cor", "peca", "figura", "copia", "correcao", "lote_avulso",
            "favorito",
        )
    }
}

private fun PreferenciaEntidade.paraPreferencias() =
    PreferenciasMontagem(modo, ordem, ocultarCadastrados, somenteFavoritos, somenteConferidas)

private fun PreferenciasMontagem.paraEntidade() =
    PreferenciaEntidade(modo, ordem, ocultarCadastrados, somenteFavoritos, somenteConferidas)
