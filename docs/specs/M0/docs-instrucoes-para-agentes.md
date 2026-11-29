# Spec — `docs/instrucoes-para-agentes`

| | |
|---|---|
| Fase | M0 · Prioridade P0 · Tamanho P |
| Depende de | Nenhum. É o primeiro branch do projeto. |
| Épico | — |
| Issues | M0.1, M0.2, M0.3 |
| Adequado para | ZCode, com a pessoa no loop. Os arquivos já estão escritos no computador; o trabalho é conferir, separar em commits e linkar. |

## 1. Resultado esperado

Qualquer agente que comece a trabalhar no repositório encontra, sem perguntar, as regras do
projeto (`AGENTS.md`), o processo para a pessoa (`docs/FLUXO-DE-TRABALHO.md`), as specs de M0 a
M2 e os templates de issue e PR.

## 2. Contexto

O projeto e a residência pedem desenvolvimento feito por IA. Até aqui as instruções viviam em
conversas. Este branch coloca-as no repositório e precisa entrar na `main` antes de qualquer
outro, porque todos dependem dele.

**Leia antes de começar**

1. `AGENTS.md`: as regras para agentes.
2. `docs/FLUXO-DE-TRABALHO.md`: o processo para a pessoa.
3. `docs/ROADMAP.md`: só as seções "Como ler" e 3.

**Estado atual.** Estes arquivos já existem no working tree, sem commit: `AGENTS.md`,
`.github/copilot-instructions.md`, `.github/pull_request_template.md`,
`.github/ISSUE_TEMPLATE/tarefa-para-agente.yml`, `docs/ROADMAP.md`,
`docs/FLUXO-DE-TRABALHO.md`, `docs/specs/_template.md` e as specs de M0 a M2. O `README.md` não
aponta para nenhum deles. O working tree também guarda trabalho de outras features e tem a pasta
`.idea/` no index.

**Procedimento local para separar o working tree.** Os branches M0.4 a M0.11 retiram seus
arquivos deste mesmo branch de fotografia. Faça uma vez só, antes da primeira tarefa:

```shell
# Fotografia de segurança: tudo o que está no computador, num branch local.
git switch -c wip/snapshot
git add -A
git commit -m "wip: fotografia do working tree antes do M0"

# Este branch, a partir da main limpa. Os arquivos vêm da fotografia.
git switch -c docs/instrucoes-para-agentes main
git checkout wip/snapshot -- AGENTS.md .github docs
```

Nunca envie `wip/snapshot` para o GitHub. Ele existe para três motivos: nada se perde, a pasta
`.idea/` não entra em nenhum branch de verdade, e cada branch pega só os próprios arquivos sem
usar comandos interativos. Apague-o quando M0.4 a M0.11 estiverem na `main`.

## 3. Decisões já tomadas

- `AGENTS.md` é a fonte única de instruções, lida pelo Copilot e pelo ZCode.
  `.github/copilot-instructions.md` só aponta para ele.
- Instruções em português do Brasil, porque quem as mantém e corrige é a pessoa.
- `AGENTS.md` fica genérico e curto, em até duas páginas, como o GitHub recomenda. Detalhe de
  tarefa vai na spec.

## 4. Tarefas

### M0.1 — Conferir as instruções contra o código

- **O que:** validar cada caminho de arquivo e cada comando citados em `AGENTS.md` e em
  `docs/specs/`.
- **Arquivos:** só leitura, a não ser que encontre erro de fato.
- **Como:**
  1. De `AGENTS.md` e de cada spec, extraia os caminhos entre crases que começam com `app/`,
     `gradle/`, `docs/` ou `.github/`.
  2. Para cada um, confira se o arquivo existe. Pode não existir só se a spec marcar o caminho
     como "criar", ou se ele pertencer a um branch anterior que ainda não foi mergeado.
  3. Rode, do terminal e com o `JAVA_HOME` indicado em `AGENTS.md`:
     `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
     `./gradlew :app:lintDebug`.
- **Critérios de aceitação:**
  - [ ] Todo caminho citado existe, está marcado como "criar" ou pertence a branch anterior.
  - [ ] Os três comandos rodaram e terminaram com `BUILD SUCCESSFUL`.
  - [ ] Toda correção feita é de fato, não de estilo, e está listada no PR.
- **Verificação:** os três comandos acima.
- **Não fazer:** reescrever instruções por preferência de redação.

### M0.2 — Commitar instruções e templates

- **O que:** colocar na árvore os arquivos de instrução, em dois commits.
- **Arquivos:** `AGENTS.md`, `.github/copilot-instructions.md`, `.github/pull_request_template.md`,
  `.github/ISSUE_TEMPLATE/tarefa-para-agente.yml`.
- **Como:** use `git add <arquivo>` para cada commit, nunca `git add -A`.
- **Critérios de aceitação:**
  - [ ] O commit não contém `.idea/`, `local.properties` nem arquivo de outra feature.
  - [ ] Depois do merge, a página *New issue* mostra o formulário "Tarefa para agente", e um PR
    novo abre com o template preenchido por comentários.
- **Verificação:** `git show --stat HEAD~1 HEAD` lista só os arquivos acima.
- **Não fazer:** adicionar `labels:` ao formulário de issue. Rótulo que ainda não existe no
  repositório quebra o formulário. Eles entram em `chore/labels-e-milestones`.

### M0.3 — Commitar roadmap, fluxo e specs, e linkar no README

- **O que:** commitar `docs/` e criar a seção "Documentação" no `README.md`.
- **Arquivos:** `docs/ROADMAP.md`, `docs/FLUXO-DE-TRABALHO.md`, `docs/specs/**`; alterar
  `README.md`.
- **Como:** no `README.md`, depois da seção "Configuração", inclua:

  ```markdown
  ## Documentação

  - [`AGENTS.md`](AGENTS.md): regras para os agentes de IA que trabalham no repositório.
  - [Roadmap](docs/ROADMAP.md): fases, branches e issues, com as decisões de arquitetura.
  - [Fluxo de trabalho](docs/FLUXO-DE-TRABALHO.md): como despachar, revisar e manter o que os
    agentes produzem.
  - [Specs por branch](docs/specs/): o que implementar e como verificar, um arquivo por branch.
  ```

- **Critérios de aceitação:**
  - [ ] Os quatro links do README abrem no GitHub.
  - [ ] `docs/specs/` tem o modelo (`_template.md`) e uma spec para cada branch de M0 a M2.
- **Verificação:** `ls docs/specs/M0 docs/specs/M1 docs/specs/M2` lista 22 arquivos.
- **Não fazer:** alterar o conteúdo das specs nesta tarefa. Elas foram conferidas em M0.1.
- **Ponto de verificação:** abra o PR preenchendo o template e confira a lista de arquivos.

## 5. Fora do escopo

- O conteúdo das features que estão no working tree: `chore/upgrade-toolchain`,
  `feat/categorias-personalizadas` e `fix/scanner-decodificacao-de-imagem`.
- Labels, milestones e proteção de branch: `chore/labels-e-milestones`.
- Workflow de CI: `ci/github-actions`.

## 6. Pegadinhas

- `git checkout wip/snapshot -- docs` traz a pasta inteira. É o que se quer aqui; nos outros
  branches liste os arquivos um a um.
- Depois de `git switch` para um branch novo a partir da `main`, os arquivos não commitados
  somem do working tree. Eles estão na fotografia, não se perderam.
- Os links dos documentos são relativos, para funcionarem tanto no GitHub quanto no editor.

## 7. Commits sugeridos

```text
docs(agents): instruções para agentes de IA
docs(github): templates de issue e PR
docs(processo): roadmap, fluxo de trabalho e specs de M0 a M2
docs(readme): linkar a documentação do projeto
```

## 8. Para a pessoa revisar

- Leia `AGENTS.md` inteiro: é o texto que todo agente vai seguir. Se alguma regra não
  corresponder ao que você quer, corrija antes do merge.
- Depois do merge, abra *New issue* e confira se o formulário "Tarefa para agente" aparece.
- Abra um PR de teste e veja se o template aparece.
