package app.pwhs.blockads.ui.callblock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.pwhs.blockads.R
import app.pwhs.blockads.data.callblock.BlockedCall
import app.pwhs.blockads.data.callblock.CallBlockReason
import app.pwhs.blockads.data.callblock.CallRule
import app.pwhs.blockads.data.callblock.CallRuleAction
import app.pwhs.blockads.data.callblock.CallRuleType
import app.pwhs.blockads.ui.callblock.component.BlockedCallRow
import app.pwhs.blockads.ui.callblock.component.CallBlockStatusCard
import app.pwhs.blockads.ui.callblock.component.CallRuleRow
import app.pwhs.blockads.ui.settings.component.SectionHeader
import app.pwhs.blockads.ui.theme.BlockadsTheme

@Composable
fun CallBlockContent(
    state: CallBlockUiState,
    contentPadding: PaddingValues,
    onIntent: (CallBlockIntent) -> Unit,
    onRequestRole: () -> Unit,
    onRequestContacts: () -> Unit,
    onAddRule: (CallRuleAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        item {
            CallBlockStatusCard(state, onIntent, onRequestRole, onRequestContacts)
            Spacer(modifier = Modifier.height(20.dp))
        }
        if (!state.isSupported) return@LazyColumn

        ruleSection(
            title = R.string.call_block_rules_header,
            description = R.string.call_block_rules_desc,
            empty = R.string.call_block_rules_empty,
            rules = state.blockRules,
            onAdd = { onAddRule(CallRuleAction.BLOCK) },
            onIntent = onIntent,
        )
        ruleSection(
            title = R.string.call_block_allow_header,
            description = R.string.call_block_allow_desc,
            empty = R.string.call_block_allow_empty,
            rules = state.allowRules,
            onAdd = { onAddRule(CallRuleAction.ALLOW) },
            onIntent = onIntent,
        )
        item {
            SectionRow(
                title = R.string.call_block_log_header,
                description = R.string.call_block_log_desc,
                actionLabel = R.string.call_block_log_clear.takeIf { state.blockedCalls.isNotEmpty() },
                onAction = { onIntent(CallBlockIntent.ClearBlockedCalls) },
            )
        }
        if (state.blockedCalls.isEmpty()) {
            item { EmptyText(R.string.call_block_log_empty) }
        }
        items(state.blockedCalls, key = { "call-${it.id}" }) { call ->
            BlockedCallRow(
                call = call,
                isAllowed = call.number in state.allowedNumbers,
                onAllow = { onIntent(CallBlockIntent.AlwaysAllow(call.number)) },
            )
        }
    }
}

private fun LazyListScope.ruleSection(
    title: Int,
    description: Int,
    empty: Int,
    rules: List<CallRule>,
    onAdd: () -> Unit,
    onIntent: (CallBlockIntent) -> Unit,
) {
    item {
        SectionRow(title = title, description = description, actionLabel = R.string.call_block_add, onAction = onAdd)
    }
    if (rules.isEmpty()) {
        item { EmptyText(empty) }
    }
    items(rules, key = { "rule-${it.id}" }) { rule ->
        CallRuleRow(rule = rule, onDelete = { onIntent(CallBlockIntent.DeleteRule(rule.id)) })
    }
    item { Spacer(modifier = Modifier.height(20.dp)) }
}

@Composable
private fun SectionRow(title: Int, description: Int, actionLabel: Int?, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SectionHeader(
            title = stringResource(title),
            description = stringResource(description),
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null) {
            TextButton(onClick = onAction) {
                if (actionLabel == R.string.call_block_add) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                }
                Text(stringResource(actionLabel))
            }
        }
    }
}

@Composable
private fun EmptyText(text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
    )
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CallBlockContentPreview() {
    BlockadsTheme {
        CallBlockContent(
            state = CallBlockUiState(
                hasRole = true,
                blockRules = listOf(CallRule(1, "024*", CallRuleType.PREFIX, CallRuleAction.BLOCK)),
                blockedCalls = listOf(BlockedCall(1, "02412345678", CallBlockReason.RULE, "024*")),
            ),
            contentPadding = PaddingValues(),
            onIntent = {},
            onRequestRole = {},
            onRequestContacts = {},
            onAddRule = {},
        )
    }
}
