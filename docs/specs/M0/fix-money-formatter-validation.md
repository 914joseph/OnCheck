# Spec — `fix/money-formatter-validation`

| | |
|---|---|
| Fase | M0 · Prioridade P1 · Tamanho P |
| Depende de | `refactor/modelo-de-dados-sync` (já na `main`) |
| Épico | — |
| Issues | M0.23 · #75 |
| Adequado para | ZCode com a pessoa no loop. A correção é pequena, mas afeta valores financeiros. |

## 1. Resultado esperado

Entradas monetárias malformadas são rejeitadas, sem alterar a interpretação dos formatos válidos
nem o arredondamento já definido.

## 2. Contexto

`MoneyFormatter.centsFromText` é usado tanto na entrada digitada quanto no valor retornado pela IA.
Remover qualquer `R` ou `$` e descartar todos os pontos antes de interpretar a vírgula pode
transformar uma entrada inválida em outro valor. A validação deve proteger a conversão sem mudar
as regras pt-BR existentes.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/domain/model/MoneyFormatter.kt`: parser de valores e
   conversão exata para centavos.
2. `app/src/test/java/com/oncheck/app/domain/model/MoneyFormatterTest.kt`: casos válidos,
   arredondamento e entradas inválidas.
3. `docs/ROADMAP.md`: tarefa M0.23 e decisão de armazenar dinheiro em centavos.

**Estado atual:** o parser trata vírgula como separador decimal e ponto como separador de milhar
quando há vírgula, mas precisa rejeitar agrupamentos malformados e símbolos de moeda fora do
prefixo `R$`.

## 3. Decisões já tomadas

- Manter os formatos válidos já cobertos pelos testes e o arredondamento `HALF_UP`.
- Remover espaços antes da análise; aceitar `R$` somente como prefixo.
- Com vírgula, validar grupos de milhar de três dígitos; sem vírgula, um ponto continua sendo
  separador decimal.
- Retornar `null` para texto que não forme um valor válido. Não alterar entidades, valores em
  centavos ou outras camadas.

## 4. Tarefas

### M0.23 — Rejeitar formatos monetários malformados

- **O que:** validar o agrupamento de milhares e a posição do símbolo monetário.
- **Arquivos:** alterar `app/src/main/java/com/oncheck/app/domain/model/MoneyFormatter.kt` e
  `app/src/test/java/com/oncheck/app/domain/model/MoneyFormatterTest.kt`.
- **Como:** preservar os formatos válidos e rejeitar entradas ambíguas ou com caracteres de moeda
  em posições inesperadas.

  | Entrada | Resultado |
  |---|---|
  | `1.234,56` | `123456L` |
  | `12.34` | `1234L` |
  | `R$ 12,34` | `1234L` |
  | `12` | `1200L` |
  | `1.23,45` | `null` |
  | `1R2` | `null` |
  | `12R$` | `null` |
  | `$12` | `null` |

- **Critérios de aceitação:**
  - [ ] Os formatos válidos continuam convertendo para os centavos esperados.
  - [ ] Entradas inválidas não são reinterpretadas como outros valores.
  - [ ] `MoneyFormatterTest` e as verificações do projeto passam.
- **Verificação:**
  `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`.
  Não há conferência de interface nesta tarefa.
- **Não fazer:** alterar a formatação da data, criar máscara de entrada, mudar regras de
  arredondamento ou alterar o modelo de dados.
- **Ponto de verificação:** rode os três comandos antes de concluir.

## 5. Fora do escopo

- Máscara de valor durante a digitação: `feat/ia/revisao-inteligente`.
- Formato de data mostrado no campo: também pertence a `feat/ia/revisao-inteligente`.
- Alterações de persistência ou migrações Room.

## 6. Pegadinhas

- Sem vírgula, `12.34` é decimal, não separador de milhar.
- Com vírgula, pontos só são separadores de milhar se os grupos seguintes tiverem três dígitos.
- O prefixo `R$` não pode ser removido de posições arbitrárias do texto.

## 7. Commits sugeridos

```text
fix(domain): rejeitar formatos monetários malformados

Evita interpretar entradas malformadas como outro valor.
Refs #75
```

## 8. Para a pessoa revisar

- Confirme que `1.234,56` continua sendo R$ 1.234,56 e que `1.23,45` não vira outro valor.
- Confira que entradas válidas sem símbolo e com `R$` continuam funcionando.
