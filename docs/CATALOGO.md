# Catálogo e reprodução dos resultados

[Plano](PLANO.md) · [Referência em JSON](validacao/referencia.json) · [Motor](MOTOR.md)

## Fontes e limites

Usar os [arquivos CSV do Rebrickable](https://rebrickable.com/downloads/) para o recorte pessoal. Consultar os [termos da fonte](https://rebrickable.com/terms/) antes de distribuir dados ou imagens. O repositório guarda métricas agregadas, identificadores, hashes e exemplos sintéticos. O MVP deve funcionar com um pacote preparado localmente pelo usuário. Não publicar o pacote gerado, os arquivos brutos, fotos, manuais ou credenciais.

Os [manuais oficiais](https://www.lego.com/pt-br/service/building-instructions) ajudam a confirmar número, título em português e total de caixa. Referenciar a página de cada produto por link externo. O catálogo de peças usa os identificadores da origem. Não presumir equivalência com o número de elemento LEGO, o identificador da BrickLink ou o código de barras.

## Recorte inicial verificável

Inventários de versão 1 consultados em 30/12/2026. O recorte foi deliberadamente limitado a modelos sem subconjuntos e com descrição de peças e minifiguras suficiente para o teste.

| Código | Inventário | Papel na simulação | Peças diretas | Extras excluídos | Figuras inteiras | Total declarado na caixa |
| --- | ---: | --- | ---: | ---: | ---: | ---: |
| 21137-1 | 19076 | Origem | 2.822 | 52 | 6 | 2.863 |
| 21188-1 | 135595 | Origem | 1.233 | 37 | 6 | 1.252 |
| 21262-1 | 223321 | Origem | 451 | 0 | 3 | 462 |
| 21113-1 | 6539 | Alvo | 243 | 11 | 2 | 249 |
| 21169-1 | 87826 | Alvo | 524 | 22 | 4 | 542 |
| 21133-1 | 17068 | Alvo | 495 | 0 | 2 | 502 |
| 21128-1 | 6236 | Alvo | 1.528 | 0 | 9 | 1.600 |
| 21136-1 | 19201 | Alvo | 1.114 | 0 | 2 | 1.122 |

**Por que 495 peças e duas figuras em uma caixa de 502?** Neste recorte, expandir as duas figuras de 21133 resulta em sete componentes. A política `DIRECT_PARTS_FIGURES_SEPARATE_V1` preserva essas figuras como unidades inteiras e compara as 495 peças diretas. Não somar os componentes à figura montada. Evitar usar `sets.num_parts` como denominador.

## Conversor local

`tools/catalogo.py` é uma ferramenta pequena em Python 3.11 ou mais recente, só com biblioteca padrão. Consome arquivos locais, funciona sem conta e produz um JSON compacto, legível no Android pelo seletor de documentos. Uma pessoa prepara o pacote no computador uma vez. Depois pode copiá-lo para o aparelho. Para caber em máquinas com pouco espaço, lê os arquivos compactados em fluxo e dispensa um banco global.

Baixar os dez arquivos da tabela para `dados/brutos`, que o Git ignora, sem renomear nem descompactar. Depois executar na raiz do projeto.

```text
python tools/catalogo.py --entrada dados/brutos --saida dados/catalogo-v1.json --perfil minecraft-8
python tools/conferir_referencia.py
python -m unittest discover -s tools/tests
```

| Arquivo disponibilizado pela fonte | Uso |
| --- | --- |
| [sets](https://cdn.rebrickable.com/media/downloads/sets.csv.gz) e [themes](https://cdn.rebrickable.com/media/downloads/themes.csv.gz) | Identidade, nome original, ano, tema e total declarado |
| [inventories](https://cdn.rebrickable.com/media/downloads/inventories.csv.gz) | Relação `set_num → version → id` |
| [inventory_parts](https://cdn.rebrickable.com/media/downloads/inventory_parts.csv.gz) | `inventory_id, part_num, color_id, quantity, is_spare` |
| [parts](https://cdn.rebrickable.com/media/downloads/parts.csv.gz), [part_categories](https://cdn.rebrickable.com/media/downloads/part_categories.csv.gz) e [colors](https://cdn.rebrickable.com/media/downloads/colors.csv.gz) | Descrição, categoria, cor, RGB e transparência |
| [inventory_minifigs](https://cdn.rebrickable.com/media/downloads/inventory_minifigs.csv.gz) e [minifigs](https://cdn.rebrickable.com/media/downloads/minifigs.csv.gz) | Quantidade e identidade de cada figura |
| [inventory_sets](https://cdn.rebrickable.com/media/downloads/inventory_sets.csv.gz) | Identificação de pacotes que exigem expansão |

Sequência de processamento.

1. Ler `.csv.gz` com parser CSV real, cabeçalho, UTF-8 e suporte a aspas, vírgulas e campos vazios. Validar colunas por nome. Calcular SHA-256 de cada arquivo de entrada. Limitar tamanho processado e contagem de linhas, hoje em 512 MiB descompactados e 5 milhões de linhas por arquivo.
2. Selecionar os `set_num` e sua versão de inventário. O perfil `minecraft-8` fixa os oito conjuntos do recorte e a versão 1. Preservar `-1` do conjunto. A edição no código e a versão da lista de peças são campos distintos. Não concatenar versões. Em caso de ambiguidade, exigir uma escolha explícita e rejeitar com diagnóstico que liste as versões.
3. Verificar dependências em `inventory_sets`. Recusar comparação parcial para um pacote composto. Para os demais, selecionar peças e figuras pelos IDs de inventário. Processar `inventory_parts` uma única vez, mantendo apenas as linhas do recorte.
4. Converter `True` e `False` de forma explícita. Agregar as linhas com a mesma identidade, mantendo extras separados. Validar quantidades positivas, figuras e referências a peças, cores e categorias. Manter nomes originais, apenas com espaços repetidos e caracteres invisíveis removidos, e aliases PT-BR opcionais.
5. Gravar identidades, nomes, quantidades, procedência e totais de conferência. Ordenar arrays por chaves estáveis. Criar arquivo temporário, validar por nova leitura e só então mover para o destino. Evitar URLs de imagens, caminhos locais e dados da coleção.
6. Emitir um diagnóstico por conjunto com quantidade de peças diretas, extras, figuras, linhas agregadas, linhas rejeitadas e conflitos. Nunca substituir uma ausência por um inventário inventado.

Um único problema no recorte recusa o pacote inteiro. O diagnóstico cita o arquivo e a linha, o destino anterior continua intacto e o comando termina com código diferente de zero.

| Opção do conversor | Efeito |
| --- | --- |
| `--perfil minecraft-8` | Os oito conjuntos do recorte, com inventário versão 1 |
| `--perfil minecraft-todos` | Tema Minecraft completo, exceções verificadas de outros temas, versão mais recente de cada inventário e expansão de pacotes compostos |
| `--conjuntos 21137-1 21188-1` | Os códigos informados, no lugar do perfil |
| `--versao-inventario 2` | A versão usada em todos os códigos de `--conjuntos`. Necessária quando a fonte tem mais de uma |
| `--data-fonte 2026-12-30` | A data dos arquivos. Sem esta opção, vale a data UTC mais recente gravada nos cabeçalhos gzip. Necessária se nenhum a trouxer |

**Nomes em português.** `tools/nomes_pt_br.json` reúne nomes escritos por este projeto: conjuntos, cores e categorias por código e peças por regra. Uma regra como `Plate Round {m} with Solid Stud` só vale quando casa o nome inteiro. `{m}` é uma medida e `{n}` é um número inteiro. Sem regra, `namePt` fica ausente e o app mostra o nome original. Duas peças do pacote nunca terminam com o mesmo nome em português. Se a tradução coincidir, ela fica com a peça de nome original mais curto, ou com nenhuma em caso de empate. As outras mantêm o original, que é o que as distingue. Mudar um nome muda o `catalogId`.

**Conferência dos resultados.** `tools/conferir_referencia.py` não usa o conversor nem o motor. Soma o pacote por SQL em memória, compara os dez casos de [referencia.json](validacao/referencia.json) campo a campo e só termina com sucesso se todos coincidirem. Hash ou inventário diferente é informado, sem reprovar.

**Testes.** São offline e geram os CSV mínimos em pasta temporária, inclusive com vírgula em uma descrição. Os que conferem o pacote real são pulados quando `dados/catalogo-v1.json` não existe.

## Contrato de importação no Android

| Seção do pacote | Campos indispensáveis |
| --- | --- |
| Metadados | `schemaVersion`, `source`, `sourceDate`, `policy`, `sourceHashes`, `catalogId` |
| Catálogo auxiliar | `parts` com código, nome e categoria, `colors` com ID, nome, RGB e transparência, `figures` com ID e nome |
| Conjuntos | `setNum`, `name`, `year`, `themeId`, `declaredParts`, `inventoryId` e `inventoryVersion` |
| Conteúdo por conjunto | `parts` com `partNum, colorId, quantity, isSpare` e `figures` com `figNum, quantity` |

Derivar `catalogId` do conteúdo normalizado em ordem estável, excluindo o próprio ID e a hora de geração. Validar o identificador no aparelho. Tratar a entrada como dados não confiáveis. Limitar o pacote inicial a 10 MiB e rejeitar versões desconhecidas, chaves duplicadas após normalização, referências quebradas, quantidades absurdas e conteúdo incompleto. Informar o primeiro erro e preservar o catálogo anterior. Importar o mesmo pacote duas vezes deve ser uma operação sem efeito na segunda vez.

Separar **catálogo disponível** de **coleção possuída**. Ao importar nova revisão, preservar as linhas antigas ainda referenciadas por cópias, perdas ou sessões. Uma atualização exige prévia do que mudaria para migrar uma cópia. Até lá, ela continua vinculada à revisão original.

## Reprodução e evolução

O arquivo de referência traz os hashes dos CSV compactados, oito IDs de inventário e dez resultados. O cenário A libera as três origens. O cenário B mantém 21137 protegido. Para cada alvo, conferir quantidades exatas, chaves faltantes, cores livres e figuras. Os resultados foram conferidos com contagens em memória e agregações SQL independentes.

Se o hash de um arquivo mudar, registrar a diferença. Um arquivo completo pode mudar sem afetar os oito inventários. Comparar o recorte e os totais antes de propor uma nova referência. Caso faltem os dados históricos, identificar a execução como comparação com outra revisão. Nunca ajustar o motor ou atualizar valores esperados automaticamente para forçar a aprovação.

## Perfil Minecraft completo

```powershell
python tools/catalogo.py --entrada dados/brutos --saida dados/catalogo-minecraft-completo.json --perfil minecraft-todos
python tools/conferir_referencia.py --pacote dados/catalogo-minecraft-completo.json
```

- Identificar o tema Minecraft pelo nome e percorrer seus descendentes. O ID 576 é **LEGO Ideas and CUUSOO**, e não um segundo tema Minecraft: incluir somente o Micro World `21102-1` desse tema, não os demais sets Ideas.
- Identificar o calendário do Advento Minecraft pelo nome (por exemplo, [21280](https://www.lego.com/en-us/service/building-instructions/21280)). Incluir as cinco entradas BrickHeadz `41612-1`, `40624-1`, `40625-1`, `40625-2` (edição assinada) e `40626-1` e a coleção `5004192-1`. Os códigos estão declarados no conversor. Não incluir cards/álbuns nem todo o tema BrickHeadz/Ideas.
- Descobrir também coleções externas formadas **exclusivamente** por conjuntos já identificados. A seleção depende das relações em `inventory_sets`, inclusive quando um kit foi vendido dentro de um livro. Pacotes mistos não entram por inferência.
- Escolher a maior versão de cada inventário, sem misturar versões e sem resolver ambiguidades silenciosamente. Expandir dependências recursivamente, somando o conteúdo direto e o de cada filho pela quantidade. Recusar ciclos, dependências além de 32 níveis, filhos sem conteúdo conhecido e quantidades inválidas.
- Preservar as peças, sobressalentes e minifiguras em contagens separadas. A caixa composta é um conjunto com lista expandida, sem incluir separadamente seus filhos de fora do recorte no catálogo. Ao cadastrar a coleção, não cadastrar o pacote e seus mesmos filhos como cópias adicionais: isso duplicaria o estoque físico.
- Não inventar peças para conjuntos ainda sem inventário detalhado. Se houver ID de inventário, o registro sem conteúdo permanece no catálogo, mas indisponível para comparação; se não houver ID, o número e os códigos omitidos aparecem no diagnóstico. A validação, o limite de 10 MiB e o contrato v1 não foram alterados.

### Resultado nos arquivos de 30/12/2026

| Métrica | Resultado |
| --- | ---: |
| Registros identificados com ID de inventário | 232 |
| Com peças ou minifiguras | 222 |
| Sem conteúdo detalhado | 10 |
| Peças distintas | 871 |
| Cores distintas | 64 |
| Minifiguras distintas | 295 |
| Tamanho JSON | 1.407.935 bytes |
| Casos de referência reproduzidos | 10/10 |
| Inventários conferidos contra os CSVs, incluindo agregações dos 10 pacotes compostos | 232/232 |
| Testes Python (com pacote de referência gerado) | 117/117 |

O catalogId gerado foi `3d1972908d22deaf30e4e541ee281825f0522d7a5697d8caba723ea9e3270e70`. A geração foi executada com os dez CSVs fornecidos pelo proprietário do projeto.

Os registros sem conteúdo incluem os nove sets de 2027 já cadastrados na fonte e `L0002255-1` (2026). O catálogo é um recorte de tudo que a fonte disponibiliza nesta data, não uma alegação de que todos os lançamentos futuros já têm inventário. Nenhuma base integral ou JSON real novo é publicado nesta revisão.
