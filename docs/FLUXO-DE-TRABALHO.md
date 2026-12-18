# Fluxo de trabalho com agentes de IA

Este documento é para pessoas. Agentes leem o [`AGENTS.md`](../AGENTS.md) e as specs; aqui está
como despachar trabalho para eles, revisar o que produzem e manter as instruções em dia.

## 1. Os três níveis de instrução

| Arquivo | Quem lê | O que contém | Tamanho |
|---|---|---|---|
| [`AGENTS.md`](../AGENTS.md) | Todo agente, em toda tarefa | Regras que valem sempre: comandos, padrões de código, Git, o que não fazer | Até duas páginas, genérico |
| `docs/specs/<fase>/<branch>.md` | O agente que executa o branch | O que implementar, em qual arquivo, como verificar | Um arquivo por branch |
| A issue no GitHub | O agente que executa a tarefa | Uma tarefa da spec, com critério de aceitação e verificação | Curta, e aponta para a spec |

O [`ROADMAP.md`](ROADMAP.md) é o mapa: fases, ordem, dependências e decisões de arquitetura.

A entrega para avaliadores tem três documentos próprios: [`AVALIACAO.md`](AVALIACAO.md) (guia
externo e roteiro por feature), [`RELEASE.md`](RELEASE.md) (assinatura e publicação do APK) e
[`REPOSITORIO-PUBLICO.md`](REPOSITORIO-PUBLICO.md) (auditoria e virada pública).

As fases M0 a M2, o `feat/dashboard-home`, o
`feat/detalhe-despesa-itens`, o `feat/gps-localizacao` e os branches de entrega de M8 (M8.11 em
diante) já têm spec. Os
seguintes ganham spec na véspera de começar,
com o prompt da seção 4. Spec escrita contra código que ainda não existe envelhece e passa a
enganar o agente, e é por isso que não vale escrever tudo de uma vez.

## 2. O loop, a cada branch

1. **Escolha** o próximo branch na ordem do roadmap e confira se as dependências já estão na `main`.
2. **Confira a spec** em `docs/specs/<fase>/<branch>.md`. Se não existir, gere antes de qualquer código.
3. **Crie as issues**: use o formulário "Tarefa para agente" e crie uma issue por tarefa da spec,
   com a label `agente` e o milestone da fase. Nas fases seguintes, faça o mesmo quando a spec da
   fase estiver pronta.
4. **Despache.** Para o Copilot, atribua a issue a `@Copilot` (seção 6). Para o ZCode, mande o prompt (seção 4 e seção 7).
5. **Revise** com a checklist da seção 5.
6. **Mergee** com *rebase and merge* e feche as issues.
7. **Atualize a avaliação.** Se o branch entregou uma feature visível, o caso de teste em
   `docs/AVALIACAO.md` entra no mesmo PR. Feature sem roteiro não está pronta para a release.
8. **Ensine.** Se o agente errou por falta de instrução, transforme a correção em regra. Erro que vale para o projeto inteiro vira linha no `AGENTS.md`; erro daquele branch vira linha em "Pegadinhas" da spec.

## 3. Qual agente para qual branch

A documentação do GitHub recomenda não dar ao Copilot coding agent, sozinho, refactors amplos,
código com dependências antigas, lógica de negócio substancial nem trabalho de autenticação e
segurança. Isso cobre parte de M4 e M6. O jeito de contornar é fazer a spec resolver o desenho:
quando a spec traz a interface e a tabela de casos de teste, o agente só implementa.

| Fase | Copilot sozinho | ZCode com você | Só com você no loop |
|---|---|---|---|
| M0 | Nenhum. O ambiente de build do Copilot só passa a existir com `ci/github-actions` na `main`. | Os nove, com o ZCode. Quatro porque o trabalho já existe no seu computador e o Copilot só enxerga o GitHub; os outros quatro para o ambiente dele ficar pronto antes da primeira issue. `fix/ia/modelo-do-gemini` também: a troca é uma linha, mas a prova é no emulador. | `chore/labels-e-milestones`, se você não instalar o `gh` |
| M1 | `feat/icone-adaptativo`, `feat/tema-material3`, `refactor/strings-recursos`, `feat/splash-screen` | `feat/navegacao-inferior`, `feat/cadastro-manual-despesa`, `feat/editar-excluir-despesa` | |
| M2 | `feat/ia/revisao-inteligente` (só M2.20 e M2.21) | `feat/ia/saida-estruturada`, `feat/ia/ocr-ml-kit`, `feat/ia/pipeline-hibrido`, `feat/ia/revisao-inteligente` (M2.18 e M2.19), `feat/ia/foto-do-recibo` | `feat/ia/migracao-firebase-ai` (cria o projeto Firebase), `spike/benchmark-extracao` (dataset e execução) |
| M3 a M9 | Recursos, telas simples, exportação, configurações, estados vazios, acessibilidade, testes com casos já dados, documentação, guia do avaliador | Tudo que toca migration do Room, navegação, armazenamento de fotos, workflow de release e backend de avaliação. Em M9, isso inclui o modelo do evento e as telas | Contas e login (M4), motor de sync (M4.26), políticas de RLS, exclusão de conta, regras da família (M6.3, M6.14 a M6.16), evento da família (M9.15 a M9.18), assinatura, keystore, Play Console/App Check, virada do repositório para público e política de privacidade |

O Copilot só recebe a primeira issue depois que a `main` tiver `AGENTS.md`, as specs e o
workflow de ambiente dele. Até lá, tudo é com o ZCode. A primeira issue para o Copilot é
`feat/icone-adaptativo` (M1.1 a M1.3).

## 4. Prompts prontos

### Para gerar a spec de um branch que ainda não tem

```text
Crie a spec do branch `<branch>` (fase Mx) do OnCheck e salve em docs/specs/Mx/<branch>.md,
usando o modelo docs/specs/_template.md.

Fontes: a seção deste branch e suas dependências em docs/ROADMAP.md, as decisões da seção 2 do
roadmap e o código que existe hoje na main. Leia os arquivos reais: a spec só pode citar caminho
que existe, ou marcado como "criar".

Regras da spec:
- Cada tarefa precisa ser executável por um agente sem fazer perguntas: arquivos, passos,
  assinaturas onde o desenho importar, critérios de aceitação verificáveis e comandos de
  verificação.
- Lógica de negócio vira tabela de casos de teste (entrada e saída) antes de virar código.
- Diga explicitamente o que está fora do escopo e a qual branch pertence.
- Preencha "Adequado para" e justifique em uma linha.
- Não invente API: onde não tiver certeza do método exato de uma biblioteca, escreva
  "confirmar na documentação" na tarefa.

Ao terminar, me mostre o resumo das tarefas e as dúvidas que precisam de decisão minha. Não
implemente nada ainda.
```

### Para o Copilot coding agent (vai no corpo da issue)

O agente do Copilot não cria issues: você cria a issue com este texto, pelo formulário "Tarefa
para agente", e a atribui a `@Copilot`. O corpo da issue é o prompt.

```text
Implemente a spec `docs/specs/<fase>/<branch>.md`, tarefas <códigos>.

Antes de escrever código, leia `AGENTS.md` na raiz e siga as regras dele durante toda a tarefa.
Depois leia a spec inteira e os arquivos que ela lista em "Leia antes de começar".

Faça as tarefas na ordem. Ao fim de cada uma, rode os comandos de "Verificação" dela. Se um
comando falhar, corrija antes de seguir.

Não faça nada que esteja em "Não fazer" nem em "Fora do escopo" da spec.

Abra o PR preenchendo o template do repositório: o que mudou, cada comando executado com a
última linha da saída, as decisões tomadas por conta própria e o que a pessoa precisa conferir
no aparelho.
```

### Para dar uma tarefa ao ZCode

```text
Vamos trabalhar no branch `<branch>` do OnCheck.

1. Leia AGENTS.md na raiz e siga as regras dele durante toda a tarefa.
2. Leia a spec docs/specs/<fase>/<branch>.md inteira. Depois leia os arquivos listados em
   "Leia antes de começar".
3. Antes de escrever código, me mostre em até 10 linhas: o que entendeu do resultado esperado,
   as tarefas na ordem, e qualquer dúvida ou contradição entre a spec e o código. Espere eu
   responder.
4. Depois implemente uma tarefa por vez, na ordem da spec. Ao fim de cada uma, rode os comandos
   de "Verificação" dela, faça um commit seguindo as convenções e me resuma em 3 linhas o que
   mudou.
5. Não avance para a próxima tarefa enquanto a anterior não passar na verificação.
6. Quando a verificação pedir tela, confira você mesmo no emulador, como diz o AGENTS.md, e
   cite no PR o caminho de cada captura.
7. Ao terminar, rode a verificação final do branch e me entregue: a lista de commits, cada
   comando executado com a última linha da saída, as decisões que tomou por conta própria e o
   que preciso conferir. Só depois do meu ok faça o push, e me entregue o PR aberto ou, sem o
   `gh`, o link de abrir o PR com o texto pronto para colar.
```

### Para um segundo agente revisar o PR contra a spec

```text
Revise o PR #N contra a spec docs/specs/<fase>/<branch>.md e o AGENTS.md. Não corrija nada;
só relate.

Verifique nesta ordem:
1. A spec foi cumprida por inteiro: cada critério de aceitação, um por um.
2. O diff contém só o que a spec pede.
3. Os testes novos falham se a implementação quebrar. Não valem testes que sempre passam.
4. Os comandos de verificação foram executados e as saídas estão no PR.
5. Os padrões do AGENTS.md: camadas, Room e migration, strings, coroutines, dinheiro em centavos.
6. Riscos: dado inventado, TODO, código morto, segredo, API que não existe.

Para cada problema, diga a gravidade (bloqueante, importante ou detalhe), o arquivo e a linha,
o que está errado e o que a spec ou o AGENTS.md diz a respeito. Termine com um veredito:
aprovar, ajustar ou refazer.
```

## 5. Checklist de revisão de um PR feito por IA

1. O PR cita as issues do branch e a spec, e cada critério de aceitação foi atendido, um por um.
2. Os comandos de verificação aparecem com a saída real, e não "deveria funcionar".
3. O diff contém só arquivos do escopo. Conferir com `git diff --stat main...HEAD`.
4. Os testes novos são reais: quebre a implementação de propósito e veja o teste falhar.
5. Se mudou uma entidade do Room: versão nova, migration, schema exportado e teste de migration.
6. Texto novo está em `strings.xml`, e não há regra de negócio dentro de composable.
7. Nenhum segredo, `local.properties`, `.idea/` ou binário entrou no commit.
8. Nada foi desabilitado para o build passar: teste, lint, `@Suppress`.
9. Quando o PR cita capturas de tela do emulador, abra os arquivos em `capturas/<branch>/` e
   confira contra o que a spec pede. Repita no seu aparelho quando for o caso.
10. Se o agente repetiu um erro que você já tinha corrigido, vire regra (seção 2, passo 8).
11. Se a feature é visível ao usuário, o caso de teste em `docs/AVALIACAO.md` foi atualizado. Se
    a release já existe, o fluxo foi conferido no APK de release; antes disso, a verificação de
    release ficou registrada como pendência.
12. Se o PR mexeu em release, App Check, backend de avaliação ou documentação pública, os
    runbooks `RELEASE.md` e `REPOSITORIO-PUBLICO.md` continuam verdadeiros.

## 6. Copilot coding agent

- **O que ele não faz:** não cria issues. Você cria a issue, com o texto da seção 4, e atribui.
- **Começar:** atribua a issue a `@Copilot` no campo *Assignees*. Ele abre um PR de rascunho.
- **Iterar:** comente `@Copilot` no PR. Reúna vários pedidos em *Start a review*, para ele tratar tudo de uma vez.
- **Onde roda:** numa máquina do GitHub Actions. Ele não vê o seu computador, não testa em aparelho e não tem os seus segredos. Por isso a conferência visual é sua.
- **Ambiente:** o Android SDK só existe lá por causa do `.github/workflows/copilot-setup-steps.yml` (M0.15), que precisa estar na `main`. Sem ele, o agente não consegue compilar nem testar.
- **O que ele lê:** `AGENTS.md` na raiz e a issue. Ele não recebe o histórico desta conversa, então tudo o que importa precisa estar em um desses dois lugares.
- **Nome do branch:** o dele tem o prefixo `copilot/` e é automático, sem configuração. O nome do branch do roadmap vai no título do PR. Não vale renomear.
- **Ponto de partida:** ele trabalha a partir da `main`. O que ainda está só no seu computador ele não vê: isso vai primeiro para o ZCode.
- **Limite:** uma sessão de agente tem tempo limitado. Se a tarefa é grande, divida em mais issues.

## 7. ZCode

- **Onde roda:** no seu computador. Vê arquivos sem commit, compila e testa com o `JAVA_HOME` indicado em `AGENTS.md`, e confere tela no emulador, guardando as capturas em `capturas/<branch>/`.
- **O que ele faz melhor:** os branches cujo trabalho já existe no seu computador, os que tocam migration do Room, e tudo em que a verificação depende de aparelho.
- **Como despachar:** pelo prompt da seção 4, indicando a spec ou a issue. Ele só faz `push` depois do seu ok.
- **Issues do GitHub:** o repositório é privado durante o desenvolvimento e será público na entrega. Enquanto estiver privado, sem o `gh` CLI o ZCode não lê as issues que você criar nem abre PRs: ele entrega o link de abrir o PR com o texto pronto para colar. Com o `gh` instalado e autenticado, ele lê a issue, cria labels, milestones e issues a partir das specs, e abre o PR sozinho.
- **Criar issues do roadmap:** use o formulário "Tarefa para agente" na interface do GitHub. Crie
  uma issue para cada tarefa das specs, inclusive nos branches de entrega de M8 (por exemplo,
  M8.11 e M8.12 em issues separadas), com a label `agente` e o milestone da fase. O script de
  sincronização mencionado em versões anteriores deste documento não existe; não rode nem o
  referencie em novos procedimentos.
- **Instalar o `gh`:** `winget install --id GitHub.cli` no terminal e, depois, `gh auth login`.

## 8. Manter as instruções vivas

- `AGENTS.md` fica genérico e curto. Detalhe de tarefa vai na spec.
- Quando um branch termina, confira se a spec ainda descreve o que foi entregue. Se o PR desviou de propósito, atualize a spec no mesmo PR.
- Quando uma fase fecha, gere as specs da fase seguinte com o prompt da seção 4.

## 9. Entrega para avaliadores

A ordem de entrega é a da seção 2.5 do roadmap:

1. Fechar M0 a M7, com as features que forem entrar na avaliação.
2. Fazer a IA funcionar no APK de release fora da Play Store
   (`feat/ia/app-check-producao`), com App Check e Play Integrity.
3. Preparar a release assinada e o rascunho (`chore/release`), sem publicar ainda.
4. Deixar o backend de avaliação no ar, com dados fictícios (`chore/backend-avaliacao`).
5. Rodar a matriz de aparelhos e o smoke test no APK do rascunho
   (`test/dispositivos-e-versoes`).
6. Atualizar o guia do avaliador e o README (`docs/avaliacao`).
7. Publicar a release (M8.16), com o guia e o checksum conferidos.
8. Auditar e abrir o repositório (`chore/repositorio-publico`).

Nenhum passo publica segredo, APK de debug ou dado pessoal. A release só é divulgada depois do
smoke test em aparelho real e da confirmação de que o APK baixado do rascunho instala. O download
anônimo é conferido no passo 8, quando o repositório fica público. A visibilidade do repositório
só muda depois que os passos anteriores estiverem verificados.

## Referências

- Copilot coding agent, melhores práticas para tarefas: <https://docs.github.com/en/copilot/how-tos/agents/copilot-coding-agent/best-practices-for-using-copilot-to-work-on-tasks>
- Copilot coding agent, ambiente de desenvolvimento: <https://docs.github.com/copilot/how-tos/use-copilot-agents/coding-agent/customize-the-agent-environment>
- Instruções de repositório para o Copilot (`AGENTS.md` e equivalentes): <https://docs.github.com/en/copilot/how-tos/configure-custom-instructions/add-repository-instructions>
