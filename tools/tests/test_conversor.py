"""Leitura da fonte, regras de conversão e recusas."""

from __future__ import annotations

import gzip
import hashlib
import json
import random
import unittest

from apoio import INSTANTE, RAIZ, UM_DIA, TesteComFonte, catalogo, conjunto, gravar_gzip, itens


class ConteudoConvertido(TesteComFonte):
    def test_soma_linhas_repetidas_e_separa_sobressalentes(self):
        pacote = self.converter()

        self.assertEqual(
            itens(pacote),
            [
                ("003001", 0, False, 1),
                ("3001", 4, False, 5),
                ("3001", 4, True, 1),
                ("3068b", -1, False, 2),
                ("3068bpr0001", 0, False, 1),
            ],
        )
        self.assertEqual(conjunto(pacote)["totals"], {"parts": 9, "spares": 1, "figures": 2})
        self.assertEqual(conjunto(pacote)["figures"], [{"figNum": "fig-900001", "quantity": 2}])

    def test_ficha_conta_o_que_aconteceu_com_cada_linha(self):
        self.converter("TESTE-1", "TESTE-2")

        torre, casa = self.fichas
        self.assertEqual((torre.lidas, torre.agregadas, torre.rejeitadas, torre.conflitos), (7, 1, 0, 0))
        self.assertEqual((casa.lidas, casa.agregadas, casa.rejeitadas, casa.conflitos), (2, 0, 0, 0))

    def test_copia_os_dados_da_caixa(self):
        caixa = {
            campo: valor
            for campo, valor in conjunto(self.converter()).items()
            if campo not in ("totals", "parts", "figures")
        }

        self.assertEqual(
            caixa,
            {
                "setNum": "TESTE-1",
                "name": 'Torre, com "ponte"',
                "year": 2024,
                "themeId": 900,
                "declaredParts": 12,
                "inventoryId": 10,
                "inventoryVersion": 1,
            },
        )

    def test_catalogo_auxiliar_traz_so_o_que_o_recorte_cita(self):
        pacote = self.converter()

        self.assertEqual(
            pacote["categories"],
            [{"id": 11, "name": "Bricks", "namePt": "Blocos"}, {"id": 19, "name": "Tiles", "namePt": "Peças lisas"}],
        )
        self.assertEqual(
            pacote["colors"],
            [
                {"id": -1, "name": "[Unknown]", "namePt": "Cor desconhecida", "rgb": "0033B2", "isTrans": False},
                {"id": 0, "name": "Black", "namePt": "Preto", "rgb": "05131D", "isTrans": False},
                {"id": 4, "name": "Red", "namePt": "Vermelho", "rgb": "C91A09", "isTrans": False},
            ],
        )
        self.assertEqual(
            pacote["parts"],
            [
                {"partNum": "003001", "name": "Brick 2 x 4, Old Style", "categoryId": 11},
                {"partNum": "3001", "name": "Brick 2 x 4", "namePt": "Bloco 2 × 4", "categoryId": 11},
                {"partNum": "3068b", "name": "Tile 2 x 2 with Groove", "namePt": "Peça lisa 2 × 2", "categoryId": 19},
                {"partNum": "3068bpr0001", "name": 'Tile 2 x 2 with "Map" Print', "categoryId": 19},
            ],
        )
        self.assertEqual(pacote["figures"], [{"figNum": "fig-900001", "name": "Guarda, de capa"}])

    def test_cor_transparente(self):
        cores = {cor["id"]: cor["isTrans"] for cor in self.converter("TESTE-2")["colors"]}

        self.assertEqual(cores, {0: False, 47: True})

    def test_conjuntos_saem_em_ordem_e_sem_repeticao(self):
        pacote = self.converter("TESTE-2", "TESTE-1", "TESTE-2")

        self.assertEqual([registro["setNum"] for registro in pacote["sets"]], ["TESTE-1", "TESTE-2"])
        self.assertEqual([ficha.set_num for ficha in self.fichas], ["TESTE-1", "TESTE-2"])

    def test_lista_vazia_de_figuras_difere_de_figuras_nao_verificadas(self):
        self.fonte.incluir("sets", "TESTE-3,Sem inventario,2025,900,8")
        self.fonte.incluir("inventories", "40,1,TESTE-3")

        pacote = self.converter("TESTE-2", "TESTE-3")

        self.assertEqual(conjunto(pacote, "TESTE-2")["figures"], [])
        self.assertEqual(conjunto(pacote, "TESTE-2")["totals"], {"parts": 3, "spares": 0, "figures": 0})
        self.assertIsNone(conjunto(pacote, "TESTE-3")["figures"])
        self.assertEqual(conjunto(pacote, "TESTE-3")["parts"], [])
        self.assertEqual(conjunto(pacote, "TESTE-3")["totals"], {"parts": 0, "spares": 0, "figures": None})

    def test_nomes_perdem_espacos_repetidos_e_caracteres_invisiveis(self):
        self.fonte.alterar("parts", "3001", "name", "  Brick  2 x\u00a0 4\u200b \ufeff")
        self.fonte.alterar("minifigs", "fig-900001", "name", "Guarda\t de  capa ")

        pacote = self.converter()

        self.assertEqual(pacote["parts"][1]["name"], "Brick 2 x 4")
        self.assertEqual(pacote["parts"][1]["namePt"], "Bloco 2 × 4")
        self.assertEqual(pacote["figures"][0]["name"], "Guarda de capa")

    def test_nao_leva_imagens_nem_caminhos(self):
        texto = json.dumps(self.converter())

        self.assertNotIn("exemplo.invalid", texto)
        self.assertNotIn("img_url", texto)
        self.assertNotIn(self.pasta.name, texto)


class TextoCsv(TesteComFonte):
    def test_d02_virgula_entre_aspas_false_literal_extras_e_duas_versoes(self):
        self.fonte.gravar(self.pasta)
        gravar_gzip(self.pasta / "inventories.csv.gz", "id,version,set_num\r\n10,1,TESTE-1\r\n11,2,TESTE-1\r\n")
        gravar_gzip(
            self.pasta / "inventory_parts.csv.gz",
            "inventory_id,part_num,color_id,quantity,is_spare,img_url\r\n"
            "10,3001,4,40,False,\r\n"
            '11,3020,0,7,False,"https://exemplo.invalid/a,b.jpg"\r\n'
            "11,3020,0,2,True,\r\n",
        )
        gravar_gzip(
            self.pasta / "parts.csv.gz",
            'part_num,name,part_cat_id,part_material\r\n3020,"Plate 2 x 4, ""Special"" Edition",14,\r\n',
        )

        pacote = self.converter_pasta("TESTE-1", versao=2)

        self.assertEqual(itens(pacote), [("3020", 0, False, 7), ("3020", 0, True, 2)])
        self.assertEqual(pacote["parts"][0]["name"], 'Plate 2 x 4, "Special" Edition')
        self.assertEqual(conjunto(pacote)["inventoryId"], 11)
        self.assertEqual(conjunto(pacote)["inventoryVersion"], 2)
        self.assertEqual(conjunto(pacote)["totals"], {"parts": 7, "spares": 2, "figures": 0})

    def test_colunas_sao_localizadas_pelo_nome(self):
        esperado = self.converter("TESTE-1", "TESTE-2")
        for linhas in self.fonte.linhas.values():
            for campos in linhas:
                campos.reverse()

        obtido = self.converter("TESTE-1", "TESTE-2")

        for secao in ("categories", "colors", "parts", "figures", "sets"):
            self.assertEqual(obtido[secao], esperado[secao])

    def test_coluna_ausente_ou_repetida(self):
        self.fonte.remover_coluna("inventory_parts", "color_id")
        self.recusar("inventory_parts.csv.gz", "color_id")

        self.setUp()
        self.fonte.linhas["colors"][0][-1] = "rgb"
        self.recusar("colors.csv.gz", "rgb")

    def test_linha_com_numero_errado_de_campos(self):
        self.fonte.linhas["inventory_parts"][3].append("a mais")
        self.recusar("inventory_parts.csv.gz, linha 4", "7 campos")

    def test_aspas_sem_fechamento(self):
        self.fonte.gravar(self.pasta)
        gravar_gzip(self.pasta / "part_categories.csv.gz", 'id,name\r\n11,"Bricks\r\n19,Tiles\r\n')
        with self.assertRaisesRegex(catalogo.ErroDeCatalogo, "part_categories.csv.gz, linha 3: não é um CSV válido"):
            self.converter_pasta()

    def test_linhas_em_branco_e_bom_nao_atrapalham(self):
        self.fonte.gravar(self.pasta)
        gravar_gzip(self.pasta / "part_categories.csv.gz", "\ufeffid,name\r\n\r\n11,Bricks\r\n19,Tiles\r\n\r\n")

        self.assertEqual([categoria["id"] for categoria in self.converter_pasta()["categories"]], [11, 19])

    def test_texto_fora_de_utf8(self):
        self.fonte.gravar(self.pasta)
        texto = "id,name\r\n11,Tijolos cerâmicos\r\n19,Tiles\r\n"
        (self.pasta / "part_categories.csv.gz").write_bytes(gzip.compress(texto.encode("latin-1")))
        with self.assertRaisesRegex(catalogo.ErroDeCatalogo, "part_categories.csv.gz: o conteúdo não está em UTF-8"):
            self.converter_pasta()

    def test_gzip_truncado_corrompido_ou_falso(self):
        self.fonte.gravar(self.pasta)
        caminho = self.pasta / "inventory_parts.csv.gz"
        inteiro = caminho.read_bytes()
        estragos = {
            "pela metade": inteiro[: len(inteiro) // 2],
            "sem o fim": inteiro[:-4],
            "com soma errada": inteiro[:-8] + bytes(4) + inteiro[-4:],
            "sem compressão": b"inventory_id,part_num,color_id,quantity,is_spare\r\n",
        }
        for nome, conteudo in estragos.items():
            with self.subTest(nome):
                caminho.write_bytes(conteudo)
                with self.assertRaisesRegex(catalogo.ErroDeCatalogo, "inventory_parts.csv.gz: gzip truncado"):
                    self.converter_pasta()

    def test_arquivo_vazio(self):
        self.fonte.gravar(self.pasta)
        (self.pasta / "themes.csv.gz").write_bytes(b"")
        with self.assertRaisesRegex(catalogo.ErroDeCatalogo, "themes.csv.gz: coluna ausente"):
            self.converter_pasta()

    def test_limite_de_bytes_descompactados(self):
        self.fonte.gravar(self.pasta)
        gravar_gzip(self.pasta / "themes.csv.gz", "id,name\r\n900," + "a" * 100_000)

        self.assertLess((self.pasta / "themes.csv.gz").stat().st_size, 1_000)
        with self.assertRaisesRegex(catalogo.ErroDeCatalogo, "themes.csv.gz: passa do limite de 50.000 bytes"):
            self.converter_pasta(limites=catalogo.Limites(bytes_descompactados=50_000))

    def test_limite_de_linhas(self):
        maior = max(len(linhas) for linhas in self.fonte.linhas.values())

        self.converter(limites=catalogo.Limites(linhas=maior))
        self.recusar(
            f"inventory_parts.csv.gz: passa do limite de {maior - 1} linhas", limites=catalogo.Limites(linhas=maior - 1)
        )


class IdentidadesPreservadas(TesteComFonte):
    def test_zeros_a_esquerda_e_variantes_sao_pecas_diferentes(self):
        codigos = [part_num for part_num, *_ in itens(self.converter())]

        self.assertEqual(sorted(set(codigos)), ["003001", "3001", "3068b", "3068bpr0001"])

    def test_cor_zero_e_cor_desconhecida_sao_cores_como_as_outras(self):
        self.fonte.incluir("inventory_parts", "20,3020,-1,4,False", "20,3020,4,1,False")

        self.assertEqual(
            [item for item in itens(self.converter("TESTE-2"), "TESTE-2") if item[0] == "3020"],
            [("3020", -1, False, 4), ("3020", 0, False, 2), ("3020", 4, False, 1)],
        )

    def test_codigo_fora_do_formato_e_recusado_sem_correcao(self):
        for codigo in ("3001 ", "30/01", "peça", "3" * 65):
            with self.subTest(codigo):
                self.setUp()
                self.fonte.incluir("inventory_parts", f"10,{codigo},4,1,False")
                self.fonte.incluir("parts", f"{codigo},Brick 1 x 1,11")
                self.recusar("código inválido")


class ValoresInvalidos(TesteComFonte):
    def test_quantidade(self):
        for quantidade in ("0", "-1", "", "1.5", " 1", "1_0", "+1", "\u0661", "1000001", "9" * 30):
            with self.subTest(quantidade):
                self.setUp()
                self.fonte.incluir("inventory_parts", f"10,3020,0,{quantidade},False")
                self.recusar("TESTE-1", "inventory_parts.csv.gz, linha 10", "quantity")

    def test_quantidade_de_figuras(self):
        for quantidade in ("0", "-2", "muitas"):
            with self.subTest(quantidade):
                self.setUp()
                self.fonte.alterar("inventory_minifigs", "10", "quantity", quantidade)
                self.recusar("inventory_minifigs.csv.gz, linha 2", "quantity")

    def test_maior_quantidade_aceita_vale_tambem_para_a_soma(self):
        self.fonte.incluir("inventory_parts", "20,3068b,0,999999,False", "20,3068b,0,1,False")
        self.assertIn(("3068b", 0, False, 1_000_000), itens(self.converter("TESTE-2"), "TESTE-2"))

        self.fonte.incluir("inventory_parts", "20,3068b,0,1,False")
        self.recusar("a soma das linhas repetidas passa de 1.000.000", conjuntos=("TESTE-2",))

    def test_booleano_diferente_de_true_ou_false(self):
        for valor in ("false", "TRUE", "f", "0", "", "False "):
            with self.subTest(valor):
                self.setUp()
                self.fonte.incluir("inventory_parts", f"10,3020,0,1,{valor}")
                self.recusar("inventory_parts.csv.gz, linha 10", "is_spare", "True ou False")

                self.setUp()
                self.fonte.alterar("colors", "4", "is_trans", valor)
                self.recusar("colors.csv.gz, linha 4", "is_trans", "True ou False")

    def test_campos_vazios_so_sao_aceitos_onde_nao_fazem_falta(self):
        self.fonte.alterar("sets", "TESTE-1", "img_url", "")
        self.fonte.alterar("themes", "901", "parent_id", "")
        self.fonte.alterar("parts", "3001", "part_material", "")
        self.converter()

        for arquivo, identidade, coluna in (
            ("sets", "TESTE-1", "name"),
            ("sets", "TESTE-1", "year"),
            ("sets", "TESTE-1", "num_parts"),
            ("inventories", "10", "version"),
            ("parts", "3001", "name"),
            ("parts", "3001", "part_cat_id"),
            ("colors", "4", "name"),
            ("colors", "4", "rgb"),
            ("part_categories", "11", "name"),
            ("minifigs", "fig-900001", "name"),
        ):
            with self.subTest(f"{arquivo}.{coluna}"):
                self.setUp()
                self.fonte.alterar(arquivo, identidade, coluna, "")
                self.recusar(f"{arquivo}.csv.gz, linha", coluna)

    def test_nome_longo_demais_ou_com_caractere_de_controle(self):
        for nome in ("a" * 301, "Brick\x00 2 x 4", "Brick\x07"):
            with self.subTest(nome[:12]):
                self.setUp()
                self.fonte.alterar("parts", "3001", "name", nome)
                self.recusar("parts.csv.gz, linha 3: name")

    def test_linha_invalida_de_outro_inventario_nao_interfere(self):
        self.fonte.incluir("inventory_parts", "30,NAO-EXISTE,999,0,talvez")

        self.assertEqual(conjunto(self.converter())["totals"]["parts"], 9)


class ReferenciasEConflitos(TesteComFonte):
    def test_referencia_ausente(self):
        for arquivo, identidade, trecho in (
            ("parts", "3001", "peça 3001 não existe em parts.csv.gz"),
            ("colors", "4", "cor 4 não existe em colors.csv.gz"),
            ("part_categories", "11", "categoria 11 não existe em part_categories.csv.gz"),
            ("minifigs", "fig-900001", "figura fig-900001 não existe em minifigs.csv.gz"),
            ("themes", "900", "tema 900 não existe em themes.csv.gz"),
        ):
            with self.subTest(arquivo):
                self.setUp()
                self.fonte.remover(arquivo, identidade)
                self.recusar("TESTE-1", trecho)

    def test_diagnostico_mostra_todos_os_problemas_por_conjunto(self):
        self.fonte.incluir("inventory_parts", "10,3020,0,0,False", "20,SUMIDA,0,1,False", "20,3020,0,1,sim")

        mensagem = self.recusar("linha 10: quantity", "SUMIDA", "'sim'", conjuntos=("TESTE-1", "TESTE-2"))

        linhas = {linha.split()[0]: linha.split() for linha in mensagem.splitlines() if linha.strip()}
        rejeitadas = {set_num: linhas[set_num][-2] for set_num in ("TESTE-1", "TESTE-2") if set_num in linhas}
        self.assertEqual(rejeitadas, {"TESTE-1": "1", "TESTE-2": "2"})

    def test_lista_longa_de_problemas_e_resumida(self):
        self.fonte.incluir("inventory_parts", *(f"10,SUMIDA-{numero},0,1,False" for numero in range(25)))

        mensagem = self.recusar("SUMIDA-19", "e mais 5.")

        self.assertNotIn("SUMIDA-20", mensagem)

    def test_identidade_com_duas_definicoes(self):
        self.fonte.incluir("parts", "3001,Outro nome,11")

        mensagem = self.recusar("parts.csv.gz: peça 3001 tem duas definições diferentes")

        # As três linhas da peça 3001 contam como conflito, e o aviso aparece uma vez só.
        self.assertRegex(mensagem, r"TESTE-1 +10 v1 +4 +0 +2 +7 +0 +0 +3\n")
        self.assertEqual(mensagem.count("duas definições"), 1)

    def test_repeticao_identica_nao_e_conflito(self):
        self.fonte.incluir("parts", "3001,Brick 2 x 4,11,Outro material")
        self.fonte.incluir("inventories", "10,1,TESTE-1")

        self.assertEqual(conjunto(self.converter())["totals"]["parts"], 9)


class EscolhaDosConjuntos(TesteComFonte):
    def test_conjunto_nao_encontrado(self):
        mensagem = self.recusar("TESTE-9", "7001", conjuntos=("TESTE-1", "TESTE-9", "7001"))

        self.assertNotIn("TESTE-1", mensagem)

    def test_versao_ambigua_lista_as_opcoes(self):
        self.fonte.incluir("inventories", "12,3,TESTE-1", "11,2,TESTE-1")

        self.recusar("TESTE-1", "1, 2 e 3", "--versao-inventario")

    def test_versao_pedida_precisa_existir_em_todos(self):
        self.fonte.incluir("inventories", "11,2,TESTE-1")

        mensagem = self.recusar("TESTE-2: não há a versão de inventário 2", conjuntos=("TESTE-1", "TESTE-2"), versao=2)

        self.assertNotIn("TESTE-1:", mensagem)

    def test_versao_unica_diferente_de_um_dispensa_escolha(self):
        self.fonte.alterar("inventories", "10", "version", "4")

        self.assertEqual(conjunto(self.converter())["inventoryVersion"], 4)

    def test_mesma_versao_em_dois_inventarios(self):
        self.fonte.incluir("inventories", "11,1,TESTE-1")

        self.recusar("TESTE-1", "10 e 11", versao=1)

    def test_conjunto_sem_inventario(self):
        self.fonte.remover("inventories", "10")

        self.recusar("TESTE-1: não há inventário na fonte")

    def test_pacote_composto(self):
        self.recusar("PACOTE-1: contém TESTE-1 e TESTE-2", conjuntos=("PACOTE-1",))

    def test_fazer_parte_de_um_pacote_nao_impede_o_uso(self):
        self.assertEqual(len(self.converter("TESTE-1", "TESTE-2")["sets"]), 2)

    def test_arquivos_ausentes_sao_listados_juntos(self):
        self.fonte.gravar(self.pasta)
        (self.pasta / "colors.csv.gz").unlink()
        (self.pasta / "sets.csv.gz").unlink()

        with self.assertRaises(catalogo.ErroDeCatalogo) as recusa:
            catalogo.Fonte(self.pasta)

        self.assertEqual(str(recusa.exception).splitlines()[1:], ["  sets.csv.gz", "  colors.csv.gz"])

    def test_perfil_fixa_os_conjuntos_e_a_versao_da_referencia(self):
        referencia = json.loads((RAIZ / "docs/validacao/referencia.json").read_text(encoding="utf-8"))
        perfil = catalogo.PERFIS["minecraft-8"]

        self.assertEqual(sorted(perfil.conjuntos), sorted(referencia["inventoryId"]))
        self.assertEqual(perfil.versao, referencia["inventoryVersion"])


class ProcedenciaEIdentificador(TesteComFonte):
    def test_hash_de_cada_arquivo_de_entrada(self):
        hashes = self.converter()["sourceHashes"]

        self.assertEqual(len(hashes), 10)
        for arquivo, sha256 in hashes.items():
            self.assertEqual(sha256, hashlib.sha256((self.pasta / arquivo).read_bytes()).hexdigest())

    def test_data_da_fonte_e_a_mais_recente_em_utc(self):
        # 23:30 do dia 31 em UTC, que em Brasília ainda é dia 31 às 20:30, e 00:30 do dia 1º, que lá é dia 31.
        self.fonte.instantes["parts"] = INSTANTE + UM_DIA + 23 * 3600 + 1800
        self.assertEqual(self.converter()["sourceDate"], "2026-12-31")
        self.fonte.instantes["colors"] = INSTANTE + 2 * UM_DIA + 1800
        self.assertEqual(self.converter()["sourceDate"], "2027-01-01")

    def test_data_informada_vale_mais_que_a_do_gzip(self):
        self.assertEqual(self.converter(data_da_fonte="2025-02-28")["sourceDate"], "2025-02-28")

    def test_sem_nenhuma_data_pede_a_opcao(self):
        self.fonte.instantes = dict.fromkeys(self.fonte.instantes, 0)

        self.recusar("--data-fonte")
        self.assertEqual(self.converter(data_da_fonte="2026-12-30")["sourceDate"], "2026-12-30")

    def test_mesma_entrada_gera_o_mesmo_identificador(self):
        primeiro = self.converter("TESTE-1", "TESTE-2")
        segundo = self.converter("TESTE-2", "TESTE-1")

        self.assertEqual(primeiro["catalogId"], segundo["catalogId"])
        outra_hora = {**primeiro, "generatedAt": "2000-01-01T00:00:00Z"}
        self.assertEqual(primeiro["catalogId"], catalogo.identificador(outra_hora))

    def test_ordem_das_linhas_na_fonte_nao_muda_o_conteudo(self):
        esperado = self.converter("TESTE-1", "TESTE-2")
        sorteio = random.Random(7)
        for nome, (cabecalho, *dados) in self.fonte.linhas.items():
            sorteio.shuffle(dados)
            self.fonte.linhas[nome] = [cabecalho, *dados]

        obtido = self.converter("TESTE-1", "TESTE-2")

        self.assertNotEqual(obtido["sourceHashes"], esperado["sourceHashes"])
        for secao in ("categories", "colors", "parts", "figures", "sets"):
            self.assertEqual(obtido[secao], esperado[secao])

    def test_conteudo_diferente_muda_o_identificador(self):
        original = self.converter()["catalogId"]
        self.fonte.incluir("inventory_parts", "10,3020,0,1,False")

        self.assertNotEqual(self.converter()["catalogId"], original)


if __name__ == "__main__":
    unittest.main()
