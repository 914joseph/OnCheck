package com.oncheck.app.ui.screens.family

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class FamilySummary(
    val id: String,
    val name: String,
    val photoPath: String?,
)

data class FamilyHome(
    val signedIn: Boolean,
    val families: List<FamilySummary>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FamilyListViewModel
    @Inject
    constructor(
        sessionManager: SessionManager,
        repository: FamilyRepository,
    ) : ViewModel() {
        val uiState: StateFlow<UiState<FamilyHome>> =
            sessionManager.session
                .flatMapLatest { session ->
                    when (session) {
                        Session.Loading -> flowOf(UiState.Loading)
                        Session.Undecided, Session.Guest ->
                            flowOf(UiState.Success(FamilyHome(signedIn = false, families = emptyList())))
                        is Session.Authenticated ->
                            repository
                                .observeFamilies(session.userId)
                                .map<List<Family>, UiState<FamilyHome>> { families ->
                                    val summaries =
                                        families
                                            .map { family ->
                                                FamilySummary(
                                                    id = family.id,
                                                    name = family.name,
                                                    photoPath = family.photoPath,
                                                )
                                            }.sortedWith(
                                                compareBy<FamilySummary, String>(String.CASE_INSENSITIVE_ORDER) {
                                                    it.name
                                                }.thenBy { it.id },
                                            )
                                    UiState.Success(FamilyHome(signedIn = true, families = summaries))
                                }.catch { exception ->
                                    emit(UiState.Error(exception.message ?: "Não foi possível carregar a família."))
                                }
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)
    }
