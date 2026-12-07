# Spec — `feat/gps-localizacao`

| | |
|---|---|
| Fase | M3 · Prioridade P1 · Tamanho M |
| Depende de | `feat/cadastro-manual-despesa` (M1.13) e `feat/editar-excluir-despesa` (M1.16), na `main`. A edição entra porque o local precisa voltar preenchido em "Editar despesa". |
| Épico | Despesas e dashboard |
| Issues | M3.6, M3.7, M3.8 e M3.9 (no GitHub: #140, #141, #142, #143) |
| Adequado para | ZCode com a pessoa no loop. Toca migration do Room (banco passa à versão 7), permissão e API que muda com a versão do Android, e a conferência de localização, Geocoder e intent `geo:` é no emulador. |

## 1. Resultado esperado

Na revisão e na edição de uma despesa, a pessoa preenche o "Local" com a localização atual, com a
busca de um endereço ou digitando, e pode salvar sem local. O detalhe mostra o local salvo e, quando
ele tem coordenadas, abre no app de mapas.

## 2. Contexto

A despesa guarda o que foi gasto, quando e em qual categoria, mas não onde. A seção 2.4 do roadmap
resolve isso sem chave de API nem SDK de mapa: coordenadas pelo `LocationManager`, endereço pelo
`Geocoder` e mapa pela intent `geo:`. A permissão de localização é sensível: o app só a pede quando
a pessoa usa o recurso, explica o porquê antes, e negar não atrapalha o cadastro.

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseForm.kt`: os campos, o padrão
   `onChange(form.copy(...))` e a `ItemsSection`, que é o modelo da seção nova.
2. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseFormState.kt` e
   `ExpenseFormValidator.kt`: o estado do formulário e a conversão para o que será salvo.
3. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseViewModel.kt` e
   `ExpenseEditViewModel.kt`: os dois ViewModels que montam um `Expense` a partir do formulário.
4. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseScreen.kt` e
   `ExpenseEditScreen.kt`: as duas telas que desenham o `ExpenseForm`.
5. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt` (o pedido de permissão da
   câmera com `rememberLauncherForActivityResult`) e `ScannerImageReadError.kt` (erro convertido em
   recurso de string): são os precedentes de permissão em contexto e de texto de erro.
6. `app/src/main/java/com/oncheck/app/domain/model/Expense.kt` e `ExpenseItem.kt`: o modelo de
   domínio e o estilo de `require` no `init`.
7. `app/src/main/java/com/oncheck/app/data/local/ExpenseEntity.kt`, `AppDatabase.kt`,
   `di/DatabaseModule.kt` e `data/repository/ExpenseRepositoryImpl.kt`: entidade, migrations (o banco
   está na versão 6), registro no Hilt e `updateExpense`.
8. `app/src/main/java/com/oncheck/app/ui/screens/detail/ExpenseDetailScreen.kt` e
   `ExpenseDetailViewModel.kt`: a coluna do detalhe e o `deleteState`, o precedente de erro de ação.
9. `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt` e
   `data/repository/ExpenseRepositoryImplTest.kt`: o padrão dos testes de persistência.
10. `docs/specs/M0/refactor-modelo-de-dados-sync.md`: as regras de migration e de schema exportado.
11. `docs/ROADMAP.md`: a linha "GPS na despesa" da seção 2.4 e a seção deste branch.
12. `docs/AVALIACAO.md`: as seções 5.2, 6 (privacidade) e 8.

**Estado atual:** `Expense` não tem local. O formulário tem estabelecimento, valor, data, categoria,
observações e itens; o detalhe mostra foto, valor, data, categoria, observações e itens. O manifest
declara só `INTERNET` e `CAMERA`, e o único pedido de permissão em contexto é o da câmera, no
scanner. O banco está na versão 6.

## 3. Decisões já tomadas

- Sem chave de API, sem SDK de mapa e sem dependência nova: `LocationManager`, `Geocoder` e intent
  `geo:` (roadmap, seção 2.4).
- A permissão pedida é só `ACCESS_COARSE_LOCATION`. O manifest não declara `ACCESS_FINE_LOCATION`.
- A permissão é pedida só ao usar "Usar localização atual", o único recurso que lê a localização.
  "Buscar endereço" e o campo digitado não leem a localização e não pedem permissão: o `Geocoder`
  não exige. É o que a seção 6 do `docs/AVALIACAO.md` já promete ao avaliador.
- A permissão nunca é pedida na abertura do app nem do formulário. O pedido é disparado por toque e
  vem precedido de uma justificativa do app.
- O local é opcional: salvar sem local continua válido.
- Um local tem sempre um endereço (texto não vazio) e pode ter coordenadas. As duas coordenadas
  existem juntas e dentro dos intervalos válidos.
- Coordenadas são `Double` no domínio e `REAL` no banco. A regra "nunca `Double`" é para dinheiro;
  `Location` e `Address` do Android entregam `Double`.
- O local fica em três colunas da própria tabela `expenses`, não em tabela própria nem em JSON: é
  relação de um para um, e M3.10 (`feat/busca-e-filtros`) busca no local com `LIKE` sobre a coluna.
- Coordenadas só valem enquanto o texto do campo for exatamente o endereço que foi resolvido. Se a
  pessoa edita o texto à mão, o local é salvo sem coordenadas, porque o texto deixou de descrever
  aquele ponto. Para ter coordenadas de novo, use "Usar localização atual" ou "Buscar endereço".
- "Usar localização atual" é tudo ou nada: posição e endereço, ou mensagem. Sem o endereço do
  `Geocoder`, as coordenadas são descartadas, para não salvar um local que a tela não mostra.
- Local sem coordenadas aparece no detalhe como texto, sem ação de mapa.
- Os textos novos ficam em `strings.xml`. As falhas de localização chegam à tela pelo tipo
  (`LocationFailure`) e viram recurso de string na camada de UI: nenhuma mensagem em português
  dentro de composable.

## 4. Tarefas

### M3.6 — Pedir permissão de localização em contexto

- **O que:** acrescentar ao formulário o botão "Usar localização atual", que pede
  `ACCESS_COARSE_LOCATION` depois de uma justificativa do app, e mostrar estado explícito quando a
  pessoa nega.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/location/ExpenseLocationController.kt`,
  `domain/location/LocationFailure.kt`, `domain/repository/LocationProvider.kt`,
  `data/local/DeviceLocationProvider.kt`, `di/LocationModule.kt`,
  `ui/screens/review/ExpenseLocationSection.kt` e
  `app/src/test/java/com/oncheck/app/domain/location/ExpenseLocationControllerTest.kt`; alterar
  `app/src/main/AndroidManifest.xml`, `ui/screens/review/ExpenseForm.kt`,
  `ReviewExpenseViewModel.kt`, `ExpenseEditViewModel.kt`, `ReviewExpenseScreen.kt`,
  `ExpenseEditScreen.kt` e `app/src/main/res/values/strings.xml`.
- **Como:**
  1. No manifest, junto das outras permissões:

     ```xml
     <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
     <uses-feature android:name="android.hardware.location" android:required="false" />
     <uses-feature android:name="android.hardware.location.network" android:required="false" />
     ```

     As duas linhas de `uses-feature` impedem a loja de esconder o app de aparelho sem localização:
     a permissão implica esses dois recursos como obrigatórios. Confira no APK com
     `aapt2 dump badging app/build/outputs/apk/debug/app-debug.apk` (em
     `$LOCALAPPDATA/Android/Sdk/build-tools/<versão>/`): cada um dos dois tem que aparecer numa
     linha `uses-feature-not-required`.

  2. O que dá errado, em `domain/location/LocationFailure.kt`:

     ```kotlin
     /** O que impediu obter um local. Cada valor tem a própria mensagem em strings.xml. */
     enum class LocationFailure {
         PERMISSION_DENIED,
         LOCATION_DISABLED,
         LOCATION_TIMEOUT,
         ADDRESS_UNAVAILABLE,
         ADDRESS_NOT_FOUND,
         UNKNOWN,
     }

     /** Falha que a seção de local sabe explicar para a pessoa. */
     class LocationException(val failure: LocationFailure) : Exception(failure.name)
     ```

  3. A interface, em `domain/repository/LocationProvider.kt` (o `currentLocation` entra na M3.7):

     ```kotlin
     interface LocationProvider {
         /** Se o app já tem permissão para ler a localização aproximada. */
         fun hasPermission(): Boolean
     }
     ```

     `DeviceLocationProvider`, em `data/local`, implementa com
     `ContextCompat.checkSelfPermission(context, ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED`. Ela
     recebe `@ApplicationContext context: Context`, como `ReceiptPhotoStore`.

  4. O estado e os eventos da seção "Local", em `ExpenseLocationController.kt`:

     ```kotlin
     data class LocationUiState(
         val rationaleVisible: Boolean = false,
         val permissionDenied: Boolean = false,
         val lookup: LocationLookup = LocationLookup.Idle,
         val search: AddressSearchState = AddressSearchState(),
     )

     sealed interface LocationLookup {
         data object Idle : LocationLookup
         data object Looking : LocationLookup
         data class Failed(val failure: LocationFailure) : LocationLookup
     }

     sealed interface LocationEvent {
         data object UseCurrentLocation : LocationEvent
         data object PermissionAllowed : LocationEvent
         data object PermissionNotNow : LocationEvent
         data class PermissionResult(val granted: Boolean) : LocationEvent
     }
     ```

     `AddressSearchState` e os eventos de busca entram na M3.8.

     ```kotlin
     class ExpenseLocationController(
         private val scope: CoroutineScope,
         private val locationProvider: LocationProvider,
         private val addressSearch: AddressSearch,
     ) {
         val state: StateFlow<LocationUiState>

         /** Aplica um evento da seção "Local". */
         fun onEvent(
             event: LocationEvent,
             onResolved: (ExpenseLocation) -> Unit,
         )
     }
     ```

     `ExpenseLocation`, `AddressSearch`, o `scope` e o parâmetro `onResolved` entram na M3.7;
     até lá o construtor recebe só `locationProvider`, e `onEvent` só `event`.

  5. Os dois ViewModels passam a ter a mesma cola, sem lógica:

     ```kotlin
     private val locationController =
         ExpenseLocationController(viewModelScope, locationProvider, addressSearch)
     val locationState = locationController.state

     fun onLocationEvent(event: LocationEvent) =
         locationController.onEvent(event) { location ->
             _formState.value = _formState.value.withResolvedLocation(location)
         }
     ```

     Na M3.6 o lambda ainda não existe: `onLocationEvent(event) = locationController.onEvent(event)`.
     Registre os bindings em `di/LocationModule.kt`, no estilo do `RepositoryModule` de
     `di/DatabaseModule.kt`.

  6. A seção, em `ui/screens/review/ExpenseLocationSection.kt`. Ela só desenha e repassa:

     ```kotlin
     @Composable
     internal fun LocationSection(
         state: LocationUiState,
         onEvent: (LocationEvent) -> Unit,
         modifier: Modifier = Modifier,
     )
     ```

     - Um `TextButton` com `Icons.Filled.MyLocation` e o texto `location_use_current`, na cor e no
       tamanho dos botões da `ItemsSection`.
     - Quando `state.permissionDenied`, a mensagem `location_error_permission_denied` em
       `MaterialTheme.colorScheme.error`.
     - Quando `state.rationaleVisible`, um `AlertDialog` com o título `location_permission_title`, o
       texto `location_permission_message` e dois botões: `location_permission_not_now`, que envia
       `PermissionNotNow`, e `location_permission_allow`, que envia `PermissionAllowed` e em seguida
       lança o pedido do sistema.

     O pedido usa o mesmo contrato do scanner:

     ```kotlin
     val permissionRequest =
         rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
             onEvent(LocationEvent.PermissionResult(granted))
         }

     // no botão "Permitir"
     onEvent(LocationEvent.PermissionAllowed)
     permissionRequest.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
     ```

     O `launch` acontece só no toque. Nunca em `LaunchedEffect`, em `onCreate` nem na composição: é
     isso que impede o pedido de voltar sozinho depois de negado.

  7. `ExpenseForm` ganha dois parâmetros com valor padrão, para não quebrar as prévias, e desenha a
     seção depois de Observações:

     ```kotlin
     location: LocationUiState = LocationUiState(),
     onLocationEvent: (LocationEvent) -> Unit = {},
     ```

     As duas telas passam `viewModel.locationState.collectAsStateWithLifecycle()` e
     `viewModel::onLocationEvent`.

  8. Regras do controller para os eventos desta tarefa:

     | Antes | Evento | `hasPermission()` | Depois |
     |---|---|---|---|
     | qualquer | `UseCurrentLocation` | `false` | `rationaleVisible = true`, `permissionDenied = false` |
     | qualquer | `UseCurrentLocation` | `true` | nada muda nesta tarefa (a obtenção entra na M3.7) |
     | `rationaleVisible` | `PermissionNotNow` | não consulta | `rationaleVisible = false` |
     | `rationaleVisible` | `PermissionAllowed` | não consulta | `rationaleVisible = false` |
     | qualquer | `PermissionResult(false)` | não consulta | `permissionDenied = true`, `rationaleVisible = false` |
     | qualquer | `PermissionResult(true)` | não consulta | `permissionDenied = false` |

     Depois de negar, um novo toque volta à justificativa: cada diálogo é resposta a um toque, e o
     sistema decide se ainda mostra o pedido dele.

  9. Textos em `strings.xml`:

     ```xml
     <string name="location_use_current">Usar localização atual</string>
     <string name="location_permission_title">Permissão de localização</string>
     <string name="location_permission_message">O OnCheck quer usar a localização do aparelho para preencher o local da despesa com o endereço de onde você está. Se você negar, a despesa continua sendo salva normalmente, sem local.</string>
     <string name="location_permission_allow">Permitir</string>
     <string name="location_permission_not_now">Agora não</string>
     <string name="location_error_permission_denied">A permissão de localização foi negada. A despesa continua sendo salva normalmente, sem local.</string>
     ```

- **Critérios de aceitação:**
  - [ ] O pedido de permissão aparece só ao usar "Usar localização atual", nunca na abertura do
    app nem do formulário.
  - [ ] Negar a permissão mantém o formulário utilizável e permite salvar a despesa sem local.
  - [ ] A justificativa explica por que o app quer a localização e o que acontece se a pessoa negar.
  - [ ] O estado de permissão sobrevive à rotação e não repete o pedido em loop.
  - [ ] `ExpenseLocationControllerTest` cobre as seis linhas da tabela e passa.
  - [ ] `grep -n "ACCESS_FINE_LOCATION" app/src/main` não retorna nada.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck`. No emulador
  (ZCode), com o APK do branch instalado:

  | Passo | O que deve acontecer |
  |---|---|
  | Abrir o app e entrar em "Adicionar manualmente" e em "Editar despesa" | Nenhum pedido de permissão |
  | Tocar em "Usar localização atual" | A justificativa do app, antes de qualquer diálogo do sistema |
  | Tocar em "Agora não" | A justificativa fecha e o formulário fica igual |
  | Tocar de novo e, em "Permitir", negar no diálogo do sistema | A mensagem de permissão negada; o restante do formulário segue utilizável |
  | Preencher e salvar | A despesa é salva |
  | Com a mensagem na tela, girar o aparelho | A mensagem continua e nenhum diálogo reaparece |
  | Tocar de novo em "Usar localização atual" | A justificativa volta; conceder fecha o fluxo sem mensagem de erro |

  Comandos do `adb` para preparar cada situação (o `pm revoke` reinicia o app):

  ```shell
  "$ADB" shell pm revoke com.oncheck.app android.permission.ACCESS_COARSE_LOCATION
  "$ADB" shell pm grant com.oncheck.app android.permission.ACCESS_COARSE_LOCATION
  "$ADB" shell pm clear-permission-flags com.oncheck.app android.permission.ACCESS_COARSE_LOCATION user-fixed user-set
  "$ADB" shell settings put system user_rotation 1   # e voltar a 0: anote o valor antes
  ```

- **Não fazer:** pedir a permissão na abertura ou em efeito de composição; declarar
  `ACCESS_FINE_LOCATION`; tratar "negar" como erro que bloqueia o salvamento; obter coordenadas ou
  endereço (M3.7); criar o campo Local (M3.7 e M3.8).
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M3.7 — Preencher o local com a localização atual

- **O que:** criar o campo "Local", o modelo e a persistência do local, e o caminho que obtém a
  posição e o endereço de onde a pessoa está.
- **Arquivos:** criar `domain/model/GeoPoint.kt`, `domain/model/ExpenseLocation.kt`,
  `domain/location/AddressText.kt`, `domain/repository/AddressSearch.kt`,
  `data/remote/AndroidGeocoderAddressSearch.kt` e
  `app/schemas/com.oncheck.app.data.local.AppDatabase/7.json`; criar os testes
  `domain/model/ExpenseLocationTest.kt`, `domain/location/AddressTextTest.kt`,
  `data/local/DeviceLocationProviderTest.kt`; alterar `domain/model/Expense.kt`,
  `domain/location/ExpenseLocationController.kt`, `domain/repository/LocationProvider.kt`,
  `data/local/DeviceLocationProvider.kt`, `data/local/ExpenseEntity.kt`, `data/local/AppDatabase.kt`,
  `di/DatabaseModule.kt`, `data/repository/ExpenseRepositoryImpl.kt`, os dois ViewModels,
  `ui/screens/review/ExpenseFormState.kt`, `ExpenseFormValidator.kt`, `ExpenseForm.kt`,
  `ExpenseLocationSection.kt`, `strings.xml` e os testes `ExpenseLocationControllerTest.kt`,
  `ExpenseFormValidatorTest.kt`, `ExpenseRepositoryImplTest.kt` e `MigrationTest.kt`.
- **Como:**
  1. O modelo puro, em `domain/model/GeoPoint.kt` e `ExpenseLocation.kt`:

     ```kotlin
     data class GeoPoint(
         val latitude: Double,
         val longitude: Double,
     ) {
         init {
             require(latitude in -90.0..90.0) { "A latitude está fora do intervalo válido." }
             require(longitude in -180.0..180.0) { "A longitude está fora do intervalo válido." }
         }
     }

     data class ExpenseLocation(
         val address: String,
         val point: GeoPoint? = null,
     ) {
         init {
             require(address.isNotBlank()) { "O endereço do local é obrigatório." }
         }
     }
     ```

     `Expense` ganha `val location: ExpenseLocation? = null`, depois de `items`.

  2. As interfaces. `LocationProvider` ganha:

     ```kotlin
     /** Posição atual. Lança LocationException com PERMISSION_DENIED, LOCATION_DISABLED ou LOCATION_TIMEOUT. */
     suspend fun currentLocation(): GeoPoint
     ```

     Em `domain/repository/AddressSearch.kt`:

     ```kotlin
     interface AddressSearch {
         /** Endereço legível de um ponto. Lança LocationException com ADDRESS_UNAVAILABLE. */
         suspend fun addressFor(point: GeoPoint): String

         /** Até cinco locais para o texto; lista vazia quando nada é encontrado. (Entra na M3.8.) */
         suspend fun search(query: String): List<ExpenseLocation>
     }
     ```

     Nesta tarefa só `addressFor` é declarado e implementado; `search` entra com a busca, na
     M3.8.

  3. `DeviceLocationProvider.currentLocation()`:

     1. Sem permissão, lança `PERMISSION_DENIED`.
     2. Reúne os provedores que existem e estão habilitados: `FUSED_PROVIDER` (só a partir da API
        31), `NETWORK_PROVIDER` e `GPS_PROVIDER`. Existência por `allProviders`, que vale em qualquer
        versão. Se nenhum serve, lança `LOCATION_DISABLED`.
     3. Pede uma posição a todos eles ao mesmo tempo, com limite de 15 s (`LOCATION_TIMEOUT_MILLIS`):
        a primeira posição vence e cancela os outros pedidos, e um provedor que desiste (devolve
        nulo) não encerra a espera dos demais. Sem posição no prazo, lança `LOCATION_TIMEOUT`. Para
        o teste de timeout, a classe tem um construtor interno que recebe o limite; o construtor do
        Hilt usa o valor padrão, porque o Hilt não enxerga valor padrão de parâmetro.
     4. Devolve `GeoPoint(location.latitude, location.longitude)`.

     O pedido vai a todos os provedores, e não só ao primeiro que existe, porque o que entrega muda
     de aparelho para aparelho: no emulador o combinado não gera posição para este app e só o GPS
     entrega. Em sequência, cada provedor teria só uma fatia do limite, e o tempo seria gasto até
     chegar no que entrega.

     O pedido de uma posição muda com a versão, porque `getCurrentLocation` é da API 30:

     ```kotlin
     if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
         // locationManager.getCurrentLocation(provider, cancellationSignal, executor) { location -> ... }
     } else {
         // locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
     }
     ```

     Nos dois ramos use `suspendCancellableCoroutine` e limpe no cancelamento: `cancellationSignal
     .cancel()` no ramo novo e `removeUpdates(listener)` no antigo. O ramo antigo usa API deprecada
     de propósito: é a que existe na API 26 e 27. Marque a função com `@Suppress("DEPRECATION")`.

     A chamada roda em `withContext(Dispatchers.IO)`. `SecurityException` vira `PERMISSION_DENIED`;
     qualquer outra exceção vira `UNKNOWN`.

  4. `AndroidGeocoderAddressSearch`, em `data/remote` (o `Geocoder` é um serviço atrás de rede).
     Duas versões da API, porque o método com listener é da API 33:

     | Versão do Android | Como chama |
     |---|---|
     | 33 ou mais | `getFromLocation(latitude, longitude, maxResults, GeocodeListener)` |
     | Antes da 33 | `getFromLocation(latitude, longitude, maxResults)`, que bloqueia até 15 s |

     - Use `Geocoder(context)`: o endereço vem no idioma do aparelho.
     - Antes de chamar, `Geocoder.isPresent()`; sem o serviço, `ADDRESS_UNAVAILABLE`.
     - Limite de 15 s por chamada. `IOException`, tempo esgotado e lista vazia viram
       `ADDRESS_UNAVAILABLE`. Tudo roda em `withContext(Dispatchers.IO)`.
     - No callback do listener, só retome a coroutine se ela ainda estiver ativa.

     O endereço legível sai de uma função pura, em `domain/location/AddressText.kt`:

     ```kotlin
     object AddressText {
         /** A primeira linha do Geocoder; sem ela, as partes que não estão vazias, separadas por vírgula. */
         fun from(
             line: String?,
             vararg parts: String?,
         ): String?
     }
     ```

     | `line` | `parts` | Resultado |
     |---|---|---|
     | `"Av. Paulista, 1000 - Bela Vista"` | qualquer | `"Av. Paulista, 1000 - Bela Vista"` |
     | `null` | `["Bela Vista", "São Paulo", null, "SP"]` | `"Bela Vista, São Paulo, SP"` |
     | `"  "` | `["Centro", "Centro"]` | `"Centro"` |
     | `null` | `[null, ""]` | `null` |

     Partes repetidas entram uma vez. Na chamada, passe `getAddressLine(0)` e, em ordem,
     `thoroughfare`, `subThoroughfare`, `subLocality`, `locality`, `subAdminArea`, `adminArea` e
     `countryName`.

  5. Persistência. Em `ExpenseEntity`, depois de `source`:

     ```kotlin
     val locationAddress: String? = null,
     val locationLatitude: Double? = null,
     val locationLongitude: Double? = null,
     ```

     Suba o banco para a versão 7, exporte o `7.json` com `./gradlew :app:kspDebugKotlin`, registre a
     migration em `DatabaseModule` e acrescente o teste em `MigrationTest`
     (`migrate 6 para 7 preserva as despesas`):

     ```kotlin
     val MIGRATION_6_7 =
         object : Migration(6, 7) {
             override fun migrate(db: SupportSQLiteDatabase) {
                 db.execSQL("ALTER TABLE expenses ADD COLUMN locationAddress TEXT")
                 db.execSQL("ALTER TABLE expenses ADD COLUMN locationLatitude REAL")
                 db.execSQL("ALTER TABLE expenses ADD COLUMN locationLongitude REAL")
             }
         }
     ```

     No repositório:

     | Lugar | Regra |
     |---|---|
     | `toDomain` | `locationAddress` nulo: `location = null`. Senão `ExpenseLocation(address, point)`, com `point` só quando as duas coordenadas existem. |
     | `fromDomain` | Grava as três colunas a partir de `expense.location`. |
     | `updateExpense` | Regrava as três colunas junto dos campos do formulário, como já faz com `notes`. Limpar o local grava as três como nulas. |

  6. O formulário. `ExpenseFormState` ganha:

     ```kotlin
     val locationText: String = "",
         // O último local resolvido por "Usar localização atual". Só vale enquanto locationText for o endereço dele.
         val resolvedLocation: ExpenseLocation? = null,

     fun withResolvedLocation(location: ExpenseLocation) =
         copy(locationText = location.address, resolvedLocation = location)
     ```

     `clearLocation()` entra na M3.8, com o botão de limpar.

     `ExpenseFormValidator` ganha a função pura que decide o local a salvar:

     ```kotlin
     /** Nulo com o campo vazio; coordenadas só se o texto ainda for o endereço que foi resolvido. */
     fun locationOf(form: ExpenseFormState): ExpenseLocation?
     ```

     | `locationText` | `resolvedLocation` | `locationOf` |
     |---|---|---|
     | `""` ou `"  "` | qualquer | `null` |
     | `"Padaria do José"` | `null` | `ExpenseLocation("Padaria do José")`, sem coordenadas |
     | `"Rua A, 10"` | `("Rua A, 10", ponto)` | o próprio `resolvedLocation` |
     | `" Rua A, 10 "` | `("Rua A, 10", ponto)` | o próprio `resolvedLocation` |
     | `"Rua A, 11"` | `("Rua A, 10", ponto)` | `ExpenseLocation("Rua A, 11")`, sem coordenadas |

     `ExpenseFormResult.Valid` ganha `val location: ExpenseLocation? = null`, e os dois ViewModels
     repassam `location = validatedForm.location` ao montar o `Expense`. Ao carregar a edição,
     `ExpenseEditViewModel` preenche `locationText = expense.location?.address.orEmpty()` e
     `resolvedLocation = expense.location`.

  7. O controller. O `onEvent` ganha o parâmetro `onResolved` e passa a consultar o provedor:

     | Antes | Evento | `hasPermission()` | Depois |
     |---|---|---|---|
     | `lookup` em qualquer estado | `UseCurrentLocation` | `false` | igual à M3.6 |
     | `Idle` ou `Failed` | `UseCurrentLocation` | `true` | `lookup = Looking` e inicia a obtenção |
     | `Looking` | `UseCurrentLocation` | qualquer | nada muda |
     | qualquer | `PermissionResult(true)` | não consulta | `permissionDenied = false`, `lookup = Looking` e inicia a obtenção |

     A obtenção, em `scope.launch`:

     1. `locationProvider.currentLocation()`.
     2. `addressSearch.addressFor(point)`.
     3. `onResolved(ExpenseLocation(address, point))` e `lookup = Idle`.

     `LocationException` vira `Failed(failure)`. `CancellationException` é relançada. Qualquer outra
     exceção vira `Failed(UNKNOWN)`.

  8. A seção ganha o campo. `LocationSection` passa a receber o texto e o que fazer com ele:

     ```kotlin
     @Composable
     internal fun LocationSection(
         locationText: String,
         state: LocationUiState,
         onTextChange: (String) -> Unit,
         onEvent: (LocationEvent) -> Unit,
         modifier: Modifier = Modifier,
     )
     ```

     - `OutlinedTextField` com o rótulo `location_field_label` ("Local (opcional)"), `singleLine` e
       `onValueChange = onTextChange`. O `ExpenseForm` repassa `onChange(form.copy(locationText = it))`,
       como faz com os outros campos.
     - Enquanto `lookup is Looking`, o botão "Usar localização atual" fica desabilitado, com um
       `CircularProgressIndicator` de 18 dp no lugar do ícone e o texto `location_looking`.
     - `lookup is Failed` mostra a mensagem da falha em `MaterialTheme.colorScheme.error`, pela
       função `internal fun LocationFailure.messageResource(): Int` neste mesmo arquivo. A mensagem
       fica até a próxima ação em "Usar localização atual" ou até a busca de endereço (M3.8)
       preencher o campo.

  9. Textos em `strings.xml`:

     ```xml
     <string name="location_field_label">Local (opcional)</string>
     <string name="location_looking">Obtendo a localização…</string>
     <string name="location_error_disabled">A localização está desligada neste aparelho. Ligue-a e tente de novo, ou digite o local.</string>
     <string name="location_error_timeout">Não foi possível obter a localização a tempo. Tente de novo com melhor sinal, ou digite o local.</string>
     <string name="location_error_unavailable">Não foi possível obter o endereço. Verifique sua conexão e tente de novo, ou digite o local.</string>
     <string name="location_error_not_found">Nenhum endereço encontrado para “%1$s”.</string>
     <string name="location_error_unknown">Não foi possível obter o local. Tente de novo ou digite o local.</string>
     ```

     `location_error_not_found` só aparece na tela com o diálogo de busca (M3.8). Entra aqui para
     o mapeamento de `LocationFailure` em recurso ficar completo desde já.

- **Critérios de aceitação:**
  - [ ] O botão obtém coordenadas e preenche um endereço legível quando o Geocoder responde.
  - [ ] GPS desligado, timeout ou Geocoder indisponível mostram mensagem em português e não travam
    o formulário.
  - [ ] A pessoa pode editar o local preenchido antes de salvar.
  - [ ] A chamada não roda na main thread e não vaza recursos.
  - [ ] O local é salvo, volta em "Editar despesa" e sobrevive a editar outro campo.
  - [ ] Salvar sem local continua válido.
  - [ ] Toda mudança em `@Entity` veio com versão, migration, schema exportado e teste.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck :app:lintDebug`.
  Testes obrigatórios: `ExpenseLocationTest` (limites de `GeoPoint` e endereço em branco),
  `AddressTextTest` (tabela), `ExpenseFormValidatorTest` (tabela do local),
  `ExpenseLocationControllerTest` (as quatro linhas novas, mais posição falhando, endereço falhando
  e sucesso), `ExpenseRepositoryImplTest` (salvar, ler, editar e limpar o local), `MigrationTest`
  (6 → 7) e `DeviceLocationProviderTest` (sem permissão, localização desligada e sem resposta com
  timeout curto). O caminho com posição não é testável no Robolectric: o shadow não tem o provedor
  fused nem entrega posição simulada ao `getCurrentLocation`. Ele é conferido no emulador:

  | Passo | O que deve acontecer |
  |---|---|
  | Enviar uma posição e tocar em "Usar localização atual" | O botão mostra "Obtendo a localização…" e o campo Local é preenchido com um endereço |
  | Desligar a localização do aparelho e tocar | A mensagem de localização desligada; o formulário segue utilizável |
  | Sem rede e tocar | A mensagem de endereço indisponível; o campo continua como estava |
  | Editar o texto preenchido, salvar e reabrir a edição | O texto editado volta no campo |
  | Deixar o campo vazio e salvar | A despesa é salva |

  ```shell
  "$ADB" emu geo fix -46.633308 -23.550520          # longitude primeiro
  "$ADB" shell cmd location set-location-enabled false
  "$ADB" shell cmd connectivity airplane-mode enable
  ```

  Desfaça cada mudança ao fim (`true` e `disable`). O timeout é provado em teste; no emulador só se
  o sistema não devolver posição em cache.

  No emulador, o combinado não gera posição para este app e a posição só chega pelo GPS. Como a
  permissão é só aproximada, o Android não aciona o GPS de novo antes de 10 minutos da posição
  anterior: para repetir a primeira linha, espere os 10 minutos. O `geo fix` só entra com o GPS
  ligado: envie a posição um instante depois de tocar em "Usar localização atual". O Geocoder do
  emulador responde de cache, mesmo sem rede, para uma posição já consultada: na linha sem rede,
  use uma posição nova.

- **Não fazer:** buscar endereço digitado (M3.8); mostrar o local no detalhe (M3.9); pedir permissão
  precisa; usar o Fused Location Provider ou qualquer biblioteca de localização; logar coordenadas.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M3.8 — Editar o local e buscar endereço

- **O que:** acrescentar à seção "Local" o botão de limpar e a busca de um endereço digitado.
- **Arquivos:** alterar `domain/location/ExpenseLocationController.kt`,
  `domain/repository/AddressSearch.kt`, `data/remote/AndroidGeocoderAddressSearch.kt`,
  `di/LocationModule.kt`, `ui/screens/review/ExpenseForm.kt`, `ExpenseLocationSection.kt`,
  `strings.xml` e `ExpenseLocationControllerTest.kt`.
- **Como:**
  1. `AddressSearch.search(query)` passa a valer. Mesma tabela de versões da M3.7, com
     `getFromLocationName(query, 5, listener)` ou `getFromLocationName(query, 5)`. Cada `Address`
     vira `ExpenseLocation(AddressText.from(...), ponto)`, com `point` só quando o resultado tem as
     duas coordenadas. `IOException`, tempo esgotado e serviço ausente continuam lançando
     `ADDRESS_UNAVAILABLE`. A lista vazia não é erro.
  2. O estado e os eventos da busca:

     ```kotlin
     data class AddressSearchState(
         val visible: Boolean = false,
         val query: String = "",
         val results: AddressResults = AddressResults.Idle,
     )

     sealed interface AddressResults {
         data object Idle : AddressResults
         data object Looking : AddressResults
         data class Found(val locations: List<ExpenseLocation>) : AddressResults
         data object NotFound : AddressResults
         data object Failed : AddressResults
     }
     ```

     `LocationEvent` ganha `OpenSearch`, `CloseSearch`, `SearchQueryChanged(query)` e
     `PickResult(location)`.

  3. O controller passa a receber `addressSearch` no construtor. A consulta é um `Flow`:

     ```kotlin
     searchQuery
         .debounce(SEARCH_DEBOUNCE_MILLIS)
         .distinctUntilChanged()
         .mapLatest { query -> search(query) }
     ```

     | Evento ou consulta | Efeito |
     |---|---|
     | `OpenSearch` | `search.visible = true` |
     | `CloseSearch` | `visible = false`, `query = ""`, `results = Idle`; o campo do formulário não muda |
     | `PickResult(location)` | Fecha a busca e chama `onResolved(location)` |
     | Consulta com menos de 3 letras | `results = Idle`, sem chamar o `Geocoder` |
     | Consulta com 3 letras ou mais | Depois de 500 ms sem mudança: `Looking`, depois `Found`, `NotFound` ou `Failed` |

     `SEARCH_DEBOUNCE_MILLIS = 500L`. `mapLatest` já cancela a consulta anterior quando o texto muda.
     A busca não consulta a permissão.

  4. A seção ganha o botão de limpar e o de busca. Abaixo do campo, os dois botões lado a lado:
     "Usar localização atual" e "Buscar endereço" (`Icons.Filled.Search`, texto `location_search`).
     Use `FlowRow`, para que o segundo passe para a linha de baixo em tela estreita ou fonte grande.
     O botão de busca também fica desabilitado enquanto `lookup is Looking`.
  5. O campo Local ganha o ícone de limpar: `IconButton` com `Icons.Filled.Close` e
     `contentDescription` `location_clear`, só quando `locationText` não está vazio. Para isso
     `ExpenseFormState` ganha `fun clearLocation() = copy(locationText = "", resolvedLocation = null)`,
     e o `ExpenseForm` repassa `onChange(form.clearLocation())`.
  6. O diálogo de busca, desenhado quando `state.search.visible`:

     - `AlertDialog` com o título `location_search_title`.
     - Um `OutlinedTextField` com o rótulo `location_search_hint`, `singleLine`, ligado a
       `state.search.query`; cada tecla envia `SearchQueryChanged`.
     - Abaixo, conforme `results`: nada em `Idle`; `location_search_looking` com um
       `CircularProgressIndicator` de 18 dp em `Looking`; um botão com o endereço de cada resultado
       em `Found`, que envia `PickResult`; `location_error_not_found` com a consulta em `NotFound`;
       `location_error_unavailable` em vermelho em `Failed`.
     - O botão `action_cancel` envia `CloseSearch`. Não há botão de confirmar.
     - A coluna do conteúdo rola (`verticalScroll`), no estilo do `ItemEditorDialog`.

  7. Textos em `strings.xml`:

     ```xml
     <string name="location_search">Buscar endereço</string>
     <string name="location_clear">Limpar local</string>
     <string name="location_search_title">Buscar endereço</string>
     <string name="location_search_hint">Endereço ou nome do lugar</string>
     <string name="location_search_looking">Buscando…</string>
     ```

     Com o campo e a busca na tela, as duas mensagens da M3.6 passam a dizer o que a pessoa pode
     fazer sem a permissão:

     ```xml
     <string name="location_permission_message">O OnCheck quer usar a localização do aparelho para preencher o local da despesa com o endereço de onde você está. Se você negar, a despesa continua sendo salva normalmente, e você pode digitar o local ou buscar o endereço.</string>
     <string name="location_error_permission_denied">A permissão de localização foi negada. Você ainda pode digitar o local ou buscar o endereço, e salvar a despesa sem local.</string>
     ```

- **Critérios de aceitação:**
  - [ ] O campo aceita texto livre e busca um endereço digitado.
  - [ ] A busca mostra resultados ou mensagem de "não encontrado" sem apagar o texto.
  - [ ] Limpar o campo remove o local da despesa.
  - [ ] Salvar sem local continua válido.
  - [ ] A busca não faz uma chamada por tecla e não pede permissão.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck`.
  `ExpenseLocationControllerTest` cobre: duas letras não chamam o `Geocoder`; três chamadas
  seguidas viram uma; `Found`, `NotFound` e `Failed`; `PickResult` fecha a busca e entrega o
  resultado; `CloseSearch` não mexe no campo. No emulador:

  | Passo | O que deve acontecer |
  |---|---|
  | Com a permissão negada, tocar em "Buscar endereço" | O diálogo abre, sem pedido de permissão |
  | Buscar "Av. Paulista, São Paulo" | A lista de resultados aparece depois de uma pausa |
  | Escolher um resultado | O campo Local recebe o endereço e o diálogo fecha |
  | Buscar "xkqzv 987654" | "Nenhum endereço encontrado para …"; o campo do formulário continua com o texto de antes |
  | Tocar no ícone de limpar | O campo fica vazio |
  | Digitar um texto livre e salvar | A despesa é salva com esse texto |

- **Não fazer:** mapa para escolher o ponto (backlog); buscar por estabelecimento
  (`feat/busca-e-filtros`); inventar endereço quando a busca falha.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M3.9 — Mostrar o local no detalhe e abrir no mapa

- **O que:** mostrar o local salvo no detalhe da despesa e abrir o app de mapas na coordenada.
- **Arquivos:** criar `domain/repository/MapOpener.kt`, `data/local/GeoMapOpener.kt` e os testes
  `data/local/GeoMapOpenerTest.kt` e
  `app/src/test/java/com/oncheck/app/ui/screens/detail/ExpenseDetailViewModelTest.kt`; alterar
  `domain/model/ExpenseLocation.kt`, `di/LocationModule.kt`,
  `ui/screens/detail/ExpenseDetailScreen.kt`, `ExpenseDetailViewModel.kt`, `strings.xml` e
  `docs/AVALIACAO.md`.
- **Como:**
  1. A URI, em `ExpenseLocation`:

     ```kotlin
     /** URI geo: que abre este local no app de mapas; null sem coordenadas. */
     fun geoUri(): String?
     ```

     | Local | `geoUri()` |
     |---|---|
     | sem `point` | `null` |
     | `("Rua A, 10", GeoPoint(-23.5505, -46.6333))` | `geo:0,0?q=-23.550500,-46.633300(Rua+A%2C+10)` |

     Seis casas decimais e `Locale.US`: a vírgula decimal de pt-BR e a notação científica de
     `Double.toString()` quebram a URI. O rótulo sai de
     `URLEncoder.encode(address, "UTF-8")`.

  2. A interface e a implementação:

     ```kotlin
     interface MapOpener {
         /** Abre o local no app de mapas do aparelho. */
         fun open(location: ExpenseLocation): MapOpenResult
     }

     enum class MapOpenResult { OPENED, NO_MAP_APP }
     ```

     `GeoMapOpener` (em `data/local`) envia
     `Intent(Intent.ACTION_VIEW, Uri.parse(location.geoUri()))` com `FLAG_ACTIVITY_NEW_TASK`, porque
     parte do contexto de aplicação. `ActivityNotFoundException` vira `NO_MAP_APP`; qualquer outro
     resultado é `OPENED`. Não use `resolveActivity`: no Android 11 em diante ele exige `<queries>`
     no manifest para enxergar o app de mapas.

     Registre o binding em `di/LocationModule.kt`.

  3. `ExpenseDetailViewModel` recebe `MapOpener` e ganha:

     ```kotlin
     private val _mapError = MutableStateFlow(false)
     val mapError = _mapError.asStateFlow()

     /** Abre o local no app de mapas. Sem coordenadas, não faz nada. */
     fun openMap()
     ```

     `openMap` limpa `mapError`, e o põe em `true` quando o resultado é `NO_MAP_APP`.

  4. Em `ExpenseDetailScreen`, depois de observações e antes dos itens, só quando
     `state.data.location` não é nulo: uma linha com `Icons.Filled.LocationOn`, o texto
     `expense_detail_location` com o endereço e, quando há coordenadas, `Icons.Filled.OpenInNew`.
     Com coordenadas a linha é clicável: o clique chama `viewModel::openMap` e o `clickable` recebe
     o `onClickLabel` `expense_detail_open_map`. Sem coordenadas é só texto. Os dois ícones são
     decorativos. Abaixo dela, com `mapError`, o texto `expense_detail_map_missing` em
     `MaterialTheme.colorScheme.error`.

  5. Textos em `strings.xml`:

     ```xml
     <string name="expense_detail_location">Local: %1$s</string>
     <string name="expense_detail_open_map">Abrir no app de mapas</string>
     <string name="expense_detail_map_missing">Nenhum app de mapas instalado neste aparelho.</string>
     ```

  6. Em `docs/AVALIACAO.md`:

     - Na seção 5.2, depois do AV-57, os casos AV-58 a AV-61:

       | ID | Passos | Resultado esperado | Estado |
       |---|---|---|---|
       | AV-58 | Abra o app, entre em "Adicionar manualmente", toque em "Usar localização atual", negue a permissão e salve. Depois repita e permita. | Nenhum pedido aparece ao abrir o app; antes do diálogo do sistema aparece a explicação do OnCheck; ao negar, aparece uma mensagem e a despesa é salva sem local; ao permitir, o campo Local é preenchido com o endereço. | ✅ |
       | AV-59 | Com a localização do aparelho desligada e depois sem internet, toque em "Usar localização atual". | Aparece uma mensagem em português em cada caso e o formulário continua utilizável. | ✅ |
       | AV-60 | Toque em "Buscar endereço", digite um endereço, escolha um resultado; depois toque em limpar e salve. | O resultado preenche o Local; uma busca sem resposta mostra "não encontrado" sem apagar o texto; limpar esvazia o campo; salvar sem local funciona. | ✅ |
       | AV-61 | Abra o detalhe de uma despesa com local por localização atual, de uma com local digitado e de outra sem local. | A primeira abre o app de mapas no ponto ao tocar no local; a segunda mostra o local sem ação de mapa; a terceira não mostra "Local". Sem app de mapas, aparece uma mensagem. | ✅ |

     - Na seção 6, depois da linha sobre a localização: "Para transformar a localização em endereço
       e para buscar um endereço digitado, o app envia as coordenadas ou o texto da busca ao serviço
       de geocodificação do sistema, que no Android é do Google."
     - No checklist da seção 8: "Preenchi o local de uma despesa pela localização atual e pela busca
       de endereço, e abri o local no app de mapas."

- **Critérios de aceitação:**
  - [ ] O detalhe mostra o local quando preenchido e omite a seção quando vazio.
  - [ ] Tocar no local abre o app de mapas com as coordenadas via intent `geo:`.
  - [ ] Sem app de mapas, mostrar mensagem e não quebrar.
  - [ ] Endereço e coordenadas continuam corretos após editar a despesa.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck :app:lintDebug`.
  Testes obrigatórios: `ExpenseLocationTest` (tabela de `geoUri`), `ExpenseDetailViewModelTest`
  (abre com coordenadas; sem coordenadas não chama o `MapOpener`; `NO_MAP_APP` põe o erro) e
  `GeoMapOpenerTest` (a intent enviada e o ramo sem app de mapas). No emulador, que tem o Google
  Maps:

  | Passo | O que deve acontecer |
  |---|---|
  | Abrir o detalhe de uma despesa com local por localização atual e tocar no local | O Google Maps abre com um pino no ponto |
  | Abrir o detalhe de uma despesa com local digitado | O texto do local, sem ícone de abrir e sem reação ao toque |
  | Abrir o detalhe de uma despesa sem local | Nenhuma linha "Local" |
  | Desabilitar o Maps e tocar no local | A mensagem de app ausente, sem fechar o app |

  ```shell
  "$ADB" shell pm disable-user --user 0 com.google.android.apps.maps
  "$ADB" shell pm enable com.google.android.apps.maps       # ao fim
  ```

  Para "endereço e coordenadas continuam corretos após editar", salve uma despesa com local por
  localização atual, edite só o valor, salve e confira duas coisas: o detalhe ainda abre o mesmo
  ponto no mapa, e uma cópia do banco (`oncheck.db`, `-wal` e `-shm`, com o app parado) tem as três
  colunas do local iguais às de antes.

- **Não fazer:** mapa dentro do app; escolher o ponto no mapa (`feat/gps-localizacao-mapa`, backlog);
  chave do Google Maps; mostrar o local na lista, no histórico ou no CSV.
- **Ponto de verificação:** é a última tarefa. Rode a verificação final do branch.

### Verificação final do branch

`./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck :app:lintDebug`. O `lintDebug` está
aqui porque o CI o roda e porque esta entrega usa APIs guardadas por versão.

Antes do primeiro `install` no emulador, guarde fora do repositório uma cópia de `databases/`
(`oncheck.db`, `-wal` e `-shm`, com o app parado, por `run-as com.oncheck.app`), de `files/` e
`shared_prefs/` e do APK instalado. O banco do emulador está na versão 6 e este build o leva à 7:
um build de banco 6 não abre banco 7. Ao terminar, deixe o APK do branch instalado.

## 5. Fora do escopo

- Escolher o ponto no mapa e ver despesas por perto: `feat/gps-localizacao-mapa` (backlog; exige
  chave do Google Maps).
- Buscar despesas pelo local: `feat/busca-e-filtros` (M3.10). Exportar o local: `feat/exportar-csv`
  (M3.13).
- Botão para abrir as configurações do app na mensagem de permissão negada, e revisar as
  justificativas de câmera e notificação: `feat/onboarding` (M8.5).
- Permissão precisa (`ACCESS_FINE_LOCATION`) e localização em segundo plano.
- Preencher o local a partir do recibo: não há issue.
- O local na lista, no histórico e no dashboard.
- As colunas do local no schema remoto do Supabase: entram quando `feat/contas/schema-remoto`
  (M4.3) for escrito. Vale lembrar no PR.
- Teste em API 26 e 27: é da pessoa. O ramo antigo de `LocationManager` e do `Geocoder` só é
  exercitado lá.

## 6. Pegadinhas

- **API que muda com a versão.** `Geocoder` com listener é da API 33; `getCurrentLocation` é da 30;
  `FUSED_PROVIDER` é da 31. Sem a guarda de versão, o lint `NewApi` barra o build. Em cada ramo
  antigo a API certa é a deprecada no SDK novo.
- **O ramo antigo não roda no emulador** (API 37). Exercite-o invertendo a guarda de versão num
  build sem commit, como na M0.11, e descarte com `git checkout -- <arquivo>`. Foi assim que a M0.11
  apareceu: o trecho de API 26 e 27 parecia certo e falhava para qualquer entrada.
- **`requestSingleUpdate` não devolve nulo.** Se o provedor não consegue, fica esperando: o limite de
  15 s é o que transforma isso em `LOCATION_TIMEOUT`. No ramo novo, o sistema também devolve nulo,
  quando desiste do pedido; os outros provedores seguem esperando.
- **Permissão só aproximada limita a frequência.** Para um app sem `ACCESS_FINE_LOCATION`, o Android
  reescreve todo pedido de posição como de baixo consumo, com intervalo mínimo de 10 minutos
  (`MIN_COARSE_INTERVAL_MS` em `LocationProviderManager`), e não aciona um provedor que já tem uma
  posição em cache há menos de 10 minutos. Por isso "Usar localização atual" obtém uma posição nova
  quando o aparelho está há um tempo sem calcular uma, e pode terminar em `LOCATION_TIMEOUT` se uma
  foi calculada há poucos minutos e nenhum app pede localização nesse intervalo. Pedir alta precisão
  não muda isso: o sistema troca a qualidade do pedido.
- **O `Geocoder` do emulador** depende da rede e do serviço do Google. Se ele não responder, diga no
  PR e deixe a conferência no celular real como pendência.
- **`adb emu geo fix` recebe longitude antes da latitude.**
- **Números na URI `geo:`.** `String.format` sem locale usa vírgula em pt-BR, e `Double.toString`
  pode sair em notação científica. Use `Locale.US`.
- **Intent implícita sem app** lança `ActivityNotFoundException`, e só `startActivity` sabe. O
  `resolveActivity` devolve nulo para qualquer app se o manifest não tiver `<queries>`.
- **O banco do emulador é dado da pessoa.** Ele está na versão 6 com despesas de teste; o build
  deste branch o migra para a 7 na primeira abertura. Guarde a cópia antes e diga no PR se migrou.
- **Permissão no emulador.** Negar duas vezes faz o Android parar de mostrar o diálogo. Para
  repetir o fluxo do começo, use `pm clear-permission-flags`.
- **Rotação no emulador.** O aparelho está com `accelerometer_rotation 0` e `user_rotation 0`; gire
  com `settings put system user_rotation 1` e volte a 0.
- **As duas telas usam o mesmo `ExpenseForm`.** Parâmetro novo nele precisa de valor padrão, e as
  duas telas precisam repassar o estado e os eventos, senão a edição fica sem o local.
- **`ExpenseFormValidator` não pode importar `android.*` nem Compose**, senão o teste deixa de ser
  teste unitário simples. Por isso a URI é `String` e a codificação do rótulo usa `URLEncoder`.
- **ktlint** quebra cadeias de quatro chamadas ou mais (`chain-method-continuation`); use variável
  intermediária. Ele também reindenta raw strings.
- **`connectedDebugAndroidTest` desinstala o app** e leva o banco junto. Este branch não precisa
  dele.
- **Lint `MissingPermission`.** O lint não atravessa métodos para achar a checagem de permissão:
  declare `@RequiresPermission` nos métodos privados que chamam o `LocationManager` e confira a
  permissão no método que os chama, senão o `lintDebug` do CI falha.
- **Robolectric.** `ShadowLocationManager` só tem os provedores `gps`, `passive` e `network` (não
  tem o fused), `setLocationEnabled(false)` desliga os três, e posição simulada não chega ao
  `getCurrentLocation`: o caminho com posição fica para o emulador. `ShadowGeocoder` tem
  `setIsPresent`, `setFromLocation` e `setErrorMessage`. Confirmar no fonte do shadow se ele cobre
  a busca por nome e o listener da API 33 antes de prometer esses testes.

## 7. Commits sugeridos

```text
docs(spec): localizacao na despesa                                        refs #140
feat(despesas): pedir permissao de localizacao em contexto                refs #140
feat(despesas): modelo e persistencia do local da despesa                 refs #141
feat(despesas): preencher o local com a localizacao atual                 refs #141
feat(despesas): buscar endereco e limpar o local                          refs #142
feat(detalhe): mostrar o local e abrir no app de mapas                    refs #143
docs(avaliacao): casos do local na despesa                                refs #143
```

## 8. Para a pessoa revisar

- Abra o app e entre em "Adicionar manualmente": nenhum pedido de localização. Toque em "Usar
  localização atual": a explicação do OnCheck vem antes do diálogo do sistema.
- Negue a permissão e salve a despesa: tem que dar. Conceda e toque de novo: o campo Local recebe o
  endereço de onde o aparelho está.
- Toque em "Buscar endereço" com a permissão negada: a busca funciona do mesmo jeito.
- Salve uma despesa com local, abra o detalhe e toque no local: o app de mapas abre no ponto.
- Onde um erro passaria despercebido: corrigir à mão o endereço preenchido e esperar que o mapa
  abra no lugar novo. As coordenadas só valem para o endereço que o app resolveu; após editar o
  texto, o local abre como texto, sem mapa.
- Segundo ponto cego: um build deste branch aberto uma vez já migrou o banco do emulador. Guardo a
  cópia de antes e digo no PR.
