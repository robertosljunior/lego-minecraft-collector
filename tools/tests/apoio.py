"""Fonte sintética dos testes: dez CSV mínimos e coerentes, gravados em pasta temporária."""

from __future__ import annotations

import csv
import gzip
import io
import sys
import tempfile
import unittest
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RAIZ / "tools"))

import catalogo  # noqa: E402

# 2026-12-30T00:00:00Z
INSTANTE = 1_798_588_800
UM_DIA = 86_400

FOTO = "https://exemplo.invalid/foto.jpg"

# Cabeçalhos com as mesmas colunas da fonte real, inclusive as que o conversor ignora.
TABELAS = {
    "sets": '''
        set_num,name,year,theme_id,num_parts,img_url
        TESTE-1,"Torre, com ""ponte""",2024,900,12,https://exemplo.invalid/foto.jpg
        TESTE-2,Casa pequena,2025,901,3,
        PACOTE-1,Torre e casa,2025,900,15,
    ''',
    "themes": '''
        id,name,parent_id
        900,Tema de teste,
        901,Subtema,900
    ''',
    "inventories": '''
        id,version,set_num
        10,1,TESTE-1
        20,1,TESTE-2
        30,1,PACOTE-1
    ''',
    "inventory_sets": '''
        inventory_id,set_num,quantity
        30,TESTE-1,1
        30,TESTE-2,2
    ''',
    "inventory_parts": '''
        inventory_id,part_num,color_id,quantity,is_spare,img_url
        10,3068bpr0001,0,1,False,
        10,3001,4,3,False,https://exemplo.invalid/foto.jpg
        20,3020,0,2,False,
        10,3001,4,1,True,
        10,3068b,-1,2,False,
        10,3001,4,2,False,
        10,003001,0,1,False,
        20,3001,47,1,False,
    ''',
    "inventory_minifigs": '''
        inventory_id,fig_num,quantity
        10,fig-900001,2
    ''',
    "parts": '''
        part_num,name,part_cat_id,part_material
        003001,"Brick 2 x 4, Old Style",11,Plastic
        3001,Brick 2 x 4,11,Plastic
        3020,Plate 2 x 4,14,
        3068b,Tile 2 x 2 with Groove,19,Plastic
        3068bpr0001,"Tile 2 x 2 with ""Map"" Print",19,Plastic
    ''',
    "part_categories": '''
        id,name
        11,Bricks
        14,Plates
        19,Tiles
    ''',
    "colors": '''
        id,name,rgb,is_trans,num_parts,num_sets,y1,y2
        -1,[Unknown],0033b2,False,1,1,2000,2000
        0,Black,05131D,False,1,1,1957,2027
        4,Red,C91A09,False,1,1,1949,2027
        47,Trans-Clear,FCFCFC,True,1,1,1949,2027
    ''',
    "minifigs": '''
        fig_num,name,num_parts,img_url
        fig-900001,"Guarda, de capa",4,https://exemplo.invalid/foto.jpg
    ''',
}


class FonteSintetica:
    """Linhas por arquivo, com o cabeçalho na primeira. O teste muda só o que interessa e grava."""

    def __init__(self) -> None:
        self.linhas = {
            nome: list(csv.reader(linha.strip() for linha in texto.strip().splitlines()))
            for nome, texto in TABELAS.items()
        }
        self.instantes = dict.fromkeys(TABELAS, INSTANTE)

    def incluir(self, nome: str, *linhas: str) -> None:
        """Acrescenta linhas já em CSV. As colunas finais omitidas ficam vazias."""
        largura = len(self.linhas[nome][0])
        self.linhas[nome] += [campos + [""] * (largura - len(campos)) for campos in csv.reader(linhas)]

    def alterar(self, nome: str, identidade: str, coluna: str, valor: str) -> None:
        """Muda uma coluna de todas as linhas cujo primeiro campo é `identidade`."""
        posicao = self.linhas[nome][0].index(coluna)
        alteradas = [campos for campos in self.linhas[nome][1:] if campos[0] == identidade]
        if not alteradas:
            raise KeyError(identidade)
        for campos in alteradas:
            campos[posicao] = valor

    def remover(self, nome: str, identidade: str) -> None:
        cabecalho, *dados = self.linhas[nome]
        self.linhas[nome] = [cabecalho, *(campos for campos in dados if campos[0] != identidade)]

    def remover_coluna(self, nome: str, coluna: str) -> None:
        posicao = self.linhas[nome][0].index(coluna)
        for campos in self.linhas[nome]:
            del campos[posicao]

    def gravar(self, pasta: Path) -> None:
        for nome, linhas in self.linhas.items():
            texto = io.StringIO(newline="")
            csv.writer(texto).writerows(linhas)
            gravar_gzip(pasta / f"{nome}.csv.gz", texto.getvalue(), self.instantes[nome])


def gravar_gzip(caminho: Path, texto: str, instante: int = INSTANTE) -> None:
    caminho.write_bytes(gzip.compress(texto.encode("utf-8"), mtime=instante))


class TesteComFonte(unittest.TestCase):
    def setUp(self) -> None:
        temporaria = tempfile.TemporaryDirectory()
        self.addCleanup(temporaria.cleanup)
        self.pasta = Path(temporaria.name)
        self.fonte = FonteSintetica()

    def converter(self, *conjuntos: str, limites: catalogo.Limites = catalogo.Limites(), **opcoes) -> dict:
        """Grava a fonte sintética e devolve o pacote. Sem conjuntos, usa só TESTE-1."""
        self.fonte.gravar(self.pasta)
        return self.converter_pasta(*conjuntos, limites=limites, **opcoes)

    def converter_pasta(self, *conjuntos: str, limites: catalogo.Limites = catalogo.Limites(), **opcoes) -> dict:
        fonte = catalogo.Fonte(self.pasta, limites)
        pacote, self.fichas = catalogo.converter(fonte, catalogo.Nomes.ler(), conjuntos or ("TESTE-1",), **opcoes)
        return pacote

    def recusar(self, *trechos: str, conjuntos: tuple[str, ...] = (), **opcoes) -> str:
        """Exige a recusa e confere que a mensagem cita cada trecho."""
        with self.assertRaises(catalogo.ErroDeCatalogo) as recusa:
            self.converter(*conjuntos, **opcoes)
        mensagem = str(recusa.exception)
        for trecho in trechos:
            self.assertIn(trecho, mensagem)
        return mensagem


def conjunto(pacote: dict, set_num: str = "TESTE-1") -> dict:
    return next(registro for registro in pacote["sets"] if registro["setNum"] == set_num)


def itens(pacote: dict, set_num: str = "TESTE-1") -> list[tuple[str, int, bool, int]]:
    return [
        (item["partNum"], item["colorId"], item["isSpare"], item["quantity"])
        for item in conjunto(pacote, set_num)["parts"]
    ]
