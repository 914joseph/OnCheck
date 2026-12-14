# Spec — `feat/contas/perfil`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho M |
| Depende de | `feat/contas/modo-visitante` (já na `main`; o corte de 12/12 também deixou e-mail, visitante e sync no Perfil) |
| Épico | Contas e sincronização |
| Issues | M4.20 (#167), M4.21 (#168), M4.22 (#169) |
| Adequado para | ZCode com a pessoa no loop. O código e os testes cabem no agente; a foto no emulador e a migration do bucket no projeto Supabase de avaliação precisam de conferência. |

## 1. Resultado esperado

Quem está logado vê no Perfil a foto, o nome, o e-mail e a data da última sincronização, e pode trocar a foto (Photo Picker, recorte quadrado, JPEG limitado) e o nome. Dado ausente vira placeholder. Visitante, carregando e erro são estados diferentes na mesma aba: o erro tem "Tentar novamente" e não vira visitante; carregando não mostra o nome nem a foto da conta anterior.

## 2. Contexto

O roadmap (M4.20–M4.22) pede a aba Perfil completa. O PR #244 já mostra o e-mail da sessão, o selo de visitante, a verificação de e-mail, o vínculo com o Google, a última sincronização e sair da conta. A issue #167 registra o que ficou: foto, nome e placeholder quando o dado não existe. A tabela `public.profiles` já tem `display_name` e `avatar_path` (schema remoto). Não há trigger que crie a linha no cadastro, nem bucket de fotos.

**Leia antes de começar** (nesta ordem):

1. `ui/screens/profile/ProfileScreen.kt` e `ProfileViewModel.kt`: a sessão já decide visitante, carregando e logado; o erro de sync é um `errorRes` à parte.
2. `domain/model/Session.kt`, `domain/repository/AuthRepository.kt` e `data/remote/SessionManagerImpl.kt`: de onde vêm o e-mail e o `userId`.
3. `domain/remote/RemoteDataSource.kt`, `RemoteStorageDataSource.kt` e `data/remote/SupabasePostgrestDataSource.kt`: o estilo das chamadas. O SDK fica em `data/remote`.
4. `data/local/ReceiptPhotoStore.kt`: amostrar a imagem antes de decodificar e comprimir em JPEG. Não reutilizar a pasta dos recibos.
5. `ui/screens/scanner/ScannerScreen.kt`: `PickVisualMedia` + `ImageOnly`, sem permissão de galeria.
6. `supabase/migrations/20261209120000_create_remote_schema.sql` e `docs/spikes/contas-supabase.md`: `profiles` e o bucket privado com pasta `<uid>/`. O spike não criou policy de `update` no Storage.
7. `docs/ROADMAP.md` (M4.20–M4.22) e as issues #167, #168 e #169.

**Estado atual:** o Perfil logado mostra "Conectado como {e-mail}" e o cartão de sincronização. Não lê `profiles` nem Storage. Visitante e `Session.Loading` já trocam o conteúdo. Não há estado de falha ao carregar o perfil.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Nome e foto vivem em `public.profiles`**, não nos metadados do Auth e não no Room. E-mail continua na sessão. A última sincronização continua sendo a das despesas (`SyncRepository.lastSyncAt`), não a da edição do perfil.
- **Linha ausente não é erro.** Sem `display_name` ou com texto em branco, a tela mostra "Sem nome". Sem `avatar_path`, ou com arquivo ausente, mostra o ícone de pessoa. E-mail vazio (não deve ocorrer) mostra "E-mail indisponível".
- **Foto nova, caminho novo.** Bucket privado `avatars`, objeto `<uid>/<uuid>.jpg`, `image/jpeg`, no máximo 512 px no lado e 400 KB. Sem policy de `update`: não sobrescreve o objeto antigo. Ordem: sobe a nova, grava `avatar_path`, só então apaga a antiga. Falha no upload ou na linha não apaga a antiga e a tela mantém o JPEG anterior.
- **Recorte quadrado antes do upload.** O Photo Picker entrega a imagem; a pessoa ajusta o recorte com dois controles (o padrão é o centro). A prévia usa o tamanho da view. A codificação amostra (lado máximo 2048 px na leitura), recorta, reduz a 512 px e comprime. A tela não decodifica a foto original da câmera para o avatar.
- **Nome:** 1 a 60 caracteres depois do `trim`. Vazio ou só espaço é recusado com mensagem, sem chamada remota. O valor anterior permanece.
- **Estados separados.** `Session` continua dona de carregando a sessão, visitante e logado. O perfil remoto tem o seu próprio estado (`Loading`, `Ready`, `Failed`). Visitante não dispara leitura remota. `Failed` só aparece logado, com "Tentar novamente". Trocar de `userId` zera nome e foto antes da leitura nova, para não piscar o dado da conta anterior.
- **Textos em `strings.xml`.** Falha de conta passa por `toAccountMessageRes()`. Não logar o e-mail.

## 4. Tarefas

Uma issue por tarefa, nesta ordem. M4.22 entra junto com M4.20 porque o estado da leitura do perfil é o que separa visitante, carregando e erro.

### M4.20 — Mostrar o Perfil do usuário logado

- **O que:** ler `profiles` da sessão aberta e mostrar foto, nome, e-mail e última sincronização, com placeholder quando faltar foto ou nome.
- **Arquivos:** criar `domain/model/UserProfile.kt`, `domain/model/ProfilePhoto.kt`, `domain/model/AvatarPath.kt`, `domain/repository/ProfileRepository.kt`; alterar `domain/remote/RemoteDataSource.kt`, `data/remote/SupabasePostgrestDataSource.kt`, `ui/screens/profile/ProfileViewModel.kt`, `ui/screens/profile/ProfileScreen.kt`, `app/src/main/res/values/strings.xml`.
- **Como:**
  1. `RemoteProfile` com `id`, `display_name`, `avatar_path`. `fetchProfile` filtra por `id` e devolve no máximo uma linha.
  2. `ProfileRepository.load()` exige `currentUserId()`. Sem linha, devolve nome e foto nulos. Com `avatar_path` da pasta do usuário, baixa o JPEG; `NOT_FOUND` ou arquivo maior que o limite vira foto ausente; outra falha de rede sobe.
  3. O ViewModel observa `AuthRepository.session`. `Authenticated` com `userId` novo dispara a leitura e publica `ProfileDetails.Loading` antes do resultado. O mesmo `userId` (por exemplo, e-mail verificado) não relê e não apaga a mensagem da verificação.
  4. Na tela logada: e-mail da sessão (ou placeholder), e no `Ready` a foto em círculo (Coil, view de 96 dp) ou o ícone, o nome ou "Sem nome". A data de sync permanece no cartão que já existe.
- **Critérios de aceitação:**
  - [ ] O Perfil mostra os dados da sessão e a última sincronização.
  - [ ] Dados ausentes têm placeholder e não quebram a tela.
  - [ ] A tela reage a mudanças de sessão.
  - [ ] Visitante vê o estado correspondente (M4.22).
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.profile.ProfileViewModelTest" --tests "com.oncheck.app.data.repository.ProfileRepositoryImplTest"`. No emulador, entrar e conferir nome ausente, e-mail e a data de sync.
- **Não fazer:** editar e-mail, senha ou excluir conta (M4.23–M4.25). Não gravar o perfil no Room.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.21 — Editar foto e nome do Perfil

- **O que:** permitir editar o nome e trocar a foto pelo Photo Picker, com recorte, compressão e upload.
- **Arquivos:** criar `domain/validation/ProfileName.kt`, `domain/repository/AvatarEncoder.kt`, `data/local/AvatarEncoderImpl.kt`, `data/local/AvatarImage.kt`, `data/repository/ProfileRepositoryImpl.kt`, `supabase/migrations/20261214120000_avatars_bucket.sql`; alterar `RemoteStorageDataSource` para aceitar o MIME, o módulo Hilt e a tela.
- **Como:**
  1. `ProfileName.validate` depois do `trim`: vazio ou acima de 60 não segue. O repositório também recusa, com `require` em português.
  2. Atualizar só `display_name` ou só `avatar_path`. Sem linha, `insert` da própria `id`. Não mandar a outra coluna como nulo num update.
  3. Foto: `PickVisualMedia` só imagem. Diálogo com prévia quadrada e controles horizontal e vertical (0 = início, 1 = fim, 0,5 = centro). Confirmar chama o encoder. `AvatarCrop.square` é função pura. O encoder copia para o cache, honra o EXIF, amostra, recorta, limita o lado e grava JPEG. Acima do teto de bytes, falha sem enviar.
  4. Upload com `upsert = false` e `image/jpeg` em `<uid>/<uuid>.jpg`. Se a gravação da linha falhar, apagar o objeto novo e manter o caminho antigo. Se der certo e o caminho antigo for da pasta do usuário, apagá-lo em seguida; falha nessa exclusão não desfaz a foto nova.
  5. Falha de encode ou de upload: `ProfileDetails.Ready` anterior intacto e mensagem em português. Dá para tentar de novo.
- **Critérios de aceitação:**
  - [ ] Trocar a foto faz upload e atualiza o Perfil.
  - [ ] Nome vazio é rejeitado com mensagem.
  - [ ] Falha de upload mantém o dado anterior e permite tentar de novo.
  - [ ] A imagem é recortada e limitada em tamanho.
- **Verificação:** testes de `ProfileName`, `AvatarCrop`, `AvatarImage`, `AvatarEncoderImpl` e `ProfileRepositoryImpl`. No emulador, trocar o nome e a foto; com modo avião, a foto anterior permanece.
- **Não fazer:** bucket de comprovantes (M6.18). Não apagar a foto antiga antes de a nova subir. Não subir a imagem sem comprimir.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.22 — Cobrir os estados do Perfil

- **O que:** visitante, carregando a sessão, carregando o perfil, erro da leitura e logado com dados têm conteúdo distinto. O erro oferece tentar de novo.
- **Arquivos:** `ProfileViewModel.kt`, `ProfileScreen.kt`, `strings.xml`.
- **Como:**
  1. `Session.Loading`: indicador e "Carregando…". Não mostra visitante nem o erro do perfil.
  2. `Guest` e `Undecided`: o bloco que já existe (selo, texto, "Entrar ou criar conta"). Não chama `ProfileRepository`.
  3. Logado com `ProfileDetails.Loading`: e-mail da sessão atual e "Carregando perfil…", sem nome nem foto anteriores.
  4. `ProfileDetails.Failed`: título, a mensagem de `toAccountMessageRes()` e "Tentar novamente". A sessão continua `Authenticated`. Tentar de novo volta a `Loading` (sem o `Ready` antigo) e lê outra vez.
  5. Nenhum desses textos é literal dentro do composable.
- **Critérios de aceitação:**
  - [ ] Cada estado tem conteúdo distinto e ação possível.
  - [ ] Erro permite tentar novamente.
  - [ ] Carregando não pisca conteúdo antigo.
  - [ ] Textos vêm de `strings.xml`.
- **Verificação:** testes do ViewModel para visitante sem chamada remota, falha com retry e troca de `userId` em `Loading` sem o nome anterior. No emulador, abrir como visitante e, se der para cortar a rede, ver o erro logado.
- **Não fazer:** usar o mesmo estado para visitante e erro. Não esconder o e-mail da sessão atual atrás do nome da conta anterior.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Alterar e-mail, alterar senha, sair da conta (já existe) e excluir conta: `feat/contas/gerenciar-conta`.
- Motor de sync, indicador automático e lixeira: branches seguintes de M4.
- Bucket de comprovantes da família: M6.18.
- Copiar o nome do Google para `display_name` sozinho. Até a pessoa salvar um nome, o placeholder cobre a ausência.

## 6. Pegadinhas

- O bucket do spike não tem policy de `update`. `upsert` em `avatar.jpg` fixo falha quando o objeto já existe. Por isso cada foto é um caminho novo.
- `runCatching` engole `CancellationException`. A exclusão best-effort relança o cancelamento.
- `IOException` no app vira "sem conexão". Foto inválida ou grande demais usa `ProfilePhotoException`, com mensagem própria.
- Decodificar a foto da câmera inteira estoura memória. Amostrar antes, e a prévia fica no tamanho da view.
- Não imprimir o e-mail em log, exceção ou caminho de arquivo.
- A migration do bucket precisa estar aplicada no projeto Supabase. Sem ela, o nome ainda salva e a foto falha com erro de rede ou permissão.

## 7. Commits sugeridos

```text
feat(perfil): mostrar nome e foto do usuário logado        refs #167
feat(perfil): editar nome e foto com recorte e upload      refs #168
feat(perfil): separar visitante, carregando e erro         refs #169
```

M4.22 pode ir no mesmo commit da leitura se o estado da tela nascer junto com ela. Não misture a migration do bucket com um commit que só mexe em texto.

## 8. Para a pessoa revisar

- Perfil logado sem nome e sem foto: "Sem nome", ícone de pessoa, e-mail e "Ainda não sincronizado." ou a data.
- Editar nome vazio: "Informe um nome." O nome anterior continua.
- Escolher uma foto larga, mover o recorte e salvar: o avatar muda e o arquivo no bucket é `<uid>/<uuid>.jpg`.
- Modo avião ao salvar a foto: a foto anterior permanece e o erro está em português.
- Visitante: selo e botão de entrar, sem "Tentar novamente".
- Aplicar `supabase/migrations/20261214120000_avatars_bucket.sql` no projeto de avaliação antes de testar o upload de verdade.
