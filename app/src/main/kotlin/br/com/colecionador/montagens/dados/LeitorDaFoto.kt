package br.com.colecionador.montagens.dados

import androidx.room.withTransaction
import br.com.colecionador.core.ChavePeca
import br.com.colecionador.core.Inventario
import br.com.colecionador.core.LinhaFigura
import br.com.colecionador.core.LinhaPeca
import br.com.colecionador.montagens.dados.banco.BancoColecao
import br.com.colecionador.montagens.dados.banco.CatalogoEntidade
import br.com.colecionador.montagens.dados.banco.CategoriaEntidade
import br.com.colecionador.montagens.dados.banco.ComposicaoFiguraEntidade
import br.com.colecionador.montagens.dados.banco.ComposicaoPecaEntidade
import br.com.colecionador.montagens.dados.banco.CopiaEntidade
import br.com.colecionador.montagens.dados.banco.CorEntidade
import br.com.colecionador.montagens.dados.banco.CorrecaoEntidade
import br.com.colecionador.montagens.dados.banco.FiguraEntidade
import br.com.colecionador.montagens.dados.banco.LoteEntidade
import br.com.colecionador.montagens.dados.banco.PecaEntidade
import br.com.colecionador.montagens.dados.banco.RevisaoEntidade

/** Monta a [FotoColecao] a partir de uma única transação, de modo que nenhuma gravação aparece pela metade. */
internal class LeitorDaFoto(private val banco: BancoColecao) {
    /** Conteúdo das revisões em uso. Uma revisão nunca muda, então só as novas precisam voltar ao banco. */
    @Volatile
    private var inventarios: Map<Long, Inventario> = emptyMap()

    suspend fun ler(): FotoColecao {
        val conhecidos = inventarios
        val linhas = banco.withTransaction { consultar(conhecidos.keys) }

        val emUso = linhas.montarInventarios(conhecidos)
        inventarios = emUso
        return linhas.montarFoto(emUso)
    }

    private suspend fun consultar(conhecidos: Set<Long>): Linhas {
        val catalogo = banco.catalogo()
        val colecao = banco.colecao()
        val revisoes = catalogo.revisoesEmUso()
        val lotesDeRevisoes = revisoes.map { it.id }.filterNot(conhecidos::contains).chunked(REVISOES_POR_CONSULTA)
        return Linhas(
            catalogo = catalogo.ativo(),
            revisoes = revisoes,
            pecasNovas = lotesDeRevisoes.flatMap { catalogo.pecasDiretas(it) },
            figurasNovas = lotesDeRevisoes.flatMap { catalogo.figurasDasRevisoes(it) },
            categorias = catalogo.categorias(),
            cores = catalogo.cores(),
            pecas = catalogo.pecas(),
            figuras = catalogo.figuras(),
            copias = colecao.copias(),
            correcoes = colecao.correcoes(),
            lotes = colecao.lotes(),
            favoritos = banco.escolhas().favoritos(),
        )
    }

    private class Linhas(
        val catalogo: CatalogoEntidade?,
        val revisoes: List<RevisaoEntidade>,
        val pecasNovas: List<ComposicaoPecaEntidade>,
        val figurasNovas: List<ComposicaoFiguraEntidade>,
        val categorias: List<CategoriaEntidade>,
        val cores: List<CorEntidade>,
        val pecas: List<PecaEntidade>,
        val figuras: List<FiguraEntidade>,
        val copias: List<CopiaEntidade>,
        val correcoes: List<CorrecaoEntidade>,
        val lotes: List<LoteEntidade>,
        val favoritos: List<String>,
    ) {
        fun montarInventarios(conhecidos: Map<Long, Inventario>): Map<Long, Inventario> {
            val pecasPorRevisao = pecasNovas.groupBy { it.revisaoId }
            val figurasPorRevisao = figurasNovas.groupBy { it.revisaoId }
            return revisoes.associate { revisao ->
                val inventario = conhecidos[revisao.id] ?: Inventario.de(
                    pecas = pecasPorRevisao[revisao.id].orEmpty()
                        .map { LinhaPeca(ChavePeca(it.partNum, it.corId), it.quantidade) },
                    figuras = figurasPorRevisao[revisao.id].orEmpty()
                        .map { LinhaFigura(it.figNum, it.quantidade) }
                        .takeIf { revisao.totalFiguras != null },
                )
                revisao.id to inventario
            }
        }

        fun montarFoto(inventarios: Map<Long, Inventario>): FotoColecao {
            val conjuntos = revisoes.associate { it.id to it.paraInfo() }
            return FotoColecao(
                catalogo = catalogo?.let { ativo ->
                    CatalogoAtivo(
                        catalogId = ativo.catalogId,
                        fonte = ativo.fonte,
                        dataDaFonte = ativo.dataDaFonte,
                        politica = ativo.politica,
                        importadoEm = ativo.importadoEm,
                        conjuntos = conjuntos.values.filter { it.noCatalogoAtivo },
                    )
                },
                dicionario = Dicionario(
                    categorias = categorias.map { it.paraInfo() }.associateBy { it.id },
                    cores = cores.map { it.paraInfo() }.associateBy { it.id },
                    pecas = pecas.map { it.paraInfo() }.associateBy { it.partNum },
                    figuras = figuras.map { it.paraInfo() }.associateBy { it.figNum },
                ),
                copias = numerarCopias(conjuntos),
                correcoes = descreverCorrecoes(),
                lotes = lotes.map { it.paraInfo() },
                favoritos = favoritos.toSet(),
                inventarios = inventarios,
            )
        }

        private fun numerarCopias(conjuntos: Map<Long, ConjuntoInfo>): List<CopiaInfo> = copias
            .groupBy { conjuntos.getValue(it.revisaoId).setNum }
            .toSortedMap().values
            .flatMap { doConjunto ->
                doConjunto.mapIndexed { i, copia ->
                    CopiaInfo(
                        id = copia.id,
                        conjunto = conjuntos.getValue(copia.revisaoId),
                        localizacao = copia.localizacao,
                        protegida = copia.protegida,
                        conferida = copia.conferida,
                        criadaEm = copia.criadaEm,
                        numero = i + 1,
                        totalDoConjunto = doConjunto.size,
                    )
                }
            }

        private fun descreverCorrecoes(): List<CorrecaoInfo> {
            val estornadas = correcoes.mapNotNullTo(HashSet()) { it.estornaId }
            return correcoes.map {
                CorrecaoInfo(
                    id = it.operacaoId,
                    copiaId = it.copiaId,
                    item = it.item.paraItem(),
                    perda = it.perda,
                    motivo = it.motivo,
                    sequencia = it.sequencia,
                    estornaId = it.estornaId,
                    estornada = it.operacaoId in estornadas,
                    criadaEm = it.criadaEm,
                )
            }
        }
    }

    private companion object {
        /** Mantém cada resposta em um bloco pequeno de memória e longe do limite de parâmetros do SQLite. */
        const val REVISOES_POR_CONSULTA = 100
    }
}

private fun CategoriaEntidade.paraInfo() = CategoriaInfo(id, Nome(nome, nomePt))

private fun CorEntidade.paraInfo() = CorInfo(id, Nome(nome, nomePt), rgb, transparente)

private fun PecaEntidade.paraInfo() = PecaInfo(partNum, Nome(nome, nomePt), categoriaId)

private fun FiguraEntidade.paraInfo() = FiguraInfo(figNum, Nome(nome, nomePt))

private fun RevisaoEntidade.paraInfo() = ConjuntoInfo(
    revisaoId = id,
    setNum = setNum,
    nome = Nome(nome, nomePt),
    ano = ano,
    totalDeclarado = totalDeclarado,
    inventarioVersao = inventarioVersao,
    totalPecas = totalPecas,
    totalSobressalentes = totalSobressalentes,
    totalFiguras = totalFiguras,
    noCatalogoAtivo = disponivel,
)

private fun LoteEntidade.paraInfo() = LoteInfo(
    id = id,
    item = item.paraItem(),
    quantidade = quantidade,
    localizacao = localizacao,
    conferido = conferido,
    nomeDoItem = nomeDoItem,
    nomeDaCor = nomeDaCor,
    criadoEm = criadoEm,
)
