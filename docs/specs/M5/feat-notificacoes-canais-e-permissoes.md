# Spec — `feat/notificacoes/canais-e-permissoes`

| | |
|---|---|
| Fase | M5 · Prioridade P1 · Tamanho P |
| Depende de | `feat/notificacoes/centro` (já na `main`) |
| Épico | Central de notificações |
| Issues | M5.5 (#184), M5.6 (#185) |
| Adequado para | ZCode com a pessoa no loop. A permissão só se confere no emulador API 33+. |

## 1. Resultado esperado

O app cria os canais Prazos, Família e Atividade antes de qualquer notificação, pede
`POST_NOTIFICATIONS` só quando a pessoa liga um lembrete, e guarda a antecedência (1, 3 ou 7 dias)
e o liga/desliga de cada canal no DataStore, com atalho para as configurações do sistema.

## 2. Contexto

No Android 13+ (API 33), notificação sem `POST_NOTIFICATIONS` não aparece. Canal criado depois do
primeiro envio não vale. O centro de M5.1–M5.4 continua no Room; este branch prepara a notificação
do sistema que M6.23 vai agendar com WorkManager. O roadmap (M5 e a seção 2.4) pede DataStore para
preferência da pessoa. Hoje o projeto só usa `SharedPreferences` para sessão, visitante e cursor
de sync — não para preferência de tela.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: M5.5, M5.6, M6.23 e a linha de DataStore na seção 2.4.
2. `OnCheckApplication.kt`: o que já roda no `onCreate`, inclusive o retorno do Robolectric.
3. `ui/screens/notifications/NotificationsScreen.kt` e `ui/navigation/NavGraph.kt`: lista do centro
   e rotas tipadas.
4. `ui/screens/review/ExpenseLocationSection.kt`: permissão em contexto, com diálogo antes do
   sistema, sem bloquear o resto do fluxo.
5. `res/drawable/ic_notification.xml`: ícone branco pequeno já entregue em M1.3.
6. `docs/AVALIACAO.md`, seção 5.7: AV-33.

**Estado atual:** não há canal, nem `POST_NOTIFICATIONS` no manifesto, nem DataStore. O centro
guarda convite, prazo, atividade e falha de sync. A engrenagem de configurações do Perfil é M7.7
e não existe.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- Três canais, com ids estáveis: `oncheck_deadlines` (Prazos), `oncheck_family` (Família) e
  `oncheck_activity` (Atividade). Importância `IMPORTANCE_DEFAULT`.
- Mapa: `DEADLINE` → Prazos, `INVITE` → Família, `EXPENSE_ACTIVITY` → Atividade. `SYNC_FAILURE`
  fica só no centro, sem canal de sistema.
- Os canais são criados em `Application.onCreate`, antes do retorno do Robolectric e antes de
  qualquer `notify`. Criar de novo só atualiza nome e descrição.
- A permissão não é pedida na abertura do app. O pedido acontece na tela de lembretes, ao ligar
  um canal. Negar não bloqueia o app.
- Preferência em DataStore (`reminder_preferences`), não em `SharedPreferences`.
- Padrão: antecedência de 1 dia e os três canais desligados, para o pedido nascer no ato de ligar.
- Valor de antecedência fora de 1, 3 e 7 vira 1 na gravação, na leitura e na consulta do agendador.
- `ReminderPolicy.leadDaysBefore` é o que M6.23 lê. Canal desligado devolve nulo: não agenda.
- `SystemNotifier.post` publica no canal certo e não envia se faltar permissão, se o canal estiver
  desligado ou se o tipo não tiver canal. Desligar um canal cancela na hora as notificações de
  sistema já visíveis dele. O centro no Room não é apagado por esse interruptor.
- O atalho usa `Settings.ACTION_APP_NOTIFICATION_SETTINGS` com `EXTRA_APP_PACKAGE`.
- A entrada da tela é o botão **Lembretes** na lista de notificações. A engrenagem do Perfil
  continua em M7.7.
- Tocar a notificação de sistema abre o app. Abrir a despesa fica para M6.23.
- O ícone pequeno é `R.drawable.ic_notification`.

## 4. Tarefas

### M5.5 — Criar canais e pedir POST_NOTIFICATIONS

- **O que:** criar os três canais, declarar a permissão e publicar cada tipo no canal certo, só
  com a permissão concedida.
- **Arquivos:** criar `domain/model/SystemNotificationChannel.kt`,
  `domain/repository/NotificationPermission.kt`, `domain/repository/SystemNotifier.kt`,
  `data/notification/NotificationChannels.kt`, `data/notification/AndroidNotificationPermission.kt`,
  `data/notification/AndroidSystemNotifier.kt`; alterar `OnCheckApplication.kt`,
  `AndroidManifest.xml` e `di/RepositoryModule.kt`.
- **Como:**
  1. `SystemNotificationChannel` tem `DEADLINES`, `FAMILY` e `ACTIVITY`, cada um com `systemId`.
     `of(type)` devolve o canal ou nulo para `SYNC_FAILURE`.
  2. `NotificationChannels.ensure(context)` cria os três com nome e descrição de `strings.xml`.
     `OnCheckApplication.onCreate` chama `ensure` logo depois de `super.onCreate()`.
  3. O manifesto declara `POST_NOTIFICATIONS`. Nenhum código de `OnCheckApplication` ou
     `MainActivity` chama o pedido.
  4. `NotificationPermission.isGranted()` é verdadeiro só quando as notificações do app estão
     habilitadas no sistema e, na API 33+, a permissão de runtime foi concedida.
  5. `SystemNotifier.post` valida id diferente de zero, título e texto. Garante os canais, lê a
     permissão e a preferência, e devolve `Posted`, `SkippedNoChannel`, `SkippedPermission` ou
     `SkippedDisabled`. O aviso usa `ic_notification` e abre o app ao toque.
  6. `cancel(channel)` remove as notificações de sistema ativas daquele canal.
- **Critérios de aceitação:**
  - [ ] Os três canais existem com nome e descrição.
  - [ ] O pedido aparece em contexto, com justificativa, e negar não bloqueia o app.
  - [ ] As notificações usam o canal correto.
  - [ ] O estado de permissão é respeitado.
- **Verificação:** `./gradlew :app:testDebugUnitTest` e `./gradlew :app:assembleDebug`. No
  emulador API 33+, conceder e negar.
- **Não fazer:** tela de preferência (M5.6); agendar lembrete (M6.23); push.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` sem falhas.

### M5.6 — Salvar preferências de lembrete

- **O que:** guardar antecedência e canais no DataStore e oferecer a tela com o atalho do sistema.
- **Arquivos:** criar `domain/model/ReminderSettings.kt`, `domain/repository/ReminderPreferences.kt`,
  `data/local/ReminderPreferencesStore.kt`, `di/PreferencesModule.kt`,
  `ui/screens/notifications/ReminderPreferencesViewModel.kt`,
  `ui/screens/notifications/ReminderPreferencesScreen.kt`; alterar `Routes.kt`, `NavGraph.kt`,
  `NotificationsScreen.kt`, `strings.xml` e `docs/AVALIACAO.md`.
- **Como:**
  1. `ReminderSettings` guarda `leadDays` e o conjunto de canais ligados.
     `ReminderPolicy.normalizeLeadDays` só aceita 1, 3 e 7; o resto vira 1.
     `leadDaysBefore(settings, channel)` devolve a antecedência ou nulo se o canal estiver
     desligado.
  2. `ReminderPreferencesStore` usa DataStore. Arquivo corrompido volta às preferências vazias,
     que caem no padrão. `setLeadDays` grava o valor já normalizado.
  3. A tela **Lembretes** abre pelo botão homônimo na `TopAppBar` da lista de notificações.
     Chips de 1, 3 e 7 dias e um interruptor por canal. Texto vem de `strings.xml`.
  4. Ligar um canal com permissão já concedida grava na hora. Sem permissão, na API 33+, abre um
     diálogo que explica e oferece **Permitir**, **Configurações de notificação** e **Agora não**.
     **Permitir** dispara o pedido do sistema. Se o sistema não for perguntar de novo, o diálogo
     explica e só oferece o atalho. **Agora não** fecha o diálogo e deixa o canal desligado.
  5. Abaixo da API 33, sem permissão de runtime: se as notificações do app estiverem desligadas
     no sistema, o mesmo diálogo de atalho aparece. O botão **Configurações de notificação** fica
     sempre na tela e abre as notificações do OnCheck.
  6. Desligar um canal grava na hora e cancela as notificações de sistema daquele canal.
  7. Falha ao gravar vira diálogo com mensagem em português. `CancellationException` é relançada.
- **Critérios de aceitação:**
  - [ ] As preferências persistem e são lidas pelo agendador (`leadDaysBefore`).
  - [ ] Ligar e desligar por canal tem efeito imediato.
  - [ ] O atalho abre as configurações de notificação do app.
  - [ ] Valores inválidos caem no padrão.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No emulador, mudar a antecedência e um canal, negar a permissão,
  reabrir o app e tocar no atalho. Capturas em `capturas/feat-notificacoes-canais-e-permissoes/`.
- **Não fazer:** agendar com WorkManager (M6.23); tela de configurações do Perfil (M7.7); tema
  em DataStore (M7.5).
- **Ponto de verificação:** testes, build e ktlint sem falhas.

## 5. Fora do escopo

- Agendamento real dos lembretes e abrir a despesa ao tocar na notificação do sistema (M6.23).
- Push via FCM.
- Engrenagem de configurações no Perfil (M7.7) e tema em DataStore (M7.5).
- Apagar itens do centro no Room ao desligar um canal.

## 6. Pegadinhas

- Não peça `POST_NOTIFICATIONS` no `onCreate` do app nem da activity. Declarar a permissão no
  manifesto não é o pedido.
- Canal precisa existir antes do primeiro `notify`. `post` também chama `ensure`, porque o
  agendador futuro pode rodar sem passar de novo pela abertura.
- Na API 33+, `areNotificationsEnabled()` sozinho não basta: a permissão de runtime também conta.
  Abaixo da 33, não existe pedido de runtime.
- `shouldShowRequestPermissionRationale` é falso na primeira vez e de novo quando a pessoa marca
  "não perguntar". O primeiro caso ainda pode abrir o diálogo do sistema; o segundo vai para as
  configurações.
- Não use `SharedPreferences` aqui. Não crie um segundo `DataStore` para o mesmo arquivo.
- Desligar o canal não pode usar `deleteNotificationChannel`: o id estável se perderia.
- `SYNC_FAILURE` não ganha canal. Confirmações de salvar, editar e excluir continuam em Snackbar.

## 7. Commits sugeridos

```text
docs(notificacoes): spec de canais e preferências          refs #184
feat(notificacoes): canais e permissão em contexto         refs #184
feat(notificacoes): preferências de lembrete               refs #185
docs(avaliacao): roteiro de canais e lembretes             refs #184
```

## 8. Para a pessoa revisar

- Lista de notificações: **Lembretes** abre a tela. Os três canais começam desligados e a
  antecedência em **1 dia**.
- Ligar **Prazos** no Android 13+ mostra a explicação antes do diálogo do sistema. **Agora não**
  volta para a tela e o resto do app continua usável. Negar e ligar de novo explica de novo e
  oferece **Configurações de notificação**.
- Com a permissão concedida, **7 dias** e **Prazos** ligado sobrevivem a fechar e abrir o app.
  **Família** desligada continua desligada.
- O botão **Configurações de notificação** abre a tela de notificações do OnCheck no sistema.
