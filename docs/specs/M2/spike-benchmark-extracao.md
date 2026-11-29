# Spec — `spike/benchmark-extracao`

| | |
|---|---|
| Fase | M2 · Prioridade P1 · Tamanho M |
| Depende de | `feat/ia/pipeline-hibrido` (já na `main`) |
| Épico | IA de recibos |
| Issues | M2.15, M2.16, M2.17 |
| Adequado para | Só com a pessoa no loop. O dataset é seu e a medição roda no aparelho. O ZCode prepara a planilha, calcula e escreve o relatório. |

## 1. Resultado esperado

Uma decisão sobre o modo padrão de extração, baseada em números de recibos reais, registrada num
ADR. Spike não deixa código de produção.

## 2. Contexto

O pipeline tem três modos, e o padrão é imagem com texto do OCR em apoio. Isso é uma hipótese:
mandar o texto junto pode ajudar o modelo, pode não mudar nada, e pode confundi-lo quando o OCR
erra. A seção 2.1 do roadmap pede que isso seja medido antes de virar desenho definitivo.

**Leia antes de começar**

1. `docs/ROADMAP.md`: seção 2.1.
2. `docs/specs/M2/feat-ia-pipeline-hibrido.md`: o que cada modo faz.
3. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt`: o toque longo que
   troca o modo em build depurável.

**Estado atual:** os três modos existem e nenhum foi comparado.

## 3. Decisões já tomadas

- Spike produz documento, não código. A única mudança de código admitida é trocar o modo padrão
  numa constante, e só se a decisão mandar.
- As fotos ficam fora do repositório: são notas com dados pessoais.
- A regra de decisão está escrita em M2.17, antes da medição, para não ajustar a conclusão ao
  resultado.

## 4. Tarefas

### M2.15 — Dataset

- **O que:** reunir e catalogar os recibos de teste. A pessoa faz; o ZCode cria a planilha.
- **Arquivos:** criar `docs/benchmarks/README.md` e `docs/benchmarks/modelo-resultados.csv`.
- **Como:**
  1. **A pessoa:** fotografar de 20 a 30 notas, nesta composição sugerida: 8 nítidas, 6
     amassadas ou tortas, 4 escuras ou com pouco contraste, 4 longas (mais de 30 linhas), e 4 de
     tipos variados (posto, farmácia, bar, recibo de cartão). Cobrir nome, CPF e número do cartão.
     Salvar numa pasta fora do repositório, numeradas `01.jpg` a `30.jpg`.
  2. **O ZCode:** `modelo-resultados.csv` com o cabeçalho:

     ```csv
     id;tipo;valor_correto;data_correta;estabelecimento_correto;categoria_correta;modo;valor_lido;data_lida;estabelecimento_lido;categoria_lida;valor_ok;data_ok;categoria_ok;ocr_ms;total_ms
     ```

     Uma linha por recibo e por modo. `tipo` é `nitida`, `amassada`, `escura`, `longa` ou `variada`.
  3. **A pessoa:** preencher as colunas `_correto` olhando cada nota.
- **Critérios de aceitação:**
  - [ ] Nenhuma foto de recibo entrou no repositório.
  - [ ] A planilha tem a coluna `_correto` preenchida para todos os recibos.
- **Verificação:** `git status` sem imagem nova. No aparelho: não se aplica.
- **Não fazer:** commitar foto de recibo, nem versão reduzida.

### M2.16 — Medição

- **O que:** rodar cada recibo nos três modos e anotar. A pessoa executa no aparelho; o ZCode
  orienta e confere a planilha.
- **Arquivos:** alterar `docs/benchmarks/modelo-resultados.csv`.
- **Como:**
  1. Build depurável instalado, com internet estável pelo Wi-Fi.
  2. Para cada modo (`imagem com texto`, `só imagem`, `só texto`, na ordem): trocar com o toque
     longo no título do scanner, escanear as notas na ordem, e anotar o que apareceu na revisão.
  3. `ocr_ms` sai do logcat (filtro `OnCheckOcr`). `total_ms` é cronometrado à mão, do clique em
     "Tirar foto" até a revisão abrir.
  4. Repetir a coluna `imagem com texto` em modo avião, só para registrar como o fallback offline
     se sai. Vai numa segunda aba ou num arquivo `offline.csv` com o mesmo cabeçalho.
- **Critérios de aceitação:**
  - [ ] Toda combinação de recibo e modo tem uma linha, ou está marcada como `falhou`.
  - [ ] O nome do modelo e a data estão anotados no topo do relatório.
- **Verificação:** o ZCode confere a planilha: sem célula vazia nas colunas `_ok`.
- **Não fazer:** trocar o prompt no meio da medição. Mudar o modelo.

### M2.17 — Relatório e decisão

- **O que:** calcular, escrever o relatório e registrar a decisão.
- **Arquivos:** criar `docs/benchmarks/extracao-de-recibos.md` e
  `docs/adr/0002-modo-padrao-de-extracao.md`; se a decisão mandar trocar o padrão, alterar a
  constante em `app/src/main/java/com/oncheck/app/domain/receipt/ReceiptAnalysisCoordinator.kt`.
- **Como:**
  1. Acerto exato por campo e por modo: valor (igual ao centavo), data (igual ao dia), categoria
     (igual ao id). Estabelecimento fica fora do cálculo: é julgamento. Comente à parte.
  2. Latência média por modo, separando o tempo do OCR.
  3. Resultado do modo offline: em quantas notas ele devolveu valor e estabelecimento.
  4. A regra de decisão, aplicada na ordem:
     - "Imagem com texto" ganha de "só imagem" por três pontos percentuais ou mais em valor ou
       em data: o padrão fica "imagem com texto".
     - A diferença é menor que três pontos: fica "imagem com texto" se ele custar menos de meio
       segundo a mais; senão fica "só imagem", e o OCR continua só para validar e para o modo
       offline.
     - "Só imagem" ganha por três pontos ou mais: o padrão vira "só imagem", e o OCR continua só
       para validar e para o modo offline.
     - "Só texto" nunca vira padrão: existe para medir quanto a imagem ajuda.
  5. O ADR tem: contexto, os números, a regra, a decisão, e o que faria a decisão ser revista.
- **Critérios de aceitação:**
  - [ ] O relatório tem a tabela de acerto por campo e por modo.
  - [ ] O ADR cita a regra e o número que acionou cada etapa dela.
  - [ ] Se o padrão mudou, `./gradlew :app:testDebugUnitTest` passa e o PR lista a troca.
- **Verificação:** uma pessoa lê o relatório e chega à mesma decisão só com os números.
- **Não fazer:** concluir com base em "pareceu melhor". Esconder notas em que todos os modos
  falharam.

## 5. Fora do escopo

- Melhorar o prompt: vira issue a partir dos erros encontrados.
- Medir custo em reais: não dá para estimar com precisão de dentro do app.

## 6. Pegadinhas

- Vinte notas é pouco. Diferença de um ou dois acertos não significa nada; por isso a regra usa
  três pontos e uma margem de tempo.
- O modo "só texto" depende só do OCR. Se o OCR falhou na foto, ele falha também: isso mede o OCR,
  não o modelo.
- Resultado de revisão editado não conta. Anote o que apareceu antes de qualquer correção.
- A ordem das notas deve ser a mesma nos três modos, senão a comparação por nota se perde.

## 7. Commits sugeridos

```text
docs(benchmark): dataset e planilha de resultados
docs(benchmark): relatorio de extracao de recibos
docs(adr): modo padrao de extracao
```

## 8. Para a pessoa revisar

- O dataset cobre as cinco situações, ou o relatório diz o que faltou.
- A conta do relatório bate com a planilha em pelo menos três linhas conferidas à mão.
