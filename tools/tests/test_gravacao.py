"""Gravação em arquivo temporário, preservação do destino e linha de comando."""

from __future__ import annotations

import contextlib
import copy
import errno
import io
import json
import subprocess
import sys
import unittest
from pathlib import Path
from unittest import mock

from apoio import RAIZ, TesteComFonte, catalogo

ANTERIOR = b"catalogo anterior"


class DestinoPreservado(TesteComFonte):
    def setUp(self) -> None:
        super().setUp()
        self.saida = self.pasta / "saida"
        self.saida.mkdir()
        self.destino = self.saida / "catalogo.json"
        self.destino.write_bytes(ANTERIOR)

    def conferir_intacto(self) -> None:
        self.assertEqual(self.destino.read_bytes(), ANTERIOR)
        self.assertEqual(list(self.saida.iterdir()), [self.destino])

    def test_substitui_o_destino_e_nao_deixa_temporario(self):
        pacote = self.converter()

        tamanho = catalogo.gravar(pacote, self.destino)

        conteudo = self.destino.read_bytes()
        self.assertEqual(tamanho, len(conteudo))
        self.assertEqual(json.loads(conteudo), pacote)
        self.assertEqual(list(self.saida.iterdir()), [self.destino])

    def test_grava_json_compacto_em_utf8_sem_bom(self):
        catalogo.gravar(self.converter(), self.destino)

        conteudo = self.destino.read_bytes()
        self.assertTrue(conteudo.startswith(b'{"schemaVersion":1,"catalogId":"'))
        self.assertNotIn(b"\n", conteudo)
        self.assertIn("Peça lisa 2 × 2".encode(), conteudo)

    def test_pacote_que_nao_passa_na_validacao(self):
        pacote = copy.deepcopy(self.converter())
        pacote["sets"][0]["totals"]["parts"] += 1

        with self.assertRaisesRegex(catalogo.PacoteInvalido, "TOTAL_DIVERGENTE"):
            catalogo.gravar(pacote, self.destino)

        self.conferir_intacto()

    def test_arquivo_gravado_diferente_do_convertido(self):
        pacote = self.converter()
        outro = copy.deepcopy(pacote)
        outro["generatedAt"] = "2000-01-01T00:00:00Z"

        with mock.patch.object(catalogo, "validar_pacote", return_value=outro):
            with self.assertRaisesRegex(catalogo.PacoteInvalido, "difere"):
                catalogo.gravar(pacote, self.destino)

        self.conferir_intacto()

    def test_falhas_do_sistema(self):
        pacote = self.converter()
        for funcao, erro, trecho in (
            ("fsync", OSError(errno.ENOSPC, "sem espaco"), "Não há espaço em disco"),
            ("replace", PermissionError(errno.EACCES, "em uso"), "aberto em outro programa"),
        ):
            with self.subTest(funcao), mock.patch.object(catalogo.os, funcao, side_effect=erro):
                with self.assertRaisesRegex(catalogo.ErroDeCatalogo, trecho):
                    catalogo.gravar(pacote, self.destino)
                self.conferir_intacto()

    def test_temporario_preso_por_outro_programa(self):
        preso = PermissionError(errno.EACCES, "em uso")
        with mock.patch.object(catalogo.os, "replace", side_effect=preso):
            with mock.patch.object(catalogo.Path, "unlink", side_effect=preso):
                with self.assertRaisesRegex(catalogo.ErroDeCatalogo, "aberto em outro programa"):
                    catalogo.gravar(self.converter(), self.destino)

        self.assertEqual(self.destino.read_bytes(), ANTERIOR)

    def test_interrupcao_no_meio_da_validacao(self):
        pacote = self.converter()

        with mock.patch.object(catalogo, "validar_pacote", side_effect=KeyboardInterrupt):
            with self.assertRaises(KeyboardInterrupt):
                catalogo.gravar(pacote, self.destino)

        self.conferir_intacto()

    def test_pasta_de_saida_inexistente(self):
        with self.assertRaisesRegex(catalogo.ErroDeCatalogo, "O caminho não existe"):
            catalogo.gravar(self.converter(), self.pasta / "nao-existe" / "catalogo.json")


class LinhaDeComando(TesteComFonte):
    def setUp(self) -> None:
        super().setUp()
        self.destino = self.pasta / "catalogo.json"

    def executar(self, *opcoes: str) -> subprocess.CompletedProcess[str]:
        """Roda como a documentação manda, em modo isolado e fora da pasta do projeto."""
        self.fonte.gravar(self.pasta)
        return subprocess.run(
            [sys.executable, "-I", str(RAIZ / "tools/catalogo.py"), "--entrada", ".", "--saida", self.destino.name]
            + list(opcoes),
            cwd=self.pasta,
            capture_output=True,
            encoding="utf-8",
            check=False,
        )

    def test_gera_o_pacote_e_mostra_o_diagnostico(self):
        resultado = self.executar("--conjuntos", "TESTE-1", "TESTE-2")

        self.assertEqual((resultado.returncode, resultado.stderr), (0, ""))
        pacote = catalogo.validar_pacote(self.destino.read_bytes())
        self.assertIn(pacote["catalogId"], resultado.stdout)
        self.assertRegex(resultado.stdout, r"TESTE-1 +10 v1 +9 +1 +2 +7 +1 +0 +0\n")
        self.assertRegex(resultado.stdout, r"TESTE-2 +20 v1 +3 +0 +0 +2 +0 +0 +0\n")
        self.assertIn("4 de 4 cores", resultado.stdout)

    def test_repetir_o_comando_mantem_o_identificador(self):
        identificadores = set()
        for _ in range(2):
            self.assertEqual(self.executar("--conjuntos", "TESTE-1").returncode, 0)
            identificadores.add(json.loads(self.destino.read_bytes())["catalogId"])

        self.assertEqual(len(identificadores), 1)

    def test_recusa_termina_com_erro_e_sem_rastreamento(self):
        self.destino.write_bytes(ANTERIOR)
        self.fonte.incluir("inventory_parts", "10,3001,4,0,False")

        resultado = self.executar("--conjuntos", "TESTE-1")

        self.assertEqual(resultado.returncode, 1)
        self.assertIn("inventory_parts.csv.gz, linha 10", resultado.stderr)
        self.assertIn("Nada foi gravado", resultado.stderr)
        self.assertNotIn("Traceback", resultado.stderr)
        self.assertEqual(self.destino.read_bytes(), ANTERIOR)
        self.assertEqual(list(self.pasta.glob(".*")), [])

    def test_avisa_quando_a_fonte_nao_lista_pecas(self):
        self.fonte.incluir("sets", "TESTE-3,Sem inventario,2025,900,8")
        self.fonte.incluir("inventories", "40,1,TESTE-3")

        resultado = self.executar("--conjuntos", "TESTE-3")

        self.assertEqual(resultado.returncode, 0)
        self.assertIn("a fonte não lista peças de TESTE-3", resultado.stdout)


class OpcoesInvalidas(unittest.TestCase):
    def test_mensagens_em_portugues(self):
        base = ["--entrada", "x", "--saida", "y"]
        for argumentos, trecho in (
            ([], "faltam opções obrigatórias: --entrada, --saida"),
            (base, "informe uma destas opções: --perfil --conjuntos"),
            ([*base, "--perfil", "outro"], "'outro' não existe, use"),
            ([*base, "--perfil", "minecraft-8", "--conjuntos", "TESTE-1"], "não pode ser usada junto com --perfil"),
            ([*base, "--perfil", "minecraft-8", "--versao-inventario", "1"], "que já fixa a versão"),
            ([*base, "--conjuntos"], "precisa de pelo menos um valor"),
            ([*base, "--conjuntos", "TESTE-1", "--versao-inventario"], "precisa de um valor"),
            ([*base, "--conjuntos", "TESTE-1", "--versao-inventario", "0"], "um inteiro a partir de 1"),
            ([*base, "--conjuntos", "TESTE-1", "--data-fonte", "30/12/2026"], "no formato AAAA-MM-DD"),
            ([*base, "--conjuntos", "TESTE-1", "--data-fonte", "2026-02-30"], "no formato AAAA-MM-DD"),
            ([*base, "--conjuntos", "TESTE-1", "--outra"], "opções desconhecidas: --outra"),
        ):
            with self.subTest(argumentos):
                saida = io.StringIO()
                with contextlib.redirect_stderr(saida), self.assertRaises(SystemExit) as fim:
                    catalogo.main(argumentos)
                self.assertEqual(fim.exception.code, 2)
                self.assertIn("catalogo.py: erro: ", saida.getvalue())
                self.assertIn(trecho, saida.getvalue())

    def test_pasta_de_entrada_sem_os_arquivos(self):
        saida = io.StringIO()
        with contextlib.redirect_stderr(saida), contextlib.redirect_stdout(io.StringIO()):
            codigo = catalogo.main(["--entrada", "nao-existe", "--saida", "y", "--perfil", "minecraft-8"])

        self.assertEqual(codigo, 1)
        self.assertIn("faltam arquivos em nao-existe", saida.getvalue())
        self.assertFalse(Path("y").exists())


if __name__ == "__main__":
    unittest.main()
