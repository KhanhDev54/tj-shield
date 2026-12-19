package app.pwhs.blockads.ui.callblock.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.pwhs.blockads.R
import app.pwhs.blockads.ui.callblock.CallBlockIntent
import app.pwhs.blockads.ui.callblock.CallBlockUiState
import app.pwhs.blockads.ui.settings.component.SettingsCard
import app.pwhs.blockads.ui.settings.component.SettingsToggleItem
import app.pwhs.blockads.ui.theme.BlockadsTheme

private val CallBlockTint = Color(0xFFDC2626)

@Composable
fun CallBlockStatusCard(
    state: CallBlockUiState,
    onIntent: (CallBlockIntent) -> Unit,
    onRequestRole: () -> Unit,
    onRequestContacts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsCard(modifier = modifier) {
        when {
            !state.isSupported -> MessageText(stringResource(R.string.call_block_unsupported))
            !state.hasRole -> RoleRequest(onRequestRole)
            else -> Toggles(state, onIntent, onRequestContacts)
        }
    }
}

@Composable
private fun RoleRequest(onRequestRole: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Text(
            text = stringResource(R.string.call_block_role_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(R.string.call_block_role_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        Button(onClick = onRequestRole) { Text(stringResource(R.string.call_block_role_button)) }
    }
}

@Composable
private fun Toggles(
    state: CallBlockUiState,
    onIntent: (CallBlockIntent) -> Unit,
    onRequestContacts: () -> Unit,
) {
    Column {
        SettingsToggleItem(
            icon = Icons.Filled.PhoneDisabled,
            iconTint = CallBlockTint,
            title = stringResource(R.string.call_block_enable_title),
            subtitle = stringResource(R.string.call_block_enable_desc),
            isChecked = state.enabled,
            onCheckedChange = { onIntent(CallBlockIntent.SetEnabled(it)) },
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f),
        )
        SettingsToggleItem(
            icon = Icons.Filled.PersonOff,
            iconTint = CallBlockTint,
            title = stringResource(R.string.call_block_unknown_title),
            subtitle = stringResource(R.string.call_block_unknown_desc),
            isChecked = state.blockUnknownNumbers,
            onCheckedChange = { block ->
                onIntent(CallBlockIntent.SetBlockUnknownNumbers(block))
                if (block && !state.hasContactsPermission) onRequestContacts()
            },
        )
        if (state.blockUnknownNumbers && !state.hasContactsPermission) {
            MessageText(stringResource(R.string.call_block_contacts_hint))
            TextButton(onClick = onRequestContacts, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.call_block_contacts_button))
            }
        }
    }
}

@Composable
private fun MessageText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CallBlockStatusCardPreview() {
    BlockadsTheme {
        CallBlockStatusCard(
            state = CallBlockUiState(hasRole = true, blockUnknownNumbers = true),
            onIntent = {},
            onRequestRole = {},
            onRequestContacts = {},
        )
    }
}
