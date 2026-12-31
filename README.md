# LEGO Minecraft Collector

**O que dá para montar hoje com as peças disponíveis em casa?**

Projeto independente de um aplicativo Android em português do Brasil. Cadastre um conjunto pelo número, mantenha as construções favoritas na estante e descubra quais outras montagens estão ao alcance. Para cada opção, veja a quantidade que falta, as cores alternativas e a caixa onde procurar.

**Estado em 30/12/2026** · Planejamento e referências de teste publicados. A implementação do aplicativo, o APK e a validação em aparelho são as próximas entregas.

## Um exemplo com inventários reais

Considere uma cópia completa e desmontada de cada conjunto [21137](https://www.lego.com/pt-br/service/building-instructions/21137), [21188](https://www.lego.com/pt-br/service/building-instructions/21188) e [21262](https://www.lego.com/pt-br/service/building-instructions/21262). Juntos, eles fornecem 4.506 peças diretas e 15 minifiguras, sem contar sobressalentes.

| O que montar | Na cor exata | Faltam na cor exata | Faltam aceitando outras cores | Minifiguras faltantes |
| --- | ---: | ---: | ---: | ---: |
| [21113 · A Caverna](https://www.lego.com/pt-br/service/building-instructions/21113) | 220 de 243 | 23 | **6** | 2 |
| [21169 · A Primeira Aventura](https://www.lego.com/pt-br/service/building-instructions/21169) | 349 de 524 | 175 | **54** | 4 |
| [21133 · A Cabana da Bruxa](https://www.lego.com/pt-br/service/building-instructions/21133) | 297 de 495 | 198 | **57** | 2 |
| [21128 · A Aldeia](https://www.lego.com/pt-br/service/building-instructions/21128) | 747 de 1.528 | 781 | **210** | 9 |
| [21136 · O Monumento do Oceano](https://www.lego.com/pt-br/service/building-instructions/21136) | 166 de 1.114 | 948 | **224** | 2 |

**E se a Caverna da Montanha continuar montada?** Para a Cabana da Bruxa passam a faltar 336 peças na cor exata. Essa diferença de 138 peças ajuda a decidir se vale a pena desmontar o conjunto 21137.

São simulações independentes com dados do [Rebrickable](https://rebrickable.com/downloads/). Cada linha reutiliza o mesmo estoque inicial. A política de contagem compara peças diretas por código e cor e confere minifiguras inteiras em separado. Por isso o denominador pode diferir do número impresso na caixa. [Método e critérios de reprodução](docs/CATALOGO.md).

## Comece por aqui

| Para quem vai… | Documento | Resultado esperado |
| --- | --- | --- |
| Definir o que entra na primeira versão | [Plano de produto e entregas](docs/PLANO.md) | Prioridades, sequência e critérios de conclusão |
| Desenhar as telas | [Experiência de uso](docs/EXPERIENCIA.md) | Fluxos no celular e no tablet, textos e estados |
| Preparar dados reais | [Catálogo](docs/CATALOGO.md) | Importação local, versões, procedência e limites |
| Programar a comparação | [Motor de inventário](docs/MOTOR.md) | Disponibilidade, alocação, conflitos e exemplos |
| Construir o app | [Arquitetura Android](docs/ANDROID.md) | Persistência, contratos e compilação no Windows |
| Verificar resultados | [Plano de testes](docs/TESTES.md) | Casos mínimos e dez comparações de referência |
| Começar a implementação com Claude Code | [Roteiro de execução](docs/claude/INICIO.md) | Primeira entrega executável e como retomá-la |

## Primeira entrega

Dois conjuntos fictícios pequenos permitem exercitar o aplicativo sem internet. Um pacote local opcional carrega oito conjuntos reais para reproduzir a tabela. A coleção pessoal começa vazia e o modo de demonstração é isolado.

A meta do primeiro APK é fechar o caminho de ponta a ponta. Adicionar uma cópia, protegê-la, cadastrar uma peça avulsa, comparar um alvo, entender as faltas e recuperar tudo após fechar o app. A etapa seguinte organiza a separação física de peças.

Projeto de fãs sem vínculo oficial com LEGO, Minecraft, Mojang ou Microsoft. Marcas e códigos identificam os produtos de referência. Dados pessoais, chaves de API, manuais, fotografias e bases integrais de terceiros ficam fora do repositório.
