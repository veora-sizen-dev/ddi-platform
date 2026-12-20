package com.ddi.platform.feature.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.ddi.platform.R
import com.ddi.platform.core.designsystem.DdiTokens
import com.ddi.platform.core.designsystem.PrimaryAction
import com.ddi.platform.core.designsystem.ScreenTitle
import com.ddi.platform.core.domain.Capability

/**
 * SH-GEN-001 workspace/context resolver (scaffold form).
 *
 * Production behavior (§31.3): after OIDC sign-in, resolve organizations and
 * server-granted capabilities; force explicit selection when the user belongs
 * to several; clear cached data on switch. Here the radio list is a local
 * preview of the four capability-gated modules and grants nothing.
 */
@Composable
fun WorkspaceScreen(
    selected: Capability,
    onSelect: (Capability) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.workspace_title))
        Text(
            text = stringResource(R.string.workspace_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        Capability.entries.forEach { capability ->
            val label = stringResource(
                when (capability) {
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
                    .selectable(
                        selected = capability == selected,
                        role = Role.RadioButton,
                    ) { onSelect(capability) }
                    .padding(horizontal = DdiTokens.SpaceMd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = capability == selected, onClick = null)
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = DdiTokens.SpaceSm),
                )
            }
        }
        Text(
            text = stringResource(R.string.auth_not_wired),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        PrimaryAction(
            text = stringResource(R.string.workspace_continue),
            onClick = onContinue,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
    }
}
