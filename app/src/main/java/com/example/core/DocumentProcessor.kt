package com.example.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Xml
import com.example.data.model.DocumentSourceFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportedDocument(
    val title: String,
    val text: String,
    val format: DocumentSourceFormat
)

object DocumentProcessor {

    suspend fun importDocument(
        context: Context,
        uri: Uri,
        pdfAiFallbackExtractor: suspend (ByteArray) -> String
    ): ImportedDocument = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val fileName = resolveFileName(context, uri)
        val mimeType = resolver.getType(uri).orEmpty().lowercase()
        val lowerName = fileName.lowercase()

        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to open the selected file.")

        if (bytes.isEmpty()) {
            throw IllegalStateException("The selected document is empty.")
        }

        when {
            lowerName.endsWith(".docx") || mimeType.contains("wordprocessingml") -> {
                val extracted = extractDocxText(bytes)
                if (extracted.isBlank()) {
                    throw IllegalStateException("No readable text was found in this DOCX file.")
                }
                ImportedDocument(
                    title = fileName.substringBeforeLast(".").ifBlank { "Imported Document" },
                    text = extracted,
                    format = DocumentSourceFormat.DOCX
                )
            }

            lowerName.endsWith(".pdf") || mimeType.contains("pdf") -> {
                val nativeText = extractPdfTextHeuristic(bytes)
                val finalText = if (nativeText.length >= 40) {
                    nativeText
                } else {
                    if (bytes.size > 18 * 1024 * 1024) {
                        throw IllegalStateException("PDF exceeds the 18 MB limit for AI extraction.")
                    }
                    pdfAiFallbackExtractor(bytes)
                }
                if (finalText.isBlank()) {
                    throw IllegalStateException("No readable text could be extracted from this PDF.")
                }
                ImportedDocument(
                    title = fileName.substringBeforeLast(".").ifBlank { "Imported PDF" },
                    text = finalText.trim(),
                    format = DocumentSourceFormat.PDF
                )
            }

            else -> {
                val text = bytes.toString(StandardCharsets.UTF_8).trim()
                if (text.isBlank()) {
                    throw IllegalStateException("The selected text file is empty.")
                }
                ImportedDocument(
                    title = fileName.substringBeforeLast(".").ifBlank { "Imported Note" },
                    text = text,
                    format = DocumentSourceFormat.TXT
                )
            }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "document.txt"
    }

    private fun extractDocxText(bytes: ByteArray): String {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xmlBytes = zis.readBytes()
                    return parseWordDocumentXml(xmlBytes)
                }
                entry = zis.nextEntry
            }
        }
        throw IllegalStateException("Invalid DOCX archive: word/document.xml missing.")
    }

    private fun parseWordDocumentXml(xmlBytes: ByteArray): String {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val result = StringBuilder()
        val currentParagraph = StringBuilder()
        var insideTextTag = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "w:t", "t" -> insideTextTag = true
                        "w:tab", "tab" -> currentParagraph.append('\t')
                        "w:br", "br" -> currentParagraph.append('\n')
                    }
                }

                XmlPullParser.TEXT -> {
                    if (insideTextTag) {
                        currentParagraph.append(parser.text)
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "w:t", "t" -> insideTextTag = false
                        "w:p", "p" -> {
                            if (currentParagraph.isNotEmpty()) {
                                if (result.isNotEmpty()) result.append("\n\n")
                                result.append(currentParagraph.toString().trim())
                                currentParagraph.clear()
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        if (currentParagraph.isNotEmpty()) {
            if (result.isNotEmpty()) result.append("\n\n")
            result.append(currentParagraph.toString().trim())
        }
        return result.toString().trim()
    }

    /**
     * Lightweight pure-Kotlin heuristic extractor for uncompressed or FlateDecode PDF content streams.
     * Complex font-encoded or scanned PDFs fall back seamlessly to Gemini multimodal PDF extraction.
     */
    private fun extractPdfTextHeuristic(bytes: ByteArray): String {
        val raw = String(bytes, StandardCharsets.ISO_8859_1)
        val collected = StringBuilder()
        val streamMarker = "stream"
        val endStreamMarker = "endstream"
        var searchIndex = 0

        while (searchIndex < raw.length) {
            val start = raw.indexOf(streamMarker, searchIndex)
            if (start == -1) break
            var dataStart = start + streamMarker.length
            if (dataStart < raw.length && raw[dataStart] == '\r') dataStart++
            if (dataStart < raw.length && raw[dataStart] == '\n') dataStart++
            val end = raw.indexOf(endStreamMarker, dataStart)
            if (end == -1) break

            val streamSlice = bytes.copyOfRange(dataStart, end)
            val decoded = tryInflate(streamSlice) ?: streamSlice
            val streamText = String(decoded, StandardCharsets.ISO_8859_1)
            if ("BT" in streamText && "ET" in streamText && ("Tj" in streamText || "TJ" in streamText)) {
                val parsed = extractPdfOperators(streamText)
                if (parsed.isNotBlank()) {
                    if (collected.isNotEmpty()) collected.append("\n")
                    collected.append(parsed)
                }
            }
            searchIndex = end + endStreamMarker.length
        }

        val cleaned = collected.toString()
            .replace(Regex("[^\\x20-\\x7E\\n\\r\\t]"), " ")
            .replace(Regex(" {2,}"), " ")
            .trim()
        // Verify reasonable printable letter ratio so CID/custom glyph maps fall back to AI PDF reader
        val letters = cleaned.count { it.isLetter() }
        return if (cleaned.length >= 40 && letters.toDouble() / cleaned.length > 0.45) cleaned else ""
    }

    private fun tryInflate(data: ByteArray): ByteArray? {
        return try {
            val inflater = Inflater()
            inflater.setInput(data)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) break
                out.write(buffer, 0, count)
            }
            inflater.end()
            val bytes = out.toByteArray()
            if (bytes.isNotEmpty()) bytes else null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractPdfOperators(stream: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < stream.length) {
            if (stream[i] == '(') {
                i++
                val token = StringBuilder()
                var escaped = false
                while (i < stream.length) {
                    val c = stream[i]
                    if (escaped) {
                        when (c) {
                            'n' -> token.append('\n')
                            'r' -> token.append('\r')
                            't' -> token.append('\t')
                            else -> token.append(c)
                        }
                        escaped = false
                    } else if (c == '\\') {
                        escaped = true
                    } else if (c == ')') {
                        break
                    } else {
                        token.append(c)
                    }
                    i++
                }
                sb.append(token)
            } else if (stream.startsWith("TD", i) || stream.startsWith("Td", i) || stream.startsWith("T*", i)) {
                sb.append(' ')
            }
            i++
        }
        return sb.toString().trim()
    }

    suspend fun exportTxt(context: Context, uri: Uri, content: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(StandardCharsets.UTF_8))
        } ?: throw IllegalStateException("Could not open output destination for TXT export.")
    }

    suspend fun exportDocx(
        context: Context,
        uri: Uri,
        title: String,
        originalText: String,
        improvedText: String
    ) = withContext(Dispatchers.IO) {
        val paragraphs = buildList {
            add(title.ifBlank { "HumanWrite AI Document" })
            if (improvedText.isNotBlank()) {
                add("--- Processed Output ---")
                addAll(improvedText.split(Regex("\\r?\\n+")).filter { it.isNotBlank() })
                if (originalText.isNotBlank()) {
                    add("--- Original Input ---")
                    addAll(originalText.split(Regex("\\r?\\n+")).filter { it.isNotBlank() })
                }
            } else {
                addAll(originalText.split(Regex("\\r?\\n+")).filter { it.isNotBlank() })
            }
        }

        val escapedParagraphs = paragraphs.joinToString("\n") { p ->
            val escaped = p
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            """<w:p><w:r><w:t xml:space="preserve">$escaped</w:t></w:r></w:p>"""
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $escapedParagraphs
    <w:sectPr/>
  </w:body>
</w:document>"""

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val relsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        context.contentResolver.openOutputStream(uri)?.use { out ->
            ZipOutputStream(out).use { zos ->
                zos.putNextEntry(ZipEntry("[Content_Types].xml"))
                zos.write(contentTypesXml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("_rels/.rels"))
                zos.write(relsXml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("word/document.xml"))
                zos.write(documentXml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        } ?: throw IllegalStateException("Could not open output destination for DOCX export.")
    }

    suspend fun exportPdf(
        context: Context,
        uri: Uri,
        title: String,
        toolLabel: String,
        originalText: String,
        improvedText: String
    ) = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        val pageWidth = 595 // A4 points
        val pageHeight = 842
        val margin = 48f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2563EB")
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val fullBody = buildString {
            if (improvedText.isNotBlank()) {
                append("PROCESSED OUTPUT\n\n")
                append(improvedText.trim())
                if (originalText.isNotBlank()) {
                    append("\n\n----------------------------------------\n\nORIGINAL TEXT\n\n")
                    append(originalText.trim())
                }
            } else {
                append(originalText.trim())
            }
        }

        val layout = StaticLayout.Builder.obtain(
            fullBody, 0, fullBody.length, bodyPaint, contentWidth
        )
            .setLineSpacing(4f, 1.15f)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()

        var pageNumber = 1
        var currentLine = 0
        val totalLines = layout.lineCount

        while (currentLine < totalLines || pageNumber == 1) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            var yOffset = margin
            if (pageNumber == 1) {
                canvas.drawText("HumanWrite AI  |  $toolLabel", margin, yOffset + 10f, subtitlePaint)
                yOffset += 26f
                val safeTitle = title.ifBlank { "Academic Document" }.take(70)
                canvas.drawText(safeTitle, margin, yOffset + 16f, titlePaint)
                yOffset += 34f
            }

            val availableBottom = pageHeight - margin - 20f
            val firstLineTop = if (currentLine < totalLines) layout.getLineTop(currentLine) else 0

            canvas.save()
            canvas.translate(margin, yOffset - firstLineTop)
            while (currentLine < totalLines) {
                val lineBottomOnPage = yOffset + (layout.getLineBottom(currentLine) - firstLineTop)
                if (lineBottomOnPage > availableBottom) {
                    break
                }
                currentLine++
            }
            // Clip drawing region to lines fitting on this page
            val clipBottom = if (currentLine > 0 && currentLine <= totalLines) {
                layout.getLineBottom(currentLine - 1).toFloat()
            } else {
                firstLineTop.toFloat()
            }
            canvas.clipRect(0f, firstLineTop.toFloat(), contentWidth.toFloat(), clipBottom)
            layout.draw(canvas)
            canvas.restore()

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 9.5f
            }
            canvas.drawText("Page $pageNumber  •  HumanWrite AI", margin, pageHeight - 24f, footerPaint)
            pdfDocument.finishPage(page)

            if (currentLine >= totalLines) break
            pageNumber++
        }

        context.contentResolver.openOutputStream(uri)?.use { out ->
            pdfDocument.writeTo(out)
        } ?: throw IllegalStateException("Could not open output destination for PDF export.")

        pdfDocument.close()
    }
}
