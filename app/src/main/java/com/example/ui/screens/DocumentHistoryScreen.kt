package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DocumentProcessor
import com.example.data.model.AIAnalysisResult
import com.example.data.model.DocumentSourceFormat
import com.example.data.model.UiState
import com.example.data.model.WritingDocument
import com.example.data.model.WritingToolType
import com.example.ui.components.BeforeAfterComparisonCard
import com.example.ui.components.ScorePill
import com.example.ui.components.formatTimestamp
import com.example.ui.components.toolAccentColor
import com.example.ui.components.toolIcon
import com.example.ui.theme.BrandBlue
import kotlinx.coroutines.launch

@Composable
fun DocumentHistoryScreen(
    documentsState: UiState<List<WritingDocument>>,
    analysisState: UiState<List<AIAnalysisResult>>,
    onOpenInWorkspace: (WritingDocument) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<WritingToolType?>(null) }
    var comparingDoc by remember { mutableStateOf<WritingDocument?>(null) }
    var deletingDoc by remember { mutableStateOf<WritingDocument?>(null) }
    var pendingExportDoc by remember { mutableStateOf<WritingDocument?>(null) }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        val doc = pendingExportDoc
        if (uri != null && doc != null) {
            scope.launch {
                runCatching {
                    DocumentProcessor.exportTxt(context, uri, doc.improvedText.ifBlank { doc.originalText })
                }.onSuccess { onShowMessage("Exported TXT.") }
                    .onFailure { onShowMessage(it.localizedMessage ?: "Export failed.") }
            }
        }
    }

    val exportDocxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    ) { uri: Uri? ->
        val doc = pendingExportDoc
        if (uri != null && doc != null) {
            scope.launch {
                runCatching {
                    DocumentProcessor.exportDocx(context, uri, doc.title, doc.originalText, doc.improvedText)
                }.onSuccess { onShowMessage("Exported DOCX.") }
                    .onFailure { onShowMessage(it.localizedMessage ?: "Export failed.") }
            }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val doc = pendingExportDoc
        if (uri != null && doc != null) {
            scope.launch {
                runCatching {
                    val tool = WritingToolType.fromRaw(doc.toolType)
                    DocumentProcessor.exportPdf(context, uri, doc.title, tool.displayName, doc.originalText, doc.improvedText)
                }.onSuccess { onShowMessage("Exported PDF.") }
                    .onFailure { onShowMessage(it.localizedMessage ?: "Export failed.") }
            }
        }
    }

    val analysesByDocId = remember(analysisState) {
        (analysisState as? UiState.Success)?.data?.associateBy { it.documentId }.orEmpty()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search saved documents...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text("All") }
                )
                WritingToolType.entries.forEach { tool ->
                    FilterChip(
                        selected = selectedFilter == tool,
                        onClick = { selectedFilter = if (selectedFilter == tool) null else tool },
                        label = { Text(tool.shortLabel) }
                    )
                }
            }
        }

        when (documentsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    Text(documentsState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val filtered = documentsState.data.filter { doc ->
                    val matchesTool = selectedFilter == null || doc.toolType == selectedFilter?.name
                    val matchesQuery = searchQuery.isBlank() ||
                        doc.title.contains(searchQuery, ignoreCase = true) ||
                        doc.originalText.contains(searchQuery, ignoreCase = true)
                    matchesTool && matchesQuery
                }

                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_documents),
                            contentDescription = "No saved documents",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(190.dp)
                                .clip(RoundedCornerShape(22.dp))
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "No matching documents yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Processed drafts from any AI writing tool appear here automatically for comparison and export.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }) { doc ->
                            val tool = WritingToolType.fromRaw(doc.toolType)
                            val accent = toolAccentColor(tool)
                            val linkedAnalysis = analysesByDocId[doc.id]
                            var showMenu by remember { mutableStateOf(false) }

                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .background(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.25f))))
                                    )
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(accent.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(toolIcon(tool), contentDescription = null, tint = accent)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = doc.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${tool.displayName} • ${doc.wordCount} words • ${doc.sourceFormat}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { deletingDoc = doc }) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete document",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }

                                    if (linkedAnalysis != null && linkedAnalysis.aiLikelihoodScore >= 0) {
                                        ScorePill(score = linkedAnalysis.aiLikelihoodScore.toInt())
                                    }

                                    Text(
                                        text = doc.improvedText.ifBlank { doc.originalText },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Text(
                                        text = formatTimestamp(doc.updatedAt ?: doc.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onOpenInWorkspace(doc) },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Open")
                                        }
                                        OutlinedButton(
                                            onClick = { comparingDoc = doc },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Compare")
                                        }
                                        Box {
                                            OutlinedButton(
                                                onClick = { showMenu = true },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                            ) {
                                                Icon(Icons.Filled.Download, contentDescription = "Download", modifier = Modifier.size(16.dp))
                                            }
                                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                                val safeName = doc.title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "Document" }
                                                DropdownMenuItem(
                                                    text = { Text("Download TXT") },
                                                    onClick = {
                                                        showMenu = false
                                                        pendingExportDoc = doc
                                                        exportTxtLauncher.launch("$safeName.txt")
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Download DOCX") },
                                                    onClick = {
                                                        showMenu = false
                                                        pendingExportDoc = doc
                                                        exportDocxLauncher.launch("$safeName.docx")
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Download PDF") },
                                                    onClick = {
                                                        showMenu = false
                                                        pendingExportDoc = doc
                                                        exportPdfLauncher.launch("$safeName.pdf")
                                                    }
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
            }
        }
    }

    if (comparingDoc != null) {
        val doc = comparingDoc!!
        AlertDialog(
            onDismissRequest = { comparingDoc = null },
            title = { Text(doc.title) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    BeforeAfterComparisonCard(
                        originalText = doc.originalText,
                        improvedText = doc.improvedText,
                        onCopyImproved = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cb.setPrimaryClip(android.content.ClipData.newPlainText(doc.title, doc.improvedText))
                            onShowMessage("Copied improved text.")
                        }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    comparingDoc = null
                    onOpenInWorkspace(doc)
                }) {
                    Text("Open in Studio")
                }
            },
            dismissButton = {
                TextButton(onClick = { comparingDoc = null }) {
                    Text("Close")
                }
            }
        )
    }

    if (deletingDoc != null) {
        val doc = deletingDoc!!
        AlertDialog(
            onDismissRequest = { deletingDoc = null },
            title = { Text("Delete Document?") },
            text = { Text("Remove \"${doc.title}\" from your saved document history? This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    deletingDoc = null
                    onDeleteDocument(doc.id)
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDoc = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
