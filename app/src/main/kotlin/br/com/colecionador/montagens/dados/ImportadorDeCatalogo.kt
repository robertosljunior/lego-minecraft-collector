package br.com.colecionador.montagens.dados

import br.com.colecionador.montagens.catalogo.ConjuntoDoPacote
import br.com.colecionador.montagens.catalogo.PacoteDeCatalogo
import br.com.colecionador.montagens.catalogo.calcularConteudoHash
import br.com.colecionador.montagens.dados.banco.BancoColecao
import br.com.colecionador.montagens.dados.banco.CatalogoEntidade
import br.com.colecionador.montagens.dados.banco.CategoriaEntidade
import br.com.colecionador.montagens.dados.banco.ComposicaoFiguraEntidade
import br.com.colecionador.montagens.dados.banco.ComposicaoPecaEntidade
import br.com.colecionador.montagens.dados.banco.CorEntidade
import br.com.colecionador.montagens.dados.banco.FiguraEntidade
import br.com.colecionador.montagens.dados.banco.PecaEntidade
import br.com.colecionador.montagens.dados.banco.RevisaoEntidade
import br.com.colecionador.montagens.dados.banco.emTransacao
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/** Partes da gravação de um catálogo, na ordem. [CONJUNTO] se repete a cada conjunto. */
internal enum class EtapaDaImportacao { NOMES, CONJUNTO, ATIVACAO, LIMPEZA }

/**
 * Troca o catálogo ativo. Tudo acontece em uma transação: parar em qualquer ponto, por erro ou cancelamento, mantém
 * o catálogo e a coleção como estavam.
 *
 * @param aoConcluirEtapa chamado dentro da transação. Existe para que os testes a interrompam no meio.
 */
internal class ImportadorDeCatalogo(
    private val banco: BancoColecao,
    private val relogio: () -> Long,
    private val aoConcluirEtapa: suspend (EtapaDaImportacao) -> Unit,
) {
    private val catalogo = banco.catalogo()
    private val colecao = banco.colecao()

    suspend fun prever(pacote: PacoteDeCatalogo): PreviaDeImportacao {
        val noPacote = pacote.conjuntos.associate { it.setNum to it.calcularConteudoHash() }
        return banco.emTransacao {
            val ativo = catalogo.ativo()
            val revisoes = catalogo.identidades()
            val noCatalogo = revisoes.filter { it.disponivel }.associate { it.setNum to it.conteudoHash }
            val porId = revisoes.associateBy { it.id }
            PreviaDeImportacao(
                jaEstaAtivo = ativo?.catalogId == pacote.catalogId,
                substituiCatalogo = ativo != null && ativo.catalogId != pacote.catalogId,
                totalDeConjuntos = noPacote.size,
                novos = (noPacote.keys - noCatalogo.keys).sorted(),
                revisados = noPacote.keys.filter { it in noCatalogo && noCatalogo[it] != noPacote[it] }.sorted(),
                ausentes = (noCatalogo.keys - noPacote.keys).sorted(),
                copiasEmRevisaoAnterior = colecao.copias().count { copia ->
                    val revisao = porId.getValue(copia.revisaoId)
                    revisao.setNum in noPacote && noPacote[revisao.setNum] != revisao.conteudoHash
                },
            )
        }
    }

    suspend fun importar(pacote: PacoteDeCatalogo): ResultadoImportacao = banco.emTransacao {
        if (catalogo.ativo()?.catalogId == pacote.catalogId) ResultadoImportacao.SemAlteracao else ativar(pacote)
    }

    suspend fun importarSeVazio(pacote: PacoteDeCatalogo): ResultadoImportacao = banco.emTransacao {
        if (catalogo.ativo() != null) ResultadoImportacao.SemAlteracao else ativar(pacote)
    }

    /** Descarta tudo o que há no banco, inclusive cópias, lotes e escolhas, e começa de novo com o pacote. */
    suspend fun recomecar(pacote: PacoteDeCatalogo): ResultadoImportacao = banco.emTransacao {
        banco.limpeza().apagarTudo()
        ativar(pacote)
    }

    private suspend fun ativar(pacote: PacoteDeCatalogo): ResultadoImportacao {
        gravarNomes(pacote)
        aoConcluirEtapa(EtapaDaImportacao.NOMES)

        val revisoes = catalogo.identidades().associate { it.conteudoHash to it.id }
        catalogo.retirarTodasDoCatalogo()
        for (conjunto in pacote.conjuntos) {
            val conteudoHash = conjunto.calcularConteudoHash()
            catalogo.publicar(revisoes[conteudoHash] ?: inserirRevisao(conjunto, conteudoHash))
            with(conjunto) { catalogo.atualizarDescricao(setNum, nome, nomePt, ano, temaId, totalDeclarado) }
            aoConcluirEtapa(EtapaDaImportacao.CONJUNTO)
        }

        catalogo.desativar()
        catalogo.gravar(
            CatalogoEntidade(
                catalogId = pacote.catalogId,
                versaoDoEsquema = pacote.versaoDoEsquema,
                fonte = pacote.fonte,
                dataDaFonte = pacote.dataDaFonte,
                politica = pacote.politica,
                hashesDaFonte = Json.encodeToString(pacote.hashesDaFonte),
                importadoEm = relogio(),
                ativo = true,
            ),
        )
        aoConcluirEtapa(EtapaDaImportacao.ATIVACAO)

        descartarSobras()
        aoConcluirEtapa(EtapaDaImportacao.LIMPEZA)
        return ResultadoImportacao.Importado(pacote.conjuntos.size)
    }

    /** Nomes que saíram do catálogo continuam gravados, porque cópias e lotes antigos ainda podem citá-los. */
    private suspend fun gravarNomes(pacote: PacoteDeCatalogo) {
        catalogo.gravarCategorias(pacote.categorias.map { CategoriaEntidade(it.id, it.nome, it.nomePt) })
        catalogo.gravarCores(pacote.cores.map { CorEntidade(it.id, it.nome, it.nomePt, it.rgb, it.transparente) })
        catalogo.gravarPecas(pacote.pecas.map { PecaEntidade(it.partNum, it.nome, it.nomePt, it.categoriaId) })
        catalogo.gravarFiguras(pacote.figuras.map { FiguraEntidade(it.figNum, it.nome, it.nomePt) })
    }

    private suspend fun inserirRevisao(conjunto: ConjuntoDoPacote, conteudoHash: String): Long {
        val (sobressalentes, diretas) = conjunto.itens.partition { it.sobressalente }
        val revisaoId = catalogo.inserirRevisao(
            RevisaoEntidade(
                conteudoHash = conteudoHash,
                setNum = conjunto.setNum,
                nome = conjunto.nome,
                nomePt = conjunto.nomePt,
                ano = conjunto.ano,
                temaId = conjunto.temaId,
                totalDeclarado = conjunto.totalDeclarado,
                inventarioId = conjunto.inventarioId,
                inventarioVersao = conjunto.inventarioVersao,
                totalPecas = diretas.sumOf { it.quantidade.toLong() },
                totalSobressalentes = sobressalentes.sumOf { it.quantidade.toLong() },
                totalFiguras = conjunto.figuras?.sumOf { it.quantidade.toLong() },
                disponivel = true,
            ),
        )
        catalogo.inserirPecas(
            conjunto.itens.map {
                ComposicaoPecaEntidade(revisaoId, it.partNum, it.corId, it.sobressalente, it.quantidade.toLong())
            },
        )
        catalogo.inserirFiguras(
            conjunto.figuras.orEmpty().map { ComposicaoFiguraEntidade(revisaoId, it.figNum, it.quantidade.toLong()) },
        )
        return revisaoId
    }

    /**
     * Cópias e lotes removidos há mais de [DIAS_PARA_RESTAURAR] dias são descartados de vez. Só depois disso saem as
     * revisões fora do catálogo que nenhuma cópia cita, nem mesmo uma removida.
     */
    private suspend fun descartarSobras() {
        val limite = relogio() - TimeUnit.DAYS.toMillis(DIAS_PARA_RESTAURAR)
        colecao.descartarCopiasRemovidasAntesDe(limite)
        colecao.descartarLotesRemovidosAntesDe(limite)
        catalogo.apagarRevisoesSemUso()
    }

    companion object {
        const val DIAS_PARA_RESTAURAR = 30L
    }
}
