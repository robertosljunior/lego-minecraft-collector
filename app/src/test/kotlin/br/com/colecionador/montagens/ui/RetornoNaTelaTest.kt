package br.com.colecionador.montagens.ui

import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import br.com.colecionador.montagens.catalogo.pacoteDeDemonstracao
import br.com.colecionador.montagens.dados.AlteracaoDeCopia
import br.com.colecionador.montagens.dados.Escopo
import br.com.colecionador.montagens.dados.PreferenciasMontagem
import br.com.colecionador.montagens.dados.gravado
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** O que a pessoa deixou na tela continua lá depois de girar, voltar, trocar de destino ou encontrar uma falha. */
@Config(qualifiers = CELULAR)
class RetornoNaTelaTest : TesteDeTela() {
    private fun mudarCopia(alteracao: AlteracaoDeCopia) = runBlocking {
        val id = foto(Escopo.PESSOAL).copias.single().id
        gravado(repositorio(Escopo.PESSOAL).alterarCopia(novaOperacao(), id, alteracao))
    }

    private fun preferir(preferencias: PreferenciasMontagem) = runBlocking {
        repositorio(Escopo.PESSOAL).salvarPreferencias(preferencias)
    }

    /** Deitado, o celular passa a mostrar lista e ficha lado a lado. */
    @Test
    fun `girar mantem o texto digitado e a aba da ficha`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        abrir()
        ir("Coleção")
        tocar("Torre de vigia")
        esperar(hasSetTextAction() and hasText("Caixa azul")).performTextReplacement("Prateleira nova")
        girar(CELULAR_DEITADO)
        esperar(hasSetTextAction() and hasText("Prateleira nova"))
        tocar("Salvar local")
        esperar("Local atualizado")
        assertEquals("Prateleira nova", foto(Escopo.PESSOAL).copias.single().localizacao)

        ir("Montar")
        tocar("Ponte pequena")
        tocar(hasText("Minifiguras") and hasClickAction() and naFicha)
        girar(CELULAR)
        esperar(hasText("Minifiguras") and naFicha and isSelected())
    }

    @Test
    fun `girar mantem o dialogo de perda com a quantidade`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        abrir()
        ir("Coleção")
        tocar("Torre de vigia")
        tocar("Registrar perda")
        tocar("Bloco 2 × 4 · Vermelho")
        esperar(hasSetTextAction() and dialogo).performTextReplacement("2")
        girar(CELULAR_DEITADO)
        esperar(hasSetTextAction() and hasText("2") and dialogo)
        tocar(hasText("Registrar perda") and hasClickAction() and dialogo)
        esperar("2 peças e 1 minifigura")
        assertEquals(2L, foto(Escopo.PESSOAL).correcoes.single().perda)
    }

    @Test
    @Config(qualifiers = CELULAR_DEITADO)
    fun `lado a lado, outra copia abre no comeco da ficha`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        cadastrarNaPessoal("DEMO-B", "Estante")
        abrir()
        ir("Coleção")
        tocar("Torre de vigia")
        esperar("Remover cópia")
        tocar(hasText("Ponte pequena") and hasClickAction())
        tela.waitUntil(20_000) { existe(hasText("DEMO-B · Cópia única")) }
        tela.onNode(hasText("DEMO-B · Cópia única")).assertIsDisplayed()
    }

    @Test
    fun `dois toques em voltar fecham uma tela so`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        abrir()
        tocar("Adicionar conjunto")
        esperar("Exemplos: 21137, 21137-1 ou parte do nome.")
        tocarDuasVezes(hasContentDescription("Voltar"))
        esperar("O que vamos montar?")
    }

    @Test
    fun `importar a partir do cadastro volta para a mesma busca`() {
        abrir()
        tocar("Adicionar conjunto")
        tocar("Importar catálogo")
        escolherArquivo(pacoteDeDemonstracao().toString())
        esperar("Catálogo pronto")
        tocar(hasText("Adicionar conjunto") and hasClickAction())
        esperar(hasSetTextAction()).performTextInput("torre")
        tocar("Torre de vigia")
        tocar("Salvar")
        esperar("O que vamos montar?")
    }

    @Test
    fun `copia aberta pela comparacao continua aberta na colecao`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        cadastrarNaPessoal("DEMO-B", "Estante", protegida = true)
        abrir()
        ir("Coleção")
        tocar("Torre de vigia")
        esperar("DEMO-A · Cópia única")
        ir("Montar")
        tocar("Ponte pequena")
        tocar("Simular desmontagem")
        tocar(hasContentDescription("Abrir a ficha de Ponte pequena, Estante · conjunto DEMO-B"))
        esperar("DEMO-B · Cópia única")
        ir("Montar")
        ir("Coleção")
        esperar("DEMO-B · Cópia única")
    }

    @Test
    fun `cadastro aberto em uma peca volta para a peca`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        abrir()
        ir("Peças")
        tocar("Bloco 2 × 4 · Vermelho")
        tocar("Cadastrar avulsa")
        esperar("Quantas unidades?")
        tocar(hasContentDescription("Voltar"))
        esperar("Onde está")
    }

    /** M07 pela tela, com duas mudanças antes de qualquer cálculo terminar. */
    @Test
    fun `simulacoes alternadas mostram so a ultima e respeitam o filtro`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul", protegida = true)
        cadastrarNaPessoal("DEMO-B", "Estante", protegida = true, conferida = false)
        preferir(PreferenciasMontagem(somenteConferidas = true))
        val antes = foto(Escopo.PESSOAL).copias
        abrir()
        tocar("Simular desmontagem")
        tocar("Ponte pequena")
        esperarCobertura("3 de 5", "cores originais")
        esperar("As cópias não conferidas continuam fora por causa do filtro Só conferidas.")
        alternarAsDuas()
        esperarCobertura("0 de 5", "cores originais")
        alternarAsDuas()
        esperarCobertura("3 de 5", "cores originais")
        preferir(PreferenciasMontagem())
        esperarCobertura("5 de 5", "cores originais")
        tocar("Compartilhar faltas")
        esperar(hasText("Simulação: conta com conjuntos que continuam montados.", substring = true) and dialogo)
        assertEquals(antes, foto(Escopo.PESSOAL).copias)
    }

    private fun alternarAsDuas() {
        val toques = listOf("Torre de vigia", "Ponte pequena").map { nome ->
            esperar(isToggleable() and hasText(nome)).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        }
        tela.runOnUiThread { for (toque in toques) check(toque()) }
    }

    @Test
    fun `simulacao geral nao volta sozinha`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul", protegida = true)
        abrir()
        val recado = hasText("Simulação: contando com 1 cópia protegida. Nada foi alterado.")
        tocar("Simular desmontagem")
        esperar(recado)
        mudarCopia(AlteracaoDeCopia(protegida = false))
        esperarSumir(recado)
        mudarCopia(AlteracaoDeCopia(protegida = true))
        esperar("Há 1 cópia na estante, e ela está protegida.")
    }

    @Test
    fun `filtro que zera o estoque continua ao alcance`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul", protegida = true)
        cadastrarNaPessoal("DEMO-B", "Estante", conferida = false)
        preferir(PreferenciasMontagem(somenteConferidas = true))
        abrir()
        esperar("Nenhuma peça livre com este filtro")
        tocar("Limpar filtros")
        esperar("Torre de vigia")
        assertFalse(runBlocking { repositorio(Escopo.PESSOAL).preferencias.first() }.somenteConferidas)
    }

    @Test
    fun `limpar filtros preserva a busca`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        preferir(PreferenciasMontagem(somenteFavoritos = true))
        abrir()
        esperar(hasSetTextAction()).performTextInput("ponte")
        tocar("Limpar filtros")
        esperar(hasText("Ponte pequena") and hasClickAction())
        esperar(hasSetTextAction() and hasText("ponte")).performTextReplacement("nada disso")
        tocar(hasText("Limpar busca") and hasClickAction())
        esperar(hasText("Torre de vigia") and hasClickAction())
    }

    @Test
    fun `peca usada em outra cor e explicada na linha`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        abrir()
        tocar("Ponte pequena")
        tocar("Aceitar outras cores")
        esperar(hasContentDescription("Temos 0. Usadas 1. Faltam 1. 1 unidade usada é de outra cor.", substring = true))
        capturar("celular-23-outra-cor")
    }

    @Test
    fun `banco que nao abre e explicado e pode ser tentado de novo`() {
        comExemplos()
        cadastrarNaPessoal("DEMO-A", "Caixa azul")
        aplicativo.encerrar()
        val versao = trocarVersaoDoBanco(99)
        abrir()
        esperar("Não foi possível abrir a coleção")
        capturar("celular-24-sem-leitura")
        tocar("Tentar de novo")
        esperar("Não foi possível abrir a coleção")
        trocarVersaoDoBanco(versao)
        tocar("Tentar de novo")
        esperar("O que vamos montar?")
        ir("Coleção")
        esperar("Torre de vigia")
    }

    private fun trocarVersaoDoBanco(nova: Int): Int {
        val caminho = aplicativo.getDatabasePath("pessoal.db").path
        return SQLiteDatabase.openDatabase(caminho, null, SQLiteDatabase.OPEN_READWRITE).use { banco ->
            banco.version.also { banco.version = nova }
        }
    }

    @Test
    fun `sem aplicativo de arquivos a tela avisa`() {
        shadowOf(aplicativo).checkActivities(true)
        abrir()
        tocar("Importar catálogo")
        tocar("Escolher arquivo")
        esperar("Nenhum aplicativo de arquivos disponível neste aparelho.")
    }
}
