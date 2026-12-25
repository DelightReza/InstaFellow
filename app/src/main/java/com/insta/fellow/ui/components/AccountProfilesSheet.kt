package com.insta.fellow.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.insta.fellow.R
import com.insta.fellow.data.AccountProfile

private sealed interface AccountEditorState {
    data object Add : AccountEditorState
    data class Edit(val profile: AccountProfile) : AccountEditorState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountProfilesSheet(
    profiles: List<AccountProfile>,
    activeProfile: AccountProfile,
    isActiveLoggedIn: Boolean = false,
    multiProfileSupported: Boolean,
    onSelectProfile: (AccountProfile) -> Unit,
    onCreateProfile: (displayName: String, handle: String) -> String?,
    onUpdateProfile: (profileId: String, displayName: String, handle: String) -> String?,
    onDeleteProfile: (AccountProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme

    var editorState by remember { mutableStateOf<AccountEditorState?>(null) }
    var pendingDelete by remember { mutableStateOf<AccountProfile?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.accounts_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(R.string.accounts_sheet_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }

            // Honest WebView session isolation status banner
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (multiProfileSupported) colors.primaryContainer else colors.tertiaryContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (multiProfileSupported) {
                        colors.primary.copy(alpha = 0.25f)
                    } else {
                        colors.tertiary.copy(alpha = 0.3f)
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("accounts_isolation_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (multiProfileSupported) {
                            Icons.Rounded.VerifiedUser
                        } else {
                            Icons.Rounded.Info
                        },
                        contentDescription = null,
                        tint = if (multiProfileSupported) {
                            colors.onPrimaryContainer
                        } else {
                            colors.onTertiaryContainer
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(
                            if (multiProfileSupported) {
                                R.string.accounts_isolated_active
                            } else {
                                R.string.accounts_isolated_fallback
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (multiProfileSupported) {
                            colors.onPrimaryContainer
                        } else {
                            colors.onTertiaryContainer
                        },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items = profiles, key = { it.id }) { profile ->
                    val isActive = profile.id == activeProfile.id
                    val canDelete = !profile.isDefault && profiles.size > 1

                    Surface(
                        onClick = { onSelectProfile(profile) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (isActive) {
                            colors.secondaryContainer
                        } else {
                            colors.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = if (isActive) colors.secondary else colors.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("account_profile_item_${profile.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isActive) {
                                    colors.secondary.copy(alpha = 0.16f)
                                } else {
                                    colors.surfaceContainerHigh
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = if (isActive) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.AccountCircle
                                    },
                                    contentDescription = null,
                                    tint = if (isActive) {
                                        colors.secondary
                                    } else {
                                        colors.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(7.dp),
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                val hasIdentity = profile.handle.isNotBlank() || profile.hasCustomDisplayName
                                val titleText = when {
                                    hasIdentity -> profile.labelWithHandle
                                    isActive && isActiveLoggedIn -> stringResource(R.string.accounts_signed_in_no_handle)
                                    isActive -> stringResource(R.string.accounts_not_signed_in)
                                    else -> stringResource(R.string.accounts_unnamed)
                                }
                                Text(
                                    text = titleText,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isActive) {
                                        colors.onSecondaryContainer
                                    } else {
                                        colors.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitleText = when {
                                    profile.handle.isNotBlank() && profile.hasCustomDisplayName -> "@${profile.handle}"
                                    profile.handle.isNotBlank() && isActive -> stringResource(R.string.accounts_switch_label)
                                    profile.handle.isNotBlank() -> stringResource(R.string.accounts_tap_to_switch)
                                    isActive && isActiveLoggedIn -> stringResource(R.string.accounts_open_to_detect_handle)
                                    else -> stringResource(R.string.accounts_handle_unset)
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isActive) {
                                        colors.onSecondaryContainer.copy(alpha = 0.8f)
                                    } else {
                                        colors.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            IconButton(
                                onClick = { editorState = AccountEditorState.Edit(profile) },
                                modifier = Modifier.testTag("edit_account_${profile.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(
                                        R.string.cd_edit_account,
                                        profile.labelWithHandle,
                                    ),
                                    tint = if (isActive) {
                                        colors.onSecondaryContainer
                                    } else {
                                        colors.onSurfaceVariant
                                    },
                                )
                            }

                            if (canDelete) {
                                IconButton(
                                    onClick = { pendingDelete = profile },
                                    modifier = Modifier.testTag("delete_account_${profile.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(
                                            R.string.cd_delete_account,
                                            profile.labelWithHandle,
                                        ),
                                        tint = colors.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = { editorState = AccountEditorState.Add },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("add_account_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.accounts_add_button))
            }
        }
    }

    editorState?.let { currentEditor ->
        val isEdit = currentEditor is AccountEditorState.Edit
        val initialName = if (currentEditor is AccountEditorState.Edit && currentEditor.profile.hasCustomDisplayName) {
            currentEditor.profile.displayName
        } else {
            ""
        }
        val initialHandle = if (currentEditor is AccountEditorState.Edit) {
            currentEditor.profile.handle
        } else {
            ""
        }

        AccountEditorDialog(
            title = stringResource(
                if (isEdit) R.string.accounts_edit_title else R.string.accounts_add_title,
            ),
            initialName = initialName,
            initialHandle = initialHandle,
            onSave = { name, handle ->
                val error = when (currentEditor) {
                    is AccountEditorState.Add -> onCreateProfile(name, handle)
                    is AccountEditorState.Edit -> onUpdateProfile(
                        currentEditor.profile.id,
                        name,
                        handle,
                    )
                }
                if (error == null) {
                    editorState = null
                }
                error
            },
            onDismiss = { editorState = null },
        )
    }

    pendingDelete?.let { profileToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.accounts_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.accounts_delete_body,
                        profileToDelete.labelWithHandle,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onDeleteProfile(profileToDelete)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_account_button"),
                ) {
                    Text(stringResource(R.string.accounts_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.testTag("cancel_delete_account_button"),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun AccountEditorDialog(
    title: String,
    initialName: String,
    initialHandle: String,
    onSave: (name: String, handle: String) -> String?,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var handle by remember(initialHandle) { mutableStateOf(initialHandle) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = handle,
                    onValueChange = {
                        handle = it
                        if (errorText != null) errorText = null
                    },
                    label = { Text(stringResource(R.string.accounts_handle_label)) },
                    placeholder = { Text(stringResource(R.string.accounts_handle_hint)) },
                    isError = errorText != null,
                    supportingText = {
                        Text(
                            text = errorText ?: stringResource(R.string.accounts_handle_helper),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_handle_input"),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.accounts_name_label)) },
                    placeholder = { Text(stringResource(R.string.accounts_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_name_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val error = onSave(name.trim(), handle.trim())
                    if (error != null) {
                        errorText = error
                    }
                },
                modifier = Modifier.testTag("save_account_button"),
            ) {
                Text(stringResource(R.string.accounts_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_account_editor_button"),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
