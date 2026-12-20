package com.ddi.platform.feature.settings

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
import com.ddi.platform.core.designsystem.ScreenTitle
import com.ddi.platform.core.domain.SupportedLanguages

/**
 * Language settings (v1.2 Sec. 39.3 / 50.7). The selector is driven by
 * [SupportedLanguages] (market configuration); excluded codes are filtered
 * by `visibleLanguages` before they can ever reach this list. Arabic keeps
 * full RTL support.
 */
@Composable
fun LanguageSettingsScreen(
    selectedCode: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.language_title))
        Text(
            text = stringResource(R.string.language_body),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        SupportedLanguages.forEach { (code, label) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DdiTokens.MinTouchTarget)
                    .selectable(
                        selected = code == selectedCode,
                        role = Role.RadioButton,
                    ) { onSelect(code) }
                    .padding(horizontal = DdiTokens.SpaceMd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = code == selectedCode, onClick = null)
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = DdiTokens.SpaceSm),
                )
            }
        }
    }
}
