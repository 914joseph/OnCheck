# Spec — `chore/limpeza-repositorio`

| | |
|---|---|
| Fase | M0 · Prioridade P0 · Tamanho P |
| Depende de | Nenhum. Pode ir em paralelo com os outros branches de M0. |
| Épico | — |
| Issues | M0.12, M0.13 |
| Adequado para | ZCode. São dois arquivos de configuração, sem código. Seria tarefa para o Copilot, se a verificação por Gradle já funcionasse no ambiente dele. |

## 1. Resultado esperado

O repositório ignora o que não deve ser versionado e descreve o estilo de código num arquivo
que editores e agentes respeitam.

## 2. Contexto

A pasta `.idea/` do Android Studio chegou a ficar no index, e até aqui o estilo de código só
existia por hábito. Este branch fecha as duas portas: arquivos de IDE e de assinatura fora do
Git, e o estilo escrito em `.editorconfig`.

**Leia antes de começar**

1. `.gitignore`: o que já é ignorado. O arquivo de `local.properties` e os diretórios de build
   estão nela.
2. `app/src/main/java/com/oncheck/app/data/local/ExpenseDao.kt` e `app/build.gradle.kts`: amostra
   do estilo real do projeto: 4 espaços, aspas duplas.

**Estado atual:** `.gitignore` ignora `local.properties`, `.gradle/`, `**/build/` e `.kotlin/`.
Não existe `.editorconfig`.

## 3. Decisões já tomadas

- Não se define fim de linha no `.editorconfig`. O repositório guarda LF e o Git do Windows usa
  `core.autocrlf=true`; fixar fim de linha no editor só geraria aviso.
- O estilo segue o que o código já pratica: 4 espaços em Kotlin, Gradle Kotlin DSL e XML.

## 4. Tarefas

### M0.12 — Ignorar arquivos de IDE e de assinatura

- **O que:** acrescentar ao `.gitignore` as entradas que faltam.
- **Arquivos:** alterar `.gitignore`.
- **Como:** acrescente no fim do arquivo, com comentário em inglês como o resto dele:

  ```gitignore
  # IDE
  .idea/
  *.iml

  # Signing
  *.jks
  *.keystore
  keystore.properties
  ```

- **Critérios de aceitação:**
  - [ ] `git check-ignore -v .idea/misc.xml local.properties app/build app/debug.keystore` aponta
    `.gitignore` para cada um.
  - [ ] O commit não contém nenhum arquivo de `.idea/`.
- **Verificação:** o comando `git check-ignore` acima.
- **Não fazer:** executar `git rm --cached` de nada. Na `main` não há arquivo de `.idea/`
  versionado; o problema existia só no index da máquina de desenvolvimento e foi resolvido pelo
  branch de fotografia.

### M0.13 — Criar o `.editorconfig`

- **O que:** escrever o estilo do projeto em `.editorconfig`, na raiz.
- **Arquivos:** criar `.editorconfig`.
- **Como:**

  ```ini
  root = true

  [*]
  charset = utf-8
  trim_trailing_whitespace = true
  insert_final_newline = true

  [*.{kt,kts,xml}]
  indent_style = space
  indent_size = 4

  [*.{kt,kts}]
  max_line_length = 120

  [*.{yml,yaml,json}]
  indent_style = space
  indent_size = 2

  [*.md]
  trim_trailing_whitespace = false
  ```

- **Critérios de aceitação:**
  - [ ] O arquivo fica na raiz, ao lado do `.gitignore`.
  - [ ] Não há a chave `end_of_line`.
  - [ ] Nenhum arquivo existente foi reformatado. Este branch não toca em código.
- **Verificação:** `./gradlew :app:assembleDebug` continua com `BUILD SUCCESSFUL` e
  `git diff --stat main...HEAD` lista só `.gitignore` e `.editorconfig`.
- **Não fazer:** rodar formatador sobre o projeto inteiro. Se alguma ferramenta de formatação
  entrar depois, é no branch `ci/github-actions` e em modo informativo.

## 5. Fora do escopo

- CI, lint e ambiente do Copilot: `ci/github-actions`.
- Reformatar código existente: não está planejado.

## 6. Pegadinhas

- O `.gitignore` atual tem fim de linha CRLF no working tree. É normal nesta máquina
  (`core.autocrlf`); não converta o arquivo.
- Keystores de assinatura nunca podem ser commitados. Por isso já entram na lista agora, antes
  do branch de release.

## 7. Commits sugeridos

```text
chore(git): ignorar arquivos de IDE e de assinatura
chore(style): adicionar .editorconfig
```

## 8. Para a pessoa revisar

- Abra o projeto no Android Studio depois do merge e rode `git status`: nenhum arquivo de
  `.idea/` deve aparecer como não versionado.
