# Spec — `feat/familia/tela-familia`

| | |
|---|---|
| Fase | M6 · Prioridade P1 · Tamanho M |
| Depende de | `feat/familia/convites` (já na `main`) |
| Épico | Família |
| Issues | M6.11 (#93), M6.12 (#94), M6.13 (#193) |
| Adequado para | ZCode com a pessoa no loop. A lista, o detalhe e a tela do visitante são o que a pessoa confere no emulador. |

## 1. Resultado esperado

Quem está logado filtra a lista entre famílias criadas por si e criadas por outra pessoa, abre o detalhe com nome, foto, membros aceitos, despesas ativas e o resumo a pagar e a receber. O visitante vê que a Família exige conta e um atalho para entrar; depois do login a aba carrega a lista.

## 2. Contexto

A aba já cria, gerencia e aceita convite. O toque numa família abre a gestão, que já mostra nome, foto e membros `ACTIVE`. Faltam o filtro de autoria, as despesas e o saldo no detalhe, e a explicação do visitante. Criar despesa compartilhada continua no branch seguinte: este só lê o que o repositório já grava.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: bloco `feat/familia/tela-familia` e a seção 2.3.
2. `docs/specs/M6/feat-familia-criar-gerenciar.md` e `docs/specs/M6/feat-familia-convites.md`: lista, gestão, papéis e o placeholder do visitante.
3. `ui/screens/family/FamilyScreen.kt`, `FamilyListViewModel.kt`, `FamilyManageScreen.kt` e `FamilyManageViewModel.kt`.
4. `domain/repository/SharedExpenseRepository.kt` e `domain/model/SharedExpense.kt`: despesa, ciclo, cota e pagamento.
5. `ui/screens/profile/ProfileScreen.kt` (`GuestContent`) e `ui/navigation/NavGraph.kt`: atalho de login do visitante.
6. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`: a sessão nas telas de família.

**Estado atual:** a lista de quem está logado mostra as famílias `ACTIVE` em ordem alfabética, com criação, código e seleção. Não há filtro. O visitante vê "Suas famílias vão aparecer aqui." sem atalho. A gestão não lista despesa nem saldo. `Family` e `SharedExpense` não têm categoria.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Autoria.** "Criadas por Mim" é `family.creatorId` igual ao usuário da sessão. "Criadas por Outros" é o contrário, inclusive a família que entrou por convite. Sem filtro, a lista continua completa. Os chips são Todas, Criadas por Mim e Criadas por Outros.
- **Filtro de categoria.** A issue pede para combinar autoria com o filtro por categoria padrão, mas a lista não tem esse filtro e o modelo da família não tem categoria. Este branch não inventa categoria em `Family` nem em `SharedExpense`, e não muda o schema. A autoria fica num estado próprio, para um filtro futuro não apagá-la. O critério de combinação permanece pendente até existir categoria nas despesas da família.
- **Estado vazio.** Sem família: "Você ainda não tem uma família." Com filtro sem resultado: texto próprio. Os botões de criar e entrar com código continuam visíveis.
- **Seleção.** "Selecionar tudo" marca só as famílias visíveis no filtro. Mudar o filtro tira da seleção quem saiu da lista.
- **Detalhe.** O toque continua abrindo `FamilyManageRoute`. Essa tela já é o detalhe: nome, foto, membros `ACTIVE` e papel. Este branch acrescenta despesas ativas e o resumo. Editar, promover, remover, sair, apagar e convidar permanecem, porque já são M6.6 a M6.8.
- **Membro aceito.** Só `ACTIVE`. Quem está `LEFT` some. Sem outro membro, a lista mostra só você, com o papel.
- **Despesa ativa.** Despesa não excluída cujo ciclo mais recente não está `PAID`, ou ainda sem ciclo. Título, valor em centavos formatado por `MoneyFormatter` e o status do ciclo (Aberta, Atrasada, Paga). Sem despesa, o texto de vazio. Criar despesa não entra aqui.
- **Saldo.** A pagar: soma das cotas `PENDING` do membro atual nesta família. A receber: soma das cotas `PENDING` dos outros membros nos ciclos em que o membro atual pagou ou já tem cota `PAID`. Sem cota, os dois valores são R$ 0,00.
- **Visitante.** `Guest` e `Undecided` veem a explicação e "Entrar". A lista não observa o repositório e não chama a nuvem. Depois de autenticar, a mesma aba mostra a lista. Textos em `strings.xml`. Sem erro de rede no modo visitante.
- **Sem `SyncTrigger` e sem migration.** A leitura usa o Room local. Não sobe a versão do banco.

## 4. Tarefas

### M6.11 — Filtrar famílias por autoria

- **O que:** na lista, permita filtrar Todas, Criadas por Mim e Criadas por Outros, sem perder a criação nem o estado vazio.
- **Arquivos:** alterar `FamilyListViewModel.kt`, `FamilyScreen.kt`, `strings.xml`; testes em `FamilyListViewModelTest.kt`.
- **Como:**
  1. `FamilySummary` passa a dizer se a família foi criada pela pessoa. O ViewModel guarda o filtro e aplica depois da ordenação.
  2. Os chips ficam abaixo de "Entrar com código", fora do modo de seleção.
  3. Família aceita por convite entra em Criadas por Outros.
- **Critérios de aceitação:**
  - [ ] Cada opção mostra somente as famílias criadas pela própria pessoa ou por outra pessoa, respectivamente.
  - [ ] O filtro de autoria pode ser combinado com o filtro de categoria sem apagar sua seleção. Pendente: o modelo não tem categoria.
  - [ ] A lista e o estado vazio refletem os filtros ativos.
  - [ ] Famílias recém-aceitas por convite aparecem em Criadas por Outros.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.family.FamilyListViewModelTest"`. Na tela: os dois filtros e o vazio de cada um.
- **Não fazer:** categoria na família, taxonomia das categorias padrão, criar despesa.
- **Ponto de verificação:** os testes da lista passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| Todas | família própria e de outra pessoa | as duas |
| Criadas por Mim | `creatorId` da sessão | só a própria |
| Criadas por Outros | família aceita por convite | essa família |
| filtro sem item | só famílias próprias, filtro Outros | lista vazia e texto do filtro |

### M6.12 — Mostrar detalhes e membros da Família

- **O que:** no detalhe, mostre nome, foto, membros aceitos com papel, despesas ativas e o resumo a pagar e a receber.
- **Arquivos:** alterar `FamilyManageViewModel.kt`, `FamilyManageScreen.kt`, `strings.xml`; testes em `FamilyManageViewModelTest.kt`.
- **Como:**
  1. O ViewModel observa despesas, ciclos, cotas e pagamentos da família do `familyId`. Outra família não entra nesse estado.
  2. A lista de membros continua só com `ACTIVE`.
  3. Carregando, vazio de despesa e erro seguem `UiState`. Família inexistente ou pessoa que não é membro: "Família não encontrada."
- **Critérios de aceitação:**
  - [ ] Tocar em uma família abre o detalhe correspondente.
  - [ ] Nome e foto opcional da família são exibidos.
  - [ ] A lista inclui somente membros cuja participação foi aceita e mostra seus papéis.
  - [ ] Dados de outra família não aparecem ao trocar de detalhe.
  - [ ] Estados de carregamento, vazio e erro são tratados.
  - [ ] Despesas ativas e o resumo a pagar e a receber aparecem no detalhe.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.family.FamilyManageViewModelTest"`. Na tela: família só com o dono, e o detalhe de duas famílias em sequência.
- **Não fazer:** formulário de despesa, divisão, pagamento, comprovante.
- **Ponto de verificação:** os testes da gestão passam antes de seguir.

### M6.13 — Explicar a Família para o visitante

- **O que:** no lugar do placeholder, explique que a Família exige conta e ofereça entrar.
- **Arquivos:** alterar `FamilyScreen.kt`, `NavGraph.kt`, `strings.xml`, `ArchitectureTest.kt`, `docs/AVALIACAO.md`.
- **Como:**
  1. Visitante e `Undecided` veem o texto e o botão. O botão abre a mesma tela Entrar do Perfil.
  2. `FamilyListViewModel` não chama `observeFamilies` fora de `Authenticated`.
  3. Depois do login, a aba mostra a lista, o filtro e a criação.
- **Critérios de aceitação:**
  - [ ] Visitante vê a explicação e o atalho de login.
  - [ ] Após entrar, a aba Família carrega normalmente.
  - [ ] Nenhuma chamada remota acontece no modo visitante.
  - [ ] Textos vêm de `strings.xml`.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: abrir como visitante, entrar e voltar à aba.
- **Não fazer:** criar família no modo visitante.
- **Ponto de verificação:** os três comandos passam.

## 5. Fora do escopo

- Criar despesa, divisão, pagamento e comprovante: `feat/familia/despesa-um-paga-por-todos` e `feat/familia/comprovantes-nuvem`.
- Categoria na despesa compartilhada e o filtro correspondente.
- Sync da família.
- Recorrência, prazo e selo de atraso na aba: `feat/familia/prazos-notificacoes`.

## 6. Pegadinhas

- `IN ()` vazio não entra: a leitura de cotas é por ciclo já observado.
- O saldo usa centavos em `Long`. A tela só formata com `MoneyFormatter`.
- Trocar de família cria outro `FamilyManageViewModel` pelo `familyId` da rota. Não reaproveite estado de outra família.
- Visitante não pode cair em `UiState.Error` de carga. Sem conta não há o que carregar.
- `ArchitectureTest` já libera a sessão em `/screens/family/`. Atualize o comentário da M6.13.
- Não use `fallbackToDestructiveMigration` nem mude a versão do Room.

## 7. Commits sugeridos

```text
docs(familia): spec da tela família              refs #93 #94 #193
feat(familia): filtrar famílias por autoria      refs #93
feat(familia): detalhe com despesas e saldo      refs #94
feat(familia): explicar a família ao visitante   refs #193
```

## 8. Para a pessoa revisar

- Logado: chips Todas / Criadas por Mim / Criadas por Outros, vazio de cada filtro, toque abre o detalhe com nome, foto, você e o papel, despesas vazias e saldo zerado.
- Duas famílias: abrir uma, voltar, abrir a outra; nome e membros não se misturam.
- Visitante: explicação, Entrar, login, aba com a lista. Sem mensagem de rede.
- O filtro por categoria da issue não aparece: família e despesa compartilhada não têm categoria neste modelo.
