# Motor de inventário

[Plano](PLANO.md) · [Fonte dos itens](CATALOGO.md) · [Casos executáveis](validacao/casos.json)

## O que está sendo contado

- Uma **peça direta** é uma unidade listada em `inventory_parts` do inventário escolhido, com `is_spare=false`. Chave exata `(part_num, color_id)`. Preservar letras, zeros iniciais, variantes e estampas. O código de cor `0` é válido.
- Uma **minifigura** é uma unidade inteira por `fig_num` em `inventory_minifigs`. Comparar quantidades à parte. A versão 0.1 não expande uma figura em componentes.
- Uma **cópia** é um exemplar físico com identidade própria, inventário e revisão fixados, localização, proteção e estado de conferência. Uma cópia pode ter perdas. Uma montagem protegida continua visível no patrimônio.
- Um **lote avulso** representa unidades físicas fora das cópias. Registrar um lote somente ao adquirir ou identificar material adicional. Uma peça retirada de uma cópia exige transferência atômica para não contá-la duas vezes.
- A **projeção** de um alvo é descartável. Comparar, favoritar ou simular desmontagem não movimenta a coleção.

## Estoque livre

Cada origem fornece uma quantidade por chave. As equações abaixo se aplicam também a figuras no espaço de chaves próprio.

```text
base da cópia = requisitos da revisão vinculada
saldo na cópia = base − perdas − saídas líquidas
liberado = saldo na cópia se disponível e permitida pelo filtro, ou zero
estoque livre = soma das origens liberadas + avulsas disponíveis − reservas ativas
```

Em P0, reservas valem zero. Se não houver transferência na interface, permitir somente corrigir perdas e registrar avulsas independentes. Uma simulação altera o conjunto de origens liberadas em memória. Ignorar cópias não conferidas quando o filtro correspondente estiver ativo. Marcar estimativa se a parcela contabilizada usar origem presumida.

Validar quantidades inteiras com limites, usar somas verificadas de 64 bits e rejeitar operações que gerariam saldo negativo. Garantir idempotência por operação de escrita. Sobressalentes ficam fora da oferta e da demanda. Uma sobra fisicamente confirmada pode ser cadastrada uma única vez como avulsa.

## Comparar um alvo

Agrupar linhas repetidas da mesma chave antes de comparar. Para cada chave `k`, usar `D` para a demanda, `S` para o estoque e `E` para a correspondência exata.

```text
E[k] = mínimo(D[k], S[k])
pendência[k] = D[k] − E[k]
sobra[k] = S[k] − E[k]
FaltamExatas = soma(pendência)
TiposEmFalta = quantidade de chaves com pendência positiva
CoberturaExata = soma(E) / soma(D)
```

A soma considera unidades físicas. Quatro unidades da mesma peça na mesma cor pesam quatro no numerador e uma na contagem de tipos. Se a demanda de peças diretas for zero, exibir **Inventário indisponível** e excluir do ranking. Quando faltarem dados de figuras, exibir **Figuras não verificadas** e impedir a indicação de conjunto completo.

### Cores alternativas

1. Satisfazer **todas** as correspondências exatas de um código antes de remanejar cores.
2. Para cada `part_num`, somar suas pendências e suas sobras de todas as cores. A quantidade adicional utilizável é o menor desses dois totais.
3. Distribuir somente as sobras, abatendo cada unidade do saldo daquela origem. Ordem estável por cor demandada, cor oferecida, lote avulso antes de cópia e ID da origem. Mostrar a cor requerida e a oferecida.
4. Manter o relatório de cor exata. Na simulação alternativa, `atendidas = exatas + substituídas`. Recusar troca entre códigos diferentes, inclusive entre peças lisas e estampadas.

Como verificação independente, quando todas as trocas de cor são permitidas, o total flexível deve ser igual à soma, por código, do mínimo entre oferta e demanda agregadas sem cor. A atribuição concreta precisa conservar cada unidade. Minifiguras não participam das trocas.

### Como dizer que está pronto

| Situação | Mensagem |
| --- | --- |
| Faltam peças diretas | Mostrar quantidade faltante e figuras separadas |
| Peças diretas em ordem, faltam figuras | “Peças completas. Faltam X minifiguras.” |
| Peças e figuras disponíveis, mas houve troca de cor | “Dá para montar com outras cores” |
| Tudo exato com origem não conferida | “Provavelmente completo. Confira as caixas.” |
| Tudo exato, dados válidos e estoque conferido | “Completo nas cores originais” |

Determinar completude com inteiros antes de arredondar porcentagens. Mostrar uma casa decimal na tela, sem arredondar um resultado incompleto para uma promessa de 100%. Reservar “completo” para inventários suportados e verificáveis.

## Decisões que o ranking precisa explicar

- Mostrar candidatos válidos com a opção de ocultar conjuntos já cadastrados. Ao comparar uma cópia do próprio alvo, indicar que ela participa do estoque e permitir excluí-la para responder “consigo montar mais um?”.
- Para **Menos faltas**, ordenar por faltas de peças no modo escolhido, depois por figuras faltantes, cobertura decrescente e `set_num`. Para **Maior cobertura**, comparar as frações sem arredondar, depois usar faltas, figuras e código. Separar candidatos sem informação de figuras.
- Calcular cada alvo contra uma fotografia imutável do estoque. Só detalhar a alocação por caixa ao abrir o alvo. Pré-agrupar oferta por chave e por código. O custo do ranking deve crescer com o total de linhas dos candidatos, sem consultas por peça.
- Para mostrar o ganho de liberar um conjunto, recalcular `faltas antes − faltas depois`. Recalcular o grupo ao liberar dois conjuntos. A soma dos ganhos individuais pode contar a mesma necessidade duas vezes.

## Exemplo mínimo de conflito

Um alvo pede duas peças vermelhas e duas azuis do mesmo código. Há três vermelhas e nenhuma azul. Usar duas vermelhas exatas deixa somente uma para substituir uma azul. A outra azul continua faltando. Um algoritmo que reutilize as três vermelhas para a segunda cor produziria um falso positivo.

Em P1, duas sessões que reservam a última unidade disputam a mesma linha de saldo dentro de uma transação. Exatamente uma pode concluir. Marcar “encontrei” altera o progresso da separação. Apenas uma entrada, saída, correção ou transferência física altera o patrimônio.
