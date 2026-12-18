# Spec — `feat/familia/criar-gerenciar`

| | |
|---|---|
| Fase | M6 · Prioridade P1 · Tamanho M |
| Depende de | `feat/familia/modelo-de-dados` (já na `main`) |
| Épico | Família |
| Issues | M6.5 (#90), M6.6 (#190), M6.7 (#191) |
| Adequado para | ZCode com a pessoa no loop. A tela é o que a pessoa confere; as permissões já estão em `FamilyRules`. |

## 1. Resultado esperado

Quem está logado cria uma família pelo botão "Criar Nova Família" (nome e foto opcional) e vira Dono; na família, dono e admin editam os dados, o dono promove ou rebaixa entre Admin e Membro, remove quem não tem cota pendente, e só o dono apaga, com confirmação. Admin e membro saem; o único dono não sai. Sair com cota pendente avisa e não bloqueia.

## 2. Contexto

O modelo, as regras e os repositórios já existem. A aba Família ainda é o texto "Suas famílias vão aparecer aqui." Este branch liga essa aba à criação e à gestão. A lista com filtros, o detalhe com despesas e a tela do visitante ficam em `feat/familia/tela-familia`.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: bloco `feat/familia/criar-gerenciar` e a seção 2.3.
2. `docs/specs/M6/feat-familia-modelo-de-dados.md`: papéis, `LEFT` ao sair e o que este branch não repete.
3. `domain/model/FamilyRules.kt`: quem edita, apaga, promove, remove e sai.
4. `domain/repository/FamilyRepository.kt` e `SharedExpenseRepository.kt`: o que a tela já pode chamar.
5. `ui/screens/family/FamilyScreen.kt`, `ui/navigation/NavGraph.kt` e `ui/screens/home/HomeViewModel.kt`: aba atual, rotas tipadas e `UiState`.
6. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`: quais telas podem observar a sessão.

**Estado atual:** `createFamily` grava o criador como `OWNER` / `ACTIVE` na mesma transação. `updateFamily`, `deleteFamily` e `updateMember` existem. Não há consulta de cota pendente, nem tela, nem pasta para a foto da família. O visitante e quem está logado veem o mesmo placeholder.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Quem entra.** Só sessão `Authenticated` cria e gerencia. Visitante e `Undecided` continuam no placeholder. O texto explicando que família exige conta, com atalho para entrar, é a M6.13.
- **Lista mínima.** A aba de quem está logado mostra as famílias em que a pessoa está `ACTIVE`, em ordem alfabética, e o botão "Criar Nova Família". Sem filtro "Criadas por Mim" / "Criadas por Outros" (M6.11) e sem despesas (M6.12).
- **Seleção na lista.** Toque longo entra no modo, com a família segurada já marcada. No modo, toque e checkbox alternam a seleção sem abrir a família. "Selecionar tudo" só aparece no modo, à direita, entre "Criar Nova Família" e a lista, e marca as visíveis. Fora do modo esse espaço some. A barra traz Lixeira, Histórico e notificações, como em Despesas. "Excluir selecionadas" pede confirmação. Cancelar não muda nada. Só entra na exclusão a família em que a pessoa é dono; as outras permanecem e a tela explica. Voltar pelo sistema ou sair da aba encerra o modo. Não há desfazer: apagar família continua sem restauração neste aparelho.
- **Papéis na tela:** Dono, Admin, Membro. No código continuam `OWNER`, `ADMIN`, `MEMBER`.
- **Editar** é nome e foto. Dono e admin editam; membro não.
- **Promover e rebaixar.** O dono muda outro membro entre `ADMIN` e `MEMBER`. Ninguém vira dono: `canChangeRole` já recusa `OWNER`. A issue pede a promoção; o rebaixamento é a mesma regra, no outro sentido.
- **Remover** chama `canRemoveMember`. Com cota `PENDING` não excluída, o botão não age e a tela diz "Este membro tem cotas pendentes." Quem saiu (`LEFT`) some da lista e a linha fica no banco.
- **Sair** chama `canLeave`. O único dono não sai: a tela explica e oferece apagar. Cota pendente só muda o texto do aviso (`leaveNeedsWarning`); a saída segue.
- **Apagar** só para o dono, depois de um diálogo. É a exclusão lógica que o repositório já faz. Cancelar não muda nada.
- **Foto** opcional, copiada na hora de salvar para `filesDir/families/<id>.jpg` (no máximo 1024 px, JPEG). Sem crop igual ao do perfil e sem upload: o bucket é outro branch. A tela guarda o `Uri` até o salvar, porque o acesso da galeria pode expirar.
- **Nome de quem não é você.** O modelo local não tem nome de outro usuário. A linha mostra "Você" ou "Participante", e o papel ao lado. Convite e perfil dos outros ficam fora.
- **Sem `SyncTrigger`.** A escrita continua `PENDING`, como no repositório. Ligar a família no motor de sync não é este branch.
- **Rotas.** `FamilyCreateRoute`, `FamilyEditRoute` e `FamilyManageRoute` no `NavHost` raiz, por cima da barra inferior. Duas rotas de formulário evitam argumento nulo.

## 4. Tarefas

### M6.5 — Criar família pela tela Família

- **O que:** mostre "Criar Nova Família" para quem está logado e salve nome e foto opcional, com o criador como Dono.
- **Arquivos:** criar `ui/screens/family/FamilyListViewModel.kt`, `FamilyFormViewModel.kt`, `FamilyFormScreen.kt`, `FamilyPhoto.kt`; alterar `FamilyScreen.kt`, `NavGraph.kt`, `Routes.kt`, `strings.xml`; criar `domain/repository/FamilyPhotoStore.kt` e `data/local/FamilyPhotoStoreImpl.kt`; ligar em `RepositoryModule`.
- **Como:**
  1. A aba observa a sessão. Sem conta, o placeholder de hoje. Com conta, a lista (pode estar vazia) e o botão.
  2. O formulário pede o nome e oferece escolher, trocar ou remover a foto. Salvar sem foto cria a família. Nome vazio ou longo demais mostra a mensagem do repositório e não cria outra linha.
  3. A foto é copiada depois que a família existe, no id dela. Se a cópia falhar, a família fica sem foto, a tela mostra o erro e um segundo salvar usa a mesma família.
  4. Ao criar, abrir a gestão dessa família. A lista volta a mostrá-la no nome escolhido.
- **Critérios de aceitação:**
  - [ ] O botão "Criar Nova Família" aparece para quem está logado e não aparece para o visitante.
  - [ ] Salvar sem nome não cria família e explica em português.
  - [ ] Salvar com nome cria a família e o criador é Dono.
  - [ ] A foto é opcional; quando escolhida, aparece na família.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.family.FamilyListViewModelTest" --tests "com.oncheck.app.ui.screens.family.FamilyFormViewModelTest"`. Na tela: criar, recusar nome vazio, ver o papel Dono.
- **Não fazer:** filtro da lista, convite, atalho de login do visitante.
- **Ponto de verificação:** os testes do formulário e da lista passam antes de seguir.

### M6.6 — Editar, promover e remover membros

- **O que:** na gestão, dono e admin editam nome e foto; o dono promove a Admin e rebaixa a Membro; remover respeita a cota pendente.
- **Arquivos:** criar `FamilyManageViewModel.kt` e `FamilyManageScreen.kt`; alterar `SharedExpenseRepository`, `ShareDao`, `SharedExpenseRepositoryImpl`, `FakeSharedExpenseRepository` e `FamilyRepositoryImplTest`.
- **Como:**
  1. `memberIdsWithPendingShares` devolve, dentre os ids pedidos, quem tem cota `PENDING` com `deletedAt` nulo. Lista vazia não consulta o banco.
  2. A gestão lista só membros `ACTIVE`. Cada linha tem o papel e, conforme `FamilyRules`, promover, rebaixar ou remover.
  3. Remover grava `LEFT`. Se a única trava for a cota pendente, a linha explica e o repositório não muda. Dono não é removido; admin não remove admin.
  4. Editar reabre o mesmo formulário com nome e foto atuais. Membro que salvar recebe "Só o dono ou um admin pode editar a família."
- **Critérios de aceitação:**
  - [ ] Dono e admin mudam o nome; membro não muda.
  - [ ] Dono promove um membro a Admin e rebaixa de volta.
  - [ ] Membro com cota pendente não é removido, e a tela explica.
  - [ ] Sem cota pendente, a remoção permitida grava `LEFT` e a pessoa sai da lista.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.family.FamilyManageViewModelTest" --tests "com.oncheck.app.data.repository.FamilyRepositoryImplTest"`.
- **Não fazer:** gerar cota, convite, ou apagar a linha do membro.
- **Ponto de verificação:** os testes da gestão e da consulta de cota passam antes de seguir.

### M6.7 — Sair e apagar a família

- **O que:** admin e membro saem, com aviso se tiverem cota pendente; o único dono não sai; só o dono apaga, com confirmação.
- **Arquivos:** os mesmos da gestão e `docs/AVALIACAO.md` (AV-35, AV-103, AV-104).
- **Como:**
  1. "Sair da família" abre um diálogo. Com cota pendente, o texto avisa que sair não apaga a cota. Confirmar grava `LEFT` e volta para a aba. O único dono vê o botão desligado e "O único dono não pode sair da família."
  2. "Apagar família" só para o dono. Cancelar fecha o diálogo sem escrever. Confirmar chama `deleteFamily` e a família some da lista.
  3. Nenhuma dessas ações chama `SyncTrigger`.
- **Critérios de aceitação:**
  - [ ] Sair com cota pendente avisa e, se a pessoa confirmar, sai.
  - [ ] O único dono não consegue sair.
  - [ ] Membro e admin não veem apagar. O dono só apaga depois de confirmar; cancelar conserva a família.
- **Verificação:** o teste da gestão cobre sair e apagar. No emulador: único dono bloqueado, cancelar e confirmar a exclusão. `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`.
- **Não fazer:** transferir a posse, apagar cotas em cascata na mão, ou sincronizar.
- **Ponto de verificação:** os três comandos passam.

## 5. Fora do escopo

- Filtros, estado vazio ilustrado e detalhe com despesas: `feat/familia/tela-familia`.
- Visitante com explicação e atalho para entrar: M6.13, no mesmo branch da tela.
- Código, link e aceite de convite: `feat/familia/convites`. Sem o convite, o emulador só tem o dono; promover e remover ficam cobertos por teste.
- Upload da foto e comprovante: `feat/familia/comprovantes-nuvem`.
- Encaixar a família em `SyncRepositoryImpl`.

## 6. Pegadinhas

- `ArchitectureTest` só deixa a sessão nas telas de conta. A família precisa da sessão; a exceção entra no teste com o motivo, senão o build quebra.
- `IN ()` vazio no Room falha. A consulta de cota pendente retorna antes quando a lista vem vazia.
- O `Uri` da galeria pode expirar. A cópia acontece no salvar, não ao escolher.
- Dono único não sai e não há como promover alguém a dono. Apagar é o caminho.
- Cota `PAID` ou com `deletedAt` não bloqueia remoção.
- Não use `fallbackToDestructiveMigration` nem mude a versão do Room: o schema não muda.

## 7. Commits sugeridos

```text
docs(familia): spec de criar e gerenciar        refs #90 #190 #191
feat(familia): criar família pela aba           refs #90
feat(familia): editar, promover e remover       refs #190
feat(familia): sair e apagar a família          refs #191
```

## 8. Para a pessoa revisar

- Aba Família logado: botão, formulário, Dono na gestão, editar o nome, sair bloqueado, apagar cancelando e confirmando.
- Visitante: a aba continua o placeholder, sem o botão.
- Promover, rebaixar e remover com cota pendente não cabem no emulador até existir um segundo membro. Os testes da gestão são a evidência deste branch.
- A foto fica só no aparelho. Outro celular não a recebe, porque a família ainda não entra no sync.
