package app.pwhs.blockads.ui.callblock.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.pwhs.blockads.R
import app.pwhs.blockads.data.callblock.CallRuleAction
import app.pwhs.blockads.ui.theme.BlockadsTheme

@Composable
fun AddCallRuleDialog(
    action: CallRuleAction,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val isBlock = action == CallRuleAction.BLOCK
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (isBlock) R.string.call_block_dialog_title_block else R.string.call_block_dialog_title_allow))
        },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.call_block_dialog_label)) },
                    singleLine = true,
                    // Phone keyboards still offer * and +, and x can be typed as *.
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(if (isBlock) R.string.call_block_dialog_hint_block else R.string.call_block_dialog_hint_allow),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(input) }, enabled = input.isNotBlank()) {
                Text(stringResource(R.string.call_block_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AddCallRuleDialogPreview() {
    BlockadsTheme {
        AddCallRuleDialog(action = CallRuleAction.BLOCK, onConfirm = {}, onDismiss = {})
    }
}
