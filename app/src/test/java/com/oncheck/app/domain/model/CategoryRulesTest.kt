package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryRulesTest {
    private val defaultCategories = ExpenseCategory.DEFAULT_CATEGORIES
    private val alimentacao = ExpenseCategory.ALIMENTACAO
    private val outros = ExpenseCategory.OUTROS

    @Test
    fun `normalizeLabel removes the spaces around the label`() {
        assertEquals("Mercado", CategoryRules.normalizeLabel("  Mercado  ", isDuplicate = false))
    }

    @Test
    fun `normalizeLabel keeps inner spaces and letter case`() {
        assertEquals(
            "Mercado  do Bairro",
            CategoryRules.normalizeLabel(" Mercado  do Bairro ", isDuplicate = false),
        )
    }

    @Test
    fun `normalizeLabel accepts a label with the maximum length`() {
        val label = "a".repeat(CategoryRules.MAX_LABEL_LENGTH)

        assertEquals(label, CategoryRules.normalizeLabel(" $label ", isDuplicate = false))
    }

    @Test
    fun `normalizeLabel rejects a label longer than the maximum length`() {
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                CategoryRules.normalizeLabel("a".repeat(41), isDuplicate = false)
            }

        assertEquals("O nome da categoria deve ter no máximo 40 caracteres.", error.message)
    }

    @Test
    fun `normalizeLabel rejects a blank label`() {
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                CategoryRules.normalizeLabel("   ", isDuplicate = false)
            }

        assertEquals("Informe o nome da categoria.", error.message)
    }

    @Test
    fun `normalizeLabel rejects a duplicate label`() {
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                CategoryRules.normalizeLabel("Mercado", isDuplicate = true)
            }

        assertEquals("Já existe uma categoria com esse nome.", error.message)
    }

    @Test
    fun `normalizeLabel reports the blank label before the duplicate`() {
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                CategoryRules.normalizeLabel("   ", isDuplicate = true)
            }

        assertEquals("Informe o nome da categoria.", error.message)
    }

    @Test
    fun `fallbackCategory is Outros when it remains`() {
        assertEquals(outros, CategoryRules.fallbackCategory(defaultCategories, "ALIMENTACAO"))
    }

    @Test
    fun `fallbackCategory is the first remaining one when Outros is deleted`() {
        assertEquals(alimentacao, CategoryRules.fallbackCategory(defaultCategories, "OUTROS"))
    }

    @Test
    fun `fallbackCategory is the first different one when Outros is missing`() {
        val remaining = listOf(ExpenseCategory.LAZER, ExpenseCategory.CASA)

        assertEquals(ExpenseCategory.CASA, CategoryRules.fallbackCategory(remaining, "LAZER"))
    }

    @Test
    fun `fallbackCategory is null when nothing else remains`() {
        assertNull(CategoryRules.fallbackCategory(listOf(outros), "OUTROS"))
    }

    @Test
    fun `canDelete allows a category that is not the only one`() {
        assertTrue(CategoryRules.canDelete(defaultCategories, "LAZER"))
    }

    @Test
    fun `canDelete forbids the only category`() {
        assertFalse(CategoryRules.canDelete(listOf(alimentacao), "ALIMENTACAO"))
    }

    @Test
    fun `canDelete forbids a category that does not exist`() {
        assertFalse(CategoryRules.canDelete(defaultCategories, "NAO_EXISTE"))
    }

    @Test
    fun `canEdit forbids a default category`() {
        assertFalse(CategoryRules.canEdit(ExpenseCategory.OUTROS))
    }

    @Test
    fun `canEdit allows a category created by the user`() {
        val custom = ExpenseCategory(id = "custom:1", label = "Mercado")

        assertTrue(CategoryRules.canEdit(custom))
    }
}
