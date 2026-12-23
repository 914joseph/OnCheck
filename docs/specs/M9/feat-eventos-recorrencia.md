# Spec — `feat/eventos/recorrencia`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho M |
| Depende de | `feat/eventos/etapas` (já na `main`; o detalhe atual também traz teto, meta e aporte) |
| Épico | Eventos |
| Issues | M9.12 (#275) |
| Adequado para | ZCode com a pessoa no loop. A troca de edição só se confere no emulador. |

## 1. Resultado esperado

Numa série mensal ou anual, encerrar congela a edição e o detalhe oferece abrir a próxima. A próxima copia as etapas com as datas deslocadas, sem recibo, vínculo nem aporte. Rodar de novo não duplica a edição. Série única não gera outra.

## 2. Contexto

A seção 2.6 trata a série como o ciclo da família: "aluguel" é a série e "aluguel de janeiro" é a edição. `feat/eventos/modelo` já tem `EventRules.shiftInstant`, `nextEditionPlan` e `openNextEdition`. A tela encerra e congela, mas não abre a edição seguinte. O detalhe e a lista mostram só a edição de maior `startsAt`. Este branch coloca a ação na tela e fecha o caso de gerar duas vezes.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/recorrencia`.
2. `docs/specs/M9/feat-eventos-modelo.md`: próxima edição, `plusMonths` e `plusYears`.
3. `docs/specs/M9/feat-eventos-tela.md` e `docs/specs/M9/feat-eventos-etapas.md`: detalhe, encerrar e edição atual.
4. `domain/model/EventRules.kt`, `domain/repository/EventRepository.kt` e `data/repository/EventRepositoryImpl.kt`: `shiftInstant`, `nextEditionPlan`, `closeEdition`, `openNextEdition`.
5. `ui/screens/eventos/EventDetailScreen.kt`, `EventDetailViewModel.kt` e `EventListViewModel.kt` (`current()`).
6. `app/src/test/java/com/oncheck/app/domain/model/EventRulesTest.kt` e `EventRepositoryImplTest.kt`.
7. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`.
8. `docs/AVALIACAO.md`: seção 5.11, AV-108.

**Estado atual:** o banco está na versão 14. `closeEdition` grava previsto, arrecadado e gasto congelados. `openNextEdition` pega a edição de maior `startsAt`, exige série mensal ou anual e status `ENCERRADO`, e grava a edição nova com as etapas copiadas. A segunda chamada, depois da primeira, encontra a edição nova em `PLANEJANDO` e recusa com `"Encerre a edição atual antes de abrir a próxima."`. Não há teste dessa segunda chamada. `shiftInstant` já leva 31/01/2026 para 28/02/2026 e 31/01/2024 para 29/02/2024. Falta o caso anual de 29/02. O detalhe encerra e esconde as ações; não há botão para a próxima edição. Limite, vínculo e aporte não são copiados. `sharedExpenseId` da etapa é copiado; no evento pessoal ele é nulo.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, da issue e do código que já está na `main`.

- **Onde.** A ação fica no detalhe do evento. Sem aba nova e sem tela de histórico das edições anteriores.
- **Visitante e offline.** O detalhe continua sem `SessionManager`, `AuthRepository` e `SyncRepository`. Só o Room local.
- **Encerrar não abre sozinho.** **Encerrar** continua só congelando. A pessoa confere os números e depois toca em **Abrir a próxima edição**.
- **Quando o botão aparece.** Série `MENSAL` ou `ANUAL` e edição atual `ENCERRADO`. Série `UNICA` encerrada não mostra o botão. Edição `CANCELADO` não mostra o botão e não gera a próxima.
- **Edição atual.** Continua sendo a de maior `startsAt`. Depois de abrir a próxima, o detalhe e a lista passam a essa edição, em `PLANEJANDO`.
- **Cópia.** `openNextEdition` copia nome, previsto e prazo deslocado de cada etapa. Status `PLANEJADA`. Ids novos. Não copia vínculo, despesa, aporte nem limite. A edição nova começa com previsto das etapas copiadas e com arrecadado e gasto zerados.
- **Datas.** `shiftInstant` usa `plusMonths(1)` ou `plusYears(1)` em `ZoneId.systemDefault()` e mantém o horário local. Dia que não existe no mês ou no ano de destino cai no último dia válido: 31/01 vira 28/02, ou 29/02 em ano bissexto; 29/02 anual vira 28/02 no ano seguinte.
- **Não duplicar.** A segunda chamada, com a próxima já aberta, não insere outra edição. O repositório recusa com `"Encerre a edição atual antes de abrir a próxima."`. Toque duplo no botão não dispara duas gerações: o detalhe usa o mesmo `isSubmitting` das outras ações.
- **Edição encerrada.** Os três números congelados não mudam quando a próxima nasce. A despesa ligada continua na edição antiga e no total do mês, pela data dela.
- **Aluguel pessoal.** Série mensal com uma etapa. A próxima traz essa etapa com o prazo um mês depois.
- **Texto.** Tudo o que a pessoa lê vem de `strings.xml`. O botão é **Abrir a próxima edição**.
- **Sem migration e sem dependência nova.** O banco continua na versão 14.
- **Avaliação.** AV-108 cobre criar a série de uma etapa, encerrar e abrir a próxima.

## 4. Tarefas

Uma issue por tarefa.

### M9.12 — Gerar a próxima edição recorrente

- **O que:** no detalhe de uma série mensal ou anual encerrada, permita abrir a próxima edição sem duplicar a anterior.
- **Arquivos:** alterar `EventDetailScreen.kt`, `EventDetailViewModel.kt`, `EventDetailViewModelTest.kt`, `EventRepositoryImpl.kt`, `EventRepositoryImplTest.kt`, `EventRulesTest.kt`, `FakeEventRepository.kt`, `strings.xml` e `docs/AVALIACAO.md`.
- **Como:**
  1. `EventDetailContent` ganha `canOpenNextEdition`. Verdadeiro só se a recorrência não for `UNICA` e o status atual for `ENCERRADO`. A regra de quem pode abrir fica no ViewModel, chamando essa condição; o composable só desenha.
  2. `openNextEdition()` no ViewModel chama `repository.openNextEdition(seriesId)`, com o mesmo `mutate` e `isSubmitting` de encerrar. Falha vira a mensagem da exceção, em português.
  3. O detalhe mostra **Abrir a próxima edição** quando `canOpenNextEdition`. Encerrado e cancelado continuam escondendo encerrar, cancelar, etapa, limite e aporte.
  4. `openNextEdition` permanece numa `withTransaction`. Não copie limite, vínculo nem aporte. Acrescente o teste da segunda chamada e o do aluguel de uma etapa, se ainda não cobrirem o critério.
  5. `EventRulesTest` ganha o deslocamento anual de 29/02/2024 para 28/02/2025, no mesmo horário local.
  6. Atualize AV-108 com o caminho do detalhe.
- **Critérios de aceitação:**
  - [ ] Encerrar congela previsto, arrecadado e gasto da edição.
  - [ ] A próxima edição mensal ou anual copia as etapas com as datas deslocadas.
  - [ ] A próxima edição não copia recibos, vínculos nem aportes.
  - [ ] A edição anterior não é duplicada se a geração rodar de novo.
  - [ ] Evento único não gera edição seguinte.
  - [ ] O aluguel pessoal cabe numa série de uma etapa.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.EventRulesTest"`, `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.data.repository.EventRepositoryImplTest"` e `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.eventos.EventDetailViewModelTest"`. Depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: criar "Aluguel" mensal com uma etapa e uma nota ligada; encerrar e conferir os três números; abrir a próxima; conferir a etapa com a data um mês depois, sem a nota, e os números da edição nova; a lista mostra o intervalo novo. Série única encerrada não mostra o botão.
- **Não fazer:** histórico das edições na tela; copiar teto, meta ou aporte; gerar ao encerrar sem o toque; evento da família (M9.15); lembrete (M9.13); mudar a versão do banco.
- **Ponto de verificação:** os testes da regra, do repositório e do detalhe passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| mensal | 31/01/2026 15:30 | 28/02/2026 15:30 |
| bissexto | 31/01/2024 08:00 | 29/02/2024 08:00 |
| anual | 10/03/2026 09:00 | 10/03/2027 09:00 |
| anual bissexto | 29/02/2024 09:00 | 28/02/2025 09:00 |
| única | `nextEditionPlan` | `"Série única não gera outra edição."` |
| aberta | edição `EM_ANDAMENTO` | `"Encerre a edição atual antes de abrir a próxima."` |
| cópia | duas etapas encerradas | duas etapas `PLANEJADA`, datas deslocadas, ids novos |
| aluguel | uma etapa e uma nota, depois `openNextEdition` | uma etapa nova; vínculo só na edição antiga |
| de novo | `openNextEdition` duas vezes | duas edições na série; a segunda chamada recusa |
| detalhe | mensal encerrada | `canOpenNextEdition` verdadeiro |
| detalhe | única encerrada ou mensal cancelada | `canOpenNextEdition` falso |
| congelado | encerrar com gasto 900, depois abrir a próxima | edição antiga continua com gasto 900 |

## 5. Fora do escopo

- Lembrete da etapa e aviso de teto no canal Prazos: `feat/eventos/lembretes`.
- Limite mensal por categoria na Home: `feat/eventos/orcamento-mensal`.
- Evento da família e etapa ligada a despesa compartilhada: `feat/eventos/familia`.
- Recorrência da despesa da família: já está em `feat/familia/recorrencia`.
- Lista ou tela das edições anteriores.
- Copiar teto, meta ou aporte para a edição nova.
- Reabrir edição encerrada ou cancelada.
- Apagar o evento na tela.

## 6. Pegadinhas

- Abrir a próxima dentro de **Encerrar** e a pessoa não ver os números congelados.
- Mostrar o botão em série única ou em edição cancelada.
- Copiar o vínculo ou o aporte e a edição nova nascer com gasto ou arrecadado.
- `plusMonths` sem regra para 31 e fevereiro. O `java.time` já limita o dia; o teste tem de falhar se alguém trocar por soma fixa de dias.
- Segunda chamada criar outra edição porque a atual deixou de ser a encerrada e o código olhou a edição errada.
- O detalhe continuar na edição antiga depois de gerar, porque `current()` não observou a lista nova.
- Pedir login. O `ArchitectureTest` falha.
- Literal de tela fora de `strings.xml`.
- `connectedDebugAndroidTest` desinstala o app. A conferência desta spec é manual, no emulador.
- Antes do primeiro `install`, copiar `databases/` e o APK instalado, com o app parado.

## 7. Commits sugeridos

```text
docs(eventos): spec da próxima edição recorrente    refs #275
feat(eventos): abrir a próxima edição da série      refs #275
docs(avaliacao): caso da edição recorrente          refs #275
```

## 8. Para a pessoa revisar

- Evento mensal com uma etapa: **Encerrar** congela os números e mostra **Abrir a próxima edição**. A próxima traz a etapa com a data deslocada, sem a nota. A edição encerrada não muda.
- Evento único encerrado não mostra o botão. Cancelar também não gera a próxima.
- Onde um erro passaria despercebido: próxima edição com a nota antiga; segunda geração duplicando o mês; 31 de janeiro virando 3 de março; série única ganhando fevereiro.
