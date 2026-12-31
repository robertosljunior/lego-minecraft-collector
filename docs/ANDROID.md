# Arquitetura Android e execução local

[Plano](PLANO.md) · [Catálogo](CATALOGO.md) · [Testes](TESTES.md)

## Base técnica proposta

Android nativo, Kotlin, Jetpack Compose e Material 3. Uma atividade, navegação por destinos, ViewModels com estado imutável, corrotinas e Flow. Room com KSP para persistência local. Preferências não críticas podem começar em armazenamento simples. Injeção manual por construtor. Usar dois módulos Gradle e uma ferramenta externa para preparar o catálogo.

| Unidade | Responsabilidade | Verificação isolada |
| --- | --- | --- |
| `:core`, Kotlin/JVM | Modelos de domínio, agregação, alocação, simulações e ordenação | Testes de unidade sem emulador |
| `:app`, Android | Compose, navegação, estado, Room, importação e compartilhamento | Testes de apresentação, banco e interface |
| `tools/`, Python 3 | Conversor e validador de catálogo local | Testes com CSV pequenos criados durante a execução |

`:app` depende de `:core`. O domínio não conhece banco, Android, arquivos nem rede. A ferramenta de catálogo não contém uma segunda versão de produção do motor. Uma consulta simples independente pode conferir os resultados em testes.

```mermaid
flowchart TD
  A["Pacote local"] --> B{"Pacote válido?"}
  B -->|Não| C["Manter catálogo e explicar erro"]
  B -->|Sim| D["Salvar revisão no Room"]
  E["Cadastro e correções"] --> F["Salvar movimentos no Room"]
  D --> G["Estoque e alvos"]
  F --> G
  G --> H["Comparação no domínio"]
  H --> I["Tela de montagem"]
  I -->|Simular| J["Cenário temporário"]
  J --> H
  I -->|Compartilhar| K["Lista de faltas"]
```

## Persistência mínima

| Entidade lógica | Identidade e regras |
| --- | --- |
| Catálogo e revisão de conjunto | `catalogId`, `setNum`, `inventoryId`, versão, metadados, estado de disponibilidade e data. Uma cópia referencia a revisão exata. |
| Peça, cor, figura e composição | Identidade da fonte dentro da revisão. Unicidade de peça por revisão, código, cor e indicador de extra. Figura por revisão e código. |
| Cópia | UUID, coleção, revisão, localização, proteção, conferência. Manter duas cópias do mesmo conjunto como registros independentes. |
| Correção | ID da operação, cópia, tipo de item, chave, quantidade ajustada e motivo. Rejeitar excesso, registrar estorno e preservar sequência. |
| Lote avulso | UUID, coleção, tipo, chave, localização, quantidade e conferência. Separar figuras inteiras de peças. |
| Preferências de montagem | Conjunto favorito, filtros e modo de comparação. A simulação temporária fica fora do estoque persistido. |
| Sessão e reserva em P1 | Identidade da montagem, origem, chave, unidades reservadas, unidades localizadas e estado. Atualizar sob transação. |

Separar a demonstração da coleção pessoal por banco ou escopo obrigatório em todas as consultas. Indexar referência da composição, coleção, cópia e chave de item. Um clique que cadastra várias cópias usa uma única transação. Cada ação recebe ID antes da gravação e pode ser repetida sem efeito duplicado.

Exportar os esquemas do Room para controle de versão. Testar migrações e evitar recriação destrutiva. Para exclusão, informar impacto, pedir confirmação e oferecer desfazer quando possível. Nunca excluir revisão usada por um registro pessoal.

## Contratos de domínio

- `montarEstoque(copias, ajustes, avulsas, filtro)` produz saldos por origem, totais por chave e indicação de conferência.
- `comparar(estoque, alvo, modo)` devolve demanda, exatas, alternativas, faltas, figuras e sinais de dados insuficientes. A tela recebe valores inteiros e formata percentuais no idioma do usuário.
- `detalhar(estoque, alvo, modo)` gera alocações com origem, chave de entrada, chave de destino e quantidade. Seus totais precisam coincidir com a comparação resumida.
- `simular(estoqueBase, alteracoesTemporarias, alvo)` produz resultado anterior, novo e diferenças sem gravar a coleção.
- `classificar(estoque, candidatos, filtros)` recebe uma fotografia consistente e devolve ordem determinística.

Leituras de Room alimentam repositórios locais. Combinar filtros e inventário no ViewModel, cancelar comparações obsoletas, mover cálculo e I/O para fora da thread principal e coletar estado respeitando o ciclo de vida da tela. Para o ranking, buscar linhas em lote. Uma mudança rápida de filtro não pode deixar na tela um resultado antigo.

## Ambiente e tamanho

- Planejar `minSdk 26` como ponto inicial. Confirmar com o aparelho alvo e registrar a decisão na primeira entrega. Escolher combinações estáveis e compatíveis de JDK, Gradle, Android Gradle Plugin, Kotlin, Compose, KSP e Room conforme o ambiente. Fixar versões e checksum da distribuição Gradle. Manter o wrapper oficial completo.
- **Versões adotadas em 31/12/2026**, fixadas em `gradle/libs.versions.toml` e em `gradle/wrapper/gradle-wrapper.properties`.

  | Componente | Versão | Motivo |
  | --- | --- | --- |
  | JDK | 25.0.4.1, o `jbr` do Android Studio | Já instalado. O código gerado é compatível com Java 17 |
  | Gradle | 9.9.4 com SHA-256 fixado | Já presente no cache do wrapper |
  | Android Gradle Plugin | 9.5.3 | Traz o suporte a Kotlin embutido, sem o plugin `kotlin-android` |
  | Kotlin, Compose e serialização | 2.5.0 | Mesma versão para compilador e plugins |
  | KSP e Room | 2.3.16 e 2.8.5 | Esquemas exportados em `app/schemas` |
  | Compose BOM | 2026.12.00 | Exige compilar contra a plataforma 37.1 ou mais recente |
  | SDK | compilação 37.2, alvo 37, mínimo 26 | O mínimo ainda depende de confirmar o aparelho de uso |

- No Windows, verificar primeiro as ferramentas existentes, SDK, espaço livre no projeto e nos caches. Trabalhar nativamente. Não instalar WSL, Docker, Android Studio, imagens de emulador ou SDKs globais por conta própria. Evitar clones de outros projetos e downloads integrais de mídia.
- Se faltar SDK, preservar a possibilidade de testar `:core` em JVM, por exemplo com um modo de build que inclua somente o módulo de domínio. Se faltar compilador ou wrapper, registrar exatamente o que impediu cada comando. Testar o conversor de forma independente.
- Não incluir credenciais, `local.properties`, dados brutos, catálogos pessoais, logs de agentes, chaves de assinatura ou builds no Git. O wrapper oficial é um componente de compilação. Documentar sua procedência.
- A primeira versão funciona sem conta e sem permissão de internet. Importar via seletor de documentos, compartilhar pelo Android e abrir somente páginas oficiais validadas em navegador externo. Não solicitar acesso geral aos arquivos nem câmera. Não enviar inventários para serviços externos.

## Verificação prevista

No Windows, o caminho normal no PowerShell é o seguinte. A primeira linha só é necessária se não houver `java` no `PATH`.

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :core:test
python -m unittest discover -s tools/tests
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Sem SDK Android, `.\gradlew.bat -PsomenteCore=true :core:test` compila e testa só o domínio.

Com dispositivo de testes autorizado e disponível, executar `.\gradlew.bat :app:connectedDebugAndroidTest`. Sem dispositivo, registrar o teste pendente. Confirmar o arquivo `app/build/outputs/apk/debug/app-debug.apk`, tamanho, data e SHA-256 antes de anunciar um APK. A assinatura de depuração serve para validar a aplicação localmente.

## Referências técnicas

- [Arquitetura com leitura local](https://developer.android.com/topic/architecture/data-layer/offline-first)
- [Testes e migrações do Room](https://developer.android.com/training/data-storage/room/testing-db)
- [Compilação Android pela linha de comando](https://developer.android.com/build/building-cmdline)
- [Verificação de integridade do Gradle Wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html#sec:verification)
