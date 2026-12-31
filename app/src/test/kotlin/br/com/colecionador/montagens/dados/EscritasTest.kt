package br.com.colecionador.montagens.dados

import androidx.room.withTransaction
import br.com.colecionador.core.AlteracoesTemporarias
import br.com.colecionador.core.FiltroEstoque
import br.com.colecionador.core.Item
import br.com.colecionador.core.ModoCor
import br.com.colecionador.core.MotivoRetencao
import br.com.colecionador.core.OrdemRanking
import br.com.colecionador.core.comparar
import br.com.colecionador.core.simular
import br.com.colecionador.montagens.catalogo.assinado
import br.com.colecionador.montagens.catalogo.com
import br.com.colecionador.montagens.catalogo.comoFonte
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import br.com.colecionador.montagens.catalogo.pacoteVariado
import br.com.colecionador.montagens.dados.MotivoRecusa.DEVOLUCAO_MAIOR_QUE_PERDA
import br.com.colecionador.montagens.dados.MotivoRecusa.FALHA_DE_GRAVACAO
import br.com.colecionador.montagens.dados.MotivoRecusa.JA_ESTORNADA
import br.com.colecionador.montagens.dados.MotivoRecusa.NAO_ENCONTRADO
import br.com.colecionador.montagens.dados.MotivoRecusa.QUANTIDADE_INVALIDA
import br.com.colecionador.montagens.dados.MotivoRecusa.SALDO_INSUFICIENTE
import br.com.colecionador.montagens.dados.MotivoRecusa.SEM_ESPACO
import br.com.colecionador.montagens.dados.banco.BancoColecao
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
class EscritasTest {
    @get:Rule
    internal val colecao = ColecaoDeTeste()

    private val repositorio get() = colecao.repositorio
    private val vermelha = peca("3001", 4)
    private val azul = peca("3001", 1)
    private val placa = peca("3020", 0)
    private val vigia = figura("DEMO-F")

    private fun comDemonstracao(bloco: suspend () -> Unit) = teste {
        colecao.importar(pacoteDeDemonstracao())
        bloco()
    }

    // D05

    @Test
    fun `D05 repetir qualquer operacao em sequencia nao tem efeito`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A", quantidade = 2)
        val lote = novaOperacao()
        val perda = novaOperacao()
        val pedido = PedidoDeCopias(colecao.revisaoDe("DEMO-B"), 2, "Estante", protegida = true, conferida = false)
        val operacoes: List<Pair<String, suspend (String) -> ResultadoEscrita>> = listOf(
            novaOperacao() to { repositorio.adicionarCopias(it, pedido) },
            novaOperacao() to { repositorio.alterarCopia(it, torre, AlteracaoDeCopia(localizacao = "Mesa")) },
            perda to { repositorio.registrarPerda(it, torre, vermelha, 2, "sumiu") },
            novaOperacao() to { repositorio.registrarReencontro(it, torre, vermelha, 1) },
            novaOperacao() to { repositorio.registrarReencontro(it, torre, vermelha, 1) },
            novaOperacao() to { repositorio.registrarPerda(it, torre, vermelha, 1, "sumiu de novo") },
            lote to { repositorio.adicionarLote(it, PedidoDeLote(azul, 5, "Pote", conferido = true)) },
            novaOperacao() to { repositorio.alterarLote(it, lote, AlteracaoDeLote(quantidade = 6)) },
            novaOperacao() to { repositorio.removerLote(it, lote) },
            novaOperacao() to { repositorio.restaurarLote(it, lote) },
            novaOperacao() to { repositorio.removerCopia(it, torre) },
            novaOperacao() to { repositorio.restaurarCopia(it, torre) },
        )
        for ((i, operacao) in operacoes.withIndex()) {
            val (id, escrever) = operacao
            gravado(escrever(id))
            val conteudo = colecao.conteudo()
            jaGravado(escrever(id))
            if (i % 4 == 0) colecao.reabrir()
            jaGravado(escrever(id))
            assertEquals("Operação $i", conteudo, colecao.conteudo())
        }
        assertEquals(4, colecao.foto().copias.size)
        assertEquals(2, colecao.foto().saldo(torre, vermelha))
    }

    @Test
    fun `D05 toque duplo em paralelo grava uma vez`() = comDemonstracao {
        val pedido = PedidoDeCopias(colecao.revisaoDe("DEMO-A"), 3, "Caixa", protegida = false, conferida = true)
        repeat(5) { rodada ->
            val operacao = novaOperacao()
            val resultados = coroutineScope {
                List(8) { async(Dispatchers.Default) { repositorio.adicionarCopias(operacao, pedido) } }.awaitAll()
            }
            assertEquals(1, resultados.count { it == ResultadoEscrita.Gravado })
            assertEquals(7, resultados.count { it == ResultadoEscrita.JaGravado })
            assertEquals(3 * (rodada + 1), colecao.foto().copias.size)
        }
    }

    @Test
    fun `D05 perdas disputadas em paralelo nunca passam do saldo`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val resultados = coroutineScope {
            List(8) {
                async(Dispatchers.Default) { repositorio.registrarPerda(novaOperacao(), torre, vermelha, 1, "") }
            }.awaitAll()
        }
        assertEquals(3, resultados.count { it == ResultadoEscrita.Gravado })
        assertEquals(5, resultados.count { it == ResultadoEscrita.Recusado(SALDO_INSUFICIENTE) })
        assertEquals(0, colecao.foto().saldo(torre, vermelha))
    }

    @Test
    fun `D05 colecao sobrevive ao reinicio do processo`() = comDemonstracao {
        val (torre, segunda) = colecao.cadastrar("DEMO-A", quantidade = 2)
        val alteracao = AlteracaoDeCopia(protegida = true, conferida = false)
        gravado(repositorio.alterarCopia(novaOperacao(), segunda, alteracao))
        gravado(repositorio.registrarPerda(novaOperacao(), torre, vermelha, 1, "caiu"))
        gravado(repositorio.adicionarLote(novaOperacao(), PedidoDeLote(azul, 1, "Pote", conferido = true)))
        repositorio.definirFavorito("DEMO-B", true)
        val antes = colecao.foto()

        colecao.reabrir()

        val depois = colecao.foto()
        assertEquals(antes.copias, depois.copias)
        assertEquals(antes.correcoes, depois.correcoes)
        assertEquals(antes.lotes, depois.lotes)
        assertEquals(antes.favoritos, depois.favoritos)
        assertEquals(antes.inventarios, depois.inventarios)
        assertEquals(antes.catalogo, depois.catalogo)
        assertEquals(antes.dicionario, depois.dicionario)
    }

    @Test
    fun `operacao recusada nao deixa rastro e pode ser tentada de novo`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val primeira = novaOperacao()
        gravado(repositorio.registrarPerda(primeira, torre, vermelha, 3, ""))
        val conteudo = colecao.conteudo()
        val operacao = novaOperacao()

        repeat(2) { recusado(SALDO_INSUFICIENTE, repositorio.registrarPerda(operacao, torre, vermelha, 1, "")) }
        assertEquals(conteudo, colecao.conteudo())

        gravado(repositorio.estornarCorrecao(novaOperacao(), primeira))
        gravado(repositorio.registrarPerda(operacao, torre, vermelha, 1, ""))
        jaGravado(repositorio.registrarPerda(operacao, torre, vermelha, 1, ""))
    }

    @Test
    fun `operacao sem identificador e defeito de quem chamou`() {
        assertThrows(IllegalArgumentException::class.java) { teste { repositorio.removerCopia(" ", "x") } }
    }

    // Cópias

    @Test
    fun `copias sao numeradas por conjunto na ordem de cadastro`() = comDemonstracao {
        val pontes = colecao.cadastrar("DEMO-B")
        val torres = colecao.cadastrar("DEMO-A", quantidade = 3)
        colecao.agora -= 5_000
        val maisPontes = colecao.cadastrar("DEMO-B")

        val copias = colecao.foto().copias
        assertEquals(torres + pontes + maisPontes, copias.map { it.id })
        assertEquals(listOf(1, 2, 3, 1, 2), copias.map { it.numero })
        assertEquals(listOf(3, 3, 3, 2, 2), copias.map { it.totalDoConjunto })
        assertEquals(5, copias.map { it.id }.toSet().size)

        gravado(repositorio.removerCopia(novaOperacao(), torres[0]))
        assertEquals(listOf(1, 2, 1, 2), colecao.foto().copias.map { it.numero })
        assertEquals(2, colecao.foto().candidatos().first { it.setNum == "DEMO-A" }.copiasCadastradas)
    }

    @Test
    fun `pedido de copias invalido`() = comDemonstracao {
        val revisao = colecao.revisaoDe("DEMO-A")
        val conteudo = colecao.conteudo()
        for (quantidade in listOf(0, -1, PedidoDeCopias.QUANTIDADE_MAXIMA + 1, Int.MAX_VALUE)) {
            val pedido = PedidoDeCopias(revisao, quantidade, "", protegida = false, conferida = false)
            recusado(QUANTIDADE_INVALIDA, repositorio.adicionarCopias(novaOperacao(), pedido))
        }
        val semRevisao = PedidoDeCopias(revisao + 1_000, 1, "", protegida = false, conferida = false)
        recusado(NAO_ENCONTRADO, repositorio.adicionarCopias(novaOperacao(), semRevisao))
        assertEquals(conteudo, colecao.conteudo())

        val maximo = PedidoDeCopias(revisao, PedidoDeCopias.QUANTIDADE_MAXIMA, "", protegida = false, conferida = false)
        gravado(repositorio.adicionarCopias(novaOperacao(), maximo))
        assertEquals(PedidoDeCopias.QUANTIDADE_MAXIMA, colecao.foto().copias.size)
    }

    @Test
    fun `alteracao muda so os campos informados`() = comDemonstracao {
        val (torre, outra) = colecao.cadastrar("DEMO-A", quantidade = 2)
        val original = colecao.foto().copias.first()

        gravado(repositorio.alterarCopia(novaOperacao(), torre, AlteracaoDeCopia(localizacao = "  Estante 2 ")))
        assertEquals(original.copy(localizacao = "Estante 2"), colecao.foto().copias.first())
        gravado(repositorio.alterarCopia(novaOperacao(), torre, AlteracaoDeCopia(protegida = true, conferida = false)))
        assertEquals(
            original.copy(localizacao = "Estante 2", protegida = true, conferida = false),
            colecao.foto().copias.first(),
        )
        gravado(repositorio.alterarCopia(novaOperacao(), torre, AlteracaoDeCopia(localizacao = "")))
        assertEquals("", colecao.foto().copias.first().localizacao)
        assertEquals("Caixa azul", colecao.foto().copias.single { it.id == outra }.localizacao)
    }

    @Test
    fun `remover e restaurar copia preserva as correcoes`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val perda = novaOperacao()
        gravado(repositorio.registrarPerda(perda, torre, vermelha, 1, "caiu"))
        val antes = colecao.foto()

        gravado(repositorio.removerCopia(novaOperacao(), torre))
        val sem = colecao.foto()
        assertTrue(sem.colecaoVazia)
        assertEquals(emptyList<CorrecaoInfo>(), sem.correcoes)
        assertEquals(0L, sem.estoque(FiltroEstoque()).totalPecas)
        for (escrever in escritasNaCopia(torre, perda)) recusado(NAO_ENCONTRADO, escrever())

        colecao.reabrir()
        gravado(repositorio.restaurarCopia(novaOperacao(), torre))
        assertEquals(antes.copias, colecao.foto().copias)
        assertEquals(antes.correcoes, colecao.foto().correcoes)
        recusado(NAO_ENCONTRADO, repositorio.restaurarCopia(novaOperacao(), "não existe"))
    }

    private fun escritasNaCopia(copia: String, correcao: String): List<suspend () -> ResultadoEscrita> = listOf(
        { repositorio.alterarCopia(novaOperacao(), copia, AlteracaoDeCopia(protegida = true)) },
        { repositorio.removerCopia(novaOperacao(), copia) },
        { repositorio.registrarPerda(novaOperacao(), copia, vermelha, 1, "") },
        { repositorio.registrarReencontro(novaOperacao(), copia, vermelha, 1) },
        { repositorio.estornarCorrecao(novaOperacao(), correcao) },
    )

    // Livro de correções

    @Test
    fun `perda, reencontro e estorno formam um livro em sequencia`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val (perda, volta, estorno) = List(3) { novaOperacao() }

        gravado(repositorio.registrarPerda(perda, torre, vermelha, 3, "  caiu no ralo "))
        assertEquals(0, colecao.foto().saldo(torre, vermelha))
        gravado(repositorio.registrarReencontro(volta, torre, vermelha, 2))
        assertEquals(2, colecao.foto().saldo(torre, vermelha))
        gravado(repositorio.estornarCorrecao(estorno, volta))
        assertEquals(0, colecao.foto().saldo(torre, vermelha))

        val livro = colecao.foto().correcoes
        assertEquals(listOf(perda, volta, estorno), livro.map { it.id })
        assertEquals(listOf(3L, -2L, 2L), livro.map { it.perda })
        assertEquals(listOf("caiu no ralo", "Reencontro", "Estorno"), livro.map { it.motivo })
        assertEquals(listOf(null, null, volta), livro.map { it.estornaId })
        assertEquals(listOf(false, true, false), livro.map { it.estornada })
        assertEquals(livro.map { it.sequencia }.sorted().distinct(), livro.map { it.sequencia })
        assertTrue(livro.all { it.copiaId == torre && it.item == vermelha })
    }

    @Test
    fun `cada correcao tem um estorno e um estorno nao pode ser desfeito`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val (perda, estorno) = List(2) { novaOperacao() }
        gravado(repositorio.registrarPerda(perda, torre, vermelha, 2, ""))
        gravado(repositorio.estornarCorrecao(estorno, perda))

        recusado(JA_ESTORNADA, repositorio.estornarCorrecao(novaOperacao(), perda))
        recusado(JA_ESTORNADA, repositorio.estornarCorrecao(novaOperacao(), estorno))
        recusado(NAO_ENCONTRADO, repositorio.estornarCorrecao(novaOperacao(), "não existe"))
        assertEquals(3, colecao.foto().saldo(torre, vermelha))
    }

    @Test
    fun `estorno que tiraria o saldo do intervalo e recusado`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val (perda, volta) = List(2) { novaOperacao() }
        gravado(repositorio.registrarPerda(perda, torre, vermelha, 3, ""))
        gravado(repositorio.registrarReencontro(volta, torre, vermelha, 3))
        recusado(DEVOLUCAO_MAIOR_QUE_PERDA, repositorio.estornarCorrecao(novaOperacao(), perda))

        gravado(repositorio.registrarPerda(novaOperacao(), torre, vermelha, 1, ""))
        recusado(SALDO_INSUFICIENTE, repositorio.estornarCorrecao(novaOperacao(), volta))
        assertEquals(2, colecao.foto().saldo(torre, vermelha))
    }

    @Test
    fun `correcao respeita limites e itens da revisao`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val conteudo = colecao.conteudo()

        for (quantidade in listOf(0, -1, 1_000_001, Int.MIN_VALUE, Int.MAX_VALUE)) {
            recusado(QUANTIDADE_INVALIDA, repositorio.registrarPerda(novaOperacao(), torre, vermelha, quantidade, ""))
            recusado(QUANTIDADE_INVALIDA, repositorio.registrarReencontro(novaOperacao(), torre, vermelha, quantidade))
        }
        recusado(SALDO_INSUFICIENTE, repositorio.registrarPerda(novaOperacao(), torre, vermelha, 4, ""))
        recusado(DEVOLUCAO_MAIOR_QUE_PERDA, repositorio.registrarReencontro(novaOperacao(), torre, vermelha, 1))
        // O bloco azul só existe na torre como sobressalente, que fica fora da base da cópia.
        for (item in listOf(azul, peca("3001", 0), peca("9999", 4), figura("DEMO-G"), figura("3001"))) {
            recusado(NAO_ENCONTRADO, repositorio.registrarPerda(novaOperacao(), torre, item, 1, ""))
            recusado(NAO_ENCONTRADO, repositorio.registrarReencontro(novaOperacao(), torre, item, 1))
        }
        recusado(NAO_ENCONTRADO, repositorio.registrarPerda(novaOperacao(), "não existe", vermelha, 1, ""))
        assertEquals(conteudo, colecao.conteudo())
    }

    @Test
    fun `figura perdida e reencontrada nao mexe nas pecas`() = comDemonstracao {
        val (ponte) = colecao.cadastrar("DEMO-B")
        gravado(repositorio.registrarPerda(novaOperacao(), ponte, vigia, 2, ""))
        assertEquals(0, colecao.foto().saldo(ponte, vigia))
        assertEquals(5L, colecao.foto().estoque(FiltroEstoque()).totalPecas)
        recusado(SALDO_INSUFICIENTE, repositorio.registrarPerda(novaOperacao(), ponte, vigia, 1, ""))
        gravado(repositorio.registrarReencontro(novaOperacao(), ponte, vigia, 1))
        assertEquals(1, colecao.foto().saldo(ponte, vigia))
    }

    @Test
    fun `copia com figuras desconhecidas aceita corrigir so as pecas`() = teste {
        colecao.importar(pacoteVariado())
        val (copia) = colecao.cadastrar("T-2")
        recusado(NAO_ENCONTRADO, repositorio.registrarPerda(novaOperacao(), copia, figura("fig-t1"), 1, ""))
        gravado(repositorio.registrarPerda(novaOperacao(), copia, peca("009001", -1), 1, ""))
        assertEquals(0L, colecao.foto().estoque(FiltroEstoque()).totalPecas)
    }

    // Lotes avulsos

    @Test
    fun `lote guarda os nomes do cadastro e recebe o identificador da operacao`() = comDemonstracao {
        val (lotePeca, loteFigura) = List(2) { novaOperacao() }
        gravado(repositorio.adicionarLote(lotePeca, PedidoDeLote(azul, 7, " Pote ", conferido = false)))
        gravado(repositorio.adicionarLote(loteFigura, PedidoDeLote(vigia, 1, "", conferido = true)))
        val renomeado = pacoteDeDemonstracao().com("parts/0/namePt", "Bloco grande").com("colors/1/namePt", "Anil")
        colecao.importar(renomeado.assinado())

        assertEquals(
            listOf(
                LoteInfo(lotePeca, azul, 7, "Pote", false, "Bloco 2 × 4", "Azul", colecao.agora),
                LoteInfo(loteFigura, vigia, 1, "", true, "Vigia", null, colecao.agora),
            ),
            colecao.foto().lotes,
        )
        val novo = novaOperacao()
        gravado(repositorio.adicionarLote(novo, PedidoDeLote(azul, 1, "", conferido = true)))
        val info = colecao.foto().lotes.single { it.id == novo }
        assertEquals("Bloco grande" to "Anil", info.nomeDoItem to info.nomeDaCor)
    }

    @Test
    fun `alterar, remover e restaurar lote`() = comDemonstracao {
        val lote = novaOperacao()
        gravado(repositorio.adicionarLote(lote, PedidoDeLote(azul, 7, "Pote", conferido = false)))
        val original = colecao.foto().lotes.single()

        gravado(repositorio.alterarLote(novaOperacao(), lote, AlteracaoDeLote(quantidade = 9)))
        assertEquals(original.copy(quantidade = 9), colecao.foto().lotes.single())
        val mudanca = AlteracaoDeLote(localizacao = "Gaveta", conferido = true)
        gravado(repositorio.alterarLote(novaOperacao(), lote, mudanca))
        val alterado = original.copy(quantidade = 9, localizacao = "Gaveta", conferido = true)
        assertEquals(alterado, colecao.foto().lotes.single())

        gravado(repositorio.removerLote(novaOperacao(), lote))
        assertTrue(colecao.foto().colecaoVazia)
        recusado(NAO_ENCONTRADO, repositorio.removerLote(novaOperacao(), lote))
        recusado(NAO_ENCONTRADO, repositorio.alterarLote(novaOperacao(), lote, AlteracaoDeLote(quantidade = 1)))

        gravado(repositorio.restaurarLote(novaOperacao(), lote))
        assertEquals(alterado, colecao.foto().lotes.single())
        recusado(NAO_ENCONTRADO, repositorio.restaurarLote(novaOperacao(), "não existe"))
    }

    @Test
    fun `lote invalido`() = comDemonstracao {
        val lote = novaOperacao()
        gravado(repositorio.adicionarLote(lote, PedidoDeLote(azul, 1_000_000, "", conferido = true)))
        val conteudo = colecao.conteudo()
        for (quantidade in listOf(0, -1, 1_000_001)) {
            val pedido = PedidoDeLote(azul, quantidade, "", conferido = true)
            recusado(QUANTIDADE_INVALIDA, repositorio.adicionarLote(novaOperacao(), pedido))
            recusado(QUANTIDADE_INVALIDA, repositorio.alterarLote(novaOperacao(), lote, AlteracaoDeLote(quantidade)))
        }
        for (item in listOf<Item>(peca("9999", 1), peca("3001", 99), figura("DEMO-G"))) {
            recusado(NAO_ENCONTRADO, repositorio.adicionarLote(novaOperacao(), PedidoDeLote(item, 1, "", true)))
        }
        assertEquals(conteudo, colecao.conteudo())
    }

    // M05 e M07

    @Test
    fun `M05 duas copias, uma protegida e outra com perda`() = comDemonstracao {
        val (protegida, livre) = colecao.cadastrar("DEMO-A", quantidade = 2)
        gravado(repositorio.alterarCopia(novaOperacao(), protegida, AlteracaoDeCopia(protegida = true)))
        gravado(repositorio.registrarPerda(novaOperacao(), livre, vermelha, 1, ""))

        val estoque = colecao.foto().estoque(FiltroEstoque())
        assertEquals(listOf(livre), estoque.liberadas.map { it.origem.id })
        assertEquals(3L, estoque.totalPecas)
        assertEquals(mapOf(chave(vermelha) to 2L, chave(placa) to 1L), estoque.liberadas.single().pecas)
        val retida = estoque.retidas.single()
        assertEquals(protegida to setOf(MotivoRetencao.PROTEGIDA), retida.origem.id to retida.motivos)
        assertEquals(3L, retida.saldo.pecas[chave(vermelha)])

        recusado(SALDO_INSUFICIENTE, repositorio.registrarPerda(novaOperacao(), livre, vermelha, 3, ""))
        gravado(repositorio.registrarPerda(novaOperacao(), livre, vermelha, 2, ""))
        assertNull(colecao.foto().estoque(FiltroEstoque()).liberadas.single().pecas[chave(vermelha)])
    }

    @Test
    fun `M07 filtro e simulacoes seguidas nao tocam no banco`() = comDemonstracao {
        val (presumida) = colecao.cadastrar("DEMO-A", conferida = false)
        val (protegida) = colecao.cadastrar("DEMO-A", protegida = true)
        repositorio.salvarPreferencias(PreferenciasMontagem(somenteConferidas = true))
        val conteudo = colecao.conteudo()
        val foto = colecao.foto()
        val ponte = foto.inventarioDe(foto.catalogo!!.conjuntos.last())

        val soConferidas = foto.estoque(FiltroEstoque(somenteConferidas = true))
        assertEquals(0L, comparar(soConferidas, ponte, ModoCor.EXATA).exatas)
        val primeira = simular(soConferidas, AlteracoesTemporarias(liberar = setOf(protegida)), ponte, ModoCor.EXATA)
        val segunda = simular(soConferidas, AlteracoesTemporarias(liberar = setOf(presumida)), ponte, ModoCor.EXATA)

        assertEquals(3L to false, primeira.depois.exatas to primeira.depois.estimativa)
        assertEquals("Liberar não vale como conferir.", 0L, segunda.depois.exatas)
        assertTrue(comparar(foto.estoque(FiltroEstoque()), ponte, ModoCor.EXATA).estimativa)
        assertEquals(conteudo, colecao.conteudo())
        assertEquals(foto.copias, colecao.foto().copias)
    }

    // Escolhas

    @Test
    fun `favoritos e preferencias ficam gravados`() = comDemonstracao {
        assertEquals(PreferenciasMontagem(), repositorio.preferencias.first())
        val escolhidas = PreferenciasMontagem(
            modo = ModoCor.QUALQUER_COR,
            ordem = OrdemRanking.MAIOR_COBERTURA,
            ocultarCadastrados = true,
            somenteFavoritos = true,
            somenteConferidas = true,
        )
        repositorio.salvarPreferencias(PreferenciasMontagem(somenteFavoritos = true))
        repositorio.salvarPreferencias(escolhidas)
        repeat(2) { repositorio.definirFavorito("DEMO-A", true) }
        repositorio.definirFavorito("DEMO-B", true)
        repositorio.definirFavorito("DEMO-B", false)

        colecao.reabrir()

        assertEquals(escolhidas, repositorio.preferencias.first())
        assertEquals(setOf("DEMO-A"), colecao.foto().favoritos)
        assertEquals(listOf(true, false), colecao.foto().candidatos().map { it.favorito })
    }

    // Falhas

    @Test
    fun `disco cheio vira resultado e preserva tudo`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val conteudo = colecao.conteudo()
        val operacao = novaOperacao()
        val grande = "x".repeat(200_000)
        limitarPaginas(true)

        recusado(SEM_ESPACO, repositorio.alterarCopia(operacao, torre, AlteracaoDeCopia(localizacao = grande)))
        assertEquals(ResultadoImportacao.Falhou(SEM_ESPACO), colecao.importar(pacoteGrande()))
        repositorio.definirFavorito(grande, true)
        assertEquals(conteudo, colecao.conteudo())
        assertEquals(emptySet<String>(), colecao.foto().favoritos)

        limitarPaginas(false)
        gravado(repositorio.alterarCopia(operacao, torre, AlteracaoDeCopia(localizacao = grande)))
        assertEquals(ResultadoImportacao.Importado(2), colecao.importar(pacoteGrande()))
    }

    /**
     * O próprio SQLite passa a recusar crescimento, com o mesmo erro de um disco sem espaço. O limite vale por
     * conexão: a transação garante que seja a de escrita.
     */
    private suspend fun limitarPaginas(limitar: Boolean) = colecao.banco.withTransaction {
        val banco = colecao.banco.openHelper.writableDatabase
        fun pragma(comando: String) = banco.query("PRAGMA $comando").use { it.moveToFirst(); it.getLong(0) }
        val paginas = if (limitar) pragma("page_count") else 1_000_000_000L
        assertEquals(paginas, pragma("max_page_count = $paginas"))
    }

    private fun pacoteGrande(): JsonObject {
        val demonstracao = pacoteDeDemonstracao()
        val pecas = List(400) { indice ->
            buildJsonObject {
                put("partNum", JsonPrimitive("GRANDE-$indice"))
                put("name", JsonPrimitive("n".repeat(300)))
                put("categoryId", JsonPrimitive(11))
            }
        }
        return demonstracao.com("parts", JsonArray(demonstracao.getValue("parts").jsonArray + pecas)).assinado()
    }

    @Test
    fun `banco que nao abre vira resultado em vez de excecao`() = teste {
        assertTrue(contexto.getDatabasePath("pasta.db").mkdirs())
        val banco = BancoColecao.abrir(contexto, "pasta.db")
        val repositorio = RepositorioRoom(Escopo.PESSOAL, banco)
        val pacote = pacoteDeDemonstracao()

        recusado(FALHA_DE_GRAVACAO, repositorio.removerCopia(novaOperacao(), "qualquer"))
        assertEquals(ResultadoImportacao.Falhou(FALHA_DE_GRAVACAO), repositorio.importarPacote(lerPacote(pacote)))
        assertTrue(repositorio.analisarPacote(pacote.comoFonte()) is AnaliseDePacote.FalhaDeLeitura)
        repositorio.definirFavorito("DEMO-A", true)
        banco.close()
    }

    @Test
    fun `cancelamento e propagado e nao grava`() = comDemonstracao {
        val (torre) = colecao.cadastrar("DEMO-A")
        val conteudo = colecao.conteudo()
        val ocupado = CompletableDeferred<Unit>()
        val liberar = CompletableDeferred<Unit>()
        coroutineScope {
            val outra = launch(Dispatchers.Default) {
                colecao.banco.withTransaction {
                    ocupado.complete(Unit)
                    liberar.await()
                }
            }
            ocupado.await()
            var resultado: ResultadoEscrita? = null
            val escrita = launch(Dispatchers.Default) {
                resultado = repositorio.registrarPerda(novaOperacao(), torre, vermelha, 1, "")
            }
            // O prazo evita um impasse se a escrita só puder terminar depois da outra transação.
            val parou = withTimeoutOrNull(10.seconds) { escrita.cancelAndJoin() }
            liberar.complete(Unit)
            outra.join()
            assertNotNull("O cancelamento esperou a outra transação.", parou)
            assertNull(resultado)
        }
        assertEquals(conteudo, colecao.conteudo())
        assertFalse(colecao.foto().correcoes.isNotEmpty())
    }

    private fun chave(item: Item) = (item as Item.Peca).chave
}
