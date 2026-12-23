package app.pwhs.blockads.ui.gamemode.component

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pwhs.blockads.R
import app.pwhs.blockads.ui.settings.component.SettingsToggleItem

/** Switch that takes games offline in the background, with a way to grant the access it needs. */
@Composable
fun BackgroundNetworkToggle(
    isChecked: Boolean,
    hasUsageAccess: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsToggleItem(
            icon = Icons.Filled.CloudOff,
            iconTint = Color(0xFF7C3AED),
            title = stringResource(R.string.game_mode_background_title),
            subtitle = stringResource(R.string.game_mode_background_desc),
            isChecked = isChecked,
            onCheckedChange = onCheckedChange
        )
        if (isChecked && !hasUsageAccess) UsageAccessRequest()
    }
}

@Composable
private fun UsageAccessRequest() {
    val context = LocalContext.current
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(
            text = stringResource(R.string.game_mode_background_access_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
        TextButton(
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        ) { Text(stringResource(R.string.app_management_grant_permission)) }
    }
}
