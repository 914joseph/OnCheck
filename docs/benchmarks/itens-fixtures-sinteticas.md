# Extração de itens nas seis fixtures sintéticas

- **Modelo avaliado:** `gemini-3.5-flash-lite` (Firebase AI Logic — `GenerativeBackend.googleAI()`)
- **OCR local:** ML Kit Text Recognition (`com.google.mlkit:text-recognition:16.0.1`)
- **Modo de extração:** `IMAGE_AND_TEXT` (imagem + texto do OCR), o mesmo usado pelo teste
  `ReceiptItemsFixtureTest`; o padrão de produção continua `IMAGE_ONLY`, conforme o ADR 0002.
- **Data da medição:** 2026-12-04
- **Ambiente:** emulador `Medium_Phone_API_37.0` (API 37), build depurável (`app-debug`),
  Google Play Services instalado e `generativelanguage.googleapis.com` acessível.
- **Comando:**

  ```shell
  ./gradlew :app:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=com.oncheck.app.data.remote.ReceiptItemsFixtureTest \
    -Pandroid.testInstrumentationRunnerArguments.aiFixtures=true
  ```

## 1. Resultado geral

**Nenhuma das seis fixtures chegou a ser extraída pela IA.** O OCR local reconheceu texto em
todas as imagens, mas a chamada ao Firebase AI Logic foi recusada antes de o modelo responder,
com o mesmo erro em todas as imagens:

```text
falha na análise: Firebase App Check token is invalid.
```

O logcat confirma que o provedor de App Check de debug está ativo e que o token do emulador não
está registrado no projeto Firebase:

```text
W FirebaseAppCheck: Debug token was rejected by server. Register it with:
  firebase appcheck:debugtokens:create <token> --project <projeto> --app <app>
```

O token de debug não é reproduzível e não entra no repositório. Sem registrá-lo no console do
Firebase, a verificação real fica bloqueada; o teste de instrumentação falha no fim com o
relatório acumulado, como esperado.

## 2. Resultado por fixture

As colunas "esperado" vêm de `app/src/androidTest/assets/receipts/gabarito.json`. A coluna
"lido" ficaria com os campos retornados pela IA; como a chamada foi recusada, não houve resposta
para comparar.

| Fixture | Esperado (estabelecimento · total · data · categoria) | Itens esperados | OCR local | IA | Resultado |
|---|---|---|---|---|---|
| `alimentacao.png` | PADARIA PAO QUENTE LTDA · R$ 43,50 · 2026-11-15 · Alimentação | 3 itens | 369 caracteres | sem resposta: App Check recusou o token | falhou (bloqueado antes da extração) |
| `transporte.png` | POSTO AVENIDA CENTRAL · R$ 175,00 · 2026-11-18 · Transporte | 2 itens | 333 caracteres | sem resposta: App Check recusou o token | falhou (bloqueado antes da extração) |
| `lazer.png` | CINEMA ESTRELA SUL · R$ 94,00 · 2026-11-20 · Lazer | 2 itens | 317 caracteres | sem resposta: App Check recusou o token | falhou (bloqueado antes da extração) |
| `saude.png` | DROGARIA VIDA PLENA · R$ 86,80 · 2026-11-21 · Saúde | 3 itens | 374 caracteres | sem resposta: App Check recusou o token | falhou (bloqueado antes da extração) |
| `casa.png` | FERRAGENS CASA NOVA · R$ 119,60 · 2026-11-23 · Casa | 3 itens | 380 caracteres | sem resposta: App Check recusou o token | falhou (bloqueado antes da extração) |
| `outros.png` | PAPELARIA HORIZONTE · R$ 63,00 · 2026-11-25 · Outros | 2 itens | 324 caracteres | sem resposta: App Check recusou o token | falhou (bloqueado antes da extração) |

### Itens do gabarito

| Fixture | Item | Quantidade | Valor unitário | Subtotal |
|---|---|---|---|---|
| `alimentacao.png` | PAO FRANCES | 6 | R$ 1,25 | R$ 7,50 |
| `alimentacao.png` | CAFE COADO GRANDE | 2 | R$ 7,00 | R$ 14,00 |
| `alimentacao.png` | QUEIJO MINAS FRESCAL | 1 | R$ 22,00 | R$ 22,00 |
| `transporte.png` | GASOLINA COMUM | 25 | R$ 5,80 | R$ 145,00 |
| `transporte.png` | ADITIVO FLEX 200ML | 1 | R$ 30,00 | R$ 30,00 |
| `lazer.png` | INGRESSO INTEIRA 2D | 2 | R$ 32,00 | R$ 64,00 |
| `lazer.png` | COMBO PIPOCA GRANDE | 1 | R$ 30,00 | R$ 30,00 |
| `saude.png` | DIPIRONA 500MG 10CP | 2 | R$ 12,90 | R$ 25,80 |
| `saude.png` | VITAMINA C 1G 30CP | 1 | R$ 36,00 | R$ 36,00 |
| `saude.png` | PROTETOR SOLAR FPS50 | 1 | R$ 25,00 | R$ 25,00 |
| `casa.png` | LAMPADA LED 9W | 4 | R$ 14,90 | R$ 59,60 |
| `casa.png` | EXTENSAO ELETRICA 5M | 1 | R$ 42,00 | R$ 42,00 |
| `casa.png` | FITA ISOLANTE 20M | 2 | R$ 9,00 | R$ 18,00 |
| `outros.png` | CADERNO UNIVERSITARIO | 2 | R$ 21,50 | R$ 43,00 |
| `outros.png` | CANETA ESFEROGRAFICA | 5 | R$ 4,00 | R$ 20,00 |

Nas seis fixtures a soma dos itens do gabarito é igual ao total da nota. O teste **não** usa essa
igualdade como requisito: ele compara cada item com o gabarito e mantém o total da nota
independente da soma dos itens.

## 3. O que já foi verificado sem a chamada real

- O parser aceita itens válidos, descarta item inválido sozinho e preserva os campos gerais em
  lista ausente, nula, vazia, de tipo errado ou com um item ruim entre válidos
  (`ReceiptJsonParserTest`).
- O prompt e o schema pedem `name`, `quantity` e `unitPrice` em reais, aceitam quantidade
  fracionária e proíbem inventar itens (`GeminiReceiptAnalyzerPromptTest`).
- A revisão abre com os itens no mesmo formulário editável do cadastro manual, e a soma é apenas
  referência (`ReviewExpenseViewModel`, `ExpenseForm`).
- No emulador, o fluxo manual foi exercitado: adicionar dois itens (um com quantidade `1,5`),
  editar a quantidade, remover um item, salvar, reabrir e confirmar a persistência. As capturas
  estão em `capturas/feat-ia-itens-da-nota/` (pasta local, fora do Git).

## 4. Pendência para concluir a verificação real

1. Registrar o token de debug exibido no logcat no Firebase App Check do projeto (o valor muda a
   cada instalação e não deve ser commitado).
2. Rodar novamente o comando acima no emulador com Play Services e internet.
3. Substituir a tabela da seção 2 pelos campos e itens realmente lidos e registrar aqui o
   resultado de cada fixture.

Enquanto o token não for registrado, a chamada real e a comparação com o gabarito continuam
**não verificadas**. Nenhum resultado foi inventado ou simulado neste relatório.
