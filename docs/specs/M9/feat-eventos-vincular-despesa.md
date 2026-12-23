# Spec — `feat/eventos/vincular-despesa`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho M |
| Depende de | `feat/eventos/etapas` (já na `main`) |
| Épico | Eventos |
| Issues | M9.8 (#271), M9.9 (#272) |
| Adequado para | ZCode com a pessoa no loop. A revisão e o detalhe da despesa só se conferem no emulador. |

## 1. Resultado esperado

Na revisão, a pessoa inclui a nota inteira num evento pessoal em aberto e, se quiser, numa etapa. No detalhe da despesa, liga ou desliga depois. A despesa continua uma vez no mês. Desligar ou apagar o evento não apaga a despesa.

## 2. Contexto

A seção 2.6 trata o evento como ocasião, não como segunda despesa. `feat/eventos/modelo` já grava o vínculo: uma despesa em no máximo uma edição, nota inteira, encerrado e cancelado recusam nota nova. `feat/eventos/etapas` mostra a soma com o valor da nota quando o vínculo existe. Este branch coloca o vínculo na revisão e no detalhe da despesa. Teto, meta, aporte, família e apagar o evento na tela ficam nos branches seguintes.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/vincular-despesa`.
2. `docs/specs/M9/feat-eventos-modelo.md`, `docs/specs/M9/feat-eventos-tela.md` e `docs/specs/M9/feat-eventos-etapas.md`.
3. `domain/repository/EventRepository.kt`, `domain/model/EventRules.kt` e `data/repository/EventRepositoryImpl.kt`: `linkExpense`, `unlinkExpense` e `deleteSeries`.
4. `ui/screens/review/ReviewExpenseScreen.kt` e `ReviewExpenseViewModel.kt`: a revisão salva a despesa; o vínculo só existe depois disso.
5. `ui/screens/detail/ExpenseDetailScreen.kt` e `ExpenseDetailViewModel.kt`.
6. `ui/screens/eventos/EventListViewModel.kt`: a edição atual é a de maior `startsAt`.
7. `ui/screens/review/ExpenseForm.kt`: o seletor de categoria com `DropdownMenu`.
8. `domain/model/DashboardCalculator.kt`: o total do mês soma a despesa pela data dela.
9. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`.
10. `docs/AVALIACAO.md`: seção 5.11, AV-104 e AV-105.

**Estado atual:** `linkExpense` e `unlinkExpense` já existem. A revisão tem **Dividir com a família** e não lista evento. O detalhe da despesa não mostra vínculo. `EventRepository` observa vínculos por edição e ainda não observa o vínculo de uma despesa. Não há tela para apagar o evento. O banco está na versão 14. O total do mês não olha o evento.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, das issues e do código que já está na `main`.

- **Entrada na revisão.** Ao lado de **Dividir com a família**, o seletor **Incluir neste evento** e, se o evento tiver etapa, **Nesta etapa**. Vale para a revisão do recibo e para o cadastro manual, que usam a mesma tela.
- **Lista.** Eventos pessoais cuja edição atual aceita nota (`PLANEJANDO` ou `EM_ANDAMENTO`). Encerrado e cancelado não aparecem. Sem evento em aberto, o seletor mostra `"Nenhum evento em aberto."` e a nota ainda pode ser salva.
- **Etapa.** Opcional. Sem etapa escolhida, a nota entra na edição. Itens da nota não são repartidos.
- **Nota inteira.** `linkExpense` recebe o `amountCents` da despesa salva. Não há valor parcial.
- **Ordem.** A revisão grava a despesa primeiro e só então chama `linkExpense`. Se o vínculo falhar, a despesa permanece; um novo toque em salvar tenta o vínculo de novo, sem criar outra despesa.
- **Sem evento.** Dá para confirmar a revisão sem escolher evento. Nada é vinculado.
- **Uma edição.** A mesma despesa não entra em duas edições. A regra e o índice já recusam com `"Esta despesa já está em outro evento."`.
- **Detalhe.** Mostra o nome do evento e, se houver, o da etapa. Sem vínculo: `"Esta nota não está em nenhum evento."`. **Ligar a um evento** abre o mesmo par de seletores. **Desligar do evento** chama `unlinkExpense` e pede confirmação.
- **Já ligada.** Para mudar de evento, desliga e liga de novo. Encerrado continua visível no detalhe; desligar segue permitido.
- **Mês.** O total da Home continua somando a despesa uma vez, pela data dela. Ligar, desligar ou apagar o evento não altera esse total.
- **Apagar e família.** `deleteSeries` e `unlinkFamily` só desfazem o vínculo. A tela de apagar o evento e o evento da família ficam fora deste branch. Os testes do repositório cobrem os dois critérios.
- **Visitante e offline.** A revisão e o detalhe da despesa não passam a exigir conta para o vínculo pessoal. Só o Room local.
- **Leitura do vínculo.** `EventRepository.observeLinkByExpenseId` observa o vínculo da despesa, sem a tela falar com o DAO.
- **Texto.** Tudo o que a pessoa lê vem de `strings.xml`. Identificador de código em inglês.
- **Sem migration e sem dependência nova.** O banco continua na versão 14.
- **Avaliação.** AV-104 passa a citar o vínculo quando a ação existir. AV-105 cobre incluir na revisão, desligar no detalhe e o total do mês. Apagar o evento na tela continua pendente.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M9.8 — Incluir a nota no evento na revisão

- **O que:** na revisão, ofereça **Incluir neste evento** e, quando houver etapa, **Nesta etapa**. A nota entra inteira, depois de a despesa existir.
- **Arquivos:** alterar `EventRepository.kt`, `EventRepositoryImpl.kt`, `EventLinkDao.kt`, `FakeEventRepository.kt`, `ReviewExpenseViewModel.kt`, `ReviewExpenseScreen.kt` e `strings.xml`; criar `ReviewExpenseViewModelTest.kt` e, se ajudar a lista, um auxiliar em `ui/screens/eventos`.
- **Como:**
  1. A revisão observa os eventos pessoais em aberto. Escolher um evento carrega as etapas da edição atual.
  2. Confirmar valida o formulário, salva a despesa e, se houver edição escolhida, chama `linkExpense` com o valor inteiro e a etapa opcional.
  3. Sem evento, salva como hoje. Encerrado e cancelado não entram na lista.
  4. Toque duplo não grava duas despesas. Falha do vínculo vira mensagem em português; a despesa já salva não se duplica no retry.
  5. Textos em `strings.xml`. Sem regra de vínculo no composable.
- **Critérios de aceitação:**
  - [ ] A revisão lista os eventos pessoais em aberto e, depois, as etapas do evento escolhido.
  - [ ] A nota inteira entra numa edição. Itens da nota não são repartidos.
  - [ ] A mesma despesa não entra em duas edições.
  - [ ] Dá para salvar a nota sem escolher evento.
  - [ ] Edição encerrada ou cancelada não aparece na lista.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.review.ReviewExpenseViewModelTest"`. No emulador: criar um evento com etapa; revisar uma despesa; incluir no evento e na etapa; conferir o gasto no detalhe do evento; salvar outra despesa sem evento.
- **Não fazer:** ligar ou desligar no detalhe (M9.9); repartir itens; teto (M9.10); criar o vínculo antes da despesa.
- **Ponto de verificação:** o teste do `ReviewExpenseViewModel` passa antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| lista | série `PLANEJANDO` e série `ENCERRADO` | só a aberta |
| cancelada | edição `CANCELADO` | fora da lista |
| etapas | evento com `Buffet` | a etapa aparece depois da escolha |
| sem evento | confirmar sem seleção | despesa salva; nenhum vínculo |
| com etapa | evento e `Buffet` | vínculo com `editionId` e `stageId` |
| sem etapa | evento, etapa vazia | vínculo só com `editionId` |
| nota inteira | despesa 1250 | `linkExpense` com 1250 |
| itens | nota com dois itens | os dois itens ficam na despesa; um vínculo |
| toque duplo | `saveExpense` em andamento | uma despesa |
| vínculo falha | `linkExpense` lança | despesa salva; retry não cria outra |
| falha | repositório de despesa lança | mensagem em português; nada vinculado |

### M9.9 — Ligar ou desligar a despesa no detalhe

- **O que:** no detalhe da despesa, mostre o evento e a etapa, e permita ligar ou desligar depois.
- **Arquivos:** alterar `ExpenseDetailViewModel.kt`, `ExpenseDetailScreen.kt`, `ExpenseDetailViewModelTest.kt`, `EventRepository.kt`, `EventRepositoryImpl.kt`, `EventLinkDao.kt`, `FakeEventRepository.kt`, `EventRepositoryImplTest.kt`, `strings.xml` e `docs/AVALIACAO.md`.
- **Como:**
  1. `observeLinkByExpenseId` alimenta o detalhe. Sem vínculo, a tela diz que a nota não está em nenhum evento.
  2. **Ligar a um evento** usa a mesma lista de eventos em aberto e de etapas. Confirmar chama `linkExpense`.
  3. **Desligar do evento** confirma e chama `unlinkExpense`. A despesa permanece.
  4. `deleteSeries` e `unlinkFamily` continuam sem apagar a despesa. O total do mês não muda.
  5. Atualize AV-104 e AV-105 com o caminho da revisão e do detalhe.
- **Critérios de aceitação:**
  - [ ] O detalhe mostra o evento e a etapa, ou que a nota não está em nenhum evento.
  - [ ] Dá para ligar e desligar depois de salva.
  - [ ] A despesa continua uma vez no total do mês, pela data dela.
  - [ ] Desligar o evento não apaga a despesa.
  - [ ] Apagar o evento não apaga a despesa.
  - [ ] Sair da família, quando o escopo for família, só desfaz o vínculo.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: detalhe sem evento; ligar a um evento e a uma etapa; conferir o total do mês; desligar; conferir de novo o total e que a despesa continua. Apagar o evento e sair da família ficam no teste do repositório, porque essas ações ainda não estão na tela.
- **Não fazer:** teto e meta (M9.10); mudar a regra do total do mês; apagar o evento na tela; evento da família.
- **Ponto de verificação:** os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| sem vínculo | despesa salva sem evento | `"Esta nota não está em nenhum evento."` |
| com etapa | vínculo com evento e etapa | nome do evento e da etapa |
| ligar | escolhe evento em aberto | vínculo gravado; detalhe atualiza |
| desligar | confirma | vínculo some; despesa permanece |
| mês | ligar e desligar | total do mês igual |
| duas edições | despesa já ligada | `"Esta despesa já está em outro evento."` |
| encerrado | edição `ENCERRADO` | fora da lista de ligar |
| apagar série | `deleteSeries` | vínculo some; despesa permanece |
| sair da família | `unlinkFamily` | vínculo some; despesa permanece |

## 5. Fora do escopo

- Teto, meta e aporte: `feat/eventos/tetos-e-metas`.
- Abrir a próxima edição: `feat/eventos/recorrencia`.
- Evento da família, foto compartilhada e `sharedExpenseId`.
- Apagar o evento na tela.
- Editar o vínculo na tela de editar despesa.
- Repartir itens da nota entre etapas.
- Limite mensal na Home: `feat/eventos/orcamento-mensal`.

## 6. Pegadinhas

- Criar o vínculo antes de a despesa existir. `linkExpense` recusa com `"Despesa não encontrada."`.
- Salvar de novo depois de falha no vínculo e criar uma segunda despesa.
- Somar a nota de novo no dashboard por causa do evento. O evento é outra lente.
- Listar edição encerrada ou cancelada.
- Tratar etapa como obrigatória.
- Pedir login para o vínculo pessoal. A revisão não pode importar `SessionManager`.
- Literal de tela fora de `strings.xml`.
- Deixar a regra de uma edição ou de nota inteira no composable.
- `connectedDebugAndroidTest` desinstala o app. A conferência desta spec é manual, no emulador.
- Antes do primeiro `install`, copiar `databases/` e o APK instalado, com o app parado.

## 7. Commits sugeridos

```text
docs(eventos): spec do vínculo da nota           refs #271 #272
feat(eventos): incluir a nota no evento na revisão refs #271
feat(eventos): ligar ou desligar a despesa no detalhe refs #272
docs(avaliacao): caso do vínculo da nota         refs #271 #272
```

## 8. Para a pessoa revisar

- Revisão → **Incluir neste evento**: a lista mostra só evento em aberto. Com etapa, **Nesta etapa** aparece. Confirmar sem evento salva a despesa. Confirmar com evento e etapa faz o gasto aparecer no detalhe do evento.
- Detalhe da despesa: sem vínculo, a frase de nenhum evento. Ligar e desligar atualizam o detalhe. O total do mês não muda. A despesa continua depois de desligar.
- Onde um erro passaria despercebido: vínculo antes de salvar; retry duplicando a despesa; encerrado na lista; total do mês dobrado; desligar apagando a despesa.
