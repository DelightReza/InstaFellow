package com.insta.fellow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.AppMonoFontFamily

@Composable
fun HowToUseSection(
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val downloadUrl = stringResource(R.string.url_ig_download)
    val helpUrl = stringResource(R.string.url_ig_help)
    val tutorialUrl = stringResource(R.string.url_tutorial)

    val linkStyle = TextLinkStyles(
        style = SpanStyle(
            color = colors.primary,
            textDecoration = TextDecoration.Underline,
        ),
    )

    val monoStyle = SpanStyle(
        fontFamily = AppMonoFontFamily,
        fontSize = 12.sp,
        color = colors.onSurface,
    )

    val highlightStyle = SpanStyle(
        color = colors.onSurface,
        fontWeight = FontWeight.Medium,
    )

    val step1 = buildAnnotatedString {
        append("Go to ")
        withLink(
            LinkAnnotation.Url(
                url = downloadUrl,
                styles = linkStyle,
                linkInteractionListener = LinkInteractionListener { onOpenUrl(downloadUrl) },
            ),
        ) {
            append("Instagram Data Download")
        }
        append(" and follow ")
        withLink(
            LinkAnnotation.Url(
                url = helpUrl,
                styles = linkStyle,
                linkInteractionListener = LinkInteractionListener { onOpenUrl(helpUrl) },
            ),
        ) {
            append("these steps")
        }
        append(" to download your data from Instagram.")
    }

    val step2 = buildAnnotatedString {
        append("Select: ")
        withStyle(highlightStyle) {
            append("Some of your information \u2192 Followers and following")
        }
        append(", format ")
        withStyle(monoStyle) { append("JSON") }
        append(" or ")
        withStyle(monoStyle) { append("HTML") }
        append(", date range ")
        withStyle(highlightStyle) { append("All time") }
        append(", download to device.")
    }

    val step3 = buildAnnotatedString {
        append("Once you receive an email that your data is ready, download and extract the zip file.")
    }

    val step4 = buildAnnotatedString {
        append("Upload the follower and following files above \u2014 typically ")
        withStyle(monoStyle) { append("followers_1.html") }
        append(" / ")
        withStyle(monoStyle) { append("following.html") }
        append(" (or ")
        withStyle(monoStyle) { append(".json") }
        append(").")
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.how_to_use_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            InstructionStep(number = 1, text = step1)
            InstructionStep(number = 2, text = step2)
            InstructionStep(number = 3, text = step3)
            InstructionStep(number = 4, text = step4)
        }

        Spacer(modifier = Modifier.height(16.dp))

        FilledTonalButton(
            onClick = { onOpenUrl(tutorialUrl) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("tutorial_link_button"),
        ) {
            Text(
                text = stringResource(R.string.tutorial_link_label),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun InstructionStep(
    number: Int,
    text: AnnotatedString,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(24.dp)
                .background(colors.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.onSecondaryContainer,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun AboutSection(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.about_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.about_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.about_deactivated_note),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun FooterSection(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.footer_disclaimer),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    )
}
