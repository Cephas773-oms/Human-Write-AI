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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DiffOperation
import com.example.core.TextDiffSegment
import com.example.core.TextQualityValidator
import com.example.data.model.HighlightedPassage
import com.example.data.model.QualityAssuranceReport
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

private fun formatElapsedLabel(latencySeconds: Double): String {
    val ms = (latencySeconds * 1000.0).toLong()
    return if (ms < 1000L) "${ms.coerceAtLeast(1L)} ms" else String.format(Locale.US, "%.2fs", latencySeconds)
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
fun QualityAssuranceCard(
    report: QualityAssuranceReport,
    modifier: Modifier = Modifier
) {
    val accent = if (report.passed) SuccessGreen else WarningAmber
    val bg = if (report.passed) SuccessGreenBg.copy(alpha = 0.55f) else WarningAmberBg.copy(alpha = 0.55f)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("quality_assurance_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                        imageVector = if (report.passed) Icons.Filled.VerifiedUser else Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Quality Assurance Pass",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = if (report.autoRevised) "Auto-Revised & Checked" else if (report.passed) "Passed" else "Review Advisories",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (!report.meaningDriftWarning.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qa_meaning_drift_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "Meaning or factual drift warning",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = report.meaningDriftWarning,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QaBadge(
                    label = "${report.semanticSimilarityScore}% Semantic Similarity",
                    ok = report.semanticSimilarityScore >= 62
                )
                QaBadge(
                    label = "${report.textChangedPercent}% Text Changed",
                    ok = true
                )
                QaBadge(label = report.readabilityLevel, ok = true)
                QaBadge(
                    label = if (report.citationsPreserved) "Citations Intact" else "Check Citations",
                    ok = report.citationsPreserved
                )
                QaBadge(
                    label = if (report.numbersAndUnitsPreserved) "Data & Units Intact" else "Check Numbers",
                    ok = report.numbersAndUnitsPreserved
                )
                QaBadge(
                    label = if (report.namesPreserved) "Names Intact" else "Check Names",
                    ok = report.namesPreserved
                )
                QaBadge(
                    label = if (report.technicalTermsPreserved) "Terms Preserved" else "Check Terminology",
                    ok = report.technicalTermsPreserved
                )
            }

            Text(
                text = "+${report.tokensAdded} added • -${report.tokensRemoved} deleted • ~${report.tokensModified} modified" +
                    if (report.processingTimeMs > 0L) " • Audit ${report.processingTimeMs} ms" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (report.revisionSummary.isNotBlank()) {
                Text(
                    text = report.revisionSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (report.missingInformation.isNotEmpty()) {
                QaWarningBox(
                    title = "Missing or Altered Details",
                    items = report.missingInformation
                )
            }
            if (report.unsupportedClaims.isNotEmpty()) {
                QaWarningBox(
                    title = "Potential Unsupported Claims",
                    items = report.unsupportedClaims
                )
            }
            if (report.repeatedExpressions.isNotEmpty()) {
                QaWarningBox(
                    title = "Repeated Expressions Remaining",
                    items = report.repeatedExpressions
                )
            }

            if (report.algorithmNote.isNotBlank()) {
                Text(
                    text = report.algorithmNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun QaBadge(label: String, ok: Boolean) {
    Surface(
        color = if (ok) BrandBlueLight.copy(alpha = 0.7f) else WarningAmberBg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (ok) BrandBlue else WarningAmber,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun QaWarningBox(title: String, items: List<String>) {
    Surface(
        color = WarningAmberBg.copy(alpha = 0.7f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = WarningAmber,
                fontWeight = FontWeight.Bold
            )
            items.forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF451A03)
                )
            }
        }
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
    onRefineDeeper: (() -> Unit)? = null,
    showDiffHighlights: Boolean = true,
    onToggleDiffHighlights: ((Boolean) -> Unit)? = null,
    onUpdateImprovedText: ((String) -> Unit)? = null
) {
    var forceStacked by remember { mutableStateOf(false) }
    var isEditingOutput by remember { mutableStateOf(false) }
    var localDiffEnabled by remember(showDiffHighlights) { mutableStateOf(showDiffHighlights) }

    val changeMetrics = remember(originalText, improvedText) {
        if (originalText.isNotBlank() && improvedText.isNotBlank()) {
            TextQualityValidator.computeTextChangeMetrics(originalText, improvedText)
        } else null
    }
    val diffSegments = remember(changeMetrics, localDiffEnabled) {
        if (localDiffEnabled && changeMetrics != null) changeMetrics.segments else emptyList()
    }
    val originalDiffAnnotated = remember(diffSegments, originalText, localDiffEnabled) {
        if (!localDiffEnabled || diffSegments.isEmpty()) null else buildOriginalDiffText(diffSegments)
    }
    val improvedDiffAnnotated = remember(diffSegments, improvedText, localDiffEnabled) {
        if (!localDiffEnabled || diffSegments.isEmpty()) null else buildImprovedDiffText(diffSegments)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = null,
                        tint = BrandPurple,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Before & After Comparison",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = { forceStacked = !forceStacked },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (forceStacked) "Stacked" else "Split",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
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

            // Diff highlight & Output editor toggles
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = localDiffEnabled,
                    onClick = {
                        val next = !localDiffEnabled
                        localDiffEnabled = next
                        onToggleDiffHighlights?.invoke(next)
                    },
                    label = { Text(if (localDiffEnabled) "Diff Highlights: On" else "Diff Highlights: Off") },
                    modifier = Modifier.testTag("toggle_diff_highlights_chip")
                )
                if (onUpdateImprovedText != null) {
                    FilterChip(
                        selected = isEditingOutput,
                        onClick = { isEditingOutput = !isEditingOutput },
                        leadingIcon = {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(if (isEditingOutput) "Done Editing Output" else "Edit Output Text") },
                        modifier = Modifier.testTag("toggle_edit_output_chip")
                    )
                }
            }

            // 1. Deterministic Text Transformation Metrics (Measured)
            if (changeMetrics != null || latencySeconds != null) {
                Surface(
                    color = BrandBlueLight.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transformation_metrics_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Text Transformation Metrics (Measured)",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandBlue,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (changeMetrics != null) {
                                Surface(color = BrandPurpleLight, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        text = "${changeMetrics.textChangedPercent}% Text Changed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandPurple,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(color = SuccessGreenBg, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        text = "+${changeMetrics.addedTokens} Added",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SuccessGreen,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        text = "-${changeMetrics.removedTokens} Deleted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF991B1B),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(color = Color(0xFFEDE9FE), shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        text = "~${changeMetrics.modifiedTokens} Modified",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF5B21B6),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (latencySeconds != null && latencySeconds > 0.0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = "Time: ${formatElapsedLabel(latencySeconds)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Probabilistic Linguistic Pattern Estimate (Advisory Only)
            if (isVerifyingScore || beforePatternMetrics != null || afterPatternMetrics != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("linguistic_pattern_estimate_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Linguistic Pattern Estimate — Advisory Only",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (beforePatternMetrics != null) {
                                PatternStatBadge(
                                    label = "Before: ${beforePatternMetrics.aiLikelihoodScore}% pattern",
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
                                    label = "After: ${afterPatternMetrics.aiLikelihoodScore}% pattern",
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
                                            text = "Checking linguistic patterns...",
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
                                        "Run Another Natural Refinement Pass"
                                    }
                                )
                            }
                        }

                        Text(
                            text = "Probabilistic stylistic estimate based on burstiness and phrasing — never guarantees 0% AI detection and cannot prove human or AI authorship.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (localDiffEnabled && diffSegments.isNotEmpty() && !isEditingOutput) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "Additions",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF065F46),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "Deletions",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF991B1B),
                            textDecoration = TextDecoration.LineThrough,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(color = Color(0xFFEDE9FE), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "Modifications",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF5B21B6),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
                            annotatedBody = originalDiffAnnotated,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.weight(1f)
                        )
                        OutputEditorOrPane(
                            improvedText = improvedText,
                            annotatedBody = improvedDiffAnnotated,
                            isEditing = isEditingOutput,
                            onUpdateImprovedText = onUpdateImprovedText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ComparisonPane(
                            heading = "Original Draft",
                            badgeColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            body = originalText,
                            annotatedBody = originalDiffAnnotated,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        )
                        HorizontalDivider()
                        OutputEditorOrPane(
                            improvedText = improvedText,
                            annotatedBody = improvedDiffAnnotated,
                            isEditing = isEditingOutput,
                            onUpdateImprovedText = onUpdateImprovedText,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputEditorOrPane(
    improvedText: String,
    annotatedBody: AnnotatedString?,
    isEditing: Boolean,
    onUpdateImprovedText: ((String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (isEditing && onUpdateImprovedText != null) {
        Surface(
            modifier = modifier,
            color = BrandBlueLight.copy(alpha = 0.2f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val words = improvedText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Output Editor", style = MaterialTheme.typography.labelLarge, color = BrandBlue)
                    Text(
                        "$words words • ${improvedText.length} chars",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = improvedText,
                    onValueChange = onUpdateImprovedText,
                    minLines = 6,
                    maxLines = 16,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workspace_output_editor")
                )
            }
        }
    } else {
        ComparisonPane(
            heading = "Output Text",
            badgeColor = BrandBlue,
            body = improvedText,
            annotatedBody = annotatedBody,
            containerColor = BrandBlueLight.copy(alpha = 0.25f),
            modifier = modifier
        )
    }
}

private fun buildOriginalDiffText(segments: List<TextDiffSegment>): AnnotatedString = buildAnnotatedString {
    segments.forEach { seg ->
        when (seg.operation) {
            DiffOperation.EQUAL -> append(seg.text)
            DiffOperation.REMOVED -> {
                withStyle(
                    SpanStyle(
                        background = Color(0xFFFEE2E2),
                        color = Color(0xFF991B1B),
                        textDecoration = TextDecoration.LineThrough
                    )
                ) {
                    append(seg.text)
                }
            }
            DiffOperation.MODIFIED -> {
                withStyle(
                    SpanStyle(
                        background = Color(0xFFFEF3C7),
                        color = Color(0xFF92400E),
                        textDecoration = TextDecoration.LineThrough
                    )
                ) {
                    append(seg.text)
                }
            }
            DiffOperation.ADDED -> Unit
        }
    }
}

private fun buildImprovedDiffText(segments: List<TextDiffSegment>): AnnotatedString = buildAnnotatedString {
    segments.forEach { seg ->
        when (seg.operation) {
            DiffOperation.EQUAL -> append(seg.text)
            DiffOperation.ADDED -> {
                withStyle(
                    SpanStyle(
                        background = Color(0xFFDCFCE7),
                        color = Color(0xFF065F46),
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(seg.text)
                }
            }
            DiffOperation.MODIFIED -> {
                withStyle(
                    SpanStyle(
                        background = Color(0xFFEDE9FE),
                        color = Color(0xFF5B21B6),
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(seg.replacementText.ifEmpty { seg.text })
                }
            }
            DiffOperation.REMOVED -> Unit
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
    modifier: Modifier = Modifier,
    annotatedBody: AnnotatedString? = null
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
                    text = "$words words • ${body.length} chars",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (annotatedBody != null) {
                Text(
                    text = annotatedBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Text(
                    text = body.ifBlank { "No content yet." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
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
