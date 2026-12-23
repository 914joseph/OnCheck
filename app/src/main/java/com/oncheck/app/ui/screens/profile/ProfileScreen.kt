package com.oncheck.app.ui.screens.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.oncheck.app.R
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.GoogleAccountRules
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.SyncPhase
import com.oncheck.app.domain.validation.ProfileName
import com.oncheck.app.ui.common.ResendConfirmationButton
import com.oncheck.app.ui.common.ResendFeedback
import com.oncheck.app.ui.common.TopBarActions
import com.oncheck.app.ui.screens.auth.PasswordField
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onSignIn: () -> Unit,
    onManageAccount: () -> Unit,
    onSettings: () -> Unit,
    onHistory: () -> Unit,
    onTrash: () -> Unit,
    unreadNotifications: Int,
    onNotifications: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var signOutStep by rememberSaveable { mutableStateOf(SignOutStep.NONE) }
    var unlinkGoogleOpen by rememberSaveable { mutableStateOf(false) }
    var editingName by rememberSaveable { mutableStateOf(false) }
    var cropUri by rememberSaveable { mutableStateOf<String?>(null) }
    var panX by rememberSaveable { mutableFloatStateOf(0.5f) }
    var panY by rememberSaveable { mutableFloatStateOf(0.5f) }
    val context = LocalContext.current
    val photoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                viewModel.dismissError()
                panX = 0.5f
                panY = 0.5f
                cropUri = uri.toString()
            }
        }

    LaunchedEffect(state.messageRes) {
        if (state.messageRes == R.string.profile_message_google_unlinked) unlinkGoogleOpen = false
        if (state.messageRes == R.string.profile_message_name_saved) editingName = false
        if (state.messageRes == R.string.profile_message_photo_saved) cropUri = null
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_profile)) },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings_open),
                        )
                    }
                    TopBarActions(
                        unreadNotifications = unreadNotifications,
                        onTrash = onTrash,
                        onHistory = onHistory,
                        onNotifications = onNotifications,
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val session = state.session) {
                Session.Loading -> {
                    val cached = state.details as? ProfileDetails.Ready
                    if (cached != null) {
                        ProfileIdentity(
                            details = cached,
                            enabled = false,
                            onEditName = {},
                            onChangePhoto = {},
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(stringResource(R.string.profile_loading))
                        }
                    }
                }
                // Undecided só existe antes do Bem-vindo; se aparecer aqui, a pessoa já está usando o app.
                Session.Undecided,
                Session.Guest,
                -> GuestContent(onSignIn = onSignIn)
                is Session.Authenticated ->
                    SignedInContent(
                        state = state,
                        session = session,
                        onRetryProfile = viewModel::retryProfile,
                        onEditName = {
                            viewModel.dismissError()
                            editingName = true
                        },
                        onChangePhoto = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onSync = viewModel::syncNow,
                        onResendConfirmation = viewModel::resendConfirmation,
                        onRecheckEmail = viewModel::recheckEmailVerification,
                        onLinkGoogle = {
                            viewModel.prepareGoogleSignIn(context)
                            viewModel.linkGoogle()
                        },
                        onUnlinkGoogle = {
                            viewModel.dismissError()
                            unlinkGoogleOpen = true
                        },
                        onManageAccount = onManageAccount,
                        onSignOut = { signOutStep = SignOutStep.CHOOSE },
                    )
            }
            Feedback(state)
        }
    }

    when (signOutStep) {
        SignOutStep.NONE -> Unit
        SignOutStep.CHOOSE ->
            SignOutChoiceDialog(
                onKeep = {
                    signOutStep = SignOutStep.NONE
                    viewModel.signOut(keepData = true)
                },
                onErase = { signOutStep = SignOutStep.CONFIRM_ERASE },
                onCancel = { signOutStep = SignOutStep.NONE },
            )
        SignOutStep.CONFIRM_ERASE ->
            EraseConfirmationDialog(
                onConfirm = {
                    signOutStep = SignOutStep.NONE
                    viewModel.signOut(keepData = false)
                },
                onCancel = { signOutStep = SignOutStep.NONE },
            )
    }

    if (unlinkGoogleOpen) {
        UnlinkGoogleDialog(
            isSubmitting = state.isSubmitting,
            errorRes = state.errorRes,
            onConfirm = viewModel::unlinkGoogle,
            onCancel = {
                unlinkGoogleOpen = false
                viewModel.dismissError()
            },
        )
    }

    val ready = state.details as? ProfileDetails.Ready
    if (editingName && ready != null) {
        NameDialog(
            initialName = ready.displayName.orEmpty(),
            errorRes = state.errorRes,
            isSubmitting = state.isSubmitting,
            onConfirm = viewModel::saveDisplayName,
            onCancel = {
                editingName = false
                viewModel.dismissError()
            },
        )
    }

    cropUri?.let { uri ->
        CropPhotoDialog(
            uri = uri,
            panX = panX,
            panY = panY,
            onPanX = { panX = it },
            onPanY = { panY = it },
            isSubmitting = state.isSubmitting,
            errorRes = state.errorRes,
            onConfirm = { viewModel.saveAvatar(uri, panX, panY) },
            onCancel = {
                if (!state.isSubmitting) {
                    cropUri = null
                    viewModel.dismissError()
                }
            },
        )
    }
}

/** Passos do diálogo de saída: nada é alterado antes do último botão de cada caminho. */
private enum class SignOutStep {
    NONE,
    CHOOSE,
    CONFIRM_ERASE,
}

@Composable
private fun SignOutChoiceDialog(
    onKeep: () -> Unit,
    onErase: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.profile_sign_out_title)) },
        text = { Text(stringResource(R.string.profile_sign_out_message)) },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onKeep) {
                    Text(stringResource(R.string.profile_sign_out_keep))
                }
                TextButton(
                    onClick = onErase,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.profile_sign_out_erase))
                }
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.profile_cancel))
                }
            }
        },
    )
}

@Composable
private fun EraseConfirmationDialog(
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.profile_erase_title)) },
        text = { Text(stringResource(R.string.profile_erase_message)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.profile_erase_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
    )
}

@Composable
private fun GuestContent(onSignIn: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = stringResource(R.string.profile_guest_badge),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
    Text(
        text = stringResource(R.string.profile_guest_description),
        style = MaterialTheme.typography.bodyMedium,
    )
    Button(
        onClick = onSignIn,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.profile_guest_sign_in))
    }
}

@Composable
private fun SignedInContent(
    state: ProfileUiState,
    session: Session.Authenticated,
    onRetryProfile: () -> Unit,
    onEditName: () -> Unit,
    onChangePhoto: () -> Unit,
    onSync: () -> Unit,
    onResendConfirmation: () -> Unit,
    onRecheckEmail: () -> Unit,
    onLinkGoogle: () -> Unit,
    onUnlinkGoogle: () -> Unit,
    onManageAccount: () -> Unit,
    onSignOut: () -> Unit,
) {
    Text(
        text =
            if (session.email.isBlank()) {
                stringResource(R.string.profile_email_missing)
            } else {
                stringResource(R.string.profile_signed_in, session.email)
            },
        style = MaterialTheme.typography.bodyLarge,
    )
    when (val details = state.details) {
        ProfileDetails.Loading -> ProfileDetailsLoading()
        is ProfileDetails.Failed ->
            ProfileDetailsError(
                messageRes = details.messageRes,
                onRetry = onRetryProfile,
            )
        is ProfileDetails.Ready ->
            ProfileIdentity(
                details = details,
                enabled = !state.isSubmitting && !state.isSyncing,
                onEditName = onEditName,
                onChangePhoto = onChangePhoto,
            )
    }
    EmailVerificationStatus(
        state = state,
        session = session,
        onResend = onResendConfirmation,
        onRecheck = onRecheckEmail,
    )
    GoogleAccountCard(
        session = session,
        isSubmitting = state.isSubmitting || state.isSyncing,
        onLink = onLinkGoogle,
        onUnlink = onUnlinkGoogle,
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.profile_sync_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = syncPhaseText(state),
                style = MaterialTheme.typography.bodyMedium,
                color =
                    if (state.syncPhase == SyncPhase.ERROR || state.errorRes != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
            if (state.lastSyncAt != null) {
                Text(
                    text = lastSyncText(state.lastSyncAt),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.syncPhase == SyncPhase.ERROR && state.errorRes == null) {
                state.syncErrorRes?.let { error ->
                    Text(
                        text = stringResource(R.string.sync_status_error, stringResource(error)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Button(
                onClick = onSync,
                enabled = !state.isSyncing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        stringResource(
                            if (state.syncPhase == SyncPhase.ERROR || state.errorRes != null) {
                                R.string.sync_retry
                            } else {
                                R.string.profile_sync_now
                            },
                        ),
                    )
                }
            }
            Text(
                text = stringResource(R.string.profile_cloud_note),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    OutlinedButton(
        onClick = onManageAccount,
        enabled = !state.isSubmitting && !state.isSyncing,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.account_manage))
    }
    OutlinedButton(
        onClick = onSignOut,
        enabled = !state.isSubmitting && !state.isSyncing,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.profile_sign_out))
    }
}

/** Estado de verificação do e-mail. Só informa e oferece o reenvio: nada no app depende dele. */
@Composable
private fun EmailVerificationStatus(
    state: ProfileUiState,
    session: Session.Authenticated,
    onResend: () -> Unit,
    onRecheck: () -> Unit,
) {
    if (session.emailVerified) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.profile_email_verified),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.profile_email_unverified),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.profile_email_unverified_hint, session.email),
                style = MaterialTheme.typography.bodyMedium,
            )
            ResendConfirmationButton(state = state.resend, onClick = onResend, outlined = false)
            ResendFeedback(state.resend)
            OutlinedButton(
                onClick = onRecheck,
                enabled = !state.isCheckingEmail,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.isCheckingEmail) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.profile_email_check))
                }
            }
        }
    }
}

@Composable
private fun GoogleAccountCard(
    session: Session.Authenticated,
    isSubmitting: Boolean,
    onLink: () -> Unit,
    onUnlink: () -> Unit,
) {
    val linked = AuthProvider.GOOGLE in session.providers
    val canUnlink = GoogleAccountRules.canUnlink(session.providers)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.profile_google_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text =
                    stringResource(
                        if (linked) R.string.profile_google_linked else R.string.profile_google_not_linked,
                    ),
                style = MaterialTheme.typography.bodyMedium,
            )
            when {
                !linked ->
                    OutlinedButton(
                        onClick = onLink,
                        enabled = !isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.profile_google_link))
                    }
                canUnlink ->
                    OutlinedButton(
                        onClick = onUnlink,
                        enabled = !isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.profile_google_unlink))
                    }
                else ->
                    Text(
                        text = stringResource(R.string.profile_google_only_method),
                        style = MaterialTheme.typography.bodySmall,
                    )
            }
        }
    }
}

@Composable
private fun UnlinkGoogleDialog(
    isSubmitting: Boolean,
    @androidx.annotation.StringRes errorRes: Int?,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onCancel() },
        title = { Text(stringResource(R.string.profile_google_unlink_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.profile_google_unlink_message))
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.profile_password),
                    errorText = null,
                    enabled = !isSubmitting,
                    onDone = { if (password.isNotEmpty() && !isSubmitting) onConfirm(password) },
                )
                errorRes?.let { error ->
                    Text(
                        text = stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty() && !isSubmitting,
            ) {
                Text(stringResource(R.string.profile_google_unlink_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isSubmitting) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
    )
}

@Composable
private fun ProfileIdentity(
    details: ProfileDetails.Ready,
    enabled: Boolean,
    onEditName: () -> Unit,
    onChangePhoto: () -> Unit,
) {
    val name = details.displayName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.profile_name_missing)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ProfileAvatar(details.avatarJpeg)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onEditName, enabled = enabled) {
                Text(stringResource(R.string.profile_edit_name))
            }
        }
    }
    OutlinedButton(
        onClick = onChangePhoto,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(
                if (details.avatarJpeg == null || details.avatarJpeg.isEmpty()) {
                    R.string.profile_add_photo
                } else {
                    R.string.profile_edit_photo
                },
            ),
        )
    }
}

@Composable
private fun ProfileAvatar(jpeg: ByteArray?) {
    if (jpeg == null || jpeg.isEmpty()) {
        Box(
            modifier =
                Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Person,
                contentDescription = stringResource(R.string.profile_photo_missing),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
        }
        return
    }
    AsyncImage(
        model = jpeg,
        contentDescription = stringResource(R.string.profile_photo_description),
        contentScale = ContentScale.Crop,
        modifier =
            Modifier
                .size(96.dp)
                .clip(CircleShape),
    )
}

@Composable
private fun ProfileDetailsLoading() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        Text(
            text = stringResource(R.string.profile_loading_details),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ProfileDetailsError(
    @androidx.annotation.StringRes messageRes: Int,
    onRetry: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.profile_load_failed_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.profile_retry))
            }
        }
    }
}

@Composable
private fun NameDialog(
    initialName: String,
    @androidx.annotation.StringRes errorRes: Int?,
    isSubmitting: Boolean,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onCancel() },
        title = { Text(stringResource(R.string.profile_name_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(ProfileName.MAX_LENGTH) },
                label = { Text(stringResource(R.string.profile_name_label)) },
                singleLine = true,
                enabled = !isSubmitting,
                isError = errorRes != null,
                supportingText =
                    errorRes?.let { error ->
                        { Text(stringResource(error)) }
                    },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!isSubmitting) onConfirm(name) }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = !isSubmitting) {
                Text(stringResource(R.string.profile_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isSubmitting) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
    )
}

@Composable
private fun CropPhotoDialog(
    uri: String,
    panX: Float,
    panY: Float,
    onPanX: (Float) -> Unit,
    onPanY: (Float) -> Unit,
    isSubmitting: Boolean,
    @androidx.annotation.StringRes errorRes: Int?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(onDismissRequest = onCancel) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(
                modifier =
                    Modifier
                        .padding(24.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.profile_crop_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                AsyncImage(
                    model = uri,
                    contentDescription = stringResource(R.string.profile_crop_preview),
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(panX * 2f - 1f, panY * 2f - 1f),
                    modifier =
                        Modifier
                            .size(220.dp)
                            .clip(CircleShape)
                            .align(Alignment.CenterHorizontally),
                )
                Text(
                    text = stringResource(R.string.profile_crop_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(stringResource(R.string.profile_crop_horizontal), style = MaterialTheme.typography.labelLarge)
                Slider(value = panX, onValueChange = onPanX, enabled = !isSubmitting)
                Text(stringResource(R.string.profile_crop_vertical), style = MaterialTheme.typography.labelLarge)
                Slider(value = panY, onValueChange = onPanY, enabled = !isSubmitting)
                errorRes?.let { error ->
                    Text(
                        text = stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onCancel, enabled = !isSubmitting) {
                        Text(stringResource(R.string.profile_cancel))
                    }
                    TextButton(onClick = onConfirm, enabled = !isSubmitting) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(stringResource(R.string.profile_crop_confirm))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun syncPhaseText(state: ProfileUiState): String =
    when (state.syncPhase) {
        SyncPhase.HIDDEN, SyncPhase.NEVER -> stringResource(R.string.profile_sync_never)
        SyncPhase.SYNCING -> stringResource(R.string.sync_status_syncing)
        SyncPhase.SYNCED -> stringResource(R.string.sync_status_synced)
        SyncPhase.PENDING -> stringResource(R.string.sync_status_pending)
        SyncPhase.ERROR -> stringResource(R.string.sync_status_failed)
    }

@Composable
private fun lastSyncText(lastSyncAt: Long?): String {
    if (lastSyncAt == null) return stringResource(R.string.profile_sync_never)
    val formatted =
        remember(lastSyncAt) {
            DateFormat
                .getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(lastSyncAt))
        }
    return stringResource(R.string.profile_sync_last, formatted)
}

@Composable
private fun Feedback(state: ProfileUiState) {
    state.errorRes?.let { error ->
        Text(
            text = stringResource(error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    state.messageRes?.let { message ->
        Text(
            text = stringResource(message),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
