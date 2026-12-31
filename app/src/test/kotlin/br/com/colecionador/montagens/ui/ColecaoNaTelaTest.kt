package br.com.colecionador.montagens.ui

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import br.com.colecionador.core.Item
import br.com.colecionador.montagens.catalogo.assinado
import br.com.colecionador.montagens.catalogo.com
import br.com.colecionador.montagens.catalogo.comoFonte
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import br.com.colecionador.montagens.catalogo.pacoteVariado
import br.com.colecionador.montagens.dados.Escopo
import br.com.colecionador.montagens.dados.peca
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Cadastro, perdas, avulsas, compartilhamento e importação feitos pela tela, na coleção pessoal. */
@Config(qualifiers = CELULAR)
class ColecaoNaTelaTest : TesteDeTela() {
    @Test
    fun `cadastra duas copias uma unica vez mesmo com toque duplo`() {
        comExemplos()
        abrir()
        tocar("Adicionar conjunto")
        esperar(hasSetTextAction()).performTextInput("torre VIGIA")
        tocar("Torre de vigia")
        tocar("Aumentar quantidade")
        tocar("Estante")
        tocar("Protegida")
        esperar(hasContentDescription("Aumentar quantidade") and hasStateDescription("2"))
        esperar("2 cópias de Torre de vigia (DEMO-A)")
        esperar("Protegida · Estante · Estimativa")
        capturar("celular-09-cadastro")
        tocarDuasVezes("Salvar")
        esperar("2 cópias adicionadas")

        val copias = foto(Escopo.PESSOAL).copias
        assertEquals(listOf(1 to 2, 2 to 2), copias.map { it.numero to it.totalDoConjunto })
        assertTrue(copias.all { it.protegida && !it.conferida && it.localizacao == "Estante" })
        esperar("Há 2 cópias na estante, todas protegidas.")
        capturar("celular-10-protegidas")
        tocar("Simular desmontagem")
        esperar("Simulação: contando com 2 cópias protegidas. Nada foi alterado.")
        assertTrue(foto(Escopo.PESSOAL).copias.all { it.protegida })
    }

    @Test
    fun `o cadastro pela metade volta depois de recriar a tela`() {
        comExemplos()
        abrir()
        tocar("Adicionar conjunto")
        tocar("Ponte pequena")
        tocar("Aumentar quantidade")
        esperar(hasSetTextAction() and hasText("Nome da caixa ou do lugar")).performTextInput("Baú do quarto")
        girar(CELULAR_DEITADO)
        esperar("2 cópias de Ponte pequena (DEMO-B)")
        esperar("Disponível · Baú do quarto · Estimativa")
    }

    @Test
    fun `codigo inexistente oferece importar`() {
        comExemplos()
        abrir()
        tocar("Adicionar conjunto")
        esperar(hasSetTextAction()).performTextInput("99999")
        esperar("Este conjunto não está no catálogo importado")
        tocar("Importar catálogo")
        esperar("Escolher arquivo")
    }

    @Test
    fun `perda, reencontro e desfazer aparecem no saldo`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        val vermelho = peca("3001", 4)
        abrir()
        ir("Coleção")
        tocar("Torre de vigia")
        tocar("Registrar perda")
        esperar(hasSetTextAction()).performTextInput("vermelho")
        tocar("Bloco 2 × 4 · Vermelho")
        esperar(hasSetTextAction() and dialogo).performTextReplacement("9")
        esperar("Use de 1 a 3")
        esperar(hasSetTextAction() and dialogo).performTextReplacement("2")
        tocar(hasText("Registrar perda") and hasClickAction() and dialogo)
        esperar("2 peças e 1 minifigura")
        assertEquals(2L, perdidas(vermelho))
        capturar("celular-11-perda")

        tocar(hasContentDescription("Encontrei Bloco 2 × 4 · Vermelho"))
        tocar(hasText("Devolver à cópia") and dialogo)
        esperar("3 peças e 1 minifigura")
        assertEquals(1L, perdidas(vermelho))

        tocar(hasContentDescription("Desfazer: 1 encontrada, Bloco 2 × 4 · Vermelho"))
        esperar("2 peças e 1 minifigura")
        tocar(hasContentDescription("Desfazer: Perda de 2, Bloco 2 × 4 · Vermelho"))
        esperar("4 peças e 1 minifigura")
        assertEquals(0L, perdidas(vermelho))
    }

    private fun perdidas(item: Item) = foto(Escopo.PESSOAL).correcoes.filter { it.item == item }.sumOf { it.perda }

    @Test
    fun `desfazer a remocao continua ao alcance depois de girar e trocar de tela`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        abrir()
        ir("Coleção")
        tocar("Torre de vigia")
        tocar("Remover cópia")
        esperar("A coleção perde 4 peças e 1 minifigura, e o histórico de perdas desta cópia. O catálogo e as outras cópias não mudam.")
        tocar(hasText("Remover") and hasClickAction() and dialogo)
        esperar("Cópia removida")
        assertTrue(foto(Escopo.PESSOAL).colecaoVazia)
        girar(CELULAR_DEITADO)
        ir("Montar")
        tocar("Desfazer")
        esperar("Ponte pequena")
        assertEquals(1, foto(Escopo.PESSOAL).copias.size)
    }

    @Test
    fun `liberar uma copia protegida pede confirmacao`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Estante", protegida = true)
        abrir()
        ir("Coleção")
        tocar("Torre de vigia")
        tocar(hasText("Fica montada na estante", substring = true) and hasClickAction())
        esperar("Liberar esta cópia?")
        tocar(hasText("Cancelar") and dialogo)
        assertTrue(foto(Escopo.PESSOAL).copias.single().protegida)
        tocar(hasText("Fica montada na estante", substring = true) and hasClickAction())
        tocar(hasText("Liberar") and hasClickAction() and dialogo)
        esperar("As peças estão livres para outras montagens.")
        assertFalse(foto(Escopo.PESSOAL).copias.single().protegida)
    }

    /** U03 pela tela. O conteúdo do texto é conferido em TextoDeFaltasTest. */
    @Test
    fun `compartilhar mostra a previa antes de abrir outro aplicativo`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Quarto da Ana")
        abrir()
        tocar(hasText("Ponte pequena") and hasClickAction())
        tocar("Compartilhar faltas")
        val previa = esperar(hasText("Faltas para montar Ponte pequena (DEMO-B)", substring = true) and dialogo)
        val texto = previa.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }
        assertFalse(texto, "Ana" in texto)
        var enviado: Intent? = null
        cenario!!.onActivity { assertEquals(null, shadowOf(it).peekNextStartedActivity()) }
        tocar(hasText("Compartilhar") and hasClickAction() and dialogo)
        cenario!!.onActivity { enviado = shadowOf(it).nextStartedActivity }
        @Suppress("DEPRECATION")
        val interno = enviado!!.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, interno.action)
        assertEquals(texto, interno.getStringExtra(Intent.EXTRA_TEXT))
    }

    /** U04: sem informação, nada é anunciado como completo. */
    @Test
    fun `inventario vazio ou figuras desconhecidas nunca aparecem como completos`() {
        importarNaPessoal(pacoteVariado().comoFonte())
        cadastrarNaPessoal("T-2", "Caixa azul")
        abrir()
        esperar(hasText("O catálogo não informa as minifiguras destes conjuntos.", substring = true))
        esperar("Inventário indisponível")
        capturar("celular-12-sem-informacao")
        assertFalse(textosNaTela().joinToString(), textosNaTela().any { it.startsWith("Completo nas") })
        tocar(hasText("Sem figuras verificadas") and hasClickAction())
        esperar("Peças completas. Figuras não verificadas.")
        tocar("Voltar")
        tocar(hasText("Vazio") and hasClickAction())
        esperar("O catálogo não traz a lista de peças deste conjunto. Não dá para dizer se ele pode ser montado.")
        assertFalse(textosNaTela().any { '%' in it })
    }

    @Test
    fun `importacao mostra previa, recusa arquivo invalido e preserva a colecao`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        val antes = foto(Escopo.PESSOAL)
        abrir()
        ir("Coleção")
        tocar("Mais opções")
        tocar("Importar catálogo")
        capturar("celular-13-importar")
        escolherArquivo("{\"schemaVersion\": 1")
        esperar("O arquivo não foi importado")
        esperar("Nada foi alterado neste aparelho.")
        capturar("celular-14-recusa")
        assertEquals(antes.catalogo!!.catalogId, foto(Escopo.PESSOAL).catalogo!!.catalogId)

        val revisado = pacoteDeDemonstracao().com("sets/0/parts/2/quantity", 2).com("sets/0/totals/parts", 5).assinado()
        escolherArquivo(revisado.toString(), "Escolher outro arquivo")
        esperar("O que muda")
        esperar("Lista de peças revisada: DEMO-A")
        esperar("1 cópia continua com a lista de peças em que foi cadastrada.")
        assertEquals(antes.catalogo.catalogId, foto(Escopo.PESSOAL).catalogo!!.catalogId)
        tocar("Trocar catálogo")
        esperar("Catálogo pronto")
        assertEquals(antes.copias.map { it.id }, foto(Escopo.PESSOAL).copias.map { it.id })
        assertEquals(4L, foto(Escopo.PESSOAL).copias.single().conjunto.totalPecas)
        tocar("Voltar")
        ir("Coleção")
        tocar(hasText("Torre de vigia") and hasClickAction())
        esperar(hasText("Esta cópia usa a lista de peças de um catálogo anterior.", substring = true))
    }

    @Test
    fun `avulsa pode ser editada, removida e restaurada`() {
        comExemplos()
        abrir()
        ir("Peças")
        tocar("Cadastrar avulsa")
        tocar("Minifigura")
        tocar("Vigia")
        esperar(hasSetTextAction() and hasContentDescription("Quantidade")).performTextReplacement("3")
        tocar("Salvar")
        tocar(hasText("Vigia") and hasClickAction())
        tocar(hasContentDescription("Editar avulsa em Local não informado · avulsas"))
        esperar(hasSetTextAction() and hasContentDescription("Quantidade")).performTextReplacement("5")
        tocar("Gaveta")
        tocar("Salvar")
        esperar("5 em Gaveta · avulsas")
        capturar("celular-15-origens")
        tocar(hasContentDescription("Remover avulsa em Gaveta · avulsas"))
        tocar(hasText("Remover") and hasClickAction() and dialogo)
        esperar("Avulsa removida")
        assertTrue(foto(Escopo.PESSOAL).lotes.isEmpty())
        tocar("Desfazer")
        esperar("Vigia")
        assertEquals(5L, foto(Escopo.PESSOAL).lotes.single().quantidade)
    }
}
