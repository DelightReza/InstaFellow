package com.insta.fellow.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.AppMonoFontFamily
import com.insta.fellow.ui.theme.BorderMuted
import com.insta.fellow.ui.theme.BorderSubtle
import com.insta.fellow.ui.theme.SurfaceCard
import com.insta.fellow.ui.theme.TextDim
import com.insta.fellow.ui.theme.TextFaint
import com.insta.fellow.ui.theme.TextMuted
import com.insta.fellow.ui.theme.TextPrimary
import com.insta.fellow.ui.theme.TextSecondary
import com.insta.fellow.ui.theme.VioletLight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExceptionListSheet(
    usernames: List<String>,
    onAddUsernames: (String) -> String?,
    onRemoveAccount: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    val submitInput = {
        val error = onAddUsernames(inputText)
        inputError = error
        if (error == null) {
            inputText = ""
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.exception_list_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )

                if (usernames.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("clear_exception_list_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_clear_saved),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.exception_list_desc),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { next ->
                        inputText = next
                        if (inputError != null) inputError = null
                    },
                    label = { Text(stringResource(R.string.exception_input_label)) },
                    placeholder = { Text(stringResource(R.string.exception_input_hint)) },
                    singleLine = true,
                    isError = inputError != null,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitInput() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VioletLight,
                        unfocusedBorderColor = BorderMuted,
                        focusedLabelColor = VioletLight,
                        unfocusedLabelColor = TextMuted,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = VioletLight,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exception_input"),
                )

                Button(
                    onClick = submitInput,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = TextPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .heightIn(min = 48.dp)
                        .testTag("add_exception_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_add),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            if (inputError != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = inputError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("exception_input_error"),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (usernames.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = TextDim,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = stringResource(R.string.exception_list_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextFaint,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, BorderSubtle),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .testTag("exception_list"),
                    ) {
                        itemsIndexed(
                            items = usernames,
                            key = { index, username -> "$index-${username.lowercase()}" },
                        ) { index, username ->
                            val removeCd = stringResource(R.string.cd_remove_exception, username)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(start = 14.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = VioletLight,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "@$username",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = AppMonoFontFamily,
                                        fontSize = 13.5.sp,
                                    ),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { onRemoveAccount(username) },
                                    modifier = Modifier.testTag("remove_exception_button_$index"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = removeCd,
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (index < usernames.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                            }
                        }
                    }
                }
            }
        }
    }
}
