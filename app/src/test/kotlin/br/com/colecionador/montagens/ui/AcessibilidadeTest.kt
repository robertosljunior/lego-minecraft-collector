package br.com.colecionador.montagens.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import br.com.colecionador.montagens.catalogo.comoFonte
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * U02 no que dá para conferir sem aparelho: letras a 200%, alvos de 48 dp, rótulos, tema escuro, giro e busca sem
 * acentos. A leitura em voz alta do TalkBack continua dependendo de um aparelho.
 */
class AcessibilidadeTest : TesteDeTela() {
    @Test
    @Config(qualifiers = CELULAR)
    fun `letra normal no celular`() = percorrer("normal")

    @Test
    @Config(qualifiers = CELULAR_ESCURO, fontScale = 2f)
    fun `letra dobrada em tema escuro`() = percorrer("dobrada")

    @Test
    @Config(qualifiers = JANELA_ESTREITA, fontScale = 2f)
    fun `letra dobrada em janela estreita`() = percorrer("estreita")

    @Test
    @Config(qualifiers = TABLET, fontScale = 2f)
    fun `letra dobrada no tablet`() = percorrer("tablet-dobrada")

    private fun conferir(nome: String, tela: String) {
        capturar("acessivel-$nome-$tela")
        conferirAcessibilidade("$nome/$tela")
    }

    private fun percorrer(nome: String) {
        importarNaPessoal(pacoteDeDemonstracao().comoFonte())
        cadastrarNaPessoal("DEMO-A", "Caixa azul", quantidade = 2, conferida = false)
        cadastrarNaPessoal("DEMO-B", "Estante", protegida = true)
        abrir()
        esperar("Torre de vigia")
        conferir(nome, "1-montar")
        tocar(hasText("Menos faltas") and hasClickAction())
        conferir(nome, "2-filtros")
        tocar(hasText("Ponte pequena") and hasClickAction())
        esperar("Compartilhar faltas")
        conferir(nome, "3-alvo")
        tocar("Simular desmontagem")
        esperar("Escolha as cópias protegidas que entrariam no estoque.")
        conferir(nome, "4-simulacao")
        tocar(hasText("Onde procurar") and hasClickAction())
        esperar(hasText("Caixa azul · conjunto DEMO-A, cópia 1"))
        conferir(nome, "5-onde")
        ir("Coleção")
        conferir(nome, "6-colecao")
        tocar(hasText("Torre de vigia") and hasClickAction())
        esperar("Registrar perda")
        conferir(nome, "7-ficha")
        tocar("Registrar perda")
        esperar("Escolha a peça ou figura que não está na caixa.")
        conferir(nome, "8-perda")
        ir("Peças")
        esperar("Vigia")
        conferir(nome, "9-pecas")
        tocar("Cadastrar avulsa")
        tocar("Placa 2 × 4")
        esperar("Qual cor?")
        conferir(nome, "10-cor")
        tocar("Preto")
        esperar("Quantas unidades?")
        conferir(nome, "11-avulsa")
    }

    @Test
    @Config(qualifiers = CELULAR)
    fun `girar preserva busca, selecao, modo e filtros`() {
        importarNaPessoal(pacoteDeDemonstracao().comoFonte())
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        abrir()
        esperar(hasSetTextAction()).performTextInput("PONTE")
        tocar(hasText("Aceitar outras cores") and hasClickAction())
        tocar(hasText("Ponte pequena") and hasClickAction())
        esperarCobertura("4 de 5", "peças aceitando outras cores")
        girar(CELULAR_DEITADO)
        esperarCobertura("4 de 5", "peças aceitando outras cores")
        esperar(hasSetTextAction() and hasText("PONTE"))
        capturar("celular-16-deitado")
        girar(CELULAR)
        esperarCobertura("4 de 5", "peças aceitando outras cores")
        tocar("Voltar")
        esperar(hasSetTextAction() and hasText("PONTE"))
    }
}
