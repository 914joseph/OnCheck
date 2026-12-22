# Roadmap do OnCheck

**Versão:** 1.9 · **Data:** 18/12/2026
**Objetivo:** levar o OnCheck (leitura de recibos com IA + controle de despesas) até um app
completo para a inscrição na VibeDroid, construído em **branch → PR → issues** por feature, e
entregue com **repositório público, releases de APK assinado e um roteiro que permita aos
avaliadores testar todas as features nos próprios celulares**.

> **Histórico:** a 1.9 registra os eventos (seção 2.6 e M9): ocasião pessoal ou da família,
> com edições, etapas, teto, meta e o limite mensal por categoria. A 1.8 registra a rolagem da
> tela de edição da despesa (M0.24), bug que apareceu
> na verificação da M3.16. A 1.7 registra os itens no detalhe da despesa (M3.16), lacuna que
> apareceu no teste dos itens da nota. A 1.6 audita as tarefas do roadmap contra as issues do
> GitHub, cria o backlog completo de M3 a M8, registra os itens da nota (M2.25 e M2.26), renumera a
> comparação de modelos LLM para M2.27 e acrescenta a seleção múltipla de despesas (M3.15).
> A 1.5 registra o requisito de entrega para avaliadores: repositório público no fim, APK
> assinado em GitHub Releases, IA funcionando fora da Play Store e backend de avaliação
> disponível (seção 2.5 e M8). A 1.4 detalhou o histórico de despesas, a lixeira sincronizada e
> os fluxos de navegação e família. A 1.3 restringiu os agentes a GitHub Copilot e ZCode, com
> verificação em emulador feita pelo ZCode, e registrou que o Copilot não cria issues e nomeia
> os próprios branches com o prefixo `copilot/`. A 1.2 adaptou o plano para o desenvolvimento ser
> feito por agentes de IA: um branch inicial com as instruções para agentes, specs de M0 a M2, a
> correção do scanner separada em branch próprio e o benchmark depois do pipeline. A 1.1 definiu
> o backend como Supabase (seção 2.2). A 1.0 era a proposta inicial, com NeonDB como hipótese.

> Não há informação pública indexada sobre os critérios de avaliação da VibeDroid. Este plano
> segue o que costuma ser avaliado em seleções Android: histórico de commits legível, PRs
> pequenos com issue vinculada, testes, CI e README com demo. Além disso, a 1.5 fixa o que é
> verificável por qualquer avaliador: um APK que instala e abre, sem clone nem build, e um guia
> com um caso de teste para cada feature entregue. Se você tiver o edital, vale conferir os
> critérios contra este documento.

## Como ler

| Termo | Significado |
|---|---|
| **Fase (M0–M9)** | Agrupamento de trabalho. Vira um *milestone* no GitHub. |
| **Branch** | Uma feature pequena e revisável. Vira um PR para `main`. |
| **Issue (`M2.3`)** | Uma tarefa com critérios de aceitação. Os códigos são referências deste documento; no GitHub passam a ser `#n`. |
| **Spec** | O detalhamento de um branch para o agente que vai executá-lo: arquivos, passos, critérios de aceitação e verificação. Fica em `docs/specs/<fase>/<branch>.md`. |
| **Épico** | Issue-mãe com o checklist das issues de um grupo. Não tem branch próprio; as sub-features são os branches `feat/<épico>/<sub-feature>`. |
| **P0 / P1 / P2** | P0 indispensável · P1 alto impacto · P2 diferencial. |
| **P / M / G** | Tamanho relativo do branch (pequeno / médio / grande). Não é estimativa de prazo. |

Os branches estão listados em ordem de execução dentro de cada fase. Se o prazo apertar,
corte de baixo para cima dentro de cada fase (os P2 primeiro).

**Quem executa é um agente de IA.** As regras que valem para todo agente estão em `AGENTS.md`.
Os branches de M0 a M2, `feat/dashboard-home`, `feat/detalhe-despesa-itens` e
`feat/gps-localizacao` de M3 e os branches de entrega de M8 (M8.11 em diante) têm spec em
`docs/specs/<fase>/<branch>.md`, com as `/` do nome do branch trocadas por `-`. O processo para
despachar trabalho, revisar e manter as instruções está em `docs/FLUXO-DE-TRABALHO.md`. Os demais
branches de M3 em diante ganham spec na véspera de começar.

---

## 1. Onde estamos hoje

Base: commit `b951a93` (`main`), retrato de quando o M0 começou.

**Atualização em 2026-12-04.** As issues de M0, M1 e M2 estão fechadas e os branches
correspondentes estão na `main`, incluindo a foto do recibo e a revisão inteligente. M3 começou:
o dashboard (M3.1 a M3.5) entrou pela PR #139. M4 ainda não começou. O retrato de 29/11 abaixo
fica como histórico do início do M0; onde ele disser que algo não funciona, vale o estado atual
da `main` e o CI.

**Atualização em 2026-12-05.** Os itens da nota (M2.25 e M2.26) estão na `main` pelo PR #233. O
teste dessa entrega mostrou que os itens salvos não aparecem no detalhe da despesa; M3.16
(`feat/detalhe-despesa-itens`) entrou no roadmap para mostrá-los lá, na issue #234. A verificação
da M3.16 achou também que a tela de edição não rola e os botões somem com vários itens; M0.24
(`fix/editar-despesa-rolagem`) corrige isso, na issue #236.

**Atualização em 2026-11-29.** Já estão na `main` os branches `docs/instrucoes-para-agentes` e
`chore/upgrade-toolchain`, o que resolve as lacunas 7 e 8, e o `.idea/` saiu do index (lacuna 6).
`feat/categorias-personalizadas` está no PR #66, com as categorias commitadas. Escanear uma nota
**não funciona hoje**: o scanner da `main` não abre imagem na API 37
(`fix/scanner-decodificacao-de-imagem`) e o `gemini-2.5-flash` responde 404 para chave nova
(`fix/ia/modelo-do-gemini`).

**O que já funciona**

- Fluxo completo Home → Escanear (CameraX ou galeria) → Gemini → Revisão → salvar no Room.
  Funcionava com o scanner corrigido, que ainda não está na `main`; ver a atualização abaixo.
- MVVM + Hilt + Navigation Compose + Material 3; Room v2 com `expenses` e `categories`.
- Categorias padrão e personalizadas (criar, excluir com realocação; só as criadas pelo usuário são
  renomeáveis). Commitadas no PR #66.

**Lacunas encontradas no código** (motivam M0 e M1)

1. Sem CRUD de despesa: `ExpenseDao` só tem `observeAll` e `insert`. Não dá para editar,
   excluir nem cadastrar sem escanear.
2. Sem diretório `res/`: nenhum `strings.xml`, tema próprio ou ícone. O manifest usa
   `android:label="OnCheck"` e `Theme.Material.Light.NoActionBar`, então o app é sempre claro.
3. IA frágil: JSON lido à mão com `org.json`; o prompt só conhece as 6 categorias padrão, então
   uma despesa em categoria personalizada cai sempre em "Outros"; a configuração de acesso à IA
   era compilada no APK via `BuildConfig`; o SDK `generativeai` está descontinuado.
4. Modelo de dados não pronto para nuvem: `id` por autoincremento local, `amount: Double`, sem
   `ownerId`, `updatedAt` ou `deletedAt`.
5. Sem CI, sem templates de PR/issue e schemas do Room não exportados (`exportSchema = false`),
   o que impede testar migrations.
6. `.idea/` inteiro está no index (13 arquivos) e não deveria ser versionado. Além disso, o
   working tree mistura quatro mudanças sem commit: o upgrade da toolchain, as categorias, uma
   correção de decodificação de imagem no scanner e a própria `.idea/`. Cada uma vai para um
   branch separado em M0.
7. README defasado: cita AGP 9.3.1 e JDK 17. O working tree tem AGP 9.5.3, Gradle 9.6.0,
   `compileSdk` 37 e critério de daemon JVM para JDK 25 (`gradle/gradle-daemon-jvm.properties`).
8. Nada no repositório orienta um agente de IA: sem `AGENTS.md`, sem spec por branch. E, no
   terminal desta máquina, `java` não está no PATH, o que impede um agente de compilar e testar
   sem saber onde está o JDK.

---

## 2. Três decisões antes de codar

### 2.1 IA: Gemini direto × OCR + LLM

| Critério | A — Gemini direto (atual) | B — OCR local + LLM | Híbrido (recomendado) |
|---|---|---|---|
| Nota amassada, escura ou torta | Melhor: o modelo vê layout, negrito e posição do "TOTAL" | Pior: se o OCR errar, o LLM formata texto corrompido ou devolve um valor plausível inventado | Igual a A, a imagem continua indo para o modelo |
| Auditoria do que foi lido | Caixa-preta | Texto bruto visível | Texto bruto visível e validação cruzada |
| Sem internet | Não funciona | OCR sim, LLM não | OCR + parser heurístico, com aviso |
| Custo por nota | Imagem + texto | Só texto | Imagem + texto (próximo de A) |
| Privacidade | A imagem sai do aparelho | Só o texto sai | A imagem sai (dá para ter um modo "só texto") |
| Complexidade | Baixa, já pronta | Média | Média-alta |

**Recomendação: híbrido, construído por cima do que já existe.**

```text
Imagem ─► OCR no aparelho (ML Kit) ─► texto bruto + blocos
                                        │
                 com internet          │            sem internet
                       ▼               │                 ▼
        Gemini (imagem + texto, JSON Schema)     Parser heurístico
                       │               │            (moeda, data, "TOTAL")
                       └──────► Validador local ◄──┘
                          (valor e data batem com o texto do OCR?)
                                        │
                                        ▼
                 dados + confiança por campo ─► tela de revisão
```

- **Por que não só A:** a abordagem atual não tem como conferir o que o modelo leu, não funciona
  offline e manda a imagem para fora em qualquer situação.
- **Por que não só B:** em nota amassada o OCR é o elo fraco. Sem a imagem, o modelo perde o
  contexto que ajuda a decidir qual número é o total.
- **O que o híbrido ganha:** verificação independente do valor (o total precisa aparecer no
  texto do OCR), fallback offline, e o "texto lido" exibido ao usuário na revisão.

**Validar com dados antes de fechar o desenho.** O spike `spike/benchmark-extracao` (M2.15 a
M2.17) roda 20 a 30 notas reais nos três modos e mede acerto por campo e latência. Ele só roda
depois de `feat/ia/pipeline-hibrido`, que é quem implementa os três modos. Enviar imagem e texto
juntos ao modelo é uma hipótese: se o híbrido não ganhar de A, o OCR fica só como validação e
fallback offline.

Melhorias que valem em qualquer abordagem:

- Parse tipado e tolerante com `kotlinx.serialization` (`feat/ia/saida-estruturada`) e saída
  garantida por JSON Schema (`feat/ia/migracao-firebase-ai`).
- Prompt dinâmico com as categorias do usuário (`feat/ia/saida-estruturada`).
- Confiança por campo, para destacar o que precisa de atenção na revisão.

### 2.2 Contas: qual backend usar

O banco não era requisito, então comparei as quatro opções pelo que o projeto precisa: contas
com e-mail e Google, um modelo relacional para a família, fotos de recibo na nuvem,
sincronização incremental com o Room e um plano gratuito sem cartão de crédito.

| Necessidade | Firebase | Supabase | NeonDB | MongoDB |
|---|---|---|---|---|
| E-mail e senha + login nativo com Google | Sim, SDK oficial | Sim, SDK Kotlin com Credential Manager | Parcial, sem SDK Kotlin | Só com backend próprio |
| Modelo relacional para a família | Fraco: Firestore é orientado a documentos | Sim: Postgres | Sim: Postgres | Fraco |
| Autorização declarativa | Security Rules | RLS em SQL | RLS | Só com backend próprio |
| Sync incremental com o Room | Ruim: o SDK tem o próprio cache offline, que duplica o Room | Bom: filtro por `updated_at` com RLS | Bom | Só com backend próprio |
| Fotos na nuvem | **Só no plano Blaze, com cartão** | Sim, 1 GB incluso | Não verificado | Só com backend próprio |
| Lógica no servidor | **Só no plano Blaze, com cartão** | Edge Functions incluso | Não verificado | Só com backend próprio |
| Enviar push | FCM grátis; o envio exige Functions (Blaze) | FCM grátis; o envio por Edge Function | Só com backend próprio | Só com backend próprio |
| SDK Android | Oficial | Da comunidade, em transição para oficial | Não existe, só HTTP | SDK mobile descontinuado |
| Pausa por inatividade | Nenhuma documentada | Sim, após 7 dias | Não verificado | Não verificado |

**Decisão: Supabase para dados, contas, fotos e tempo real.**

1. **O modelo da família é relacional.** Soma das cotas igual ao total, um ciclo por
   competência, permissão por membro: isso é chave estrangeira, restrição e transação, que o
   Postgres dá de fábrica. No Firestore vira código no cliente ou Cloud Function.
2. **Fotos e lógica no servidor custam cartão no Firebase.** O Cloud Storage passou a exigir o
   plano Blaze em outubro de 2025 e o Cloud Functions sempre exigiu. O projeto depende dos dois
   (comprovantes da família, geração de ciclos recorrentes). O Supabase inclui os dois no plano
   gratuito, sem cartão.
3. **A sincronização com o Room fica simples.** Uma consulta por tabela com `updated_at` maior
   que a da última sincronização, e o RLS já restringe o resultado ao que o usuário pode ver,
   incluindo os dados da família.
4. **O SDK Kotlin cobre o projeto.** Módulos de Auth, PostgREST, Storage, Realtime e Functions;
   `minSdk` 26, igual ao do app; login com Google por token nativo
   (`supabase.auth.signInWith(IDToken)`).

```text
App Android ──► SDK Kotlin (Auth · PostgREST · Storage · Realtime) ──► Supabase (Postgres + RLS)
      │
      ├──► Firebase AI Logic ──► Gemini   (sem a chave no APK)
      └──► FCM                     (push da família, fase 3)
```

**O Firebase fica em dois papéis**, porque são produtos do Google que não exigem cartão:

- **Gemini sem chave no APK:** Firebase AI Logic, no free tier do Gemini Developer API.
- **Push da família:** FCM, quando a fase 3 da família chegar.

**Riscos e como o plano trata cada um:**

| Risco | Mitigação |
|---|---|
| O projeto gratuito pausa após 7 dias sem atividade | Action periódica que faz ping no projeto (M4.6), diária durante a janela de avaliação, e restauração pelo painel antes da entrega. Pausado ou não, o app é offline-first e continua utilizável com os dados locais. |
| Limite de 2 e-mails por hora com o provedor embutido (confirmação de e-mail, redefinição de senha) | Desligar a confirmação de e-mail para a demo ou configurar SMTP próprio (M4.16). |
| O SDK Kotlin é da comunidade | O app não fala com ele diretamente: passa por interfaces próprias, com fakes nos testes (M4.7). O repositório anunciou a transição para oficial; os nomes de pacote podem mudar nesse processo. |
| Duas plataformas para configurar | O Firebase fica reduzido ao `google-services.json` e a uma dependência. |

Para o Firebase não encontrei política de pausa documentada, mas os termos reservam à empresa o
direito de agir sobre projetos inativos no plano gratuito (não verifiquei o prazo). Em nenhum
dos dois conte com o backend no ar como garantia: a defesa é o app ser offline-first.

A prova de conceito descartável `spike/contas-prova-de-conceito` validou o caminho inteiro antes
de qualquer branch do épico. O resultado está no [ADR 0001](adr/0001-backend-supabase.md), com os
números e comandos no [relatório do spike](spikes/contas-supabase.md).

**Por que os outros ficaram de fora.** O Atlas Device SDK do MongoDB, que sincronizava o banco
com o app, foi descontinuado em setembro de 2024 e removido em 30 de setembro de 2025; sobraria
escrever um backend próprio. O NeonDB tem Postgres e um Data API com RLS, mas não tem SDK
Kotlin, não tem armazenamento de fotos confirmado na documentação consultada, e o Realtime
depende de um backend próprio para autorizar as leituras.

### 2.3 Família: opinião e modelo proposto

**Opinião.** É a feature mais ambiciosa do projeto e o maior diferencial: "escanear a nota e
dividir com quem divide a casa com você" conecta os dois pilares do app. A tela de revisão deve
ter um botão **"Dividir com a família"** já com o total extraído pela IA. Em troca, é também o
épico de maior risco, porque junta vários usuários, sincronização, permissões e notificações.
Por isso o plano divide em três fases de entrega.

**Ajustes que sugiro no formato atual:**

1. **Separar três dimensões independentes**, em vez de dois modos fechados. Elas se combinam e
   evitam explosão de casos:
   - *Recorrência:* única ou mensal.
   - *Quem registra o pagamento:* um paga por todos, ou cada um registra a sua parte.
   - *Quem pode registrar* (só quando é recorrente e "um paga por todos"): só o criador, todos
     os membros, ou membros específicos.
2. **Renomear "Rodízio".** Como descrito, não há rotação: uma pessoa registra para todos.
   Sugiro "Um paga por todos" e "Cada um paga a sua". Se a ideia for o pagador mudar a cada
   período (rodízio de verdade), isso é um quarto ajuste e combina bem com despesas
   recorrentes. Ficou como P2 em `feat/familia/pagador-rotativo`.
3. **Criar o conceito de ciclo para despesas recorrentes.** O prazo e o status pertencem ao
   ciclo (competência), não à despesa. "Aluguel" é a despesa; "aluguel de dezembro" é o ciclo
   que vence no dia 10. Toda despesa tem ao menos um ciclo, o que deixa prazo e notificação
   iguais nos dois modos.

```mermaid
erDiagram
    family ||--o{ family_member : tem
    family ||--o{ family_invite : emite
    family ||--o{ shared_expense : possui
    shared_expense ||--o{ shared_expense_cycle : gera
    shared_expense_cycle ||--o{ share : divide
    shared_expense_cycle ||--o{ payment : recebe
```

| Entidade | Papel |
|---|---|
| `family` | Nome, foto, criador. Um usuário pode estar em várias famílias. |
| `family_member` | Usuário + papel (`DONO`, `ADMIN`, `MEMBRO`) + situação. |
| `family_invite` | Código com expiração. |
| `shared_expense` | Título, valor, recorrência, modo de registro, permissões, forma de divisão. |
| `shared_expense_cycle` | Competência, prazo e status (`ABERTA`, `ATRASADA`, `PAGA`). |
| `share` | A cota de cada membro no ciclo e sua situação. |
| `payment` | Quem pagou, quanto, quando e o comprovante. |

**Os dois fluxos nesse modelo:**

- *Um paga por todos:* um membro registra o pagamento. O app divide em cotas (igual por
  padrão, com ajuste) e avisa os demais ("sua parte: R$ X, vence em DD/MM").
- *Cada um paga a sua:* o criador define valor por pessoa e prazo. Cada membro anexa a
  foto ou nota do pagamento e o app mostra "3 de 5 pagaram".

**Casos de borda a decidir em issue própria** (não deixar para a hora de codar): membro que sai
com cotas pendentes; membro que entra no meio de um ciclo; dois membros registrando o mesmo
ciclo offline; edição de pagamento já confirmado; exclusão sempre lógica, com histórico.

**Notificações "pelo dispositivo":** notificações locais resolvem prazos, porque o aparelho
conhece os vencimentos depois do sync. Eventos sociais (convite, pagamento de outro membro)
chegam pelo sync quando o app abre e abastecem o centro de notificações. Push via FCM fica
para a fase 3.

**Fases de entrega da família:**

| Fase | Entrega |
|---|---|
| 1 | Despesas únicas nos dois modos, divisão igual ou por valores, prazo, comprovantes, notificações locais |
| 2 | Recorrência com ciclos e permissões de registro |
| 3 | Push, saldos e acertos, confirmação de pagamento, pagador rotativo |

### 2.4 Notas rápidas sobre as demais ideias

| Ideia | Recomendação |
|---|---|
| GPS na despesa | Duas opções no cadastro: "usar localização atual" e "buscar endereço". `Geocoder` e intent `geo:` resolvem sem chave de API nem SDK de mapa. Escolher um ponto no mapa fica para uma v2. |
| Tela de configurações | Dentro do Perfil, com ícone de engrenagem. Tema (Sistema / Claro / Escuro) salvo em DataStore. |
| Splash screen | `core-splashscreen` com o logo. Depende do ícone. |
| Ícone | Adaptativo com camada monocromática (ícones temáticos). Depende de você enviar o logo. |
| Bottom navigation | Três abas (**Despesas**, **Família**, **Perfil**). O botão de **escanear** aparece só na aba Despesas (M1.19); nas outras cobre o conteúdo, inclusive o **Sair** do Perfil. Configurações dentro do Perfil. |
| Compartilhar por link | Precisa de conta e backend: link com token e validade, tela de visualização, "importar para minhas despesas". |
| Centro de notificações | Sino no canto superior direito, lista por tipo, "Limpar tudo". Foco no que pede ação (convites, prazos, atividade da família); confirmações das próprias ações ficam em Snackbar. |
| Dashboard | Total do mês, gráfico por categoria em Compose Canvas (sem biblioteca) e lista agrupada por dia, com navegação entre meses. |

### 2.5 Entrega para avaliadores: repositório público e APK

**Requisito.** O OnCheck é o projeto de avaliação de uma residência. No fim:

1. O repositório deixa de ser privado e passa a ser público.
2. Cada avaliador instala o app e testa as features no próprio celular Android.
3. Cada versão de avaliação é publicada como APK em GitHub Releases. O avaliador não clona, não
   abre o Android Studio e não configura Firebase nem Supabase.

Isso não é um passo de documentação no fim: muda o que cada branch precisa entregar. Toda
feature visível ao usuário precisa de um caso de teste em [`AVALIACAO.md`](AVALIACAO.md) e
precisa funcionar no APK de release, não só no build de debug do emulador.

A ordem é: fechar as features, liberar a IA no release, preparar a release assinada e o rascunho,
deixar o backend no ar, rodar a matriz e o smoke test, fechar o guia, publicar a release e só
então auditar e tornar o repositório público. A visibilidade não muda antes do último passo.

```text
main ──► tag v1.0.0 ──► CI ──► APK assinado + SHA-256 ──► rascunho testado em aparelho real
                                                              │
                                                              ▼
                      avaliador baixa ◄── GitHub Releases ◄── publicação manual
                           │
                           ▼
              instala ──► segue AVALIACAO.md ──► feedback
```

**O que precisa ser verdade no fim**

| Área | Condição de entrega |
|---|---|
| Repositório | Público, com README de avaliação, `LICENSE`, `SECURITY.md`, política de privacidade e templates de issue. Sem segredo, dado pessoal ou configuração privada no histórico. |
| Distribuição | Release assinada em GitHub Releases, com APK universal, checksum SHA-256, notas em português e link para o guia. Atualização por cima preserva os dados. |
| IA | A leitura com IA funciona no APK instalado fora da Play Store, com App Check enforced. Aparelho real com Google Play Services. Emulador não serve para validar IA. |
| Backend | Se contas/família forem entregues, o Supabase de avaliação fica no ar durante a janela, com RLS, dados fictícios, contas de demonstração e monitoramento. |
| Teste | Um roteiro por feature, com passos, resultado esperado e dados fictícios. Toda feature entregue tem caso de teste; toda limitação conhecida está escrita. |
| Privacidade | Política publicada, exclusão de conta/dados e explicação do que sai do aparelho (imagem/texto para o Google, dados para o Supabase). |
| Evidência | Matriz de aparelhos/versões Android testada, com data, modelo, API e resultado. |

**IA fora da Play Store.** O Firebase AI Logic exige App Check desde 2 de novembro de 2026. O
build de release atual não instala provedor de App Check, então um APK de release falharia nas
chamadas ao Gemini. O caminho escolhido é Play Integrity com o app registrado como distribuído
**exclusivamente fora da Google Play Store** (ver ADR 0003):

- `PLAY_RECOGNIZED` e `LICENSED` não exigidos;
- integridade do aparelho no nível `MEETS_DEVICE_INTEGRITY`;
- SHA-256 do certificado de release registrado no App Check;
- Play Integrity API vinculada ao mesmo projeto do Firebase no Google Play Console.

Isso exige uma conta de desenvolvedor no Google Play Console, mesmo sem publicar na loja, e um
keystore de release estável. Em aparelho sem Google Play Services, com root, custom ROM ou
emulador, o Play Integrity pode falhar; o app precisa continuar permitindo preenchimento manual
e oferecer o caminho offline quando houver texto de OCR. O guia do avaliador exige celular real.

**Backend de avaliação.** O plano do Supabase (seção 2.2) prevê pausa de projeto gratuito por
inatividade e limite de e-mails do provedor embutido. Para a janela de avaliação:

- projeto dedicado, separado de qualquer projeto pessoal;
- check de disponibilidade agendado, diário durante a janela, e restauração antes da entrega;
- cadastro de avaliador funcionando sem intervenção manual; se a confirmação de e-mail for um
  bloqueio, decidir entre SMTP próprio ou confirmação desativada com prazo e registro;
- dados fictícios e duas contas de demonstração para testar família;
- alertas de cota do Gemini e do Supabase;
- rotina de backup/restauração testada;
- chave de serviço só no servidor, nunca no APK ou no repositório.

Se M4/M6 forem cortados, a avaliação acontece em modo visitante e o guia registra a limitação.
Não se inventa uma feature de conta só para a demo.

**Documentos de entrega**

- [`AVALIACAO.md`](AVALIACAO.md): guia externo, requisitos, instalação e roteiro de teste.
- [`RELEASE.md`](RELEASE.md): runbook de assinatura, versionamento, workflow e publicação.
- [`REPOSITORIO-PUBLICO.md`](REPOSITORIO-PUBLICO.md): auditoria e checklist da virada pública.
- [`adr/0003-entrega-apk-avaliadores.md`](adr/0003-entrega-apk-avaliadores.md): decisão e
  alternativas.

**Riscos e mitigação**

| Risco | Mitigação |
|---|---|
| Conta do Google Play Console indisponível | Criar antes de M8; se não for possível, reabrir o ADR 0003 e avaliar proxy no Supabase. |
| Keystore de release perdido | Backup fora do repositório, duas cópias controladas, registro do SHA-256; nunca rotacionar no meio da avaliação. |
| Play Integrity recusa aparelho de avaliador | Exigir celular real com Play Services no guia; manter preenchimento manual e modo offline; testar em matriz de aparelhos. |
| Supabase pausado por inatividade | Check diário na janela, alerta e restauração antes da entrega; app offline-first continua útil. |
| Cota do Gemini esgotada | Alertas de orçamento, limite de uso e acompanhamento durante a avaliação. |
| Segredo ou dado pessoal no repositório público | Auditoria de histórico e de Actions antes da virada; rotação de qualquer segredo real; LGPD na política. |
| Emulador ou aparelho sem GMS não representa a avaliação | IA só é considerada testada em celular real; emulador fica para layout e fluxos sem IA. |

### 2.6 Eventos: ocasião, etapas, teto e meta

**Decisão.** Um evento é uma ocasião com começo e fim — formatura, viagem, churrasco — e não
uma segunda despesa. A nota continua sendo a prova do gasto. O evento agrupa notas e compara o
plano com o que aconteceu.

É um objeto só, com dois escopos:

- **Pessoal**, na aba Despesas. Funciona como visitante, offline e sem conta. Fica no aparelho.
- **Família**, na aba Família. Precisa de conta. Os membros veem o evento. A etapa usa a
  divisão que já existe na seção 2.3 ("um paga por todos" ou "cada um registra a sua"), sem um
  segundo livro-caixa.

Único ou recorrente. A série gera edições, no mesmo espírito do ciclo da família: "aluguel" é
a série e "aluguel de janeiro" é a edição. Encerrar uma edição congela os números. Se a série
continua, a próxima edição copia as etapas com as datas deslocadas e sem os recibos.

```mermaid
erDiagram
    event_series ||--o{ event_edition : gera
    event_edition ||--o{ event_stage : planeja
    event_edition ||--o{ event_limit : limita
    event_edition ||--o{ event_contribution : arrecada
    expense |o--o| event_link : pode_entrar
    event_link }o--|| event_edition : pertence
    event_link }o--o| event_stage : cobre
    family |o--o{ event_series : pode_possuir
```

| Entidade | Papel |
|---|---|
| `event_series` | Nome, escopo (`PESSOAL` ou `FAMILIA`), família opcional, recorrência (`UNICA`, `MENSAL` ou `ANUAL`). |
| `event_edition` | Intervalo e situação (`PLANEJANDO`, `EM_ANDAMENTO`, `ENCERRADO`, `CANCELADO`). Encerrada congela os números. Cancelada guarda o histórico. |
| `event_stage` | Nome, valor previsto em centavos, prazo e situação (`PLANEJADA`, `COM_NOTA`, `PAGA`). Na família, pode apontar para uma `shared_expense` já existente, sem copiar o valor. |
| `event_limit` | Teto ou meta, do evento inteiro ou de uma categoria dentro dele. Os dois tipos podem coexistir. |
| `event_link` | Liga uma despesa a no máximo uma edição e, se a pessoa quiser, a uma etapa. A nota entra inteira. |
| `event_contribution` | Aporte para a meta (foto ou valor). Não é despesa e não entra no total do mês. |

**Teto, meta e o mês.** Teto é quanto se pretende gastar. Meta é quanto se pretende arrecadar.
O limite mensal por categoria na Home é a mesma regra com outro escopo: o mês, não a ocasião.
Estourar avisa em português, mostra quanto passou e salva a nota mesmo assim. A despesa do mês
entra nesse limite uma vez, mesmo quando também está ligada a um evento.

**Etapas e a nota.** A etapa é o plano antes de existir o recibo. Na revisão, ao lado de
"Dividir com a família", a pessoa pode incluir a nota neste evento e, se quiser, nesta etapa.
Também dá para ligar ou desligar depois, no detalhe da despesa. Quando a nota entra, o valor
real substitui o previsto e a diferença aparece. Sem nota, a soma usa o previsto.

A despesa continua contando uma vez no mês, pela data dela. O evento é outra lente. Apagar o
evento, ou sair da família, só desfaz o vínculo: a despesa permanece. O comprovante de um
aporte usa o mesmo caminho da foto e da leitura, e conta só em "arrecadado".

**Fim da edição.** A tela mostra previsto, arrecadado e gasto. Na família, quem deve para quem
continua em `feat/familia/saldos-e-acertos`. O evento não cria uma segunda conta de acerto.

**Encerrado** não aceita nota nova. **Cancelado** guarda o histórico e também não aceita nota
nova.

**O que acompanha o núcleo:**

- Modelos prontos (churrasco, viagem, formatura e vaquinha) com etapas típicas, que a pessoa
  apaga antes de criar. Uma frase opcional sugere etapas. Nada é criado sem confirmação. Sem
  rede, os quatro modelos locais continuam disponíveis. É P2.
- O prazo da etapa usa o canal Prazos e a antecedência já salva em Lembretes (M5.6). Estouro
  de teto gera um aviso só, sem repetir todo dia. Canal desligado ou sem permissão não mostra
  nada no sistema; a central do app continua valendo.
- A foto de um recibo da família só aparece para os membros se a despesa foi incluída naquele
  evento. Evento pessoal não sincroniza para a família.

**Aluguel.** No pessoal, é um evento recorrente de uma etapa. Na família, a etapa aponta para
a despesa compartilhada que já existe.

**Fora da v1.** Repartir os itens de uma nota entre etapas, mapa e transformar o evento em
quadro de tarefas.

**Ordem e corte.** Os branches pessoais começam quando despesas e a central de notificações
estiverem na `main`. O escopo família espera os dois modos de despesa da família e o envio de
comprovantes (M6). M9 não bloqueia a release de M8. Se o prazo apertar, corte a fase de baixo
para cima: modelos, família, limite mensal, lembretes, recorrência e, por último, o núcleo
pessoal. Registre o corte nesta seção.

**Spec.** Cada branch ganha a spec em `docs/specs/M9/` na véspera da implementação, como manda
o fluxo de trabalho. Esta seção é a decisão; a spec não antecipa o código que ainda não existe.

---

## 3. Convenções de Git e GitHub

Resumo para pessoas. O que os agentes seguem está em `AGENTS.md`; se os dois divergirem, o
`AGENTS.md` vence e este resumo precisa ser corrigido.

**Branches:** `<tipo>/<nome>` em PT-BR, kebab-case. Tipos: `feat`, `fix`, `refactor`, `test`,
`chore`, `docs`, `ci`, `spike`. Sub-feature de épico: `feat/<épico>/<sub-feature>`.
O épico é uma issue, não um branch. Este é o nome que o ZCode usa. O Copilot cria o branch dele
com o prefixo `copilot/` e nome automático: nesse caso, o nome do roadmap vai no título do PR.

**Commits:** Conventional Commits, um passo lógico por commit, com o motivo no corpo.

```text
feat(ia): enviar categorias do usuário no prompt do Gemini

O modelo só conhecia as 6 categorias padrão, então uma despesa em uma
categoria personalizada caía sempre em "Outros".

Closes #42
```

**PRs:** um PR por branch, cobrindo todas as issues do branch. O título traz os códigos das
issues e o tema (igual ao título da issue, quando o branch tem uma só), com `Closes #n` de cada
uma. O corpo traz o quê, o porquê, como testar e o caminho das capturas de tela antes e depois
(em `capturas/<branch>/`, só no computador de desenvolvimento). Merge com *rebase and merge*
para manter o histórico linear. Meta: abaixo de ~600 linhas por PR.

**Issues:** título no imperativo, com Contexto, Escopo, Fora do escopo e Critérios de aceitação.
Épico é uma issue-mãe com o checklist das filhas.

**Labels** (cores e descrições na spec `chore/labels-e-milestones`): `tipo: feature`, `tipo: bug`,
`tipo: chore`, `tipo: refactor`, `tipo: teste`, `tipo: docs`, `tipo: spike` ·
`prioridade: alta`, `prioridade: baixa` · `agente` · `épico: ia`, `épico: contas`,
`épico: família`, `épico: notificações`, `épico: configurações`, `épico: eventos`,
`épico: entrega`.

**Regras de bolso:**

- `main` compila sempre. Nada de commit direto.
- Sub-feature entra na `main` assim que pronta, mesmo que a tela ainda não apareça para o
  usuário. Dados e repositório podem entrar antes da UI.
- Sub-branch empilhado só se um branch passar de ~800 linhas. Aí vira uma sequência de dois
  PRs, o segundo partindo do primeiro.
- Cada PR já vem com os testes daquela feature. Os branches de M8 fecham a cobertura do que
  ficar para trás.
- PRs pequenos e bem escritos valem mais que PRs em quantidade. Não divida por dividir.

---

## 4. Visão geral do roadmap

| Fase | Milestone | Branches |
|---|---|---|
| M0 | Fundação e organização | `docs/instrucoes-para-agentes` · `chore/upgrade-toolchain` · `feat/categorias-personalizadas` · `fix/scanner-decodificacao-de-imagem` · `fix/ia/modelo-do-gemini` · `chore/limpeza-repositorio` · `ci/github-actions` · `chore/labels-e-milestones` · `refactor/modelo-de-dados-sync` · `fix/editar-despesa-rolagem` |
| M1 | Estrutura do app | `feat/icone-adaptativo` · `feat/tema-material3` · `refactor/strings-recursos` · `feat/splash-screen` · `feat/navegacao-inferior` · `feat/cadastro-manual-despesa` · `feat/editar-excluir-despesa` · `feat/detalhe-despesa-voltar` · `fix/navegacao-botao-escanear` |
| M2 | IA de recibos (prioridade máxima) | `feat/ia/saida-estruturada` · `feat/ia/migracao-firebase-ai` · `feat/ia/ocr-ml-kit` · `feat/ia/pipeline-hibrido` · `spike/benchmark-extracao` · `feat/ia/revisao-inteligente` · `feat/ia/foto-do-recibo` · `feat/despesas/itens-da-nota` · `feat/ia/itens-da-nota` · `spike/ia/avaliar-modelos-llm` |
| M3 | Despesas e dashboard | `feat/dashboard-home` · `feat/selecao-multipla-despesas` · `feat/detalhe-despesa-itens` · `feat/gps-localizacao` · `feat/busca-e-filtros` · `feat/exportar-csv` |
| M4 | Contas, modo visitante e sincronização | `spike/contas-prova-de-conceito` · `feat/contas/schema-remoto` · `feat/contas/cliente-supabase` · `feat/contas/modo-visitante` · `feat/contas/cadastro-email-senha` · `feat/contas/login-google` · `feat/contas/perfil` · `feat/contas/gerenciar-conta` · `feat/contas/sincronizacao` · `feat/contas/migrar-dados-visitante` · `feat/contas/recuperar-senha` · `feat/contas/lixeira-despesas` · `fix/contas/nome-e-foto-google` · `fix/contas/cache-perfil` |
| M5 | Central de notificações | `feat/notificacoes/centro` · `feat/notificacoes/canais-e-permissoes` |
| M6 | Família | `feat/familia/modelo-de-dados` · `feat/familia/criar-gerenciar` · `feat/familia/convites` · `feat/familia/tela-familia` · `feat/familia/despesa-um-paga-por-todos` · `feat/familia/comprovantes-nuvem` · `feat/familia/despesa-cada-um-registra` · `feat/familia/prazos-notificacoes` · `feat/familia/recorrencia` |
| M7 | Compartilhamento e configurações | `feat/compartilhar-nota-link` · `feat/compartilhar-imagem` · `feat/configuracoes/tema` · `feat/configuracoes/tela` |
| M9 | Eventos | `feat/eventos/modelo` · `feat/eventos/tela` · `feat/eventos/etapas` · `feat/eventos/vincular-despesa` · `feat/eventos/tetos-e-metas` · `feat/eventos/recorrencia` · `feat/eventos/lembretes` · `feat/eventos/orcamento-mensal` · `feat/eventos/familia` · `feat/eventos/modelos` |
| M8 | Qualidade e release | `test/viewmodels-e-repositorios` · `test/ui-compose` · `feat/onboarding` · `feat/empty-states-polimento` · `feat/acessibilidade` · `feat/ia/app-check-producao` · `chore/release` · `chore/backend-avaliacao` · `test/dispositivos-e-versoes` · `docs/avaliacao` · `chore/repositorio-publico` |

**Épicos (issues-mãe):** IA de recibos (M2, #227), Contas e sincronização (M4, #228), Central de
notificações (M5, #229), Família (M6, #230), Configurações (M7, #231), Eventos (M9, #284) e
Entrega para avaliadores (M8, #114).

M9 não bloqueia a release. Os branches pessoais podem começar quando despesas e a central de
notificações estiverem na `main`. O escopo família espera M6. Se o prazo apertar, corte M9 de
baixo para cima, como na seção 2.6.

`feat/configuracoes/tema` pode ser puxado para logo após M1 se você quiser o seletor
claro/escuro mais cedo.

---

## 5. Detalhamento por branch

Formato de cada issue: o que fazer e, em *Aceita*, o critério de pronto.

Os branches de M0 a M2, `feat/dashboard-home`, `feat/detalhe-despesa-itens` e
`feat/gps-localizacao` de M3 e os branches de entrega de M8 (M8.11 em diante) têm spec em
`docs/specs/<fase>/<branch>.md`, com as `/` do nome do branch trocadas por `-`. A spec é a versão
detalhada destas issues para o agente: arquivos, passos, tabelas de casos de teste e comandos de
verificação. Os demais ganham spec na véspera.

### M0 — Fundação e organização

#### `docs/instrucoes-para-agentes` — Instruções para agentes
P0 · P · sem dependência · **o primeiro branch do projeto**

- M0.1 — Conferir `AGENTS.md` e as specs contra o código: cada caminho citado existe e os três
  comandos do `AGENTS.md` rodam no terminal.
- M0.2 — Commitar `AGENTS.md`, o arquivo que o Copilot lê (`.github/copilot-instructions.md`) e
  os templates de issue e PR. *Aceita:* o formulário "Tarefa para agente" e o template de PR
  aparecem no GitHub.
- M0.3 — Commitar `docs/` (roadmap, fluxo de trabalho, modelo de spec e as specs de M0 a M2) e
  linkar no README.

#### `chore/upgrade-toolchain` — Atualização da toolchain
P0 · P · depende de `docs/instrucoes-para-agentes`

- M0.4 — Commitar o que já está no working tree: AGP 9.3.1 → 9.5.3, Gradle 9.5.0 → 9.6.0,
  `compileSdk` 36 → 37 e o critério de JDK 25 para o daemon
  (`./gradlew updateDaemonJvm --jvm-version=25`). *Aceita:* `assembleDebug` e `testDebugUnitTest`
  passam; nenhuma mudança de feature vai junto.
- M0.5 — Atualizar o README (AGP 9.5.3, Gradle 9.6.0, JDK do daemon, `compileSdk` 37). *Aceita:*
  as versões do README batem com os arquivos Gradle.

#### `feat/categorias-personalizadas` — Categorias de despesas
P0 · M · depende de `chore/upgrade-toolchain`

- M0.6 — Dados: `CategoryEntity`, `CategoryDao`, `AppDatabase` v2 (`MIGRATION_1_2` e seed das 6
  padrão), `ExpenseEntity.categoryId`. *Aceita:* banco da v1 migra sem perder despesas;
  instalação nova já tem as categorias padrão.
- M0.7 — Regras em classe pura (`CategoryRules`): normalizar e validar rótulo, escolher a
  categoria de destino na exclusão, e dizer o que pode ser editado (`canEdit`). *Aceita:* repositório
  e tela usam a mesma regra.
- M0.8 — UI: diálogo de gerenciamento, diálogo de criar e editar, confirmação de exclusão
  mostrando a categoria de destino. *Aceita:* as mensagens de erro do repositório aparecem no
  diálogo; categorias padrão não são editáveis, só excluíveis.
- M0.9 — `CategoryRulesTest`: rótulo com espaços, vazio, com 41 caracteres, duplicado e válido.

#### `fix/scanner-decodificacao-de-imagem` — Decodificação de imagem do scanner
P1 · P · depende de `feat/categorias-personalizadas`

- M0.10 — Commitar a correção já escrita: câmera e galeria passam por um caminho único,
  `ImageDecoder` respeita a rotação da foto, executor principal no lugar de thread manual e erros
  com mensagem. *Aceita:* câmera e galeria abrem a imagem no emulador de API 37 e chegam a
  "Analisando imagem…".
- M0.11 — Conferir o caminho de API 26 e 27 (`BitmapFactory`), que não aplica rotação. *Aceita:*
  limitação registrada no PR.

#### `fix/ia/modelo-do-gemini` — Modelo do Gemini disponível para a chave
P0 · P · depende de `fix/scanner-decodificacao-de-imagem` (só para a verificação no emulador)

- M0.22 — Trocar `gemini-2.5-flash`, que responde 404 para chave nova, por `gemini-3.5-flash-lite`;
  atualizar o README. *Aceita:* escanear uma nota de teste abre a revisão preenchida.

#### `chore/limpeza-repositorio` — Limpeza do repositório
P0 · P

- M0.12 — Ignorar `.idea/` e arquivos de assinatura (`*.jks`, `*.keystore`,
  `keystore.properties`) no `.gitignore`. *Aceita:* `git status` fica limpo depois de abrir o
  projeto no Android Studio.
- M0.13 — `.editorconfig` com o estilo do projeto: 4 espaços em Kotlin, UTF-8, 120 colunas.

#### `ci/github-actions` — Integração contínua
P0 · P (M0.16 e o follow-up dela são P2) · depende de `chore/limpeza-repositorio`

- M0.14 — Workflow em PR e push na `main`: `assembleDebug`, `testDebugUnitTest` e `lintDebug`,
  com cache do Gradle e publicação de relatórios quando falha. *Aceita:* badge no README; PR com
  CI vermelho não é mergeado.
- M0.15 — `copilot-setup-steps.yml`: JDK, Android SDK e cache para o Copilot coding agent
  compilar e testar no ambiente dele. *Aceita:* rodou com sucesso pela aba Actions.
- M0.16 — Lint de Kotlin (ktlint) no CI, em modo informativo no início. P2
- Follow-up da M0.16 — Adaptar o código ao ktlint, declarar o estilo `ktlint_official` no
  `.editorconfig` e tornar a checagem bloqueante. Issue #71, criada depois da M0.16. P2

#### `chore/labels-e-milestones` — Labels e milestones no GitHub
P1 · P · **feito pela pessoa na interface do GitHub, ou pelo ZCode com o `gh` instalado** · depende de `ci/github-actions`

- M0.17 — Labels, milestones M0 a M8, proteção da `main` (exigir PR e CI) e issues de M0 a partir
  das specs.

#### `refactor/modelo-de-dados-sync` — Modelo de dados pronto para sincronização
P0 · G · depende de `feat/categorias-personalizadas`

- M0.18 — `MoneyFormatter`: formatar centavos, converter a entrada do usuário e converter o valor
  vindo da IA, com testes.
- M0.19 — Exportar schemas do Room em `app/schemas` (o da v1 gerado a partir do commit `b951a93`)
  e testar `MIGRATION_1_2` com `MigrationTestHelper`.
- M0.20 — `Expense.id` de `Long` autoincremento para `String` UUID; `amount: Double` para
  `amountCents: Long`; migration 2 → 3 com teste.
- M0.21 — Colunas de sincronização: `ownerId`, `createdAt`, `updatedAt`, `deletedAt` e
  `syncStatus`, com índice e migration 3 → 4 com teste.

#### `fix/money-formatter-validation` — Rejeitar formatos monetários malformados
P1 · P · depende de `refactor/modelo-de-dados-sync`

- M0.23 — Validar agrupamento de milhares e posição do prefixo `R$` para evitar que entradas
  malformadas sejam convertidas silenciosamente em outro valor. Issue #75.

#### `fix/editar-despesa-rolagem` — Rolagem na tela de edição de despesa
P1 · P · depende de `feat/despesas/itens-da-nota` (M2.25)

- M0.24 (#236) — Fazer "Editar despesa" rolar, para que "Salvar" e "Cancelar" fiquem alcançáveis
  com qualquer quantidade de itens. *Aceita:* com dez itens, dá para rolar até os botões e salvar;
  com poucos itens, a tela continua igual. Issue criada depois da verificação da M3.16.

### M1 — Estrutura do app

#### `feat/icone-adaptativo` — Ícone do app
P0 · P · artes definitivas disponíveis em `docs/assets/branding/`

- M1.1 — Adaptar as artes do ícone às camadas do ícone adaptativo (`mipmap-anydpi-v26`), com
  variantes claro/escuro. O `minSdk` 26 dispensa PNGs legados. *Aceita:* ícone correto no
  launcher sem corte.
- M1.2 — Adaptar o símbolo monocromático fornecido para ícones temáticos (Android 13+).
- M1.3 — Adaptar o símbolo fornecido para ícone pequeno de notificação (branco sobre transparente).

#### `feat/tema-material3` — Sistema de tema
P0 · M · depende de `feat/icone-adaptativo`

- M1.4 — `Theme.OnCheck` nas duas modalidades, com o tema da plataforma como pai, porque o app é
  só Compose e não tem a biblioteca Material Components; barras do sistema transparentes
  (edge-to-edge). *Aceita:* o app segue o tema do sistema, sem flash branco ao abrir.
- M1.5 — Esquemas de cor completos para claro e escuro, tipografia e `darkTheme` controlável por
  estado (prepara o seletor de M7). *Aceita:* nenhuma tela ilegível no escuro.
- M1.6 — Cor dinâmica (Material You) opcional e `@Preview` nos dois temas.

#### `refactor/strings-recursos` — Recursos de texto
P1 · P · depende de `feat/tema-material3`

- M1.7 — Extrair os textos para `strings.xml`, inclusive mensagens de erro, e o `android:label`.
  *Aceita:* nenhum texto de interface fixo em composable. PT-BR como padrão; inglês só se
  quiser internacionalizar.

#### `feat/splash-screen` — Splash screen
P0 · P · depende de `feat/icone-adaptativo`, `feat/tema-material3` e `refactor/strings-recursos`

- M1.8 — `core-splashscreen`: adaptar as artes `splash_screen_light.svg` e
  `splash_screen_dark.svg` de `docs/assets/branding/` para o tema de splash e chamar
  `installSplashScreen()` na `MainActivity`. *Aceita:* sem flash branco; transição suave.
- M1.9 — `setKeepOnScreenCondition` preparado para aguardar a restauração da sessão (usada em
  M4). Testar em API 26 e em API 36.

#### `feat/navegacao-inferior` — Navegação inferior
P0 · M · depende de `feat/tema-material3`

- M1.10 — `NavigationBar` com **Despesas**, **Família** e **Perfil**, mais botão central de
  **escanear** que abre o scanner em tela cheia fora das abas. *Aceita:* abas mantêm estado ao
  alternar; scanner libera a câmera ao sair. O botão em todas as abas fica restrito a Despesas
  em M1.19.
- M1.11 — Rotas tipadas (serializáveis) e um único `NavHost`. *Aceita:* navegação com argumentos
  sem strings montadas à mão.
- M1.12 — Abas Família e Perfil com estado vazio informativo até seus épicos chegarem.

#### `feat/cadastro-manual-despesa` — Cadastro manual de despesa
P0 · M · depende de `feat/navegacao-inferior`

- M1.13 — Extrair o formulário da revisão para um composable reutilizável (`ExpenseForm`) e
  criar o botão "Adicionar manualmente" ao lado de "Escanear". *Aceita:* despesa salva sem
  escanear.
- M1.14 — Quando a IA falhar ou não houver internet, a tela de erro oferece "Preencher
  manualmente".

#### `feat/editar-excluir-despesa` — Editar e excluir despesa
P0 · M · depende de `feat/cadastro-manual-despesa`

- M1.15 — `updateExpense` e `deleteExpense` no DAO e no repositório (exclusão lógica).
- M1.16 — Tela de detalhe da despesa com as ações Editar e Excluir; edição reutiliza
  `ExpenseForm`. *Aceita:* mudanças refletem na Home na hora.
- M1.17 — Exclusão com confirmação e Snackbar "Despesa excluída · Desfazer".

#### `feat/detalhe-despesa-voltar` — Navegação de retorno no detalhe
P1 · P · depende de `feat/editar-excluir-despesa`

- M1.18 — Botão com chevron para voltar ao topo esquerdo do detalhe da despesa, navegando de volta
  dentro do app sem depender do botão ou gesto de voltar do dispositivo.

#### `fix/navegacao-botao-escanear` — Botão de escanear só em Despesas
P1 · P · depende de `feat/navegacao-inferior`

- M1.19 — Mostrar o botão de escanear só na aba Despesas. Em Família e Perfil ele cobre o
  conteúdo e, no Perfil, fica em cima do **Sair**. *Aceita:* em Despesas o scanner abre como
  hoje; nas outras duas abas o botão não aparece e **Sair** fica legível e tocável.

### M2 — IA de recibos (prioridade máxima)

Épico: **IA de recibos**. `feat/ia/migracao-firebase-ai` usa o Firebase apenas como proxy do
Gemini; os dados do app continuam no Supabase.

#### `feat/ia/saida-estruturada` — Resposta estruturada e confiável
P0 · M

- M2.1 — Parser tipado e tolerante com `kotlinx.serialization`, no lugar do `org.json` manual.
- M2.2 — Prompt dinâmico com as categorias do usuário (padrão e personalizadas, por id).
- M2.3 — Confiança por campo (`ALTA`, `MEDIA`, `BAIXA`); data ausente vira hoje, com confiança
  baixa.
- M2.4 — Testes do parser com fixtures: JSON válido, número como texto, campos faltando, datas em
  outros formatos, categoria desconhecida. *Aceita:* os onze casos da spec passam.

#### `feat/ia/migracao-firebase-ai` — Migração do SDK descontinuado
P1 · M · depende de `feat/ia/saida-estruturada`

- M2.5 — Projeto Firebase (feito pela pessoa) e troca de `com.google.ai.client.generativeai` por
  `com.google.firebase:firebase-ai`, com saída em JSON por schema. *Aceita:* leitura de uma nota
  de teste devolve estabelecimento, valor, data e categoria.
- M2.6 — Remover a chave da IA do build e do `BuildConfig`. *Aceita:* a chave não está no APK;
  README atualizado.
- M2.7 — Erros tipados com mensagem em português (sem internet, limite de uso, conteúdo bloqueado,
  tempo esgotado) e revisão do nome do modelo, hoje `gemini-3.5-flash-lite`.

#### `feat/ia/ocr-ml-kit` — OCR no aparelho
P0 · M

- M2.8 — Interface `ReceiptTextRecognizer` e o tipo `RecognizedReceiptText`, com teste.
- M2.9 — `com.google.mlkit:text-recognition` (latino, modelo embutido, funciona offline) atrás da
  interface e fornecido pelo Hilt. Ninguém usa ainda.
- M2.10 — Tempo do OCR registrado só em build depurável; README atualizado.

#### `feat/ia/pipeline-hibrido` — Pipeline híbrido
P0 · G · depende de `feat/ia/migracao-firebase-ai` e `feat/ia/ocr-ml-kit`

- M2.11 — `OfflineReceiptParser`: valor, data, estabelecimento e categoria lidos do texto do OCR
  por regras. *Aceita:* os sete casos da spec passam, inclusive CNPJ que não vira data.
- M2.12 — `ReceiptValidator`: valor que não aparece no texto, e data futura ou muito antiga, têm a
  confiança rebaixada. *Aceita:* os sete casos da spec passam.
- M2.13 — `ReceiptAnalysisCoordinator` com três modos (imagem com texto, só imagem, só texto) e
  queda no parser offline quando falta internet.
- M2.14 — A tela mostra a etapa da análise; a troca de modo existe só em build depurável.

#### `spike/benchmark-extracao` — Comparar A × B × híbrido
P1 · M · depende de `feat/ia/pipeline-hibrido`

- M2.15 — Dataset com 20 a 30 notas (nítidas, amassadas, escuras, longas, variadas), fora do
  repositório, e planilha de resultados.
- M2.16 — Rodar cada nota nos três modos e medir acerto exato por campo (valor, data, categoria) e
  latência.
- M2.17 — Relatório em `docs/benchmarks/` e decisão por regra escrita antes da medição, em
  `docs/adr/0002-modo-padrao-de-extracao.md`.

#### `feat/ia/revisao-inteligente` — Revisão com transparência
P0 · M · depende de `spike/benchmark-extracao`

- M2.18 — Foto da nota em miniatura ampliável e "texto reconhecido" expansível para conferência.
- M2.19 — Campos de baixa confiança destacados e focados no primeiro; aviso quando o resultado é
  do modo offline.
- M2.20 — `DatePicker` no lugar da data digitada; valor com teclado decimal e máscara em centavos.
- M2.21 — Photo Picker no lugar do seletor de galeria, sem permissão de armazenamento.

#### `feat/ia/foto-do-recibo` — Foto do recibo vinculada à despesa
P1 · M · depende de `feat/ia/revisao-inteligente`

- M2.22 — Foto guardada no armazenamento privado e caminho gravado na despesa; coluna de origem
  (`SCANNED` ou `MANUAL`); migration 4 → 5 com teste. *Aceita:* falha ao guardar a foto não perde
  a despesa.
- M2.23 — Foto no detalhe da despesa, em tela cheia ao tocar.
- M2.24 — Indicador de origem na lista.

#### `feat/despesas/itens-da-nota` — Itens da despesa
P1 · M · depende de `feat/cadastro-manual-despesa`

- M2.25 (#99) — Adicionar, editar e remover itens da despesa (nome, quantidade fracionária e valor
  unitário), com subtotal, soma de referência e persistência. *Aceita:* o formulário sem itens
  continua válido e a soma dos itens não substitui nem bloqueia o total da nota.

#### `feat/ia/itens-da-nota` — Extrair itens da nota
P1 · M · depende de `feat/despesas/itens-da-nota` e `spike/benchmark-extracao`

- M2.26 (#98) — Extrair nome, quantidade e valor unitário dos itens na análise da nota e preencher
  a seção de itens da revisão. *Aceita:* lista ausente ou inválida não inventa dados nem impede
  revisar os campos gerais; a extração é conferida com as fixtures sintéticas da M2.15.

#### `spike/ia/avaliar-modelos-llm` — Comparar modelos LLM para recibos
P2 · P · depende de `spike/benchmark-extracao`

- M2.27 (#100) — Comparar o modelo atual com alternativas disponíveis no Firebase AI Logic, usando o
  mesmo conjunto de recibos, prompt e schema. Registrar acerto por campo, latência e falhas
  técnicas sem incluir imagens ou dados pessoais no repositório. Só recomendar uma troca quando
  os resultados forem melhores e reproduzíveis; não alterar o modelo de produção neste spike.

### M3 — Despesas e dashboard

#### `feat/dashboard-home` — Home com dashboard
P0 · M · depende de `feat/editar-excluir-despesa`

- M3.1 — Card de total do mês com comparação ao mês anterior e seletor de mês.
- M3.2 — Gráfico por categoria em Compose Canvas, com legenda de valor e percentual.
- M3.3 — Botão "Histórico" na tela Despesas e timeline cronológica agrupada por dia, semana e mês.
- M3.4 — Filtros por categoria valem para o mês selecionado, com estado vazio por mês.
- M3.5 — Cálculos em classe pura (`DashboardCalculator`) com testes unitários.

#### `feat/selecao-multipla-despesas` — Seleção múltipla de despesas
P1 · M · depende de `feat/dashboard-home` e `feat/editar-excluir-despesa`

- M3.15 (#106) — Toque longo entra no modo de multiescolha, com checkbox por linha e lixeira para
  excluir logicamente o lote com confirmação e Snackbar "Desfazer". O modo termina ao desmarcar o
  último item, voltar, trocar de aba ou mudar o filtro. *Aceita:* a exclusão é transacional, falha
  não exclui parte do lote e a tela de lixeira continua em M4.33.

#### `feat/detalhe-despesa-itens` — Itens no detalhe da despesa
P1 · P · depende de `feat/despesas/itens-da-nota` e `feat/editar-excluir-despesa`

- M3.16 (#234) — Mostrar no detalhe da despesa, só para leitura, os itens guardados: nome,
  quantidade × valor unitário, subtotal por item e a soma de referência. A tela passa a rolar, e
  despesa sem itens continua igual. *Aceita:* o detalhe atualiza ao voltar da edição e o "Valor"
  do topo continua o da nota.

#### `feat/gps-localizacao` — Localização na despesa
P1 · M · depende de `feat/cadastro-manual-despesa`

- M3.6 — Pedir `ACCESS_COARSE_LOCATION` em contexto, com justificativa. *Aceita:* negar a
  permissão não bloqueia o cadastro.
- M3.7 — "Usar localização atual": coordenadas via `LocationManager` e endereço via `Geocoder`.
- M3.8 — Campo "Local" editável, com busca de endereço pelo `Geocoder`.
- M3.9 — Mostrar o local no detalhe da despesa e abrir no app de mapas com intent `geo:`.

#### `feat/busca-e-filtros` — Busca e filtros
P1 · M · depende de `feat/dashboard-home`

- M3.10 — Busca por estabelecimento, observação e local (consulta no Room com *debounce*).
- M3.11 — Filtro do Histórico por mês/ano ou intervalo de datas escolhido pelo usuário; ordenação
  por data ou valor.
- M3.12 — Chips removíveis para os filtros ativos, combinando busca, categoria e período.

#### `feat/exportar-csv` — Exportar despesas em CSV
P2 · P · depende de `feat/busca-e-filtros`

- M3.13 — Exportar a lista filtrada em CSV pelo Storage Access Framework, com BOM UTF-8 e
  separador `;`. *Aceita:* abre corretamente no Excel em português.
- M3.14 — Testes do gerador de CSV (aspas, separadores, formato numérico).

### M4 — Contas, modo visitante e sincronização

Épico: **Contas e sincronização**. Depende de `refactor/modelo-de-dados-sync`. O backend é o
Supabase (seção 2.2). Hoje o app inteiro já se comporta como modo visitante; este épico
formaliza a sessão e adiciona a nuvem.

#### `spike/contas-prova-de-conceito` — Prova de conceito com Supabase
P0 · P

- M4.1 — Protótipo descartável com o SDK Kotlin: criar o projeto, entrar com e-mail e senha,
  entrar com Google por token nativo, ler e escrever em uma tabela, RLS isolando dois usuários,
  renovação de sessão e upload para o Storage. *Aceita:* todos os passos funcionando num
  aparelho ou emulador.
- M4.2 — Decisão confirmada em `docs/adr/0001-backend-supabase.md`: o que funcionou, o que
  custou mais e o plano B caso algo falhe.

#### `feat/contas/schema-remoto` — Schema remoto
P1 · M · depende de `spike/contas-prova-de-conceito`

- M4.3 — CLI do Supabase e pasta `supabase/` no repositório, com migrations SQL versionadas
  para `profiles`, `expenses` e `categories`.
- M4.4 — RLS: cada usuário só lê e escreve as próprias linhas; sem acesso público.
- M4.5 — Chaves, unicidade, índices (`owner_id` com `updated_at`) e gatilho de `updated_at`.
- M4.6 — Testes de RLS com pgTAP (`supabase test db`), instruções do ambiente local e Action
  semanal que faz ping no projeto para ele não pausar por inatividade.

#### `feat/contas/cliente-supabase` — Cliente Supabase e sessão
P1 · M · depende de `feat/contas/schema-remoto`

- M4.7 — SDK Kotlin atrás de interfaces próprias (`RemoteDataSource`), inicializado por módulo
  Hilt, com serialização e erros mapeados para mensagens em PT-BR.
- M4.8 — Sessão persistida pelo SDK e `SessionManager` expondo `Flow<Session>`. *Aceita:* tokens
  não aparecem em logs nem em texto puro; a sessão sobrevive a reiniciar o app.
- M4.9 — Fakes das interfaces remotas para os testes de unidade.

#### `feat/contas/modo-visitante` — Modo visitante
P1 · M · depende de `feat/contas/cliente-supabase`

- M4.10 — Tela inicial "Bem-vindo" com Entrar, Criar conta e Continuar como visitante; rota
  inicial conforme a sessão.
- M4.11 — Sessão de visitante: dados só no aparelho, selo "Modo visitante" no Perfil e atalho
  "Entrar ou criar conta".
- M4.12 — Ao sair da conta, voltar ao modo visitante. O usuário escolhe se mantém ou apaga os
  dados locais.

#### `feat/contas/cadastro-email-senha` — Cadastro e login com e-mail e senha
P1 · M · depende de `feat/contas/modo-visitante`

- M4.13 — Validação de e-mail (formato, obrigatório, confirmação) com feedback no campo.
- M4.14 — Política de senha: 8 caracteres, maiúscula, minúscula, número e símbolo, com checklist
  ao digitar e medidor de força.
- M4.15 — Telas de login e cadastro com estados de carregando e erro (e-mail já usado, senha
  incorreta, rede) e mostrar/ocultar senha.
- M4.16 — Verificação de e-mail e estado "e-mail não verificado" no Perfil, com reenvio.
  *Decidir:* o provedor embutido envia 2 e-mails por hora no plano gratuito; para a demo,
  desligar a confirmação ou configurar SMTP próprio.
- M4.17 — Validadores de e-mail e senha como classes puras, com testes.

#### `feat/contas/login-google` — Entrar com Google
P1 · M · depende de `feat/contas/cadastro-email-senha`

- M4.18 — Botão "Entrar com Google" pelo Credential Manager, entregando o token nativo ao
  Supabase (`signInWith(IDToken)`) e tratando cancelamento e erro. *Aceita:* funciona com o
  SHA-1 do keystore de debug e o de release cadastrados no Google Cloud.
- M4.19 — Vincular ou desvincular o Google de uma conta existente. P2

#### `feat/contas/perfil` — Perfil do usuário
P1 · M · depende de `feat/contas/modo-visitante`

- M4.20 — Aba Perfil para quem está logado: foto, nome, e-mail e data da última sincronização.
- M4.21 — Editar foto (Photo Picker, recorte e upload) e nome.
- M4.22 — Estados de visitante, carregando e erro na mesma tela.

#### `feat/contas/gerenciar-conta` — Gerenciar conta
P1 · M · depende de `feat/contas/perfil`

- M4.23 — Alterar e-mail (com reautenticação) e alterar senha (pedindo a atual).
- M4.24 — Sair da conta, com aviso sobre os dados locais.
- M4.25 — Excluir conta com confirmação explícita, apagando os dados no servidor e no aparelho.
  *Aceita:* o fluxo existe dentro do app (exigência da Google Play).

#### `feat/contas/sincronizacao` — Sincronização offline-first
P1 · G · depende de `feat/contas/gerenciar-conta`

- M4.26 — Motor de sync: envio dos pendentes, coleta incremental por `updatedAt`, exclusões
  lógicas e conflito resolvido pelo `updatedAt` mais recente.
- M4.27 — Gatilhos: ao abrir, depois de cada escrita, ao puxar para atualizar; `WorkManager`
  periódico com nova tentativa quando há rede.
- M4.28 — Indicador de sync na interface (sincronizado, pendente, erro com nova tentativa).
- M4.29 — Testes do motor com API falsa (conflito, offline, exclusão).
- M4.30 — Procedure para aplicar migrations (`supabase db push`) em paralelo ao lançamento da
  nova versão do app.

#### `feat/contas/migrar-dados-visitante` — Levar dados do visitante para a conta
P2 · P · depende de `feat/contas/sincronizacao`

- M4.31 — No primeiro login com dados locais, perguntar "Encontramos X despesas neste aparelho.
  Enviar para sua conta?" e sincronizar.

#### `feat/contas/recuperar-senha` — Recuperar senha
P1 · P · depende de `feat/contas/cadastro-email-senha`

- M4.32 — Fluxo "Esqueci a senha" com redefinição por e-mail e seus estados.

#### `feat/contas/lixeira-despesas` — Lixeira de despesas
P1 · M · depende de `feat/contas/sincronizacao` e `feat/editar-excluir-despesa`

- M4.33 — Botão "Lixeira" na tela Despesas; listar despesas excluídas, permitir selecionar várias
  e excluí-las permanentemente com confirmação; remover automaticamente após 30 dias e sincronizar
  a exclusão permanente entre dispositivos sem ressuscitar registros.

#### `fix/contas/nome-e-foto-google` — Nome e foto do perfil a partir do Google
P1 · P · depende de `feat/contas/perfil` e `feat/contas/login-google`

- M4.34 — Se a conta tem Google vinculado, preencher o nome e a foto do perfil com os da conta
  Google quando ainda não houver valor salvo. Sem nome no Google, continua "Sem nome"; sem foto,
  continua o ícone de pessoa. Nome ou foto que a pessoa já editou não são trocados. Conta só com
  e-mail não muda.

#### `fix/contas/cache-perfil` — Cache local do nome e da foto
P1 · P · depende de `feat/contas/perfil`

- M4.35 — Ao reabrir o app, mostrar na hora o nome e a foto já conhecidos desta conta, sem esperar
  o download. A nuvem continua sendo a fonte. Troca de conta, saída e exclusão não podem mostrar
  o perfil de outra pessoa. Sem rede, o cache desta conta permanece.

### M5 — Central de notificações

Épico: **Central de notificações**. Entra antes da família porque os convites precisam de onde
aparecer.

#### `feat/notificacoes/centro` — Centro de notificações
P1 · M · depende de `feat/navegacao-inferior`

- M5.1 — Tabela `notifications` (tipo, título, corpo, lida em, criação, referência) e
  repositório.
- M5.2 — Sino no canto superior direito com contador de não lidas; abre a lista por tipo
  (convite, prazo, atividade de nota).
- M5.3 — Marcar como lida ao abrir, deslizar para remover e "Limpar tudo" com confirmação.
- M5.4 — Eventos locais que alimentam o centro: falha de sincronização e prazos; confirmações
  das próprias ações continuam em Snackbar.

#### `feat/notificacoes/canais-e-permissoes` — Canais e permissões
P1 · P · depende de `feat/notificacoes/centro`

- M5.5 — Canais "Prazos", "Família" e "Atividade"; pedido de `POST_NOTIFICATIONS` em contexto
  (Android 13+).
- M5.6 — Preferências de lembrete (antecedência de 1, 3 ou 7 dias; ligar e desligar por canal)
  em DataStore, com atalho para as configurações do sistema.

### M6 — Família

Épico: **Família**. Depende de `feat/contas/sincronizacao` e
`feat/notificacoes/canais-e-permissoes`. Fases na seção 2.3.

#### `feat/familia/modelo-de-dados` — Modelo de dados da família
P1 · G

- M6.1 — Entidades locais do diagrama da seção 2.3, com migration.
- M6.2 — Schema remoto, RLS por membro da família e testes dessas políticas com pgTAP.
- M6.3 — Regras de domínio puras: divisão igual com arredondamento em centavos, status do ciclo
  e permissões de registro, com testes.
- M6.4 — Repositórios e mappers com fakes para teste.

#### `feat/familia/criar-gerenciar` — Criar e gerenciar família
P1 · M · depende de `feat/familia/modelo-de-dados`

- M6.5 — Botão "Criar Nova Família" com formulário (nome e foto opcional); ao salvar, o criador
  vira `DONO`.
- M6.6 — Editar, promover a `ADMIN` e remover membro (bloqueado enquanto tiver cotas
  pendentes).
- M6.7 — Sair da família, com aviso se houver pendências, e apagar família (só `DONO`, com
  confirmação).

#### `feat/familia/convites` — Convites
P1 · M · depende de `feat/familia/criar-gerenciar`

- M6.8 — Gerar convite por código com validade de 7 dias e link compartilhável a partir da família.
- M6.9 — Abrir convite por código ou deep link e mostrar modal "[Usuário] te convidou para fazer
  parte da Família [Família]", com ações para aceitar ou recusar.
- M6.10 — Notificação ao criador quando alguém entra; convite usado ou vencido é invalidado.

#### `feat/familia/tela-familia` — Aba Família
P1 · M · depende de `feat/familia/convites`

- M6.11 — Lista de famílias com estado vazio e criação; além do filtro por categoria padrão,
  permitir filtrar entre "Criadas por Mim" e "Criadas por Outros".
- M6.12 — Detalhe da família com seus dados e membros que aceitaram o convite, papel de cada um,
  despesas ativas e resumo a pagar e a receber.
- M6.13 — Visitante: tela explicando que família exige conta, com atalho para entrar.

#### `feat/familia/despesa-um-paga-por-todos` — Um paga por todos
P1 · G · depende de `feat/familia/tela-familia`

- M6.14 — Criar despesa (título, valor, data, prazo), inclusive a partir de uma nota escaneada
  pelo botão "Dividir com a família" na revisão.
- M6.15 — Divisão igual, por valores ou por percentual, com escolha dos participantes e ajuste
  de centavos.
- M6.16 — Registrar pagamento (quem pagou e comprovante opcional) gerando as cotas dos demais.
- M6.17 — Detalhe com as cotas por membro e notificação "Fulano registrou X, sua parte é R$ Y".

#### `feat/familia/comprovantes-nuvem` — Comprovantes na nuvem
P1 · M · depende de `feat/familia/despesa-um-paga-por-todos`

- M6.18 — Upload do comprovante para um bucket privado do Supabase Storage, com URL assinada,
  miniatura local e limpeza ao excluir.

#### `feat/familia/despesa-cada-um-registra` — Cada um paga a sua
P1 · M · depende de `feat/familia/comprovantes-nuvem`

- M6.19 — Criar despesa com valor por pessoa, participantes e prazo.
- M6.20 — Cada membro registra o pagamento com foto ou nota; indicador "3 de 5 pagaram" e lista
  de quem pagou e quem falta.
- M6.21 — Notificações: lembrete a quem falta antes do prazo, aviso ao criador quando alguém
  paga e aviso de prazo encerrado.

#### `feat/familia/prazos-notificacoes` — Prazos e notificações locais
P1 · M · depende de `feat/familia/despesa-cada-um-registra`

- M6.22 — Prazo por ciclo e transições `ABERTA`, `ATRASADA` e `PAGA`.
- M6.23 — Lembretes locais agendados com `WorkManager` antes do prazo e no vencimento,
  reagendados a cada sync. *Aceita:* tocar na notificação abre a despesa.
- M6.24 — Indicadores na interface: selo de atraso e contagem de pendências na aba Família.

#### `feat/familia/recorrencia` — Despesas recorrentes
P2 · G · depende de `feat/familia/prazos-notificacoes`

- M6.25 — Recorrência mensal com dia de vencimento e geração do próximo ciclo sem duplicar, por
  tarefa agendada (`pg_cron` ou Edge Function com cron). *Aceita:* confirmar a disponibilidade
  no plano gratuito ao iniciar o branch.
- M6.26 — Permissão de registro: só o criador, todos os membros ou membros específicos. Só o
  criador altera.
- M6.27 — Pausar e encerrar a recorrência; histórico por competência.

### M7 — Compartilhamento e configurações

#### `feat/compartilhar-nota-link` — Compartilhar nota por link
P2 · M · depende de `feat/contas/sincronizacao`

**Spec:** `docs/specs/M7/feat-compartilhar-nota-link.md`

- M7.1 — Link com token opaco e validade, criado e revogado só pelo dono.
- M7.2 — Deep link verificado abrindo uma tela de visualização somente leitura, com a foto.
- M7.3 — "Importar para minhas despesas" para quem está logado, criando uma cópia.

#### `feat/compartilhar-imagem` — Compartilhar imagem da nota
P2 · P · depende de `feat/ia/foto-do-recibo`

**Spec:** `docs/specs/M7/feat-compartilhar-imagem.md`

- M7.4 — Compartilhar a foto ou um cartão de resumo da despesa pelo compartilhamento do sistema
  (`FileProvider`).

#### `feat/configuracoes/tema` — Aparência do app
P1 · P · depende de `feat/tema-material3`

**Spec:** `docs/specs/M7/feat-configuracoes-tema.md`

- M7.5 — Seletor Sistema, Claro ou Escuro em DataStore, aplicado no app inteiro na hora.
- M7.6 — Opção de cor dinâmica (Material You).

#### `feat/configuracoes/tela` — Tela de configurações
P1 · M · depende de `feat/configuracoes/tema`

**Spec:** `docs/specs/M7/feat-configuracoes-tela.md`

- M7.7 — Tela no Perfil (ícone de engrenagem) com as seções Conta, Aparência, Notificações,
  Dados e Sobre.
- M7.8 — Dados: exportar CSV, apagar dados locais com confirmação e status de sync.
- M7.9 — Sobre: versão, licenças de código aberto e política de privacidade.

### M9 — Eventos

Objetivo: agrupar notas numa ocasião, pessoal ou da família, e comparar o plano com o que foi
gasto e arrecadado. A decisão está na seção 2.6. A spec de cada branch é criada na véspera, em
`docs/specs/M9/`. Dinheiro em centavos. Uma despesa entra em no máximo uma edição, inteira, e
continua contando uma vez no mês.

#### `feat/eventos/modelo` — Modelo do evento
P1 · M · depende de `feat/cadastro-manual-despesa`

**Spec:** `docs/specs/M9/feat-eventos-modelo.md` (criar antes de implementar)

- M9.1 — Entidades locais: série, edição, etapa, limite, vínculo e aporte. O escopo já distingue
  pessoal e família, com família nula até o branch da família. Migration do Room, sem
  `fallbackToDestructiveMigration`.
- M9.2 — Regras puras, com tabela de casos: uma despesa em no máximo uma edição; a nota entra
  inteira; estourar o teto não impede salvar; apagar o evento só desfaz o vínculo; encerrar
  congela; a edição seguinte da série copia etapas com datas deslocadas e sem recibos; previsto,
  arrecadado e gasto. *Aceita:* aporte não entra no total do mês.
- M9.3 — Repositório com escrita em transação e testes de DAO com Room em memória.

#### `feat/eventos/tela` — Eventos na aba Despesas
P1 · M · depende de `feat/eventos/modelo`

**Spec:** `docs/specs/M9/feat-eventos-tela.md` (criar antes de implementar)

- M9.4 — Criar evento pessoal a partir da aba Despesas: nome, intervalo, único ou recorrente.
  Visitante cria sem conta. *Aceita:* funciona offline.
- M9.5 — Lista, detalhe e estados vazio e de erro. O detalhe mostra previsto, arrecadado e
  gasto. Situações: planejando, em andamento, encerrado e cancelado. *Aceita:* encerrado e
  cancelado recusam nota nova; cancelado guarda o histórico.

#### `feat/eventos/etapas` — Etapas
P1 · M · depende de `feat/eventos/tela`

**Spec:** `docs/specs/M9/feat-eventos-etapas.md` (criar antes de implementar)

- M9.6 — Criar, editar e remover etapa com valor previsto, prazo e situação (planejada, com
  nota, paga).
- M9.7 — A soma da edição usa o valor da nota quando a etapa tem recibo e o previsto quando
  não tem, e mostra a diferença.

#### `feat/eventos/vincular-despesa` — Ligar a nota ao evento
P1 · M · depende de `feat/eventos/etapas`

**Spec:** `docs/specs/M9/feat-eventos-vincular-despesa.md` (criar antes de implementar)

- M9.8 — Na revisão, ao lado de "Dividir com a família", incluir a nota neste evento e, se
  houver etapa, nesta etapa. A nota entra inteira.
- M9.9 — No detalhe da despesa, ligar ou desligar depois. *Aceita:* a despesa continua uma vez
  no mês, pela data dela; desligar ou apagar o evento não apaga a despesa.

#### `feat/eventos/tetos-e-metas` — Teto, meta e aporte
P1 · M · depende de `feat/eventos/vincular-despesa`

**Spec:** `docs/specs/M9/feat-eventos-tetos-e-metas.md` (criar antes de implementar)

- M9.10 — Teto e meta opcionais no evento, inclusive os dois juntos, e teto por categoria
  dentro do evento.
- M9.11 — Passar do teto avisa em português, mostra quanto passou e salva a despesa. Aporte
  (foto ou valor) conta na meta e não entra no total do mês.

#### `feat/eventos/recorrencia` — Edições recorrentes
P1 · M · depende de `feat/eventos/etapas`

**Spec:** `docs/specs/M9/feat-eventos-recorrencia.md` (criar antes de implementar)

- M9.12 — Série mensal ou anual. Encerrar congela a edição. A próxima copia as etapas com as
  datas deslocadas e sem os recibos. O aluguel pessoal é uma série de uma etapa. *Aceita:* a
  edição anterior não é duplicada.

#### `feat/eventos/lembretes` — Prazos das etapas
P1 · P · depende de `feat/eventos/etapas`, `feat/eventos/tetos-e-metas` e
`feat/notificacoes/canais-e-permissoes`

**Spec:** `docs/specs/M9/feat-eventos-lembretes.md` (criar antes de implementar)

- M9.13 — Lembrete local da etapa no canal Prazos, com a antecedência salva em Lembretes.
  Estouro de teto gera um aviso único. *Aceita:* canal desligado ou sem permissão não mostra
  nada no sistema; a central do app continua valendo.

#### `feat/eventos/orcamento-mensal` — Limite mensal por categoria
P1 · P · depende de `feat/eventos/tetos-e-metas` e `feat/dashboard-home`

**Spec:** `docs/specs/M9/feat-eventos-orcamento-mensal.md` (criar antes de implementar)

- M9.14 — Na Home, limite mensal opcional por categoria, a mesma regra do teto com escopo no
  mês. *Aceita:* estourar avisa e não bloqueia; a despesa entra nesse limite uma vez, mesmo
  ligada a um evento.

#### `feat/eventos/familia` — Evento da família
P1 · G · depende de `feat/eventos/vincular-despesa`, `feat/eventos/tetos-e-metas`,
`feat/familia/despesa-cada-um-registra` e `feat/familia/comprovantes-nuvem`

**Spec:** `docs/specs/M9/feat-eventos-familia.md` (criar antes de implementar)

- M9.15 — Criar o evento na aba Família, visível para os membros. Visitante vê que precisa de
  conta, no mesmo tom do resto da família.
- M9.16 — A etapa da família usa "um paga por todos" ou "cada um registra a sua". Quando a
  despesa compartilhada já existe, a etapa aponta para ela e não copia o valor.
- M9.17 — A foto do recibo só aparece para os membros se a despesa foi incluída naquele evento.
  Evento pessoal não sincroniza para a família.
- M9.18 — Encerrar mostra previsto, arrecadado e gasto. Quem deve para quem continua em
  `feat/familia/saldos-e-acertos`.

#### `feat/eventos/modelos` — Modelos prontos
P2 · P · depende de `feat/eventos/etapas`

**Spec:** `docs/specs/M9/feat-eventos-modelos.md` (criar antes de implementar)

- M9.19 — Modelos churrasco, viagem, formatura e vaquinha, com etapas sugeridas que a pessoa
  apaga antes de criar.
- M9.20 — Uma frase opcional sugere etapas. Nada é criado sem a pessoa confirmar. *Aceita:*
  sem rede, os quatro modelos locais continuam disponíveis.

### M8 — Qualidade e release

Objetivo: fechar cobertura, polimento, acessibilidade e a entrega pública. As features de M0 a
M7 precisam estar na `main`. M9 não entra nesse portão. O portão de entrega está na seção 2.5: repositório público, APK
assinado em Releases, IA funcionando fora da Play Store, backend de avaliação no ar e roteiro
de teste por feature. A release de avaliação só é publicada depois de M8.11 a M8.15, do smoke
test de M8.20 a M8.21 e do guia de M8.22 a M8.24; M8.16 é a publicação, executada por último, e
M8.25 a M8.28 abrem o repositório.

#### `test/viewmodels-e-repositorios` — Testes de unidade
P1 · M

- M8.1 — Fakes de repositório e DAO, `kotlinx-coroutines-test` e Turbine; testes dos
  ViewModels existentes.
- M8.2 — Testes de DAO com Room em memória (Robolectric): consultas e migrations.

#### `test/ui-compose` — Testes de interface
P1 · M · depende de `test/viewmodels-e-repositorios`

- M8.3 — Testes de Compose para os fluxos críticos: cadastro manual, revisão, login e criação
  de despesa de família.

#### `feat/onboarding` — Primeiro uso
P2 · M

- M8.4 — Onboarding de três telas (escanear com IA, organizar, dividir com a família) marcado
  como concluído em DataStore.
- M8.5 — Permissões pedidas em contexto, com justificativa (câmera, notificações, localização).

#### `feat/empty-states-polimento` — Estados e polimento
P1 · M

- M8.6 — Estados vazios ilustrados para Home, Família, Notificações e Busca.
- M8.7 — Transições entre telas, animação da lista e do gráfico, esqueletos de carregamento.
- M8.8 — Estado de erro padronizado com "Tentar novamente".

#### `feat/acessibilidade` — Acessibilidade
P2 · M

- M8.9 — Descrição de ícones e gráficos, alvos de toque de 48dp e rótulos de campos.
- M8.10 — Contraste nos dois temas, escala de fonte até 200% e navegação por TalkBack nos fluxos
  principais.

#### `feat/ia/app-check-producao` — IA no APK fora da Play Store
P0 · M · depende de `feat/ia/migracao-firebase-ai` e de um keystore de release

**Spec:** `docs/specs/M8/feat-ia-app-check-producao.md`

- M8.11 — Separar o provedor de App Check por build: debug com `DebugAppCheckProviderFactory`,
  release com `PlayIntegrityAppCheckProviderFactory`. O release não pode carregar a dependência
  de debug.
- M8.12 — Configurar Google Play Console, Play Integrity API e App Check para distribuição
  exclusiva fora da Play Store; registrar o SHA-256 do certificado de release e provar a
  chamada ao Gemini em dois celulares reais.
- M8.13 — Tratar falha de atestação com mensagem em português, "Tentar novamente" e saída
  manual/offline. Registrar a limitação no guia do avaliador.

#### `chore/release` — Release assinada e APK para avaliadores
P0 · M · depende de `feat/ia/app-check-producao`

**Spec:** `docs/specs/M8/chore-release.md`

- M8.14 — Build de release com minificação, encolhimento de recursos, regras de R8 por
  biblioteca e assinatura por secrets; nunca versionar o keystore.
- M8.15 — Versionamento por tag SemVer e workflow de GitHub Actions que gera o APK assinado, o
  SHA-256 e um rascunho de Release com changelog.
- M8.16 — Publicação do rascunho somente depois do smoke test de M8.20-M8.21 e do guia de
  M8.22-M8.24, com atualização por cima e processo de hotfix descritos em `docs/RELEASE.md`.

#### `chore/backend-avaliacao` — Backend de avaliação
P0 · M · depende de `feat/contas/sincronizacao` e das features de família que forem entregues

**Spec:** `docs/specs/M8/chore-backend-avaliacao.md`

- M8.17 — Projeto Supabase dedicado à avaliação, com Auth configurado, RLS testado, migrations
  aplicadas, backup e chave de serviço fora do APK.
- M8.18 — Dados fictícios, duas contas de demonstração para testar família e rotina de reset do
  ambiente.
- M8.19 — Check de disponibilidade, alertas de cota do Gemini/Supabase e runbook de restauração
  para a janela de avaliação.

#### `test/dispositivos-e-versoes` — Validação em aparelhos reais
P0 · M · depende de `chore/release` e `feat/ia/app-check-producao`

**Spec:** `docs/specs/M8/test-dispositivos-e-versoes.md`

- M8.20 — Matriz de aparelhos e versões (API 26, 33, 36, 37 e tamanhos de tela disponíveis), com
  resultado por fluxo e correção dos bloqueantes.
- M8.21 — Smoke test de avaliação a partir do APK do rascunho: visitante, conta, IA, offline,
  permissões, família e atualização por cima, com evidência.

#### `docs/avaliacao` — README e guia do avaliador
P0 · M · depende de `test/dispositivos-e-versoes`

**Spec:** `docs/specs/M8/docs-avaliacao.md`

- M8.22 — Finalizar `docs/AVALIACAO.md` com requisitos do aparelho, instalação, contas, roteiro
  por feature, dados fictícios, limitações, privacidade e canal de feedback.
- M8.23 — README final com o caminho do avaliador em primeiro lugar, capturas/GIF sem dados
  reais, badges, arquitetura, configuração para desenvolvimento e links.
- M8.24 — Template de feedback da avaliação, template de notas de release e pacote de recibos
  fictícios, sem dados pessoais.

#### `chore/repositorio-publico` — Repositório público
P0 · M · depende de todas as anteriores; é o último passo

**Spec:** `docs/specs/M8/chore-repositorio-publico.md`

- M8.25 — Auditoria de histórico, Actions, chaves, configuração do Firebase e dados pessoais;
  rotacionar qualquer segredo real e restringir a chave pública.
- M8.26 — Licença, `SECURITY.md`, política de privacidade, exclusão de conta/dados e licenças de
  código aberto revisados.
- M8.27 — Metadados do repositório, templates de issue/PR, branch protection, permissões do
  Actions, secret scanning e dependabot.
- M8.28 — Virada para público com verificação anônima de clone, download do APK, checksum,
  links, Pages e CI.

---

## 6. Backlog opcional

Fora do roadmap principal. Só depois da linha de corte do M8.

| Branch | Feature |
|---|---|
| `feat/familia/push-fcm` | Push para eventos da família, enviado por Edge Function (fase 3 da família) |
| `feat/familia/tempo-real` | Tela da família atualizando ao vivo com o Supabase Realtime |
| `feat/familia/saldos-e-acertos` | "Fulano me deve R$ X" e registro de acerto entre duas pessoas |
| `feat/familia/confirmacao-de-pagamento` | Os outros membros confirmam a cota registrada por alguém |
| `feat/familia/pagador-rotativo` | Pagador muda a cada ciclo (o rodízio de verdade) |
| `feat/gps-localizacao-mapa` | Escolher o ponto no mapa e ver despesas por perto (exige chave do Google Maps) |
| `feat/widget-gasto-mensal` | Widget de tela inicial com o total do mês |
| `refactor/multi-modulo` | Dividir em módulos Gradle (`core` e `feature`) com plugins de convenção |
| `feat/exportar-pdf` | Relatório mensal em PDF |

O limite mensal por categoria e a recorrência pessoal saíram desta lista e estão em M9
(`feat/eventos/orcamento-mensal` e `feat/eventos/recorrencia`). Quem deve para quem na família
continua aqui, em `feat/familia/saldos-e-acertos`: o evento só mostra previsto, arrecadado e
gasto.

---

## 7. Definition of Done do projeto

- [ ] Repositório privado durante o desenvolvimento e público somente depois da release de
      avaliação testada.
- [ ] Todos os branches P0 e P1 mergeados, ou cortados com decisão registrada.
- [ ] CI verde em `main`, com testes de unidade e de interface cobrindo os fluxos críticos.
- [ ] App funciona do início ao fim sem conta (visitante) e com conta (sincronizado).
- [ ] Fluxo principal gravado: escanear nota, revisar, salvar, ver no dashboard, dividir com a
      família.
- [ ] Release assinada publicada em GitHub Releases, com APK, checksum, changelog e link para o
      guia do avaliador.
- [ ] APK instala por cima de uma versão anterior e todas as features entregues funcionam em
      celular Android real com Google Play Services, incluindo a IA com App Check.
- [ ] Emulador, aparelho sem GMS e falha de atestação têm comportamento e limitação documentados.
- [ ] Backend de avaliação no ar durante a janela, com RLS, dados fictícios, contas de
      demonstração, backup e check de disponibilidade.
- [ ] `docs/AVALIACAO.md` cobre cada feature entregue, com dados fictícios e canal de feedback.
- [ ] Matriz de aparelhos/versões Android executada e registrada.
- [ ] Repositório público com README de avaliação, `LICENSE`, `SECURITY.md`, política de
      privacidade, templates e auditoria de segredos concluída.
- [ ] README com capturas, GIF, arquitetura e configuração para desenvolvimento.
- [ ] `AGENTS.md`, o roadmap e as specs descrevem o que foi entregue.

---

## Referências

Backend:
- Supabase, SDK Kotlin: <https://supabase.com/docs/reference/kotlin/installing>
- Supabase, login com Google por token nativo: <https://supabase.com/docs/guides/auth/social-login/auth-google>
- Supabase, limites do plano gratuito: <https://supabase.com/docs/guides/platform/org-based-billing>
- Supabase, pausa de projetos gratuitos: <https://supabase.com/docs/guides/platform/free-project-pausing>
- Supabase, limite de e-mails do provedor embutido: <https://supabase.com/docs/guides/auth/rate-limits>
- Supabase, testes de banco com pgTAP: <https://supabase.com/docs/guides/database/testing>
- Firebase, Cloud Storage exige o plano Blaze: <https://firebase.google.com/docs/storage/faqs-storage-changes-announced-sept-2024>
- Firebase AI Logic, preços: <https://firebase.google.com/docs/ai-logic/pricing>
- Firebase AI Logic, início no Android: <https://firebase.google.com/docs/ai-logic/get-started?platform=android>
- MongoDB, descontinuação do Atlas Device SDK: <https://www.mongodb.com/docs/device-sdks-deprecation>
- Neon Data API: <https://neon.com/docs/data-api/get-started>
- Neon Auth: <https://neon.com/docs/auth/overview>

IA:
- Migração do Google AI Client SDK para Firebase AI Logic:
  <https://firebase.google.com/docs/ai-logic/migrate-from-google-ai-client-sdks>

Agentes de IA:
- Copilot coding agent, melhores práticas para tarefas:
  <https://docs.github.com/en/copilot/how-tos/agents/copilot-coding-agent/best-practices-for-using-copilot-to-work-on-tasks>
- Copilot coding agent, ambiente de desenvolvimento:
  <https://docs.github.com/copilot/how-tos/use-copilot-agents/coding-agent/customize-the-agent-environment>
- Instruções de repositório para o Copilot:
  <https://docs.github.com/en/copilot/how-tos/configure-custom-instructions/add-repository-instructions>

Entrega e avaliação:
- Firebase App Check com Play Integrity, incluindo distribuição fora da Play Store:
  <https://firebase.google.com/docs/app-check/android/play-integrity-provider>
- App Check para Firebase AI Logic (exigência desde 02/11/2026):
  <https://firebase.google.com/docs/ai-logic/app-check>
- Vereditos da Play Integrity API:
  <https://developer.android.com/google/play/integrity/verdicts>
- GitHub Releases:
  <https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases>
- Segurança do GitHub Actions:
  <https://docs.github.com/en/actions/security-for-github-actions/security-guides/security-hardening-for-github-actions>
- LGPD:
  <https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709.htm>
