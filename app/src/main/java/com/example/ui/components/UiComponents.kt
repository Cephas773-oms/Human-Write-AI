package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.HighlightedPassage
import com.example.data.model.QuickPatternMetrics
import com.example.data.model.WritingToolType
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueLight
import com.example.ui.theme.BrandPurple
import com.example.ui.theme.BrandPurpleLight
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateNavy
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenBg
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

fun toolIcon(tool: WritingToolType): ImageVector = when (tool) {
    WritingToolType.HUMANIZER -> Icons.Filled.Psychology
    WritingToolType.ANALYZER -> Icons.Filled.Radar
    WritingToolType.PARAPHRASER -> Icons.Filled.AutoFixHigh
    WritingToolType.GRAMMAR -> Icons.Filled.Spellcheck
    WritingToolType.ACADEMIC -> Icons.Filled.School
    WritingToolType.SUMMARIZER -> Icons.Filled.AutoStories
}

fun toolAccentColor(tool: WritingToolType): Color = when (tool) {
    WritingToolType.HUMANIZER -> BrandBlue
    WritingToolType.ANALYZER -> BrandPurple
    WritingToolType.PARAPHRASER -> Color(0xFF4F46E5)
    WritingToolType.GRAMMAR -> SuccessGreen
    WritingToolType.ACADEMIC -> Color(0xFF1E40AF)
    WritingToolType.SUMMARIZER -> BrandTeal
}

fun formatTimestamp(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Just now"
    return SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(date)
}

fun computeWordReshapePercent(originalText: String, improvedText: String): Int {
    val origWords = originalText.lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 3 }
        .toSet()
    val newWords = improvedText.lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 3 }
        .toSet()
    if (origWords.isEmpty() || newWords.isEmpty()) return 0
    val overlap = origWords.intersect(newWords).size.toFloat() / maxOf(origWords.size, newWords.size).toFloat()
    return ((1f - overlap) * 100f).toInt().coerceIn(0, 100)
}

object WebPortalPrefs {
    private const val PREFS_NAME = "humanwrite_portal_prefs"
    private const val KEY_PORTAL_URL = "browser_portal_url"

    fun getSavedUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_PORTAL_URL, "").orEmpty().trim()
        if (stored.isNotBlank() && !stored.contains(".run.app", ignoreCase = true)) {
            return stored
        }
        val resourceFallback = runCatching {
            context.getString(R.string.web_access_url).trim()
        }.getOrDefault("")
        return if (resourceFallback.startsWith("http", ignoreCase = true) &&
            !resourceFallback.contains(".run.app", ignoreCase = true)
        ) {
            resourceFallback
        } else {
            ""
        }
    }

    fun validateAndSaveUrl(context: Context, rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter your GitHub Pages or web portal URL."))
        }
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val uri = runCatching { Uri.parse(withScheme) }.getOrNull()
        val host = uri?.host.orEmpty()
        if (uri == null || host.isBlank() || (!host.contains('.') && host != "localhost")) {
            return Result.failure(IllegalArgumentException("Enter a valid URL such as https://username.github.io/HumanWrite-AI/studio.html"))
        }
        if (host.endsWith(".run.app", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Preview *.run.app links are unavailable externally. Enter your GitHub Pages URL instead."))
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PORTAL_URL, withScheme)
            .apply()
        return Result.success(withScheme)
    }
}

fun openWebAccessUrl(context: Context, url: String): Boolean {
    val clean = url.trim()
    if (!clean.startsWith("http://", ignoreCase = true) &&
        !clean.startsWith("https://", ignoreCase = true)
    ) {
        return false
    }
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(clean)))
        true
    }.getOrDefault(false)
}

fun copyWebAccessUrl(context: Context, url: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cb.setPrimaryClip(ClipData.newPlainText("HumanWrite AI Browser Link", url))
}

fun shareWebAccessUrl(context: Context, url: String) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "HumanWrite AI — Browser & Academic Writing Suite")
        putExtra(
            Intent.EXTRA_TEXT,
            "Access HumanWrite AI directly in your browser (no download required):\n$url"
        )
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share HumanWrite AI Link"))
}

@Composable
fun BrowserAccessDialog(
    currentUrl: String,
    onDismiss: () -> Unit,
    onUrlSaved: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var urlDraft by remember(currentUrl) { mutableStateOf(currentUrl) }
    var activeUrl by remember(currentUrl) { mutableStateOf(currentUrl) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Language, contentDescription = null, tint = BrandBlue)
                Text("Browser Studio Link")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste your GitHub Pages Web Studio link (ending in /studio.html or your repository site URL) so you and classmates can open HumanWrite AI in any browser.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = {
                        urlDraft = it
                        validationError = null
                    },
                    label = { Text("Web Portal / Studio URL") },
                    placeholder = { Text(stringResource(R.string.web_access_placeholder)) },
                    singleLine = true,
                    isError = validationError != null,
                    supportingText = validationError?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_url_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            WebPortalPrefs.validateAndSaveUrl(context, urlDraft)
                                .onSuccess { saved ->
                                    activeUrl = saved
                                    urlDraft = saved
                                    onUrlSaved(saved)
                                    onNotify("Browser link saved.")
                                }
                                .onFailure { err ->
                                    validationError = err.message
                                }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_browser_link_button")
                    ) {
                        Text("Save Link")
                    }
                    OutlinedButton(
                        onClick = {
                            val target = activeUrl.ifBlank { urlDraft.trim() }
                            WebPortalPrefs.validateAndSaveUrl(context, target)
                                .onSuccess { saved ->
                                    activeUrl = saved
                                    onUrlSaved(saved)
                                    copyWebAccessUrl(context, saved)
                                    onDismiss()
                                    onNotify("Browser link copied.")
                                }
                                .onFailure { err ->
                                    validationError = err.message
                                }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    OutlinedButton(
                        onClick = {
                            val target = activeUrl.ifBlank { urlDraft.trim() }
                            WebPortalPrefs.validateAndSaveUrl(context, target)
                                .onSuccess { saved ->
                                    activeUrl = saved
                                    onUrlSaved(saved)
                                    onDismiss()
                                    shareWebAccessUrl(context, saved)
                                }
                                .onFailure { err ->
                                    validationError = err.message
                                }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val target = urlDraft.trim().ifBlank { activeUrl }
                WebPortalPrefs.validateAndSaveUrl(context, target)
                    .onSuccess { saved ->
                        onUrlSaved(saved)
                        onDismiss()
                        if (!openWebAccessUrl(context, saved)) {
                            onNotify("Could not launch browser for that link.")
                        }
                    }
                    .onFailure { err ->
                        validationError = err.message
                    }
            }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open in Browser")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserAccessCard(
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var webUrl by remember { mutableStateOf(WebPortalPrefs.getSavedUrl(context)) }
    var showEditDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(DeepNavy, SlateNavy, Color(0xFF312E81))
                )
            )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(BrandBlue.copy(alpha = 0.45f), BrandPurple.copy(alpha = 0.5f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Instant Browser Access",
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Open or share HumanWrite AI Web Studio in any browser — no APK install required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }

            Surface(
                color = PureWhite.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.18f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = webUrl.ifBlank { "No GitHub Pages link saved yet — tap Set Link to add your portal URL." },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (webUrl.isNotBlank()) Color(0xFF93C5FD) else Color(0xFFE2E8F0),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        if (webUrl.isBlank()) {
                            showEditDialog = true
                        } else if (!openWebAccessUrl(context, webUrl)) {
                            showEditDialog = true
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandBlue,
                        contentColor = PureWhite
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("open_browser_link_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (webUrl.isBlank()) "Set & Open Link" else "Open in Browser")
                }

                OutlinedButton(
                    onClick = { showEditDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("edit_browser_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (webUrl.isBlank()) "Set Link" else "Edit Link")
                }

                if (webUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            copyWebAccessUrl(context, webUrl)
                            onNotify("Browser link copied to clipboard.")
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("copy_browser_link_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Link")
                    }

                    OutlinedButton(
                        onClick = { shareWebAccessUrl(context, webUrl) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("share_browser_link_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        BrowserAccessDialog(
            currentUrl = webUrl,
            onDismiss = { showEditDialog = false },
            onUrlSaved = { saved -> webUrl = saved },
            onNotify = onNotify
        )
    }
}

@Composable
fun StatMetricCard(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.24f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(accentColor, accentColor.copy(alpha = 0.35f))
                        )
                    )
            )
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(accentColor.copy(alpha = 0.2f), accentColor.copy(alpha = 0.08f))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SubscriptionBadge(planTier: String, status: String) {
    val isPremium = planTier == "PREMIUM"
    val bg = when {
        status != "ACTIVE" -> WarningAmberBg
        isPremium -> BrandPurpleLight
        else -> BrandBlueLight
    }
    val fg = when {
        status != "ACTIVE" -> WarningAmber
        isPremium -> BrandPurple
        else -> BrandBlue
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = if (status == "ACTIVE") "$planTier PLAN" else "$planTier • $status",
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BeforeAfterComparisonCard(
    originalText: String,
    improvedText: String,
    onCopyImproved: () -> Unit,
    modifier: Modifier = Modifier,
    beforePatternMetrics: QuickPatternMetrics? = null,
    afterPatternMetrics: QuickPatternMetrics? = null,
    isVerifyingScore: Boolean = false,
    latencySeconds: Double? = null,
    isProcessing: Boolean = false,
    onRefineDeeper: (() -> Unit)? = null
) {
    var forceStacked by remember { mutableStateOf(false) }
    val reshapePercent = remember(originalText, improvedText) {
        computeWordReshapePercent(originalText, improvedText)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CompareArrows,
                        contentDescription = null,
                        tint = BrandPurple,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Before & After Comparison",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = { forceStacked = !forceStacked },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (forceStacked) "Stacked" else "Auto Split",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = onCopyImproved) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy improved output",
                            tint = BrandBlue
                        )
                    }
                }
            }

            // Before vs After AI-Pattern Meter & Performance Telemetry
            if (isVerifyingScore || beforePatternMetrics != null || afterPatternMetrics != null || latencySeconds != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (beforePatternMetrics != null) {
                                PatternStatBadge(
                                    label = "Before: ${beforePatternMetrics.aiLikelihoodScore}% AI",
                                    score = beforePatternMetrics.aiLikelihoodScore
                                )
                            }
                            if (beforePatternMetrics != null && afterPatternMetrics != null) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .align(Alignment.CenterVertically)
                                )
                            }
                            if (afterPatternMetrics != null) {
                                PatternStatBadge(
                                    label = "After: ${afterPatternMetrics.aiLikelihoodScore}% AI",
                                    score = afterPatternMetrics.aiLikelihoodScore
                                )
                            } else if (isVerifyingScore) {
                                Surface(
                                    color = BrandBlueLight,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = BrandBlue
                                        )
                                        Text(
                                            text = "Checking AI-pattern score...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandBlue,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            if (beforePatternMetrics != null && afterPatternMetrics != null) {
                                val delta = beforePatternMetrics.aiLikelihoodScore - afterPatternMetrics.aiLikelihoodScore
                                if (delta > 0) {
                                    Surface(
                                        color = SuccessGreenBg,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "-$delta pts reduced",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SuccessGreen,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            if (reshapePercent > 0) {
                                Surface(
                                    color = BrandPurpleLight,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "$reshapePercent% vocabulary reshaped",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandPurple,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (latencySeconds != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = "${latencySeconds}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (afterPatternMetrics != null && afterPatternMetrics.summaryNote.isNotBlank()) {
                            Text(
                                text = afterPatternMetrics.summaryNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (afterPatternMetrics != null && afterPatternMetrics.remainingSignals.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                afterPatternMetrics.remainingSignals.forEach { sig ->
                                    Surface(
                                        color = WarningAmberBg,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = sig,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = WarningAmber,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (onRefineDeeper != null && !isProcessing && improvedText.isNotBlank()) {
                            OutlinedButton(
                                onClick = onRefineDeeper,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("workspace_refine_deeper_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if ((afterPatternMetrics?.aiLikelihoodScore ?: 0) > 12) {
                                        "Refine Deeper (Reduce Residual Signals)"
                                    } else {
                                        "Run Another Deep Natural Pass"
                                    }
                                )
                            }
                        }

                        Text(
                            text = "Probabilistic stylistic signal (burstiness & phrasing) — does not guarantee results on every external detector.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val useSideBySide = !forceStacked && maxWidth >= 560.dp
                if (useSideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ComparisonPane(
                            heading = "Original Draft",
                            badgeColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            body = originalText,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.weight(1f)
                        )
                        ComparisonPane(
                            heading = "Improved Version",
                            badgeColor = BrandBlue,
                            body = improvedText,
                            containerColor = BrandBlueLight.copy(alpha = 0.25f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ComparisonPane(
                            heading = "Original Draft",
                            badgeColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            body = originalText,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        )
                        HorizontalDivider()
                        ComparisonPane(
                            heading = "Improved Version",
                            badgeColor = BrandBlue,
                            body = improvedText,
                            containerColor = BrandBlueLight.copy(alpha = 0.25f),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PatternStatBadge(label: String, score: Int) {
    val (bg, fg) = when {
        score >= 55 -> WarningAmberBg to WarningAmber
        score >= 20 -> BrandPurpleLight to BrandPurple
        else -> SuccessGreenBg to SuccessGreen
    }
    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ComparisonPane(
    heading: String,
    badgeColor: Color,
    body: String,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val words = body.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.labelLarge,
                    color = badgeColor
                )
                Text(
                    text = "$words words",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = body.ifBlank { "No content yet." },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun HighlightedAnalyzerText(
    originalText: String,
    highlights: List<HighlightedPassage>,
    modifier: Modifier = Modifier
) {
    val annotated = remember(originalText, highlights) {
        buildAnnotatedString {
            append(originalText)
            highlights.forEach { passage ->
                val excerpt = passage.excerpt.trim()
                if (excerpt.length >= 4) {
                    val idx = originalText.indexOf(excerpt, ignoreCase = true)
                    if (idx >= 0) {
                        addStyle(
                            style = SpanStyle(
                                background = BrandPurpleLight,
                                color = Color(0xFF4C1D95),
                                fontWeight = FontWeight.SemiBold
                            ),
                            start = idx,
                            end = (idx + excerpt.length).coerceAtMost(originalText.length)
                        )
                    }
                }
            }
        }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Highlighted Contributing Passages",
                style = MaterialTheme.typography.labelLarge,
                color = BrandPurple
            )
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ScorePill(score: Int) {
    val (bg, fg) = when {
        score >= 65 -> WarningAmberBg to WarningAmber
        score >= 35 -> BrandPurpleLight to BrandPurple
        else -> SuccessGreenBg to SuccessGreen
    }
    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
        Text(
            text = "$score% AI-Pattern Signal",
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
