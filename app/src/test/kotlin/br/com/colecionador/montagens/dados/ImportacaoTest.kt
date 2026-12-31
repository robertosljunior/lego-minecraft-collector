package br.com.colecionador.montagens.dados

import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.comparar
import br.com.colecionador.montagens.catalogo.CodigoDeErro
import br.com.colecionador.montagens.catalogo.LeitorDePacote
import br.com.colecionador.montagens.catalogo.assinado
import br.com.colecionador.montagens.catalogo.com
import br.com.colecionador.montagens.catalogo.comoFonte
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import br.com.colecionador.montagens.catalogo.pacoteVariado
import br.com.colecionador.montagens.catalogo.repetindo
import br.com.colecionador.montagens.catalogo.sem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class ImportacaoTest {
    @get:Rule
    internal val colecao = ColecaoDeTeste()

    private val demo = pacoteDeDemonstracao()

    /** A torre ganha um bloco vermelho. A ponte não muda. */
    private val torreRevisada = demo.com("sets/0/parts/1/quantity", 4)
        .com("sets/0/totals/parts", 5)
        .com("sourceDate", "2026-12-31")
        .assinado()

    private val soPonte = demo.sem("sets/0").com("sourceDate", "2027-01-01").assinado()

    // D01

    @Test
    fun `D01 importar duas vezes nao muda nada na segunda`() = teste {
        assertNull(colecao.foto().catalogo)

        assertEquals(ResultadoImportacao.Importado(2), colecao.importar(demo))
        val conteudo = colecao.conteudo()
        colecao.agora += 1_000

        assertEquals(ResultadoImportacao.SemAlteracao, colecao.importar(demo))
        assertEquals(conteudo, colecao.conteudo())
        assertTrue(colecao.foto().colecaoVazia)
    }

    @Test
    fun `D01 terceira importacao interrompida por erro`() = teste {
        colecao.importar(demo)
        colecao.importar(demo)
        val (torre) = colecao.cadastrar("DEMO-A", quantidade = 2)
        gravado(colecao.repositorio.registrarPerda(novaOperacao(), torre, peca("3001", 4), 1, "caiu"))
        val conteudo = colecao.conteudo()

        for (etapa in EtapaDaImportacao.entries) {
            colecao.aoConcluirEtapa = { if (it == etapa) throw IOException("interrompida") }
            try {
                colecao.importar(pacoteVariado())
                fail("A importação deveria ter parado em $etapa.")
            } catch (_: IOException) {
                assertEquals("$etapa", conteudo, colecao.conteudo())
            }
            colecao.reabrir()
            assertEquals("$etapa, reaberto", conteudo, colecao.conteudo())
            assertEquals(listOf("DEMO-A", "DEMO-B"), colecao.foto().catalogo!!.conjuntos.map { it.setNum })
            assertEquals(2, colecao.foto().saldo(torre, peca("3001", 4)))
        }

        colecao.aoConcluirEtapa = {}
        assertEquals(ResultadoImportacao.Importado(3), colecao.importar(pacoteVariado()))
        assertEquals(2, colecao.foto().copias.size)
    }

    @Test
    fun `D01 terceira importacao cancelada`() = teste {
        colecao.importar(demo)
        colecao.cadastrar("DEMO-A")
        val conteudo = colecao.conteudo()
        val pacote = lerPacote(pacoteVariado())

        for (etapa in EtapaDaImportacao.entries) {
            val parou = CompletableDeferred<Unit>()
            colecao.aoConcluirEtapa = {
                if (it == etapa) {
                    parou.complete(Unit)
                    awaitCancellation()
                }
            }
            val importacao = launch(Dispatchers.Default) { colecao.repositorio.importarPacote(pacote) }
            parou.await()
            importacao.cancelAndJoin()

            assertTrue(importacao.isCancelled)
            assertEquals("$etapa", conteudo, colecao.conteudo())
        }
        colecao.reabrir()
        assertEquals(conteudo, colecao.conteudo())
    }

    @Test
    fun `cancelar durante a gravacao para na etapa seguinte`() = teste {
        val etapas = ArrayList<EtapaDaImportacao>()
        lateinit var importacao: Job
        colecao.aoConcluirEtapa = {
            etapas += it
            importacao.cancel()
        }
        val pacote = lerPacote(demo)
        importacao = launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
            colecao.repositorio.importarPacote(pacote)
        }
        importacao.join()

        assertEquals(listOf(EtapaDaImportacao.NOMES), etapas)
        assertNull(colecao.foto().catalogo)
    }

    // D03

    @Test
    fun `D03 pacote ruim preserva o catalogo anterior`() = teste {
        colecao.importar(demo)
        colecao.cadastrar("DEMO-A")
        val conteudo = colecao.conteudo()
        val texto = pacoteVariado().toString()
        val ruins = mapOf(
            texto.dropLast(200) to CodigoDeErro.ARQUIVO_ILEGIVEL,
            pacoteVariado().com("schemaVersion", 2).toString() to CodigoDeErro.VERSAO_DESCONHECIDA,
            pacoteVariado().com("policy", "OUTRA").toString() to CodigoDeErro.POLITICA_DESCONHECIDA,
            pacoteVariado().com("sets/2/parts/0/quantity", 0).toString() to CodigoDeErro.QUANTIDADE_INVALIDA,
            pacoteVariado().repetindo("sets").toString() to CodigoDeErro.DUPLICADO,
            pacoteVariado().sem("colors/1").toString() to CodigoDeErro.REFERENCIA_QUEBRADA,
            pacoteVariado().com("sets/2/totals/parts", 1).toString() to CodigoDeErro.TOTAL_DIVERGENTE,
            pacoteVariado().com("sets/2/name", " ").toString() to CodigoDeErro.CAMPO_INVALIDO,
            pacoteVariado().com("sets/2/name", "Trocado").toString() to CodigoDeErro.IDENTIFICADOR_DIVERGENTE,
            pacoteVariado().sem("sets/0").sem("sets/0").sem("sets/0").toString() to CodigoDeErro.SEM_CONJUNTOS,
            texto + " ".repeat(LeitorDePacote.LIMITE_EM_BYTES) to CodigoDeErro.ARQUIVO_GRANDE,
        )
        assertEquals(CodigoDeErro.entries.toSet(), ruins.values.toSet())

        for ((ruim, codigo) in ruins) {
            val analise = colecao.repositorio.analisarPacote(ruim.comoFonte())
            assertEquals(codigo, (analise as AnaliseDePacote.Recusado).erro.codigo)
            assertEquals("$codigo", conteudo, colecao.conteudo())
        }
        val semAcesso = colecao.repositorio.analisarPacote { throw SecurityException("Permission Denial") }
        assertTrue(semAcesso is AnaliseDePacote.FalhaDeLeitura)
        assertEquals(conteudo, colecao.conteudo())
    }

    // D04 e revisões

    @Test
    fun `D04 copia com perdas fica na revisao original`() = teste {
        colecao.importar(demo)
        val (torre) = colecao.cadastrar("DEMO-A")
        val original = colecao.revisaoDe("DEMO-A")
        gravado(colecao.repositorio.registrarPerda(novaOperacao(), torre, peca("3001", 4), 2, "perdidas"))
        gravado(colecao.repositorio.registrarPerda(novaOperacao(), torre, figura("DEMO-F"), 1, "perdida"))
        val correcoes = colecao.foto().correcoes

        assertEquals(ResultadoImportacao.Importado(2), colecao.importar(torreRevisada))
        colecao.reabrir()

        val foto = colecao.foto()
        val copia = foto.copias.single()
        val nova = foto.catalogo!!.conjuntos.first()
        assertEquals(original, copia.conjunto.revisaoId)
        assertFalse(copia.conjunto.noCatalogoAtivo)
        assertTrue(nova.noCatalogoAtivo)
        assertTrue(nova.revisaoId != original)
        assertEquals(4L to 5L, copia.conjunto.totalPecas to nova.totalPecas)
        assertEquals(correcoes, foto.correcoes)
        assertEquals(1, foto.saldo(torre, peca("3001", 4)))
        assertEquals(1, foto.saldo(torre, peca("3020", 0)))
        assertEquals(0, foto.saldo(torre, figura("DEMO-F")))

        val contraNova = comparar(foto.estoque(FiltroEstoque()), foto.inventarioDe(nova), ModoCor.EXATA)
        assertEquals(5L to 2L, contraNova.necessarias to contraNova.exatas)

        gravado(colecao.repositorio.registrarReencontro(novaOperacao(), torre, peca("3001", 4), 2))
        recusado(
            MotivoRecusa.DEVOLUCAO_MAIOR_QUE_PERDA,
            colecao.repositorio.registrarReencontro(novaOperacao(), torre, peca("3001", 4), 1),
        )
        val (outra) = colecao.cadastrar("DEMO-A")
        assertEquals(listOf(torre to 1, outra to 2), colecao.foto().copias.map { it.id to it.numero })
        assertEquals(listOf(2, 2), colecao.foto().copias.map { it.totalDoConjunto })
        assertEquals(4, colecao.foto().saldo(outra, peca("3001", 4)))
    }

    @Test
    fun `mesmo conteudo reaproveita a revisao e atualiza os nomes`() = teste {
        colecao.importar(demo)
        val (torre) = colecao.cadastrar("DEMO-A")
        colecao.importar(torreRevisada)
        val revisoes = colecao.foto().catalogo!!.conjuntos.map { it.revisaoId }

        val renomeado = torreRevisada
            .com("sets/0/name", "Watchtower").com("sets/0/namePt", "Torre alta").com("sets/0/declaredParts", 7)
            .com("parts/0/namePt", "Bloco grande").com("colors/2/rgb", "FF0000").com("figures/0/name", "Watcher")
            .com("categories/0/name", "Bricks")
            .assinado()
        assertEquals(ResultadoImportacao.Importado(2), colecao.importar(renomeado))

        val foto = colecao.foto()
        assertEquals(revisoes, foto.catalogo!!.conjuntos.map { it.revisaoId })
        assertEquals(Nome("Watchtower", "Torre alta"), foto.catalogo.conjuntos.first().nome)
        assertEquals(7, foto.catalogo.conjuntos.first().totalDeclarado)
        assertEquals("Torre alta", foto.copias.single { it.id == torre }.conjunto.nome.exibido)
        assertEquals("Bloco grande", foto.dicionario.pecas.getValue("3001").nome.exibido)
        assertEquals("FF0000", foto.dicionario.cores.getValue(4).rgb)
        assertEquals("Watcher", foto.dicionario.figuras.getValue("DEMO-F").nome.exibido)
        assertEquals("Bricks", foto.dicionario.categorias.getValue(11).nome.exibido)
    }

    @Test
    fun `voltar ao catalogo anterior reencontra a revisao da copia`() = teste {
        colecao.importar(demo)
        val (torre) = colecao.cadastrar("DEMO-A")
        val original = colecao.revisaoDe("DEMO-A")
        colecao.importar(torreRevisada)
        colecao.importar(demo)

        val foto = colecao.foto()
        assertEquals(original, foto.catalogo!!.conjuntos.first().revisaoId)
        assertTrue(foto.copias.single { it.id == torre }.conjunto.noCatalogoAtivo)
        assertEquals("Só um catálogo ativo", 1, colecao.conteudo().getValue("catalogo").count { it.endsWith("|1") })
    }

    @Test
    fun `conjunto ausente sai do catalogo sem afetar a copia nem o favorito`() = teste {
        colecao.importar(demo)
        val (torre) = colecao.cadastrar("DEMO-A")
        colecao.repositorio.definirFavorito("DEMO-A", true)

        colecao.importar(soPonte)

        val foto = colecao.foto()
        assertEquals(listOf("DEMO-B"), foto.catalogo!!.conjuntos.map { it.setNum })
        assertEquals(listOf("DEMO-B"), foto.candidatos().map { it.setNum })
        assertEquals(setOf("DEMO-A"), foto.favoritos)
        assertEquals(3, foto.saldo(torre, peca("3001", 4)))
        assertEquals("Torre de vigia", foto.copias.single().conjunto.nome.exibido)

        val mais = PedidoDeCopias(foto.copias.single().conjunto.revisaoId, 1, "", protegida = false, conferida = false)
        gravado(colecao.repositorio.adicionarCopias(novaOperacao(), mais))
    }

    @Test
    fun `importacao apaga so revisoes fora do catalogo e sem uso`() = teste {
        colecao.importar(demo)
        val original = colecao.revisaoDe("DEMO-A")
        colecao.importar(torreRevisada)
        assertFalse("Sem cópias, a revisão antiga sai.", colecao.banco.catalogo().existeRevisao(original))

        val (torre) = colecao.cadastrar("DEMO-A")
        val revisada = colecao.revisaoDe("DEMO-A")
        gravado(colecao.repositorio.registrarPerda(novaOperacao(), torre, peca("3001", 4), 1, ""))
        gravado(colecao.repositorio.removerCopia(novaOperacao(), torre))
        colecao.importar(soPonte)
        assertTrue("Uma cópia removida ainda pode voltar.", colecao.banco.catalogo().existeRevisao(revisada))
        assertFalse(revisada in colecao.foto().inventarios)

        gravado(colecao.repositorio.restaurarCopia(novaOperacao(), torre))
        assertEquals(3, colecao.foto().saldo(torre, peca("3001", 4)))
    }

    @Test
    fun `removidos ha mais de trinta dias sao descartados na importacao`() = teste {
        colecao.importar(demo)
        val (antiga, recente) = colecao.cadastrar("DEMO-A", quantidade = 2)
        val lote = novaOperacao()
        gravado(colecao.repositorio.adicionarLote(lote, PedidoDeLote(peca("3001", 1), 1, "", conferido = true)))
        val perda = novaOperacao()
        gravado(colecao.repositorio.registrarPerda(perda, antiga, peca("3001", 4), 1, ""))
        gravado(colecao.repositorio.estornarCorrecao(novaOperacao(), perda))
        gravado(colecao.repositorio.removerCopia(novaOperacao(), antiga))
        gravado(colecao.repositorio.removerLote(novaOperacao(), lote))
        colecao.agora += TimeUnit.DAYS.toMillis(1)
        gravado(colecao.repositorio.removerCopia(novaOperacao(), recente))
        val revisao = colecao.foto().catalogo!!.conjuntos.first().revisaoId

        colecao.agora += TimeUnit.DAYS.toMillis(30)
        colecao.importar(soPonte)

        assertNull(colecao.banco.colecao().copia(antiga))
        assertNull(colecao.banco.colecao().correcao(perda))
        assertNull(colecao.banco.colecao().lote(lote))
        assertTrue(colecao.banco.catalogo().existeRevisao(revisao))
        recusado(MotivoRecusa.NAO_ENCONTRADO, colecao.repositorio.restaurarCopia(novaOperacao(), antiga))
        recusado(MotivoRecusa.NAO_ENCONTRADO, colecao.repositorio.restaurarLote(novaOperacao(), lote))

        colecao.agora += TimeUnit.DAYS.toMillis(1)
        colecao.importar(soPonte.com("sourceDate", "2027-02-01").assinado())
        assertNull(colecao.banco.colecao().copia(recente))
        assertFalse(colecao.banco.catalogo().existeRevisao(revisao))
    }

    // Prévia

    @Test
    fun `previa descreve a troca sem gravar nada`() = teste {
        suspend fun prever(pacote: JsonObject) =
            (colecao.repositorio.analisarPacote(pacote.comoFonte()) as AnaliseDePacote.Valido).previa

        assertEquals(
            PreviaDeImportacao(false, false, 2, listOf("DEMO-A", "DEMO-B"), emptyList(), emptyList(), 0),
            prever(demo),
        )
        colecao.importar(demo)
        colecao.cadastrar("DEMO-A", quantidade = 2)
        colecao.cadastrar("DEMO-B")
        val conteudo = colecao.conteudo()

        assertEquals(PreviaDeImportacao(true, false, 2, emptyList(), emptyList(), emptyList(), 0), prever(demo))
        assertEquals(
            PreviaDeImportacao(false, true, 2, emptyList(), listOf("DEMO-A"), emptyList(), 2),
            prever(torreRevisada),
        )
        assertEquals(
            PreviaDeImportacao(false, true, 1, emptyList(), emptyList(), listOf("DEMO-A"), 0),
            prever(soPonte),
        )
        assertEquals(
            PreviaDeImportacao(
                false, true, 3, listOf("T-1", "T-10", "T-2"), emptyList(), listOf("DEMO-A", "DEMO-B"), 0,
            ),
            prever(pacoteVariado()),
        )
        assertEquals(conteudo, colecao.conteudo())
    }

    @Test
    fun `estados de inventario chegam ao motor como vieram`() = teste {
        colecao.importar(pacoteVariado())

        val foto = colecao.foto()
        val (completo, vazio, semFiguras) = foto.catalogo!!.conjuntos
        assertEquals(1_000_011L, completo.totalPecas)
        assertEquals(3L, completo.totalSobressalentes)
        assertEquals(3L, completo.totalFiguras)
        assertEquals(1_000_011L, foto.inventarioDe(completo).totalPecas)
        assertEquals(0L, vazio.totalFiguras)
        assertEquals(emptyMap<String, Long>(), foto.inventarioDe(vazio).figuras)
        assertNull(semFiguras.totalFiguras)
        assertNull(foto.inventarioDe(semFiguras).figuras)
    }
}
