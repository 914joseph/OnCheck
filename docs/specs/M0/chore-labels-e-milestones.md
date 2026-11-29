# Spec — `chore/labels-e-milestones`

| | |
|---|---|
| Fase | M0 · Prioridade P1 · Tamanho P |
| Depende de | `docs/instrucoes-para-agentes` (já na `main`) |
| Épico | — |
| Issues | M0.17 |
| Adequado para | Só com a pessoa, na interface do GitHub. Com o `gh` CLI instalado, o ZCode faz por comando. |

## 1. Resultado esperado

O repositório tem labels, milestones e proteção da `main`, e a `main` só recebe código por PR
com CI verde.

## 2. Contexto

As issues vêm de specs e precisam ser agrupadas por fase e por tipo. Sem proteção de branch, um
agente (ou um `git push` distraído) pode commitar direto na `main`.

**Leia antes de começar**

1. `docs/ROADMAP.md`: nomes das fases na seção 4 e labels sugeridas na seção 3.
2. `docs/FLUXO-DE-TRABALHO.md`: seções 2 e 3.

**Estado atual:** o repositório já tem a maior parte das labels e os milestones de M0, M1 e M2,
criados em 2026-11-29 junto com as issues. Faltam a label `tipo: teste`, os `épico: …` dos demais
épicos, os milestones de M3 a M8 e a proteção de branch.

## 3. Decisões já tomadas

- O `gh` CLI já está instalado e autenticado no computador de desenvolvimento, então o ZCode
  executa por comando e a pessoa só confere.
- A proteção exige PR e a verificação "Android CI", sem exigir aprovação de outra pessoa, porque
  o projeto tem um contribuidor.

## 4. Tarefas

### M0.17 — Criar labels, milestones e proteção de branch

- **O que:** configurar o repositório no GitHub.
- **Onde:** *Issues* e *Settings*, na interface do GitHub.
- **Arquivos:** nenhum. Este branch não altera o repositório.
- **Como:**
  1. Crie só o que falta, com as cores e descrições da tabela: `tipo: teste` e os
     `épico: contas`, `épico: família`, `épico: notificações` e `épico: configurações`.

     | Nome | Cor | Descrição |
     |---|---|---|
     | `tipo: feature` | `#0E8A16` | Nova funcionalidade |
     | `tipo: bug` | `#D73A4A` | Correção |
     | `tipo: refactor` | `#BFD4F2` | Mudança sem alterar comportamento |
     | `tipo: teste` | `#FBCA04` | Testes |
     | `tipo: chore` | `#C5DEF5` | Build, CI e configuração |
     | `tipo: docs` | `#0075CA` | Documentação |
     | `tipo: spike` | `#D4C5F9` | Investigação com resultado documentado |
     | `prioridade: alta` | `#B60205` | P0 e P1 |
     | `prioridade: baixa` | `#C2E0C6` | P2 |
     | `agente` | `#5319E7` | Executável por um agente de IA |
     | `épico: ia` | `#C5DEF5` | Épico de IA de recibos |
     | `épico: contas` | `#C5DEF5` | Épico de contas e sincronização |
     | `épico: família` | `#C5DEF5` | Épico de família |
     | `épico: notificações` | `#C5DEF5` | Épico de notificações |
     | `épico: configurações` | `#C5DEF5` | Épico de configurações |

  2. Crie os milestones de M3 a M8, sem prefixo da fase no título, como os três que já existem:
     "Despesas e dashboard", "Contas, modo visitante e sincronização",
     "Central de notificações", "Família", "Compartilhamento e configurações" e
     "Qualidade e release".
  3. **Proteção de branch**, em *Settings · Rules · Rulesets · New rulesets · New branch
     ruleset*. Alvo: `main`. Marque *Require a pull request before merging* e, dentro dele,
     *Require status checks to pass* com "Android CI". Marque também *Block force pushes* e
     *Allow deletions* desmarcado. Deixe *Require approvals* em zero.
  4. **Issues de M0:** confira que toda tarefa de M0 tem uma issue (hoje de #2 a #22, mais a do
     M0.22), com a label `agente` e o milestone "Fundação e organização".
- **Critérios de aceitação:**
  - [ ] Um `git push origin main` a partir da máquina local é recusado.
  - [ ] Um PR novo só libera o botão de merge quando "Android CI" passa.
  - [ ] Toda tarefa de M0 tem uma issue, com label, milestone e o caminho da spec.
- **Verificação:** na interface do GitHub. No aparelho: não se aplica.
- **Não fazer:** criar issues para M3 em diante. Elas nascem junto com a spec de cada fase.

## 5. Fora do escopo

- Templates de issue e PR: já em `docs/instrucoes-para-agentes`.
- Quadro no Projects: opcional. Só se ajudar a visualizar.

## 6. Pegadinhas

- No passo de status checks, o nome "Android CI" só aparece na lista depois que o workflow rodou
  pelo menos uma vez. Faça este branch depois do merge de `ci/github-actions`.
- Formulário de issue não pode ter `labels:` com rótulo inexistente. Por isso o formulário não
  declara labels e você escolhe na hora de criar a issue.

## 7. Commits sugeridos

Nenhum. Este branch não altera arquivos.

## 8. Para a pessoa revisar

- Tente um push direto na `main` e veja a recusa.
- Abra um PR de brincadeira com um teste quebrado e veja o merge bloqueado. Feche em seguida.
