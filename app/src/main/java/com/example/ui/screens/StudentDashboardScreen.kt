package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Subscription
import com.example.data.model.SystemSettings
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.UserProfile
import com.example.data.model.WritingHistory
import com.example.data.model.WritingToolType
import com.example.ui.components.BrowserAccessDialog
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SubscriptionBadge
import com.example.ui.components.WebPortalPrefs
import com.example.ui.components.formatTimestamp
import com.example.ui.components.toolAccentColor
import com.example.ui.components.toolIcon
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandPurple
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateNavy
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudentDashboardScreen(
    userAccount: UserAccount?,
    userProfile: UserProfile?,
    subscription: Subscription?,
    systemSettings: SystemSettings,
    historyState: UiState<List<WritingHistory>>,
    onOpenTool: (WritingToolType) -> Unit,
    onOpenWorkspace: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPlans: () -> Unit
) {
    val context = LocalContext.current
    var webAccessUrl by remember { mutableStateOf(WebPortalPrefs.getSavedUrl(context)) }
    var showBrowserDialog by remember { mutableStateOf(false) }
    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val dailyUsed = if (userProfile?.lastUsageDate == todayKey) userProfile.dailyWordsUsed else 0L
    val dailyLimit = subscription?.dailyWordLimit ?: systemSettings.freeDailyWordLimit
    val remainingDaily = (dailyLimit - dailyUsed).coerceAtLeast(0L)
    val dailyFraction = if (dailyLimit > 0) (dailyUsed.toFloat() / dailyLimit.toFloat()).coerceIn(0f, 1f) else 0f

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (systemSettings.maintenanceNotice.isNotBlank()) {
            item {
                Surface(
                    color = WarningAmberBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = WarningAmber)
                        Text(
                            text = systemSettings.maintenanceNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepNavy
                        )
                    }
                }
            }
        }

        // Hero Greeting Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(DeepNavy, SlateNavy, Color(0xFF312E81))))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_banner),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.28f,
                    modifier = Modifier.matchParentSize()
                )
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Welcome back, ${userProfile?.fullName?.ifBlank { "Writer" } ?: "Writer"}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = listOfNotNull(
                                    userProfile?.academicLevel?.takeIf { it.isNotBlank() },
                                    userProfile?.institution?.takeIf { it.isNotBlank() }
                                ).joinToString(" • ").ifBlank { "Academic Writing Studio" },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                        SubscriptionBadge(
                            planTier = subscription?.planTier ?: "FREE",
                            status = subscription?.status ?: "ACTIVE"
                        )
                    }

                    // Daily Credit Bar
                    Surface(
                        color = PureWhite.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.15f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Daily Word Credits",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureWhite
                                )
                                Text(
                                    text = "$remainingDaily / $dailyLimit left today",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFC4B5FD)
                                )
                            }
                            LinearProgressIndicator(
                                progress = { dailyFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = Color(0xFF60A5FA),
                                trackColor = PureWhite.copy(alpha = 0.18f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenWorkspace,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandBlue,
                                contentColor = PureWhite
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("dashboard_open_workspace")
                        ) {
                            Text("Open Writing Studio")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = { showBrowserDialog = true },
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.3f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("dashboard_share_web_link")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Web Link")
                        }
                        if (subscription?.planTier != "PREMIUM" && userAccount?.role != "admin") {
                            TextButton(onClick = onOpenPlans) {
                                Text("Plans", color = Color(0xFF93C5FD))
                            }
                        }
                    }
                }
            }
        }

        // 4 KPI Cards
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoColumns = maxWidth < 680.dp
                if (twoColumns) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatMetricCard(
                                label = "Documents",
                                value = "${userProfile?.totalDocumentsProcessed ?: 0}",
                                subtitle = "Limit: ${subscription?.maxDocuments ?: systemSettings.freeMaxDocuments}",
                                icon = Icons.Filled.Description,
                                accentColor = BrandBlue,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                label = "Words Processed",
                                value = "${userProfile?.totalWordsProcessed ?: 0}",
                                subtitle = "Lifetime total",
                                icon = Icons.Filled.TextFields,
                                accentColor = BrandPurple,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatMetricCard(
                                label = "Available Credits",
                                value = "$remainingDaily",
                                subtitle = "Words remaining today",
                                icon = Icons.Filled.Bolt,
                                accentColor = Color(0xFF0D9488),
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                label = "Subscription",
                                value = subscription?.planTier ?: "FREE",
                                subtitle = subscription?.status ?: "ACTIVE",
                                icon = Icons.Filled.WorkspacePremium,
                                accentColor = Color(0xFF4F46E5),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatMetricCard(
                            label = "Documents",
                            value = "${userProfile?.totalDocumentsProcessed ?: 0}",
                            subtitle = "Limit: ${subscription?.maxDocuments ?: systemSettings.freeMaxDocuments}",
                            icon = Icons.Filled.Description,
                            accentColor = BrandBlue,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            label = "Words Processed",
                            value = "${userProfile?.totalWordsProcessed ?: 0}",
                            subtitle = "Lifetime total",
                            icon = Icons.Filled.TextFields,
                            accentColor = BrandPurple,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            label = "Available Credits",
                            value = "$remainingDaily",
                            subtitle = "Words remaining today",
                            icon = Icons.Filled.Bolt,
                            accentColor = Color(0xFF0D9488),
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            label = "Subscription",
                            value = subscription?.planTier ?: "FREE",
                            subtitle = subscription?.status ?: "ACTIVE",
                            icon = Icons.Filled.WorkspacePremium,
                            accentColor = Color(0xFF4F46E5),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Quick Access to All 6 Writing Tools
        item {
            Text(
                text = "AI Writing Suite",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            val enabledTools = subscription?.enabledTools ?: WritingToolType.entries.map { it.name }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cols = if (maxWidth >= 700.dp) 3 else 2
                val rows = WritingToolType.entries.chunked(cols)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { rowTools ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowTools.forEach { tool ->
                                val isEnabled = userAccount?.role == "admin" || tool.name in enabledTools
                                ToolQuickCard(
                                    tool = tool,
                                    enabled = isEnabled,
                                    onClick = { onOpenTool(tool) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowTools.size < cols) {
                                repeat(cols - rowTools.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Activity Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Activity",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(onClick = onOpenHistory) {
                    Text("View All")
                }
            }
        }

        when (historyState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = historyState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                val recent = historyState.data.take(5)
                if (recent.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = BrandBlue
                                )
                                Column {
                                    Text(
                                        text = "No writing sessions yet",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Pick any writing tool above to humanize, polish, or analyze your first draft.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(recent, key = { it.id }) { item ->
                        val tool = WritingToolType.fromRaw(item.toolType)
                        val accent = toolAccentColor(tool)
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(accent.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = toolIcon(tool),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.actionSummary,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.wordsProcessed} words • ${formatTimestamp(item.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBrowserDialog) {
        BrowserAccessDialog(
            currentUrl = webAccessUrl,
            onDismiss = { showBrowserDialog = false },
            onUrlSaved = { saved -> webAccessUrl = saved },
            onNotify = { _ -> }
        )
    }
}

@Composable
private fun ToolQuickCard(
    tool: WritingToolType,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = toolAccentColor(tool)
    val categoryTag = when (tool) {
        WritingToolType.HUMANIZER -> "NATURALIZE"
        WritingToolType.ANALYZER -> "AI CHECK"
        WritingToolType.PARAPHRASER -> "REWRITE"
        WritingToolType.GRAMMAR -> "COPY EDIT"
        WritingToolType.ACADEMIC -> "SCHOLARLY"
        WritingToolType.SUMMARIZER -> "SYNTHESIS"
    }
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("tool_card_${tool.name.lowercase()}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.3f))))
            )
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.08f))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = toolIcon(tool),
                            contentDescription = tool.displayName,
                            tint = accent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    if (!enabled) {
                        Surface(
                            color = WarningAmberBg,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "PRO",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        Surface(
                            color = accent.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = categoryTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = tool.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
