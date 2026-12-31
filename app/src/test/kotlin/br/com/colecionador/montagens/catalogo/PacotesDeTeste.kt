package br.com.colecionador.montagens.catalogo

import br.com.colecionador.montagens.dados.FonteDePacote
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.MessageDigest

/** Pasta do repositório, informada pelo Gradle. */
internal val raizDoProjeto = File(checkNotNull(System.getProperty("projeto.raiz")) { "Rode os testes pelo Gradle." })

internal fun pacoteDeDemonstracao(): JsonObject = lerJson("app/src/main/assets/demonstracao.json")

internal fun lerJson(caminho: String): JsonObject =
    Json.parseToJsonElement(File(raizDoProjeto, caminho).readText()).jsonObject

/** Pacote fictício que passa por todos os campos opcionais e por todos os estados de inventário. */
internal fun pacoteVariado(): JsonObject = Json.parseToJsonElement(
    """
    {
      "schemaVersion": 1, "catalogId": "", "source": "Exemplos fictícios de teste", "sourceDate": "2026-02-28",
      "policy": "DIRECT_PARTS_FIGURES_SEPARATE_V1", "generatedAt": "2026-12-31T03:40:00Z",
      "sourceHashes": {
        "teste_b.csv.gz": "${"b".repeat(64)}", "teste.csv.gz": "${"0".repeat(64)}", "Teste.csv.gz": "${"a".repeat(64)}"
      },
      "categories": [{"id": 10, "name": "Tiles", "namePt": "Lisas"}, {"id": 9, "name": "Plates"}],
      "colors": [
        {"id": 10, "name": "Trans-Clear", "namePt": "Transparente", "rgb": "FCFCFC", "isTrans": true},
        {"id": 9, "name": "Tan", "rgb": "E4CD9E", "isTrans": false},
        {"id": -1, "name": "Unknown", "rgb": "0033B2", "isTrans": false}
      ],
      "parts": [
        {"partNum": "9001pr01", "name": "Tile 1 x 1, \"Print\"", "namePt": "Lisa 1 × 1", "categoryId": 10},
        {"partNum": "9001", "name": "Tile 1 x 1", "categoryId": 10},
        {"partNum": "009001", "name": "Plate \uD83E\uDDF1", "categoryId": 9}
      ],
      "figures": [{"figNum": "fig-t2", "name": "Guarda"}, {"figNum": "fig-t1", "name": "Watcher", "namePt": "Vigia"}],
      "sets": [
        {
          "setNum": "T-2", "name": "Sem figuras verificadas", "year": 0, "themeId": 577, "declaredParts": 0,
          "inventoryId": 4000000000, "inventoryVersion": 2, "totals": {"parts": 1, "spares": 0, "figures": null},
          "parts": [{"partNum": "009001", "colorId": -1, "quantity": 1, "isSpare": false}], "figures": null
        },
        {
          "setNum": "T-10", "name": "Sem inventário", "namePt": "Vazio", "year": 2026, "themeId": 0,
          "declaredParts": 12,
          "inventoryId": 7, "inventoryVersion": 1, "totals": {"parts": 0, "spares": 0, "figures": 0},
          "parts": [], "figures": []
        },
        {
          "setNum": "T-1", "name": "Completo", "year": 2026, "themeId": 0, "declaredParts": 9,
          "inventoryId": 8, "inventoryVersion": 1, "totals": {"parts": 1000011, "spares": 3, "figures": 3},
          "parts": [
            {"partNum": "9001pr01", "colorId": 9, "quantity": 1000000, "isSpare": false},
            {"partNum": "9001", "colorId": 10, "quantity": 3, "isSpare": true},
            {"partNum": "9001", "colorId": 10, "quantity": 10, "isSpare": false},
            {"partNum": "9001", "colorId": 9, "quantity": 1, "isSpare": false}
          ],
          "figures": [{"figNum": "fig-t2", "quantity": 1}, {"figNum": "fig-t1", "quantity": 2}]
        }
      ]
    }
    """,
).jsonObject.assinado()

/** Troca o valor no fim de um caminho como `sets/0/parts/1/quantity`. Devolver `null` remove o campo ou o elemento. */
internal fun JsonObject.editar(caminho: String, novo: (JsonElement?) -> JsonElement?): JsonObject =
    editarEm(this, caminho.split('/'), novo).jsonObject

internal fun JsonObject.com(caminho: String, valor: JsonElement): JsonObject = editar(caminho) { valor }

internal fun JsonObject.com(caminho: String, valor: String): JsonObject = com(caminho, JsonPrimitive(valor))

internal fun JsonObject.com(caminho: String, valor: Number): JsonObject = com(caminho, JsonPrimitive(valor))

/** Escreve o texto sem aspas nem escape, inclusive quando ele não é um valor JSON válido. */
internal fun JsonObject.comLiteral(caminho: String, literal: String): String =
    com(caminho, "TROCAR").toString().replace("\"TROCAR\"", literal)

internal fun JsonObject.sem(caminho: String): JsonObject = editar(caminho) { null }

/** Repete no fim da lista o elemento da posição indicada. */
internal fun JsonObject.repetindo(lista: String, posicao: Int = 0): JsonObject =
    editar(lista) { itens -> JsonArray(itens!!.jsonArray + itens.jsonArray[posicao]) }

private fun editarEm(atual: JsonElement, caminho: List<String>, novo: (JsonElement?) -> JsonElement?): JsonElement {
    val passo = caminho.first()
    val resto = caminho.drop(1)
    fun aplicar(filho: JsonElement?) = if (resto.isEmpty()) novo(filho) else editarEm(filho!!, resto, novo)
    return when (atual) {
        is JsonObject -> {
            val valor = aplicar(atual[passo])
            JsonObject(if (valor == null) atual - passo else atual + (passo to valor))
        }
        is JsonArray -> JsonArray(
            atual.flatMapIndexed { i, filho ->
                if (i == passo.toInt()) listOfNotNull(aplicar(filho)) else listOf(filho)
            },
        )
        else -> error("Não há $passo neste ponto do pacote.")
    }
}

internal fun JsonObject.comoFonte(): FonteDePacote = toString().comoFonte()

internal fun String.comoFonte(): FonteDePacote = FonteDePacote { byteInputStream() }

/** Grava o identificador que corresponde ao conteúdo atual. */
internal fun JsonObject.assinado(): JsonObject = com("catalogId", catalogIdDe(this))

/**
 * Texto canônico de docs/CONTRATOS.md escrito de novo a partir do JSON, sem nada do código de produção. Se os dois
 * lados interpretarem o contrato de formas diferentes, os testes que assinam pacotes falham.
 */
private fun catalogIdDe(pacote: JsonObject): String {
    val linhas = ArrayList<List<String>>()
    fun JsonObject.campo(nome: String) = this[nome]?.jsonPrimitive?.contentOrNull.orEmpty()
    fun JsonObject.numero(nome: String) = getValue(nome).jsonPrimitive.content.toLong()
    fun JsonObject.logico(nome: String) = if (campo(nome) == "true") "1" else "0"
    fun JsonObject.lista(nome: String) = getValue(nome).jsonArray.map { it.jsonObject }
    fun JsonObject.campos(vararg nomes: String) = nomes.map { campo(it) }

    linhas += listOf("pacote") + pacote.campos("schemaVersion", "policy", "source", "sourceDate")
    val hashes = pacote.getValue("sourceHashes").jsonObject
    for (arquivo in hashes.keys.sorted()) linhas += listOf("hash", arquivo, hashes.campo(arquivo))
    for (it in pacote.lista("categories").sortedBy { it.numero("id") }) {
        linhas += listOf("categoria") + it.campos("id", "name", "namePt")
    }
    for (it in pacote.lista("colors").sortedBy { it.numero("id") }) {
        linhas += listOf("cor") + it.campos("id", "name", "namePt", "rgb") + it.logico("isTrans")
    }
    for (it in pacote.lista("parts").sortedBy { it.campo("partNum") }) {
        linhas += listOf("peca") + it.campos("partNum", "name", "namePt", "categoryId")
    }
    for (it in pacote.lista("figures").sortedBy { it.campo("figNum") }) {
        linhas += listOf("figura") + it.campos("figNum", "name", "namePt")
    }
    for (conjunto in pacote.lista("sets").sortedBy { it.campo("setNum") }) {
        val setNum = conjunto.campo("setNum")
        linhas += listOf("conjunto", setNum) +
            conjunto.campos("name", "namePt", "year", "themeId", "declaredParts", "inventoryId", "inventoryVersion")
        val itens = conjunto.lista("parts")
            .sortedWith(compareBy({ it.campo("partNum") }, { it.numero("colorId") }, { it.logico("isSpare") }))
        for (it in itens) {
            linhas += listOf("item", setNum) + it.campos("partNum", "colorId") + it.logico("isSpare") +
                it.campo("quantity")
        }
        if (conjunto["figures"] is JsonNull) {
            linhas += listOf("minifiguras-desconhecidas", setNum)
        } else {
            for (it in conjunto.lista("figures").sortedBy { it.campo("figNum") }) {
                linhas += listOf("minifigura", setNum) + it.campos("figNum", "quantity")
            }
        }
    }
    val texto = linhas.joinToString("") { it.joinToString("\t") + "\n" }
    return MessageDigest.getInstance("SHA-256").digest(texto.toByteArray()).joinToString("") { "%02x".format(it) }
}
