"""Identificador canônico e validação do pacote, com o exemplo fictício e com o pacote real, se existir."""

from __future__ import annotations

import copy
import json
import re
import unittest

from apoio import RAIZ, catalogo

import conferir_referencia

DEMONSTRACAO = (RAIZ / "app/src/main/assets/demonstracao.json").read_bytes()
CONTRATOS = (RAIZ / "docs/CONTRATOS.md").read_text(encoding="utf-8")
PACOTE_REAL = RAIZ / "dados/catalogo-v1.json"


def embaralhar(valor: object) -> object:
    """Inverte a ordem de todas as listas."""
    if isinstance(valor, dict):
        return {campo: embaralhar(conteudo) for campo, conteudo in valor.items()}
    if isinstance(valor, list):
        return [embaralhar(conteudo) for conteudo in reversed(valor)]
    return valor


class Identificador(unittest.TestCase):
    def test_demonstracao_tem_o_identificador_escrito_no_contrato(self):
        escrito = re.search(r"demonstracao\.json` tem o identificador `([0-9a-f]{64})`", CONTRATOS)[1]
        pacote = catalogo.validar_pacote(DEMONSTRACAO)

        self.assertEqual(pacote["catalogId"], escrito)
        self.assertEqual(catalogo.identificador(pacote), escrito)

    def test_ordem_das_listas_e_hora_nao_interferem(self):
        pacote = json.loads(DEMONSTRACAO)
        outro = {**embaralhar(pacote), "generatedAt": "2026-12-31T03:40:00Z"}

        self.assertNotEqual(outro["sets"], pacote["sets"])
        self.assertEqual(catalogo.identificador(outro), pacote["catalogId"])

    def test_todo_conteudo_do_contrato_interfere(self):
        original = json.loads(DEMONSTRACAO)
        alteracoes = {
            "source": lambda pacote: pacote.update(source="Outra fonte"),
            "sourceDate": lambda pacote: pacote.update(sourceDate="2026-12-31"),
            "sourceHashes": lambda pacote: pacote.update(sourceHashes={"parts.csv.gz": "0" * 64}),
            "categoria": lambda pacote: pacote["categories"][0].update(namePt="Tijolos"),
            "cor": lambda pacote: pacote["colors"][0].update(isTrans=True),
            "peça": lambda pacote: pacote["parts"][0].update(categoryId=14),
            "figura": lambda pacote: pacote["figures"][0].update(name="Guarda"),
            "conjunto": lambda pacote: pacote["sets"][0].update(declaredParts=5),
            "item": lambda pacote: pacote["sets"][0]["parts"][0].update(isSpare=False),
            "minifigura": lambda pacote: pacote["sets"][0]["figures"][0].update(quantity=2),
            "figuras desconhecidas": lambda pacote: pacote["sets"][0].update(figures=None),
            "figuras vazias": lambda pacote: pacote["sets"][0].update(figures=[]),
        }
        identificadores = {original["catalogId"]}
        for alterar in alteracoes.values():
            pacote = copy.deepcopy(original)
            alterar(pacote)
            identificadores.add(catalogo.identificador(pacote))

        self.assertEqual(len(identificadores), len(alteracoes) + 1)


class Validacao(unittest.TestCase):
    def setUp(self) -> None:
        self.pacote = json.loads(DEMONSTRACAO)
        self.conjunto = self.pacote["sets"][0]

    def codigo_de(self, conteudo: bytes) -> str:
        with self.assertRaises(catalogo.PacoteInvalido) as recusa:
            catalogo.validar_pacote(conteudo)
        self.assertTrue(str(recusa.exception).startswith(f"{recusa.exception.codigo}: "))
        return recusa.exception.codigo

    def exigir_recusa(self, codigo: str, registro: dict | list, campo: object, *valores: object) -> None:
        """Troca um campo por cada valor inválido e confere o código da recusa."""
        original = registro[campo]
        for valor in valores:
            with self.subTest(campo=campo, valor=str(valor)[:40]):
                registro[campo] = valor
                self.assertEqual(self.codigo_de(json.dumps(self.pacote).encode()), codigo)
        registro[campo] = original

    def aceitar(self) -> None:
        self.pacote["catalogId"] = catalogo.identificador(self.pacote)
        catalogo.validar_pacote(json.dumps(self.pacote).encode())

    def test_arquivo_grande(self):
        limite = 10 * 1024 * 1024
        catalogo.validar_pacote(DEMONSTRACAO.ljust(limite))

        self.assertEqual(self.codigo_de(DEMONSTRACAO.ljust(limite + 1)), "ARQUIVO_GRANDE")

    def test_valores_demais(self):
        muitos = b"[" + b"1," * 1_000_000 + b"1]"
        self.assertEqual(self.codigo_de(b'{"schemaVersion":' + muitos + b"}"), "ARQUIVO_GRANDE")
        # Vírgulas dentro de um nome não são valores.
        nome = b'{"schemaVersion":"\\"' + b"," * 1_000_000 + b'"}'
        self.assertEqual(self.codigo_de(nome), "ARQUIVO_ILEGIVEL")
        self.assertEqual(self.codigo_de(b'"' + b"," * 5_000_000), "ARQUIVO_GRANDE")

    def test_arquivos_de_origem_demais(self):
        self.pacote["sourceHashes"] = {f"arquivo-{i}.csv.gz": "0" * 64 for i in range(100)}
        self.aceitar()
        self.pacote["sourceHashes"]["mais-um.csv.gz"] = "0" * 64
        with self.assertRaises(catalogo.PacoteInvalido) as recusa:
            self.aceitar()
        self.assertEqual(recusa.exception.codigo, "CAMPO_INVALIDO")

    def test_arquivo_ilegivel(self):
        texto = DEMONSTRACAO.decode("utf-8")
        for nome, conteudo in {
            "vazio": b"",
            "truncado": DEMONSTRACAO[:-1],
            "lista": b"[]",
            "texto": b"catalogo",
            "sem versão": b"{}",
            "BOM": b"\xef\xbb\xbf" + DEMONSTRACAO,
            "UTF-16": texto.encode("utf-16"),
            "campo repetido": texto.replace('"policy"', '"source":"x","policy"', 1).encode(),
            "NaN": texto.replace('"year":2026', '"year":NaN', 1).encode(),
            "níveis demais": b"[" * 100_000,
        }.items():
            with self.subTest(nome):
                self.assertEqual(self.codigo_de(conteudo), "ARQUIVO_ILEGIVEL")

    def test_tipo_errado(self):
        item = self.conjunto["parts"][0]
        self.pacote["parts"][0]["namePt"] = "Bloco"
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.pacote, "schemaVersion", "1", True, 1.0, None)
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.pacote, "sets", {}, None, [None], ["DEMO-A"])
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.pacote, "sourceHashes", [], None)
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.pacote["colors"][0], "isTrans", 0, "false", None)
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.pacote["parts"][0], "partNum", 3001, None)
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.pacote["parts"][0], "namePt", None, 1)
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.conjunto, "parts", None, {})
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.conjunto, "figures", {}, 1)
        self.exigir_recusa("ARQUIVO_ILEGIVEL", item, "quantity", "1", 1.0, True, None)
        self.exigir_recusa("ARQUIVO_ILEGIVEL", item, "isSpare", 1, "True", None)
        self.exigir_recusa("ARQUIVO_ILEGIVEL", self.conjunto["totals"], "parts", "4", 4.0)

    def test_campo_ausente_ou_desconhecido(self):
        for registro in (
            self.pacote,
            self.pacote["categories"][0],
            self.pacote["colors"][0],
            self.pacote["parts"][0],
            self.pacote["figures"][0],
            self.conjunto,
            self.conjunto["totals"],
            self.conjunto["parts"][0],
            self.conjunto["figures"][0],
        ):
            for campo in list(registro):
                with self.subTest(f"sem {campo}"):
                    valor = registro.pop(campo)
                    self.assertEqual(self.codigo_de(json.dumps(self.pacote).encode()), "ARQUIVO_ILEGIVEL")
                    registro[campo] = valor
            with self.subTest(f"campo a mais em {list(registro)[0]}"):
                registro["extra"] = 1
                self.assertEqual(self.codigo_de(json.dumps(self.pacote).encode()), "ARQUIVO_ILEGIVEL")
                del registro["extra"]
        catalogo.validar_pacote(json.dumps(self.pacote).encode())

    def test_versao_e_politica(self):
        self.exigir_recusa("VERSAO_DESCONHECIDA", self.pacote, "schemaVersion", 0, 2, -1)
        self.exigir_recusa("POLITICA_DESCONHECIDA", self.pacote, "policy", "OUTRA", "")

        self.assertEqual(self.codigo_de(b'{"schemaVersion": 2, "formatoNovo": []}'), "VERSAO_DESCONHECIDA")

    def test_campo_invalido(self):
        nomes_invalidos = ("", " Torre", "Torre ", "Tor\nre", "Tor\u0085re", "Tor\ud800re", "a" * 301)
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote, "catalogId", "", "D" * 64, "0" * 63)
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote, "source", *nomes_invalidos)
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote, "sourceDate", "30/12/2026", "2026-02-30", "20261230", "")
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote, "sourceHashes", {"a.gz": "x"}, {"a b": "0" * 64})
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote["colors"][0], "rgb", "1a1a1a", "FFF", "#1A1A1A", "1A1A1A0")
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote["parts"][0], "partNum", "", "30 01", "3001\n", "é", "1" * 65)
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote["parts"][0], "name", *nomes_invalidos)
        self.pacote["parts"][0]["namePt"] = "Bloco"
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote["parts"][0], "namePt", *nomes_invalidos)
        self.exigir_recusa("CAMPO_INVALIDO", self.conjunto, "inventoryId", 0, -1, 2**31)
        self.exigir_recusa("CAMPO_INVALIDO", self.conjunto, "inventoryVersion", 0)
        self.exigir_recusa("CAMPO_INVALIDO", self.conjunto, "year", -1)
        self.exigir_recusa("CAMPO_INVALIDO", self.conjunto, "declaredParts", -1)
        self.pacote["generatedAt"] = "2026-12-31T03:40:00Z"
        instantes_invalidos = ("", "2026-12-31", "2026-12-31T03:40:00", "2026-12-31T24:00:00Z")
        self.exigir_recusa("CAMPO_INVALIDO", self.pacote, "generatedAt", *instantes_invalidos)

    def test_quantidade_invalida(self):
        self.exigir_recusa("QUANTIDADE_INVALIDA", self.conjunto["parts"][0], "quantity", 0, -1, 1_000_001, 10**30)
        self.exigir_recusa("QUANTIDADE_INVALIDA", self.conjunto["figures"][0], "quantity", 0, -1, 1_000_001)

    def test_duplicado(self):
        for nome, lista in {
            "categoria": self.pacote["categories"],
            "cor": self.pacote["colors"],
            "peça": self.pacote["parts"],
            "figura": self.pacote["figures"],
            "conjunto": self.pacote["sets"],
            "item": self.conjunto["parts"],
            "figura do conjunto": self.conjunto["figures"],
        }.items():
            with self.subTest(nome):
                lista.append(copy.deepcopy(lista[0]))
                self.assertEqual(self.codigo_de(json.dumps(self.pacote).encode()), "DUPLICADO")
                lista.pop()

    def test_referencia_quebrada(self):
        self.exigir_recusa("REFERENCIA_QUEBRADA", self.pacote["parts"][0], "categoryId", 99)
        self.exigir_recusa("REFERENCIA_QUEBRADA", self.conjunto["parts"][0], "partNum", "003001")
        self.exigir_recusa("REFERENCIA_QUEBRADA", self.conjunto["parts"][0], "colorId", -1)
        self.exigir_recusa("REFERENCIA_QUEBRADA", self.conjunto["figures"][0], "figNum", "demo-f")

    def test_total_divergente(self):
        totais = self.conjunto["totals"]
        self.exigir_recusa("TOTAL_DIVERGENTE", totais, "parts", 5, 0, -4)
        self.exigir_recusa("TOTAL_DIVERGENTE", totais, "spares", 0)
        self.exigir_recusa("TOTAL_DIVERGENTE", totais, "figures", 0, None)
        self.exigir_recusa("TOTAL_DIVERGENTE", self.conjunto, "figures", None, [])

    def test_identificador_divergente(self):
        self.exigir_recusa("IDENTIFICADOR_DIVERGENTE", self.pacote, "catalogId", "0" * 64)
        self.exigir_recusa("IDENTIFICADOR_DIVERGENTE", self.conjunto, "name", "Torre")

    def test_sem_conjuntos(self):
        self.exigir_recusa("SEM_CONJUNTOS", self.pacote, "sets", [])

    def test_extremos_aceitos(self):
        self.conjunto["parts"][1]["quantity"] = 1_000_000
        self.conjunto["totals"]["parts"] = 1_000_001
        self.conjunto["figures"] = self.conjunto["totals"]["figures"] = None
        self.pacote["sets"][1].update(parts=[], figures=[], totals={"parts": 0, "spares": 0, "figures": 0})
        self.pacote["colors"].append({"id": -1, "name": "a" * 300, "namePt": "é", "rgb": "FFFFFF", "isTrans": True})
        self.pacote["generatedAt"] = "2026-12-31T23:59:59Z"

        self.aceitar()


@unittest.skipUnless(
    PACOTE_REAL.exists(),
    "dados/catalogo-v1.json não existe. Gere com: python tools/catalogo.py --entrada dados/brutos "
    "--saida dados/catalogo-v1.json --perfil minecraft-8",
)
class PacoteReal(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.conteudo = PACOTE_REAL.read_bytes()
        cls.pacote = catalogo.validar_pacote(cls.conteudo)

    def test_totais_iguais_aos_documentados(self):
        linhas = re.findall(
            r"^\| (\d+-\d) \| (\d+) \| \w+ \| ([\d.]+) \| (\d+) \| (\d+) \| ([\d.]+) \|$",
            (RAIZ / "docs/CATALOGO.md").read_text(encoding="utf-8"),
            re.MULTILINE,
        )
        documentados = {
            set_num: tuple(int(numero.replace(".", "")) for numero in numeros) for set_num, *numeros in linhas
        }
        obtidos = {
            conjunto["setNum"]: (
                conjunto["inventoryId"],
                conjunto["totals"]["parts"],
                conjunto["totals"]["spares"],
                conjunto["totals"]["figures"],
                conjunto["declaredParts"],
            )
            for conjunto in self.pacote["sets"]
        }

        self.assertEqual(len(documentados), 8)
        self.assertEqual(obtidos, documentados)

    def test_dez_resultados_da_referencia(self):
        referencia = json.loads((RAIZ / "docs/validacao/referencia.json").read_text(encoding="utf-8"))

        coincidentes, relatorio = conferir_referencia.conferir_casos(self.pacote, referencia)

        self.assertEqual(coincidentes, 10, "\n".join(relatorio))

    def test_listas_na_ordem_canonica(self):
        def em_ordem(registros: list[dict], *campos: str) -> bool:
            chaves = [tuple(registro[campo] for campo in campos) for registro in registros]
            return chaves == sorted(chaves)

        self.assertTrue(em_ordem(self.pacote["categories"], "id"))
        self.assertTrue(em_ordem(self.pacote["colors"], "id"))
        self.assertTrue(em_ordem(self.pacote["parts"], "partNum"))
        self.assertTrue(em_ordem(self.pacote["figures"], "figNum"))
        self.assertTrue(em_ordem(self.pacote["sets"], "setNum"))
        for conjunto in self.pacote["sets"]:
            self.assertTrue(em_ordem(conjunto["parts"], "partNum", "colorId", "isSpare"))
            self.assertTrue(em_ordem(conjunto["figures"], "figNum"))

    def test_nomes_em_portugues_sem_colisao(self):
        for secao in ("categories", "colors", "parts", "sets"):
            nomes = [registro["namePt"] for registro in self.pacote[secao] if "namePt" in registro]
            self.assertEqual(len(nomes), len(set(nomes)), secao)
        self.assertTrue(all("namePt" in cor for cor in self.pacote["colors"]))
        self.assertTrue(all("namePt" in conjunto for conjunto in self.pacote["sets"]))

    def test_nao_leva_imagens_nem_caminhos(self):
        self.assertNotIn(b"cdn.rebrickable", self.conteudo)
        self.assertNotRegex(self.conteudo, rb"\.(jpg|png|csv\")|[A-Za-z]:\\\\|/Users/")


if __name__ == "__main__":
    unittest.main()
