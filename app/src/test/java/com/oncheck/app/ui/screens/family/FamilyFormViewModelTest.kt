package com.oncheck.app.ui.screens.family

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.repository.FamilyPhotoStore
import com.oncheck.app.testing.FakeFamilyRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyFormViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `editing starts loading then fills the name and a missing family shows an error`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "user-1")
            val editing =
                formViewModel(
                    repository,
                    userId = "user-1",
                    handle = SavedStateHandle(mapOf("familyId" to family.id)),
                )

            assertTrue(editing.state.value.isLoading)
            runCurrent()
            assertFalse(editing.state.value.isLoading)
            assertEquals("Casa", editing.state.value.name)

            val missing =
                formViewModel(
                    repository,
                    userId = "user-1",
                    handle = SavedStateHandle(mapOf("familyId" to "missing")),
                )
            runCurrent()
            assertEquals("Família não encontrada.", missing.state.value.errorMessage)
        }

    @Test
    fun `an empty name does not create a family`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val viewModel = formViewModel(repository, userId = "user-1")

            viewModel.save(newPhotoUri = null)
            runCurrent()

            assertEquals("Informe o nome da família.", viewModel.state.value.errorMessage)
            assertNull(viewModel.state.value.completedFamilyId)
            assertTrue(repository.observeFamilies("user-1").first().isEmpty())
        }

    @Test
    fun `saving creates the family and the creator becomes the owner`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val viewModel = formViewModel(repository, userId = "user-1")
            viewModel.onNameChange("  Casa  ")

            viewModel.save(newPhotoUri = null)
            runCurrent()

            val id = viewModel.state.value.completedFamilyId
            val family = repository.observeFamilies("user-1").first().single()
            assertEquals(id, family.id)
            assertEquals("Casa", family.name)
            val owner = repository.observeMembers(family.id).first().single()
            assertEquals(FamilyRole.OWNER, owner.role)
            assertEquals("user-1", owner.userId)
        }

    @Test
    fun `a failed photo keeps the same family for a second save`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val photos = FakeFamilyPhotoStore().apply { fail = true }
            val viewModel = formViewModel(repository, userId = "user-1", photos = photos)
            viewModel.onNameChange("Casa")

            viewModel.save("content://foto")
            runCurrent()

            assertEquals("Não foi possível usar esta foto. Escolha outra.", viewModel.state.value.errorMessage)
            assertNull(viewModel.state.value.completedFamilyId)
            val created = repository.observeFamilies("user-1").first().single()
            assertNull(created.photoPath)

            photos.fail = false
            viewModel.save("content://foto")
            runCurrent()

            assertEquals(created.id, viewModel.state.value.completedFamilyId)
            assertEquals(listOf(created.id), repository.observeFamilies("user-1").first().map { it.id })
            assertEquals("families/${created.id}.jpg", repository.observeFamily(created.id).first()?.photoPath)
        }

    @Test
    fun `a member cannot edit the family and an admin can`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            repository.saveMember(FamilyMember(familyId = family.id, userId = "admin", role = FamilyRole.ADMIN))
            repository.saveMember(FamilyMember(familyId = family.id, userId = "member", role = FamilyRole.MEMBER))

            val memberForm =
                formViewModel(repository, userId = "member", handle = SavedStateHandle(mapOf("familyId" to family.id)))
            runCurrent()
            memberForm.onNameChange("Outra")
            memberForm.save(null)
            runCurrent()

            assertEquals("Só o dono ou um admin pode editar a família.", memberForm.state.value.errorMessage)
            assertEquals("Casa", repository.observeFamily(family.id).first()?.name)

            val adminForm =
                formViewModel(repository, userId = "admin", handle = SavedStateHandle(mapOf("familyId" to family.id)))
            runCurrent()
            adminForm.onNameChange("Casa Azul")
            adminForm.removePhoto()
            adminForm.save(null)
            runCurrent()

            assertEquals(family.id, adminForm.state.value.completedFamilyId)
            assertEquals("Casa Azul", repository.observeFamily(family.id).first()?.name)
        }

    @Test
    fun `a guest cannot create a family`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val viewModel =
                FamilyFormViewModel(
                    SavedStateHandle(),
                    FakeSessionManager(),
                    repository,
                    FakeFamilyPhotoStore(),
                )
            viewModel.onNameChange("Casa")

            viewModel.save(null)
            runCurrent()

            assertEquals("Entre na sua conta para criar uma família.", viewModel.state.value.errorMessage)
            assertTrue(repository.observeFamilies("user-1").first().isEmpty())
        }

    private fun formViewModel(
        repository: FakeFamilyRepository,
        userId: String,
        photos: FakeFamilyPhotoStore = FakeFamilyPhotoStore(),
        handle: SavedStateHandle = SavedStateHandle(),
    ) = FamilyFormViewModel(handle, FakeSessionManager(authenticatedSession(userId)), repository, photos)
}

private class FakeFamilyPhotoStore : FamilyPhotoStore {
    var fail: Boolean = false
    val deleted = mutableListOf<String>()

    override suspend fun save(
        sourceUri: String,
        familyId: String,
    ): String {
        if (fail) throw IOException("Não foi possível usar esta foto. Escolha outra.")
        return "families/$familyId.jpg"
    }

    override suspend fun delete(familyId: String) {
        deleted += familyId
    }
}
