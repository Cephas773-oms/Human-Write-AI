package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.model.UiState
import com.example.ui.auth.OnboardingRegistrationScreen
import com.example.ui.auth.signOut
import com.example.ui.components.copyWebAccessUrl
import com.example.ui.components.openWebAccessUrl
import com.example.ui.components.shareWebAccessUrl
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueLight
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

object AppRoutes {
    const val DASHBOARD = "dashboard"
    const val WORKSPACE = "workspace"
    const val HISTORY = "history"
    const val PROFILE = "profile"
    const val ADMIN = "admin"
}

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthenticatedAppShell(
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val accountState by viewModel.userAccountState.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val subscriptionState by viewModel.subscriptionState.collectAsStateWithLifecycle()
    val systemSettings by viewModel.systemSettings.collectAsStateWithLifecycle()
    val documentsState by viewModel.documentsState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisResultsState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val workspaceState by viewModel.workspace.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val isSavingOnboarding by viewModel.isSavingOnboarding.collectAsStateWithLifecycle()
    val onboardingError by viewModel.onboardingError.collectAsStateWithLifecycle()

    val adminUsersState by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val adminSubscriptionsState by viewModel.adminSubscriptionsState.collectAsStateWithLifecycle()
    val adminUsageRecordsState by viewModel.adminUsageRecordsState.collectAsStateWithLifecycle()
    val adminTransactionsState by viewModel.adminTransactionsState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showBrowserLinkDialog by remember { mutableStateOf(false) }
    val webAccessUrl = stringResource(R.string.web_access_url)

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    // Gate on profile loading / registration onboarding
    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                CircularProgressIndicator(
                    color = BrandBlue,
                    modifier = Modifier.align(Alignment.Center)
                )
                Text(
                    text = stringResource(R.string.designed_by_credit),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp)
                        .testTag("designed_by_footer")
                )
            }
            return
        }
        is UiState.Success -> {
            if (pState.data == null) {
                OnboardingRegistrationScreen(
                    initialName = viewModel.currentDisplayName,
                    email = viewModel.currentUserEmail,
                    isSaving = isSavingOnboarding,
                    errorMessage = onboardingError,
                    onCompleteRegistration = viewModel::completeOnboarding,
                    onSignOut = { signOut(credentialManager, scope) }
                )
                return
            }
        }
        is UiState.Error -> {
            // Fall through and allow user to retry or view error in shell
        }
    }

    val userAccount = (accountState as? UiState.Success)?.data
    val userProfile = (profileState as? UiState.Success)?.data
    val subscription = (subscriptionState as? UiState.Success)?.data
    val isAdmin = userAccount?.role == "admin" ||
        viewModel.currentUserEmail.equals("cephasamuyao@gmail.com", ignoreCase = true)

    val destinations = remember(isAdmin) {
        buildList {
            add(NavDestination(AppRoutes.DASHBOARD, "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard))
            add(NavDestination(AppRoutes.WORKSPACE, "Workspace", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome))
            add(NavDestination(AppRoutes.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History))
            add(NavDestination(AppRoutes.PROFILE, "Account", Icons.Filled.Person, Icons.Outlined.Person))
            if (isAdmin) {
                add(NavDestination(AppRoutes.ADMIN, "Admin", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings))
            }
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AppRoutes.DASHBOARD

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_system_logo),
                                contentDescription = stringResource(R.string.app_name),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                text = when (currentRoute) {
                                    AppRoutes.WORKSPACE -> "Writing Studio"
                                    AppRoutes.HISTORY -> "Document History"
                                    AppRoutes.PROFILE -> "Account & Plans"
                                    AppRoutes.ADMIN -> "Admin Console"
                                    else -> stringResource(R.string.app_name)
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showBrowserLinkDialog = true },
                            modifier = Modifier.testTag("topbar_web_access_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = "Browser access link",
                                tint = Color(0xFF93C5FD)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = DeepNavy,
                        titleContentColor = PureWhite
                    )
                )
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp,
                            windowInsets = WindowInsets(0, 0, 0, 0)
                        ) {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = BrandBlue,
                                        selectedTextColor = BrandBlue,
                                        indicatorColor = BrandBlueLight
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                    Surface(
                        color = DeepNavy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.designed_by_credit),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(vertical = 5.dp, horizontal = 12.dp)
                                .testTag("designed_by_footer")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoutes.DASHBOARD,
                        modifier = Modifier.widthIn(max = 1100.dp).fillMaxSize()
                    ) {
                        composable(AppRoutes.DASHBOARD) {
                            StudentDashboardScreen(
                                userAccount = userAccount,
                                userProfile = userProfile,
                                subscription = subscription,
                                systemSettings = systemSettings,
                                historyState = historyState,
                                onOpenTool = { tool ->
                                    viewModel.selectTool(tool)
                                    navigateTo(AppRoutes.WORKSPACE)
                                },
                                onOpenWorkspace = { navigateTo(AppRoutes.WORKSPACE) },
                                onOpenHistory = { navigateTo(AppRoutes.HISTORY) },
                                onOpenPlans = { navigateTo(AppRoutes.PROFILE) }
                            )
                        }
                        composable(AppRoutes.WORKSPACE) {
                            WritingWorkspaceScreen(
                                state = workspaceState,
                                systemSettings = systemSettings,
                                onSelectTool = viewModel::selectTool,
                                onSelectStyle = viewModel::selectStyle,
                                onUpdateTitle = viewModel::updateTitle,
                                onUpdateInputText = viewModel::updateInputText,
                                onUndo = viewModel::undo,
                                onRedo = viewModel::redo,
                                onClear = viewModel::clearWorkspace,
                                onImportUri = viewModel::importFile,
                                onExportUri = viewModel::exportDocument,
                                onRunTool = viewModel::runActiveTool,
                                onToggleAutoVerify = viewModel::toggleAutoVerifyNaturalness,
                                onToggleAutoDeepPolish = viewModel::toggleAutoDeepPolish,
                                onRefineDeeper = viewModel::refineOutputDeeper,
                                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                        composable(AppRoutes.HISTORY) {
                            DocumentHistoryScreen(
                                documentsState = documentsState,
                                analysisState = analysisState,
                                onOpenInWorkspace = { doc ->
                                    viewModel.openSavedDocument(doc)
                                    navigateTo(AppRoutes.WORKSPACE)
                                },
                                onDeleteDocument = viewModel::deleteDocument,
                                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                        composable(AppRoutes.PROFILE) {
                            ProfileAndPlansScreen(
                                userAccount = userAccount,
                                userProfile = userProfile,
                                subscription = subscription,
                                systemSettings = systemSettings,
                                transactionsState = transactionsState,
                                onUpdateProfile = viewModel::updateProfile,
                                onRequestPremiumUpgrade = viewModel::requestUpgradeToPremium,
                                onSignOut = { signOut(credentialManager, scope) },
                                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                        if (isAdmin) {
                            composable(AppRoutes.ADMIN) {
                                AdminDashboardScreen(
                                    usersState = adminUsersState,
                                    subscriptionsState = adminSubscriptionsState,
                                    usageRecordsState = adminUsageRecordsState,
                                    transactionsState = adminTransactionsState,
                                    systemSettings = systemSettings,
                                    onUpdateUser = viewModel::adminUpdateUser,
                                    onUpdateSubscription = viewModel::adminUpdateSubscription,
                                    onUpdateTransactionStatus = viewModel::adminUpdateTransactionStatus,
                                    onSaveSystemSettings = viewModel::adminSaveSystemSettings
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBrowserLinkDialog) {
        AlertDialog(
            onDismissRequest = { showBrowserLinkDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Language, contentDescription = null, tint = BrandBlue)
                    Text("Browser Access Link")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Anyone who prefers using HumanWrite AI in a browser instead of downloading the APK can open this link directly:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = webAccessUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandBlue,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                copyWebAccessUrl(context, webAccessUrl)
                                showBrowserLinkDialog = false
                                scope.launch { snackbarHostState.showSnackbar("Browser link copied.") }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = {
                                showBrowserLinkDialog = false
                                shareWebAccessUrl(context, webAccessUrl)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                            Text("Share")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showBrowserLinkDialog = false
                    openWebAccessUrl(context, webAccessUrl)
                }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                    Text("Open in Browser")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBrowserLinkDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}
