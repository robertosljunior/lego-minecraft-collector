"""Conferência independente em SQL, exercitada com os casos sintéticos do projeto."""

from __future__ import annotations

import contextlib
import copy
import io
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from apoio import RAIZ

import conferir_referencia

CASOS = json.loads((RAIZ / "docs/validacao/casos.json").read_text(encoding="utf-8"))
DEMONSTRACAO = json.loads((RAIZ / "app/src/main/assets/demonstracao.json").read_text(encoding="utf-8"))

TORRE_PARA_PONTE = {
    "available": ["DEMO-A"],
    "target": "DEMO-B",
    "required": 5,
    "matchedExact": 3,
    "missingExact": 2,
    "missingExactKeys": 1,
    "matchedAnyColor": 4,
    "missingAnyColor": 1,
    "requiredFigures": 2,
    "matchedFigures": 1,
}


def conjunto(set_num: str, pecas: list, figuras: list) -> dict:
    return {
        "setNum": set_num,
        "parts": [
            {"partNum": part_num, "colorId": cor_id, "quantity": quantidade, "isSpare": False}
            for part_num, cor_id, quantidade in pecas
        ],
        "figures": [{"figNum": fig_num, "quantity": quantidade} for fig_num, quantidade in figuras],
    }


class Calculo(unittest.TestCase):
    def test_casos_sinteticos(self):
        self.assertEqual(len(CASOS["cases"]), 10)
        for caso in CASOS["cases"]:
            with self.subTest(caso["id"]):
                pacote = {
                    "sets": [
                        conjunto("OFERTA", caso["availableParts"], caso["availableFigures"]),
                        conjunto("ALVO", caso["requiredParts"], caso["requiredFigures"]),
                    ]
                }
                obtido = conferir_referencia.calcular(conferir_referencia.carregar(pacote), ["OFERTA"], "ALVO")
                if "status" in caso["expected"]:
                    self.assertEqual(obtido["required"], 0)
                else:
                    self.assertEqual(obtido, caso["expected"])

    def test_sobressalentes_ficam_fora(self):
        # A torre tem um bloco azul sobressalente, que cobriria mais uma peça da ponte.
        conexao = conferir_referencia.carregar(DEMONSTRACAO)

        self.assertEqual(conferir_referencia.calcular(conexao, ["DEMO-A"], "DEMO-B")["matchedExact"], 3)

    def test_cada_copia_disponivel_conta(self):
        conexao = conferir_referencia.carregar(DEMONSTRACAO)

        uma = conferir_referencia.calcular(conexao, ["DEMO-B"], "DEMO-B")
        nenhuma = conferir_referencia.calcular(conexao, [], "DEMO-B")
        duas_torres = conferir_referencia.calcular(conexao, ["DEMO-A", "DEMO-A"], "DEMO-B")

        self.assertEqual((uma["missingExact"], nenhuma["missingExact"]), (0, 5))
        self.assertEqual((duas_torres["matchedAnyColor"], duas_torres["matchedFigures"]), (5, 2))


class Comando(unittest.TestCase):
    def setUp(self) -> None:
        temporaria = tempfile.TemporaryDirectory()
        self.addCleanup(temporaria.cleanup)
        self.pasta = Path(temporaria.name)
        self.pacote = copy.deepcopy(DEMONSTRACAO)
        self.pacote["sourceHashes"] = {"parts.csv.gz": "a" * 64}
        self.referencia = {
            "inventoryId": {"DEMO-A": 1, "DEMO-B": 2},
            "gzSha256": {"parts.csv.gz": "a" * 64},
            "cases": [dict(TORRE_PARA_PONTE)],
        }

    def executar(self) -> tuple[int, str]:
        for nome, conteudo in (("pacote", self.pacote), ("referencia", self.referencia)):
            (self.pasta / f"{nome}.json").write_text(json.dumps(conteudo), encoding="utf-8")
        saida = io.StringIO()
        with contextlib.redirect_stdout(saida), contextlib.redirect_stderr(saida):
            codigo = conferir_referencia.main(
                ["--pacote", str(self.pasta / "pacote.json"), "--referencia", str(self.pasta / "referencia.json")]
            )
        return codigo, saida.getvalue()

    def test_todos_os_casos_iguais(self):
        codigo, saida = self.executar()

        self.assertEqual(codigo, 0, saida)
        self.assertIn("mesmo hash da referência: 1 de 1", saida)
        self.assertIn("Casos coincidentes: 1 de 1", saida)

    def test_hash_ou_inventario_diferente_informa_sem_reprovar(self):
        self.referencia["gzSha256"] = {"parts.csv.gz": "b" * 64, "colors.csv.gz": "c" * 64}
        self.referencia["inventoryId"]["DEMO-A"] = 99

        codigo, saida = self.executar()

        self.assertEqual(codigo, 0, saida)
        self.assertIn("mesmo hash da referência: 0 de 2", saida)
        self.assertIn("parts.csv.gz: hash aaaaaaaaaaaa no pacote, bbbbbbbbbbbb na referência", saida)
        self.assertIn("colors.csv.gz: hash ausente no pacote", saida)
        self.assertIn("DEMO-A: inventário 1 no pacote, 99 na referência", saida)

    def test_qualquer_campo_diferente_reprova(self):
        for campo in TORRE_PARA_PONTE:
            if campo in ("available", "target"):
                continue
            with self.subTest(campo):
                self.referencia["cases"] = [TORRE_PARA_PONTE, {**TORRE_PARA_PONTE, campo: 77}]
                codigo, saida = self.executar()
                self.assertEqual(codigo, 1)
                self.assertIn(f"{campo} esperado 77, obtido {TORRE_PARA_PONTE[campo]}", saida)
                self.assertIn("Casos coincidentes: 1 de 2", saida)

    def test_conjunto_ausente_reprova(self):
        self.referencia["cases"].append({**TORRE_PARA_PONTE, "available": ["DEMO-C"]})

        codigo, saida = self.executar()

        self.assertEqual(codigo, 1)
        self.assertIn("o pacote não tem DEMO-C", saida)

    def test_referencia_sem_casos_reprova(self):
        self.referencia["cases"] = []

        self.assertEqual(self.executar()[0], 1)

    def test_linha_de_comando_isolada_escreve_em_utf8(self):
        self.executar()
        resultado = subprocess.run(
            [sys.executable, "-I", str(RAIZ / "tools/conferir_referencia.py")]
            + ["--pacote", "pacote.json", "--referencia", "referencia.json"],
            cwd=self.pasta,
            capture_output=True,
            encoding="utf-8",
            check=False,
        )

        self.assertEqual((resultado.returncode, resultado.stderr), (0, ""))
        self.assertIn("mesmo hash da referência: 1 de 1", resultado.stdout)

    def test_arquivo_ausente_ou_ilegivel(self):
        saida = io.StringIO()
        with contextlib.redirect_stderr(saida):
            codigo = conferir_referencia.main(["--pacote", str(self.pasta / "nao-existe.json")])

        self.assertEqual(codigo, 1)
        self.assertIn("não foi possível ler o pacote", saida.getvalue())


if __name__ == "__main__":
    unittest.main()
