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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.sp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.AppMonoFontFamily
import com.insta.fellow.ui.theme.BgCanvas
import com.insta.fellow.ui.theme.BorderSubtle
import com.insta.fellow.ui.theme.TextDim
import com.insta.fellow.ui.theme.TextFaint
import com.insta.fellow.ui.theme.TextMuted
import com.insta.fellow.ui.theme.TextSecondary
import com.insta.fellow.ui.theme.VioletLight

@Composable
fun OutputBox(
    usernames: List<String>?,
    copiedUsername: String?,
    onOpenProfile: (String) -> Unit,
    onCopyUsername: (String) -> Unit,
    onAddException: (String) -> Unit = {},
    onRemoveAccount: (Int) -> Unit,
    emptyMessage: String? = null,
    modifier: Modifier = Modifier,
) {
    val hasResults = !usernames.isNullOrEmpty()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("results_output_box"),
        shape = RoundedCornerShape(14.dp),
        color = BgCanvas.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, BorderSubtle),
    ) {
        if (hasResults) {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 310.dp)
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("result_row_$index"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "@$username",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = AppMonoFontFamily,
                                fontSize = 13.5.sp,
                            ),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenProfile(username) }
                                .semantics { contentDescription = openProfileCd }
                                .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        )

                        IconButton(
                            onClick = { onCopyUsername(username) },
                            modifier = Modifier.testTag("copy_button_$index"),
                        ) {
                            Icon(
                                imageVector = if (isCopied) {
                                    Icons.Rounded.Check
                                } else {
                                    Icons.Outlined.ContentCopy
                                },
                                contentDescription = copyCd,
                                tint = if (isCopied) VioletLight else TextDim,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(
                            onClick = { onAddException(username) },
                            modifier = Modifier.testTag("exception_button_$index"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = exceptionCd,
                                tint = TextDim,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(
                            onClick = { onRemoveAccount(index) },
                            modifier = Modifier.testTag("remove_button_$index"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = removeCd,
                                tint = TextDim,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (index < usernames.lastIndex) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = BorderSubtle,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GroupOff,
                    contentDescription = null,
                    tint = TextDim,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = emptyMessage ?: stringResource(R.string.results_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (emptyMessage != null) TextMuted else TextFaint,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
