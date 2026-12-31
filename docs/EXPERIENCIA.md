# Experiência no celular e no tablet

[Plano](PLANO.md) · [Regras dos cálculos](MOTOR.md)

## Primeiro uso

A tela inicial pergunta **“O que vamos montar?”**. A ação principal é **Adicionar conjunto**. A ação secundária **Experimentar com exemplos** abre uma coleção de demonstração isolada, fácil de sair e reiniciar. Um terceiro caminho permite importar um catálogo pelo seletor de arquivos.

Se o catálogo real ainda não estiver carregado, explicar como obter o pacote local. Procurar um código inexistente deve oferecer a importação. Exemplos fictícios têm nome e código próprios. Nunca associar uma lista inventada ao número de uma caixa real.

## Navegação

| Destino | Pergunta | Interação principal |
| --- | --- | --- |
| **Montar** | Qual projeto está mais perto de ficar pronto? | Ordenar por menos faltas, filtrar favoritos ou excluir conjuntos já cadastrados. |
| **Coleção** | O que posso usar? | Adicionar uma ou várias cópias, conferir, proteger, localizar, corrigir perdas e remover com confirmação. |
| **Peças** | Onde está aquela peça? | Pesquisar código ou descrição, filtrar cor e formato, consultar origens e cadastrar avulsas. |

No celular, três destinos na barra inferior e uma tela de detalhe por vez. No tablet, usar a largura efetivamente disponível para manter lista e detalhe lado a lado quando couberem. Preservar seleção, filtros e rolagem ao girar. Importação, fontes e explicação das contagens ficam no menu da coleção.

## Adicionar sem contar milhares de peças

1. Buscar `21137`, `21137-1`, “caverna da montanha” ou o nome original. Mostrar número completo, ano, edição e total declarado. Se houver mais de uma edição, pedir escolha.
2. Perguntar “Quantas cópias?” e “Onde ficam?”. Oferecer nomes como Caixa azul ou Estante. Cada cópia recebe identidade própria.
3. Escolher **Disponível** ou **Protegida** e indicar se o conteúdo foi conferido. Sem conferência, a projeção assume a cópia completa e exibe **Estimativa**. Oferecer filtro **Só conferidas**.
4. Exibir resumo antes de salvar. Adicionar outra cópia é intencional. Um segundo toque no botão durante a gravação não pode duplicá-la.
5. Na ficha da cópia, permitir registrar perdas e desfazer cada correção. Ao encontrar uma peça perdida, restaurar a quantidade dessa cópia. **Peça nova** é uma operação diferente.

## A ficha que resolve a decisão

Exemplo da simulação com três conjuntos disponíveis.

> **A Cabana da Bruxa · 21133**
>
> **297 de 495** peças nas cores originais · 60,0%
>
> Ainda faltam **198 peças** de 64 tipos e cores. Faltam também **2 minifiguras**.
>
> **Aceitar outras cores** permite aproveitar mais 141 peças. Ainda faltarão **57**.
>
> **Ver faltantes** · **Onde procurar** · **Simular desmontagem**

- Uma barra com rótulos distingue exatas, substituídas e faltantes. O modo ativo está escrito. Explicar que trocar cor pode mudar o aspecto final.
- A aba de peças mostra **Necessárias**, **Disponíveis**, **Usadas** e **Faltam** por linha. Expandir revela de onde vêm as unidades, inclusive quando saem de caixas diferentes.
- A aba de minifiguras tem progresso próprio. Uma peça de figura avulsa não substitui uma figura inteira nesta versão.
- **Simular desmontagem** permite liberar cópias protegidas apenas no cenário temporário. Mostrar antes e depois. Voltar ou cancelar descarta o cenário. Para alterar o estoque real, abrir a ficha da cópia e confirmar.
- **Compartilhar faltas** prepara texto local com alvo, modo, códigos, cores, quantidades e minifiguras em seção distinta. Omitir caixas e observações privadas. Abrir a folha de compartilhamento apenas ao toque.
- **Abrir manual** usa o código validado e o navegador externo. Avisar que o manual pode exigir internet. Nenhuma busca de rede é necessária para comparar.

## Uma linha de procura útil

Para o alvo 21113, a peça `6141` na cor `297` aparece oito vezes como obrigatória e uma como sobressalente no catálogo de referência. Com as três cópias do cenário, quatro estão disponíveis em 21137.

> **Placa redonda 1 × 1 · Dourado pérola**
>
> Código 6141 · Cor 297
>
> Precisamos de 8 · Temos 4 · Faltam 4
>
> **Onde procurar** — 4 na caixa do conjunto 21137.

Se a tradução não existir, mostrar o nome original. Usar amostra de cor com borda, descrição, código e ícone de forma quando disponível. Uma imagem ausente não impede identificar a peça. A linha deve distinguir “ainda não procurei” de “não tenho” quando houver separação física na versão 0.2.

## Estados e acessibilidade

- **Estoque vazio.** Oferecer cadastro ou demonstração. Evitar um ranking inteiro de projetos com 0%.
- **Somente protegidas.** Mostrar quantas cópias existem na estante e o botão de simulação. Preservar a proteção.
- **Catálogo parcial.** Informar que a comparação cobre apenas os conjuntos importados. Identificar inconsistências com o código afetado e ação de correção.
- **Sem resultado.** Preservar a consulta e oferecer limpar filtros. Um alvo sem dados suficientes fica fora do ranking.
- **Pouco espaço ou importação interrompida.** Preservar a coleção anterior, explicar o erro e permitir tentar de novo.
- **Interface.** Texto escalável até 200%, alvos de toque de pelo menos 48 dp, rótulos no TalkBack, contraste legível em tema claro e escuro, quantidade e estado sempre em texto. Testar com uma mão, em paisagem e em janela estreita. Usar ícones próprios e evitar marcas gráficas oficiais.
