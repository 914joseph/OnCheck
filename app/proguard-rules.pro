# Regras de R8 específicas do OnCheck.
#
# Room, Hilt, Firebase, Compose e kotlinx.serialization trazem regras de consumo nos próprios
# artefatos. Só acrescente algo aqui depois de reproduzir uma falha no APK de release: regra
# copiada sem necessidade esconde problemas e aumenta o APK.

# Mantém os nomes dos campos anotados pelo kotlinx.serialization, usados na leitura do JSON do
# Gemini e nas classes serializáveis de navegação.
-keepattributes *Annotation*, InnerClasses
