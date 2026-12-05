# Benchmarks de extração de recibos

Este diretório reúne os artefatos de medição da extração de dados de recibos (OCR local com ML Kit e interpretação com Gemini via Firebase AI Logic).

## Arquivos

- `modelo-resultados.csv`: resultados das 30 notas do dataset nos três modos de extração (`imagem com texto`, `só imagem` e `só texto`), com gabarito (`*_correto`), valores extraídos (`*_lido`), flags de acerto (`*_ok`) e latências (`ocr_ms`, `total_ms`).
- `offline.csv`: resultados do modo `imagem com texto` executado sem conexão com a internet (fallback offline via `OfflineReceiptParser`), usando o mesmo cabeçalho de `modelo-resultados.csv`.
- `extracao-de-recibos.md`: relatório consolidado com taxas de acerto exato por campo e por modo, latências médias e análise qualitativa.
- `itens-fixtures-sinteticas.md`: verificação da extração de itens nas seis fixtures sintéticas, com gabarito e resultado de OCR e da IA por fixture, o fluxo conferido no app e as limitações da medição.

## Dataset real (fora do repositório)

As 30 imagens reais usadas na medição ficam **fora do controle de versão** por conterem dados e contexto de recibos reais/fotografados, numeradas de `01` a `30` na seguinte composição:

| Tipo (`tipo`) | Quantidade | IDs | Observações |
|---|---|---|---|
| `nitida` | 8 | `01` a `08` | Fotos nítidas e bem iluminadas |
| `amassada` | 6 | `09` a `14` | Notas amassadas, dobradas ou inclinadas |
| `escura` | 4 | `15` a `18` | Baixa iluminação ou baixo contraste |
| `longa` | 4 | `19` a `22` | Cupons extensos (30+ linhas) |
| `variada` | 8 | `23` a `30` | Posto, farmácia, bar, comprovante de cartão, papelaria, estacionamento, hortifrúti e lanchonete |

### Convenções do CSV

- Separador `;` e codificação UTF-8.
- `valor_correto` e `valor_lido`: formato decimal brasileiro sem símbolo (`18,70`, `1154,80`), comparados ao centavo. Quando o valor total na foto está coberto, ausente ou conflitante/ilegível, `valor_correto` registra `ilegivel` ou `ausente` e `valor_ok` recebe `n/a`.
- `data_correta` e `data_lida`: formato ISO `yyyy-MM-dd`. Quando a nota não traz data completa legível, `data_correta` registra `ausente` ou `ilegivel` e `data_ok` recebe `n/a`.
- `categoria_correta` e `categoria_lida`: ID da categoria padrão (`ALIMENTACAO`, `TRANSPORTE`, `LAZER`, `SAUDE`, `CASA`, `OUTROS`).
- `valor_ok`, `data_ok`, `categoria_ok`: `sim`, `nao`, `falhou` (quando a análise retornou erro) ou `n/a` (quando o campo de gabarito está ausente/ilegível na foto).

## Fixtures sintéticas versionadas

Em `app/src/androidTest/assets/receipts/` há seis imagens sintéticas (`alimentacao.png`, `transporte.png`, `lazer.png`, `saude.png`, `casa.png`, `outros.png`) — uma para cada categoria padrão, com cores de fundo e texto variadas e contraste legível — acompanhadas do arquivo `gabarito.json` com os campos gerais e os itens (`name`, `quantity`, `unitPriceCents`, `totalPriceCents`) para uso nos testes de OCR e extração estruturada.
