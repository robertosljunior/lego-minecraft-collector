# Critérios de aceite e testes

[Plano](PLANO.md) · [Regras](MOTOR.md) · [Catálogo](CATALOGO.md)

## Dois conjuntos de evidências

1. [Casos sintéticos](validacao/casos.json). Dez entradas autocontidas e dois conjuntos fictícios de demonstração. Os códigos de variantes nos testes são entradas de comparação e podem ser sintéticos. Rodar sempre, inclusive sem rede e sem SDK Android. O dado de entrada é o estoque já liberado. Somar chaves repetidas antes de aplicar a regra.
2. [Referência de catálogo](validacao/referencia.json). Dez pares de configuração e alvo obtidos de oito conjuntos reais. Cada código em `available` representa uma cópia completa e disponível. A versão é 1. Reconstituir suas peças do pacote de catálogo e comparar a saída do motor com os campos esperados. Executar quando houver dados locais. Resultados agregados não substituem as listas de entrada.

Nos dois arquivos, `matchedAnyColor` inclui as unidades exatas. A diferença para `matchedExact` é o número de substituições. `missingExactKeys` conta pares de código e cor em falta. Comparar quantidades inteiras antes de formatar. O caso `NO_DIRECT_INVENTORY` não tem percentual. Os testes devem ler os valores esperados de forma independente do código de produção.

## Demonstração com duas caixas

Cadastrar uma cópia disponível e conferida da **Torre de vigia**. Escolher **Ponte pequena**. A torre tem três blocos vermelhos, uma placa preta e uma figura. O bloco azul sobressalente não entra.

| Ação | Exatas | Com outras cores | Figuras atendidas |
| --- | ---: | ---: | ---: |
| Consultar a ponte | 3/5 | 4/5 | 1/2 |
| Adicionar uma peça 3001 azul avulsa | 4/5 | 5/5 | 1/2 |
| Proteger a torre, mantendo a avulsa | 1/5 | 1/5 | 0/2 |
| Simular liberar a torre | 4/5 | 5/5 | 1/2 |
| Cancelar a simulação e reabrir o aplicativo | 1/5 | 1/5 | 0/2 |

A demonstração nunca grava na coleção pessoal. Testar sua saída também quando existirem cópias pessoais de verdade.

## Matriz mínima de P0

| ID | Ação ou falha induzida | Resultado esperado |
| --- | --- | --- |
| M01 | Executar os dez casos sintéticos na JVM. | Correspondência integral. Cada unidade é usada no máximo uma vez. |
| M02 | Embaralhar a ordem de oferta, demanda e caixas. | Mesmos totais e mesmas alocações após ordenação estável. |
| M03 | Gerar estoques pequenos com semente fixa e comparar com uma busca exaustiva independente. | Exatas ≤ flexíveis ≤ demanda. A soma por origem nunca excede sua disponibilidade. |
| M04 | Adicionar uma peça de cor compatível, perder uma e estornar. | Adição não reduz cobertura, perda não a eleva e estorno restaura as quantidades. |
| M05 | Cadastrar duas cópias iguais, proteger apenas uma e marcar perda na outra. | Uma só cópia fornece peças, já descontada a perda. Não permitir saldo negativo. |
| M06 | Pedir uma cópia adicional de conjunto possuído e excluir a própria cópia do cálculo. | Excluir somente a origem indicada. Ranking sem uso duplo dentro de cada alvo. |
| M07 | Ativar “Só conferidas” e alternar duas simulações rapidamente. | Respeitar filtro e mostrar só o último cálculo. Banco inalterado. |
| M08 | Simular liberação de duas origens capazes de suprir a mesma falta. | Ganho conjunto limitado à demanda restante. |
| D01 | Importar duas vezes, interromper a terceira importação e reabrir. | Mesmo catálogo utilizável, nenhuma cópia adicionada ou perdida. |
| D02 | Fornecer CSV com vírgula entre aspas, `False` literal, extras e duas versões. | Parser preserva o texto, seleciona uma versão e não soma extras. |
| D03 | Injetar arquivo truncado, schema desconhecido, quantidade inválida, ID duplicado, cor ausente ou pacote excessivo. | Rejeitar com mensagem útil, sem substituir o catálogo. |
| D04 | Criar nova revisão quando uma cópia anterior tem perdas. | Cópia continua na revisão original com seus ajustes. |
| D05 | Simular duplo toque, repetição da mesma operação e reinício do processo. | Gravação única e recuperação consistente. |
| R01 | Comparar os cinco alvos com as três origens e depois com 21137 protegido. | Dez resultados exatos e flexíveis, chaves em falta e figuras conforme referência. |
| R02 | Abrir 21113, peça 6141, cor 297, usando as três origens. | Oito necessárias, quatro disponíveis de 21137, quatro faltantes. |
| U01 | Completar a demonstração em modo avião, em celular e tablet. | Todos os passos acessíveis e persistência comprovada. |
| U02 | Usar fonte a 200%, TalkBack, rotação, tema escuro e consulta sem acentos. | Ler quantidades, achar conjuntos e desfazer ações sem depender de cores. |
| U03 | Compartilhar faltas em ambos os modos. | Prévia coerente com o modo, figuras separadas e nenhum nome de caixa, caminho ou dado pessoal. |
| U04 | Consultar inventário com zero peças ou figuras desconhecidas. | Não anunciar montagem completa por ausência de informação. |

## Desempenho e registro

Medir separadamente tempo de importação, recomputação do ranking e abertura de detalhe. Registrar o aparelho, versão do Android, quantidade de linhas e o percentil 95 de pelo menos 30 repetições após aquecimento. A meta inicial de interação é recalcular o ranking de 200 alvos em até 500 ms no tablet de referência, sem bloquear a interface. Uma amostra sintética de carga deve ser identificada como tal. Esses valores são objetivos de ensaio.

Ao implementar, criar `docs/PROGRESSO.md` com etapa, arquivos alterados, comando executado, resultado, impedimentos e próximo passo. Usar **passou**, **falhou** ou **não executado**. Se o SDK, dispositivo ou CSV não estiver disponível, registrar exatamente a lacuna. Separar validação do código, compilação do APK e teste físico. Preservar os resultados anteriores relevantes sem publicar logs com dados locais ou credenciais.

## Portões para evolução

- **Para separar peças** · comprovar o fluxo de P0, depois testar reserva concorrente da última unidade, cancelamento, interrupção e remontagem.
- **Para ampliar a base** · testar pacotes compostos, inventários alternativos e restauração de backup em banco novo.
- **Para reconhecer fotos** · comparar precisão e tempo com a busca manual em um conjunto de teste separado. Uma sugestão jamais aumenta o estoque sem confirmação.
