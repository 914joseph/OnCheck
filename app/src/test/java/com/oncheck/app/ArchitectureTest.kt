package com.oncheck.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guarda as fronteiras que o roadmap fixou para o backend (ADR 0001). */
class ArchitectureTest {
    private val mainSources: List<File> =
        File("src/main/java")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()

    @Test
    fun `main sources are found`() {
        assertTrue("não achei src/main/java a partir de ${File(".").absolutePath}", mainSources.isNotEmpty())
    }

    @Test
    fun `the supabase sdk is only used inside data remote`() {
        val offenders =
            mainSources
                .filterNot { it.invariantPath().contains("/com/oncheck/app/data/remote/") }
                .filter { it.readText().contains("io.github.jan.supabase") }
                .map { it.invariantPath() }

        assertTrue("O SDK do Supabase só pode aparecer em data/remote: $offenders", offenders.isEmpty())
    }

    @Test
    fun `the credential manager is only used inside data remote`() {
        val marker = Regex("""androidx\.credentials|com\.google\.android\.libraries\.identity\.googleid""")
        val offenders =
            mainSources
                .filterNot { it.invariantPath().contains("/com/oncheck/app/data/remote/") }
                .filter { marker.containsMatchIn(it.readText()) }
                .map { it.invariantPath() }

        assertTrue("O Credential Manager só pode aparecer em data/remote: $offenders", offenders.isEmpty())
    }

    @Test
    fun `no fake class ships in the main source set`() {
        val offenders = mainSources.filter { it.name.startsWith("Fake") }.map { it.invariantPath() }

        assertTrue("Fakes pertencem a src/test: $offenders", offenders.isEmpty())
    }

    @Test
    fun `local storage never depends on the cloud or on the account`() {
        val cloud = Regex("""oncheck\.app\.(data|domain)\.remote|SessionManager|AuthRepository|SyncRepository""")
        val offenders =
            mainSources
                .filter {
                    val path = it.invariantPath()
                    path.contains("/com/oncheck/app/data/local/") ||
                        path.endsWith("/data/repository/ExpenseRepositoryImpl.kt")
                }.filter { cloud.containsMatchIn(it.readText()) }
                .map { it.invariantPath() }

        assertTrue("O modo visitante grava só no Room, sem tocar a nuvem: $offenders", offenders.isEmpty())
    }

    @Test
    fun `only account and family screens depend on the session`() {
        val accountScreens =
            listOf(
                "/screens/profile/",
                "/screens/auth/",
                "/screens/account/",
                "/screens/welcome/",
                // A Home observa a sync e puxa para atualizar. Visitante continua sem conta.
                "/screens/home/",
                // A tela de notificações tenta sincronizar de novo a partir da falha.
                "/screens/notifications/",
                // A pergunta do primeiro login só aparece depois de entrar.
                "/screens/guestmigration/",
                // Família exige conta para criar e gerenciar. O visitante vê a explicação e o atalho para entrar.
                "/screens/family/",
                // Evento da família exige conta. O evento pessoal continua sem pedir login.
                "/screens/eventos/",
                // Incluir a nota em evento da família exige conta. A revisão do visitante segue local.
                "/screens/review/",
                // Compartilhar a nota exige conta. O detalhe local continua aberto ao visitante.
                "/screens/detail/",
                // Importar a nota compartilhada exige conta. Ver o link não exige.
                "/screens/share/",
                // Configurações mostra o estado da conta e o sync. O visitante continua com as opções locais.
                "/screens/settings/",
            )
        val session = Regex("""SessionManager|AuthRepository|SyncRepository|domain\.model\.Session""")
        val offenders =
            mainSources
                .filter { it.invariantPath().contains("/com/oncheck/app/ui/screens/") }
                .filterNot { file -> accountScreens.any { file.invariantPath().contains(it) } }
                .filter { session.containsMatchIn(it.readText()) }
                .map { it.invariantPath() }

        assertTrue("Despesa local não pode exigir conta: $offenders", offenders.isEmpty())
    }

    @Test
    fun `family rules do not depend on android or the cloud`() {
        val forbidden =
            Regex("""import (android|androidx|dagger|javax\.inject|io\.github\.jan\.supabase)\b|\bR\.string""")
        val rules =
            mainSources.filter { file ->
                file.name in
                    setOf(
                        "FamilyRules.kt",
                        "ShareSplit.kt",
                        "CycleRules.kt",
                        "FamilyInviteRules.kt",
                        "FamilyInviteLink.kt",
                    )
            }
        assertTrue("não achei as regras da família", rules.size == 5)
        val offenders = rules.filter { forbidden.containsMatchIn(it.readText()) }.map { it.invariantPath() }
        assertTrue("regras da família têm de ser Kotlin puro: $offenders", offenders.isEmpty())
    }

    @Test
    fun `the validators are pure kotlin without android or the cloud`() {
        val forbidden =
            Regex("""import (android|androidx|dagger|javax\.inject|io\.github\.jan\.supabase)\b|\bR\.string""")
        val validators =
            mainSources.filter { it.invariantPath().contains("/com/oncheck/app/domain/validation/") }

        assertTrue("não achei os validadores em domain/validation", validators.isNotEmpty())
        val offenders = validators.filter { forbidden.containsMatchIn(it.readText()) }.map { it.invariantPath() }
        assertTrue("domain/validation não pode depender de Android nem da nuvem: $offenders", offenders.isEmpty())
    }

    private fun File.invariantPath() = path.replace('\\', '/')
}
