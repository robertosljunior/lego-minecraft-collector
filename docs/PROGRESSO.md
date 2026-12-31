# Progresso da implementação

[Início](../README.md) · [Plano](PLANO.md) · [Matriz de testes](TESTES.md) · [Contratos](CONTRATOS.md) · [Roteiro](claude/INICIO.md)

Ponto de retomada da versão 0.1. Cada linha usa **passou**, **falhou** ou **não executado**. Validação de código, compilação do APK e uso em aparelho são registrados separadamente.

## Situação atual

| Etapa do P0 | Estado | Evidência |
| --- | --- | --- |
| 01 · Projeto, versões e diagnóstico | **passou** | Wrapper 9.9.4 com checksum oficial, versões em `gradle/libs.versions.toml` |
| 02 · Motor de inventário | **passou** | `:core:test`, dez casos sintéticos, busca exaustiva independente e dez referências reais |
| 03 · Primeiro fluxo navegável | **passou** na JVM | Sequência Torre de vigia → Ponte pequena pela tela, em celular e tablet simulados, com processo reiniciado |
| 04 · Conversor e importação | **passou** | Conversor em `tools/`, pacote real aceito pelo app, falhas induzidas preservam o catálogo |
| 05 · Busca, ranking, simulação e compartilhamento | **passou** na JVM | Testes de tela e do texto compartilhado |
| 06 · Acessibilidade, erros, APK e evidências | **passou** no computador. Aparelho **não executado** | Revisão final com 23 achados corrigidos, verificação completa e APK conferido abaixo |

**Próximo passo** · Instalar o APK em um celular e em um tablet de teste, repetir a sequência de duas caixas em modo avião e com TalkBack, e registrar o resultado aqui. Com o aparelho conectado, `.\gradlew.bat :app:connectedDebugAndroidTest` cobre a parte automática. P1 só começa depois disso.

## APK de depuração

| Item | Valor |
| --- | --- |
| Caminho | `app/build/outputs/apk/debug/app-debug.apk`, fora do Git |
| Gerado em | 31/12/2026 às 03:05 |
| Tamanho | 14.606.375 bytes |
| SHA-256 | `831fdf22f5942eee4fbbd1664d0a73ddbf312be3e61d6c1358a3566d67aad512` |
| Assinatura | De depuração, conferida com `apksigner`. Serve só para teste local |
| Permissões | Nenhuma do sistema. Só a permissão interna que a biblioteca AndroidX declara para o próprio app |

Uma nova compilação muda o arquivo e o hash. Conferir com `Get-FileHash` antes de instalar.

## Pendências

| Pendência | Por que ficou | Como concluir |
| --- | --- | --- |
| Uso em celular e tablet, inclusive modo avião | Nenhum aparelho conectado. O roteiro não autoriza instalar em aparelho nem iniciar o emulador do usuário | Instalar o APK ou rodar `:app:connectedDebugAndroidTest`. O teste já compila |
| TalkBack de verdade | O Robolectric confere rótulos, tamanhos e estados, mas não a fala nem a ordem percebida | Percorrer Montar, ficha, Adicionar, perda e Importar com TalkBack ligado |
| Meta de 500 ms no ranking | Vale para o tablet de referência. Só há tempos do computador | Medir no tablet com a mesma carga |
| `minSdk 26` | O aparelho de uso ainda não foi informado | Confirmar a versão do Android do aparelho |
| `themes.csv.gz` com hash diferente da referência | A cópia usada na referência não está mais disponível para comparar | Nada a fazer para as contagens, porque o arquivo só traz nomes de tema |

## Matriz de P0

"JVM" é teste automatizado no computador. Telas, Room e recursos do Android rodam no Robolectric 4.18.1, que simula o Android 15. Nenhuma linha abaixo foi verificada em celular ou tablet de verdade.

| ID | Resultado | Onde está a prova |
| --- | --- | --- |
| M01 | **passou** · JVM | `CasosPublicadosTest`: dez casos, cada unidade usada no máximo uma vez |
| M02 | **passou** · JVM | `OrdemDeEntradaTest` |
| M03 | **passou** · JVM | `BuscaExaustivaTest`, comparação com enumeração independente e semente fixa |
| M04 | **passou** · JVM | `CorrecoesTest` |
| M05 | **passou** · JVM | `CorrecoesTest`, `EscritasTest` |
| M06 | **passou** · JVM | `CenariosTemporariosTest` |
| M07 | **passou** · JVM | `CenariosTemporariosTest`, `EscritasTest` e, pela tela, `RetornoNaTelaTest`: filtro ligado, duas simulações alternadas antes de o cálculo terminar |
| M08 | **passou** · JVM | `CenariosTemporariosTest` |
| D01 | **passou** · JVM | `ImportacaoTest`: segunda importação sem efeito, terceira interrompida por erro e por cancelamento, banco reaberto |
| D02 | **passou** · Python | `test_conversor.py` |
| D03 | **passou** · JVM e Python | `LeitorDePacoteTest`, `ImportacaoTest`, `ColecaoNaTelaTest`, `test_pacote.py` |
| D04 | **passou** · JVM | `ImportacaoTest`, `ColecaoNaTelaTest` |
| D05 | **passou** · JVM | `EscritasTest`, `ColecaoNaTelaTest`, `DemonstracaoTest` |
| R01 | **passou** · JVM e Python | `ReferenciaRealTest`, `PacoteRealTest`, `conferir_referencia.py`: 10 de 10. Precisa de `dados/catalogo-v1.json`; sem ele os testes são pulados |
| R02 | **passou** · JVM | `ReferenciaRealTest`, `ReferenciaNaTelaTest`: 8 necessárias, 4 de 21137, 4 faltantes |
| U01 | **passou** · JVM. Aparelho em modo avião **não executado** | `DemonstracaoTest`. O manifesto não pede acesso à internet |
| U02 | **passou** em parte · JVM. TalkBack **não executado** | `AcessibilidadeTest` e `RetornoNaTelaTest`: letra a 200%, tema escuro, giro com troca de arranjo, janela de 320 dp, alvos de 48 dp, rótulos. `TextosTest`: busca sem acentos |
| U03 | **passou** · JVM | `TextosTest`, `ColecaoNaTelaTest` |
| U04 | **passou** · JVM | `SituacaoTest`, `ColecaoNaTelaTest` |

## Registro

### 31/12/2026 · Diagnóstico do ambiente

| Item | Encontrado | Uso |
| --- | --- | --- |
| Sistema | Windows 11 Pro, 4 CPUs lógicas, 32 GB de RAM, 13,7 GB livres em `C:` | Compilação nativa, sem WSL nem Docker |
| Java no `PATH` | Ausente. `JAVA_HOME` não definida | Usar o JDK 25.0.4.1 embutido no Android Studio (`jbr`) |
| Gradle no `PATH` | Ausente. Distribuição 9.9.4 já presente no cache do wrapper | Gerar o wrapper oficial a partir dela |
| SDK Android | Plataformas 37.0 e 37.2, build-tools 36.0.0, platform-tools | Suficiente para compilar. Nada foi instalado |
| Cache de dependências | AGP 9.5.3, Kotlin 2.5.0, KSP 2.3.16, Room 2.8.5, Compose BOM 2026.12.00, Robolectric 4.18.1 (Android 15) | Combinação adotada |
| Python | 3.12.10 e 3.13 | Conversor com biblioteca padrão |
| Aparelho | Nenhum conectado. Existe um emulador do usuário, que não foi iniciado | Teste em aparelho fica como pendência |

### 31/12/2026 · Etapa 01, projeto e contratos

- Wrapper oficial gerado com a distribuição 9.9.4 já existente no cache. `gradle-wrapper.jar` confere com o SHA-256 publicado (`621008af…daf8`) e a distribuição tem `distributionSha256Sum` fixado. **passou**
- Decisão: `minSdk 26`, `targetSdk 37`, compilação contra a plataforma 37.2 porque o Compose 1.13 exige 37.1 ou mais recente. O aparelho alvo ainda não foi informado, então o `minSdk` precisa ser confirmado.
- App mínimo com Compose, Room por KSP e teste no Robolectric com renderização nativa: `:app:testDebugUnitTest :app:assembleDebug`. **passou**. Esse código de fumaça foi removido.
- Contratos entre conversor, app e domínio registrados em [CONTRATOS.md](CONTRATOS.md). Pacote de demonstração criado com os conjuntos fictícios de `casos.json`.

### 31/12/2026 · Dados reais para conferência

- Os dez CSV públicos do Rebrickable foram baixados para `dados/brutos/`, pasta ignorada pelo Git. São do mesmo dia da referência, 30/12/2026.
- Nove dos dez hashes coincidem com `referencia.json`. **Diferença registrada:** `themes.csv.gz` tem SHA-256 `9352fa7e…32e1`, a referência tem `9ec4d9a3…5c29`. Esse arquivo só fornece nomes de tema e não entra em nenhuma contagem. Nos outros arquivos em que o CDN entregou duas cópias (`inventory_sets` e `minifigs`), o conteúdo descompactado era idêntico e só o cabeçalho gzip mudava. Não foi possível obter a cópia antiga de `themes` para confirmar o mesmo.
- Consulta SQL independente em memória, fora do motor: **10 de 10** resultados da referência reproduzidos. **passou**

### 31/12/2026 · Etapa 02, motor

- Motor em `core/src/main`, testes escritos por outro responsável a partir de MOTOR.md, sem copiar a implementação. `:core:test`: 95 testes. **passou**
- O autor dos testes encontrou uma falha: uma correção de valor absurdo estourava a soma antes de ser recusada. O motor agora limita cada correção. Coberto por `LimitesTest`.
- Mutações: 15 defeitos plantados em `Estoque.kt`, um por vez, em cópia descartável. Os 15 foram detectados. As mutações de `Motor.kt` **não foram executadas**, porque o processo foi encerrado para conter custo.

### 31/12/2026 · Etapa 04, conversor e importação

- `python tools/catalogo.py --entrada dados/brutos --saida dados/catalogo-v1.json --perfil minecraft-8`: 8 conjuntos, 348 peças, 46 cores, 28 figuras, 146.383 bytes, `catalogId` `66f13c36…ab51`. **passou**
- `python -m unittest discover -s tools/tests`: 108 testes. **passou**
- `python tools/conferir_referencia.py`: 10 de 10. **passou**
- 179 das 348 peças têm nome em português, o que cobre 94,3% das unidades. As outras aparecem com o nome original.
- Persistência em `app/src/main/.../dados`, com dois bancos Room separados. Seis grupos de mutações na leitura e na gravação foram detectados pelos testes. Uma mutação sobreviveu na primeira rodada, a que tirava a verificação de cancelamento, e motivou um teste novo.

### 31/12/2026 · Etapas 03 e 05, telas

- Telas Montar, ficha do alvo, Coleção, ficha da cópia, Adicionar, Peças, avulsas, Importar e Fontes.
- As capturas geradas pelos testes ficam em `app/build/telas` e foram conferidas a olho. Ajustes que saíram dessa conferência: marca de seleção nas duas opções do modo de cor, aba quebrada no meio da palavra a 200% e simulação sem identificação junto do número.
- Defeito encontrado pelos testes: o campo de quantidade dentro de um diálogo nunca terminava de se medir. Corrigido com largura fixa.

### 31/12/2026 · Etapa 06, revisão final

Três revisores independentes leram o código sem poder alterá-lo, cada um com um foco: números e gravação, estado das telas, e o que foi prometido contra o que existe. Dos 23 achados, 12 foram provados executando código em cópias temporárias e os outros por leitura. Todos foram conferidos e corrigidos. O diálogo perdido ao girar apareceu em dois relatórios.

| Foco | O que estava errado | Prova da correção |
| --- | --- | --- |
| Dados inválidos | Pacote com milhares de arquivos de origem era aceito e deixava o banco ilegível para sempre. Lista enorme no lugar de um número esgotava a memória. Número de inventário acima de 64 bits era trocado em silêncio | `LeitorDePacoteTest` e `test_pacote.py`. Limites novos em [Contratos](CONTRATOS.md) |
| Perda de estado | Girar o celular apagava o local digitado, a aba da ficha e o diálogo de perda. Lado a lado, outra ficha abria na rolagem da anterior | `RetornoNaTelaTest` |
| Navegação | Dois toques em Voltar deixavam a tela em branco. Importar a partir de Adicionar empilhava outra tela. A Coleção trocava a cópia aberta por uma visita mais antiga. Voltar do cadastro de uma peça caía em uma busca que ninguém abriu | `RetornoNaTelaTest` |
| Falhas do aparelho | Banco que não abre ou aparelho sem aplicativo de arquivos encerravam o app. Agora há explicação e nova tentativa | `RetornoNaTelaTest` |
| Textos enganosos | Com "Só conferidas" ligado, a tela dizia que tudo estava protegido e escondia o filtro. O texto compartilhado não dizia que era simulação ou estimativa. "Temos 0. Usadas 1." não explicava a troca de cor. "1 peça saem" na remoção | `RetornoNaTelaTest`, `TextosTest`, `ColecaoNaTelaTest` |
| Simulação e filtros | A simulação geral voltava sozinha. "Limpar filtros" apagava a busca | `RetornoNaTelaTest` |
| Leitor de tela | Botões de quantidade não informavam o novo valor. Etapas da importação não eram anunciadas. Rótulo confuso no botão que abre a cópia | Rótulo e estado conferidos no teste. A fala depende do TalkBack, **não executado** |

O cálculo do ganho de desmontar cada cópia passou a olhar só as peças do alvo. Com 20 cópias protegidas, a mediana caiu de 62 para 19 ms no mesmo computador.

### 31/12/2026 · Verificação final

Executada depois da última mudança de código, no computador descrito no diagnóstico.

| Comando | Resultado |
| --- | --- |
| `gradlew :core:test` | 95 testes, 0 falhas, 0 pulados. **passou** |
| `gradlew :app:testDebugUnitTest` | 129 testes, 0 falhas, 0 pulados. **passou** |
| `gradlew :app:lintDebug` | 0 erros. 1 aviso, falso, que toma a palavra "eles" por inglês. **passou** |
| `gradlew :app:assembleDebug` | APK acima. **passou** |
| `gradlew :app:assembleDebugAndroidTest` | O teste para aparelho compila. **passou** |
| `gradlew :app:connectedDebugAndroidTest` | **não executado**, sem aparelho |
| `python -m unittest discover -s tools/tests` | 110 testes. **passou** |
| `python tools/conferir_referencia.py` | 10 de 10. **passou** |

Os 14 testes de `RetornoNaTelaTest` também rodaram em uma cópia descartável com as correções da revisão desfeitas. Os 14 falharam, cada um no defeito que descreve.

Tempos na JVM deste computador, com os testes disputando 4 CPUs. Não substituem a medição no tablet.

| Operação | Carga | Repetições | Mediana | Percentil 95 |
| --- | --- | ---: | ---: | ---: |
| Recalcular o ranking | Sintética, 200 alvos, 59.894 linhas, 60 origens | 60 | 31,7 ms | 94,8 ms |
| Montar o estoque | A mesma | 60 | 32,2 ms | 93,5 ms |
| Detalhar um alvo | A mesma | 60 | 0,9 ms | 1,6 ms |
| Ganho de desmontar cada uma de 20 cópias | A mesma | 60 | 28,8 ms | 55,4 ms |
| Ler e validar o catálogo | Real, 8 conjuntos, 146.383 bytes | 30 | 14 ms | 22 ms |
| Gravar o catálogo | O mesmo | 30 | 405 ms | 708 ms |

### 31/12/2026 · Uso de workflows

- `construir-p0`, execução `wf_39c6dde3-447`: três agentes. O do conversor terminou. Os do motor e da persistência entregaram código e testes e foram encerrados durante testes extras de mutação, para conter custo. As telas foram escritas fora do workflow.
- `revisar-p0`, execução `wf_fba2f962-47a`: três revisores, todos concluídos.
