"""Nomes em português: tabelas por código e regras de peças."""

from __future__ import annotations

import json
import re
import tempfile
import unittest
from collections import defaultdict
from pathlib import Path

from apoio import catalogo

TABELAS = json.loads(catalogo.ARQUIVO_DE_NOMES.read_text(encoding="utf-8"))


class ArquivoDeNomes(unittest.TestCase):
    def test_titulos_oficiais_dos_conjuntos(self):
        self.assertEqual(
            TABELAS["conjuntos"],
            {
                "21113-1": "A Caverna",
                "21128-1": "A Aldeia",
                "21133-1": "A Cabana da Bruxa",
                "21136-1": "O Monumento do Oceano",
                "21137-1": "A Caverna da Montanha",
                "21169-1": "A Primeira Aventura",
                "21188-1": "A Vila do Lhama",
                "21262-1": "A Fazenda do Moinho de Vento",
            },
        )

    def test_nomes_validos_e_unicos_em_cada_tabela(self):
        for tabela in ("conjuntos", "cores", "categorias"):
            nomes = list(TABELAS[tabela].values())
            self.assertEqual(len(nomes), len({nome.casefold() for nome in nomes}), tabela)
            for nome in nomes:
                self.assertTrue(catalogo.nome_valido(nome), nome)

    def test_cor_citada_na_documentacao(self):
        self.assertEqual(catalogo.Nomes.ler().cores[297], "Dourado pérola")

    def test_so_as_formas_basicas_dividem_a_mesma_traducao(self):
        por_traducao = defaultdict(set)
        for original, traducao in TABELAS["pecas"].items():
            por_traducao[traducao].add(original)

        self.assertEqual(
            {traducao: originais for traducao, originais in por_traducao.items() if len(originais) > 1},
            {
                "Placa redonda {m}": {"Plate Round {m}", "Plate Round {m} with Solid Stud"},
                "Peça lisa {m}": {"Tile {m}", "Tile {m} with Groove"},
            },
        )

    def test_traducoes_nao_misturam_ingles(self):
        ingles = re.compile(r"\b(with|without|brick|plate|tile|stud|pin|hole|round|special|clip|groove)\b", re.I)
        for traducao in TABELAS["pecas"].values():
            self.assertNotRegex(traducao, ingles)


class RegrasDePecas(unittest.TestCase):
    def setUp(self) -> None:
        self.nomes = catalogo.Nomes.ler()

    def test_vocabulario_da_documentacao(self):
        for original, traducao in {
            "Brick 2 x 4": "Bloco 2 × 4",
            "Brick 1 x 2 x 5": "Bloco 1 × 2 × 5",
            "Plate 1 x 1": "Placa 1 × 1",
            "Plate Round 1 x 1 with Solid Stud": "Placa redonda 1 × 1",
            "Plate Round 1 x 1 with Open Stud": "Placa redonda 1 × 1 com pino aberto",
            "Tile 1 x 2 with Groove": "Peça lisa 1 × 2",
            "Brick Sloped 30° 1 x 1 x 2/3 (Cheese Slope)": "Bloco inclinado 30° 1 × 1 × 2/3 (fatia de queijo)",
            "Bracket 1 x 2 - 2 x 2": "Suporte em L 1 × 2 - 2 × 2",
            "Technic Beam 1 x 9 Thick": "Viga Technic 1 × 9 grossa",
            "Technic Beam 1 x 3 Thin": "Viga Technic 1 × 3 fina",
            "Technic Axle 4": "Eixo Technic 4",
            "Technic Brick 1 x 2 [1 Pin Hole]": "Bloco Technic 1 × 2 com 1 furo",
            "Technic Brick 1 x 2 [2 Pin Holes]": "Bloco Technic 1 × 2 com 2 furos",
            "Technic Pin without Friction Ridges Lengthwise": "Pino Technic sem nervuras de atrito",
            "Brick Special 1 x 2 x 1 2/3 with 4 Studs on 1 Side": "Bloco especial 1 × 2 × 1 2/3 com 4 pinos em 1 lado",
        }.items():
            with self.subTest(original):
                self.assertEqual(self.nomes.traduzir_peca(original), traducao)

    def test_regra_precisa_casar_o_nome_inteiro(self):
        for original in (
            "Brick 2 x 4 with Bandeira Print",
            "Brick 2 x 4, Old Style",
            "Duplo Brick 2 x 4",
            "Brick 2",
            "Brick 2 x",
            "Brick 2 X 4",
            "brick 2 x 4",
            "Brick 2 x 4 ",
            "Technic Axle 5.5",
            "",
        ):
            with self.subTest(original):
                self.assertIsNone(self.nomes.traduzir_peca(original))

    def test_colisao_fica_com_a_forma_mais_simples(self):
        self.assertEqual(
            self.nomes.traduzir_pecas(
                {
                    "A": "Tile 1 x 2 with Groove",
                    "B": "Tile 1 x 2",
                    "C": "Tile 1 x 4 with Groove",
                    "D": "Plate Round 1 x 1 with Solid Stud",
                    "E": "Plate Round 1 x 1 with Open Stud",
                    "F": "Plate Round 1 x 1",
                }
            ),
            {
                "B": "Peça lisa 1 × 2",
                "C": "Peça lisa 1 × 4",
                "E": "Placa redonda 1 × 1 com pino aberto",
                "F": "Placa redonda 1 × 1",
            },
        )

    def test_empate_na_forma_mais_simples_mantem_todos_os_originais(self):
        originais = {"A": "Brick 2 x 2", "B": "Brick 2 x 2", "C": "Brick 2 x 3"}

        self.assertEqual(self.nomes.traduzir_pecas(originais), {"C": "Bloco 2 × 3"})

    def test_combinacoes_de_variantes_nunca_repetem_nome(self):
        medidas = ("1 x 1", "1 x 2", "2 x 2 x 2/3")
        originais = {}
        for regra in TABELAS["pecas"]:
            for medida in medidas:
                for numero in ("2", "12"):
                    nome = regra.replace("{m}", medida).replace("{n}", numero)
                    originais.setdefault(nome, f"p{len(originais)}")

        traducoes = self.nomes.traduzir_pecas({codigo: nome for nome, codigo in originais.items()})

        self.assertGreater(len(traducoes), 200)
        self.assertEqual(len(traducoes), len(set(traducoes.values())))

    def test_arquivo_de_nomes_fora_do_formato(self):
        vazio = {"conjuntos": {}, "cores": {}, "categorias": {}, "pecas": {}}
        for nome, conteudo in {
            "marcador esquecido": {**vazio, "pecas": {"Brick {m}": "Bloco"}},
            "marcador trocado": {**vazio, "pecas": {"Technic Axle {n}": "Eixo Technic {m}"}},
            "cor sem número": {**vazio, "cores": {"azul": "Azul"}},
            "tabela ausente": {"conjuntos": {}},
            "lista": [],
        }.items():
            with self.subTest(nome), tempfile.TemporaryDirectory() as pasta:
                caminho = Path(pasta) / "nomes.json"
                caminho.write_text(json.dumps(conteudo), encoding="utf-8")
                with self.assertRaisesRegex(catalogo.ErroDeCatalogo, "nomes.json: o arquivo de nomes está fora"):
                    catalogo.Nomes.ler(caminho)


if __name__ == "__main__":
    unittest.main()
