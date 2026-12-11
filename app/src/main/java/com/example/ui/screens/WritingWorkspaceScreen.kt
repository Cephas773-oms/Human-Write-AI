package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DocumentSourceFormat
import com.example.data.model.SystemSettings
import com.example.data.model.WritingToolType
import com.example.ui.components.BeforeAfterComparisonCard
import com.example.ui.components.HighlightedAnalyzerText
import com.example.ui.components.ScorePill
import com.example.ui.components.toolAccentColor
import com.example.ui.components.toolIcon
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandPurple
import com.example.ui.theme.BrandPurpleLight
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenBg
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.example.ui.viewmodel.WorkspaceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WritingWorkspaceScreen(
    state: WorkspaceUiState,
    systemSettings: SystemSettings,
    onSelectTool: (WritingToolType) -> Unit,
    onSelectStyle: (String) -> Unit,
    onUpdateTitle: (String) -> Unit,
    onUpdateInputText: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onImportUri: (Context, Uri) -> Unit,
    onExportUri: (Context, Uri, DocumentSourceFormat) -> Unit,
    onRunTool: () -> Unit,
    onChainTool: (WritingToolType, Boolean) -> Unit,
    onToggleAutoVerify: (Boolean) -> Unit,
    onToggleAutoDeepPolish: (Boolean) -> Unit,
    onRefineDeeper: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showExportMenu by remember { mutableStateOf(false) }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportUri(context, uri)
        }
    }

    val createTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) onExportUri(context, uri, DocumentSourceFormat.TXT)
    }

    val createDocxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    ) { uri ->
        if (uri != null) onExportUri(context, uri, DocumentSourceFormat.DOCX)
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) onExportUri(context, uri, DocumentSourceFormat.PDF)
    }

    fun copyTextToClipboard(label: String, content: String) {
        if (content.isBlank()) {
            onShowMessage("Nothing to copy yet.")
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, content))
        onShowMessage("Copied to clipboard.")
    }

    val activeAccent = toolAccentColor(state.selectedTool)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Tool Selector Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WritingToolType.entries.forEach { tool ->
                    val selected = tool == state.selectedTool
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTool(tool) },
                        label = { Text(tool.shortLabel) },
                        leadingIcon = {
                            Icon(
                                imageVector = toolIcon(tool),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = toolAccentColor(tool).copy(alpha = 0.15f),
                            selectedLabelColor = toolAccentColor(tool),
                            selectedLeadingIconColor = toolAccentColor(tool)
                        ),
                        modifier = Modifier.testTag("workspace_tool_${tool.name.lowercase()}")
                    )
                }
            }
        }

        // 2. Active Tool Description & Style Selector
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.3f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Brush.horizontalGradient(listOf(activeAccent, activeAccent.copy(alpha = 0.25f))))
                    )
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(activeAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = toolIcon(state.selectedTool),
                                    contentDescription = null,
                                    tint = activeAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = state.selectedTool.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Mode: ${state.selectedStyle}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeAccent
                                )
                            }
                        }
                        Text(
                            text = state.selectedTool.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.selectedTool.styleOptions.forEach { style ->
                                FilterChip(
                                    selected = state.selectedStyle == style,
                                    onClick = { onSelectStyle(style) },
                                    label = { Text(style) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = activeAccent.copy(alpha = 0.15f),
                                        selectedLabelColor = activeAccent
                                    )
                                )
                            }
                        }

                        if (state.selectedTool == WritingToolType.HUMANIZER ||
                            state.selectedTool == WritingToolType.PARAPHRASER
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = state.autoVerifyNaturalness,
                                    onClick = { onToggleAutoVerify(!state.autoVerifyNaturalness) },
                                    label = { Text("Live Before/After AI Check") },
                                    leadingIcon = if (state.autoVerifyNaturalness) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    modifier = Modifier.testTag("workspace_toggle_live_check")
                                )
                                FilterChip(
                                    selected = state.autoDeepPolish,
                                    onClick = { onToggleAutoDeepPolish(!state.autoDeepPolish) },
                                    label = { Text("Auto 2-Pass Deep Polish") },
                                    leadingIcon = if (state.autoDeepPolish) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    modifier = Modifier.testTag("workspace_toggle_deep_polish")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Document Editor Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = onUpdateTitle,
                        label = { Text("Document Title") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("workspace_title_input")
                    )

                    // Editor Toolbar: Undo, Redo, Upload, Copy, Download, Clear
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onUndo,
                            enabled = state.canUndo,
                            modifier = Modifier.testTag("workspace_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                        }
                        IconButton(
                            onClick = onRedo,
                            enabled = state.canRedo,
                            modifier = Modifier.testTag("workspace_redo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                        }

                        OutlinedButton(
                            onClick = {
                                openDocLauncher.launch(
                                    arrayOf(
                                        "text/plain",
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                    )
                                )
                            },
                            enabled = !state.isImporting && !state.isProcessing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("workspace_upload_button")
                        ) {
                            if (state.isImporting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Upload")
                        }

                        OutlinedButton(
                            onClick = {
                                copyTextToClipboard(
                                    state.title,
                                    state.outputText.ifBlank { state.inputText }
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("workspace_copy_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }

                        Box {
                            OutlinedButton(
                                onClick = { showExportMenu = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("workspace_download_button")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export")
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false }
                            ) {
                                val safeBase = state.title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "HumanWrite_Doc" }
                                DropdownMenuItem(
                                    text = { Text("Export as TXT (.txt)") },
                                    onClick = {
                                        showExportMenu = false
                                        createTxtLauncher.launch("$safeBase.txt")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export as Word (.docx)") },
                                    onClick = {
                                        showExportMenu = false
                                        createDocxLauncher.launch("$safeBase.docx")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export as PDF (.pdf)") },
                                    onClick = {
                                        showExportMenu = false
                                        createPdfLauncher.launch("$safeBase.pdf")
                                    }
                                )
                            }
                        }

                        IconButton(
                            onClick = onClear,
                            enabled = state.inputText.isNotBlank() || state.outputText.isNotBlank(),
                            modifier = Modifier.testTag("workspace_clear_button")
                        ) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear workspace")
                        }
                    }

                    // Large Text Input Area
                    OutlinedTextField(
                        value = state.inputText,
                        onValueChange = onUpdateInputText,
                        label = { Text("Paste or write your draft here (or upload TXT, DOCX, PDF)") },
                        minLines = 7,
                        maxLines = 16,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp)
                            .testTag("workspace_text_input")
                    )

                    // Word & Character Counters + Length Guard
                    val maxChars = systemSettings.maxDocumentChars.toInt().coerceAtLeast(1000)
                    val charRatio = (state.characterCount.toFloat() / maxChars.toFloat()).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.wordCount} words  •  ${state.characterCount} / $maxChars chars",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.characterCount > maxChars) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Source: ${state.sourceFormat.name}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { charRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (state.characterCount > maxChars) MaterialTheme.colorScheme.error else activeAccent
                    )

                    // Status & Error Banners
                    AnimatedVisibility(visible = state.errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.statusMessage != null && state.errorMessage == null) {
                        Surface(
                            color = BrandBlue.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.isProcessing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = state.statusMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Primary Run CTA
                    Button(
                        onClick = onRunTool,
                        enabled = !state.isProcessing && !state.isImporting && state.inputText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("workspace_run_tool_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = activeAccent,
                            contentColor = PureWhite
                        )
                    ) {
                        if (state.isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = PureWhite,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Processing with AI...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Run ${state.selectedTool.displayName}")
                        }
                    }
                }
            }
        }

        // 4. Structured Tool Output Sections

        // 4A. AI Content Analyzer Output
        if (state.analysisReport != null) {
            val report = state.analysisReport
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BrandPurple.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("AI Linguistic Pattern Assessment", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            ScorePill(score = report.aiLikelihoodScore)
                        }

                        LinearProgressIndicator(
                            progress = { (report.aiLikelihoodScore / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = BrandPurple
                        )

                        Surface(
                            color = WarningAmberBg,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Confidence: ${report.confidenceLevel} • Probabilistic Indicator Only",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WarningAmber,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = report.uncertaintyExplanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF451A03)
                                )
                            }
                        }

                        Text(
                            text = report.overallAssessment,
                            style = MaterialTheme.typography.bodyMedium
                        )

                        if (report.highlightedPassages.isNotEmpty()) {
                            HighlightedAnalyzerText(
                                originalText = state.inputText,
                                highlights = report.highlightedPassages
                            )
                            Text(
                                text = "Contributing Passages (${report.highlightedPassages.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            report.highlightedPassages.forEach { passage ->
                                Surface(
                                    color = BrandPurpleLight.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = passage.patternCategory,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandPurple,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "\"${passage.excerpt}\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = passage.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // One-Tap Workflow: Humanize, Paraphrase, Check Grammar, Academic Improve, Summarize analyzed draft
                        Surface(
                            color = BrandBlue.copy(alpha = 0.06f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Next Step — Transform This Draft",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BrandBlue,
                                    fontWeight = FontWeight.Bold
                                )
                                Button(
                                    onClick = { onChainTool(WritingToolType.HUMANIZER, false) },
                                    enabled = !state.isProcessing,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = PureWhite),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("analyzer_chain_humanize_button")
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Humanize This Text Now")
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        WritingToolType.PARAPHRASER to "Paraphrase",
                                        WritingToolType.GRAMMAR to "Grammar Check",
                                        WritingToolType.ACADEMIC to "Academic Improve",
                                        WritingToolType.SUMMARIZER to "Summarize"
                                    ).forEach { (tool, label) ->
                                        OutlinedButton(
                                            onClick = { onChainTool(tool, false) },
                                            enabled = !state.isProcessing,
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("analyzer_chain_${tool.name.lowercase()}")
                                        ) {
                                            Text(label)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4B. Grammar Checker Detailed Issues
        if (state.grammarReport != null) {
            val report = state.grammarReport
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Grammar & Copy-Edit Breakdown (${report.issues.size} issues)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (report.overallSummary.isNotBlank()) {
                            Text(report.overallSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (report.issues.isEmpty()) {
                            Surface(color = SuccessGreenBg, shape = RoundedCornerShape(12.dp)) {
                                Text(
                                    text = "No significant grammar, spelling, or punctuation issues detected.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            report.issues.forEach { issue ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = issue.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandBlue,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${issue.originalSnippet}  ->  ${issue.correctedSnippet}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = issue.explanation,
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

        // 4C. Academic Improver Structural Notes
        if (state.academicReport != null) {
            val report = state.academicReport
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = SuccessGreen)
                            Text("Scholarly Editorial Notes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Surface(color = SuccessGreenBg, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = report.citationPreservationNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = SuccessGreen,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        report.structuralNotes.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // 4D. Summarizer Key Arguments
        if (state.summaryReport != null) {
            val report = state.summaryReport
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Key Arguments Extracted", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(report.reductionSummary, style = MaterialTheme.typography.labelSmall, color = BrandBlue)
                        report.keyArguments.forEach { arg ->
                            Text("• $arg", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // 5. Before-and-After Comparison Card (for all text output tools)
        if (state.outputText.isNotBlank()) {
            val supportsDeepRefine = state.selectedTool == WritingToolType.HUMANIZER ||
                state.selectedTool == WritingToolType.PARAPHRASER
            item {
                BeforeAfterComparisonCard(
                    originalText = state.inputText,
                    improvedText = state.outputText,
                    onCopyImproved = { copyTextToClipboard("${state.title} (Processed)", state.outputText) },
                    beforePatternMetrics = if (supportsDeepRefine) state.beforePatternMetrics else null,
                    afterPatternMetrics = if (supportsDeepRefine) state.afterPatternMetrics else null,
                    isVerifyingScore = supportsDeepRefine && state.isVerifyingScore,
                    latencySeconds = state.lastLatencySeconds,
                    isProcessing = state.isProcessing,
                    onRefineDeeper = if (supportsDeepRefine) onRefineDeeper else null
                )
            }
            if (state.selectedTool != WritingToolType.ANALYZER) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.24f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Continue Working With This Output",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = BrandBlue
                            )
                            Text(
                                text = "Send this improved output directly into any tool below in one tap:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    WritingToolType.HUMANIZER to "Humanize Output",
                                    WritingToolType.PARAPHRASER to "Paraphrase Output",
                                    WritingToolType.GRAMMAR to "Grammar Check",
                                    WritingToolType.ACADEMIC to "Academic Improve",
                                    WritingToolType.SUMMARIZER to "Summarize Output",
                                    WritingToolType.ANALYZER to "Check AI Score"
                                ).forEach { (tool, label) ->
                                    OutlinedButton(
                                        onClick = { onChainTool(tool, true) },
                                        enabled = !state.isProcessing,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("output_chain_${tool.name.lowercase()}")
                                    ) {
                                        Text(label)
                                    }
                                }
                            }
                            TextButton(
                                onClick = { onUpdateInputText(state.outputText) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Load Improved Output Into Editor Without Running")
                            }
                        }
                    }
                }
            }
        }
    }
}
