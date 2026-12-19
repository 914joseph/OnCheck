# Spec — `feat/familia/convites`

| | |
|---|---|
| Fase | M6 · Prioridade P1 · Tamanho M |
| Depende de | `feat/familia/criar-gerenciar` (já na `main`) |
| Épico | Família |
| Issues | M6.8 (#91), M6.9 (#92), M6.10 (#192) |
| Adequado para | ZCode com a pessoa no loop. O deep link e o segundo membro são o que a pessoa confere; a regra de uso único fica no teste. |

## 1. Resultado esperado

Dono e admin geram um convite de 7 dias e compartilham o link `oncheck://convite?code=…`. Quem está logado abre o código ou o link, vê "[Nome] te convidou para fazer parte da Família [Família]" e aceita ou recusa. Aceitar cria o membro, atualiza a lista e avisa o criador da família no centro. Convite aceito, recusado ou vencido não entra de novo.

## 2. Contexto

O modelo já tem `family_invites` (`PENDING`, `ACCEPTED`, `DECLINED`, `EXPIRED`, `REVOKED`), `FamilyRules.canManageInvites` e o repositório que grava e busca por código. A gestão da família não gera convite. Quem ainda não é membro não tem policy de `select` em `family_invites`: a spec do modelo deixou o RPC desta leitura para este branch. A família ainda não entra no motor de sync.

**Leia antes de começar** (nesta ordem):

1. `docs/specs/M6/feat-familia-modelo-de-dados.md`: status do convite, RLS e o RPC adiado.
2. `docs/specs/M6/feat-familia-criar-gerenciar.md`: gestão, papéis e o que a tela já mostra.
3. `domain/model/FamilyRules.kt`, `domain/repository/FamilyInviteRepository.kt` e `data/repository/FamilyInviteRepositoryImpl.kt`.
4. `ui/navigation/PendingRecoveryLink.kt`, `MainActivity.kt` e `AndroidManifest.xml`: deep link `oncheck://`.
5. `domain/repository/NotificationRepository.kt` e `domain/model/AppNotification.kt`: centro, tipo `INVITE` e referência `FAMILY`.

**Estado atual:** dá para gravar um convite no Room, mas ninguém gera código, link nem aceite. O centro não recebe "alguém entrou". O schema local está na versão 10.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Quem gera.** Dono e admin ativos (`canManageInvites`). Membro recebe "Só o dono ou um admin pode convidar."
- **Código.** 8 caracteres de `ABCDEFGHJKLMNPQRSTUVWXYZ23456789`, sem 0, O, 1 e I. A validade é `now + 7 dias`. O link é `oncheck://convite?code=CODIGO`.
- **Nome de quem convidou.** O perfil dos outros não é legível. O convite guarda o nome de quem gerou, até 60 caracteres, vazio se o perfil não responder. A tela mostra "Sem nome" quando o texto está vazio.
- **Um convite, um desfecho.** `PENDING` e não vencido pode ser aceito ou recusado. Aceitar grava o membro `MEMBER` / `ACTIVE` e só então marca `ACCEPTED` com `acceptedBy`, na mesma transação. Recusar marca `DECLINED` e não cria membro. `now >= expiresAt` marca `EXPIRED` e não entra. `ACCEPTED`, `DECLINED`, `EXPIRED` e `REVOKED` não mudam de novo. Quem já está `ACTIVE` não consome o convite: a tela diz "Este usuário já faz parte da família." Quem saiu (`LEFT`) volta como `MEMBER` / `ACTIVE`.
- **Não invalidar antes da entrada.** Abrir um convite válido não muda o status. A troca para `ACCEPTED` só acontece depois da linha de membro, no mesmo `withTransaction`. Se a notificação falhar, a transação desfaz a entrada.
- **Quem é avisado.** O criador da família (`families.creatorId`), no centro, tipo `INVITE`, referência `FAMILY` com o id da família. O texto é "Fulano entrou na família Casa." Sem nome, "Alguém entrou na família Casa." Se quem entrou é o criador, não há notificação. A notificação tem audiência: só esse usuário a vê. As notificações antigas, sem audiência, continuam visíveis para todo mundo.
- **Onde o convite mora neste branch.** Gerar, aceitar e recusar no aparelho. Duas contas no mesmo aparelho que saem sem apagar os dados compartilham o Room, então a segunda abre o código da primeira. Outro aparelho só vê o convite quando a família sincronizar; isso não é este branch.
- **RPC.** `resolve_family_invite(invite_code, action)` é `security definer`, só para `authenticated`, e devolve uma linha (família, nome de quem convidou, desfecho) sem liberar `select` em `family_invites`. O app chama quando o código não está no aparelho. A função, quando existe, sempre devolve uma linha; um 404 vira "Convite não encontrado.". Outra falha remota mostra a mensagem do `RemoteException`. Um código local não depende da nuvem.
- **Sem `SyncTrigger`.** A escrita local segue `PENDING`. A cópia que veio do RPC fica `SYNCED`. A foto remota não é copiada para o arquivo local.
- **Visitante.** O deep link explica que é preciso entrar e oferece "Entrar". Não substitui a tela do visitante da M6.13. O código fica pendente até a pessoa decidir ou dispensar, para o login não perder o link.
- **Rotas.** O modal fica por cima do `NavHost`, não é rota nova. Aceitar abre a gestão daquela família.

## 4. Tarefas

### M6.8 — Gerar convite por link

- **O que:** na gestão, dono e admin geram um convite de 7 dias e abrem a folha de compartilhamento com o link.
- **Arquivos:** criar `domain/model/FamilyInviteRules.kt` e `domain/model/FamilyInviteLink.kt`; alterar `FamilyInvite`, a entidade, o DAO, o repositório, o fake, o mapper, `AppDatabase` (versão 11, `MIGRATION_10_11`), `DatabaseModule`, `strings.xml`, `FamilyManageViewModel` e `FamilyManageScreen`; schema `11.json`.
- **Como:**
  1. O botão "Convidar" só aparece se `canManageInvites`. Gerar sem permissão não grava.
  2. O código vem de `FamilyInviteRules`. Colisão tenta de novo, no máximo cinco vezes; aí "Não foi possível gerar o convite."
  3. O diálogo mostra o código e "Válido por 7 dias." "Compartilhar" abre `ACTION_SEND`. Se a folha falhar, o diálogo mostra "Não foi possível compartilhar o convite." e o código continua lá.
  4. A coluna `inviterName` entra na migration 10 → 11 com padrão vazio. O schema remoto ganha `inviter_name` no mesmo sentido. Não use `fallbackToDestructiveMigration`.
- **Critérios de aceitação:**
  - [ ] Pessoa autorizada gera um convite ligado à família.
  - [ ] O convite expira em sete dias e não aceita adesão depois de expirar ou ser usado.
  - [ ] O link abre o fluxo, inclusive por deep link.
  - [ ] Erro ao gerar ou ao compartilhar aparece em português.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.FamilyInviteRulesTest" --tests "com.oncheck.app.domain.model.FamilyInviteLinkTest" --tests "com.oncheck.app.ui.screens.family.FamilyManageViewModelTest"`.
- **Não fazer:** aceite, recusa, notificação.
- **Ponto de verificação:** esses testes passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| `expiresAt` | `now = 1_000` | `1_000 + 7 dias` |
| vencido | `now == expiresAt` | expirado |
| ainda válido | `now == expiresAt - 1` | aberto |
| link | código `AB23` | `oncheck://convite?code=AB23` |
| outro host | `oncheck://redefinir-senha?code=AB23` | não é convite |
| código vazio no link | `oncheck://convite` | link inválido |

### M6.9 — Aceitar ou recusar

- **O que:** código digitado ou deep link abre o modal com o nome de quem convidou e o da família, e Aceitar ou Recusar.
- **Arquivos:** criar `PendingInviteLink`, `FamilyInviteViewModel` e `FamilyInviteDialog`; alterar `MainActivity`, `AndroidManifest.xml`, `NavGraph.kt`, `FamilyScreen.kt`; RPC em `supabase/migrations/20261218190000_family_invite_rpc.sql` e `supabase/tests/family_invite_rpc_test.sql`; cliente em `RemoteDataSource` e `SupabasePostgrestDataSource`.
- **Como:**
  1. A aba Família, com conta, tem "Entrar com código". O deep link `oncheck://convite?code=` cai no mesmo modal. `oncheck://redefinir-senha` continua só na recuperação.
  2. O texto do modal é o da issue, com os dois nomes. Aceitar e Recusar ficam desligados enquanto grava.
  3. Aceitar: membro novo ou reativação, depois `ACCEPTED`. A gestão dessa família abre e a lista passa a ter a pessoa.
  4. Recusar: `DECLINED`, sem membro. O mesmo código não aceita depois.
  5. Expirado, usado, recusado, revogado, família apagada ou código desconhecido: diálogo sem Aceitar, com a frase correspondente. Visitante vê que precisa entrar.
  6. O RPC não abre `select` para quem não é membro. `anon` não executa. Preview de código válido não marca `ACCEPTED`.
- **Critérios de aceitação:**
  - [ ] O modal mostra o nome de quem convidou e o da família.
  - [ ] Aceitar cria a participação e a família aparece para quem entrou.
  - [ ] Recusar não adiciona a pessoa e encerra o convite.
  - [ ] Expirado ou inválido explica e não deixa entrar.
  - [ ] A decisão fica gravada e o mesmo convite não é processado duas vezes.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.data.repository.FamilyRepositoryImplTest" --tests "com.oncheck.app.ui.screens.family.FamilyInviteViewModelTest"`. No emulador: gerar, abrir o link, código desconhecido e convite vencido.
- **Não fazer:** notificação ao criador (M6.10), tela do visitante da M6.13, sync da família.
- **Ponto de verificação:** os testes do repositório e do modal passam antes de seguir.

### M6.10 — Notificar entrada e invalidar

- **O que:** ao confirmar a entrada, avisar o criador no centro e recusar convite já usado ou vencido.
- **Arquivos:** `NotificationRepository`, `NotificationRepositoryImpl`, `NotificationEntity`, `NotificationDao`, a migration 11 (coluna `audienceUserId`) e o aceite do repositório de convites.
- **Como:**
  1. A notificação nasce dentro da mesma transação da entrada, depois do membro e do `ACCEPTED`. Título "Nova pessoa na família". `eventKey` `family-join:<id do convite>`. Audiência = criador. Quem entrou não é a audiência.
  2. O centro filtra por audiência. Marcar tudo como lido e limpar tudo não atingem a notificação de outra pessoa. Notificação sem audiência segue visível, como hoje.
  3. Tocar na notificação continua abrindo a aba Família. A lista de membros observa o Room e mostra o novo `ACTIVE`.
  4. Segunda aceite, aceite depois de recusar e aceite vencido não criam outro membro nem outra notificação.
- **Critérios de aceitação:**
  - [ ] O criador recebe a notificação no centro.
  - [ ] Convite usado não é reutilizado.
  - [ ] Convite vencido é rejeitado com mensagem.
  - [ ] A lista de membros atualiza.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador, aceitar um convite com outra conta (saindo sem apagar os dados) e tentar o mesmo código de novo. Se não houver segunda conta, o teste do repositório cobre o segundo aceite e a notificação, e o emulador cobre gerar, o link e o código inválido.
- **Não fazer:** aba Família com filtros (M6.11), push para outro aparelho, agendar lembrete.
- **Ponto de verificação:** os três comandos passam.

## 5. Fora do escopo

- Filtros, detalhe com despesas e a tela do visitante: `feat/familia/tela-familia`.
- Encaixar a família no `SyncRepositoryImpl`. Sem isso, outro aparelho não recebe o convite gerado aqui.
- Promover a dono, cota e comprovante.
- Notificação de sistema no canal Família. O aviso deste branch é o centro. O canal de sistema continua para o branch de prazos.

## 6. Pegadinhas

- Invalidar o convite antes de inserir o membro deixa o código gasto se a entrada falhar. Os dois writes e a notificação vão no mesmo `withTransaction`.
- `withTransaction` desfaz o `EXPIRED` se a função lançar depois do update. O desfecho expirado é um resultado, não uma exceção.
- Notificar quem entrou, ou notificar todo mundo no aparelho compartilhado. A audiência é o criador, e some se for a mesma pessoa.
- `IN ()` vazio não entra aqui. A colisão de código usa `findByCode`, que enxerga linha excluída, porque o índice único não ignora `deletedAt`.
- O `Uri` de recuperação e o de convite passam os dois pelo `MainActivity`. Cada parser devolve "não é o meu" para o host do outro.
- Room 11: a migration soma `inviterName` e `audienceUserId`. Não suba a versão duas vezes.
- A RPC com `search_path` vazio precisa qualificar `auth`, `public` e `pg_catalog`. `anon` não ganha `execute`.

## 7. Commits sugeridos

```text
docs(familia): spec dos convites                 refs #91 #92 #192
feat(familia): gerar convite com link            refs #91
feat(familia): aceitar ou recusar convite        refs #92
feat(familia): avisar o criador e invalidar      refs #192
```

## 8. Para a pessoa revisar

- Gestão, como dono: "Convidar", o código, "Compartilhar" e um erro se a folha não abrir.
- Deep link `oncheck://convite?code=CODIGO` com a conta que gerou: o modal mostra o nome e a família; aceitar explica que a pessoa já está na família e o código continua válido.
- Segunda conta, saindo sem apagar os dados: Aceitar mostra a família e o membro; o criador, ao voltar, vê o membro e a notificação no sino. O mesmo código de novo não entra.
- Recusar e um código vencido ou inventado: texto em português, sem membro novo.
- Visitante com o link: pede para entrar e não cria família.
