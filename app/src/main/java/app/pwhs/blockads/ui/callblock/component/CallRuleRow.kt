package app.pwhs.blockads.ui.callblock.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.pwhs.blockads.R
import app.pwhs.blockads.data.callblock.CallRule
import app.pwhs.blockads.data.callblock.CallRuleAction
import app.pwhs.blockads.data.callblock.CallRuleType
import app.pwhs.blockads.ui.theme.BlockadsTheme

@Composable
fun CallRuleRow(
    rule: CallRule,
    onDelete: () -> Unit,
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
                text = rule.pattern,
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = stringResource(ruleTypeLabel(rule.type)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.call_block_delete_rule))
        }
    }
}

fun ruleTypeLabel(type: CallRuleType): Int = when (type) {
    CallRuleType.EXACT -> R.string.call_block_type_exact
    CallRuleType.PREFIX -> R.string.call_block_type_prefix
    CallRuleType.PATTERN -> R.string.call_block_type_pattern
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CallRuleRowPreview() {
    BlockadsTheme {
        CallRuleRow(
            rule = CallRule(pattern = "024*", type = CallRuleType.PREFIX, action = CallRuleAction.BLOCK),
            onDelete = {},
        )
    }
}
