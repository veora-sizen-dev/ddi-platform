package com.ddi.platform.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddi.platform.R

/**
 * Shared components (§31.2). Accessibility basics (§31.9): every actionable
 * element has a text label for TalkBack, targets are ≥48dp (≥56dp for
 * primary actions), and status chips carry text — never color alone.
 */

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = modifier
            .padding(horizontal = DdiTokens.SpaceMd, vertical = DdiTokens.SpaceMd)
            .semantics { heading() },
    )
}

/** Chip whose label is the state-machine vocabulary verbatim (§31.2). */
@Composable
fun StatusChip(label: String, modifier: Modifier = Modifier) {
    AssistChip(
        onClick = {},
        label = { Text(label) },
        modifier = modifier.sizeIn(minHeight = DdiTokens.MinTouchTarget),
        colors = AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

@Composable
fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiTokens.PrimaryActionHeight),
    ) { Text(text) }
}

@Composable
fun SecondaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiTokens.MinTouchTarget),
    ) { Text(text) }
}

/** Offline banner (§31.2): queued work is visible, never silent. */
@Composable
fun OfflineBanner(pendingCount: Int, modifier: Modifier = Modifier) {
    if (pendingCount <= 0) return
    Card(modifier = modifier.fillMaxWidth().padding(DdiTokens.SpaceMd)) {
        Column(Modifier.padding(DdiTokens.SpaceMd)) {
            Text(
                text = stringResource(R.string.offline_banner),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.queue_saved_waiting) + " ($pendingCount)",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Placeholder for specified-but-not-yet-built screens (route + gate exist). */
@Composable
fun PlaceholderScreen(specId: String, title: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(DdiTokens.SpaceMd)) {
        ScreenTitle(stringResource(R.string.screen_placeholder_title, "$specId — $title"))
        Text(
            text = stringResource(R.string.screen_placeholder_body),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
fun LabelValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = DdiTokens.SpaceXs),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
