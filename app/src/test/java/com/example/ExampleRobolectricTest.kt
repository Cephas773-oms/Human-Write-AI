package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AcademicImprovementReport
import com.example.data.model.GrammarIssue
import com.example.data.model.GrammarReport
import com.example.data.model.GrammarSuggestionStatus
import com.example.data.model.ParaphraseScope
import com.example.data.model.QualityAssuranceReport
import com.example.data.model.RewritingIntensity
import com.example.data.model.SystemSettings
import com.example.data.model.WritingToolType
import com.example.ui.components.WebPortalPrefs
import com.example.ui.screens.WritingWorkspaceScreen
import com.example.ui.theme.HumanWriteTheme
import com.example.ui.viewmodel.WorkspaceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val credit = context.getString(R.string.designed_by_credit)
        assertEquals("HumanWrite AI", appName)
        assertEquals("Designed by Petrus Petros Cephas", credit)
    }

    @Test
    fun `web portal prefs validates github pages url and rejects run app preview`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val validResult = WebPortalPrefs.validateAndSaveUrl(
            context,
            "https://cephasamuyao.github.io/HumanWrite-AI/studio.html"
        )
        assertTrue(validResult.isSuccess)
        assertEquals(
            "https://cephasamuyao.github.io/HumanWrite-AI/studio.html",
            WebPortalPrefs.getSavedUrl(context)
        )

        val rejectedPreview = WebPortalPrefs.validateAndSaveUrl(
            context,
            "https://example-preview.a.run.app"
        )
        assertTrue(rejectedPreview.isFailure)
    }

    @Test
    fun `workspace renders humanizer styles, intensity chips, quick actions, and triggers callbacks`() {
        var selectedIntensity = RewritingIntensity.MODERATE
        var selectedStyle = "Natural"
        var chainedTool: WritingToolType? = null

        composeTestRule.setContent {
            HumanWriteTheme {
                WritingWorkspaceScreen(
                    state = WorkspaceUiState(
                        selectedTool = WritingToolType.HUMANIZER,
                        selectedStyle = selectedStyle,
                        selectedIntensity = selectedIntensity,
                        inputText = "Electrospun scaffolds supported cell viability above 94% across 14 days."
                    ),
                    systemSettings = SystemSettings(),
                    onSelectTool = {},
                    onSelectStyle = { selectedStyle = it },
                    onSelectIntensity = { selectedIntensity = it },
                    onSelectParaphraseScope = {},
                    onSelectSegmentIndex = {},
                    onUpdateTitle = {},
                    onUpdateInputText = {},
                    onUpdateOutputText = {},
                    onToggleDiffHighlights = {},
                    onUndo = {},
                    onRedo = {},
                    onClear = {},
                    onImportUri = { _, _ -> },
                    onExportUri = { _, _, _ -> },
                    onRunTool = {},
                    onChainTool = { tool, _ -> chainedTool = tool },
                    onToggleAutoVerify = {},
                    onToggleAutoDeepPolish = {},
                    onRefineDeeper = {},
                    onGenerateAlternativeParaphrase = {},
                    onSelectParaphraseAlternative = {},
                    onSetGrammarIssueAccepted = { _, _ -> },
                    onSetAllGrammarIssuesAccepted = {},
                    onShowMessage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        val listNode = composeTestRule.onNode(hasScrollToNodeAction())
        listNode.performScrollToNode(hasTestTag("style_chip_technical"))
        composeTestRule.onNodeWithTag("style_chip_technical").assertIsDisplayed().performClick()

        listNode.performScrollToNode(hasTestTag("intensity_chip_extensive"))
        composeTestRule.onNodeWithTag("intensity_chip_extensive").assertIsDisplayed().performClick()

        listNode.performScrollToNode(hasTestTag("quick_action_summarizer"))
        composeTestRule.onNodeWithTag("quick_action_summarizer").performClick()

        assertEquals("Technical", selectedStyle)
        assertEquals(RewritingIntensity.EXTENSIVE, selectedIntensity)
        assertEquals(WritingToolType.SUMMARIZER, chainedTool)
    }

    @Test
    fun `workspace renders qa card, diff toggle, grammar accept reject, and paraphrase versions`() {
        var acceptedIssueId: String? = null
        var acceptedFlag: Boolean? = null
        var diffToggledTo: Boolean? = null
        var generatedAlt = false

        val sampleState = WorkspaceUiState(
            selectedTool = WritingToolType.PARAPHRASER,
            paraphraseScope = ParaphraseScope.PARAGRAPH,
            inputText = "Sentence one about PCL-chitosan scaffolds (Zhang et al., 2023).\n\nSentence two about DESeq2 FDR < 0.01 [12].",
            outputText = "Revised paragraph covering PCL-chitosan matrices (Zhang et al., 2023).",
            paraphraseAlternatives = listOf(
                "Revised paragraph covering PCL-chitosan matrices (Zhang et al., 2023).",
                "Alternative version covering PCL-chitosan scaffolds (Zhang et al., 2023)."
            ),
            activeAlternativeIndex = 0,
            grammarReport = GrammarReport(
                correctedText = "Revised paragraph covering PCL-chitosan matrices.",
                overallSummary = "1 suggestion reviewed",
                issues = listOf(
                    GrammarIssue(
                        id = "g0",
                        originalSnippet = "scaffolds was",
                        correctedSnippet = "scaffolds were",
                        category = "GRAMMAR",
                        explanation = "Plural verb agreement",
                        status = GrammarSuggestionStatus.ACCEPTED
                    )
                )
            ),
            academicReport = AcademicImprovementReport(
                improvedText = "Revised academic prose.",
                structuralNotes = listOf("Clarified transition"),
                citationPreservationNote = "All citations preserved verbatim.",
                findingsVsInterpretationsNote = "Observed viability separated from scaffold hypothesis.",
                flaggedClaims = listOf("Long-term in vivo stability claim requires a supporting citation.")
            ),
            qualityReport = QualityAssuranceReport(
                semanticSimilarityScore = 92,
                textChangedPercent = 34,
                tokensAdded = 2,
                tokensRemoved = 1,
                tokensModified = 3,
                readabilityLevel = "University / Academic (Grade 12.1)",
                citationsPreserved = true,
                technicalTermsPreserved = true,
                numbersAndUnitsPreserved = true,
                namesPreserved = true,
                processingTimeMs = 18L,
                passed = true,
                autoRevised = true,
                revisionSummary = "Second-pass QA preserved citations, statistics, and meaning."
            )
        )

        composeTestRule.setContent {
            HumanWriteTheme {
                WritingWorkspaceScreen(
                    state = sampleState,
                    systemSettings = SystemSettings(),
                    onSelectTool = {},
                    onSelectStyle = {},
                    onSelectIntensity = {},
                    onSelectParaphraseScope = {},
                    onSelectSegmentIndex = {},
                    onUpdateTitle = {},
                    onUpdateInputText = {},
                    onUpdateOutputText = {},
                    onToggleDiffHighlights = { diffToggledTo = it },
                    onUndo = {},
                    onRedo = {},
                    onClear = {},
                    onImportUri = { _, _ -> },
                    onExportUri = { _, _, _ -> },
                    onRunTool = {},
                    onChainTool = { _, _ -> },
                    onToggleAutoVerify = {},
                    onToggleAutoDeepPolish = {},
                    onRefineDeeper = {},
                    onGenerateAlternativeParaphrase = { generatedAlt = true },
                    onSelectParaphraseAlternative = {},
                    onSetGrammarIssueAccepted = { id, accept ->
                        acceptedIssueId = id
                        acceptedFlag = accept
                    },
                    onSetAllGrammarIssuesAccepted = {},
                    onShowMessage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        val listNode = composeTestRule.onNode(hasScrollToNodeAction())

        listNode.performScrollToNode(hasTestTag("paraphrase_scope_paragraph"))
        composeTestRule.onNodeWithTag("paraphrase_scope_paragraph").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("paraphrase_segment_0"))
        composeTestRule.onNodeWithTag("paraphrase_segment_0").assertIsDisplayed()

        listNode.performScrollToNode(hasTestTag("grammar_report_card"))
        listNode.performScrollToNode(hasTestTag("grammar_reject_0"))
        composeTestRule.onNodeWithTag("grammar_reject_0").performClick()
        assertEquals("g0", acceptedIssueId)
        assertEquals(false, acceptedFlag)

        listNode.performScrollToNode(hasTestTag("academic_report_card"))
        composeTestRule.onNodeWithTag("academic_report_card").assertIsDisplayed()

        listNode.performScrollToNode(hasTestTag("paraphrase_generate_alternative_button"))
        composeTestRule.onNodeWithTag("paraphrase_generate_alternative_button").performClick()
        assertTrue(generatedAlt)

        listNode.performScrollToNode(hasTestTag("quality_assurance_card"))
        composeTestRule.onNodeWithTag("quality_assurance_card").assertIsDisplayed()
        listNode.performScrollToNode(hasText("92% Semantic Similarity"))
        composeTestRule.onNodeWithText("92% Semantic Similarity").assertIsDisplayed()
        listNode.performScrollToNode(hasText("Names Intact"))
        composeTestRule.onNodeWithText("Names Intact").assertIsDisplayed()

        listNode.performScrollToNode(hasTestTag("transformation_metrics_card"))
        composeTestRule.onNodeWithTag("transformation_metrics_card").assertIsDisplayed()

        listNode.performScrollToNode(hasTestTag("toggle_diff_highlights_chip"))
        composeTestRule.onNodeWithTag("toggle_diff_highlights_chip").performClick()
        assertEquals(false, diffToggledTo)
    }
}

