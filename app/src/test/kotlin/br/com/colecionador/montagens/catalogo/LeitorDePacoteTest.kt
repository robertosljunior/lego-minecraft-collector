package br.com.colecionador.montagens.catalogo

import br.com.colecionador.montagens.catalogo.CodigoDeErro.ARQUIVO_GRANDE
import br.com.colecionador.montagens.catalogo.CodigoDeErro.ARQUIVO_ILEGIVEL
import br.com.colecionador.montagens.catalogo.CodigoDeErro.CAMPO_INVALIDO
import br.com.colecionador.montagens.catalogo.CodigoDeErro.DUPLICADO
import br.com.colecionador.montagens.catalogo.CodigoDeErro.IDENTIFICADOR_DIVERGENTE
import br.com.colecionador.montagens.catalogo.CodigoDeErro.POLITICA_DESCONHECIDA
import br.com.colecionador.montagens.catalogo.CodigoDeErro.QUANTIDADE_INVALIDA
import br.com.colecionador.montagens.catalogo.CodigoDeErro.REFERENCIA_QUEBRADA
import br.com.colecionador.montagens.catalogo.CodigoDeErro.SEM_CONJUNTOS
import br.com.colecionador.montagens.catalogo.CodigoDeErro.TOTAL_DIVERGENTE
import br.com.colecionador.montagens.catalogo.CodigoDeErro.VERSAO_DESCONHECIDA
import br.com.colecionador.montagens.dados.FonteDePacote
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException
import kotlin.random.Random

class LeitorDePacoteTest {
    private val leitor = LeitorDePacote()
    private val demo = pacoteDeDemonstracao()

    // Pacotes aceitos

    @Test
    fun `demonstracao tem o identificador publicado no contrato`() {
        val pacote = aceito(demo)

        assertEquals("d6ea627bf8b93b101cdf2971ed4bfd97842b877114a2e9c8398689e1394c86b5", pacote.catalogId)
        assertEquals("2026-12-30", pacote.dataDaFonte)
        assertEquals(emptyMap<String, String>(), pacote.hashesDaFonte)
        assertEquals(listOf("DEMO-A", "DEMO-B"), pacote.conjuntos.map { it.setNum })
        assertEquals(PecaDoPacote("3001", "Bloco 2 × 4", null, 11), pacote.pecas.first())
    }

    @Test
    fun `demonstracao confere com os casos publicados`() {
        val publicados = lerJson("docs/validacao/casos.json").getValue("catalog").jsonArray.map { it.jsonObject }
        val conjuntos = aceito(demo).conjuntos

        assertEquals(publicados.map { it.texto("id") to it.texto("name") }, conjuntos.map { it.setNum to it.nome })
        for ((publicado, conjunto) in publicados.zip(conjuntos)) {
            val itens = publicado.linhas("parts").map { (peca, cor, unidades) -> item(peca, cor, unidades, false) } +
                publicado.linhas("spares").map { (peca, cor, unidades) -> item(peca, cor, unidades, true) }
            val figuras = publicado.linhas("figures").map { (figura, vezes) -> FiguraDoConjunto(figura, vezes.toInt()) }
            assertEquals(itens.toSet(), conjunto.itens.toSet())
            assertEquals(figuras, conjunto.figuras)
        }
    }

    @Test
    fun `campos opcionais e estados de inventario sao preservados`() {
        val pacote = aceito(pacoteVariado())

        assertEquals(listOf("Teste.csv.gz", "teste.csv.gz", "teste_b.csv.gz"), pacote.hashesDaFonte.keys.toList())
        assertEquals(listOf(-1, 9, 10), pacote.cores.map { it.id })
        assertEquals(CorDoPacote(10, "Trans-Clear", "Transparente", "FCFCFC", true), pacote.cores.last())
        assertEquals(listOf("009001", "9001", "9001pr01"), pacote.pecas.map { it.partNum })
        assertEquals("Tile 1 x 1, \"Print\"", pacote.pecas.last().nome)

        val (completo, semInventario, semFiguras) = pacote.conjuntos
        assertEquals(listOf("T-1", "T-10", "T-2"), pacote.conjuntos.map { it.setNum })
        assertEquals(
            listOf(
                ItemDoPacote("9001", 9, 1, false),
                ItemDoPacote("9001", 10, 10, false),
                ItemDoPacote("9001", 10, 3, true),
                ItemDoPacote("9001pr01", 9, 1_000_000, false),
            ),
            completo.itens,
        )
        assertEquals("Vazio", semInventario.nomePt)
        assertEquals(emptyList<ItemDoPacote>(), semInventario.itens)
        assertEquals(emptyList<FiguraDoConjunto>(), semInventario.figuras)
        assertNull("Figuras desconhecidas não são o mesmo que nenhuma figura.", semFiguras.figuras)
        assertEquals(4_000_000_000L, semFiguras.inventarioId)
    }

    @Test
    fun `figuras desconhecidas e lista vazia tem identificadores diferentes`() {
        val desconhecidas = pacoteVariado()
        val vazia = desconhecidas.com("sets/0/figures", JsonArray(emptyList()))
            .com("sets/0/totals/figures", 0)
            .assinado()

        assertEquals(emptyList<FiguraDoConjunto>(), aceito(vazia).conjuntos.last().figuras)
        assertFalse(aceito(vazia).catalogId == aceito(desconhecidas).catalogId)
    }

    @Test
    fun `ordem embaralhada da o mesmo pacote`() {
        for (original in listOf(demo, pacoteVariado())) {
            val esperado = aceito(original)
            repeat(20) { semente ->
                val lido = aceito(embaralhar(original, Random(semente)).jsonObject)
                assertEquals(esperado.catalogId, lido.catalogId)
                assertEquals(esperado.hashesDaFonte.toList(), lido.hashesDaFonte.toList())
                assertEquals(esperado.categorias, lido.categorias)
                assertEquals(esperado.cores, lido.cores)
                assertEquals(esperado.pecas, lido.pecas)
                assertEquals(esperado.figuras, lido.figuras)
                assertEquals(esperado.conjuntos, lido.conjuntos)
            }
        }
    }

    @Test
    fun `hora de geracao fica fora do identificador`() {
        val pacote = pacoteVariado()
        assertEquals(aceito(pacote).catalogId, aceito(pacote.sem("generatedAt")).catalogId)
    }

    @Test
    fun `conteudo de um conjunto muda de identidade so com inventario, itens ou figuras`() {
        fun hash(pacote: JsonObject) = aceito(pacote.assinado()).conjuntos.first().calcularConteudoHash()
        val original = hash(demo)

        assertEquals(original, hash(demo.com("sets/0/name", "Outro nome")))
        assertEquals(original, hash(demo.com("sets/0/namePt", "Outro nome")))
        assertEquals(original, hash(demo.com("sets/0/declaredParts", 99)))
        assertEquals(original, hash(demo.com("sets/0/year", 1999).com("sets/0/themeId", 5)))

        val diferentes = listOf(
            demo.com("sets/0/inventoryId", 99),
            demo.com("sets/0/inventoryVersion", 2),
            demo.com("sets/0/setNum", "DEMO-0"),
            demo.com("sets/0/parts/1/quantity", 4).com("sets/0/totals/parts", 5),
            demo.com("sets/0/parts/0/quantity", 2).com("sets/0/totals/spares", 2),
            demo.com("sets/0/figures/0/quantity", 2).com("sets/0/totals/figures", 2),
            demo.com("sets/0/figures", JsonArray(emptyList())).com("sets/0/totals/figures", 0),
            demo.com("sets/0/figures", JsonNull).com("sets/0/totals/figures", JsonNull),
        ).map { hash(it) }
        assertEquals(diferentes.size + 1, (diferentes + original).toSet().size)
    }

    // Tamanho e acesso

    @Test
    fun `tamanho exato do limite e aceito e um byte a mais nao`() {
        val conteudo = demo.toString().toByteArray()
        val noLimite = conteudo + ByteArray(LeitorDePacote.LIMITE_EM_BYTES - conteudo.size) { ' '.code.toByte() }

        assertTrue(leitor.ler { noLimite.inputStream() } is LeituraDePacote.Valida)
        recusado(ARQUIVO_GRANDE, { (noLimite + ' '.code.toByte()).inputStream() }, "10 MiB")
    }

    @Test
    fun `fluxo sem fim para logo depois do limite e e fechado`() {
        val fluxo = FluxoSemFim()

        recusado(ARQUIVO_GRANDE, { fluxo }, "10 MiB")

        assertEquals(LeitorDePacote.LIMITE_EM_BYTES + 1L, fluxo.entregues)
        assertTrue(fluxo.fechado)
    }

    @Test
    fun `lista enorme no lugar de um campo simples e recusada antes de ser montada`() {
        val muitos = "1" + ",1".repeat(LeitorDePacote.LIMITE_DE_VALORES)
        recusado(ARQUIVO_GRANDE, "{\"schemaVersion\":[$muitos]}".comoFonte())
        recusado(ARQUIVO_GRANDE, demo.comLiteral("sets/0/year", "[$muitos]").comoFonte())
        // Vírgulas dentro de um nome não são valores.
        recusado(CAMPO_INVALIDO, demo.com("sets/0/name", "\\\"" + ",".repeat(LeitorDePacote.LIMITE_DE_VALORES)).comoFonte())
        recusado(ARQUIVO_GRANDE, { throw OutOfMemoryError() }, "memória")
    }

    @Test
    fun `falha de acesso vira resultado e nao culpa o conteudo`() {
        val interrompido = object : InputStream() {
            var fechado = false
            override fun read(): Int = throw IOException("connection reset")
            override fun close() {
                fechado = true
            }
        }
        val fontes = listOf(
            FonteDePacote { throw IOException("open failed: ENOENT") },
            FonteDePacote { throw SecurityException("Permission Denial") },
            FonteDePacote { throw IllegalStateException("provider died") },
            FonteDePacote { interrompido },
        )
        for (fonte in fontes) {
            val leitura = leitor.ler(fonte)
            assertTrue("$leitura", leitura is LeituraDePacote.SemAcesso)
            emPortugues((leitura as LeituraDePacote.SemAcesso).detalhe)
        }
        assertTrue(interrompido.fechado)
    }

    @Test
    fun `cancelamento atravessa o leitor`() {
        assertThrows(CancellationException::class.java) { leitor.ler { throw CancellationException("tela fechada") } }
    }

    // Arquivo que não é um pacote

    @Test
    fun `arquivo truncado em qualquer ponto e ilegivel`() {
        val conteudo = demo.toString().toByteArray()
        for (tamanho in conteudo.indices) {
            recusado(ARQUIVO_ILEGIVEL, { conteudo.copyOf(tamanho).inputStream() })
        }
    }

    @Test
    fun `conteudo que nao e um pacote e ilegivel`() {
        val conteudos = listOf(
            "", "   \n", "null", "[]", "{}", "\"texto\"", "<html><body>Not found</body></html>", "PK\u0003\u0004",
            "$demo$demo", "$demo x", "\uFEFF$demo", "[".repeat(100_000), "{\"schemaVersion\":" + "[".repeat(100_000),
        )
        for (conteudo in conteudos) recusado(ARQUIVO_ILEGIVEL, conteudo.comoFonte())
        recusado(ARQUIVO_ILEGIVEL, "".comoFonte(), "vazio")
    }

    @Test
    fun `texto fora de UTF-8 e ilegivel`() {
        val latin1 = demo.toString().toByteArray(Charsets.ISO_8859_1)
        recusado(ARQUIVO_ILEGIVEL, { latin1.inputStream() }, "UTF-8")
        recusado(ARQUIVO_ILEGIVEL, { demo.toString().toByteArray(Charsets.UTF_16).inputStream() })
    }

    @Test
    fun `todo campo obrigatorio ausente e ilegivel`() {
        val doPacote = demo.keys - "schemaVersion"
        val internos = OBJETOS_INTERNOS.flatMap { objeto -> demo.em(objeto).jsonObject.keys.map { "$objeto/$it" } }

        for (caminho in doPacote + internos) {
            val campo = caminho.substringAfterLast('/')
            recusado(ARQUIVO_ILEGIVEL, demo.sem(caminho).comoFonte(), "Falta o campo $campo")
        }
        recusado(ARQUIVO_ILEGIVEL, demo.sem("schemaVersion").comoFonte(), "schemaVersion")
        recusado(ARQUIVO_ILEGIVEL, demo.sem("sets/1/parts/2/quantity").comoFonte(), "quantity", "sets[1].parts[2]")
    }

    @Test
    fun `campo desconhecido em qualquer nivel e ilegivel`() {
        recusado(ARQUIVO_ILEGIVEL, demo.com("novo", 1).comoFonte())
        for (objeto in OBJETOS_INTERNOS) recusado(ARQUIVO_ILEGIVEL, demo.com("$objeto/novo", 1).comoFonte())
        recusado(ARQUIVO_ILEGIVEL, demo.com("sets/1/parts/2/novo", 1).comoFonte(), "sets[1].parts[2]")
    }

    @Test
    fun `tipo errado e ilegivel e a mensagem aponta o campo`() {
        val quantidade = "sets/1/parts/2/quantity"
        val literais = listOf("\"3\"", "1.5", "true", "null", "[]", "{}", "1e3", "1.0", "007", "+1", "0x1", "NaN", "um")
        for (literal in literais) {
            val fonte = demo.comLiteral(quantidade, literal).comoFonte()
            recusado(ARQUIVO_ILEGIVEL, fonte, "sets[1].parts[2].quantity")
        }
        val outros = listOf(
            "sets/0/parts/0/isSpare" to "\"true\"",
            "sets/0/parts/0/isSpare" to "1",
            "sets/0/parts/0/isSpare" to "null",
            "sets/0/parts" to "null",
            "sets/0/totals" to "[]",
            "colors/0/isTrans" to "null",
            "colors/0/id" to "\"0\"",
            "parts/0/name" to "3001",
            "parts/0/name" to "null",
            "parts/0/partNum" to "3001",
            "sets" to "null",
            "sourceHashes" to "[]",
            "catalogId" to "1",
        )
        for ((caminho, literal) in outros) {
            val campo = caminho.replace(Regex("/([0-9])"), "[$1]").replace('/', '.')
            recusado(ARQUIVO_ILEGIVEL, demo.comLiteral(caminho, literal).comoFonte(), campo)
        }
        for (literal in listOf("\"1\"", "1.0", "1.5", "null", "{}")) {
            recusado(ARQUIVO_ILEGIVEL, demo.comLiteral("schemaVersion", literal).comoFonte())
        }
    }

    /** A biblioteca tolera, por exemplo, uma vírgula a menos. O que importa é nunca aceitar um conteúdo diferente. */
    @Test
    fun `bytes trocados ao acaso nunca mudam o que e aceito nem viram excecao`() {
        val sorteio = Random(20261231)
        val conteudo = demo.toString().toByteArray()
        val original = aceito(demo)
        var recusados = 0
        repeat(3_000) {
            val estragado = conteudo.copyOf()
            repeat(sorteio.nextInt(1, 4)) { estragado[sorteio.nextInt(estragado.size)] = sorteio.nextInt(256).toByte() }
            when (val leitura = leitor.ler { estragado.inputStream() }) {
                is LeituraDePacote.Valida -> {
                    assertEquals(original.catalogId, leitura.pacote.catalogId)
                    assertEquals(original.conjuntos, leitura.pacote.conjuntos)
                }
                else -> recusados++
            }
        }
        assertTrue("$recusados recusados", recusados > 2_900)
    }

    // Versão, regra de contagem e campos

    @Test
    fun `versao futura e reconhecida antes de qualquer outra regra`() {
        val futuro = demo.com("schemaVersion", 2)
            .com("novo", buildJsonObject { put("lista", JsonArray(listOf(JsonNull))) })
            .com("sets", "outro formato")
            .com("policy", "OUTRA")
            .sem("catalogId")
        recusado(VERSAO_DESCONHECIDA, futuro.comoFonte(), "versão 2")
        for (versao in listOf(0, -1, 3, Long.MAX_VALUE)) {
            recusado(VERSAO_DESCONHECIDA, demo.com("schemaVersion", versao).comoFonte(), "$versao")
        }
        recusado(VERSAO_DESCONHECIDA, demo.comLiteral("schemaVersion", "99999999999999999999").comoFonte())
    }

    @Test
    fun `regra de contagem desconhecida`() {
        recusado(POLITICA_DESCONHECIDA, demo.com("policy", "EXPANDED_FIGURES").comoFonte(), "EXPANDED_FIGURES")
    }

    @Test
    fun `campo fora do formato aponta onde esta`() {
        val casos = listOf(
            Triple("catalogId", "D6EA".padEnd(64, '0'), "identificador"),
            Triple("catalogId", "", "identificador"),
            Triple("source", "", "fonte"),
            Triple("source", "duas\nlinhas", "fonte"),
            Triple("sourceDate", "30/12/2026", "30/12/2026"),
            Triple("sourceDate", "2026-02-30", "2026-02-30"),
            Triple("generatedAt", "2026-12-31", "2026-12-31"),
            Triple("generatedAt", "2026-13-01T00:00:00Z", "2026-13-01"),
            Triple("sourceHashes/colors.csv.gz", "abc", "colors.csv.gz"),
            Triple("sourceHashes/C:\\pasta\\colors.csv", "0".repeat(64), "colors.csv"),
            Triple("categories/0/name", " Blocos", "Categoria 11"),
            Triple("colors/1/name", "Azul\u00A0", "Cor 1"),
            Triple("colors/1/namePt", "", "Cor 1"),
            Triple("colors/2/rgb", "b4201e", "b4201e"),
            Triple("colors/2/rgb", "#B4201", "Cor 4"),
            Triple("parts/0/partNum", "", "código de peça"),
            Triple("parts/0/partNum", "30 01", "30 01"),
            Triple("parts/0/partNum", "3".repeat(65), "código de peça"),
            Triple("parts/0/name", "a".repeat(301), "Peça 3001"),
            Triple("parts/0/name", "Bloco\u0000", "Peça 3001"),
            Triple("parts/0/name", "Bloco\u0085x", "Peça 3001"),
            Triple("parts/0/namePt", "", "Peça 3001"),
            Triple("figures/0/figNum", "fig/1", "fig/1"),
            Triple("figures/0/name", "Vigia\t1", "Figura DEMO-F"),
            Triple("sets/0/setNum", "DEMO A", "DEMO A"),
            Triple("sets/0/namePt", " ", "Conjunto DEMO-A"),
            Triple("sets/0/parts/1/partNum", "30\n01", "Conjunto DEMO-A"),
            Triple("sets/0/figures/0/figNum", "", "Conjunto DEMO-A"),
        )
        for ((caminho, valor, trecho) in casos) {
            recusado(CAMPO_INVALIDO, demo.com(caminho, valor).assinadoSe(caminho).comoFonte(), trecho)
        }

        val numeros = listOf(
            Triple("sets/0/year", -1, "ano"),
            Triple("sets/0/themeId", -1, "tema"),
            Triple("sets/0/declaredParts", -1, "total declarado"),
            Triple("sets/0/declaredParts", 3_000_000_000, "3.000.000.000"),
            Triple("sets/0/inventoryId", 0, "inventário"),
            Triple("sets/0/inventoryVersion", 0, "versão do inventário"),
            Triple("sets/0/parts/0/colorId", 3_000_000_000, "3001"),
        )
        for ((caminho, valor, trecho) in numeros) {
            recusado(CAMPO_INVALIDO, demo.com(caminho, valor).assinado().comoFonte(), "Conjunto DEMO-A", trecho)
        }
        recusado(CAMPO_INVALIDO, demo.com("colors/0/id", 3_000_000_000).assinado().comoFonte(), "cor")

        val semLugar = demo.comLiteral("sets/0/inventoryId", "9".repeat(23))
        recusado(CAMPO_INVALIDO, semLugar.comoFonte(), "Conjunto DEMO-A", "inventário")
    }

    @Test
    fun `lista de arquivos de origem tem limite`() {
        fun comArquivos(quantos: Int) = demo.com("sourceHashes", JsonObject((1..quantos).associate {
            "arquivo-$it.csv.gz" to JsonPrimitive("0".repeat(64))
        })).assinado().comoFonte()
        assertEquals(100, (leitor.ler(comArquivos(100)) as LeituraDePacote.Valida).pacote.hashesDaFonte.size)
        recusado(CAMPO_INVALIDO, comArquivos(101), "arquivos de origem")
    }

    @Test
    fun `metade de um par substituto nao passa como nome`() {
        val fonte = demo.comLiteral("parts/0/name", "\"Bloco \\ud83e\"").comoFonte()
        recusado(CAMPO_INVALIDO, fonte, "Peça 3001")
    }

    @Test
    fun `nome conta caracteres e nao unidades de UTF-16`() {
        val tijolo = "\uD83E\uDDF1"
        aceito(demo.com("parts/0/name", tijolo.repeat(300)).assinado())
        recusado(CAMPO_INVALIDO, demo.com("parts/0/name", tijolo.repeat(301)).comoFonte(), "300")
    }

    // Quantidades, chaves, referências e totais

    @Test
    fun `quantidade fora do limite cita conjunto e codigo`() {
        for (valor in listOf(0L, -1L, 1_000_001L, Long.MAX_VALUE)) {
            val peca = demo.com("sets/0/parts/1/quantity", valor).assinado()
            recusado(QUANTIDADE_INVALIDA, peca.comoFonte(), "Conjunto DEMO-A", "3001", "cor 4")
            val figura = demo.com("sets/1/figures/0/quantity", valor).assinado()
            recusado(QUANTIDADE_INVALIDA, figura.comoFonte(), "Conjunto DEMO-B", "DEMO-F")
        }
        for (absurdo in listOf("99999999999999999999999999", "-99999999999999999999999999")) {
            val fonte = demo.comLiteral("sets/0/parts/1/quantity", absurdo).comoFonte()
            recusado(QUANTIDADE_INVALIDA, fonte, "Conjunto DEMO-A", "3001")
        }
    }

    @Test
    fun `chave repetida em qualquer lista`() {
        val casos = listOf(
            demo.repetindo("categories") to listOf("categoria 11"),
            demo.repetindo("colors") to listOf("cor 0"),
            demo.repetindo("parts") to listOf("peça 3001"),
            demo.repetindo("figures") to listOf("figura DEMO-F"),
            demo.repetindo("sets") to listOf("conjunto DEMO-A"),
            demo.repetindo("sets/0/parts", 1) to listOf("Conjunto DEMO-A", "peça 3001 na cor 4"),
            demo.repetindo("sets/0/parts", 0) to listOf("Conjunto DEMO-A", "3001", "sobressalente"),
            demo.repetindo("sets/1/figures") to listOf("Conjunto DEMO-B", "figura DEMO-F"),
        )
        for ((pacote, trechos) in casos) {
            recusado(DUPLICADO, pacote.assinado().comoFonte(), "mais de uma vez", *trechos.toTypedArray())
        }
    }

    @Test
    fun `referencia que nao existe no catalogo`() {
        val casos = listOf(
            demo.com("parts/0/categoryId", 99) to listOf("Peça 3001", "categoria 99"),
            demo.com("sets/0/parts/1/partNum", "9999") to listOf("Conjunto DEMO-A", "peça 9999"),
            demo.com("sets/0/parts/1/colorId", 99) to listOf("Conjunto DEMO-A", "cor 99", "3001"),
            demo.com("sets/1/figures/0/figNum", "DEMO-G") to listOf("Conjunto DEMO-B", "figura DEMO-G"),
            demo.sem("categories/1") to listOf("Peça 3020", "categoria 14"),
            demo.sem("colors/0") to listOf("Conjunto DEMO-A", "cor 0", "3020"),
        )
        for ((pacote, trechos) in casos) {
            recusado(REFERENCIA_QUEBRADA, pacote.assinado().comoFonte(), *trechos.toTypedArray())
        }
    }

    @Test
    fun `total diferente da soma`() {
        for (total in listOf("parts", "spares", "figures")) {
            for (valor in listOf(0L, 99L, -1L, Long.MAX_VALUE)) {
                recusado(TOTAL_DIVERGENTE, demo.com("sets/0/totals/$total", valor).comoFonte(), "Conjunto DEMO-A")
            }
        }
        val semTotal = demo.com("sets/0/totals/figures", JsonNull)
        recusado(TOTAL_DIVERGENTE, semTotal.comoFonte(), "Conjunto DEMO-A", "não verificado")
        val semLista = demo.com("sets/0/figures", JsonNull).assinado()
        recusado(TOTAL_DIVERGENTE, semLista.comoFonte(), "Conjunto DEMO-A", "não verificado")
    }

    @Test
    fun `conteudo alterado sem refazer o identificador`() {
        val casos = listOf(
            demo.com("sourceDate", "2026-12-29"),
            demo.com("sourceHashes/colors.csv.gz", "0".repeat(64)),
            demo.com("parts/0/name", "Bloco 2 x 4"),
            demo.com("parts/0/namePt", "Bloco"),
            demo.com("colors/0/isTrans", JsonPrimitive(true)),
            demo.com("sets/0/declaredParts", 5),
            demo.com("catalogId", "0".repeat(64)),
        )
        for (pacote in casos) recusado(IDENTIFICADOR_DIVERGENTE, pacote.comoFonte(), "identificador")
    }

    @Test
    fun `pacote sem conjuntos`() {
        recusado(SEM_CONJUNTOS, demo.com("sets", JsonArray(emptyList())).assinado().comoFonte(), "nenhum conjunto")
    }

    // Apoio

    private fun aceito(pacote: JsonObject): PacoteDeCatalogo {
        val leitura = leitor.ler(pacote.comoFonte())
        assertTrue("$leitura", leitura is LeituraDePacote.Valida)
        return (leitura as LeituraDePacote.Valida).pacote
    }

    private fun recusado(codigo: CodigoDeErro, fonte: FonteDePacote, vararg trechos: String) {
        val leitura = leitor.ler(fonte)
        assertTrue("$leitura", leitura is LeituraDePacote.Recusada)
        val erro = (leitura as LeituraDePacote.Recusada).erro
        assertSame(erro.mensagem, codigo, erro.codigo)
        emPortugues(erro.mensagem)
        for (trecho in trechos) assertTrue("\"$trecho\" em \"${erro.mensagem}\"", trecho in erro.mensagem)
    }

    private fun emPortugues(mensagem: String) {
        assertTrue(mensagem, mensagem.endsWith('.') && mensagem.length < 300 && mensagem.none { it.isISOControl() })
        val ingles = Regex("expected|exception|input|field|failed|denial|reset|died", RegexOption.IGNORE_CASE)
        assertNull(mensagem, ingles.find(mensagem))
    }

    /** O identificador só entra no conteúdo do pacote quando não é ele o campo em teste. */
    private fun JsonObject.assinadoSe(caminho: String) = if (caminho == "catalogId") this else assinado()

    private fun JsonObject.em(caminho: String): JsonElement =
        caminho.split('/').fold(this as JsonElement) { atual, passo ->
            if (atual is JsonArray) atual[passo.toInt()] else atual.jsonObject.getValue(passo)
        }

    private fun JsonObject.texto(campo: String) = getValue(campo).jsonPrimitive.content

    private fun JsonObject.linhas(campo: String): List<List<String>> =
        getValue(campo).jsonArray.map { linha -> linha.jsonArray.map { it.jsonPrimitive.content } }

    private fun item(partNum: String, cor: String, quantidade: String, sobressalente: Boolean) =
        ItemDoPacote(partNum, cor.toInt(), quantidade.toInt(), sobressalente)

    private fun embaralhar(valor: JsonElement, sorteio: Random): JsonElement = when (valor) {
        is JsonObject ->
            JsonObject(valor.entries.shuffled(sorteio).associate { it.key to embaralhar(it.value, sorteio) })
        is JsonArray -> JsonArray(valor.shuffled(sorteio).map { embaralhar(it, sorteio) })
        else -> valor
    }

    private companion object {
        /** Um objeto de cada tipo existente no pacote. */
        val OBJETOS_INTERNOS = listOf(
            "categories/0", "colors/0", "parts/0", "figures/0",
            "sets/0", "sets/0/totals", "sets/0/parts/0", "sets/0/figures/0",
        )
    }

    private class FluxoSemFim : InputStream() {
        var entregues = 0L
        var fechado = false

        override fun read(): Int = ' '.code.also { entregues++ }

        override fun read(destino: ByteArray, inicio: Int, tamanho: Int): Int {
            destino.fill(' '.code.toByte(), inicio, inicio + tamanho)
            entregues += tamanho
            return tamanho
        }

        override fun close() {
            fechado = true
        }
    }
}
