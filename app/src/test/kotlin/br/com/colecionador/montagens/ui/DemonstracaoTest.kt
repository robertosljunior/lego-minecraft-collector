package br.com.colecionador.montagens.ui

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import br.com.colecionador.montagens.dados.Escopo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

private const val ORIGINAIS = "peças nas cores originais"
private const val OUTRAS = "peças aceitando outras cores"

/** U01: a tabela "Demonstração com duas caixas" de docs/TESTES.md, só com toques e sem rede. */
class DemonstracaoTest : TesteDeTela() {
    @Test
    @Config(qualifiers = CELULAR)
    fun `demonstracao completa no celular`() = percorrer("celular")

    @Test
    @Config(qualifiers = TABLET)
    fun `demonstracao completa no tablet`() = percorrer("tablet")

    private fun percorrer(aparelho: String) {
        abrir()
        esperar("O que vamos montar?")
        capturar("$aparelho-01-inicio")
        tocar("Experimentar com exemplos")
        esperar("Demonstração com dados fictícios")
        capturar("$aparelho-02-demonstracao")

        tocar("Adicionar a Torre de vigia")
        esperar("Faltam 2 peças")
        capturar("$aparelho-03-montar")
        abrirPonte()
        esperar("Aceitar outras cores permite aproveitar mais 1 peça. Ainda faltará 1.")
        capturar("$aparelho-04-ponte")
        conferirAlvo(exatas = "3 de 5", comOutras = "4 de 5", figuras = "1 de 2")

        ir("Peças")
        tocar("Cadastrar avulsa")
        tocar("Bloco 2 × 4")
        tocar("Azul")
        esperar("Quantas unidades?")
        capturar("$aparelho-05-avulsa")
        tocar("Salvar")
        esperar("Avulsa cadastrada")
        capturar("$aparelho-06-pecas")
        ir("Montar")
        conferirAlvo(exatas = "4 de 5", comOutras = "5 de 5", figuras = "1 de 2")

        ir("Coleção")
        tocar("Torre de vigia")
        tocar(isToggleable() and hasText("Protegida"))
        esperar("Fica montada na estante. As peças não entram nas comparações.")
        capturar("$aparelho-07-ficha")
        ir("Montar")
        conferirAlvo(exatas = "1 de 5", comOutras = "1 de 5", figuras = "0 de 2")

        tocar("Simular desmontagem")
        tocar(isToggleable() and hasText("Torre de vigia"))
        esperar("Com a simulação")
        capturar("$aparelho-08-simulacao")
        conferirAlvo(exatas = "4 de 5", comOutras = "5 de 5", figuras = "1 de 2")
        assertTrue("A simulação não pode mudar a coleção.", foto(Escopo.DEMONSTRACAO).copias.single().protegida)

        tocar("Encerrar simulação")
        conferirAlvo(exatas = "1 de 5", comOutras = "1 de 5", figuras = "0 de 2")

        reabrir()
        esperar("Demonstração com dados fictícios")
        abrirPonte()
        conferirAlvo(exatas = "1 de 5", comOutras = "1 de 5", figuras = "0 de 2")
        assertTrue("A demonstração não pode gravar na coleção pessoal.", foto(Escopo.PESSOAL).colecaoVazia)
    }

    /** Lê os dois modos e as figuras, e termina no modo original. */
    private fun conferirAlvo(exatas: String, comOutras: String, figuras: String) {
        esperarCobertura(exatas, ORIGINAIS)
        tocar(hasText("Aceitar outras cores") and hasClickAction())
        esperarCobertura(comOutras, OUTRAS)
        tocar(hasText("Cores originais") and hasClickAction())
        esperarCobertura(exatas, ORIGINAIS)
        tocar(hasText("Minifiguras") and hasClickAction())
        esperar("$figuras minifiguras")
        tocar(hasText("Peças") and hasClickAction() and naFicha)
    }

    private fun abrirPonte() = tocar(hasText("Ponte pequena") and hasClickAction())

    @Test
    @Config(qualifiers = CELULAR)
    fun `a colecao pessoal nao se mistura com a demonstracao`() {
        abrir()
        tocar("Experimentar com exemplos")
        tocar("Adicionar a Torre de vigia")
        esperar("Ponte pequena")
        tocar("Sair")
        esperar("Experimentar com exemplos")
        assertTrue(foto(Escopo.PESSOAL).colecaoVazia)
        assertEquals(1, foto(Escopo.DEMONSTRACAO).copias.size)

        tocar("Experimentar com exemplos")
        esperar("Ponte pequena")
        tocar("Reiniciar")
        esperar("Reiniciar a demonstração?")
        tocar(hasText("Reiniciar") and hasClickAction() and hasAnyAncestor(isDialog()))
        esperar("Adicionar a Torre de vigia")
        assertTrue(foto(Escopo.DEMONSTRACAO).colecaoVazia)
        assertFalse(foto(Escopo.DEMONSTRACAO).catalogo == null)
    }

    @Test
    @Config(qualifiers = CELULAR)
    fun `dois toques no atalho cadastram uma torre so`() {
        abrir()
        tocar("Experimentar com exemplos")
        tocarDuasVezes("Adicionar a Torre de vigia")
        esperar("Ponte pequena")
        assertEquals(1, foto(Escopo.DEMONSTRACAO).copias.size)
    }
}
