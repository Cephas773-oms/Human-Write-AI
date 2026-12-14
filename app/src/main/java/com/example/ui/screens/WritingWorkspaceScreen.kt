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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.TextQualityValidator
import com.example.data.model.DocumentSourceFormat
import com.example.data.model.GrammarSuggestionStatus
import com.example.data.model.ParaphraseScope
import com.example.data.model.RewritingIntensity
import com.example.data.model.SystemSettings
import com.example.data.model.WritingToolType
import com.example.ui.components.BeforeAfterComparisonCard
import com.example.ui.components.HighlightedAnalyzerText
import com.example.ui.components.QualityAssuranceCard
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
    onSelectIntensity: (RewritingIntensity) -> Unit,
    onSelectParaphraseScope: (ParaphraseScope) -> Unit,
    onSelectSegmentIndex: (Int) -> Unit,
    onUpdateTitle: (String) -> Unit,
    onUpdateInputText: (String) -> Unit,
    onUpdateOutputText: (String) -> Unit,
    onToggleDiffHighlights: (Boolean) -> Unit,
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
    onGenerateAlternativeParaphrase: () -> Unit,
    onSelectParaphraseAlternative: (Int) -> Unit,
    onSetGrammarIssueAccepted: (String, Boolean) -> Unit,
    onSetAllGrammarIssuesAccepted: (Boolean) -> Unit,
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
    val scopedSegments = remember(state.inputText, state.paraphraseScope, state.selectedTool) {
        if (state.selectedTool != WritingToolType.PARAPHRASER) emptyList()
        else when (state.paraphraseScope) {
            ParaphraseScope.PARAGRAPH -> TextQualityValidator.splitIntoParagraphs(state.inputText)
            ParaphraseScope.SENTENCES -> TextQualityValidator.splitIntoSentences(state.inputText)
            ParaphraseScope.FULL_DOCUMENT -> emptyList()
        }
    }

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

        // 2. Active Tool Description, Style, Intensity & Scope Selector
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
                                    text = if (state.selectedTool == WritingToolType.HUMANIZER ||
                                        state.selectedTool == WritingToolType.PARAPHRASER
                                    ) {
                                        "Style: ${state.selectedStyle} • Intensity: ${state.selectedIntensity.label}"
                                    } else {
                                        "Mode: ${state.selectedStyle}"
                                    },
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

                        // Style / Mode chips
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
                                    ),
                                    modifier = Modifier.testTag("style_chip_${style.lowercase().replace(" ", "_")}")
                                )
                            }
                        }

                        // Intensity selector for Humanizer & Paraphraser
                        if (state.selectedTool == WritingToolType.HUMANIZER ||
                            state.selectedTool == WritingToolType.PARAPHRASER
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Rewriting Intensity",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    RewritingIntensity.entries.forEach { intensity ->
                                        FilterChip(
                                            selected = state.selectedIntensity == intensity,
                                            onClick = { onSelectIntensity(intensity) },
                                            label = { Text(intensity.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = activeAccent.copy(alpha = 0.15f),
                                                selectedLabelColor = activeAccent
                                            ),
                                            modifier = Modifier.testTag("intensity_chip_${intensity.name.lowercase()}")
                                        )
                                    }
                                }
                                Text(
                                    text = state.selectedIntensity.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Paraphrase Scope selector
                            if (state.selectedTool == WritingToolType.PARAPHRASER) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Paraphrase Target",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ParaphraseScope.entries.forEach { scope ->
                                            FilterChip(
                                                selected = state.paraphraseScope == scope,
                                                onClick = { onSelectParaphraseScope(scope) },
                                                label = { Text(scope.label) },
                                                modifier = Modifier.testTag("paraphrase_scope_${scope.name.lowercase()}")
                                            )
                                        }
                                    }
                                    if (state.paraphraseScope != ParaphraseScope.FULL_DOCUMENT && scopedSegments.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            scopedSegments.take(20).forEachIndexed { idx, seg ->
                                                val prefix = if (state.paraphraseScope == ParaphraseScope.PARAGRAPH) "Para" else "Sent"
                                                FilterChip(
                                                    selected = state.selectedSegmentIndex == idx,
                                                    onClick = { onSelectSegmentIndex(idx) },
                                                    label = {
                                                        Text(
                                                            text = "$prefix ${idx + 1}: ${seg.take(22)}...",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("paraphrase_segment_$idx")
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = state.autoVerifyNaturalness,
                                    onClick = { onToggleAutoVerify(!state.autoVerifyNaturalness) },
                                    label = { Text("Live Before/After Pattern Check") },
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
                                Text("Download")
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

                    // Direct Quick Action Row (Humanize, Paraphrase, Summarize, Grammar)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(
                            WritingToolType.HUMANIZER to "Humanize",
                            WritingToolType.PARAPHRASER to "Paraphrase",
                            WritingToolType.SUMMARIZER to "Summarize",
                            WritingToolType.GRAMMAR to "Grammar"
                        ).forEach { (quickTool, label) ->
                            OutlinedButton(
                                onClick = { onChainTool(quickTool, false) },
                                enabled = !state.isProcessing && !state.isImporting && state.inputText.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("quick_action_${quickTool.name.lowercase()}")
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            }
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

                        // One-Tap Workflow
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

        // 4B. Grammar & Writing Improver Interactive Corrections
        if (state.grammarReport != null) {
            val report = state.grammarReport
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.testTag("grammar_report_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Writing & Grammar Suggestions (${report.issues.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (report.overallSummary.isNotBlank()) {
                            Text(report.overallSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (report.issues.isEmpty()) {
                            Surface(color = SuccessGreenBg, shape = RoundedCornerShape(12.dp)) {
                                Text(
                                    text = "No significant grammar, spelling, clarity, coherence, or punctuation issues detected.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { onSetAllGrammarIssuesAccepted(true) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("grammar_accept_all_button")
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Accept All")
                                }
                                OutlinedButton(
                                    onClick = { onSetAllGrammarIssuesAccepted(false) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("grammar_reject_all_button")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Revert All")
                                }
                            }

                            report.issues.forEachIndexed { idx, issue ->
                                val accepted = issue.status == GrammarSuggestionStatus.ACCEPTED
                                Surface(
                                    color = if (accepted) SuccessGreenBg.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (accepted) SuccessGreen.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = issue.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BrandBlue,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Surface(
                                                color = if (accepted) SuccessGreenBg else WarningAmberBg,
                                                shape = RoundedCornerShape(999.dp)
                                            ) {
                                                Text(
                                                    text = if (accepted) "Applied" else "Reverted",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (accepted) SuccessGreen else WarningAmber,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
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
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilterChip(
                                                selected = accepted,
                                                onClick = { onSetGrammarIssueAccepted(issue.id, true) },
                                                label = { Text("Accept") },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                modifier = Modifier.testTag("grammar_accept_$idx")
                                            )
                                            FilterChip(
                                                selected = !accepted,
                                                onClick = { onSetGrammarIssueAccepted(issue.id, false) },
                                                label = { Text("Reject") },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                modifier = Modifier.testTag("grammar_reject_$idx")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4C. Academic Improver Structural Notes & Flagged Claims
        if (state.academicReport != null) {
            val report = state.academicReport
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.4f)),
                    modifier = Modifier.testTag("academic_report_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = SuccessGreen)
                            Text("Scholarly Editorial Notes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Surface(color = SuccessGreenBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = report.citationPreservationNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = SuccessGreen,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        if (report.findingsVsInterpretationsNote.isNotBlank()) {
                            Surface(color = BrandBlue.copy(alpha = 0.08f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Findings vs. Interpretations: ${report.findingsVsInterpretationsNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandBlue,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        report.structuralNotes.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodySmall)
                        }
                        if (report.flaggedClaims.isNotEmpty()) {
                            Surface(
                                color = WarningAmberBg,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Claims Requiring Supporting References (${report.flaggedClaims.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = WarningAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    report.flaggedClaims.forEach { claim ->
                                        Text(
                                            text = "• $claim",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF451A03)
                                        )
                                    }
                                }
                            }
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
                        Text("Key Arguments & Findings Preserved", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(report.reductionSummary, style = MaterialTheme.typography.labelSmall, color = BrandBlue)
                        report.keyArguments.forEach { arg ->
                            Text("• $arg", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // 4E. Paraphraser Alternative Versions Bar
        if (state.selectedTool == WritingToolType.PARAPHRASER && state.outputText.isNotBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, Color(0xFF4F46E5).copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Paraphrase Versions (${state.paraphraseAlternatives.size.coerceAtLeast(1)})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(
                                onClick = onGenerateAlternativeParaphrase,
                                enabled = !state.isProcessing,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("paraphrase_generate_alternative_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generate Alternative")
                            }
                        }
                        if (state.paraphraseAlternatives.size > 1) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.paraphraseAlternatives.forEachIndexed { idx, _ ->
                                    FilterChip(
                                        selected = state.activeAlternativeIndex == idx,
                                        onClick = { onSelectParaphraseAlternative(idx) },
                                        label = { Text("Version ${idx + 1}") },
                                        modifier = Modifier.testTag("paraphrase_version_$idx")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4F. Quality Assurance Second-Pass Report
        if (state.qualityReport != null && state.selectedTool != WritingToolType.ANALYZER) {
            item {
                QualityAssuranceCard(report = state.qualityReport)
            }
        }

        // 5. Before-and-After Comparison + Highlighted Diff + Editable Output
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
                    onRefineDeeper = if (supportsDeepRefine) onRefineDeeper else null,
                    showDiffHighlights = state.showDiffHighlights,
                    onToggleDiffHighlights = onToggleDiffHighlights,
                    onUpdateImprovedText = onUpdateOutputText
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
                                    WritingToolType.ANALYZER to "Check Linguistic Patterns"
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
