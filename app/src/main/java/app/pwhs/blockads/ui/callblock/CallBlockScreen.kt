package app.pwhs.blockads.ui.callblock

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pwhs.blockads.R
import app.pwhs.blockads.data.callblock.CallRuleAction
import app.pwhs.blockads.service.callblock.CallScreeningRole
import app.pwhs.blockads.ui.callblock.component.AddCallRuleDialog
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallBlockScreen(
    modifier: Modifier = Modifier,
    viewModel: CallBlockViewModel = koinViewModel(),
    onNavigateBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var addDialogAction by rememberSaveable { mutableStateOf<CallRuleAction?>(null) }
    val refresh = { viewModel.processIntent(CallBlockIntent.RefreshSystemState) }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            snackbarHostState.showSnackbar(CallBlockMessages.textOf(context, effect))
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.call_block_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.accessibility_navigate_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        CallBlockContent(
            state = state,
            contentPadding = innerPadding,
            onIntent = viewModel::processIntent,
            onRequestRole = { CallScreeningRole(context).requestIntent()?.let { roleLauncher.launch(it) } },
            onRequestContacts = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
            onAddRule = { addDialogAction = it },
        )
    }

    addDialogAction?.let { action ->
        AddCallRuleDialog(
            action = action,
            onConfirm = { input ->
                viewModel.processIntent(CallBlockIntent.AddRule(input, action))
                addDialogAction = null
            },
            onDismiss = { addDialogAction = null },
        )
    }
}
