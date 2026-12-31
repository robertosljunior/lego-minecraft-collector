package br.com.colecionador.montagens.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import br.com.colecionador.montagens.catalogo.raizDoProjeto
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/** Exemplo de docs/EXPERIENCIA.md com os inventários públicos. Só roda onde o pacote local foi gerado. */
class ReferenciaNaTelaTest : TesteDeTela() {
    @Test
    @Config(qualifiers = CELULAR)
    fun `cabana da bruxa no celular`() = percorrer("celular")

    @Test
    @Config(qualifiers = TABLET)
    fun `cabana da bruxa no tablet`() = percorrer("tablet")

    private fun percorrer(aparelho: String) {
        val arquivo = File(raizDoProjeto, "dados/catalogo-v1.json")
        assumeTrue("Gere dados/catalogo-v1.json com tools/catalogo.py para rodar este teste.", arquivo.exists())
        importarNaPessoal { arquivo.inputStream() }
        cadastrarNaPessoal("21137-1", "Caixa azul", protegida = true)
        cadastrarNaPessoal("21188-1", "Gaveta")
        cadastrarNaPessoal("21262-1", "Armário")
        abrir()
        esperar(hasSetTextAction()).performTextInput("cabana bruxa")
        tocar(hasText("A Cabana da Bruxa") and hasClickAction())
        esperarCobertura("159 de 495", "peças nas cores originais · 32,1%")
        tocar("Simular desmontagem")
        esperar(hasText("Faltam 138 peças a menos", substring = true))
        tocar(hasText("A Caverna da Montanha") and hasClickAction() and hasText("Faltam 138 peças a menos", substring = true))
        esperarCobertura("297 de 495", "peças nas cores originais · 60,0%")
        capturar("$aparelho-20-cabana")
        esperar("Ainda faltam 198 peças de 64 tipos e cores. Faltam também 2 minifiguras.")
        esperar("Aceitar outras cores permite aproveitar mais 141 peças. Ainda faltarão 57.")

        if (aparelho == "celular") tocar("Voltar")
        esperar(hasSetTextAction()).performTextReplacement("21113")
        tocar(hasText("21113-1", substring = true) and hasClickAction())
        tocar("Simular desmontagem")
        tocar(hasText("A Caverna da Montanha") and hasClickAction() and hasText("caixa azul", substring = true, ignoreCase = true))
        esperar(
            hasContentDescription(
                "Placa redonda 1 × 1, Dourado pérola, código 6141, cor 297. Precisamos de 8. Temos 4. Usadas 4. Faltam 4.",
            ),
        )
        capturar("$aparelho-21-peca")
        tocar(hasText("Onde procurar") and hasClickAction())
        esperar("Caixa azul · conjunto 21137-1")
        capturar("$aparelho-22-onde")
    }
}
