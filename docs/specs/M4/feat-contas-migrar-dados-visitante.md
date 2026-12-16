# Spec — `feat/contas/migrar-dados-visitante`

| | |
|---|---|
| Fase | M4 · Prioridade P2 · Tamanho P |
| Depende de | `feat/contas/sincronizacao` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.31 (#178) |
| Adequado para | Copilot sozinho na implementação; a confirmação é visual. |

## 1. Resultado esperado

No login ou no cadastro que cria sessão, se o aparelho tiver despesas vivas sem dono, o app
pergunta quantas são e só envia se a pessoa confirmar. Recusar ou falhar o envio deixa os dados
no aparelho, sem marcá-los como sincronizados.

## 2. Contexto

O roadmap (M4.31) pede a pergunta "Encontramos X despesas neste aparelho. Enviar para sua conta?"
no primeiro login com dados locais. O `PLANO-CORE-FINAL.md` (§4.3) e a M4.26 deixaram o primeiro
envio explícito: `SyncMode.AUTOMATIC` não sobe despesa com `ownerId` nulo enquanto
`uploadsEnabled` for falso, e o login só agenda o modo automático. O AV-65 registra esse
comportamento. Este branch troca o silêncio do login pela pergunta; o botão e o gesto de puxar
continuam sendo um consentimento posterior.

**Leia antes de começar** (nesta ordem):

1. `data/repository/SyncRepositoryImpl.kt`: `shouldPush`, `pushExpenses` e o ponto em que
   `uploadsEnabled` é ligado. A falha de `syncNow` não apaga linha nem marca `SYNCED`.
2. `data/local/ExpenseDao.kt`: `ownerId` nulo é dado de visitante; `detachFromAccount` faz isso
   ao sair mantendo os dados. `saveExpense` grava `syncStatus = PENDING` e não preenche `ownerId`.
3. `ui/navigation/NavGraph.kt`: `enterMain` depois do login aberto pelo Perfil só volta para a
   Home já empilhada, na aba que estava aberta.
4. `data/sync/SyncStartup.kt`: sessão autenticada agenda sync automático. Isso não pode passar a
   enviar antes da resposta.
5. `docs/AVALIACAO.md`: AV-65 e o parágrafo da primeira sincronização.

**Estado atual:** entrar na conta não mostra pergunta e não envia despesa de visitante. "Sincronizar
agora" e puxar a lista chamam `syncNow()` (modo manual), sobem o que não tem dono e ligam
`uploadsEnabled`.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- A pergunta só aparece na entrada que acabou de criar sessão (e-mail, Google ou cadastro com
  sessão). Abrir o app já logado não pergunta de novo.
- A contagem é de despesas vivas sem dono (`ownerId` nulo e `deletedAt` nulo), inclusive as que
  estão `PENDING` porque o cadastro grava assim. Excluídas e as que já têm dono ficam de fora.
- Aceitar chama `syncNow(SyncMode.MANUAL)`. É o mesmo envio do botão: sobe categorias e despesas,
  marca as enviadas como `SYNCED` com o `ownerId` da sessão e só então liga `uploadsEnabled`.
- Recusar, fechar o diálogo ou errar a contagem não chama o servidor, não muda `syncStatus` e não
  liga `uploadsEnabled`. "Sincronizar agora" e puxar a lista continuam podendo enviar depois: são
  outro gesto explícito, o do plano.
- Falha no envio mostra a frase em português já usada na conta, mantém o diálogo para tentar de
  novo e não apaga nada. O sync manual já não marca `SYNCED` nem liga o envio futuro se o push
  lança.
- O sync automático disparado pelo login continua sem subir dado sem dono. A pergunta não pode
  perder essa corrida.
- Texto novo vem de `strings.xml`. A frase da issue é o corpo do diálogo, com plural.

## 4. Tarefas

### M4.31 — Migrar os dados do visitante para a conta

- **O que:** perguntar no login com dados locais e sincronizar só se a pessoa aceitar.
- **Arquivos:**
  - alterar `ExpenseDao` (`countUnownedLive`), `SyncRepository` e `SyncRepositoryImpl`;
  - criar `ui/screens/guestmigration/GuestMigrationViewModel.kt` e `GuestMigrationDialog.kt`;
  - alterar `NavGraph.kt`, `strings.xml` e `ArchitectureTest` (a pasta nova observa o sync);
  - alterar `docs/AVALIACAO.md` e a frase de cadastro que diz que nada é enviado até o botão;
  - testes: `GuestMigrationViewModelTest`, caso novo em `SyncRepositoryImplTest`.
- **Como:**
  1. `countUnownedLiveExpenses()` lê o DAO em `Dispatchers.IO`. O padrão da interface é `0`, para
     os fakes que não participam desta pergunta.
  2. `enterMain(offerGuestMigration = true)` só nos `onSignedIn` de entrar e de criar conta. A
     flag fica no `savedStateHandle` da `MainRoute`. Visitante, saída e exclusão de conta não
     ligam a flag. Abrir o app direto na Home também não.
  3. O `GuestMigrationViewModel` só conta quando `onSignedIn()` roda. Contagem `0` não abre
     diálogo. Contagem maior abre com esse número, sem chamar `syncNow`. Uma segunda chamada
     enquanto a pergunta está aberta ou a contagem está em curso não dispara outra leitura.
  4. O diálogo fica no `MainScreen`, por cima de qualquer aba: o login pelo Perfil volta para a
     aba que já estava aberta.
  5. **Enviar** chama `syncNow(SyncMode.MANUAL)` uma vez. Enquanto envia, os dois botões e o
     fechar ficam sem efeito. Sucesso fecha o diálogo. Falha volta o botão e mostra
     `Throwable.toAccountMessageRes()`, com a mesma contagem.
  6. **Agora não** e o toque fora fecham sem sync. Um login seguinte, com a mesma despesa ainda
     sem dono, pergunta de novo. Fechar o app já logado não pergunta.
  7. Tabela:

     | Ação | Servidor | `syncStatus` | `uploadsEnabled` |
     |---|---|---|---|
     | Abrir o diálogo | não chama | igual | igual |
     | Agora não | não chama | igual | igual |
     | Enviar com sucesso | upsert manual | `SYNCED` e `ownerId` da sessão | `true` |
     | Enviar com falha | a chamada que falhou | continua `LOCAL` ou `PENDING` | `false` |

- **Critérios de aceitação:**
  - [ ] A pergunta mostra a contagem exata de despesas vivas sem dono.
  - [ ] Aceitar envia os dados e marca como sincronizados.
  - [ ] Recusar mantém os dados locais e não envia.
  - [ ] Falha no envio não apaga os dados locais.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug`,
  `./gradlew ktlintCheck`. No emulador: criar despesas como visitante, entrar, conferir o número,
  recusar e aceitar, e repetir o envio sem rede.
- **Não fazer:** lixeira (M4.33), mudar a regra do modo automático, perguntar de novo toda vez que
  o app abre.
- **Ponto de verificação:** os testes do ViewModel e do repositório passam antes de seguir para o
  emulador.

## 5. Fora do escopo

- Lixeira de 30 dias (M4.33).
- Recuperar senha (M4.32).
- Itens da nota e foto do recibo continuam locais, como no motor atual.
- Separar "nunca enviar estas despesas" de "agora não": recusar não bloqueia o botão de sincronizar.

## 6. Pegadinhas

- Observar `Session.Authenticated` na abertura do app pergunta de novo para quem já recusou e
  continuou logado. O gatilho é a navegação do login, não a sessão restaurada.
- `saveExpense` grava `PENDING` com `ownerId` nulo. Filtrar só `syncStatus = LOCAL` esconde
  despesa criada como visitante.
- Chamar `syncNow()` sem modo, ou o automático, no aceitar: o automático não sobe dado sem dono
  e a pessoa acha que enviou.
- Ligar `uploadsEnabled` ou `markSynced` antes do upsert voltar sem erro. Os dois ficam no fim do
  `doSync`, depois do push.
- Consumir a flag de navegação dentro de um `LaunchedEffect` cancela esse efeito, não a coroutine
  do `viewModelScope`. A contagem tem de viver no ViewModel.
- O diálogo na Home some quando o login volta para a aba Perfil.

## 7. Commits sugeridos

```text
docs(migration): spec da pergunta no primeiro login          refs #178
feat(migration): perguntar antes de enviar dados do visitante   refs #178
docs(avaliacao): caso do envio dos dados do visitante        refs #178
```

## 8. Para a pessoa revisar

- Visitante com 1 despesa entra: o diálogo diz "1 despesa". Com 2, "2 despesas". Uma excluída
  antes de entrar não entra na conta.
- **Agora não:** a lista segue igual e a despesa não aparece no Supabase. **Sincronizar agora**
  depois disso ainda envia.
- **Enviar** sem rede: mensagem em português, despesas na lista. Com rede, o diálogo some e o
  indicador da Home chega a sincronizado.
- Fechar e abrir o app já logado, depois de recusar, não mostra o diálogo de novo.
- Entrar sem despesa local não mostra o diálogo; o sync automático pode trazer o que já estava
  na conta.
