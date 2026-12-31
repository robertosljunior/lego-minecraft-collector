package br.com.colecionador.montagens

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fumaça em um aparelho de verdade: entra na demonstração, reinicia os exemplos, compara a ponte e recria a tela. Só
 * mexe na demonstração e termina na coleção pessoal, que não é alterada.
 */
@RunWith(AndroidJUnit4::class)
class DemonstracaoNoAparelhoTest {
    @get:Rule
    val tela = createAndroidComposeRule<MainActivity>()

    @Test
    fun compararAPonteERecriarATela() {
        tela.waitUntil(20_000) { existe("O que vamos montar?") || existe("Demonstração com dados fictícios") }
        if (!existe("Demonstração com dados fictícios")) {
            if (!existe("Experimentar com exemplos")) {
                tocar("Coleção")
                tela.onNode(hasContentDescription("Mais opções")).performClick()
                tocar("Abrir demonstração")
            } else {
                tocar("Experimentar com exemplos")
            }
        }
        tocar("Reiniciar")
        esperar("Reiniciar a demonstração?")
        tela.onAllNodes(hasText("Reiniciar") and hasClickAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performClick()
        tocar("Adicionar a Torre de vigia")
        tocar("Ponte pequena")
        esperar("3 de 5")
        tela.activityRule.scenario.recreate()
        esperar("3 de 5")
        tocar("Sair")
        esperar("O que vamos montar?")
    }

    private fun existe(texto: String) = tela.onAllNodes(hasText(texto)).fetchSemanticsNodes().isNotEmpty()

    private fun esperar(texto: String) = tela.waitUntil(20_000) { existe(texto) || rolarAte(texto) }

    private fun rolarAte(texto: String): Boolean = try {
        tela.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText(texto))
        true
    } catch (_: AssertionError) {
        false
    }

    private fun tocar(texto: String) {
        esperar(texto)
        tela.onAllNodes(hasText(texto) and hasClickAction())[0].performClick()
    }
}
