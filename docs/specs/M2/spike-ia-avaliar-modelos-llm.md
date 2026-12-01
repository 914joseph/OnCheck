# Spec — `spike/ia/avaliar-modelos-llm`

| | |
|---|---|
| Fase | M2 · Prioridade P2 · Tamanho P |
| Depende de | `spike/benchmark-extracao` |
| Épico | IA de recibos |
| Issues | M2.25 (#100) |
| Adequado para | ZCode com a pessoa no loop. A seleção de recibos de teste e a decisão de trocar o modelo precisam de revisão humana. |

## 1. Resultado esperado

Uma comparação reproduzível indica se algum modelo suportado pelo Firebase AI Logic melhora a
extração de recibos em relação ao modelo atual, sem mudar o modelo usado pelo app.

## 2. Contexto

O app usa `gemini-3.5-flash-lite`. Uma tentativa manual com `gemini-3.8-flash` falhou com a
mensagem genérica do app, mas não registrou o tipo nem o status da exceção; portanto, não é
possível distinguir indisponibilidade temporária de incompatibilidade ou outro erro. Este spike
mede modelos candidatos com a mesma entrada e registra falhas de forma segura.

**Leia antes de começar**

1. `docs/ROADMAP.md`: decisão de arquitetura para IA e branch `spike/benchmark-extracao`.
2. `docs/specs/M2/feat-ia-migracao-firebase-ai.md`: configuração Firebase AI Logic, prompt e schema.
3. `app/src/main/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzer.kt`: modelo atual e
   construção da requisição.

**Estado atual:** `GeminiReceiptAnalyzer` usa `gemini-3.5-flash-lite`, um prompt dinâmico e saída
JSON estruturada. A interface do usuário converte exceções desconhecidas em mensagem genérica;
detalhes técnicos não são exibidos ao usuário.

## 3. Decisões já tomadas

- Manter o provedor Gemini Developer API via Firebase AI Logic, comparando apenas modelos
  compatíveis com essa integração.
- Reutilizar o conjunto de dados preparado por `spike/benchmark-extracao`; imagens e dados
  pessoais não entram no Git nem nos relatórios.
- Este spike produz evidências e uma recomendação; qualquer troca do modelo do app exige uma
  mudança separada.

## 4. Tarefas

### M2.25 — Comparar modelos LLM para recibos

- **O que:** comparar o modelo atual com candidatos suportados pelo Firebase AI Logic.
- **Arquivos:** criar `docs/benchmarks/modelos-llm.md`; alterar código de teste/ferramentas somente
  se necessário para executar a mesma requisição com modelos configuráveis.
- **Como:**
  1. Escolher pelo menos um modelo candidato listado como suportado pelo Firebase AI Logic.
  2. Executar baseline e candidatos sobre o mesmo conjunto de recibos, usando o mesmo prompt,
     schema, backend e condições de rede.
  3. Registrar por modelo os acertos exatos de estabelecimento, valor, data e categoria, latência,
     número de tentativas e falhas técnicas (classe/código de status, quando disponível).
  4. Manter imagens, recibos reais, chaves, tokens e mensagens que contenham dados pessoais fora
     do repositório. Não registrar conteúdo de requisição nem resposta em logs de produção.
  5. Documentar limitações, data da execução e recomendação. Não trocar o modelo de produção neste
     branch.
- **Critérios de aceitação:**
  - [ ] O relatório compara o modelo atual e pelo menos um candidato nas mesmas entradas e
    condições.
  - [ ] Acerto por campo, latência e falhas técnicas estão documentados sem dados pessoais.
  - [ ] A recomendação explica se há evidência suficiente para propor uma troca; o modelo de
    produção não foi alterado.
- **Verificação:** revisar `docs/benchmarks/modelos-llm.md` e repetir ao menos uma chamada por
  modelo para confirmar que a configuração registrada é reproduzível.
- **Não fazer:** trocar de provedor, habilitar billing sem aprovação, incluir recibos ou dados
  pessoais no Git, nem mudar o modelo padrão do app.

## 5. Fora do escopo

- Substituir o modelo em produção: requer issue e PR separados após revisar os resultados.
- Comparar pipelines de imagem, OCR ou estratégias híbridas: `spike/benchmark-extracao`.
- Diagnóstico de erro visível ao usuário ou telemetria de produção.

## 6. Pegadinhas

- Um erro genérico no app não prova que o modelo esteja indisponível; registre o tipo e o status
  técnico sem expor conteúdo da requisição.
- Capacidade e latência do serviço podem variar; não conclua com base em uma única tentativa.
- Modelos podem mudar de disponibilidade, alias ou estágio; registre o identificador exato e a
  data da execução.

## 7. Commits sugeridos

```text
test(ia): comparar modelos de análise de recibos
docs(ia): registrar resultados do benchmark de modelos
```

## 8. Para a pessoa revisar

- Confira se cada modelo recebeu exatamente as mesmas imagens, instruções e schema.
- Verifique a recomendação e confirme que nenhum recibo ou dado pessoal foi versionado.
