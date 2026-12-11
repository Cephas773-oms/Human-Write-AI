package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Subscription
import com.example.data.model.SystemSettings
import com.example.data.model.Transaction
import com.example.data.model.UiState
import com.example.data.model.UsageRecord
import com.example.data.model.UserAccount
import com.example.data.model.WritingToolType
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SubscriptionBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandPurple
import com.example.ui.theme.DangerRose
import com.example.ui.theme.DangerRoseBg
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateNavy
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenBg

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    usersState: UiState<List<UserAccount>>,
    subscriptionsState: UiState<List<Subscription>>,
    usageRecordsState: UiState<List<UsageRecord>>,
    transactionsState: UiState<List<Transaction>>,
    systemSettings: SystemSettings,
    onUpdateUser: (UserAccount, String, String) -> Unit,
    onUpdateSubscription: (String, String, String, Long, Long, Long, List<String>, Long) -> Unit,
    onUpdateTransactionStatus: (String, String, String) -> Unit,
    onSaveSystemSettings: (SystemSettings) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Students", "Usage & Errors", "Subscriptions", "Settings & Tx")

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val subscriptions = (subscriptionsState as? UiState.Success)?.data.orEmpty()
    val usageRecords = (usageRecordsState as? UiState.Success)?.data.orEmpty()
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()

    var editingUser by remember { mutableStateOf<UserAccount?>(null) }
    var editingSubUser by remember { mutableStateOf<Pair<UserAccount, Subscription?>?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.horizontalGradient(listOf(DeepNavy, SlateNavy, Color(0xFF312E81))))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AdminPanelSettings,
                        contentDescription = null,
                        tint = Color(0xFF93C5FD),
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Platform Control Center",
                            style = MaterialTheme.typography.titleSmall,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${users.size} users • ${usageRecords.size} AI runs • ${transactions.size} requests",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("admin_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            // TAB 0: Students & Account Management
            0 -> {
                var query by remember { mutableStateOf("") }
                val filteredUsers = users.filter {
                    query.isBlank() ||
                        it.displayName.contains(query, ignoreCase = true) ||
                        it.email.contains(query, ignoreCase = true)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Filter students by name or email") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    items(filteredUsers, key = { it.userId }) { user ->
                        val sub = subscriptions.firstOrNull { it.userId == user.userId }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    SubscriptionBadge(planTier = sub?.planTier ?: "FREE", status = sub?.status ?: "ACTIVE")
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        color = if (user.role == "admin") BrandPurple.copy(alpha = 0.14f) else BrandBlue.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Role: ${user.role}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Surface(
                                        color = if (user.accountStatus == "active") SuccessGreenBg else DangerRoseBg,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = user.accountStatus.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (user.accountStatus == "active") SuccessGreen else DangerRose,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { editingUser = user }, modifier = Modifier.weight(1f)) {
                                        Text("Manage Account")
                                    }
                                    OutlinedButton(onClick = { editingSubUser = user to sub }, modifier = Modifier.weight(1f)) {
                                        Text("Edit Plan")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 1: Platform Usage & AI Processing Errors
            1 -> {
                var errorsOnly by remember { mutableStateOf(false) }
                val totalWords = usageRecords.filter { it.status == "SUCCESS" }.sumOf { it.wordsUsed }
                val errorRecords = usageRecords.filter { it.status == "ERROR" }
                val shownRecords = if (errorsOnly) errorRecords else usageRecords

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatMetricCard(
                                label = "Registered Users",
                                value = "${users.size}",
                                subtitle = "${users.count { it.accountStatus == "active" }} active",
                                icon = Icons.Filled.Group,
                                accentColor = BrandBlue,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                label = "Total AI Words",
                                value = "$totalWords",
                                subtitle = "${usageRecords.size} total runs",
                                icon = Icons.Filled.Bolt,
                                accentColor = BrandPurple,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatMetricCard(
                                label = "AI Errors Logged",
                                value = "${errorRecords.size}",
                                subtitle = "Monitored failures",
                                icon = Icons.Filled.ErrorOutline,
                                accentColor = DangerRose,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                label = "Transactions",
                                value = "${transactions.size}",
                                subtitle = "${transactions.count { it.status == "PENDING_CONFIG" }} pending",
                                icon = Icons.Filled.ReceiptLong,
                                accentColor = SuccessGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Usage & Error Telemetry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            FilterChip(
                                selected = errorsOnly,
                                onClick = { errorsOnly = !errorsOnly },
                                label = { Text("Errors Only (${errorRecords.size})") }
                            )
                        }
                    }
                    items(shownRecords.take(50), key = { it.id }) { rec ->
                        val isError = rec.status == "ERROR"
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isError) DangerRoseBg.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${rec.toolType} • ${rec.wordsUsed} words", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        rec.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isError) DangerRose else SuccessGreen
                                    )
                                }
                                Text("User UID: ${rec.userId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (rec.errorMessage.isNotBlank()) {
                                    Text(rec.errorMessage, style = MaterialTheme.typography.bodySmall, color = DangerRose)
                                }
                                Text(formatTimestamp(rec.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // TAB 2: Subscriptions Overview & Quotas
            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(users, key = { it.userId }) { user ->
                        val sub = subscriptions.firstOrNull { it.userId == user.userId }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    SubscriptionBadge(planTier = sub?.planTier ?: "FREE", status = sub?.status ?: "ACTIVE")
                                }
                                Text(
                                    text = "Daily: ${sub?.dailyWordLimit ?: systemSettings.freeDailyWordLimit} • Monthly: ${sub?.monthlyWordLimit ?: systemSettings.freeMonthlyWordLimit} • Docs: ${sub?.maxDocuments ?: systemSettings.freeMaxDocuments}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "Tools enabled: ${sub?.enabledTools?.size ?: systemSettings.freeEnabledTools.size} • Duration: ${sub?.durationDays ?: 30}d",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { editingSubUser = user to sub },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Configure Plan & Limits")
                                }
                            }
                        }
                    }
                }
            }

            // TAB 3: System Settings & Transactions
            3 -> {
                var freeDaily by remember(systemSettings) { mutableStateOf(systemSettings.freeDailyWordLimit.toString()) }
                var freeMonthly by remember(systemSettings) { mutableStateOf(systemSettings.freeMonthlyWordLimit.toString()) }
                var freeDocs by remember(systemSettings) { mutableStateOf(systemSettings.freeMaxDocuments.toString()) }
                var freeTools by remember(systemSettings) { mutableStateOf(systemSettings.freeEnabledTools.toSet()) }

                var premDaily by remember(systemSettings) { mutableStateOf(systemSettings.premiumDailyWordLimit.toString()) }
                var premMonthly by remember(systemSettings) { mutableStateOf(systemSettings.premiumMonthlyWordLimit.toString()) }
                var premDocs by remember(systemSettings) { mutableStateOf(systemSettings.premiumMaxDocuments.toString()) }
                var premDuration by remember(systemSettings) { mutableStateOf(systemSettings.premiumDurationDays.toString()) }
                var premTools by remember(systemSettings) { mutableStateOf(systemSettings.premiumEnabledTools.toSet()) }

                var maxChars by remember(systemSettings) { mutableStateOf(systemSettings.maxDocumentChars.toString()) }
                var paymentsEnabled by remember(systemSettings) { mutableStateOf(systemSettings.paymentsEnabled) }
                var gatewayLabel by remember(systemSettings) { mutableStateOf(systemSettings.paymentGatewayLabel) }
                var notice by remember(systemSettings) { mutableStateOf(systemSettings.maintenanceNotice) }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = BrandPurple)
                                    Text("Global Plan & Quota Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }

                                Text("Free Plan Limits", style = MaterialTheme.typography.labelLarge, color = BrandBlue)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = freeDaily,
                                        onValueChange = { freeDaily = it.filter(Char::isDigit) },
                                        label = { Text("Daily Words") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = freeMonthly,
                                        onValueChange = { freeMonthly = it.filter(Char::isDigit) },
                                        label = { Text("Monthly Words") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = freeDocs,
                                        onValueChange = { freeDocs = it.filter(Char::isDigit) },
                                        label = { Text("Max Docs") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text("Free Plan Tools", style = MaterialTheme.typography.labelMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    WritingToolType.entries.forEach { tool ->
                                        val selected = tool.name in freeTools
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                freeTools = if (selected) freeTools - tool.name else freeTools + tool.name
                                            },
                                            label = { Text(tool.shortLabel) }
                                        )
                                    }
                                }

                                Text("Premium Plan Limits", style = MaterialTheme.typography.labelLarge, color = BrandPurple)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = premDaily,
                                        onValueChange = { premDaily = it.filter(Char::isDigit) },
                                        label = { Text("Daily Words") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = premMonthly,
                                        onValueChange = { premMonthly = it.filter(Char::isDigit) },
                                        label = { Text("Monthly Words") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = premDocs,
                                        onValueChange = { premDocs = it.filter(Char::isDigit) },
                                        label = { Text("Max Docs") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = premDuration,
                                        onValueChange = { premDuration = it.filter(Char::isDigit) },
                                        label = { Text("Duration (Days)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text("Premium Plan Tools", style = MaterialTheme.typography.labelMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    WritingToolType.entries.forEach { tool ->
                                        val selected = tool.name in premTools
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                premTools = if (selected) premTools - tool.name else premTools + tool.name
                                            },
                                            label = { Text(tool.shortLabel) }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = maxChars,
                                    onValueChange = { maxChars = it.filter(Char::isDigit) },
                                    label = { Text("Max Document Characters (1,000 - 200,000)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Payment Gateway Configured", style = MaterialTheme.typography.titleSmall)
                                        Text("Enable only when live payment processing is connected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(checked = paymentsEnabled, onCheckedChange = { paymentsEnabled = it })
                                }

                                OutlinedTextField(
                                    value = gatewayLabel,
                                    onValueChange = { gatewayLabel = it.take(100) },
                                    label = { Text("Payment Provider Label") },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = notice,
                                    onValueChange = { notice = it.take(500) },
                                    label = { Text("Global Maintenance / Announcement Banner") },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        onSaveSystemSettings(
                                            systemSettings.copy(
                                                freeDailyWordLimit = (freeDaily.toLongOrNull() ?: 1500L).coerceIn(100L, 1_000_000L),
                                                freeMonthlyWordLimit = (freeMonthly.toLongOrNull() ?: 25000L).coerceIn(500L, 10_000_000L),
                                                freeMaxDocuments = (freeDocs.toLongOrNull() ?: 25L).coerceIn(1L, 100_000L),
                                                freeEnabledTools = freeTools.toList(),
                                                premiumDailyWordLimit = (premDaily.toLongOrNull() ?: 25000L).coerceIn(1000L, 1_000_000L),
                                                premiumMonthlyWordLimit = (premMonthly.toLongOrNull() ?: 400000L).coerceIn(5000L, 10_000_000L),
                                                premiumMaxDocuments = (premDocs.toLongOrNull() ?: 1000L).coerceIn(10L, 100_000L),
                                                premiumDurationDays = (premDuration.toLongOrNull() ?: 30L).coerceIn(1L, 3650L),
                                                premiumEnabledTools = premTools.toList(),
                                                maxDocumentChars = (maxChars.toLongOrNull() ?: 50000L).coerceIn(1000L, 200_000L),
                                                paymentsEnabled = paymentsEnabled,
                                                paymentGatewayLabel = gatewayLabel,
                                                maintenanceNotice = notice
                                            )
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save System Settings")
                                }
                            }
                        }
                    }

                    item {
                        Text("Transactions (${transactions.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    items(transactions, key = { it.id }) { tx ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${tx.planTier} • ${tx.currency} ${tx.amountCents / 100.0}", style = MaterialTheme.typography.titleSmall)
                                    Text(tx.status, style = MaterialTheme.typography.labelSmall, color = BrandBlue)
                                }
                                Text("User UID: ${tx.userId}", style = MaterialTheme.typography.labelSmall)
                                Text(tx.notes, style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onUpdateTransactionStatus(tx.id, "COMPLETED", "Approved by administrator") },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Approve")
                                    }
                                    OutlinedButton(
                                        onClick = { onUpdateTransactionStatus(tx.id, "FAILED", "Declined by administrator") },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Decline")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingUser != null) {
        val user = editingUser!!
        var role by remember { mutableStateOf(user.role) }
        var status by remember { mutableStateOf(user.accountStatus) }
        AlertDialog(
            onDismissRequest = { editingUser = null },
            title = { Text("Manage ${user.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Role", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = role == "student", onClick = { role = "student" }, label = { Text("Student") })
                        FilterChip(selected = role == "admin", onClick = { role = "admin" }, label = { Text("Admin") })
                    }
                    Text("Account Status", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = status == "active", onClick = { status = "active" }, label = { Text("Active") })
                        FilterChip(selected = status == "suspended", onClick = { status = "suspended" }, label = { Text("Suspended") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    editingUser = null
                    onUpdateUser(user, role, status)
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingUser = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (editingSubUser != null) {
        val (user, existingSub) = editingSubUser!!
        var tier by remember { mutableStateOf(existingSub?.planTier ?: "FREE") }
        var status by remember { mutableStateOf(existingSub?.status ?: "ACTIVE") }
        var daily by remember { mutableStateOf((existingSub?.dailyWordLimit ?: systemSettings.freeDailyWordLimit).toString()) }
        var monthly by remember { mutableStateOf((existingSub?.monthlyWordLimit ?: systemSettings.freeMonthlyWordLimit).toString()) }
        var docs by remember { mutableStateOf((existingSub?.maxDocuments ?: systemSettings.freeMaxDocuments).toString()) }
        var duration by remember { mutableStateOf((existingSub?.durationDays ?: 30L).toString()) }
        var tools by remember { mutableStateOf((existingSub?.enabledTools ?: systemSettings.freeEnabledTools).toSet()) }

        AlertDialog(
            onDismissRequest = { editingSubUser = null },
            title = { Text("Subscription: ${user.displayName}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = tier == "FREE",
                            onClick = {
                                tier = "FREE"
                                daily = systemSettings.freeDailyWordLimit.toString()
                                monthly = systemSettings.freeMonthlyWordLimit.toString()
                                docs = systemSettings.freeMaxDocuments.toString()
                                tools = systemSettings.freeEnabledTools.toSet()
                            },
                            label = { Text("FREE") }
                        )
                        FilterChip(
                            selected = tier == "PREMIUM",
                            onClick = {
                                tier = "PREMIUM"
                                daily = systemSettings.premiumDailyWordLimit.toString()
                                monthly = systemSettings.premiumMonthlyWordLimit.toString()
                                docs = systemSettings.premiumMaxDocuments.toString()
                                duration = systemSettings.premiumDurationDays.toString()
                                tools = systemSettings.premiumEnabledTools.toSet()
                            },
                            label = { Text("PREMIUM") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ACTIVE", "EXPIRED", "CANCELLED").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                    OutlinedTextField(value = daily, onValueChange = { daily = it.filter(Char::isDigit) }, label = { Text("Daily Word Limit") })
                    OutlinedTextField(value = monthly, onValueChange = { monthly = it.filter(Char::isDigit) }, label = { Text("Monthly Word Limit") })
                    OutlinedTextField(value = docs, onValueChange = { docs = it.filter(Char::isDigit) }, label = { Text("Max Documents") })
                    OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit) }, label = { Text("Duration (Days)") })
                    Text("Available Tools", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WritingToolType.entries.forEach { t ->
                            val sel = t.name in tools
                            FilterChip(
                                selected = sel,
                                onClick = { tools = if (sel) tools - t.name else tools + t.name },
                                label = { Text(t.shortLabel) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    editingSubUser = null
                    onUpdateSubscription(
                        user.userId,
                        tier,
                        status,
                        daily.toLongOrNull() ?: 1500L,
                        monthly.toLongOrNull() ?: 25000L,
                        docs.toLongOrNull() ?: 25L,
                        tools.toList(),
                        duration.toLongOrNull() ?: 30L
                    )
                }) {
                    Text("Save Plan")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSubUser = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
