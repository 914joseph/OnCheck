# Spec — `feat/eventos/tela`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho M |
| Depende de | `feat/eventos/modelo` (já na `main`) |
| Épico | Eventos |
| Issues | M9.4 (#267), M9.5 (#268) |
| Adequado para | ZCode com a pessoa no loop. A criação, a lista, o detalhe e a persistência só se conferem no emulador. |

## 1. Resultado esperado

Na aba Despesas, visitante ou conta cria um evento pessoal com nome, intervalo e recorrência, vê a lista e abre o detalhe com previsto, arrecadado e gasto. Sem evento, a lista mostra o vazio. O dado fica no aparelho, inclusive offline e depois de reabrir o app.

## 2. Contexto

A seção 2.6 define o evento como ocasião, não como segunda despesa. `feat/eventos/modelo` gravou série, edição, regras e repositório, sem tela. Este branch coloca a ocasião pessoal na aba Despesas. Etapa, vínculo da nota, teto, meta, aporte, próxima edição automática, lembrete e família ficam nos branches seguintes.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/tela`.
2. `docs/specs/M9/feat-eventos-modelo.md`: o que o repositório já grava e o que ficou de fora.
3. `domain/repository/EventRepository.kt`, `domain/model/Event.kt` e `domain/model/EventRules.kt`.
4. `ui/screens/home/HomeScreen.kt`, `ui/navigation/NavGraph.kt` e `ui/navigation/Routes.kt`: a aba Despesas e as rotas tipadas.
5. `ui/screens/family/FamilyFormScreen.kt` e `FamilyFormViewModel.kt`: formulário, erro em português e navegação depois de salvar.
6. `ui/screens/history/HistoryScreen.kt`: `DatePicker` e conversão de data.
7. `ui/screens/family/FamilyScreen.kt` e `FamilyManageScreen.kt`: lista, vazio, detalhe e `UiState`.
8. `ui/common/UiState.kt` e `ui/screens/home/HomeViewModel.kt`: estado, `CancellationException` e mensagem em português.
9. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`: telas que não podem exigir conta.
10. `docs/AVALIACAO.md`: seção 5.11, AV-103.

**Estado atual:** o Room está na versão 14, com as seis tabelas do evento. `createPersonalSeries` grava série `PESSOAL` e a primeira edição `PLANEJANDO`. `observePersonalSeries` lista o que não foi excluído, em ordem de nome. `getTotals` devolve previsto, arrecadado e gasto; sem etapa, aporte e nota, os três são zero. `closeEdition` congela os números. `cancelEdition` muda o status e guarda o histórico. `EventRules.canAcceptExpense` é falso em `ENCERRADO` e `CANCELADO`. A Home não tem entrada para evento. Não há rota, tela nem texto de evento.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, das issues e do código que já está na `main`.

- **Entrada.** Botão **Eventos** na Home, abaixo de **Adicionar manualmente**. Abre a lista. Sem aba nova e sem entrada no Perfil nem na engrenagem.
- **Visitante.** Cria, lista e abre o detalhe sem conta. As telas de `ui/screens/eventos` não importam `SessionManager`, `AuthRepository` nem `SyncRepository`.
- **Offline.** Só o Room local. Sem chamada de rede e sem `SyncTrigger`.
- **Rotas tipadas.** `EventListRoute`, `EventCreateRoute` e `EventDetailRoute(seriesId)`.
- **Formulário.** Nome, começo, fim e recorrência `UNICA`, `MENSAL` ou `ANUAL`. Padrão: hoje, hoje e `UNICA`. O começo vira o início do dia local; o fim vira o fim do dia local (`ZoneId.systemDefault()`). Datas no `DatePicker` do Material 3, no mesmo cuidado de fuso do Histórico.
- **Validação.** O ViewModel chama `EventRules.normalizeName` e `EventRules.validateInterval`. Nome vazio: `"Informe o nome do evento."`. Nome com 61 caracteres: `"O nome do evento deve ter no máximo 60 caracteres."`. Fim antes do começo: `"O fim do evento não pode ser antes do começo."`. Data ausente: `"Informe o começo e o fim do evento."`. A tela só mostra a mensagem.
- **Gravação.** `createPersonalSeries`. Toque duplo não cria duas séries. Depois de salvar, abre o detalhe da série criada.
- **Lista.** Séries pessoais, na ordem do repositório. Cada linha mostra nome, intervalo da edição atual e a situação. Sem série: `"Você ainda não tem um evento."` e o botão de criar. Vazio não é erro.
- **Edição atual.** A de maior `startsAt`. Neste branch cada série nasce com uma edição. Abrir a próxima fica em M9.12.
- **Detalhe.** Nome, intervalo, recorrência, situação e os três números formatados por `MoneyFormatter`. Sem movimento, previsto, arrecadado e gasto são R$ 0,00. Série inexistente: `"Evento não encontrado."`.
- **Situações.** A tela mostra Planejando, Em andamento, Encerrado e Cancelado. A criação deixa `PLANEJANDO`. Este branch não muda sozinho para `EM_ANDAMENTO`.
- **Encerrar e cancelar.** O detalhe oferece **Encerrar** e **Cancelar** enquanto `EventRules.canAcceptExpense` for verdadeiro. Encerrar chama `closeEdition` e passa a mostrar os valores congelados. Cancelar chama `cancelEdition`, mantém nome, intervalo e os três números, e não apaga a série. Os dois pedem confirmação. Encerrado e cancelado escondem as duas ações e mostram `"Este evento não aceita nota nova."`. Ligar nota continua em M9.8.
- **Erro de leitura.** Falha ao observar a lista ou o detalhe vira `UiState.Error` com mensagem em português. `CancellationException` é relançada.
- **Texto.** Tudo o que a pessoa lê vem de `strings.xml`. Identificador de código em inglês.
- **Sem migration e sem dependência nova.** O banco continua na versão 14.
- **Avaliação.** AV-103 cobre criar sem conta, ver os três zeros e reabrir o app. Os IDs AV-103 e AV-104 da seção 5.11 colidem com os da família; este branch não renumera o guia.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M9.4 — Criar evento pessoal na aba Despesas

- **O que:** na aba Despesas, permita criar um evento pessoal com nome, intervalo e recorrência única, mensal ou anual, inclusive como visitante e offline.
- **Arquivos:** criar `ui/screens/eventos/EventCreateScreen.kt`, `EventCreateViewModel.kt` e `EventCreateViewModelTest.kt`; criar `app/src/test/java/com/oncheck/app/testing/FakeEventRepository.kt`; alterar `HomeScreen.kt`, `NavGraph.kt`, `Routes.kt` e `strings.xml`. A lista e o detalhe entram em M9.5; neste passo, **Eventos** pode abrir a criação, e salvar volta para a Home.
- **Como:**
  1. `EventCreateRoute` e o botão **Eventos** na Home.
  2. `EventCreateViewModel` guarda nome, datas e recorrência. `save()` valida com `EventRules`, chama `createPersonalSeries` e expõe o `seriesId` criado. Falha vira mensagem em português no estado do formulário.
  3. A tela desenha os campos, o seletor de data e o erro. Sem regra de nome ou de intervalo no composable.
  4. Textos em `strings.xml`.
- **Critérios de aceitação:**
  - [ ] A entrada fica na aba Despesas.
  - [ ] Dá para informar nome, início, fim e se é único, mensal ou anual.
  - [ ] Visitante cria sem conta.
  - [ ] Funciona offline.
  - [ ] Nome vazio ou fim antes do início é recusado com mensagem em português.
  - [ ] Texto de tela vem de `strings.xml`. Nenhuma regra fica dentro do composable.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.eventos.EventCreateViewModelTest"`. No emulador: Home → **Eventos**; salvar sem nome; fim antes do começo; criar um evento único. Sem conta. Com modo avião, se der para desligar a rede.
- **Não fazer:** lista e detalhe (M9.5); etapa; vínculo da nota; pedir login; colocar a entrada no Perfil.
- **Ponto de verificação:** o teste do `EventCreateViewModel` passa antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| nome vazio | `"   "` | `"Informe o nome do evento."`; nada gravado |
| nome longo | 61 caracteres | `"O nome do evento deve ter no máximo 60 caracteres."` |
| intervalo | fim no dia anterior ao começo | `"O fim do evento não pode ser antes do começo."` |
| único | nome `Viagem`, hoje, hoje, `UNICA` | série `PESSOAL`, recorrência `UNICA`, edição `PLANEJANDO` |
| mensal | recorrência `MENSAL` | série com `MENSAL` |
| anual | recorrência `ANUAL` | série com `ANUAL` |
| toque duplo | `save` em andamento | uma chamada a `createPersonalSeries` |
| falha | repositório lança | mensagem em português; `createdSeriesId` nulo |

### M9.5 — Listar e detalhar o evento

- **O que:** liste os eventos pessoais, abra o detalhe com os três números e trate vazio e erro. Mostre as quatro situações. Encerrado e cancelado recusam nota nova; cancelado guarda o histórico.
- **Arquivos:** criar `EventListScreen.kt`, `EventListViewModel.kt`, `EventDetailScreen.kt`, `EventDetailViewModel.kt` e os testes; alterar `EventCreateScreen.kt` para abrir o detalhe depois de salvar; alterar `NavGraph.kt`, `Routes.kt`, `strings.xml` e `docs/AVALIACAO.md`.
- **Como:**
  1. **Eventos** passa a abrir `EventListRoute`. A lista observa `observePersonalSeries` e, para cada série, a edição atual. Carregando, vazio, sucesso e erro seguem `UiState`.
  2. O toque abre `EventDetailRoute(seriesId)`. O detalhe observa a série e a edição atual, chama `getTotals` e formata com `MoneyFormatter`.
  3. **Encerrar** e **Cancelar** só aparecem se `EventRules.canAcceptExpense`. Confirmar chama o repositório. Encerrado mostra os congelados. Cancelado mantém o que já estava no detalhe.
  4. Encerrado e cancelado mostram `"Este evento não aceita nota nova."`.
  5. Atualize AV-103 com o caminho Home → **Eventos**.
- **Critérios de aceitação:**
  - [ ] A lista mostra os eventos pessoais e um estado vazio quando não há nenhum.
  - [ ] O detalhe mostra previsto, arrecadado e gasto. Sem movimento, os três são zero.
  - [ ] As situações são planejando, em andamento, encerrado e cancelado.
  - [ ] Encerrado e cancelado recusam nota nova. Cancelado guarda o histórico.
  - [ ] Erro de leitura vira `UiState.Error` com mensagem em português.
  - [ ] Fechar e abrir o app mantém o evento.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: lista vazia; criar; abrir o detalhe com os três zeros; encerrar um evento; cancelar outro e conferir que o nome continua; fechar o app e abrir de novo.
- **Não fazer:** CRUD de etapa (M9.6); ligar nota (M9.8); teto, meta e aporte (M9.10); abrir a próxima edição (M9.12); apagar o evento; tratar lista vazia como erro.
- **Ponto de verificação:** os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| lista vazia | nenhuma série pessoal | `UiState.Success` com lista vazia |
| lista | duas séries | as duas, com nome, intervalo e situação |
| detalhe novo | edição sem etapa, aporte e nota | previsto, arrecadado e gasto `0` |
| planejando | edição recém-criada | situação Planejando; **Encerrar** e **Cancelar** visíveis |
| em andamento | edição `EM_ANDAMENTO` | situação Em andamento |
| encerrar | confirma **Encerrar** | `ENCERRADO`; totais congelados; sem nota nova |
| cancelar | confirma **Cancelar** | `CANCELADO`; nome e intervalo permanecem; sem nota nova |
| cancelar o diálogo | dispensa | status igual |
| série sumida | `seriesId` inexistente | `"Evento não encontrado."` |
| falha da lista | fluxo lança | `UiState.Error` em português |
| falha do detalhe | fluxo lança | `UiState.Error` em português |

## 5. Fora do escopo

- Etapas e a soma previsto versus nota: `feat/eventos/etapas`.
- Ligar a nota na revisão e no detalhe da despesa: `feat/eventos/vincular-despesa`.
- Teto, meta e aporte: `feat/eventos/tetos-e-metas`.
- Abrir a próxima edição: `feat/eventos/recorrencia`. A escolha mensal ou anual já é gravada aqui.
- Lembrete, limite mensal, evento da família e modelos prontos.
- Editar nome ou datas depois de criar.
- Apagar o evento.
- Sincronizar evento pessoal.

## 6. Pegadinhas

- Pedir login para evento pessoal, ou observar a sessão nas telas novas. O `ArchitectureTest` falha.
- Colocar a entrada no Perfil ou numa quarta aba.
- Tratar `"Você ainda não tem um evento."` como `UiState.Error`.
- Recusar o fim no mesmo dia do começo. `endsAt >= startsAt` aceita o mesmo dia se o fim for o fim do dia local.
- Gravar o `DatePicker` em UTC e mostrar o dia anterior no fuso do Brasil.
- Recalcular totais de edição `ENCERRADO` em vez de usar os congelados. `getTotals` já faz isso.
- Apagar a série ao cancelar.
- Deixar regra de nome ou de intervalo no composable.
- Literal de tela fora de `strings.xml`.
- `connectedDebugAndroidTest` desinstala o app. A conferência desta spec é manual, no emulador.
- Antes do primeiro `install`, copiar `databases/` e o APK instalado, com o app parado.

## 7. Commits sugeridos

```text
docs(eventos): spec da tela do evento              refs #267 #268
feat(eventos): criar evento pessoal na aba Despesas refs #267
feat(eventos): lista e detalhe do evento           refs #268
docs(avaliacao): caso do evento pessoal            refs #268
```

## 8. Para a pessoa revisar

- Home → **Eventos**: a lista vazia aparece, sem pedir conta. Criar com nome, datas e recorrência abre o detalhe.
- Nome vazio e fim antes do começo mostram a mensagem em português e não gravam.
- O detalhe novo mostra Planejando e R$ 0,00 nos três números. Encerrar congela. Cancelar mantém o evento e avisa que não aceita nota nova.
- Fechar e abrir o app mantém o evento.
- Onde um erro passaria despercebido: data um dia antes por fuso; visitante caindo em tela de login; lista vazia tratada como falha; cancelar apagando o histórico.
