# Spec — `docs/avaliacao`

| | |
|---|---|
| Fase | M8 · Prioridade P0 · Tamanho M |
| Depende de | `chore/release`, `test/dispositivos-e-versoes`, `chore/backend-avaliacao` (se houver conta/família) |
| Épico | Entrega para avaliadores |
| Issues | M8.22 (#127), M8.23 (#128), M8.24 (#129) |
| Adequado para | ZCode com a pessoa no loop. A documentação é do agente; contas, dados fictícios finais e revisão do texto são da pessoa. |

## 1. Resultado esperado

Um avaliador que nunca viu o projeto entende o que é o OnCheck, baixa o APK, instala, testa cada
feature com dados fictícios e reporta um problema sem pedir ajuda a quem desenvolveu.

## 2. Contexto

O README atual descreve arquitetura, tecnologias e configuração para desenvolvimento. Isso não
basta para a avaliação: o avaliador não vai clonar nem configurar Firebase/Supabase. Ele precisa
de um caminho de download, requisitos do aparelho, contas de teste e um roteiro verificável.

O arquivo `docs/AVALIACAO.md` já existe como rascunho vivo. Este branch o transforma no guia da
release: atualiza o estado das features, os dados fictícios, as limitações reais medidas em
`test/dispositivos-e-versoes` e o canal de feedback.

**Leia antes de começar**

1. `docs/AVALIACAO.md`: rascunho atual e casos AV-01 a AV-52.
2. `README.md`: o que já é descrito e o que é voltado a desenvolvimento.
3. `docs/RELEASE.md`: nomes de APK, checksum e notas de versão.
4. `docs/testes/dispositivos.md` (criado no branch anterior): limitações reais.
5. `docs/specs/M8/chore-release.md`: o que a release publica.
6. `.github/ISSUE_TEMPLATE/tarefa-para-agente.yml`: estilo dos formulários.

**Estado atual:** `docs/AVALIACAO.md` tem o roteiro por área, com ✅ para o que existe na `main`
e ⏳ para o que ainda é roadmap. Não há pacote de recibos fictícios, template de feedback nem
notas de release. O README já tem uma seção curta de avaliação e links.

## 3. Decisões já tomadas

- O guia externo é `docs/AVALIACAO.md`; o README é a porta de entrada curta, com link.
- O roteiro cobre cada feature entregue, não o roadmap inteiro. O que não entrou aparece como
  limitação, não como teste.
- Dados de teste são fictícios e versionados em `docs/assets/recibos-exemplo/`; recibos reais não
  entram no repositório.
- Feedback por issue do GitHub, com template; segurança por canal privado.
- As notas de release são em português, com versão, checksum, requisitos e limitações.
- Nada de print/GIF com dados pessoais; usar as contas e recibos fictícios.

## 4. Tarefas

### M8.22 — Finalizar o guia e o roteiro de teste

- **O que:** atualizar `docs/AVALIACAO.md` para a release real, com um caso de teste por feature
  entregue e as limitações medidas.
- **Arquivos:** alterar `docs/AVALIACAO.md`; criar `docs/assets/recibos-exemplo/` com os arquivos
  e um `LEIA-ME.md`; opcionalmente criar `docs/assets/avaliacao/` com capturas limpas.
- **Como:**
  1. Troque os estados ⏳ pelo resultado real: entregue e testado, cortado do escopo ou
     limitação conhecida. Remova casos de features que não entram, ou marque claramente como
     fora do escopo da avaliação.
  2. Para cada feature entregue, confirme os passos e o resultado esperado com o APK de release.
     Um caso só entra no guia se outra pessoa consegue executá-lo sem ler código.
  3. Inclua o ID do caso, o requisito (conta, internet, permissão) e o resultado esperado.
  4. Crie 5 a 8 recibos fictícios variados: nítido, amassado, escuro, longo, com total em
     destaque, com data em formato diferente e um que o parser offline consiga ler. Use valores e
     estabelecimentos inventados; nada de dados de pessoas reais. Registre o valor/data esperados
     de cada um.
  5. Atualize requisitos do aparelho, contas de demonstração, privacidade e limitações com o que
     foi medido em `docs/testes/dispositivos.md`.
  6. Confira todos os links relativos e nomes de arquivo.
- **Critérios de aceitação:**
  - [ ] Toda feature entregue tem um caso de teste com ID, passos, resultado e requisito.
  - [ ] Nenhum caso depende de código, Android Studio, Firebase ou Supabase configurado pelo
        avaliador.
  - [ ] Os recibos fictícios abrem no app e os valores esperados batem com o guia.
  - [ ] As limitações reais (Play Integrity, emulador, offline, features cortadas) estão escritas.
  - [ ] Privacidade e canal de feedback estão atualizados.
  - [ ] Os links do guia abrem.
- **Verificação:** seguir o guia inteiro em um aparelho real, do download ao último caso; conferir
  os recibos e os links. A pessoa revisa o texto.
- **Não fazer:** prometer feature que não existe, usar recibo real, esconder limitação conhecida
  ou transformar o guia em documentação de build.
- **Ponto de verificação:** o guia precisa ser executável antes de seguir.

### M8.23 — README final de avaliação

- **O que:** deixar o README pronto para quem chega pelo repositório público, com o download em
  primeiro lugar.
- **Arquivos:** alterar `README.md`; criar ou atualizar `docs/assets/avaliacao/` com capturas,
  GIF e diagrama, sem dados pessoais.
- **Como:**
  1. Primeira seção: o que é o app, para quem é, print/GIF do fluxo principal e botão/link para
     a release mais recente.
  2. Segunda seção: requisitos, instalação em três passos e link para `docs/AVALIACAO.md`.
  3. Depois: arquitetura, tecnologias, configuração para desenvolvimento, testes, documentação,
     licença e privacidade. O avaliador pode parar na segunda seção.
  4. Atualize badges, versão e links. Não use print com despesa real, e-mail real ou nome de
     pessoa.
  5. Inclua o link do vídeo de demonstração, se existir, e o caminho de feedback.
  6. Confira o README em tema claro/escuro e em tela pequena no GitHub.
- **Critérios de aceitação:**
  - [ ] A primeira tela do README responde: o que é, como baixar, como instalar e onde testar.
  - [ ] O link do APK aponta para a release correta e não para artifact de CI.
  - [ ] As capturas/GIF usam dados fictícios e não expõem informação pessoal.
  - [ ] A seção de desenvolvimento não é pré-requisito para o avaliador.
  - [ ] Links de licença, privacidade, segurança e guia abrem.
- **Verificação:** abrir o README renderizado no GitHub, clicar em todos os links e seguir a
  instalação em um aparelho limpo.
- **Não fazer:** encher o README de detalhe interno, usar imagem pesada sem necessidade ou
  duplicar o guia inteiro.
- **Ponto de verificação:** o README precisa levar ao APK em no máximo dois cliques.

### M8.24 — Feedback, notas de release e dados fictícios finais

- **O que:** criar o canal de feedback e o modelo de notas para cada release.
- **Arquivos:** criar `.github/ISSUE_TEMPLATE/feedback-avaliacao.yml` e
  `docs/notas-de-release.md` (modelo); atualizar `docs/AVALIACAO.md` e `README.md`.
- **Como:**
  1. Crie um issue form com: versão do app, aparelho, versão do Android, caso de teste, passos,
     esperado, acontecido, anexo opcional e aviso para não enviar dados pessoais.
  2. Inclua um campo para confirmar que o teste foi em celular real com Play Services quando o
     problema for de IA.
  3. Crie o modelo de notas: título, versão, data, APK/checksum, o que entrou, o que ficou de
     fora, limitações, requisitos, contas de demonstração e links.
  4. Atualize o guia e o README com o link do template e o aviso de segurança.
  5. Teste o formulário na interface do GitHub (quando o repositório permitir) e confira os
     campos obrigatórios.
- **Critérios de aceitação:**
  - [ ] O template de feedback aparece na aba Issues e tem os campos necessários.
  - [ ] O template avisa para não colar dados pessoais, tokens ou recibos reais.
  - [ ] O modelo de notas cobre versão, checksum, features, limitações e links.
  - [ ] O avaliador consegue reportar sem e-mail pessoal do mantenedor.
- **Verificação:** abrir o formulário, criar uma issue de teste e fechá-la; renderizar o modelo
  de notas; conferir os links no guia.
- **Não fazer:** pedir dados sensíveis no formulário, usar issue pública para vulnerabilidade ou
  criar um template que exija conta em serviço externo.
- **Ponto de verificação:** teste o formulário antes de seguir.

## 5. Fora do escopo

- Implementar features que o guia descreve: cada uma pertence ao branch dela.
- Publicar a release: pertence a `chore/release`.
- Abrir o repositório: pertence a `chore/repositorio-publico`.
- Criar vídeo profissional de marketing.

## 6. Pegadinhas

- O guia pode envelhecer entre a escrita e a release; atualize na mesma PR da release.
- Print de emulador não prova IA; se usar print, diga o que ele mostra.
- Recibo fictício precisa ser legível e não pode conter nome/e-mail de pessoa real.
- O GitHub renderiza Markdown de forma diferente do Android Studio; confira no navegador.
- Issue template com campo de anexo não aceita upload direto; oriente a colar imagem na issue.

## 7. Commits sugeridos

```text
docs(avaliacao): finalizar roteiro e recibos ficticios          refs #n
docs(readme): colocar download e instalacao em primeiro lugar   refs #n
docs(avaliacao): criar template de feedback e notas de release  refs #n
```

## 8. Para a pessoa revisar

- Revisar o texto do guia e as contas/recibos de demonstração.
- Seguir o roteiro em um aparelho limpo, como se fosse avaliador.
- Conferir o README renderizado e o template de feedback.
- Aprovar as notas da primeira release.
