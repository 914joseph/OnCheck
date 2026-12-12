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
    fun `no fake class ships in the main source set`() {
        val offenders = mainSources.filter { it.name.startsWith("Fake") }.map { it.invariantPath() }

        assertTrue("Fakes pertencem a src/test: $offenders", offenders.isEmpty())
    }

    private fun File.invariantPath() = path.replace('\\', '/')
}
