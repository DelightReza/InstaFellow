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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.BgCanvas
import com.insta.fellow.ui.theme.BorderSubtle
import com.insta.fellow.ui.theme.SurfaceCard
import com.insta.fellow.ui.theme.TextMuted
import com.insta.fellow.ui.theme.TextPrimary

/**
 * Modal bottom sheet housing all How-to-Use steps, video tutorial link,
 * quick Export Shortcut CTA, privacy/about notes, and disclaimer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuidesSheet(
    onOpenUrl: (String) -> Unit,
    onOpenExportShortcut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("guides_sheet"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.guides_sheet_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_guides_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_done),
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    onDismiss()
                    onOpenExportShortcut()
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = TextPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("guides_export_shortcut_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_open_export_from_guide),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BgCanvas.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, BorderSubtle),
            ) {
                HowToUseSection(
                    onOpenUrl = onOpenUrl,
                    modifier = Modifier.padding(18.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BgCanvas.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, BorderSubtle),
            ) {
                AboutSection(
                    modifier = Modifier.padding(18.dp),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
            Spacer(modifier = Modifier.height(14.dp))
            FooterSection()
        }
    }
}
