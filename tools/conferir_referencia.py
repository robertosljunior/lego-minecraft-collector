"""Confere o pacote de catálogo com os resultados de docs/validacao/referencia.json.

    python tools/conferir_referencia.py

A conferência é independente do conversor e do motor: carrega o pacote em um SQLite em memória, soma e compara. Termina
com código zero apenas se todos os casos coincidirem. Diferença no hash de uma fonte é informada, sem reprovar.
"""

from __future__ import annotations

import argparse
import json
import sqlite3
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]

# Cada linha de `copia` é um exemplar disponível, então o mesmo conjunto pode aparecer mais de uma vez.
TABELAS = """
CREATE TABLE peca (conjunto TEXT, codigo TEXT, cor INTEGER, unidades INTEGER);
CREATE TABLE figura (conjunto TEXT, codigo TEXT, unidades INTEGER);
CREATE TABLE copia (conjunto TEXT);
"""

# As colunas do resultado têm os nomes dos campos da referência.
CONSULTA = """
WITH
oferta AS (
    SELECT codigo, cor, SUM(unidades) AS total FROM copia JOIN peca USING (conjunto) GROUP BY codigo, cor
),
demanda AS (
    SELECT codigo, cor, SUM(unidades) AS total FROM peca WHERE conjunto = :alvo GROUP BY codigo, cor
),
na_cor_exata AS (
    SELECT demanda.total AS pedidas, MIN(demanda.total, COALESCE(oferta.total, 0)) AS atendidas
    FROM demanda LEFT JOIN oferta USING (codigo, cor)
),
oferta_sem_cor AS (SELECT codigo, SUM(total) AS total FROM oferta GROUP BY codigo),
demanda_sem_cor AS (SELECT codigo, SUM(total) AS total FROM demanda GROUP BY codigo),
em_qualquer_cor AS (
    SELECT demanda_sem_cor.total AS pedidas, MIN(demanda_sem_cor.total, COALESCE(oferta_sem_cor.total, 0)) AS atendidas
    FROM demanda_sem_cor LEFT JOIN oferta_sem_cor USING (codigo)
),
oferta_de_figuras AS (
    SELECT codigo, SUM(unidades) AS total FROM copia JOIN figura USING (conjunto) GROUP BY codigo
),
demanda_de_figuras AS (
    SELECT codigo, SUM(unidades) AS total FROM figura WHERE conjunto = :alvo GROUP BY codigo
),
figuras AS (
    SELECT demanda_de_figuras.total AS pedidas,
           MIN(demanda_de_figuras.total, COALESCE(oferta_de_figuras.total, 0)) AS atendidas
    FROM demanda_de_figuras LEFT JOIN oferta_de_figuras USING (codigo)
)
SELECT
    (SELECT COALESCE(SUM(pedidas), 0) FROM na_cor_exata) AS required,
    (SELECT COALESCE(SUM(atendidas), 0) FROM na_cor_exata) AS matchedExact,
    (SELECT COALESCE(SUM(pedidas - atendidas), 0) FROM na_cor_exata) AS missingExact,
    (SELECT COUNT(*) FROM na_cor_exata WHERE atendidas < pedidas) AS missingExactKeys,
    (SELECT COALESCE(SUM(atendidas), 0) FROM em_qualquer_cor) AS matchedAnyColor,
    (SELECT COALESCE(SUM(pedidas - atendidas), 0) FROM em_qualquer_cor) AS missingAnyColor,
    (SELECT COALESCE(SUM(pedidas), 0) FROM figuras) AS requiredFigures,
    (SELECT COALESCE(SUM(atendidas), 0) FROM figuras) AS matchedFigures
"""


def carregar(pacote: dict) -> sqlite3.Connection:
    """Guarda peças diretas e figuras. Sobressalentes ficam fora da oferta e da demanda."""
    conexao = sqlite3.connect(":memory:")
    conexao.row_factory = sqlite3.Row
    conexao.executescript(TABELAS)
    for conjunto in pacote["sets"]:
        conexao.executemany(
            "INSERT INTO peca VALUES (?, ?, ?, ?)",
            [
                (conjunto["setNum"], item["partNum"], item["colorId"], item["quantity"])
                for item in conjunto["parts"]
                if not item["isSpare"]
            ],
        )
        conexao.executemany(
            "INSERT INTO figura VALUES (?, ?, ?)",
            [(conjunto["setNum"], figura["figNum"], figura["quantity"]) for figura in conjunto["figures"] or []],
        )
    return conexao


def calcular(conexao: sqlite3.Connection, disponiveis: list[str], alvo: str) -> dict[str, int]:
    conexao.execute("DELETE FROM copia")
    conexao.executemany("INSERT INTO copia VALUES (?)", [(conjunto,) for conjunto in disponiveis])
    return dict(conexao.execute(CONSULTA, {"alvo": alvo}).fetchone())


def conferir_casos(pacote: dict, referencia: dict) -> tuple[int, list[str]]:
    """Devolve quantos casos coincidem e uma linha de relatório para cada um."""
    conexao = carregar(pacote)
    presentes = {conjunto["setNum"] for conjunto in pacote["sets"]}
    coincidentes = 0
    relatorio = []
    for caso in referencia["cases"]:
        titulo = f"{caso['target']} com {' + '.join(caso['available'])}"
        ausentes = sorted({caso["target"], *caso["available"]} - presentes)
        if ausentes:
            relatorio.append(f"DIFERENTE  {titulo}: o pacote não tem {', '.join(ausentes)}")
            continue
        obtido = calcular(conexao, caso["available"], caso["target"])
        diferencas = [
            f"{campo} esperado {caso.get(campo)}, obtido {valor}"
            for campo, valor in obtido.items()
            if caso.get(campo) != valor
        ]
        if diferencas:
            relatorio.append(f"DIFERENTE  {titulo}: {'; '.join(diferencas)}")
            continue
        coincidentes += 1
        relatorio.append(
            f"igual      {titulo}: {obtido['matchedExact']} de {obtido['required']} exatas, "
            f"{obtido['missingExactKeys']} chaves em falta, {obtido['matchedAnyColor']} em qualquer cor, "
            f"{obtido['matchedFigures']} de {obtido['requiredFigures']} figuras"
        )
    return coincidentes, relatorio


def comparar_procedencia(pacote: dict, referencia: dict) -> list[str]:
    """Diz se o pacote veio dos mesmos arquivos e inventários. Uma diferença aqui é informação, não reprovação."""
    relatorio = []
    hashes = pacote["sourceHashes"]
    esperados = referencia["gzSha256"]
    iguais = [arquivo for arquivo in esperados if hashes.get(arquivo) == esperados[arquivo]]
    relatorio.append(f"Fontes com o mesmo hash da referência: {len(iguais)} de {len(esperados)}")
    for arquivo in sorted(set(esperados) - set(iguais)):
        obtido = hashes.get(arquivo, "ausente")
        relatorio.append(f"  {arquivo}: hash {obtido[:12]} no pacote, {esperados[arquivo][:12]} na referência")
    inventarios = {conjunto["setNum"]: conjunto["inventoryId"] for conjunto in pacote["sets"]}
    for conjunto, inventario in referencia["inventoryId"].items():
        if inventarios.get(conjunto, inventario) != inventario:
            relatorio.append(
                f"  {conjunto}: inventário {inventarios[conjunto]} no pacote, {inventario} na referência. "
                "A comparação usa outra revisão."
            )
    return relatorio


def main(argumentos: list[str] | None = None) -> int:
    analisador = argparse.ArgumentParser(description="Confere o pacote de catálogo com a referência.")
    analisador.add_argument("--pacote", type=Path, default=RAIZ / "dados" / "catalogo-v1.json", metavar="ARQUIVO")
    analisador.add_argument(
        "--referencia", type=Path, default=RAIZ / "docs" / "validacao" / "referencia.json", metavar="ARQUIVO"
    )
    opcoes = analisador.parse_args(argumentos)
    try:
        pacote = json.loads(opcoes.pacote.read_text(encoding="utf-8"))
        referencia = json.loads(opcoes.referencia.read_text(encoding="utf-8"))
        procedencia = comparar_procedencia(pacote, referencia)
        coincidentes, relatorio = conferir_casos(pacote, referencia)
    except (OSError, ValueError, KeyError, TypeError) as erro:
        print(f"Erro: não foi possível ler o pacote ou a referência. {erro!r}", file=sys.stderr)
        return 1
    print("\n".join([*procedencia, *relatorio]))
    total = len(referencia["cases"])
    print(f"Casos coincidentes: {coincidentes} de {total}")
    return 0 if total and coincidentes == total else 1


if __name__ == "__main__":
    for saida in (sys.stdout, sys.stderr):
        saida.reconfigure(encoding="utf-8", errors="replace")
    sys.exit(main())
