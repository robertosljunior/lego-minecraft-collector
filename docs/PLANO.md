# Plano de produto e entregas

[Início](../README.md) · [Experiência](EXPERIENCIA.md) · [Critérios de teste](TESTES.md)

## Decisão de produto

O primeiro valor aparece quando alguém digita o número da caixa e descobre o que pode montar. A contagem peça por peça é opcional. Uma pessoa pode organizar o acervo e outra escolher o próximo projeto no mesmo tablet, sem criar contas.

Três perguntas orientam as telas.

1. **O que consigo montar sem mexer na estante?** Considerar somente cópias livres, peças avulsas e quantidades confirmadas ou declaradas como estimativa.
2. **O que muda se eu desmontar esta construção ou aceitar outra cor?** Exibir a diferença antes de alterar a coleção.
3. **O que falta encontrar ou comprar?** Separar falta no inventário, peça cadastrada ainda não localizada e substituição opcional. Cada resultado precisa explicar a origem.

O primeiro tema é Minecraft. O motor recebe itens e quantidades de qualquer tema, sem códigos de conjuntos embutidos nas regras.

## Percurso de referência

1. Carregar o pacote de teste em uma coleção vazia. O catálogo lista oito conjuntos e o estoque continua zerado.
2. Registrar 21137, 21188 e 21262, uma cópia de cada. Confirmar que estão completos, disponíveis e em caixas identificadas. O app permite adiar a conferência e marca a suposição.
3. Selecionar 21133. A tela mostra 297/495 peças diretas, 198 faltantes em 64 combinações de peça e cor, mais duas minifiguras faltantes.
4. Aceitar cores diferentes na simulação. A tela discrimina 297 exatas, 141 de outras cores e 57 ainda ausentes. As minifiguras continuam separadas.
5. Voltar à cor exata e proteger a cópia de 21137. A cobertura cai para 159/495. Simular sua liberação mostra o ganho de 138 sem alterar o estado real.
6. Abrir A Caverna, consultar onde procurar uma peça e registrar uma peça avulsa realmente nova. Ver a lista mudar e persistir depois de fechar o app.

Os números pressupõem o [recorte documentado](CATALOGO.md). A coleção de quem usa o aplicativo é sempre cadastrada explicitamente.

## Entregas em ordem

### P0 · Versão 0.1 — descobrir o que dá para montar

| Ordem | Trabalho | Evidência para concluir |
| --- | --- | --- |
| 01 | Inspecionar ferramentas locais. Criar projeto Kotlin, módulo de domínio testável e app Compose com armazenamento local. | Versões fixadas, wrapper verificável e diagnóstico reproduzível. |
| 02 | Implementar o [motor](MOTOR.md) com inventários fictícios, perdas, cópias e dois modos de cor. | Testes determinísticos passam sem Android e sem rede. |
| 03 | Entregar o primeiro fluxo navegável. Coleção vazia, demonstração, inclusão de cópia, proteção, peça avulsa e comparação de alvo. | Interface e persistência usam o motor real. Reiniciar mantém a coleção e o estado de proteção. |
| 04 | Criar conversor local de CSV e importação de pacote validado para os oito conjuntos. | Dados corrompidos não substituem o catálogo ativo. Reimportar não cria estoque. Resultados comparados com os dez casos reais. |
| 05 | Concluir busca, ranking, simulação de liberação, lista por origem, correção de quantidade, minifiguras e compartilhamento textual de faltas. | Percurso de referência completo em modo avião. Compartilhar exige ação do usuário. |
| 06 | Revisar acessibilidade, orientação, erros e armazenamento. Gerar APK de depuração e registrar evidências. | [Matriz de testes](TESTES.md) com resultados reais, caminho e hash do APK se gerado, pendências explícitas. |

**Primeiro ponto de retomada** após 02 e **segundo** após 03. Atualizar o registro de progresso a cada etapa. Caso a compilação Android esteja bloqueada, avançar o domínio, o conversor, as telas e os testes independentes. Uma etapa sem a evidência pedida permanece pendente de validação.

### P1 · Versão 0.2 — separar as peças em casa

- **Modo Procurar.** Criar uma sessão de separação com a lista da montagem, alocação por origem e contadores de encontrado, pendente e não localizado. Alternar entre caixa, cor e formato. Voltar no dia seguinte sem perder o progresso.
- **Reservas reais.** Reservar unidades específicas ao começar uma montagem. Cancelar devolve as reservas. Concluir mantém o material ocupado até desmontar. Testar duas montagens que competem pela mesma peça.
- **Lista de compras.** Exportar CSV com código, cor, quantidade, nome, conjunto e observação. Diferenciar uma lista para construir vários alvos juntos de alternativas independentes. Validar o mapeamento de códigos antes de oferecer exportação específica para BrickLink.
- **Segurança dos dados.** Backup e restauração locais com prévia, versão, verificação de integridade e recuperação de erro. Entregar antes de incentivar o cadastro de uma coleção extensa.
- **Fotos pessoais.** Associar imagens de caixas ou peças pelo seletor do Android. Alternativa com ícone e texto quando a imagem não estiver disponível.

**Aceite** · Duas pessoas conseguem dividir a busca por caixas usando o mesmo aparelho em momentos diferentes. Um item encontrado não aumenta o estoque e uma reserva não pode ser usada duas vezes. Um backup recupera a sessão em outro aparelho.

### P2 · Versão 0.3 — ampliar o catálogo e reduzir o trabalho manual

- Cobrir o tema completo e exceções como 21102-1. Oferecer seleção de versões, pacotes compostos e expansão opcional de minifiguras, com reconciliação de quantidades e detecção de ciclos.
- Ler o código de barras da caixa quando existir correspondência confirmada entre GTIN e conjunto. Exigir confirmação visual antes de cadastrar. Busca manual sempre disponível.
- Sugerir quais conjuntos liberar para reduzir faltas. Exibir ganho marginal ao recalcular o estoque combinado. Respeitar uma lista de construções que nunca devem ser desmontadas. Identificar se a escolha foi heurística.
- Aceitar cores alternativas somente nas peças escolhidas pelo usuário. Uma peça visível ou impressa merece conferência. O inventário sozinho não informa a posição no modelo.
- Permitir orçamento manual com data, moeda, preço por unidade, vendedor e frete. Mostrar lacunas de preço separadamente. A venda e o pagamento ficam fora do app.

**Aceite** · Ampliar o catálogo conserva as cópias já cadastradas. As recomendações explicam o ganho e respeitam as proteções. Uma atualização de preço ou catálogo jamais muda quantidades físicas por conta própria.

### P3 · Experimentos condicionados a evidências

| Pergunta | Experimento pequeno | Condição para avançar |
| --- | --- | --- |
| Uma foto de peça isolada reduz a digitação? | Comparar busca manual com três sugestões por foto em peças parecidas, cores próximas, iluminação e aparelhos distintos. Separar fotos de treino e teste por exemplar físico. | Medir acerto entre as três sugestões e tempo de confirmação. Só avançar se reduzir o tempo sem aumentar erros de cadastro. |
| Vale sincronizar a busca entre celulares? | Duas pessoas separam itens simultaneamente, ficam offline e sincronizam alterações conflitantes. | Zero duplicação de estoque e conflitos recuperáveis antes de liberar. |
| Vale sugerir trocas entre moldes? | Validar poucos pares compatíveis com evidência física e restrições de encaixe. | Substituição explícita, reversível e sempre separada da montagem exata. |

## Como decidir se o MVP valeu a pena

Fazer um ensaio com o aparelho em modo avião, três caixas e um alvo. Registrar manualmente o tempo até a primeira comparação, quantas vezes foi necessário consultar o manual e os erros de contagem. Repetir com alguém que desconheça os códigos das peças.

A primeira meta de usabilidade é obter uma comparação em até dois minutos após importar o catálogo. A meta de correção é zero duplicação de unidades nos casos de referência. São objetivos para medir. Não há telemetria, cadastro obrigatório, serviço de IA, assinatura, anúncios ou sincronização na versão 0.1.
