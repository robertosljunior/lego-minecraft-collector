# Primeira execução do Claude Code

[Visão do produto](../../README.md) · [Plano P0 a P3](../PLANO.md) · [Configuração opcional da sessão](ultracode.json)

## Missão para o Claude

Implemente a versão 0.1 do LEGO Minecraft Collector neste repositório. Entregue software Android funcional em português do Brasil. O planejamento está pronto. Comece pelo menor fluxo utilizável e avance pelos itens de P0 enquanto houver condições de execução. Para uma sessão retomada, leia o progresso e inspecione as alterações existentes antes de decidir de onde continuar.

**Resultado prioritário** · Uma pessoa insere uma caixa, escolhe outro modelo, vê o que falta e decide se vale desmontar uma construção. Depois de fechar o app, os dados permanecem no aparelho. Entregue primeiro essa experiência com os exemplos offline e então conecte o pacote de dados reais.

## Ordem de trabalho

1. Leia [plano](../PLANO.md), [telas](../EXPERIENCIA.md), [motor](../MOTOR.md), [catálogo](../CATALOGO.md), [arquitetura](../ANDROID.md) e [testes](../TESTES.md). Abra os dois JSON de validação. Verifique a raiz Git, o ambiente e o espaço em disco sem imprimir variáveis sensíveis. Preserve o trabalho existente.
2. Crie ou atualize `docs/PROGRESSO.md` no início. Registre uma linha curta ao completar cada etapa, incluindo próximo passo. Esse arquivo será o ponto de retomada mesmo se a sessão atingir o orçamento.
3. Faça um fluxo dinâmico pequeno quando o recurso estiver disponível. Separe o domínio e seus testes, a interface e a persistência, e o conversor. Combine antes os contratos. Evite alterações concorrentes nos mesmos arquivos. Um responsável integra o projeto, confere os resultados e atualiza o progresso. Se o fluxo não puder iniciar, prossiga diretamente.
4. Construa `:core` e os testes com [os dez casos sintéticos](../validacao/casos.json). Valide uma segunda vez a regra de cores por um método independente. Implemente o app com Kotlin, Compose e Room. Use os dados de demonstração com o mesmo motor da coleção real.
5. Entregue uma tela inicial útil, cadastro por número, proteção por cópia, estoque avulso, lista ordenada de alvos, detalhe da comparação, origem por caixa, figuras separadas, simulação reversível e compartilhamento de faltas. Verifique a sequência Torre de vigia → Ponte pequena descrita nos testes.
6. Implemente a conversão de CSV locais e a importação de pacote. Se os arquivos completos não estiverem disponíveis, teste de ponta a ponta com arquivos mínimos gerados localmente. Deixe instruções claras para gerar o pacote dos oito conjuntos. Compare o recorte real aos [dez resultados de referência](../validacao/referencia.json) sempre que existirem entradas compatíveis. Mantenha os resultados esperados fora da lógica do aplicativo.
7. Rode os testes disponíveis, lint e compilação. Investigue e corrija falhas. Faça uma revisão final voltada a dupla contagem, dados inválidos, perda de estado, consumo de memória e diferenças entre celular e tablet. Continue pelos itens verificáveis mesmo se outro componente estiver bloqueado.
8. Atualize o README com as funcionalidades realmente disponíveis e instruções para preparar dados, compilar e testar no Windows. Preserve a tabela de referência e os links para o plano. Termine com o resumo pedido abaixo.

## Limites da execução

- Trabalhe somente neste projeto. Preserve as mudanças locais. Deixe a implementação para revisão local, sem push, publicação de release ou instalação em aparelho.
- Use ferramentas existentes. Não instale subsistemas, SDKs globais ou emuladores, não apague arquivos pessoais e não tente liberar disco. Use dependências usuais do build quando houver recursos e permissão. Não aceite licenças em nome de terceiros.
- Não leia, salve ou imprima credenciais. Não inclua IA no app, chaves, contas, telemetria, dependências pagas, imagens ou catálogos de terceiros no repositório. Os exemplos sintéticos devem funcionar offline.
- Em execução não interativa, um comando pode ser recusado. Registre o comando, a causa e uma forma mínima de validação posterior. Não amplie permissões, não faça tentativas repetidas idênticas e não mude configurações globais. Continue qualquer trabalho independente.
- Não altere os critérios de aceite para obter um teste verde. Não avance para P1, P2 ou P3 antes de concluir ou relatar as lacunas do P0. Ao concluir P0, encerre a sessão.
- O esforço, o modelo e o orçamento da sessão são definidos externamente. Não inicie outra sessão paga. Evite trabalho duplicado e atualize o progresso antes de operações longas.

## Evidência final

Entregue um resumo em português com o que funciona, o que foi alterado, comandos e resultados, ambiente usado, pendências e próximo passo exato. Distinguir teste automatizado, compilação e uso em aparelho. Informar caminho, tamanho e SHA-256 do APK somente se ele tiver sido gerado e conferido nesta execução. Relatar uso de workflows apenas quando houver evidência.

## Para quem executa

A configuração [ultracode.json](ultracode.json) é opcional e explícita via `--settings`. Ela ativa Ultracode quando compatível e sugere um fluxo pequeno. A lista de permissões abrange somente consultas de versão e comandos específicos para gerar o wrapper e executar testes e build. Essas tarefas executam código do projeto. Use apenas em cópia confiável. A configuração não é carregada automaticamente ao clonar.

No Bash usado pelo Claude Code no Windows, as formas previstas são `gradle wrapper`, `./gradlew :core:test`, `python -m unittest discover -s tools/tests` e `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Fora da sessão, o equivalente em PowerShell está no [guia Android](../ANDROID.md). A permissão `Workflow` pode ser passada separadamente em modo `-p`. Permissões e políticas locais continuam valendo.

O esforço máximo vem do argumento `--effort max`. O atalho `--effort ultracode` seleciona `xhigh`. A disponibilidade de fluxos depende do modelo e da configuração efetiva. Consultar [referência da CLI](https://code.claude.com/docs/en/cli-reference), [fluxos dinâmicos](https://code.claude.com/docs/en/workflows) e [créditos da API](https://support.claude.com/en/articles/17154008-monthly-api-credits-for-max-ultra-and-team-plans).
