package com.oncheck.app.ui.screens.family

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.repository.FamilyPhotoStore
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FamilyFormState(
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    val name: String = "",
    val existingPhotoPath: String? = null,
    val photoRemoved: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val completedFamilyId: String? = null,
)

@HiltViewModel
class FamilyFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val sessionManager: SessionManager,
        private val repository: FamilyRepository,
        private val photoStore: FamilyPhotoStore,
    ) : ViewModel() {
        private val editingId: String? = savedStateHandle.get<String>("familyId")
        private var createdId: String? = null

        private val _state =
            MutableStateFlow(
                FamilyFormState(isEditing = editingId != null, isLoading = editingId != null),
            )
        val state = _state.asStateFlow()

        init {
            val id = editingId
            if (id != null) {
                load(id)
            }
        }

        private fun load(id: String) {
            viewModelScope.launch {
                try {
                    val family = repository.observeFamily(id).first()
                    if (family == null) {
                        _state.update { it.copy(isLoading = false, errorMessage = NOT_FOUND) }
                    } else {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                name = family.name,
                                existingPhotoPath = family.photoPath,
                            )
                        }
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = exception.message ?: LOAD_ERROR)
                    }
                }
            }
        }

        fun onNameChange(name: String) {
            _state.update { it.copy(name = name, errorMessage = null) }
        }

        fun onNewPhotoSelected() {
            _state.update { it.copy(photoRemoved = false, errorMessage = null) }
        }

        fun removePhoto() {
            _state.update { it.copy(photoRemoved = true, errorMessage = null) }
        }

        fun save(newPhotoUri: String?) {
            if (_state.value.isSubmitting || _state.value.isLoading) return
            val name = _state.value.name
            val removePhoto = _state.value.photoRemoved && newPhotoUri.isNullOrBlank()
            viewModelScope.launch {
                _state.update { it.copy(isSubmitting = true, errorMessage = null) }
                try {
                    val userId = sessionManager.currentUserId()
                    if (userId.isNullOrBlank()) {
                        _state.update { it.copy(errorMessage = ACCOUNT) }
                    } else {
                        val id = persist(userId, name, removePhoto, newPhotoUri)
                        _state.update { it.copy(completedFamilyId = id) }
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _state.update { it.copy(errorMessage = exception.message ?: SAVE_ERROR) }
                } finally {
                    _state.update { it.copy(isSubmitting = false) }
                }
            }
        }

        private suspend fun persist(
            userId: String,
            name: String,
            removePhoto: Boolean,
            newPhotoUri: String?,
        ): String {
            val existingId = editingId ?: createdId
            val familyId =
                if (existingId == null) {
                    repository
                        .createFamily(name = name, creatorUserId = userId)
                        .also { createdId = it.id }
                        .id
                } else {
                    ensureCanEdit(userId, existingId)
                    val existing =
                        repository.observeFamily(existingId).first()
                            ?: throw IllegalArgumentException(NOT_FOUND)
                    repository.updateFamily(
                        existing.copy(
                            name = name,
                            photoPath = if (removePhoto) null else existing.photoPath,
                        ),
                    )
                    if (removePhoto) photoStore.delete(existing.id)
                    existing.id
                }
            if (!newPhotoUri.isNullOrBlank()) {
                val path = photoStore.save(newPhotoUri, familyId)
                val current =
                    repository.observeFamily(familyId).first()
                        ?: throw IllegalArgumentException(NOT_FOUND)
                repository.updateFamily(current.copy(photoPath = path))
            }
            return familyId
        }

        private suspend fun ensureCanEdit(
            userId: String,
            familyId: String,
        ) {
            val actor =
                repository
                    .observeMembers(familyId)
                    .first()
                    .find { it.userId == userId && it.status == MemberStatus.ACTIVE }
                    ?: throw IllegalArgumentException(NOT_FOUND)
            if (!FamilyRules.canEditFamily(actor.role)) {
                throw IllegalArgumentException(EDIT_ROLE)
            }
        }

        private companion object {
            const val ACCOUNT = "Entre na sua conta para criar uma família."
            const val NOT_FOUND = "Família não encontrada."
            const val EDIT_ROLE = "Só o dono ou um admin pode editar a família."
            const val LOAD_ERROR = "Não foi possível carregar a família."
            const val SAVE_ERROR = "Não foi possível salvar a família."
        }
    }
