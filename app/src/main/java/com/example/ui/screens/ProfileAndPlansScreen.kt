package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.Subscription
import com.example.data.model.SystemSettings
import com.example.data.model.Transaction
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.UserProfile
import com.example.ui.components.BrowserAccessCard
import com.example.ui.components.SubscriptionBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandPurple
import com.example.ui.theme.BrandPurpleLight
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenBg
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileAndPlansScreen(
    userAccount: UserAccount?,
    userProfile: UserProfile?,
    subscription: Subscription?,
    systemSettings: SystemSettings,
    transactionsState: UiState<List<Transaction>>,
    onUpdateProfile: (String, String, String, String) -> Unit,
    onRequestPremiumUpgrade: () -> Unit,
    onSignOut: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var showEditDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. User Profile Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.28f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Brush.horizontalGradient(listOf(BrandBlue, BrandPurple)))
                    )
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val photo = userProfile?.photoUrl
                        if (!photo.isNullOrBlank()) {
                            AsyncImage(
                                model = photo,
                                contentDescription = "User avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(BrandBlue.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(28.dp))
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile?.fullName?.ifBlank { userAccount?.displayName ?: "Student" } ?: "Student",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = userAccount?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                Surface(
                                    color = BrandPurpleLight,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = (userAccount?.role ?: "student").uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandPurple,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                                SubscriptionBadge(
                                    planTier = subscription?.planTier ?: "FREE",
                                    status = subscription?.status ?: "ACTIVE"
                                )
                            }
                        }

                        IconButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit Profile", tint = BrandBlue)
                        }
                    }

                    if (!userProfile?.institution.isNullOrBlank() || !userProfile?.academicLevel.isNullOrBlank()) {
                        Text(
                            text = "${userProfile?.academicLevel.orEmpty()} • ${userProfile?.institution.orEmpty()}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!userProfile?.bio.isNullOrBlank()) {
                        Text(
                            text = userProfile?.bio.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://accounts.google.com/signin/recovery")
                                )
                                context.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Google Recovery")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
                }
            }
        }

        // 1B. Browser Access & Share Link Card
        item {
            BrowserAccessCard(onNotify = onShowMessage)
        }

        // 2. Plan Structure (Free vs Premium)
        item {
            Text(
                text = "Subscription Plans",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Free Plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = BrandBlue)
                    Text("• Daily word limit: ${systemSettings.freeDailyWordLimit} words")
                    Text("• Monthly word limit: ${systemSettings.freeMonthlyWordLimit} words")
                    Text("• Document storage: up to ${systemSettings.freeMaxDocuments} documents")
                    Text("• Tools included: ${systemSettings.freeEnabledTools.size} AI tools")
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, BrandPurple.copy(alpha = 0.65f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .background(Brush.horizontalGradient(listOf(BrandBlue, BrandPurple)))
                    )
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = BrandPurple)
                                Text("Premium Plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = BrandPurple)
                            }
                            Surface(color = BrandPurpleLight, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    text = "$19 / ${systemSettings.premiumDurationDays}d",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrandPurple,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                    Text("• Daily word limit: ${systemSettings.premiumDailyWordLimit} words")
                    Text("• Monthly word limit: ${systemSettings.premiumMonthlyWordLimit} words")
                    Text("• Document storage: up to ${systemSettings.premiumMaxDocuments} documents")
                    Text("• Tools included: ${systemSettings.premiumEnabledTools.size} AI tools")

                    Surface(
                        color = if (systemSettings.paymentsEnabled) SuccessGreenBg else WarningAmberBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Payment,
                                contentDescription = null,
                                tint = if (systemSettings.paymentsEnabled) SuccessGreen else WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (systemSettings.paymentsEnabled) {
                                    "Payment Gateway Active: ${systemSettings.paymentGatewayLabel}"
                                } else {
                                    "Payment Gateway Status: ${systemSettings.paymentGatewayLabel} (Requests require admin activation)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (systemSettings.paymentsEnabled) SuccessGreen else WarningAmber
                            )
                        }
                    }

                    if (subscription?.planTier != "PREMIUM") {
                        Button(
                            onClick = onRequestPremiumUpgrade,
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPurple, contentColor = PureWhite),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("request_upgrade_button")
                        ) {
                            Text(
                                if (systemSettings.paymentsEnabled) "Proceed to Upgrade" else "Request Premium Upgrade"
                            )
                        }
                    } else {
                        Surface(color = SuccessGreenBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Your Premium Plan is active.",
                                style = MaterialTheme.typography.labelLarge,
                                color = SuccessGreen,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
                }
            }
        }

        // 3. Transaction History
        item {
            Text(
                text = "Billing & Upgrade Requests",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        when (transactionsState) {
            is UiState.Success -> {
                if (transactionsState.data.isEmpty()) {
                    item {
                        Text(
                            text = "No billing transactions or upgrade requests yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(transactionsState.data, key = { it.id }) { tx ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${tx.planTier} • ${tx.currency} ${tx.amountCents / 100.0}", style = MaterialTheme.typography.titleSmall)
                                    Text(tx.status, style = MaterialTheme.typography.labelSmall, color = BrandBlue)
                                }
                                Text(tx.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatTimestamp(tx.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            is UiState.Error -> {
                item { Text(transactionsState.message, color = MaterialTheme.colorScheme.error) }
            }
            UiState.Loading -> {}
        }
    }

    if (showEditDialog) {
        var name by remember { mutableStateOf(userProfile?.fullName ?: userAccount?.displayName ?: "") }
        var inst by remember { mutableStateOf(userProfile?.institution ?: "") }
        var level by remember { mutableStateOf(userProfile?.academicLevel ?: "Undergraduate") }
        var bio by remember { mutableStateOf(userProfile?.bio ?: "") }
        val levels = listOf("High School", "Undergraduate", "Graduate / Master's", "PhD / Researcher", "Faculty / Professional")

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Academic Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true)
                    OutlinedTextField(value = inst, onValueChange = { inst = it }, label = { Text("Institution") }, singleLine = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        levels.forEach { lvl ->
                            FilterChip(selected = level == lvl, onClick = { level = lvl }, label = { Text(lvl) })
                        }
                    }
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    showEditDialog = false
                    onUpdateProfile(name, inst, level, bio)
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
