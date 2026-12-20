package com.ddi.platform.feature.driver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddi.platform.R
import com.ddi.platform.core.designsystem.DdiTokens
import com.ddi.platform.core.designsystem.LabelValueRow
import com.ddi.platform.core.designsystem.PrimaryAction
import com.ddi.platform.core.designsystem.SecondaryAction
import com.ddi.platform.core.designsystem.ScreenTitle
import com.ddi.platform.core.designsystem.StatusChip
import com.ddi.platform.core.domain.DefaultInspectionChecks
import com.ddi.platform.core.domain.DemoData
import com.ddi.platform.core.domain.InspectionOutcome
import com.ddi.platform.core.domain.decimalToMinor
import com.ddi.platform.core.domain.evaluateInspection
import com.ddi.platform.core.domain.minorToDecimal

/**
 * Driver v1.2 screens (Sec. 41): earnings/payout state, pre-trip vehicle
 * inspection (critical defect blocks), safety/emergency (Sec. 41.6).
 * Earnings are a labeled local demo projection; inspection submits through
 * the offline outbox.
 */

@Composable
fun EarningsScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.earnings_title))
        Text(
            text = stringResource(R.string.demo_data_notice),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        DemoData.earnings.forEach { earning ->
            Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
                Column(
                    Modifier.padding(DdiTokens.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                ) {
                    Text(
                        stringResource(R.string.earnings_job, earning.jobReference),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    StatusChip(
                        label = if (earning.payoutState == "PAID") {
                            stringResource(R.string.payout_paid)
                        } else {
                            stringResource(R.string.payout_pending)
                        },
                    )
                    Text(stringResource(R.string.product_price, earning.amount, earning.currencyCode))
                }
            }
        }
        val pendingMinor = DemoData.earnings
            .filter { it.payoutState == "PENDING" }
            .sumOf { decimalToMinor(it.amount) }
        Column(Modifier.padding(horizontal = DdiTokens.SpaceMd)) {
            LabelValueRow(
                label = stringResource(R.string.earnings_total_pending),
                value = minorToDecimal(pendingMinor) + " DZD",
            )
        }
    }
}

@Composable
fun VehicleInspectionScreen(
    onSubmit: (answers: Map<String, Boolean>, outcome: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // code -> passed; absent = not yet checked (never silently passed).
    var answers by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    val outcome = evaluateInspection(DefaultInspectionChecks, answers)
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.inspection_title))
        Text(
            text = stringResource(R.string.inspection_intro),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        DefaultInspectionChecks.forEach { check ->
            Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(DdiTokens.SpaceSm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(inspectionLabelRes(check.code)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (check.critical) {
                            StatusChip(label = stringResource(R.string.inspection_critical))
                        }
                    }
                    answers[check.code]?.let { passed ->
                        StatusChip(
                            label = if (passed) {
                                stringResource(R.string.action_pass)
                            } else {
                                stringResource(R.string.action_fail)
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(DdiTokens.SpaceSm),
                    horizontalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
                ) {
                    SecondaryAction(
                        text = stringResource(R.string.action_pass),
                        onClick = { answers = answers + (check.code to true) },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryAction(
                        text = stringResource(R.string.action_fail),
                        onClick = { answers = answers + (check.code to false) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Column(
            Modifier.padding(horizontal = DdiTokens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
        ) {
            when (outcome) {
                InspectionOutcome.INCOMPLETE ->
                    Text(stringResource(R.string.inspection_incomplete))
                InspectionOutcome.BLOCKED_CRITICAL_DEFECT -> {
                    StatusChip(label = "BLOCKED_CRITICAL_DEFECT")
                    Text(stringResource(R.string.inspection_blocked))
                }
                InspectionOutcome.PASSED_WITH_WARNINGS ->
                    Text(stringResource(R.string.inspection_warnings))
                InspectionOutcome.PASSED ->
                    Text(stringResource(R.string.inspection_passed))
            }
            PrimaryAction(
                text = stringResource(R.string.inspection_submit),
                enabled = outcome != InspectionOutcome.INCOMPLETE,
                onClick = { onSubmit(answers, outcome.name) },
            )
            Text(stringResource(R.string.not_server_confirmed))
        }
    }
}

private fun inspectionLabelRes(code: String): Int = when (code) {
    "BRAKES" -> R.string.check_brakes
    "LIGHTS" -> R.string.check_lights
    "TIRES" -> R.string.check_tires
    "STEERING" -> R.string.check_steering
    "MIRRORS" -> R.string.check_mirrors
    "HORN" -> R.string.check_horn
    "FLUIDS" -> R.string.check_fluids
    else -> R.string.check_cargo_restraints
}

/** Sec. 41.6: emergency services are distinct from platform support. */
@Composable
fun SafetyScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.safety_title))
        Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
            Column(
                Modifier.padding(DdiTokens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
            ) {
                Text(
                    stringResource(R.string.safety_emergency_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(R.string.safety_emergency_body))
            }
        }
        Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
            Column(
                Modifier.padding(DdiTokens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
            ) {
                Text(
                    stringResource(R.string.safety_platform_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(R.string.safety_platform_body))
            }
        }
        Text(
            text = stringResource(R.string.safety_location_note),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
    }
}
