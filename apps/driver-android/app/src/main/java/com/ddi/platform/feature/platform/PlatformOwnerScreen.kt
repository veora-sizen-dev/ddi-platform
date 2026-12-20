package com.ddi.platform.feature.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.ddi.platform.BuildConfig
import com.ddi.platform.R
import com.ddi.platform.core.designsystem.DdiTokens
import com.ddi.platform.core.designsystem.LabelValueRow
import com.ddi.platform.core.designsystem.PrimaryAction
import com.ddi.platform.core.designsystem.ScreenTitle
import com.ddi.platform.core.domain.Capability

/**
 * Platform Owner development environment / console (PA-001…PA-005 companion):
 * configuration visibility, sync monitoring, capability preview, and
 * lifecycle notes.
 *
 * Hard rules honored here:
 * - Read-only toward the server: configuration, feature flags (§30.9),
 *   policy (§34/PA-003), and forced-update (§31.13) are server-managed;
 *   this screen displays, it does not override.
 * - The capability preview changes local UI only and grants nothing;
 *   authorization is re-checked server-side on every call (§7).
 * - No secrets are shown or stored. The API base URL is a build-time
 *   placeholder until a real environment is configured (README).
 */
@Composable
fun PlatformOwnerScreen(
    capability: Capability,
    pendingCount: Int,
    conflictCount: Int,
    onSelectCapability: (Capability) -> Unit,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.platform_title))
        Text(
            text = stringResource(R.string.platform_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )

        Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
            Column(Modifier.padding(DdiTokens.SpaceMd)) {
                LabelValueRow(
                    label = stringResource(R.string.platform_environment),
                    value = BuildConfig.FLAVOR + " " + BuildConfig.BUILD_TYPE,
                )
                LabelValueRow(
                    label = stringResource(R.string.platform_api_base),
                    value = BuildConfig.API_BASE_URL,
                )
                LabelValueRow(
                    label = "version",
                    value = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                )
            }
        }

        Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
            Column(
                Modifier.padding(DdiTokens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
            ) {
                Text(
                    text = stringResource(R.string.platform_queue_depth, pendingCount),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.platform_conflicts, conflictCount),
                    style = MaterialTheme.typography.bodyLarge,
                )
                PrimaryAction(
                    text = stringResource(R.string.queue_sync_now),
                    onClick = onSyncNow,
                )
            }
        }

        Text(
            text = stringResource(R.string.platform_capability_preview),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        Capability.entries.forEach { entry ->
            val label = stringResource(
                when (entry) {
                    Capability.DRIVER -> R.string.role_driver
                    Capability.CUSTOMER -> R.string.role_customer
                    Capability.SERVICES_OWNER -> R.string.role_owner
                    Capability.PLATFORM_OWNER -> R.string.role_platform_owner
                },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DdiTokens.MinTouchTarget)
                    .selectable(selected = entry == capability, role = Role.RadioButton) {
                        onSelectCapability(entry)
                    }
                    .padding(horizontal = DdiTokens.SpaceMd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = entry == capability, onClick = null)
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = DdiTokens.SpaceSm),
                )
            }
        }

        Text(
            text = stringResource(R.string.platform_feature_flags),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        Text(
            text = stringResource(R.string.platform_lifecycle),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
    }
}
