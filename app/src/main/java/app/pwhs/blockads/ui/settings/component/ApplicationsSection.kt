package app.pwhs.blockads.ui.settings.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pwhs.blockads.R

@Composable
fun ApplicationsSection(
    onNavigateToAppManagement: () -> Unit,
    onNavigateToTrustedNetworks: () -> Unit = {},
    onNavigateToGameMode: () -> Unit = {},
    onNavigateToCallBlock: () -> Unit = {},
    excludeLan: Boolean = true,
    onSetExcludeLan: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f)

    Column(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.settings_category_apps),
            description = stringResource(R.string.settings_category_apps_desc)
        )
        Spacer(modifier = Modifier.height(10.dp))

        SettingsCard {
            Column {
                // 1. App Management / Whitelist
                SettingItem(
                    iconPainter = painterResource(R.drawable.ic_settings_app_management),
                    iconTint = Color(0xFFEA580C),
                    title = stringResource(R.string.app_management_title),
                    desc = stringResource(R.string.app_management_desc),
                    onClick = onNavigateToAppManagement
                )

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = dividerColor)

                // 3. Trusted Wi-Fi Networks
                SettingItem(
                    iconPainter = painterResource(R.drawable.ic_settings_trusted_wifi),
                    iconTint = Color(0xFF059669),
                    title = stringResource(R.string.trusted_networks_title),
                    desc = stringResource(R.string.trusted_networks_settings_desc),
                    onClick = onNavigateToTrustedNetworks
                )

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = dividerColor)

                // 4. Game Mode
                SettingItem(
                    icon = Icons.Filled.SportsEsports,
                    iconTint = Color(0xFF7C3AED),
                    title = stringResource(R.string.game_mode_title),
                    desc = stringResource(R.string.game_mode_settings_desc),
                    onClick = onNavigateToGameMode
                )

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = dividerColor)

                // 5. Call blocking
                SettingItem(
                    icon = Icons.Filled.PhoneDisabled,
                    iconTint = Color(0xFFDC2626),
                    title = stringResource(R.string.call_block_title),
                    desc = stringResource(R.string.call_block_settings_desc),
                    onClick = onNavigateToCallBlock
                )

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = dividerColor)

                // 6. Exclude LAN Traffic (Split Kill Switch)
                SettingsToggleItem(
                    iconPainter = painterResource(R.drawable.ic_settings_exclude_lan),
                    iconTint = Color(0xFF059669),
                    title = stringResource(R.string.exclude_lan_title),
                    subtitle = stringResource(R.string.exclude_lan_description),
                    isChecked = excludeLan,
                    onCheckedChange = onSetExcludeLan
                )
            }
        }
    }
}
