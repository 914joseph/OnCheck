# Spec — `feat/eventos/orcamento-mensal`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho P |
| Depende de | `feat/eventos/tetos-e-metas` e `feat/dashboard-home` (já na `main`) |
| Épico | Eventos |
| Issues | M9.14 (#277) |
| Adequado para | ZCode com a pessoa no loop. O aviso na Home precisa de conferência no emulador. |

## 1. Resultado esperado

Na Home, a pessoa define, troca e remove um limite mensal opcional por categoria. Estourar avisa em português, mostra quanto passou e salva a despesa. Sem limite, não há aviso. A despesa conta uma vez no limite do mês, mesmo ligada a um evento. Aporte de evento não entra nesse limite.

## 2. Contexto

A seção 2.6 trata o limite mensal da Home como a mesma regra do teto, com escopo no mês. `EventRules.ceilingOverage` devolve quanto passou e `canSaveDespiteCeiling` é verdadeiro. O teto do evento compara só as notas ligadas à edição. O mês soma cada despesa uma vez, pela data dela, e ignora aporte. Este branch grava o limite por categoria, mostra o gasto do mês na Home e avisa na revisão e na Home. Widget, teto dentro do evento e notificação de estouro ficam de fora.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/orcamento-mensal`.
2. `docs/specs/M9/feat-eventos-tetos-e-metas.md`: vazio não é zero, aviso sem bloquear, `MoneyFormatter`.
3. `domain/model/EventRules.kt` (`ceilingOverage`, `canSaveDespiteCeiling`, `ceilingWarnings`, `monthTotalCents`) e `domain/model/DashboardCalculator.kt` (`expensesInMonth`, `categoryTotals`).
4. `ui/screens/home/HomeScreen.kt`, `HomeViewModel.kt` e `CategoryChart.kt`.
5. `ui/screens/review/ReviewExpenseViewModel.kt` e `ReviewExpenseScreen.kt`: aviso de teto sem impedir o salvar.
6. `data/local/EventLimitEntity.kt`, `EventLimitDao.kt`, `AppDatabase.kt` e `di/DatabaseModule.kt`: versão 14, exclusão lógica e reativar linha excluída.
7. `data/repository/ExpenseRepositoryImpl.kt` (`deleteCategory`) e `data/local/CategoryDao.kt`.
8. `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt` e `app/schemas/`.
9. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`.
10. `docs/AVALIACAO.md`: seção 5.11, AV-107.

**Estado atual:** o banco está na versão 14. A Home mostra total do mês, gráfico por categoria e a lista. Não há limite mensal. `observeExpenses` já esconde despesa excluída. `deleteCategory` reatribui as notas e apaga a categoria de verdade. A revisão avisa teto de evento e salva mesmo assim. Aporte não entra em `observeExpenses` nem no total do mês.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, da issue e do código que já está na `main`.

- **Onde.** Definir, trocar e remover o limite ficam na Home, numa seção **Limites do mês** abaixo do gráfico. Sem aba nova e sem rota nova.
- **Escopo.** Um limite vigente por categoria. Vale para o mês que a Home estiver mostrando e para o mês da data da nota na revisão. Trocar o valor vale daqui para a frente em qualquer mês; não há histórico por competência.
- **Visitante e offline.** Home e revisão não passam a importar `SessionManager` nem `AuthRepository` por causa deste limite. Só o Room local. Sem schema remoto e sem sync.
- **Tabela.** `monthly_category_limits`: `id`, `categoryId`, `amountCents`, `createdAt`, `updatedAt`, `deletedAt`, `syncStatus`. Índice único em `categoryId`. FK de `categoryId` para `categories(id)` com `ON DELETE CASCADE`. Banco sobe para a versão 15. Sem `fallbackToDestructiveMigration`. Schema exportado em `app/schemas/`.
- **Vazio não é zero.** Campo vazio remove o limite. `"0,00"` é limite de verdade e grava `0`.
- **Valor.** A entrada passa por `MoneyFormatter.maskAmountInput` e `parseToCents`. Centavos em `Long`. Vírgula decimal aceita. Inválido: `"Informe o valor do limite."`. Negativo: `"O valor não pode ser negativo."`. Categoria inexistente: `"A categoria não existe mais."`. Segundo limite ativo da mesma categoria: `"Já existe um limite mensal desta categoria."`.
- **Gravação.** Sem linha ativa: `save`. Com linha ativa: `update`. Remover: `delete`, com confirmação. Toque duplo não grava duas vezes. `save`, se achar linha excluída da mesma `categoryId`, reativa a linha e grava o valor novo.
- **Gasto do mês.** Soma o `amountCents` das despesas vivas daquela categoria no mês da data, em `ZoneId.systemDefault()`, uma vez por `id`. Não soma de novo porque a nota está num evento. Não soma aporte. Despesa na lixeira não entra. `EventRules.monthTotalCents` continua ignorando aporte; o limite mensal usa a mesma lista de despesas da Home.
- **Regra compartilhada.** `MonthlyLimitRules` reusa `EventRules.ceilingOverage` e `canSaveDespiteCeiling`. Sem teto mensal da categoria, não há aviso. Igual ao limite não estoura. Zero estoura com qualquer gasto positivo.
- **Aviso.** Sem limite, não há aviso. Com estouro, a mensagem é `"O limite mensal de %1$s foi ultrapassado em %2$s."`, com o nome da categoria e o valor formatado por `MoneyFormatter`. Na revisão, o gasto é o do mês da nota mais o valor pendente, sem contar a mesma nota duas vezes se ela já estiver gravada. Na Home, o gasto é o do mês selecionado. A despesa é salva mesmo assim.
- **Categoria apagada.** O `CASCADE` tira o limite. As notas reatribuídas passam a contar no limite da categoria de destino, se houver.
- **Texto.** Tudo o que a pessoa lê vem de `strings.xml`. Identificador de código em inglês.
- **Sem dependência nova.**
- **Avaliação.** AV-107 cobre definir o limite na Home, lançar nota acima dele também ligada a um evento, ver o aviso, salvar e conferir que a nota conta uma vez.

## 4. Tarefas

Uma issue por tarefa.

### M9.14 — Limitar o gasto mensal por categoria

- **O que:** na Home, permita definir, trocar e remover o limite mensal de uma categoria; avise o estouro sem bloquear o salvamento; conte cada despesa uma vez no mês.
- **Arquivos:** criar `domain/model/MonthlyCategoryLimit.kt`, `domain/model/MonthlyLimitRules.kt`, `domain/repository/MonthlyLimitRepository.kt`, `data/local/MonthlyCategoryLimitEntity.kt`, `data/local/MonthlyCategoryLimitDao.kt`, `data/repository/MonthlyLimitRepositoryImpl.kt`, testes da regra, do repositório, da migration, da Home e da revisão; alterar `AppDatabase.kt`, `DatabaseModule.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, `HomeViewModelTest.kt`, `ReviewExpenseViewModel.kt`, `ReviewExpenseScreen.kt`, `ReviewExpenseViewModelTest.kt`, `MigrationTest.kt`, `strings.xml` e `docs/AVALIACAO.md`. O schema `15.json` sai do compilador.
- **Como:**
  1. Suba `version` para 15. Registre `MIGRATION_14_15`. A migration cria a tabela vazia e preserva `expenses`.
  2. `MonthlyLimitRules.spentCents` recebe as despesas, o mês, a categoria e, na revisão, a nota pendente. Deduplica por `id`. `warnings` devolve um aviso por categoria estourada. Sem Android.
  3. `MonthlyLimitRepository` observa os limites vivos, grava, atualiza e remove. `MonthlyLimitRepositoryImpl` valida com `require` em português e reativa linha excluída.
  4. A Home observa limites, despesas e o mês selecionado. A seção lista cada limite com o gasto daquele mês. **Definir limite** abre o diálogo com categoria e valor. Toque no limite existente troca o valor. **Remover** pede confirmação. Sem limite, a seção mostra `"Nenhum limite mensal."` e o botão de definir. Sem regra de soma no composable.
  5. A revisão observa os limites e as despesas, calcula o aviso do mês da data da nota e mostra o texto. **Confirmar** salva como hoje, com ou sem evento.
  6. Atualize AV-107 com o caminho da Home e da revisão.
- **Critérios de aceitação:**
  - [ ] Dá para definir, trocar e remover o limite de uma categoria no mês.
  - [ ] Estourar avisa em português, mostra quanto passou e salva a despesa.
  - [ ] Sem limite, não há aviso.
  - [ ] A despesa conta uma vez no limite do mês, mesmo quando também está num evento.
  - [ ] Aporte de evento não entra nesse limite.
  - [ ] Há teste que falha se a mesma nota contar duas vezes.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.MonthlyLimitRulesTest"`, depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: Home sem limite, revisar nota e conferir que não há aviso mensal; definir limite de Alimentação abaixo da nota; na revisão, conferir o aviso com o valor que passou; confirmar e conferir que a despesa está na lista; ligar a mesma nota a um evento e conferir que o gasto do limite não dobrou; registrar aporte e conferir que o gasto do limite não mudou; trocar o limite; remover e conferir que o aviso some.
- **Não fazer:** widget de tela inicial; teto dentro do evento (M9.10); bloquear o salvar; gravar aporte como despesa; aviso no canal Prazos; sync do limite; `Double` no valor; histórico de limite por mês.
- **Ponto de verificação:** o teste de `MonthlyLimitRules` passa antes de seguir. No fim, os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| sem limite | gasto 150, nenhum limite | nenhum aviso |
| abaixo | gasto 80, limite 100 | nenhum aviso |
| igual | gasto 100, limite 100 | nenhum aviso |
| estouro | gasto 150, limite 100 | passou `50` |
| zero | gasto 1, limite 0 | passou `1` |
| outra categoria | Alimentação 40, limite 30; Transporte 10, limite 30 | só Alimentação passou `10` |
| revisão | gasto 80, nota 50, limite 100 | passou `30`; salvar grava |
| já gravada | nota 50 já na lista, pendente a mesma id | gasto `50`, sem dobrar |
| evento | nota 50 ligada a um evento | gasto `50` |
| duplicata de id | a mesma despesa duas vezes na lista | gasto uma vez |
| aporte | aporte 2000, despesas 150, limite 200 | gasto `150`; aporte fora |
| outro mês | nota de novembro, Home em dezembro | não entra em dezembro |
| lixeira | despesa excluída | não entra |
| vazio | campo `""` com limite existente | `delete`; categoria permanece |
| vírgula | `"80,50"` | `8050` |
| zero gravado | `"0,00"` | `amountCents = 0`, limite existe |
| inválido | `"abc"` | `"Informe o valor do limite."` |
| toque duplo | `save` em andamento | uma gravação |
| recriar | remove o limite e grava de novo | um limite ativo; sem falha de índice |
| categoria some | apaga a categoria | o limite some com ela |

## 5. Fora do escopo

- Teto e meta do evento: já estão em `feat/eventos/tetos-e-metas`.
- Aviso único de teto no canal Prazos: já está em `feat/eventos/lembretes`.
- Widget de tela inicial: continua no backlog.
- Evento da família: `feat/eventos/familia`.
- Orçamento do mês inteiro, sem categoria.
- Sincronizar o limite com a conta.
- Histórico de limite por competência.

## 6. Pegadinhas

- Somar a nota no mês e de novo por estar no evento. São escopos diferentes da mesma regra.
- Somar aporte no gasto do limite. Aporte não é despesa.
- Tratar campo vazio como zero. Zero é limite de verdade; vazio remove o limite.
- Usar `Double` no valor. A conversão passa por `MoneyFormatter`.
- Recusar o salvar da revisão porque o limite estourou. `canSaveDespiteCeiling` já é verdadeiro.
- Contar despesa da lixeira. `observeExpenses` já filtra; a regra não pode receber lixeira por outro caminho.
- Recriar limite depois de `delete` e bater no índice único. `save` reativa a linha excluída.
- Esquecer a migration, o registro em `DatabaseModule` ou o schema `15.json`.
- Pedir login. O limite é local, inclusive para o visitante.
- Literal de tela fora de `strings.xml`.
- Deixar a conta do quanto passou no composable.
- `connectedDebugAndroidTest` desinstala o app. A conferência desta spec é manual, no emulador.
- Antes do primeiro `install`, copiar `databases/` e o APK instalado, com o app parado.

## 7. Commits sugeridos

```text
docs(eventos): spec do limite mensal por categoria     refs #277
feat(eventos): gravar limite mensal por categoria      refs #277
feat(eventos): avisar limite mensal na Home            refs #277
docs(avaliacao): caso do limite mensal                 refs #277
```

## 8. Para a pessoa revisar

- Home → **Limites do mês**: definir Alimentação `30,00`; o gasto do mês aparece ao lado. Trocar para `50,00`. Remover tira o limite e a categoria continua.
- Sem limite, a revisão e a Home não avisam. Com limite abaixo do gasto, o aviso diz quanto passou e **Confirmar** salva a despesa.
- A mesma nota ligada a um evento continua uma vez no gasto do limite. Aporte não mexe nesse gasto.
- Trocar o mês na Home recalcula o gasto; o limite da categoria permanece.
- Onde um erro passaria despercebido: nota dobrada por causa do evento; aporte inflando o gasto; vazio gravado como zero; salvar bloqueado no estouro; migration apagando despesa antiga.
