package app.pwhs.blockads.ui.callblock.component

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.pwhs.blockads.R
import app.pwhs.blockads.data.callblock.BlockedCall
import app.pwhs.blockads.data.callblock.CallBlockReason
import app.pwhs.blockads.ui.theme.BlockadsTheme

@Composable
fun BlockedCallRow(
    call: BlockedCall,
    isAllowed: Boolean,
    onAllow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = call.number.ifEmpty { stringResource(R.string.call_block_reason_hidden) },
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "${reasonText(call)} · ${DateUtils.getRelativeTimeSpanString(call.timestamp)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when {
            call.number.isEmpty() -> Unit
            isAllowed -> Text(
                text = stringResource(R.string.call_block_log_allowed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            else -> TextButton(onClick = onAllow) { Text(stringResource(R.string.call_block_log_allow)) }
        }
    }
}

@Composable
private fun reasonText(call: BlockedCall): String = when (call.reason) {
    CallBlockReason.RULE -> stringResource(R.string.call_block_reason_rule, call.matchedPattern)
    CallBlockReason.UNKNOWN_NUMBER -> stringResource(R.string.call_block_reason_unknown)
    CallBlockReason.HIDDEN_NUMBER -> stringResource(R.string.call_block_reason_hidden)
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BlockedCallRowPreview() {
    BlockadsTheme {
        BlockedCallRow(
            call = BlockedCall(number = "02412345678", reason = CallBlockReason.RULE, matchedPattern = "024*"),
            isAllowed = false,
            onAllow = {},
        )
    }
}
