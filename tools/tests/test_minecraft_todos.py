"""Cobertura do perfil Minecraft completo, sem depender da rede."""
from __future__ import annotations

import json
from apoio import TesteComFonte, catalogo, conjunto, itens


class MinecraftTodos(TesteComFonte):
    def preparar_temas(self):
        self.fonte.alterar("themes", "900", "name", "Minecraft")
        self.fonte.incluir("themes", "576,LEGO Ideas and CUUSOO,", "610,Brickheadz,", "902,Outros,")
        self.fonte.incluir("sets", "IDEAS-1,Submarino,2024,576,5", "21102-1,Micro World,2012,576,0",
                           "40624-1,Alex,2023,610,0", "FORA-1,Outro modelo,2024,902,0",
                           "SEM-1,Sem inventário,2026,901,0",
                           "COLECAO-1,Kit de dois,2025,902,0", "MISTO-1,Mistura,2025,902,0")
        self.fonte.incluir("inventories", "40,1,IDEAS-1", "41,1,21102-1", "42,1,40624-1", "43,1,FORA-1",
                           "44,1,COLECAO-1", "45,1,MISTO-1")
        self.fonte.incluir("inventory_sets", "44,TESTE-2,3", "45,TESTE-1,1", "45,FORA-1,1")
        self.fonte.gravar(self.pasta)

    def test_descobre_subtemas_excecoes_e_colecoes_sem_ideias_inteiro(self):
        self.preparar_temas()
        incluidos, faltam = catalogo.descobrir_minecraft(catalogo.Fonte(self.pasta))
        self.assertEqual(incluidos, ["21102-1", "40624-1", "COLECAO-1", "PACOTE-1", "TESTE-1", "TESTE-2"])
        self.assertEqual(faltam, ["SEM-1"])

    def test_a_versao_mais_recente_e_independente_para_cada_kit(self):
        self.fonte.incluir("inventories", "101,2,TESTE-1")
        self.fonte.incluir("inventory_parts", "101,3001,4,9,False")
        p = self.converter("TESTE-1", "TESTE-2", versao="mais-recente", expandir_compostos=True)
        self.assertEqual(conjunto(p, "TESTE-1")["inventoryId"], 101)
        self.assertEqual(conjunto(p, "TESTE-2")["inventoryVersion"], 1)
        self.assertEqual(conjunto(p, "TESTE-1")["totals"]["parts"], 9)

    def test_expansao_multiplas_copias_preserva_extras_e_figuras(self):
        p = self.converter("PACOTE-1", "TESTE-2", versao="mais-recente", expandir_compostos=True)
        self.assertEqual(conjunto(p, "PACOTE-1")["totals"], {"parts": 15, "spares": 1, "figures": 2})
        self.assertEqual(conjunto(p, "TESTE-2")["totals"]["parts"], 3)
        self.assertEqual([x for x in itens(p, "PACOTE-1") if x[0] == "3020"], [("3020", 0, False, 4)])
        self.assertEqual({s["setNum"] for s in p["sets"]}, {"PACOTE-1", "TESTE-2"})
        catalogo.validar_pacote(json.dumps(p, ensure_ascii=False).encode())

    def test_expansao_aninhada_e_conteudo_proprio(self):
        self.fonte.incluir("sets", "PACOTE-2,Duas caixas,2025,900,0")
        self.fonte.incluir("inventories", "31,1,PACOTE-2")
        self.fonte.incluir("inventory_sets", "31,PACOTE-1,2")
        self.fonte.incluir("inventory_parts", "31,3001,4,1,False")
        p = self.converter("PACOTE-2", versao="mais-recente", expandir_compostos=True)
        self.assertEqual(conjunto(p, "PACOTE-2")["totals"], {"parts": 31, "spares": 2, "figures": 4})
        self.assertEqual(len(p["sets"]), 1)

    def test_ciclo_recusado(self):
        self.fonte.incluir("inventory_sets", "10,PACOTE-1,1")
        self.recusar("ciclo de subconjuntos", conjuntos=("PACOTE-1",), versao="mais-recente", expandir_compostos=True)

    def test_filho_sem_conteudo_recusado(self):
        self.fonte.remover("inventory_parts", "20")
        self.recusar("sem conteúdo conhecido", conjuntos=("PACOTE-1",), versao="mais-recente", expandir_compostos=True)

    def test_colisao_na_ultima_versao_recusada(self):
        self.fonte.incluir("inventories", "101,2,TESTE-1", "102,2,TESTE-1")
        self.recusar("versão 2", conjuntos=("TESTE-1",), versao="mais-recente", expandir_compostos=True)
