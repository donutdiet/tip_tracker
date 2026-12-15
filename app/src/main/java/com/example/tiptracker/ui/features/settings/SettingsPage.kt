package com.example.tiptracker.ui.features.settings

import com.example.tiptracker.ui.components.AppSlider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.tooling.preview.Preview
import com.example.tiptracker.ui.components.LabeledSwitch
import com.example.tiptracker.ui.theme.TipTrackerTheme
import com.example.tiptracker.utils.LocationPermissionStatus
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(
    uiState: SettingsState,
    onAction: (SettingsAction) -> Unit,
    locationStatus: LocationPermissionStatus,
    onLocationClick: () -> Unit,
    onPremiumClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Use local values to display on UI as user scrolls; only write to DataStore on slider release
    var localTipPreset1Value by remember { mutableFloatStateOf(uiState.tipPreset1Percent.toFloat()) }
    var localTipPreset2Value by remember { mutableFloatStateOf(uiState.tipPreset2Percent.toFloat()) }

    LaunchedEffect(uiState.tipPreset1Percent, uiState.tipPreset2Percent) {
        localTipPreset1Value = uiState.tipPreset1Percent.toFloat()
        localTipPreset2Value = uiState.tipPreset2Percent.toFloat()
    }

    Column(
        modifier = modifier
            .padding(vertical = 4.dp, horizontal = 16.dp)
            .fillMaxSize()
    ) {
        // Hidden until premium status is known, so it never flips from Upgrade to Premium
        if (uiState.isPremium != null) {
            // No inner padding: the row pads itself so its tap ripple fills the box
            SettingsSection(title = null, contentPadding = PaddingValues(0.dp)) {
                PremiumSettingRow(isPremium = uiState.isPremium, onClick = onPremiumClick)
            }
        }

        SettingsSection("Appearance") {
            LabeledSwitch(
                label = "Dark Mode",
                checked = uiState.darkMode,
                onToggle = { onAction(SettingsAction.setDarkMode(!uiState.darkMode)) }
            )
        }

        SettingsSection("Tip presets") {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tip Percent Preset 1", style = MaterialTheme.typography.labelLarge)
                Text("${localTipPreset1Value.roundToInt()}%")
            }
            AppSlider(
                value = localTipPreset1Value,
                onValueChange = { localTipPreset1Value = it },
                onValueChangeFinished = { onAction(SettingsAction.setTipPreset1Percent(localTipPreset1Value.roundToInt())) },
                valueRange = 0f..50f
            )

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tip Percent Preset 2", style = MaterialTheme.typography.labelLarge)
                Text("${localTipPreset2Value.roundToInt()}%")
            }
            AppSlider(
                value = localTipPreset2Value,
                onValueChange = { localTipPreset2Value = it },
                onValueChangeFinished = { onAction(SettingsAction.setTipPreset2Percent(localTipPreset2Value.roundToInt())) },
                valueRange = 0f..50f
            )
        }

        // No inner padding: the row pads itself so its tap ripple fills the box
        SettingsSection("Restaurant search", contentPadding = PaddingValues(0.dp)) {
            LocationSettingRow(status = locationStatus, onClick = onLocationClick)
        }
    }
}

/**
 * A group of settings on a tinted box (the same surface as the linked-place box), under its
 * [title] if it has one.
 */
@Composable
private fun SettingsSection(
    title: String?,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    if (title != null) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 6.dp)
        )
    } else {
        Spacer(modifier = Modifier.height(16.dp))
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** Opens the paywall, or for premium users the Customer Center to manage their plan. */
@Composable
private fun PremiumSettingRow(isPremium: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isPremium) "Premium" else "Upgrade to Premium",
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = if (isPremium) {
                    "Manage your plan or restore purchases."
                } else {
                    "Google search, the map, and unlimited Quick match."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Standard settings switch row: the switch shows whether the permission is granted. Tapping
 * asks for it when Android still allows that; otherwise (already on, or blocked after
 * denials) it opens the app's system settings, the only place it can be changed.
 */
@Composable
private fun LocationSettingRow(status: LocationPermissionStatus, onClick: () -> Unit) {
    val granted = status == LocationPermissionStatus.Granted
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = granted,
                role = Role.Switch,
                onValueChange = { onClick() }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Nearby restaurants", style = MaterialTheme.typography.labelLarge)
            Text(
                text = if (status == LocationPermissionStatus.SettingsRequired) {
                    "Location access is blocked. Tap to allow it in system settings."
                } else {
                    "Show places near you first, using your approximate location."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        // The row handles the tap so the whole row is the touch target
        Switch(checked = granted, onCheckedChange = null)
    }
}

@Preview(showBackground = true)
@Composable
fun SettingsPagePreview() {
    TipTrackerTheme { 
        SettingsPage(
            uiState = SettingsState(),
            onAction = {},
            locationStatus = LocationPermissionStatus.CanRequest,
            onLocationClick = {},
            onPremiumClick = {}
        )
    }
}