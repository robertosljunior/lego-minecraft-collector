# Contratos entre conversor, app e domínio

[Plano](PLANO.md) · [Motor](MOTOR.md) · [Catálogo](CATALOGO.md) · [Arquitetura](ANDROID.md) · [Testes](TESTES.md)

Decisões combinadas antes da implementação da versão 0.1. Quem altera um contrato atualiza este arquivo, os dois lados e os testes na mesma mudança.

## 1. Pacote de catálogo, versão 1

Arquivo JSON compacto em UTF-8, sem BOM, com no máximo 10 MiB e 1.000.000 de valores. É produzido por `tools/catalogo.py` e lido pelo app. O pacote de demonstração em `app/src/main/assets/demonstracao.json` usa o mesmo formato e passa pelo mesmo importador.

```json
{
  "schemaVersion": 1,
  "catalogId": "64 dígitos hexadecimais minúsculos",
  "source": "https://rebrickable.com/downloads/",
  "sourceDate": "2026-12-30",
  "policy": "DIRECT_PARTS_FIGURES_SEPARATE_V1",
  "sourceHashes": {"colors.csv.gz": "64 dígitos hexadecimais minúsculos"},
  "generatedAt": "2026-12-31T03:40:00Z",
  "categories": [{"id": 11, "name": "Bricks", "namePt": "Blocos"}],
  "colors": [{"id": 4, "name": "Red", "namePt": "Vermelho", "rgb": "C91A09", "isTrans": false}],
  "parts": [{"partNum": "3001", "name": "Brick 2 x 4", "namePt": "Bloco 2 × 4", "categoryId": 11}],
  "figures": [{"figNum": "fig-000001", "name": "Nome original"}],
  "sets": [{
    "setNum": "21137-1", "name": "The Mountain Cave", "namePt": "A Caverna da Montanha",
    "year": 2017, "themeId": 577, "declaredParts": 2863, "inventoryId": 19076, "inventoryVersion": 1,
    "totals": {"parts": 2822, "spares": 52, "figures": 6},
    "parts": [{"partNum": "3001", "colorId": 4, "quantity": 3, "isSpare": false}],
    "figures": [{"figNum": "fig-000001", "quantity": 1}]
  }]
}
```

| Regra | Valor |
| --- | --- |
| Códigos `partNum`, `figNum`, `setNum` | `[A-Za-z0-9._-]{1,64}`, preservados sem alteração |
| Nomes | 1 a 300 caracteres, sem caracteres de controle, sem espaços nas pontas. O conversor junta espaços repetidos |
| `namePt` | Opcional em categorias, cores, peças, figuras e conjuntos. Ausente quando não há tradução. Nunca vazio |
| `generatedAt` | Opcional, em UTC e no formato do exemplo. Fora do identificador |
| `null` em `namePt` ou `generatedAt` | O conversor nunca escreve e a validação em Python recusa. O aplicativo lê como ausente, sem mudar o identificador |
| `quantity` | Inteiro de 1 a 1.000.000 |
| `declaredParts`, `year`, `themeId`, `inventoryId`, `inventoryVersion` | Inteiros não negativos. `inventoryId` e `inventoryVersion` começam em 1. O conversor limita todos a 2.147.483.647; o aplicativo guarda `inventoryId` em 64 bits |
| `rgb` | Seis dígitos hexadecimais maiúsculos |
| Chaves únicas | Categoria, cor, peça, figura e conjunto por identidade. No conjunto, `(partNum, colorId, isSpare)` e `figNum` |
| Referências | Toda peça aponta para uma categoria. Toda linha aponta para peça, cor ou figura do catálogo auxiliar |
| `totals` | Precisa coincidir com a soma das linhas. `figures` é `null` se as figuras forem desconhecidas |
| `sets[].figures` | Lista vazia afirma que não há figuras. `null` significa **não verificadas**. O campo é obrigatório |
| `sets[].parts` | Obrigatório. Vazio significa **inventário indisponível**, nunca montagem completa |
| `sourceHashes` | Um SHA-256 por arquivo de entrada. O nome do arquivo segue a regra dos códigos. Vazio só nos exemplos fictícios. No máximo 100 |
| Campos desconhecidos | Recusados na versão 1 |

### Identificador do catálogo

`catalogId` é o SHA-256, em hexadecimal minúsculo, do texto canônico abaixo em UTF-8. Cada linha termina em LF e separa os campos por tabulação. Opcional ausente vira campo vazio. Booleano vira `0` ou `1`. Inteiros em decimal, sem zeros à esquerda. A ordem usa comparação numérica para inteiros e por ponto de código para textos.

```text
pacote <schemaVersion> <policy> <source> <sourceDate>
hash <arquivo> <sha256>                                        por arquivo
categoria <id> <name> <namePt>                                 por id
cor <id> <name> <namePt> <rgb> <isTrans>                       por id
peca <partNum> <name> <namePt> <categoryId>                    por partNum
figura <figNum> <name> <namePt>                                por figNum
conjunto <setNum> <name> <namePt> <year> <themeId> <declaredParts> <inventoryId> <inventoryVersion>   por setNum
item <setNum> <partNum> <colorId> <isSpare> <quantity>         depois do seu conjunto, por partNum, colorId, isSpare
minifigura <setNum> <figNum> <quantity>                        depois dos itens, por figNum
minifiguras-desconhecidas <setNum>                             no lugar de minifigura, se figures for null
```

Conferência cruzada: o pacote `app/src/main/assets/demonstracao.json` tem o identificador `d6ea627bf8b93b101cdf2971ed4bfd97842b877114a2e9c8398689e1394c86b5`. O conversor em Python e o importador em Kotlin precisam chegar ao mesmo valor.

O app recalcula o identificador e recusa divergência. A ordem dos arrays no arquivo não interfere, mas o conversor grava tudo na ordem canônica.

### Recusas do importador

A mensagem traz o primeiro erro, em português, com o código afetado. O catálogo ativo e a coleção não mudam.

| Código | Quando |
| --- | --- |
| `ARQUIVO_GRANDE` | Mais de 10 MiB, verificado durante a leitura, ou mais de 1.000.000 de valores. Também quando falta memória para ler |
| `ARQUIVO_ILEGIVEL` | Vazio, truncado, não é JSON, tipo errado, campo ausente ou desconhecido |
| `VERSAO_DESCONHECIDA` | `schemaVersion` diferente de 1. Verificado antes dos demais campos |
| `POLITICA_DESCONHECIDA` | `policy` diferente de `DIRECT_PARTS_FIGURES_SEPARATE_V1` |
| `CAMPO_INVALIDO` | Código, nome, data, hash, cor ou número fora do formato |
| `QUANTIDADE_INVALIDA` | Zero, negativa ou acima do limite |
| `DUPLICADO` | Chave repetida |
| `REFERENCIA_QUEBRADA` | Peça, cor, figura ou categoria citada e ausente |
| `TOTAL_DIVERGENTE` | `totals` diferente da soma |
| `IDENTIFICADOR_DIVERGENTE` | `catalogId` não corresponde ao conteúdo |
| `SEM_CONJUNTOS` | Nenhum conjunto no pacote |

## 2. Domínio

API pública de `:core`, em `br.com.colecionador.core`. Os nomes seguem [ANDROID.md](ANDROID.md#contratos-de-domínio).

| Função | Resultado |
| --- | --- |
| `montarEstoque(copias, ajustes, avulsas, filtro)` | `Estoque` com origens liberadas e retidas, com motivo |
| `Estoque.com(alteracoes)` | Outro cenário a partir da mesma fotografia |
| `comparar(estoque, alvo, modo)` | `Comparacao` com os dois modos calculados, estimativa e `Situacao` |
| `detalhar(estoque, alvo, modo)` | `Detalhamento` por linha, por figura e por origem (`coletas`) |
| `simular(estoqueBase, alteracoes, alvo, modo)` | `Simulacao` com antes, depois e ganho |
| `ganhosPorLiberacao(estoque, alvo, modo)` | Ganho individual de cada cópia protegida |
| `classificar(estoque, candidatos, filtros)` | Ranking, candidatos sem figuras verificadas e candidatos sem inventário |
| `localizarPecas(estoque)`, `localizarFiguras(estoque)` | Onde está cada item do patrimônio, inclusive o protegido |

Decisões que a documentação do motor deixa em aberto:

- A alocação exata usa a mesma ordem das sobras: avulsas antes de cópias e depois o identificador da origem. A marca de **estimativa** aparece quando alguma unidade dessa alocação vem de origem não conferida.
- **Só conferidas** vale para cópias e para lotes avulsos. Liberar uma cópia na simulação retira só a proteção; o filtro continua valendo.
- Alterações temporárias que citam uma cópia já removida são ignoradas.
- As figuras desconhecidas de uma cópia não fornecem unidades.

## 3. Persistência

Dois bancos Room com o mesmo esquema: `pessoal.db` e `demonstracao.db`. Nenhuma consulta atravessa os dois. Sair ou reiniciar a demonstração nunca abre o banco pessoal para escrita.

| Tabela | Conteúdo e regras |
| --- | --- |
| `catalogo` | Metadados de cada pacote importado. Um único ativo |
| `revisao_conjunto` | Um registro por conteúdo distinto de conjunto. `conteudoHash` único. `disponivel` indica presença no catálogo ativo |
| `composicao_peca` | Única por revisão, código, cor e indicador de sobressalente |
| `composicao_figura` | Única por revisão e código |
| `categoria`, `cor`, `peca`, `figura` | Nomes por identidade da fonte. Atualizados na importação, nunca apagados enquanto houver uso |
| `copia` | UUID, revisão exata, localização, proteção, conferência. Remoção marcada para permitir desfazer |
| `correcao` | Livro de movimentos por cópia: operação, item, perda com sinal, motivo, sequência e estorno único |
| `lote_avulso` | UUID, item, quantidade, localização, conferência e nomes no momento do cadastro |
| `operacao` | Identificadores já aplicados. Repetir a mesma operação não tem efeito |
| `favorito`, `preferencia` | Escolhas de montagem do escopo atual |

**Revisão de conjunto.** `conteudoHash` cobre `setNum`, `inventoryId`, `inventoryVersion`, itens e figuras. Um pacote novo com o mesmo conteúdo reaproveita a revisão. Se o conteúdo mudou, nasce outra revisão e as cópias antigas continuam na original, com seus ajustes. Revisões sem uso e fora do catálogo ativo são apagadas na importação. Uma revisão citada por uma cópia, mesmo removida e ainda recuperável, é preservada.

**Importação.** Leitura limitada, validação completa em memória e uma única transação de escrita. Interromper em qualquer ponto mantém o catálogo anterior. O catálogo ativo é substituído: conjuntos ausentes do pacote novo saem da busca e do ranking, sem afetar as cópias. O app mostra essa prévia antes de trocar um catálogo já existente.

**Escrita.** Toda ação recebe um identificador antes da gravação. Cadastrar várias cópias é uma transação, com no máximo 100 cópias por pedido. Correções são rejeitadas se o saldo sair do intervalo entre zero e a base ou se a revisão da cópia não tiver o item. Um estorno é outra linha do livro, com sinal contrário. Cada correção aceita um só, e um estorno não pode ser estornado.

**Remoção.** Cópias e lotes removidos podem ser restaurados como estavam. Os removidos há mais de 30 dias são descartados de vez na importação de um catálogo, antes da limpeza das revisões sem uso.
