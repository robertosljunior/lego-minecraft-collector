"""Prepara o pacote de catálogo do aplicativo a partir dos CSV públicos do Rebrickable.

    python tools/catalogo.py --entrada dados/brutos --saida dados/catalogo-v1.json --perfil minecraft-8

As regras de conversão estão em docs/CATALOGO.md e o formato do pacote em docs/CONTRATOS.md. Usa só a biblioteca
padrão e não importa módulos vizinhos, então também funciona com python -I. Requer Python 3.11 ou mais recente.
"""

from __future__ import annotations

import argparse
import csv
import errno
import gzip
import hashlib
import io
import json
import os
import re
import sys
import tempfile
import time
import unicodedata
import zlib
from collections import Counter, defaultdict
from collections.abc import Callable, Collection, Iterable, Iterator
from contextlib import contextmanager
from dataclasses import dataclass, field
from datetime import date, datetime, timezone
from pathlib import Path

ESQUEMA = 1
POLITICA = "DIRECT_PARTS_FIGURES_SEPARATE_V1"
FONTE = "https://rebrickable.com/downloads/"

MAX_BYTES_DO_PACOTE = 10 * 1024 * 1024
MAX_VALORES_DO_PACOTE = 1_000_000
MAX_ARQUIVOS_DE_ORIGEM = 100
MAX_QUANTIDADE = 1_000_000
MAX_CARACTERES_DO_NOME = 300
# O aplicativo guarda cor, categoria, tema e ano em 32 bits. O mesmo teto serve para os demais números.
MAX_INTEIRO = 2**31 - 1
MIN_INTEIRO = -(2**31)

CODIGO = re.compile(r"[A-Za-z0-9._-]{1,64}")
INTEIRO = re.compile(r"-?[0-9]{1,18}")
RGB = re.compile(r"[0-9A-F]{6}")
SHA256 = re.compile(r"[0-9a-f]{64}")
TEXTO_JSON = re.compile(rb'"(?:[^"\\]++|\\.)*+"', re.DOTALL)

# Colunas usadas de cada arquivo da fonte. A primeira é a que liga o arquivo ao recorte.
COLUNAS = {
    "sets.csv.gz": ("set_num", "name", "year", "theme_id", "num_parts"),
    "themes.csv.gz": ("id",),
    "inventories.csv.gz": ("set_num", "version", "id"),
    "inventory_sets.csv.gz": ("inventory_id", "set_num"),
    "inventory_parts.csv.gz": ("inventory_id", "part_num", "color_id", "quantity", "is_spare"),
    "inventory_minifigs.csv.gz": ("inventory_id", "fig_num", "quantity"),
    "parts.csv.gz": ("part_num", "name", "part_cat_id"),
    "part_categories.csv.gz": ("id", "name"),
    "colors.csv.gz": ("id", "name", "rgb", "is_trans"),
    "minifigs.csv.gz": ("fig_num", "name"),
}

ARQUIVO_DE_NOMES = Path(__file__).resolve().parent / "nomes_pt_br.json"

# Conjuntos Minecraft oficiais classificados em outros temas pelo Rebrickable.
# 576 é LEGO Ideas/CUUSOO inteiro e NÃO deve ser tratado como tema Minecraft.
MINECRAFT_FORA_DO_TEMA = {
    "21102-1",  # CUUSOO: o primeiro Micro World
    "41612-1", "40624-1", "40625-1", "40625-2", "40626-1",  # BrickHeadz e edição assinada
    "5004192-1",  # coleção dos quatro Micro Worlds (mesmo se mudar de tema)
}



@dataclass(frozen=True)
class Perfil:
    conjuntos: tuple[str, ...]
    versao: int


PERFIS = {
    "minecraft-8": Perfil(
        conjuntos=("21113-1", "21128-1", "21133-1", "21136-1", "21137-1", "21169-1", "21188-1", "21262-1"),
        versao=1,
    ),
}


class ErroDeCatalogo(Exception):
    """Problema esperado, com mensagem para quem usa a ferramenta. Cada detalhe ocupa uma linha."""

    def __init__(self, mensagem: str, detalhes: Iterable[str] = ()) -> None:
        super().__init__("\n".join([mensagem, *(f"  {detalhe}" for detalhe in detalhes)]))


class LinhaRejeitada(ErroDeCatalogo):
    """Uma linha da fonte tem valor inválido ou cita algo que não existe."""


class Conflito(ErroDeCatalogo):
    """A fonte define a mesma identidade de duas formas."""


class PacoteInvalido(ErroDeCatalogo):
    """O pacote não segue o contrato. `codigo` usa a nomenclatura de docs/CONTRATOS.md."""

    def __init__(self, codigo: str, mensagem: str) -> None:
        super().__init__(f"{codigo}: {mensagem}")
        self.codigo = codigo


# Textos, datas e JSON


def milhar(numero: int) -> str:
    return f"{numero:,}".replace(",", ".")


def enumerar(itens: Iterable[object]) -> str:
    *anteriores, ultimo = map(str, itens)
    return f"{', '.join(anteriores)} e {ultimo}" if anteriores else ultimo


def motivo(erro: OSError) -> str:
    if isinstance(erro, FileNotFoundError):
        return "O caminho não existe."
    if isinstance(erro, PermissionError):
        return "Falta permissão ou o arquivo está aberto em outro programa."
    if erro.errno == errno.ENOSPC:
        return "Não há espaço em disco."
    return f"Resposta do sistema: {erro}"


def limpar_nome(texto: str) -> str:
    """Junta espaços e retira caracteres invisíveis de formatação, que aparecem em alguns nomes da fonte."""
    visivel = "".join(letra for letra in texto if unicodedata.category(letra) != "Cf")
    return " ".join(visivel.split())


def nome_valido(texto: str) -> bool:
    # Cc são os caracteres de controle. Cs é metade de um par substituto, que não existe em UTF-8.
    return (
        1 <= len(texto) <= MAX_CARACTERES_DO_NOME
        and texto == texto.strip()
        and not any(unicodedata.category(letra) in ("Cc", "Cs") for letra in texto)
    )


def data_valida(texto: str) -> bool:
    try:
        return date.fromisoformat(texto).isoformat() == texto
    except ValueError:
        return False


def instante_valido(texto: str) -> bool:
    try:
        return datetime.strptime(texto, "%Y-%m-%dT%H:%M:%SZ").strftime("%Y-%m-%dT%H:%M:%SZ") == texto
    except ValueError:
        return False


def ler_json(texto: str) -> object:
    """Leitura estrita: recusa campo repetido e NaN, que o Python aceitaria em silêncio. Falha com ValueError."""

    def sem_repeticao(pares: list[tuple[str, object]]) -> dict[str, object]:
        vezes = Counter(campo for campo, _ in pares)
        if len(vezes) != len(pares):
            raise ValueError(f"Campo repetido: {vezes.most_common(1)[0][0]}.")
        return dict(pares)

    def recusar(constante: str) -> None:
        raise ValueError(f"{constante} não é um número aceito.")

    try:
        return json.loads(texto, object_pairs_hook=sem_repeticao, parse_constant=recusar)
    except json.JSONDecodeError as erro:
        raise ValueError(f"JSON inválido na linha {erro.lineno}, coluna {erro.colno}.") from erro
    except RecursionError as erro:
        raise ValueError("JSON com níveis demais.") from erro


# Leitura da fonte


@dataclass(frozen=True)
class Limites:
    """Teto por arquivo, mais de três vezes o maior arquivo da fonte em 2026."""

    bytes_descompactados: int = 512 * 1024 * 1024
    linhas: int = 5_000_000


@dataclass(frozen=True)
class Linha:
    """Campos usados de uma linha da fonte, com a posição para o diagnóstico."""

    arquivo: str
    numero: int
    campos: dict[str, str]

    def __getitem__(self, coluna: str) -> str:
        return self.campos[coluna]

    def rejeitar(self, problema: str) -> LinhaRejeitada:
        return LinhaRejeitada(f"{self.arquivo}, linha {self.numero}: {problema}")

    def codigo(self, coluna: str) -> str:
        texto = self.campos[coluna]
        if not CODIGO.fullmatch(texto):
            raise self.rejeitar(f"{coluna} tem um código inválido, {texto!r}.")
        return texto

    def inteiro(self, coluna: str, minimo: int = 0, maximo: int = MAX_INTEIRO) -> int:
        texto = self.campos[coluna]
        if not INTEIRO.fullmatch(texto) or not minimo <= int(texto) <= maximo:
            faixa = f"{milhar(minimo)} a {milhar(maximo)}"
            raise self.rejeitar(f"{coluna} deveria ser um inteiro de {faixa}, mas é {texto!r}.")
        return int(texto)

    def booleano(self, coluna: str) -> bool:
        texto = self.campos[coluna]
        if texto not in ("True", "False"):
            raise self.rejeitar(f"{coluna} deveria ser True ou False, mas é {texto!r}.")
        return texto == "True"

    def rgb(self, coluna: str) -> str:
        texto = self.campos[coluna].upper()
        if not RGB.fullmatch(texto):
            raise self.rejeitar(f"{coluna} deveria ter seis dígitos hexadecimais, mas é {texto!r}.")
        return texto

    def nome(self, coluna: str) -> str:
        texto = limpar_nome(self.campos[coluna])
        if not nome_valido(texto):
            faixa = f"1 a {MAX_CARACTERES_DO_NOME} caracteres visíveis"
            raise self.rejeitar(f"{coluna} deveria ter de {faixa}, mas é {texto[:80]!r}.")
        return texto


class ConteudoLimitado(io.RawIOBase):
    """Repassa o conteúdo descompactado e interrompe a leitura assim que ele passa do limite."""

    def __init__(self, origem: gzip.GzipFile, limite: int) -> None:
        super().__init__()
        self._origem = origem
        self._limite = limite
        self._lidos = 0

    def readable(self) -> bool:
        return True

    def readinto(self, destino: memoryview) -> int:
        lidos = self._origem.readinto(destino)
        self._lidos += lidos
        if self._lidos > self._limite:
            raise ErroDeCatalogo(f"passa do limite de {milhar(self._limite)} bytes descompactados.")
        return lidos


class Fonte:
    """Pasta com os arquivos da fonte. Guarda o SHA-256 e a data gzip de cada um que for lido."""

    def __init__(self, pasta: Path, limites: Limites = Limites()) -> None:
        ausentes = [arquivo for arquivo in COLUNAS if not (pasta / arquivo).is_file()]
        if ausentes:
            raise ErroDeCatalogo(f"faltam arquivos em {pasta}. Eles vêm de {FONTE}", ausentes)
        self._pasta = pasta
        self._limites = limites
        self._instantes: list[int] = []
        self.hashes: dict[str, str] = {}

    def selecionar(
        self, arquivo: str, procurados: Collection[str] | None,
        *, colunas: tuple[str, ...] | None = None,
    ) -> list[Linha]:
        """Percorre o arquivo inteiro uma vez e guarda só as linhas do recorte."""
        try:
            with open(self._pasta / arquivo, "rb") as compactado:
                self.hashes[arquivo] = hashlib.file_digest(compactado, "sha256").hexdigest()
                compactado.seek(0)
                with gzip.GzipFile(fileobj=compactado, mode="rb") as descompactado:
                    linhas = self._filtrar(arquivo, descompactado, procurados, colunas)
                    self._instantes.append(int(descompactado.mtime or 0))
                    return linhas
        except LinhaRejeitada:
            raise
        except ErroDeCatalogo as erro:
            raise ErroDeCatalogo(f"{arquivo}: {erro}") from erro
        except (EOFError, zlib.error, gzip.BadGzipFile) as erro:
            raise ErroDeCatalogo(f"{arquivo}: gzip truncado ou corrompido. Baixe o arquivo novamente.") from erro
        except UnicodeDecodeError as erro:
            raise ErroDeCatalogo(f"{arquivo}: o conteúdo não está em UTF-8.") from erro
        except OSError as erro:
            raise ErroDeCatalogo(f"{arquivo}: não foi possível ler. {motivo(erro)}") from erro

    def _filtrar(
        self, arquivo: str, descompactado: gzip.GzipFile, procurados: Collection[str] | None,
        colunas: tuple[str, ...] | None = None,
    ) -> list[Linha]:
        limitado = io.BufferedReader(ConteudoLimitado(descompactado, self._limites.bytes_descompactados), 1024 * 1024)
        # utf-8-sig aceita também um arquivo regravado por planilha, que ganha BOM.
        leitor = csv.reader(io.TextIOWrapper(limitado, encoding="utf-8-sig", newline=""), strict=True)
        colunas = colunas or COLUNAS[arquivo]
        selecionadas = []
        try:
            cabecalho = next(leitor, [])
            ausentes = [coluna for coluna in colunas if cabecalho.count(coluna) != 1]
            if ausentes:
                raise ErroDeCatalogo(f"coluna ausente ou repetida no cabeçalho: {enumerar(ausentes)}.")
            posicoes = [cabecalho.index(coluna) for coluna in colunas]
            for campos in leitor:
                if leitor.line_num > self._limites.linhas:
                    raise ErroDeCatalogo(f"passa do limite de {milhar(self._limites.linhas)} linhas.")
                if len(campos) != len(cabecalho):
                    if not campos:
                        continue
                    raise Linha(arquivo, leitor.line_num, {}).rejeitar(
                        f"tem {len(campos)} campos, mas o cabeçalho tem {len(cabecalho)}."
                    )
                if procurados is None or campos[posicoes[0]] in procurados:
                    usados = {coluna: campos[posicao] for coluna, posicao in zip(colunas, posicoes)}
                    selecionadas.append(Linha(arquivo, leitor.line_num, usados))
        except csv.Error as erro:
            raise Linha(arquivo, leitor.line_num, {}).rejeitar("não é um CSV válido.") from erro
        return selecionadas

    def data_mais_recente(self) -> str:
        instante = max(self._instantes, default=0)
        if not instante:
            raise ErroDeCatalogo("os arquivos não trazem a data da fonte. Informe com --data-fonte AAAA-MM-DD.")
        return datetime.fromtimestamp(instante, timezone.utc).date().isoformat()


class Cadastro:
    """Registros citados pelo recorte em um arquivo auxiliar, por identidade."""

    def __init__(
        self,
        fonte: Fonte,
        arquivo: str,
        descricao: str,
        citados: Iterable[object],
        interpretar: Callable[[Linha], dict],
    ) -> None:
        """`interpretar` devolve o registro com a identidade no primeiro campo."""
        self._arquivo = arquivo
        self._descricao = descricao
        self._conflitantes: set[object] = set()
        self.registros: dict[object, dict] = {}
        self.linhas: dict[object, Linha] = {}
        for linha in fonte.selecionar(arquivo, {str(citado) for citado in citados}):
            registro = interpretar(linha)
            identidade = next(iter(registro.values()))
            if self.registros.setdefault(identidade, registro) != registro:
                self._conflitantes.add(identidade)
            self.linhas.setdefault(identidade, linha)

    def buscar(self, identidade: object, linha: Linha) -> dict:
        """Devolve o registro citado por `linha`."""
        if identidade not in self.registros:
            raise linha.rejeitar(f"{self._descricao} {identidade} não existe em {self._arquivo}.")
        if identidade in self._conflitantes:
            raise Conflito(f"{self._arquivo}: {self._descricao} {identidade} tem duas definições diferentes.")
        return self.registros[identidade]


# Nomes em português


class Nomes:
    """Nomes escritos por este projeto: conjuntos, cores e categorias por código, peças por regra.

    Em uma regra, `{m}` é uma medida como `1 x 2 x 2/3` e `{n}` é um número inteiro. Ela só vale quando casa o nome
    inteiro, e a tradução repete os valores na mesma ordem.
    """

    _MARCADOR = re.compile(r"(\{[mn]\})")
    _LADO = r"[0-9]+(?:/[0-9]+| [0-9]+/[0-9]+)?"
    _PADROES = {"{m}": rf"({_LADO}(?: x {_LADO})+)", "{n}": r"([0-9]+)"}

    def __init__(self, conteudo: dict[str, dict[str, str]]) -> None:
        self.conjuntos = conteudo["conjuntos"]
        self.cores = {int(codigo): nome for codigo, nome in conteudo["cores"].items()}
        self.categorias = {int(codigo): nome for codigo, nome in conteudo["categorias"].items()}
        self._regras = [self._compilar(original, traducao) for original, traducao in conteudo["pecas"].items()]

    @classmethod
    def ler(cls, caminho: Path = ARQUIVO_DE_NOMES) -> Nomes:
        try:
            return cls(ler_json(caminho.read_text(encoding="utf-8")))
        except OSError as erro:
            raise ErroDeCatalogo(f"{caminho.name}: não foi possível ler. {motivo(erro)}") from erro
        except (ValueError, KeyError, TypeError, AttributeError) as erro:
            raise ErroDeCatalogo(f"{caminho.name}: o arquivo de nomes está fora do formato. {erro}") from erro

    @classmethod
    def _compilar(cls, original: str, traducao: str) -> tuple[re.Pattern[str], list[str]]:
        partes = cls._MARCADOR.split(original)
        partes_traduzidas = cls._MARCADOR.split(traducao)
        if partes[1::2] != partes_traduzidas[1::2]:
            raise ValueError(f"A regra {original!r} e a tradução têm marcadores diferentes.")
        padrao = "".join(cls._PADROES.get(parte, re.escape(parte)) for parte in partes)
        return re.compile(padrao), partes_traduzidas[0::2]

    def traduzir_peca(self, nome: str) -> str | None:
        for padrao, trechos in self._regras:
            casamento = padrao.fullmatch(nome)
            if casamento:
                valores = [valor.replace(" x ", " × ") for valor in casamento.groups()]
                return trechos[0] + "".join(valor + trecho for valor, trecho in zip(valores, trechos[1:]))
        return None

    def traduzir_pecas(self, originais: dict[str, str]) -> dict[str, str]:
        """Traduz o que as regras cobrem sem deixar duas peças com o mesmo nome em português.

        Se a tradução coincide, fica só com a peça de nome original mais curto. As outras mantêm o nome da fonte, que
        é o que as distingue.
        """
        por_traducao = defaultdict(list)
        for part_num, nome in originais.items():
            traducao = self.traduzir_peca(nome)
            if traducao is not None:
                por_traducao[traducao].append(part_num)
        traducoes = {}
        for traducao, candidatas in por_traducao.items():
            menor = min(len(originais[part_num]) for part_num in candidatas)
            mais_simples = [part_num for part_num in candidatas if len(originais[part_num]) == menor]
            if len(mais_simples) == 1:
                traducoes[mais_simples[0]] = traducao
        return traducoes


# Conversão


@dataclass
class Ficha:
    """Um conjunto escolhido: dados da caixa, conteúdo somado e o que aconteceu com as linhas da fonte."""

    set_num: str
    nome: str
    ano: int
    tema_id: int
    total_declarado: int
    inventario_versao: int
    inventario_id: int
    # Unidades por (partNum, colorId, isSpare).
    itens: Counter[tuple[str, int, bool]] = field(default_factory=Counter)
    figuras: Counter[str] = field(default_factory=Counter)
    lidas: int = 0
    rejeitadas: int = 0
    conflitos: int = 0
    problemas: list[str] = field(default_factory=list)
    agregadas_diretas: int | None = None

    @contextmanager
    def lendo_linha(self) -> Iterator[None]:
        """Anota o problema da linha e segue, para que o diagnóstico mostre todos de uma vez."""
        self.lidas += 1
        try:
            yield
        except LinhaRejeitada as erro:
            self.rejeitadas += 1
            self.problemas.append(str(erro))
        except Conflito as erro:
            self.conflitos += 1
            self.problemas.append(str(erro))

    def somar(self, contagem: Counter, identidade: object, linha: Linha) -> None:
        total = contagem[identidade] + linha.inteiro("quantity", 1, MAX_QUANTIDADE)
        if total > MAX_QUANTIDADE:
            raise linha.rejeitar(f"a soma das linhas repetidas passa de {milhar(MAX_QUANTIDADE)} unidades.")
        contagem[identidade] = total

    @property
    def diretas(self) -> int:
        return sum(quantidade for (_, _, sobressalente), quantidade in self.itens.items() if not sobressalente)

    @property
    def sobressalentes(self) -> int:
        return self.itens.total() - self.diretas

    @property
    def agregadas(self) -> int:
        """Linhas que se somaram a outra de mesma identidade."""
        if self.agregadas_diretas is not None:
            return self.agregadas_diretas
        return self.lidas - self.rejeitadas - self.conflitos - len(self.itens) - len(self.figuras)

    def para_pacote(self) -> dict:
        # Sem nenhuma linha na fonte não dá para afirmar que a caixa vem sem figuras.
        sem_inventario = not self.itens and not self.figuras
        return {
            "setNum": self.set_num,
            "name": self.nome,
            "year": self.ano,
            "themeId": self.tema_id,
            "declaredParts": self.total_declarado,
            "inventoryId": self.inventario_id,
            "inventoryVersion": self.inventario_versao,
            "totals": {
                "parts": self.diretas,
                "spares": self.sobressalentes,
                "figures": None if sem_inventario else self.figuras.total(),
            },
            "parts": [
                {"partNum": part_num, "colorId": cor_id, "quantity": quantidade, "isSpare": sobressalente}
                for (part_num, cor_id, sobressalente), quantidade in sorted(self.itens.items())
            ],
            "figures": None
            if sem_inventario
            else [{"figNum": fig_num, "quantity": quantidade} for fig_num, quantidade in sorted(self.figuras.items())],
        }


def converter(
    fonte: Fonte,
    nomes: Nomes,
    conjuntos: Iterable[str],
    versao: int | str | None = None,
    data_da_fonte: str | None = None,
    *, expandir_compostos: bool = False,
) -> tuple[dict, list[Ficha]]:
    """Monta o pacote em memória e a ficha de cada conjunto. Qualquer problema recusa o pacote inteiro."""
    escolhidos = set(conjuntos)
    fichas = localizar_conjuntos(fonte, sorted(escolhidos), versao)
    dependencias: dict[str, Counter[str]] = {}
    if expandir_compostos:
        fichas, dependencias = localizar_dependencias(fonte, fichas, versao)
    por_inventario = {str(ficha.inventario_id): ficha for ficha in fichas}
    if len(por_inventario) != len(fichas):
        raise Conflito("dois conjuntos compartilham o mesmo identificador de inventário.")
    if not expandir_compostos:
        recusar_compostos(fonte, por_inventario)

    linhas_de_pecas = fonte.selecionar("inventory_parts.csv.gz", por_inventario)
    linhas_de_figuras = fonte.selecionar("inventory_minifigs.csv.gz", por_inventario)
    pecas = Cadastro(fonte, "parts.csv.gz", "peça", {linha["part_num"] for linha in linhas_de_pecas}, ler_peca)
    categorias = Cadastro(
        fonte,
        "part_categories.csv.gz",
        "categoria",
        {peca["categoryId"] for peca in pecas.registros.values()},
        lambda linha: {"id": linha.inteiro("id"), "name": linha.nome("name")},
    )
    cores = Cadastro(fonte, "colors.csv.gz", "cor", {linha["color_id"] for linha in linhas_de_pecas}, ler_cor)
    figuras = Cadastro(
        fonte,
        "minifigs.csv.gz",
        "figura",
        {linha["fig_num"] for linha in linhas_de_figuras},
        lambda linha: {"figNum": linha.codigo("fig_num"), "name": linha.nome("name")},
    )

    for linha in linhas_de_pecas:
        ficha = por_inventario[linha["inventory_id"]]
        with ficha.lendo_linha():
            peca = pecas.buscar(linha.codigo("part_num"), linha)
            categorias.buscar(peca["categoryId"], linha)
            cor = cores.buscar(linha.inteiro("color_id", MIN_INTEIRO), linha)
            ficha.somar(ficha.itens, (peca["partNum"], cor["id"], linha.booleano("is_spare")), linha)
    for linha in linhas_de_figuras:
        ficha = por_inventario[linha["inventory_id"]]
        with ficha.lendo_linha():
            figura = figuras.buscar(linha.codigo("fig_num"), linha)
            ficha.somar(ficha.figuras, figura["figNum"], linha)
    recusar_problemas(fichas)
    if expandir_compostos:
        expandir_fichas(fichas, dependencias)
    fichas = [ficha for ficha in fichas if ficha.set_num in escolhidos]

    pacote = {
        "schemaVersion": ESQUEMA,
        "catalogId": "",
        "source": FONTE,
        "sourceDate": data_da_fonte or fonte.data_mais_recente(),
        "policy": POLITICA,
        "sourceHashes": dict(sorted(fonte.hashes.items())),
        "generatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "categories": com_nomes(categorias.registros, nomes.categorias),
        "colors": com_nomes(cores.registros, nomes.cores),
        "parts": com_nomes(
            pecas.registros,
            nomes.traduzir_pecas({part_num: peca["name"] for part_num, peca in pecas.registros.items()}),
        ),
        "figures": com_nomes(figuras.registros, {}),
        "sets": com_nomes({ficha.set_num: ficha.para_pacote() for ficha in fichas}, nomes.conjuntos),
    }
    pacote["catalogId"] = identificador(pacote)
    return pacote, fichas


def ler_conjunto(linha: Linha) -> dict:
    return {
        "set_num": linha.codigo("set_num"),
        "nome": linha.nome("name"),
        "ano": linha.inteiro("year"),
        "tema_id": linha.inteiro("theme_id"),
        "total_declarado": linha.inteiro("num_parts"),
    }


def ler_peca(linha: Linha) -> dict:
    return {
        "partNum": linha.codigo("part_num"),
        "name": linha.nome("name"),
        "categoryId": linha.inteiro("part_cat_id"),
    }


def ler_cor(linha: Linha) -> dict:
    return {
        # A fonte usa -1 para cor desconhecida.
        "id": linha.inteiro("id", MIN_INTEIRO),
        "name": linha.nome("name"),
        "rgb": linha.rgb("rgb"),
        "isTrans": linha.booleano("is_trans"),
    }


def localizar_conjuntos(fonte: Fonte, set_nums: list[str], versao: int | str | None) -> list[Ficha]:
    conjuntos = Cadastro(fonte, "sets.csv.gz", "conjunto", set_nums, ler_conjunto)
    ausentes = [set_num for set_num in set_nums if set_num not in conjuntos.registros]
    if ausentes:
        raise ErroDeCatalogo("conjunto não encontrado na fonte. O código inclui a edição, como em 21137-1.", ausentes)
    temas = Cadastro(
        fonte,
        "themes.csv.gz",
        "tema",
        {conjunto["tema_id"] for conjunto in conjuntos.registros.values()},
        lambda linha: {"id": linha.inteiro("id")},
    )
    inventarios = defaultdict(lambda: defaultdict(set))
    for linha in fonte.selecionar("inventories.csv.gz", set_nums):
        inventarios[linha["set_num"]][linha.inteiro("version", 1)].add(linha.inteiro("id", 1))

    fichas = []
    problemas = []
    for set_num in set_nums:
        try:
            conjunto = conjuntos.buscar(set_num, conjuntos.linhas[set_num])
            temas.buscar(conjunto["tema_id"], conjuntos.linhas[set_num])
            escolhida, inventario_id = escolher_inventario(inventarios[set_num], versao)
            fichas.append(Ficha(**conjunto, inventario_versao=escolhida, inventario_id=inventario_id))
        except ErroDeCatalogo as erro:
            problemas.append(f"{set_num}: {erro}")
    if problemas:
        raise ErroDeCatalogo("nem todos os conjuntos podem ser usados.", problemas)
    return fichas


def escolher_inventario(por_versao: dict[int, set[int]], versao: int | str | None) -> tuple[int, int]:
    """Devolve a versão e o ID do inventário; só escolhe a mais recente por opção explícita."""
    if not por_versao:
        raise ErroDeCatalogo("não há inventário na fonte.")
    existentes = enumerar(sorted(por_versao))
    if versao == "mais-recente":
        versao = max(por_versao)
    if versao is None:
        if len(por_versao) > 1:
            raise ErroDeCatalogo(f"há as versões de inventário {existentes}. Escolha com --versao-inventario.")
        versao = min(por_versao)
    if versao not in por_versao:
        raise ErroDeCatalogo(f"não há a versão de inventário {versao}, só {existentes}.")
    if len(por_versao[versao]) > 1:
        raise Conflito(f"a versão {versao} aparece nos inventários {enumerar(sorted(por_versao[versao]))}.")
    return versao, min(por_versao[versao])


def recusar_compostos(fonte: Fonte, por_inventario: dict[str, Ficha]) -> None:
    contidos = defaultdict(list)
    for linha in fonte.selecionar("inventory_sets.csv.gz", por_inventario):
        contidos[por_inventario[linha["inventory_id"]].set_num].append(linha["set_num"])
    if contidos:
        raise ErroDeCatalogo(
            "pacotes que reúnem outros conjuntos ainda não são aceitos. Escolha os conjuntos separados.",
            [f"{set_num}: contém {enumerar(sorted(filhos))}" for set_num, filhos in sorted(contidos.items())],
        )



def descobrir_minecraft(fonte: Fonte) -> tuple[list[str], list[str]]:
    """Descobre temas, descendentes e coleções compostas exclusivamente por kits Minecraft.

    Retorna os códigos com inventário e os códigos encontrados sem inventário.
    Não filtra por ano, faixa numérica ou quantidade de peças.
    """
    temas = fonte.selecionar("themes.csv.gz", None, colunas=("id", "name", "parent_id"))
    pais = {}
    raizes = set()
    for linha in temas:
        tema = linha.inteiro("id")
        pai = linha.inteiro("parent_id") if linha["parent_id"] else None
        if tema in pais and pais[tema] != pai:
            raise Conflito(f"tema {tema} tem dois pais.")
        pais[tema] = pai
        if "minecraft" in linha.nome("name").casefold():
            raizes.add(tema)
    if not raizes:
        raise ErroDeCatalogo("nenhum tema Minecraft encontrado.")
    # Fechamento por descendentes, independente de profundidade e numeração.
    temas_minecraft = set(raizes)
    while True:
        novos = {tema for tema, pai in pais.items() if pai in temas_minecraft} - temas_minecraft
        if not novos:
            break
        temas_minecraft.update(novos)

    conjuntos = {}
    minecraft = set()
    for linha in fonte.selecionar("sets.csv.gz", None):
        codigo = linha.codigo("set_num")
        tema = linha.inteiro("theme_id")
        if codigo in conjuntos and conjuntos[codigo] != tema:
            raise Conflito(f"conjunto {codigo} tem dois temas.")
        conjuntos[codigo] = tema
        nome = linha.nome("name").casefold()
        if (tema in temas_minecraft or codigo in MINECRAFT_FORA_DO_TEMA
            or ("minecraft" in nome and "advent calendar" in nome)):
            minecraft.add(codigo)
    if not minecraft:
        raise ErroDeCatalogo("nenhum conjunto Minecraft encontrado nos temas selecionados.")

    # Coleções de kits podem estar classificadas em outro tema. Considere a versão
    # mais recente de cada inventário e inclua somente coleções com todos os filhos Minecraft.
    versoes = defaultdict(lambda: defaultdict(set))
    for linha in fonte.selecionar("inventories.csv.gz", None):
        versoes[linha.codigo("set_num")][linha.inteiro("version", 1)].add(linha.inteiro("id", 1))
    por_id = {}
    for codigo, inventarios in versoes.items():
        ids = inventarios[max(inventarios)]
        if codigo in conjuntos and len(ids) == 1:
            inventario = next(iter(ids))
            if inventario in por_id and por_id[inventario] != codigo:
                raise Conflito(f"inventário {inventario} está associado a dois conjuntos.")
            por_id[inventario] = codigo

    colecoes = defaultdict(set)
    for linha in fonte.selecionar("inventory_sets.csv.gz", None):
        pai = por_id.get(linha.inteiro("inventory_id", 1))
        if pai is not None:
            colecoes[pai].add(linha.codigo("set_num"))
    while True:
        novos = {pai for pai, filhos in colecoes.items() if filhos and filhos <= minecraft} - minecraft
        if not novos:
            break
        minecraft.update(novos)

    return sorted(codigo for codigo in minecraft if codigo in versoes), sorted(minecraft - versoes.keys())


def localizar_dependencias(
    fonte: Fonte, fichas: list[Ficha], versao: int | str | None,
) -> tuple[list[Ficha], dict[str, Counter[str]]]:
    """Resolve todas as dependências antes de selecionar peças/figuras uma única vez."""
    filhos_por_id = defaultdict(Counter)
    for linha in fonte.selecionar(
        "inventory_sets.csv.gz", None, colunas=("inventory_id", "set_num", "quantity")
    ):
        inventario = linha.inteiro("inventory_id", 1)
        filho = linha.codigo("set_num")
        quantidade = linha.inteiro("quantity", 1, MAX_QUANTIDADE)
        filhos_por_id[inventario][filho] += quantidade
        if filhos_por_id[inventario][filho] > MAX_QUANTIDADE:
            raise linha.rejeitar("multiplicidade de subconjunto excede o limite.")
    por_codigo = {ficha.set_num: ficha for ficha in fichas}
    dependencias = {}
    pendentes = list(fichas)
    for _ in range(32):
        novos = set()
        for ficha in pendentes:
            filhos = filhos_por_id.get(ficha.inventario_id, Counter())
            dependencias[ficha.set_num] = filhos
            novos.update(set(filhos) - por_codigo.keys())
        if not novos:
            return list(por_codigo.values()), dependencias
        pendentes = localizar_conjuntos(fonte, sorted(novos), versao)
        por_codigo.update({ficha.set_num: ficha for ficha in pendentes})
    raise ErroDeCatalogo("dependências entre conjuntos excedem 32 níveis.")


def expandir_fichas(fichas: list[Ficha], dependencias: dict[str, Counter[str]]) -> None:
    """Soma inventários dos filhos com multiplicidade e mantém extras e figuras separados."""
    por_codigo = {ficha.set_num: ficha for ficha in fichas}
    completos = set()

    def visitar(codigo: str, caminho: tuple[str, ...] = ()) -> Ficha:
        if codigo in caminho:
            raise ErroDeCatalogo("ciclo de subconjuntos: " + " -> ".join((*caminho, codigo)))
        if len(caminho) >= 32:
            raise ErroDeCatalogo("dependências entre conjuntos excedem 32 níveis.")
        ficha = por_codigo[codigo]
        if codigo in completos:
            return ficha
        ficha.agregadas_diretas = ficha.agregadas
        for filho, quantidade in dependencias.get(codigo, {}).items():
            f = visitar(filho, (*caminho, codigo))
            if not f.itens and not f.figuras:
                raise ErroDeCatalogo(f"{codigo}: subconjunto {filho} sem conteúdo conhecido; pacote parcial recusado.")
            for origem, destino in ((f.itens, ficha.itens), (f.figuras, ficha.figuras)):
                for chave, unidades in origem.items():
                    total = destino[chave] + unidades * quantidade
                    if total > MAX_QUANTIDADE:
                        raise ErroDeCatalogo(f"{codigo}: quantidade de {chave} excede o limite.")
                    destino[chave] = total
        completos.add(codigo)
        return ficha

    for codigo in por_codigo:
        visitar(codigo)


def recusar_problemas(fichas: list[Ficha]) -> None:
    problemas = list(dict.fromkeys(f"{ficha.set_num}: {texto}" for ficha in fichas for texto in ficha.problemas))
    if problemas:
        visiveis = 20
        ocultos = [f"e mais {len(problemas) - visiveis}."] if len(problemas) > visiveis else []
        raise ErroDeCatalogo(
            "a fonte tem linhas que não podem ser usadas.",
            [*tabela(fichas), "", *problemas[:visiveis], *ocultos],
        )


def com_nomes(registros: dict[object, dict], traducoes: dict[object, str]) -> list[dict]:
    """Registros em ordem de identidade, com `namePt` logo depois de `name` quando há tradução."""
    resultado = []
    for identidade, registro in sorted(registros.items()):
        completo = {}
        for campo, valor in registro.items():
            completo[campo] = valor
            if campo == "name" and identidade in traducoes:
                completo["namePt"] = traducoes[identidade]
        resultado.append(completo)
    return resultado


# Identificador


def identificador(pacote: dict) -> str:
    """SHA-256 do texto canônico de docs/CONTRATOS.md. A ordem dos arrays e a hora de geração não interferem."""
    texto = "".join("\t".join(map(str, campos)) + "\n" for campos in linhas_canonicas(pacote))
    return hashlib.sha256(texto.encode("utf-8")).hexdigest()


def linhas_canonicas(pacote: dict) -> Iterator[tuple]:
    def por(*campos: str) -> Callable[[dict], tuple]:
        return lambda registro: tuple(registro[campo] for campo in campos)

    yield "pacote", pacote["schemaVersion"], pacote["policy"], pacote["source"], pacote["sourceDate"]
    for arquivo, sha256 in sorted(pacote["sourceHashes"].items()):
        yield "hash", arquivo, sha256
    for categoria in sorted(pacote["categories"], key=por("id")):
        yield "categoria", categoria["id"], categoria["name"], categoria.get("namePt", "")
    for cor in sorted(pacote["colors"], key=por("id")):
        yield "cor", cor["id"], cor["name"], cor.get("namePt", ""), cor["rgb"], int(cor["isTrans"])
    for peca in sorted(pacote["parts"], key=por("partNum")):
        yield "peca", peca["partNum"], peca["name"], peca.get("namePt", ""), peca["categoryId"]
    for figura in sorted(pacote["figures"], key=por("figNum")):
        yield "figura", figura["figNum"], figura["name"], figura.get("namePt", "")
    dados_da_caixa = por("year", "themeId", "declaredParts", "inventoryId", "inventoryVersion")
    for conjunto in sorted(pacote["sets"], key=por("setNum")):
        set_num = conjunto["setNum"]
        yield "conjunto", set_num, conjunto["name"], conjunto.get("namePt", ""), *dados_da_caixa(conjunto)
        for item in sorted(conjunto["parts"], key=por("partNum", "colorId", "isSpare")):
            yield "item", set_num, item["partNum"], item["colorId"], int(item["isSpare"]), item["quantity"]
        if conjunto["figures"] is None:
            yield "minifiguras-desconhecidas", set_num
        else:
            for figura in sorted(conjunto["figures"], key=por("figNum")):
                yield "minifigura", set_num, figura["figNum"], figura["quantity"]


# Validação do pacote


def do_tipo(*tipos: type) -> Callable[[object], str | None]:
    # A comparação exata impede que True passe por inteiro.
    return lambda valor: None if type(valor) in tipos else "ARQUIVO_ILEGIVEL"


def inteiro_entre(minimo: int, maximo: int, codigo: str = "CAMPO_INVALIDO") -> Callable[[object], str | None]:
    return lambda valor: do_tipo(int)(valor) or (None if minimo <= valor <= maximo else codigo)


def texto_que(aceita: Callable[[str], object]) -> Callable[[object], str | None]:
    return lambda valor: do_tipo(str)(valor) or (None if aceita(valor) else "CAMPO_INVALIDO")


NOME = texto_que(nome_valido)
CODIGO_DA_FONTE = texto_que(CODIGO.fullmatch)
HASH = texto_que(SHA256.fullmatch)
IDENTIDADE = inteiro_entre(MIN_INTEIRO, MAX_INTEIRO)
NAO_NEGATIVO = inteiro_entre(0, MAX_INTEIRO)
POSITIVO = inteiro_entre(1, MAX_INTEIRO)
QUANTIDADE = inteiro_entre(1, MAX_QUANTIDADE, "QUANTIDADE_INVALIDA")
LISTA = do_tipo(list)

# Campos de cada objeto do pacote, com a identidade primeiro. A interrogação marca os opcionais.
FORMATOS = {
    "pacote": {
        "catalogId": HASH,
        "schemaVersion": IDENTIDADE,
        "source": NOME,
        "sourceDate": texto_que(data_valida),
        "policy": do_tipo(str),
        "sourceHashes": do_tipo(dict),
        "generatedAt?": texto_que(instante_valido),
        "categories": LISTA,
        "colors": LISTA,
        "parts": LISTA,
        "figures": LISTA,
        "sets": LISTA,
    },
    "categoria": {"id": IDENTIDADE, "name": NOME, "namePt?": NOME},
    "cor": {
        "id": IDENTIDADE,
        "name": NOME,
        "namePt?": NOME,
        "rgb": texto_que(RGB.fullmatch),
        "isTrans": do_tipo(bool),
    },
    "peça": {"partNum": CODIGO_DA_FONTE, "name": NOME, "namePt?": NOME, "categoryId": IDENTIDADE},
    "figura": {"figNum": CODIGO_DA_FONTE, "name": NOME, "namePt?": NOME},
    "conjunto": {
        "setNum": CODIGO_DA_FONTE,
        "name": NOME,
        "namePt?": NOME,
        "year": NAO_NEGATIVO,
        "themeId": NAO_NEGATIVO,
        "declaredParts": NAO_NEGATIVO,
        "inventoryId": POSITIVO,
        "inventoryVersion": POSITIVO,
        "totals": do_tipo(dict),
        "parts": LISTA,
        "figures": do_tipo(list, type(None)),
    },
    "totais": {"parts": do_tipo(int), "spares": do_tipo(int), "figures": do_tipo(int, type(None))},
    "item": {
        "partNum": CODIGO_DA_FONTE,
        "colorId": IDENTIDADE,
        "quantity": QUANTIDADE,
        "isSpare": do_tipo(bool),
    },
    "figura do conjunto": {"figNum": CODIGO_DA_FONTE, "quantity": QUANTIDADE},
}


def validar_pacote(conteudo: bytes) -> dict:
    """Confere um pacote como quem o recebe de fora, sem reaproveitar nada do que a conversão calculou."""
    exigir(len(conteudo) <= MAX_BYTES_DO_PACOTE, "ARQUIVO_GRANDE", "passa de 10 MiB.")
    valores = TEXTO_JSON.sub(b"", conteudo).count(b",") + 1
    exigir(valores <= MAX_VALORES_DO_PACOTE, "ARQUIVO_GRANDE", f"traz {valores} valores.")
    try:
        pacote = ler_json(conteudo.decode("utf-8"))
    except UnicodeDecodeError as erro:
        raise PacoteInvalido("ARQUIVO_ILEGIVEL", "não está em UTF-8.") from erro
    except ValueError as erro:
        raise PacoteInvalido("ARQUIVO_ILEGIVEL", str(erro)) from erro
    versao = pacote.get("schemaVersion") if isinstance(pacote, dict) else None
    exigir(type(versao) is int, "ARQUIVO_ILEGIVEL", "não é um pacote de catálogo com schemaVersion.")
    exigir(versao == ESQUEMA, "VERSAO_DESCONHECIDA", f"schemaVersion {versao}.")
    exigir_formato(pacote, "pacote", "")
    exigir(pacote["policy"] == POLITICA, "POLITICA_DESCONHECIDA", f"{pacote['policy']!r}.")
    exigir(len(pacote["sourceHashes"]) <= MAX_ARQUIVOS_DE_ORIGEM, "CAMPO_INVALIDO", "arquivos de origem demais.")
    for arquivo, sha256 in pacote["sourceHashes"].items():
        problema = CODIGO_DA_FONTE(arquivo) or HASH(sha256)
        exigir(problema is None, problema, f"hash de {arquivo!r}.")

    categorias = exigir_unicos(pacote["categories"], "categoria", "", "id")
    cores = exigir_unicos(pacote["colors"], "cor", "", "id")
    pecas = exigir_unicos(pacote["parts"], "peça", "", "partNum")
    figuras = exigir_unicos(pacote["figures"], "figura", "", "figNum")
    for peca in pacote["parts"]:
        exigir_referencia(peca["categoryId"], categorias, "categoria", f" da peça {peca['partNum']}")
    exigir(bool(pacote["sets"]), "SEM_CONJUNTOS", "o pacote não tem nenhum conjunto.")
    exigir_unicos(pacote["sets"], "conjunto", "", "setNum")
    for conjunto in pacote["sets"]:
        onde = f" do conjunto {conjunto['setNum']}"
        exigir_formato(conjunto["totals"], "totais", onde)
        exigir_unicos(conjunto["parts"], "item", onde, "partNum", "colorId", "isSpare")
        exigir_unicos(conjunto["figures"] or [], "figura do conjunto", onde, "figNum")
        soma = Counter({"parts": 0, "spares": 0})
        for item in conjunto["parts"]:
            exigir_referencia(item["partNum"], pecas, "peça", onde)
            exigir_referencia(item["colorId"], cores, "cor", onde)
            soma["spares" if item["isSpare"] else "parts"] += item["quantity"]
        for figura in conjunto["figures"] or []:
            exigir_referencia(figura["figNum"], figuras, "figura", onde)
        unidades = None if conjunto["figures"] is None else sum(figura["quantity"] for figura in conjunto["figures"])
        totais = {**soma, "figures": unidades}
        exigir(conjunto["totals"] == totais, "TOTAL_DIVERGENTE", f"totais{onde}: a soma das linhas é {totais}.")

    calculado = identificador(pacote)
    exigir(calculado == pacote["catalogId"], "IDENTIFICADOR_DIVERGENTE", f"o conteúdo corresponde a {calculado}.")
    return pacote


def exigir(condicao: bool, codigo: str, mensagem: str) -> None:
    if not condicao:
        raise PacoteInvalido(codigo, mensagem)


def exigir_formato(objeto: object, descricao: str, onde: str) -> None:
    exigir(isinstance(objeto, dict), "ARQUIVO_ILEGIVEL", f"{descricao}{onde}: deveria ser um objeto.")
    formato = FORMATOS[descricao]
    nomeado = f"{descricao} {objeto.get(next(iter(formato)), '')}{onde}"
    for campo, conferir in formato.items():
        campo, opcional = campo.removesuffix("?"), campo.endswith("?")
        if campo in objeto:
            problema = conferir(objeto[campo])
            exigir(problema is None, problema, f"{nomeado}: {campo} é {objeto[campo]!r:.80}.")
        else:
            exigir(opcional, "ARQUIVO_ILEGIVEL", f"{nomeado}: falta o campo {campo}.")
    desconhecidos = [campo for campo in objeto if campo not in formato and f"{campo}?" not in formato]
    exigir(not desconhecidos, "ARQUIVO_ILEGIVEL", f"{nomeado}: campo desconhecido, {desconhecidos}.")


def exigir_unicos(registros: list, descricao: str, onde: str, *campos_da_chave: str) -> set[object]:
    """Confere o formato e a unicidade de uma lista. Devolve o primeiro campo da chave de cada registro."""
    chaves = set()
    for registro in registros:
        exigir_formato(registro, descricao, onde)
        chave = tuple(registro[campo] for campo in campos_da_chave)
        exigir(chave not in chaves, "DUPLICADO", f"{descricao}{onde}: {enumerar(chave)} aparece mais de uma vez.")
        chaves.add(chave)
    return {chave[0] for chave in chaves}


def exigir_referencia(identidade: object, conhecidas: set[object], descricao: str, onde: str) -> None:
    exigir(identidade in conhecidas, "REFERENCIA_QUEBRADA", f"{descricao} {identidade}{onde} não está no pacote.")


# Gravação


def gravar(pacote: dict, destino: Path) -> int:
    """Grava ao lado do destino, relê, valida e só então o substitui. Devolve o tamanho em bytes."""
    conteudo = json.dumps(pacote, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    try:
        descritor, caminho = tempfile.mkstemp(prefix=f".{destino.name}.", suffix=".tmp", dir=destino.parent)
        temporario = Path(caminho)
        try:
            with os.fdopen(descritor, "wb") as arquivo:
                arquivo.write(conteudo)
                arquivo.flush()
                os.fsync(arquivo.fileno())
            relido = validar_pacote(temporario.read_bytes())
            exigir(relido == pacote, "ARQUIVO_ILEGIVEL", "o arquivo gravado difere do que foi convertido.")
            os.replace(temporario, destino)
        finally:
            temporario.unlink(missing_ok=True)
    except OSError as erro:
        raise ErroDeCatalogo(f"não foi possível gravar {destino}. {motivo(erro)}") from erro
    return len(conteudo)


# Linha de comando


def tabela(fichas: list[Ficha]) -> list[str]:
    linhas = [
        ("Conjunto", "Inventário", "Diretas", "Sobressalentes", "Figuras")
        + ("Linhas lidas", "Agregadas", "Rejeitadas", "Conflitos")
    ]
    for ficha in fichas:
        unidades = (ficha.diretas, ficha.sobressalentes, ficha.figuras.total())
        lidas = (ficha.lidas, ficha.agregadas, ficha.rejeitadas, ficha.conflitos)
        inventario = f"{ficha.inventario_id} v{ficha.inventario_versao}"
        linhas.append((ficha.set_num, inventario, *map(milhar, unidades + lidas)))
    larguras = [max(map(len, coluna)) for coluna in zip(*linhas)]
    return ["  ".join(texto.rjust(largura) for texto, largura in zip(linha, larguras)) for linha in linhas]


def cobertura(pacote: dict) -> str:
    """Quanto do pacote aparece em português, em peças distintas e em unidades."""
    traduzidas = {peca["partNum"] for peca in pacote["parts"] if "namePt" in peca}
    itens = [item for conjunto in pacote["sets"] for item in conjunto["parts"]]
    total = sum(item["quantity"] for item in itens)
    unidades = sum(item["quantity"] for item in itens if item["partNum"] in traduzidas)
    percentual = f"{100 * unidades / max(total, 1):.1f}%".replace(".", ",")
    return (
        f"{len(traduzidas)} de {len(pacote['parts'])} peças, que somam {percentual} das unidades, "
        f"e {sum('namePt' in cor for cor in pacote['colors'])} de {len(pacote['colors'])} cores"
    )


def main(argumentos: list[str] | None = None) -> int:
    opcoes = interpretar(argumentos)
    inicio = time.perf_counter()
    print(f"Lendo {opcoes.entrada}...", flush=True)
    try:
        fonte = Fonte(opcoes.entrada)
        ausentes = []
        if opcoes.perfil == "minecraft-todos":
            opcoes.conjuntos, ausentes = descobrir_minecraft(fonte)
            print(f"Conjuntos encontrados: {len(opcoes.conjuntos) + len(ausentes)}; com inventário: {len(opcoes.conjuntos)}.")
            if ausentes:
                print("Sem inventário na fonte (não entram no JSON): " + ", ".join(ausentes))
            if not opcoes.conjuntos:
                raise ErroDeCatalogo("nenhum conjunto Minecraft com inventário.")
            opcoes.versao_inventario = "mais-recente"
        pacote, fichas = converter(
            fonte, Nomes.ler(), opcoes.conjuntos, opcoes.versao_inventario, opcoes.data_fonte,
            expandir_compostos=opcoes.perfil == "minecraft-todos",
        )
        tamanho = gravar(pacote, opcoes.saida)
    except ErroDeCatalogo as erro:
        print(f"Erro: {erro}\nNada foi gravado em {opcoes.saida}.", file=sys.stderr)
        return 1
    print("\n".join(tabela(fichas)))
    for ficha in fichas:
        if not ficha.diretas:
            print(f"Atenção: a fonte não lista peças de {ficha.set_num}. O aplicativo o trata como indisponível.")
    print(f"Nomes em português: {cobertura(pacote)}")
    print(f"Data da fonte: {pacote['sourceDate']}")
    print(f"catalogId: {pacote['catalogId']}")
    print(f"Pacote gravado em {opcoes.saida}: {milhar(tamanho)} bytes em {time.perf_counter() - inicio:.0f} s")
    return 0


MENSAGENS_DO_ARGPARSE = {
    "usage: ": "uso: ",
    "options": "opções",
    "show this help message and exit": "mostra esta ajuda e sai",
    "%(prog)s: error: %(message)s\n": "%(prog)s: erro: %(message)s\n",
    "argument %(argument_name)s: %(message)s": "%(argument_name)s: %(message)s",
    "the following arguments are required: %s": "faltam opções obrigatórias: %s",
    "one of the arguments %s is required": "informe uma destas opções: %s",
    "not allowed with argument %s": "não pode ser usada junto com %s",
    "unrecognized arguments: %s": "opções desconhecidas: %s",
    "expected one argument": "precisa de um valor",
    "expected at least one argument": "precisa de pelo menos um valor",
    "invalid choice: %(value)r (choose from %(choices)s)": "%(value)r não existe, use %(choices)s",
}


def interpretar(argumentos: list[str] | None) -> argparse.Namespace:
    def versao(texto: str) -> int:
        if not INTEIRO.fullmatch(texto) or not 1 <= int(texto) <= MAX_INTEIRO:
            raise argparse.ArgumentTypeError("deveria ser um inteiro a partir de 1")
        return int(texto)

    def dia(texto: str) -> str:
        if not data_valida(texto):
            raise argparse.ArgumentTypeError("deveria ser uma data no formato AAAA-MM-DD")
        return texto

    # O argparse não vem traduzido, mas passa todas as mensagens por esta função.
    argparse._ = lambda texto: MENSAGENS_DO_ARGPARSE.get(texto, texto)
    analisador = argparse.ArgumentParser(
        prog="catalogo.py",
        description="Prepara o pacote de catálogo do aplicativo com os CSV do Rebrickable.",
        allow_abbrev=False,
    )
    analisador.add_argument("--entrada", type=Path, required=True, metavar="PASTA", help="pasta com os .csv.gz")
    analisador.add_argument("--saida", type=Path, required=True, metavar="ARQUIVO", help="pacote JSON a gravar")
    escolha = analisador.add_mutually_exclusive_group(required=True)
    escolha.add_argument("--perfil", choices=sorted([*PERFIS, "minecraft-todos"]), help="recorte de referência ou tema completo Minecraft")
    escolha.add_argument("--conjuntos", nargs="+", metavar="CODIGO", help="códigos com a edição, como 21137-1")
    analisador.add_argument(
        "--versao-inventario", type=versao, metavar="N", help="versão a usar em todos os conjuntos escolhidos"
    )
    analisador.add_argument(
        "--data-fonte", type=dia, metavar="AAAA-MM-DD", help="data dos arquivos, se o gzip não a trouxer"
    )
    opcoes = analisador.parse_args(argumentos)
    if opcoes.perfil:
        if opcoes.versao_inventario is not None:
            analisador.error("--versao-inventario não pode ser usada junto com --perfil, que já fixa a versão")
        if opcoes.perfil in PERFIS:
            opcoes.conjuntos = PERFIS[opcoes.perfil].conjuntos
            opcoes.versao_inventario = PERFIS[opcoes.perfil].versao
    return opcoes


if __name__ == "__main__":
    for saida in (sys.stdout, sys.stderr):
        saida.reconfigure(encoding="utf-8", errors="replace")
    sys.exit(main())
