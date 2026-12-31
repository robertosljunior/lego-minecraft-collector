# LEGO Minecraft Collector

**O que dá para montar hoje com as peças disponíveis em casa?**

Projeto independente de um aplicativo Android em português do Brasil. Cadastre um conjunto pelo número, mantenha as construções favoritas na estante e descubra quais outras montagens estão ao alcance. Para cada opção, veja a quantidade que falta, as cores alternativas e a caixa onde procurar.

## Baixar o aplicativo (Android)

**[Baixar a versão mais recente (APK)](https://github.com/robertosljunior/lego-minecraft-collector/releases/latest)**

Na página da release, abra **Assets** e baixe o arquivo `.apk` para instalar no celular ou tablet.

[Ver todas as versões e notas de lançamento](https://github.com/robertosljunior/lego-minecraft-collector/releases).

## O que já funciona

- **Montar** · Ordena os conjuntos do catálogo pelo que falta. Tem busca por número ou nome, favoritos, ordem por menos faltas ou maior cobertura e dois modos, cores originais ou aceitar outras cores.
- **Ficha da montagem** · Peças necessárias, disponíveis e faltantes por código e cor, minifiguras em separado, a caixa onde procurar cada peça e um texto de faltas para compartilhar.
- **Simular desmontagem** · Mostra o antes e o depois de liberar cópias protegidas. Nada é gravado.
- **Coleção** · Cadastro pelo número da caixa, várias cópias, local, proteção para as que ficam na estante e marca de conteúdo conferido. Perdas e reencontros por peça ficam em um histórico que pode ser desfeito.
- **Peças** · Tudo o que existe na coleção com o lugar de cada unidade, filtros por cor e formato e cadastro de peças e minifiguras avulsas.
- **Catálogo** · Importa o pacote preparado no computador. Ao trocar um catálogo por outro, mostra antes o que muda. Um arquivo inválido é recusado e o catálogo anterior continua como estava.
- **Demonstração** · Dois conjuntos fictícios em um banco separado da coleção pessoal.

O aplicativo não pede acesso à internet, conta ou qualquer outra permissão. Abrir um manual oficial usa o navegador do aparelho.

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
| Saber o que já foi provado | [Progresso](docs/PROGRESSO.md) | Matriz de P0 com resultado, evidência e pendências |
| Alterar o pacote de catálogo ou o domínio | [Contratos](docs/CONTRATOS.md) | Formatos trocados entre conversor, app e motor |
| Começar a implementação com Claude Code | [Roteiro de execução](docs/claude/INICIO.md) | Primeira entrega executável e como retomá-la |

## Compilar e testar no Windows

É preciso ter o Android Studio com a plataforma Android 37.2 instalada e, para preparar dados reais, Python 3.11 ou mais recente. No PowerShell, na raiz do projeto:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"   # se não houver Java no PATH
.\gradlew.bat :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
python -m unittest discover -s tools/tests
Get-FileHash app\build\outputs\apk\debug\app-debug.apk
```

O APK fica em `app\build\outputs\apk\debug\app-debug.apk`. A assinatura é de depuração e serve só para teste local. Os testes de tela gravam capturas em `app\build\telas`. Com um aparelho de teste conectado, `.\gradlew.bat :app:connectedDebugAndroidTest` executa a verificação que ainda está pendente. Versões e requisitos estão em [Arquitetura Android](docs/ANDROID.md).

## Preparar dados reais

Para conhecer o aplicativo não é preciso baixar nada. Na tela inicial, toque em **Experimentar com exemplos**. Para comparar conjuntos reais, prepare um pacote no computador uma vez.

1. Baixe para `dados\brutos` os arquivos listados em [Catálogo](docs/CATALOGO.md), sem renomear nem descompactar. A pasta fica fora do Git.
2. Gere o catálogo completo. O perfil `minecraft-todos` descobre os temas Minecraft e conjuntos oficiais em outros temas, incluindo Micro Worlds, BrickHeadz, calendário do Advento e pacotes compostos. Na base de 30/12/2026, foram encontrados 232 registros (222 com conteúdo de peças ou figuras e 10 ainda sem inventário detalhado).

   ```powershell
   python tools/catalogo.py --entrada dados/brutos --saida dados/catalogo-minecraft-completo.json --perfil minecraft-todos
   python tools/conferir_referencia.py --pacote dados/catalogo-minecraft-completo.json
   ```

   O perfil `minecraft-8` continua disponível para reproduzir a referência histórica com a versão 1 dos inventários. O pacote completo fica local, conforme as regras de fonte em [Catálogo](docs/CATALOGO.md).

3. Copie `dados\catalogo-minecraft-completo.json` para o aparelho e, no app, toque em **Importar catálogo**.

A coleção pessoal começa vazia. A etapa seguinte do [plano](docs/PLANO.md) organiza a separação física das peças.

Projeto de fãs sem vínculo oficial com LEGO, Minecraft, Mojang ou Microsoft. Marcas e códigos identificam os produtos de referência. Dados pessoais, chaves de API, manuais, fotografias e bases integrais de terceiros ficam fora do repositório.
