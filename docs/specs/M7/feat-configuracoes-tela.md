# Spec — `feat/configuracoes/tela`

| | |
|---|---|
| Fase | M7 · Prioridade P1 · Tamanho M |
| Depende de | `feat/configuracoes/tema` (já na `main`) |
| Épico | Configurações |
| Issues | M7.7 (#214), M7.8 (#215), M7.9 (#216) |
| Adequado para | ZCode com a pessoa no loop. A navegação, o seletor de CSV, a confirmação de apagar e o Sobre só se conferem no emulador. |

## 1. Resultado esperado

No Perfil, a engrenagem abre Configurações com Conta, Aparência, Notificações, Dados e Sobre. Cada seção mostra o estado atual e navega. Dados exporta o CSV, apaga só o aparelho depois de confirmar e mostra o sync. Sobre mostra a versão do build, as licenças e a política, inclusive offline.

## 2. Contexto

O roadmap (seção 2.4 e M7.7–M7.9) pede a tela de configurações dentro do Perfil, com ícone de engrenagem. `feat/configuracoes/tema` gravou o tema e deixou o botão temporário **Aparência** no Perfil. CSV já existe no Histórico (M3.13). O status de sync já existe na Home e no Perfil (M4.28). `SyncRepository.clearLocalData()` já apaga o aparelho sem tocar a nuvem; a entrada em Configurações ficou para M7.8. A política pública e o `docs/privacidade.md` ficam em M8.26; Sobre precisa abrir um documento mesmo assim, e offline.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.4 e o bloco `feat/configuracoes/tela`.
2. `docs/specs/M7/feat-configuracoes-tema.md`: o botão temporário **Aparência** e o que M7.7 substitui.
3. `ui/screens/profile/ProfileScreen.kt`, `ui/navigation/Routes.kt` e `NavGraph.kt`.
4. `ui/screens/appearance/AppearanceScreen.kt` e `ui/screens/notifications/ReminderPreferencesScreen.kt`: destino de Aparência e Notificações.
5. `ui/screens/account/AccountSettingsScreen.kt`: destino de Conta com sessão.
6. `ui/screens/history/HistoryScreen.kt`, `HistoryViewModel.kt`, `domain/model/ExpenseCsvExporter.kt` e `domain/repository/CsvWriter.kt`.
7. `domain/repository/SyncRepository.kt`, `data/repository/SyncRepositoryImpl.kt` e `domain/model/SyncSnapshot.kt`.
8. `ui/screens/profile/ProfileViewModel.kt`: `syncNow` e o padrão de `UiState`.
9. `app/build.gradle.kts`: `versionName` e `buildConfig`.
10. `README.md` (Licença e privacidade) e `docs/AVALIACAO.md` (seção 6, AV-45, AV-46, AV-52, AV-122).

**Estado atual:** o Perfil tem o botão **Aparência** para visitante e para conta. **Gerenciar conta**, o cartão de sync e **Sair** ficam no Perfil com sessão. **Lembretes** só abre pela lista de notificações. Não há engrenagem, `SettingsRoute`, seção Dados nem Sobre. A versão padrão do debug é `1.0.0-dev`. Não há tela de licenças nem documento de privacidade no app.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Entrada.** Ícone de engrenagem na `TopAppBar` do Perfil, visível para visitante e para conta. `contentDescription` em `strings.xml`. O botão temporário **Aparência** sai do Perfil. AV-45 e AV-122 passam a Perfil → engrenagem → **Aparência**.
- **Hub.** `SettingsScreen` lista as cinco seções. Cada linha mostra o título e o estado atual e navega. Texto em `strings.xml`. Voltar usa o mesmo `ChevronLeft` das outras telas de pilha.
- **Conta.** Não duplica o Perfil: nome, foto, Google, cartão de sync e **Sair** continuam no Perfil. Com sessão, **Conta** abre `AccountSettingsRoute` e o subtítulo é o e-mail. Visitante vê **Conta** com subtítulo **Visitante**; o toque abre `SignInRoute`. Não mostre troca de e-mail, senha nem exclusão de conta para visitante.
- **Aparência.** Abre `AppearanceRoute`. Subtítulo: Sistema, Claro ou Escuro, conforme o DataStore.
- **Notificações.** Abre `ReminderPreferencesRoute`. Subtítulo: antecedência em dias e se algum canal está ligado. O atalho **Lembretes** da lista de notificações permanece.
- **Dados e Sobre no hub.** M7.7 cria as rotas e as telas com o estado atual (sync ou “só neste aparelho”; versão do app). M7.8 e M7.9 completam as ações. Sem stub `TODO`.
- **CSV.** Reutiliza `ExpenseCsvExporter`, `CsvWriter` e o SAF `CreateDocument("text/csv")` do Histórico. Em Configurações a lista é todas as despesas vivas (`observeExpenses()`), ordenadas da mais recente para a mais antiga. O Histórico continua exportando a lista filtrada. Sem despesa viva, o botão fica desabilitado. Cancelar o seletor (`uri == null`) não grava e não mostra erro. Sem diálogo extra antes do seletor.
- **Apagar dados locais.** Chama `SyncRepository.clearLocalData()` depois de um diálogo próprio de Configurações. Não reutilize o diálogo de **Sair** nem o de excluir conta. A sessão permanece: visitante continua visitante; conta continua autenticada. A nuvem não é tocada. Com conta, **Sincronizar agora** pode trazer de volta o que já estava na nuvem; o diálogo diz isso. Tema, lembretes e a escolha de visitante permanecem. `clearLocalData()` passa a apagar também `filesDir/payments/`, via `PaymentReceiptStore.deleteAll()`.
- **Sync em Dados.** Com conta: fase, última sync, pendências e **Sincronizar agora** / **Tentar novamente**, pelos mesmos `SyncRepository.observeStatus()` e `syncNow()` do Perfil. Visitante: texto de que os dados ficam só neste aparelho; sem botão de sync.
- **Versão.** `BuildConfig.VERSION_NAME`. Sem literal da versão na UI.
- **Licenças.** Lista local das bibliotecas `implementation` de `app/build.gradle.kts`, com o nome da licença. Toque abre o texto empacotado em `res/raw/`. Funciona offline. Sem plugin novo e sem `play-services-oss-licenses`.
- **Privacidade.** `docs/privacidade.md` descreve o que a seção 6 de `docs/AVALIACAO.md` e o README já afirmam. Sobre abre esse texto dentro do app, empacotado em `res/raw/`. Sem URL `https` até M8.26 publicar o link. Sem inventar controlador, e-mail ou canal que o repositório ainda não tem.
- **Sem migration e sem dependência nova.**

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M7.7 — Criar a tela de configurações

- **O que:** colocar a engrenagem no Perfil, abrir o hub com as cinco seções, mostrar o estado atual de cada uma e navegar.
- **Arquivos:** criar `ui/screens/settings/SettingsScreen.kt`, `SettingsViewModel.kt`, `SettingsDataScreen.kt`, `SettingsAboutScreen.kt` e os testes do ViewModel; alterar `ProfileScreen.kt`, `NavGraph.kt`, `Routes.kt`, `strings.xml`, `docs/AVALIACAO.md` e `docs/ROADMAP.md`.
- **Como:**
  1. Rotas tipadas: `SettingsRoute`, `SettingsDataRoute`, `SettingsAboutRoute`. `AppearanceRoute`, `ReminderPreferencesRoute`, `AccountSettingsRoute` e `SignInRoute` já existem.
  2. `SettingsViewModel` observa sessão, `AppearancePreferences`, `ReminderPreferences`, `SyncRepository.observeStatus()` e expõe `UiState<SettingsContent>`. `CancellationException` é relançada. Falha vira `UiState.Error` com mensagem em português.
  3. `SettingsContent` guarda, por seção, o subtítulo já resolvido no ViewModel (e-mail ou visitante; modo de tema; lembretes; sync ou só neste aparelho; `BuildConfig.VERSION_NAME`).
  4. No Perfil, a engrenagem navega para `SettingsRoute`. Remova `onAppearance` e o botão **Aparência**.
  5. Toques: Conta → `AccountSettingsRoute` ou `SignInRoute`; Aparência → `AppearanceRoute`; Notificações → `ReminderPreferencesRoute`; Dados → `SettingsDataRoute`; Sobre → `SettingsAboutRoute`.
  6. `SettingsDataScreen` mostra o estado de sync (M7.8 acrescenta exportar, apagar e tentar de novo). `SettingsAboutScreen` mostra a versão (M7.9 acrescenta licenças e privacidade).
  7. Atualize AV-45 e AV-122 para o caminho da engrenagem. Acrescente o caso do hub (AV-123).
- **Critérios de aceitação:**
  - [ ] A engrenagem abre a tela e as seções navegam.
  - [ ] Cada seção mostra o estado atual.
  - [ ] Visitante vê as opções permitidas.
  - [ ] Textos vêm de `strings.xml`.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.settings.SettingsViewModelTest"`. Depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: Perfil → engrenagem; abrir as cinco seções; repetir como visitante; conferir que **Aparência** não está mais como botão solto no Perfil.
- **Não fazer:** exportar CSV, apagar dados, listar licenças, abrir privacidade (M7.8 e M7.9); redesenhar o Perfil; esconder a engrenagem no visitante.
- **Ponto de verificação:** o teste do `SettingsViewModel` passa antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| visitante | `Session.Guest` | Conta = Visitante; Dados = só neste aparelho; Aparência e Sobre visíveis |
| conta | e-mail `ana@exemplo.test`, tema Escuro | Conta = o e-mail; Aparência = Escuro |
| tema padrão | DataStore vazio | Aparência = Sistema |
| lembretes | 7 dias, canal Prazos ligado | subtítulo cita 7 dias e que há lembrete ligado |
| versão | `versionName` do build | Sobre mostra esse valor |
| falha | fluxo de aparência lança | `UiState.Error` em português |

### M7.8 — Configurar dados e armazenamento local

- **O que:** em Dados, exportar o CSV de todas as despesas vivas, apagar os dados locais com confirmação e mostrar o sync com nova tentativa.
- **Arquivos:** alterar `SettingsDataScreen.kt`, criar `SettingsDataViewModel.kt` e o teste; alterar `SyncRepositoryImpl.kt`, `PaymentReceiptStore.kt`, `PaymentReceiptStoreImpl.kt`, `strings.xml`, `docs/AVALIACAO.md`.
- **Como:**
  1. `SettingsDataViewModel` observa despesas vivas, sessão e `observeStatus()`. Exportar gera o CSV com `ExpenseCsvExporter.export` na ordem data decrescente e grava com `CsvWriter`. Estado de exportação no mesmo padrão de `HistoryViewModel.exportState`.
  2. A tela dispara `CreateDocument("text/csv")` com `ExpenseCsvExporter.defaultFileName()`. Só chama `exportCsv` se o `Uri` não for nulo.
  3. **Apagar dados deste aparelho** abre o diálogo. Confirmar chama `clearLocalData()`. Cancelar não apaga. Durante a operação, o botão fica desabilitado. Falha vira mensagem em português.
  4. `PaymentReceiptStore.deleteAll()` apaga `filesDir/payments/`. `clearLocalData()` chama essa limpeza junto com `receiptPhotoStore.deleteAll()`.
  5. Com conta, a tela mostra fase, última sync, quantidade pendente e o botão de sync/retry. Visitante não vê o botão.
  6. Acrescente AV-124 (exportar e apagar) .
- **Critérios de aceitação:**
  - [ ] Exportar reutiliza o CSV de M3.13.
  - [ ] Apagar dados locais pede confirmação e não afeta a nuvem.
  - [ ] O status de sync aparece e permite tentar de novo.
  - [ ] Erros são tratados.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.settings.SettingsDataViewModelTest"`. Depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: exportar, cancelar o seletor, abrir o CSV; cancelar o apagar; confirmar o apagar; com conta, conferir o sync e **Tentar novamente** se houver falha.
- **Não fazer:** exclusão de conta (M4.25); diálogo de **Sair**; exportar a lista filtrada do Histórico no lugar de todas as despesas; apagar tema ou lembretes; `WRITE_EXTERNAL_STORAGE`.
- **Ponto de verificação:** testes de Dados, build e ktlint sem falhas.

| Caso | Entrada | Saída |
|---|---|---|
| exportar | duas despesas vivas | CSV com BOM, `;` e as duas linhas; sucesso |
| lista vazia | nenhuma despesa viva | botão desabilitado; `exportCsv` não é chamado pela UI |
| cancelar SAF | `uri == null` | nada gravado, sem erro |
| falha de escrita | `CsvWriter` lança | erro em português |
| cancelar apagar | diálogo dispensado | `clearLocalData` não é chamado |
| confirmar apagar | diálogo confirmado | `clearLocalData` uma vez; sessão igual |
| visitante | `Session.Guest` | sem botão de sync; apagar e exportar disponíveis |
| retry | fase `ERROR`, toque em tentar | `syncNow` chamado |
| toque duplo | exportar ou apagar em andamento | uma chamada |

### M7.9 — Mostrar versão, licenças e privacidade

- **O que:** em Sobre, mostrar a versão do build, listar as licenças de código aberto e abrir a política de privacidade, inclusive offline.
- **Arquivos:** criar `docs/privacidade.md`, `domain/model/OpenSourceLibrary.kt`, `ui/screens/settings/SettingsLicensesScreen.kt`, `SettingsPrivacyScreen.kt`, textos em `res/raw/`, testes; alterar `SettingsAboutScreen.kt`, `NavGraph.kt`, `Routes.kt`, `strings.xml`, `docs/AVALIACAO.md`.
- **Como:**
  1. Sobre continua mostrando `BuildConfig.VERSION_NAME` e ganha **Licenças de código aberto** e **Política de privacidade**.
  2. `OpenSourceCatalog.libraries` lista cada `implementation` de `app/build.gradle.kts` (BOM entra como um item; artefatos do mesmo grupo podem ser um item). Cada item tem nome, licença (`Apache-2.0`, `MIT` ou a licença real do artefato) e o `raw` com o texto.
  3. A lista abre o texto da licença. Sem rede.
  4. A política lê `res/raw/privacidade.txt`, gerado a partir de `docs/privacidade.md`. O conteúdo cobre armazenamento local, OCR, Gemini/Firebase, Supabase, link compartilhado, localização, ausência de anúncio e venda, e aponta exclusão de conta no app e limpeza local em Dados. Sem URL quebrada.
  5. Atualize AV-46. AV-52 continua pendente de instalação por cima; registre se a versão de debug conferida bate com o build.
- **Critérios de aceitação:**
  - [ ] A versão exibida bate com o build.
  - [ ] As licenças de código aberto são listadas.
  - [ ] O link da política abre o documento.
  - [ ] A tela funciona offline.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.OpenSourceCatalogTest"`. Depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador, com rede desligada: Sobre mostra a versão do `BuildConfig`, abre uma licença e abre a política.
- **Não fazer:** release (M8.14); publicar GitHub Pages (M8.26); versão hardcoded; `ACTION_VIEW` para URL ainda inexistente.
- **Ponto de verificação:** testes, build e ktlint sem falhas.

| Caso | Entrada | Saída |
|---|---|---|
| versão | build debug padrão | Sobre mostra `1.0.0-dev`, igual a `BuildConfig.VERSION_NAME` |
| catálogo | lista de `implementation` | nenhum artefato direto de fora; cada item tem licença e texto |
| licença | toque num item | o texto empacotado aparece |
| política | toque em Política | o documento local aparece, com os envios ao Google e ao Supabase |
| offline | aparelho sem rede | versão, lista, texto da licença e política abrem |

## 5. Fora do escopo

- Tema e cor dinâmica: já em `feat/configuracoes/tema`.
- Exclusão de conta: M4.25.
- Política pública, `SECURITY.md` e GitHub Pages: M8.26.
- Release e `versionName` da tag: M8.14.
- Sincronizar tema ou lembretes com a conta.
- Exportar CSV na Home.

## 6. Pegadinhas

- Recolocar **Aparência** no Perfil junto com a engrenagem.
- Mostrar **Gerenciar conta** ou exclusão para visitante.
- Duplicar nome, foto, Google e **Sair** dentro de Configurações.
- Exportar em Configurações só a lista filtrada do Histórico, ou o contrário: mudar o Histórico para exportar tudo.
- Reutilizar o diálogo de **Sair** para apagar em Dados.
- Encerrar a sessão ao apagar dados locais.
- Chamar `clearLocalData()` sem confirmação.
- Deixar `filesDir/payments/` depois da limpeza.
- Hardcoded `1.0.0-dev` na UI: o release troca `versionName` pela propriedade Gradle.
- Link `https` da política antes de ela existir.
- Texto de seção como literal no composable.
- `connectedDebugAndroidTest` apaga o app do emulador; a conferência desta spec é manual.

## 7. Commits sugeridos

```text
docs(configuracoes): spec da tela de configurações     refs #214
feat(configuracoes): hub com engrenagem no Perfil      refs #214
feat(configuracoes): dados, CSV, limpeza e sync        refs #215
feat(configuracoes): versão, licenças e privacidade    refs #216
docs(avaliacao): casos da tela de configurações        refs #214
```

## 8. Para a pessoa revisar

- Perfil → engrenagem: as cinco seções aparecem, cada uma com o estado atual. Visitante vê **Visitante** em Conta e não vê troca de e-mail nem exclusão.
- Aparência e Notificações abrem as telas que já existem. O botão solto **Aparência** não está mais no Perfil. **Lembretes** na lista de notificações continua.
- Dados: exportar abre o seletor; cancelar não gera erro; o CSV abre com `;`. Apagar pede confirmação; cancelar mantém as despesas. Com conta, o sync aparece e **Tentar novamente** dispara de novo.
- Sobre: a versão é a do build. Licenças e política abrem sem internet.
- Onde um erro passaria despercebido: CSV de Configurações omitir despesa que o Histórico sem filtro mostra; apagar local encerrar a sessão; Sobre mostrar versão diferente da do APK.
