# Spec — `<nome-do-branch>`

| | |
|---|---|
| Fase | Mx · Prioridade Px · Tamanho P, M ou G |
| Depende de | `<branch>` (já na `main`) |
| Épico | Nome do épico, ou "—" |
| Issues | Mx.1, Mx.2 (no GitHub: #_, #_) |
| Adequado para | Copilot sozinho · ZCode com a pessoa no loop · Só com a pessoa no loop. Justifique em uma linha. |

## 1. Resultado esperado

Uma frase: o que é verdade depois deste branch que não era antes.

## 2. Contexto

Por que este branch existe, em três a seis linhas. Ligue com a seção do roadmap.

**Leia antes de começar** (nesta ordem):

1. `caminho/do/arquivo.kt`: o que observar nele.
2. `docs/ROADMAP.md`: seção ou decisão que este branch segue.

**Estado atual:** o que o código faz hoje, com caminhos e nomes reais.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, de um spike ou da pessoa.

- Escolha: motivo em uma linha.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### Mx.n — Título

- **O que:** frase no imperativo, específica.
- **Arquivos:** criar `...`; alterar `...`.
- **Como:** passos numerados. Assinaturas e trechos de interface onde o desenho importar.
  Onde houver regra de negócio, tabela de casos de teste (entrada e saída esperada).
- **Critérios de aceitação:**
  - [ ] Afirmação verificável.
- **Verificação:** comandos e resultado esperado. O que a pessoa confere na tela.
- **Não fazer:** o que é tentador e está fora.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- O que parece relacionado e pertence a outro branch: diga qual.

## 6. Pegadinhas

- Erro provável de um agente nesta tarefa: API que muda de nome, diferença entre plataformas,
  formato de número e data em pt-BR, thread, migration do Room.

## 7. Commits sugeridos

```text
tipo(escopo): mensagem        refs #n
```

## 8. Para a pessoa revisar

- Caminho de tela e o que deveria acontecer. Onde um erro passaria despercebido.
