package br.com.colecionador.montagens

import android.content.Context
import androidx.core.content.edit
import br.com.colecionador.montagens.catalogo.LeitorDePacote
import br.com.colecionador.montagens.catalogo.LeituraDePacote
import br.com.colecionador.montagens.catalogo.PacoteDeCatalogo
import br.com.colecionador.montagens.dados.Escopo
import br.com.colecionador.montagens.dados.RepositorioColecao
import br.com.colecionador.montagens.dados.RepositorioRoom
import br.com.colecionador.montagens.dados.ResultadoImportacao
import br.com.colecionador.montagens.dados.banco.BancoColecao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable

/** Onde roda o que não pode ocupar a thread principal. */
class Despachantes(
    /** Arquivos e bancos. */
    val io: CoroutineDispatcher = Dispatchers.IO,
    /** Comparações e ranking. */
    val calculo: CoroutineDispatcher = Dispatchers.Default,
)

/** Nomes dos arquivos locais. Cada escopo tem o próprio banco, então nenhuma consulta cruza os dois. */
data class ArquivosLocais(
    val bancoPessoal: String = "pessoal.db",
    val bancoDaDemonstracao: String = "demonstracao.db",
    val preferencias: String = "montagens",
)

/**
 * Tudo o que as telas recebem prontas. O aplicativo cria uma instância em [MontagensApp]; um teste cria a sua com
 * outros despachantes ou arquivos e chama [close] no fim.
 */
class Dependencias(
    contexto: Context,
    val despachantes: Despachantes = Despachantes(),
    private val arquivos: ArquivosLocais = ArquivosLocais(),
) : Closeable {
    private val contexto = contexto.applicationContext
    private val preferencias = this.contexto.getSharedPreferences(arquivos.preferencias, Context.MODE_PRIVATE)
    private val pessoal = lazy { Colecao(Escopo.PESSOAL, arquivos.bancoPessoal) }
    private val demonstracao = lazy { Colecao(Escopo.DEMONSTRACAO, arquivos.bancoDaDemonstracao) }
    private val usoDaDemonstracao = Mutex()
    private val escopo = MutableStateFlow(lerEscopo())

    /** Coleção que as telas mostram. É lembrada entre uma abertura e outra do aplicativo. */
    val escopoAtual: StateFlow<Escopo> = escopo.asStateFlow()

    /** Devolve sempre a mesma instância por escopo. O banco só é aberto no primeiro uso. */
    fun repositorio(escopo: Escopo): RepositorioColecao = when (escopo) {
        Escopo.PESSOAL -> pessoal
        Escopo.DEMONSTRACAO -> demonstracao
    }.value.repositorio

    /**
     * Passa a mostrar a demonstração e carrega os exemplos na primeira vez. Se eles não puderem ser gravados, devolve
     * [ResultadoImportacao.Falhou] e continua onde estava.
     */
    suspend fun entrarNaDemonstracao(): ResultadoImportacao = usoDaDemonstracao.withLock {
        val resultado = demonstracao.value.repositorio.importarSeVazio(lerExemplos())
        if (resultado !is ResultadoImportacao.Falhou) mudarPara(Escopo.DEMONSTRACAO)
        resultado
    }

    /** Volta à coleção pessoal. O que foi feito na demonstração continua lá até ela ser reiniciada. */
    fun sairDaDemonstracao() = mudarPara(Escopo.PESSOAL)

    /** Devolve a demonstração ao estado inicial, sem trocar de escopo. Uma falha a deixa como estava. */
    suspend fun reiniciarDemonstracao(): ResultadoImportacao = usoDaDemonstracao.withLock {
        demonstracao.value.repositorio.recomecar(lerExemplos())
    }

    /** Fecha os bancos abertos. Cancele antes quem estiver coletando fluxos dos repositórios. */
    override fun close() {
        for (colecao in listOf(pessoal, demonstracao)) {
            if (colecao.isInitialized()) colecao.value.banco.close()
        }
    }

    private suspend fun lerExemplos(): PacoteDeCatalogo {
        val leitura = withContext(despachantes.io) { LeitorDePacote().ler { contexto.assets.open(EXEMPLOS) } }
        check(leitura is LeituraDePacote.Valida) { "Os exemplos do aplicativo não puderam ser lidos: $leitura" }
        return leitura.pacote
    }

    private fun mudarPara(novo: Escopo) {
        preferencias.edit { putString(CHAVE_DO_ESCOPO, novo.name) }
        escopo.value = novo
    }

    private fun lerEscopo(): Escopo {
        val gravado = preferencias.getString(CHAVE_DO_ESCOPO, null)
        return Escopo.entries.firstOrNull { it.name == gravado } ?: Escopo.PESSOAL
    }

    private inner class Colecao(escopo: Escopo, arquivo: String) {
        val banco = BancoColecao.abrir(contexto, arquivo)
        val repositorio = RepositorioRoom(escopo, banco, despachantes.io)
    }

    private companion object {
        const val EXEMPLOS = "demonstracao.json"
        const val CHAVE_DO_ESCOPO = "escopo"
    }
}
