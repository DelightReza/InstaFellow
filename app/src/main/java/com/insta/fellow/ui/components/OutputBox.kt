package com.insta.fellow.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupOff
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.AppMonoFontFamily

@Composable
fun OutputBox(
    usernames: List<String>?,
    copiedUsername: String?,
    onOpenProfile: (String) -> Unit,
    onCopyUsername: (String) -> Unit,
    onAddException: (String) -> Unit = {},
    onRemoveAccount: (Int) -> Unit,
    emptyMessage: String? = null,
    showExceptionAction: Boolean = true,
    emptyIcon: ImageVector = Icons.Rounded.GroupOff,
    boxTestTag: String = "results_output_box",
    tagPrefix: String = "",
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val hasResults = !usernames.isNullOrEmpty()

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(boxTestTag),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.outlinedCardColors(containerColor = colors.surfaceContainerLowest),
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        if (hasResults) {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(scrollState),
            ) {
                usernames.forEachIndexed { index, username ->
                    val isCopied = copiedUsername == username
                    val openProfileCd = stringResource(R.string.cd_open_profile, username)
                    val copyCd = if (isCopied) {
                        stringResource(R.string.cd_copied_username, username)
                    } else {
                        stringResource(R.string.cd_copy_username, username)
                    }
                    val exceptionCd = stringResource(R.string.cd_add_exception, username)
                    val removeCd = stringResource(R.string.cd_remove_username, username)

                    ListItem(
                        modifier = Modifier
                            .clickable { onOpenProfile(username) }
                            .semantics { contentDescription = openProfileCd }
                            .testTag("${tagPrefix}result_row_$index"),
                        colors = ListItemDefaults.colors(
                            containerColor = colors.surfaceContainerLowest,
                        ),
                        headlineContent = {
                            Text(
                                text = "@$username",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = AppMonoFontFamily,
                                ),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onCopyUsername(username) },
                                    modifier = Modifier.testTag("${tagPrefix}copy_button_$index"),
                                ) {
                                    Icon(
                                        imageVector = if (isCopied) {
                                            Icons.Rounded.Check
                                        } else {
                                            Icons.Outlined.ContentCopy
                                        },
                                        contentDescription = copyCd,
                                        tint = if (isCopied) colors.primary else colors.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                if (showExceptionAction) {
                                    IconButton(
                                        onClick = { onAddException(username) },
                                        modifier = Modifier.testTag("${tagPrefix}exception_button_$index"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Shield,
                                            contentDescription = exceptionCd,
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { onRemoveAccount(index) },
                                    modifier = Modifier.testTag("${tagPrefix}remove_button_$index"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = removeCd,
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                    )

                    if (index < usernames.lastIndex) {
                        HorizontalDivider(color = colors.outlineVariant)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = emptyIcon,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = emptyMessage ?: stringResource(R.string.results_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
