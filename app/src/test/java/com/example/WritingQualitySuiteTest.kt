package com.example

import com.example.core.DiffOperation
import com.example.core.TextQualityValidator
import com.example.data.model.GrammarIssue
import com.example.data.model.GrammarSuggestionStatus
import com.example.data.model.ParaphraseScope
import com.example.data.model.RewritingIntensity
import com.example.data.model.WritingToolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive JVM test suite exercising TextQualityValidator, corpus preservation checks
 * across all 9 benchmark writing categories, style/intensity/scope configuration, grammar
 * accept/reject diffing, readability scoring, and LCS word diffing.
 */
class WritingQualitySuiteTest {

    // 1. Short sentences
    private val shortSentencesCorpus =
        "Cell stiffness alters migration. Matrix density governs proliferation. Fluid shear changes alignment."

    // 2. Long paragraphs
    private val longParagraphCorpus =
        "Contemporary university writing courses frequently emphasize iterative revision because initial drafts often conflate exploratory brainstorming with concise analytical exposition, leading students to embed secondary qualifications inside sprawling multi-clause sentences that obscure their core thesis. When instructors introduce structured peer feedback alongside targeted syntactic editing, learners gradually develop greater sensitivity to transitional coherence, paragraph unity, and audience calibration. Across longitudinal cohort studies conducted over three semesters, participants who practiced intentional sentence-length modulation and evidence-linked topic sentences produced clearer argumentative prose without sacrificing conceptual depth or disciplinary rigor."

    // 3. Academic essay with APA citations
    private val academicEssayCorpus =
        "Higher education institutions increasingly integrate automated formative feedback systems into undergraduate writing curricula (Martinez & Patel, 2022). However, uncritical reliance on opaque scoring metrics risks undermining disciplinary voice unless instructors pair digital tools with explicit rhetorical instruction (Okafor, 2023). Consequently, hybrid pedagogical models remain essential for fostering authentic scholarly judgment."

    // 4. Scientific writing with numerical findings and p-values
    private val scientificCorpus =
        "Thermal annealing at 120 °C for 45 min increased tensile modulus by 32.5% relative to untreated control films (p < 0.001). Moreover, surface roughness decreased from 18.4 nm to 6.2 nm across triplicate AFM measurements."

    // 5. Biomedical engineering content
    private val biomedicalCorpus =
        "Electrospun PCL-chitosan composite scaffolds (250 µm pore diameter) sustained mesenchymal stem cell viability above 94% over 14 days at 37 °C under 50 kHz cyclic mechanical stimulation (Zhang et al., 2023). Glucose diffusion remained stable at 15 mg/dL across the hydrogel membrane without cytotoxic degradation."

    // 6. Bioinformatics content with DOI, bracket citation, acronyms, statistics
    private val bioinformaticsCorpus =
        "Differential gene expression analysis of single-cell scRNA-seq cohorts using DESeq2 identified 412 upregulated transcripts at FDR < 0.01 [12]. Cross-validation against TCGA bulk RNA-seq datasets confirmed pathway enrichment with 10.1093/bioinformatics/btz123 benchmark normalization."

    // 7. Poorly written text
    private val poorlyWrittenCorpus =
        "The experiment results was very clear and it show that the sample didn't reacted properly. Because of high temperature the data are unreliable, therefor we needs to repeat the trial."

    // 8. Repetitive AI-like / formulaic text
    private val repetitiveCorpus =
        "In today's fast-paced world, it is important to note that biomedical scaffolds play a crucial role. Furthermore, in today's fast-paced world, biomaterials play a crucial role in tissue repair. Moreover, in today's fast-paced world, researchers utilize scaffolds that play a crucial role."

    // 9. Citations + numerical results corpus
    private val citationAndDataCorpus =
        "In a randomized trial (n = 180), systolic blood pressure dropped by 12.4 mmHg within 8 weeks (p = 0.004) as reported by Alvarez & Kim (2024) and confirmed in [7, 8]."

    @Test
    fun `tool taxonomy covers all 8 humanizer styles, 6 summarizer modes, and compatibility mapping`() {
        assertEquals(
            listOf("Natural", "Academic", "Formal", "Professional", "Simple", "Conversational", "Technical", "Creative"),
            WritingToolType.HUMANIZER.styleOptions
        )
        assertEquals(
            listOf("Short", "Medium", "Detailed", "Bullet-Point", "Academic", "Executive"),
            WritingToolType.SUMMARIZER.styleOptions
        )
        assertEquals(listOf("Light", "Moderate", "Extensive"), RewritingIntensity.entries.map { it.label })
        assertEquals(3, ParaphraseScope.entries.size)

        // Backward compatibility for previously saved styles
        assertEquals("Natural", WritingToolType.resolveStyleCompat(WritingToolType.HUMANIZER, "Deep Natural"))
        assertEquals("Academic", WritingToolType.resolveStyleCompat(WritingToolType.HUMANIZER, "Academic Human"))
        assertEquals("Technical", WritingToolType.resolveStyleCompat(WritingToolType.HUMANIZER, "Technical"))
    }

    @Test
    fun `corpus 1 and 2 short sentences and long paragraph split and readability scoring`() {
        val shortSents = TextQualityValidator.splitIntoSentences(shortSentencesCorpus)
        assertEquals(3, shortSents.size)
        assertTrue(TextQualityValidator.computeReadabilityLabel(shortSentencesCorpus).contains("Grade"))

        val longParas = TextQualityValidator.splitIntoParagraphs(longParagraphCorpus)
        assertEquals(1, longParas.size)
        val longReadability = TextQualityValidator.computeReadabilityLabel(longParagraphCorpus)
        assertTrue(longReadability.contains("University") || longReadability.contains("Dense"))
    }

    @Test
    fun `corpus 3 and 4 academic essay and scientific writing preserve citations and statistics`() {
        val academicRewrite =
            "Universities are embedding formative feedback software into undergraduate composition courses (Martinez & Patel, 2022). Still, relying blindly on opaque automated metrics can weaken student voice unless paired with rhetorical coaching (Okafor, 2023). Blended teaching practices therefore remain vital for cultivating independent scholarly judgment."

        val academicQa = TextQualityValidator.evaluateLocalQuality(
            original = academicEssayCorpus,
            rewritten = academicRewrite,
            toolType = WritingToolType.ACADEMIC
        )
        assertTrue(academicQa.citationsPreserved)
        assertTrue(academicQa.passed)
        assertTrue(academicQa.semanticSimilarityScore >= 68)

        val scientificRewrite =
            "Annealing the polymer films at 120 °C over 45 min raised the tensile modulus by 32.5% compared with untreated controls (p < 0.001). Triplicate AFM scans also recorded a drop in surface roughness from 18.4 nm down to 6.2 nm."

        val sciQa = TextQualityValidator.evaluateLocalQuality(
            original = scientificCorpus,
            rewritten = scientificRewrite,
            toolType = WritingToolType.HUMANIZER
        )
        assertTrue(sciQa.numbersAndUnitsPreserved)
        assertTrue(sciQa.technicalTermsPreserved)
        assertTrue(sciQa.passed)
    }

    @Test
    fun `corpus 5 biomedical engineering detects preserved vs dropped domain parameters`() {
        val citations = TextQualityValidator.extractCitations(biomedicalCorpus)
        val numbers = TextQualityValidator.extractNumbersAndUnits(biomedicalCorpus)
        val terms = TextQualityValidator.extractTechnicalTerms(biomedicalCorpus)

        assertTrue(citations.any { it.contains("Zhang et al., 2023") })
        assertTrue(numbers.any { it.contains("250") } && numbers.any { it.contains("37") } && numbers.any { it.contains("15") })
        assertTrue(terms.any { it.equals("pcl-chitosan", ignoreCase = true) } || terms.any { it.contains("biocompatible") || it.contains("scaffold") })

        val faithfulRewrite =
            "Under 50 kHz cyclic mechanical loading at 37 °C, electrospun PCL-chitosan scaffolds with a 250 µm pore diameter supported over 94% mesenchymal stem cell viability across 14 days (Zhang et al., 2023). Hydrogel glucose transport stayed steady at 15 mg/dL with no cytotoxic breakdown."
        val passReport = TextQualityValidator.evaluateLocalQuality(
            original = biomedicalCorpus,
            rewritten = faithfulRewrite,
            toolType = WritingToolType.PARAPHRASER
        )
        assertTrue(passReport.passed)
        assertTrue(passReport.citationsPreserved)
        assertTrue(passReport.numbersAndUnitsPreserved)

        // Now drop the citation and alter critical units
        val brokenRewrite =
            "Polymer scaffolds kept stem cells alive for two weeks without breaking down in culture."
        val failReport = TextQualityValidator.evaluateLocalQuality(
            original = biomedicalCorpus,
            rewritten = brokenRewrite,
            toolType = WritingToolType.PARAPHRASER
        )
        assertFalse(failReport.passed)
        assertFalse(failReport.citationsPreserved)
        assertFalse(failReport.numbersAndUnitsPreserved)
        assertTrue(failReport.missingInformation.isNotEmpty())
    }

    @Test
    fun `corpus 6 bioinformatics preserves DOI, bracket citation, FDR threshold, and DESeq2 acronym`() {
        val citations = TextQualityValidator.extractCitations(bioinformaticsCorpus)
        assertTrue(citations.contains("[12]"))
        assertTrue(citations.any { it.contains("10.1093/bioinformatics/btz123") })

        val preservedRewrite =
            "Using DESeq2 on single-cell scRNA-seq datasets revealed 412 elevated transcripts at FDR < 0.01 [12]. Follow-up checks against TCGA bulk RNA-seq profiles confirmed pathway enrichment under the 10.1093/bioinformatics/btz123 normalization protocol."
        val qa = TextQualityValidator.evaluateLocalQuality(
            original = bioinformaticsCorpus,
            rewritten = preservedRewrite,
            toolType = WritingToolType.ACADEMIC
        )
        assertTrue(qa.citationsPreserved)
        assertTrue(qa.numbersAndUnitsPreserved)
        assertTrue(qa.technicalTermsPreserved)
        assertTrue(qa.passed)
    }

    @Test
    fun `corpus 7 poorly written text supports interactive grammar accept and reject transitions`() {
        val issue1 = GrammarIssue(
            id = "g1",
            originalSnippet = "results was",
            correctedSnippet = "results were",
            category = "GRAMMAR",
            explanation = "Plural subject requires plural verb.",
            status = GrammarSuggestionStatus.ACCEPTED
        )
        val issue2 = GrammarIssue(
            id = "g2",
            originalSnippet = "therefor we needs",
            correctedSnippet = "therefore we need",
            category = "SPELLING",
            explanation = "Fix spelling of 'therefore' and verb agreement.",
            status = GrammarSuggestionStatus.ACCEPTED
        )

        var text = poorlyWrittenCorpus
        text = TextQualityValidator.applyOrRevertGrammarIssue(text, issue1, accept = true)
        text = TextQualityValidator.applyOrRevertGrammarIssue(text, issue2, accept = true)
        assertTrue(text.contains("results were"))
        assertTrue(text.contains("therefore we need"))

        // Reject issue 2 individually
        text = TextQualityValidator.applyOrRevertGrammarIssue(text, issue2, accept = false)
        assertTrue(text.contains("results were"))
        assertTrue(text.contains("therefor we needs"))
    }

    @Test
    fun `corpus 8 repetitive text detects formulaic AI cliches and repeated n-grams`() {
        val repeats = TextQualityValidator.findRepeatedExpressions(repetitiveCorpus)
        assertTrue(repeats.any { it.contains("fast-paced") || it.contains("crucial role") })

        val stylometry = TextQualityValidator.analyzeStylometryLocal(repetitiveCorpus)
        assertTrue(stylometry.aiLikelihoodScore >= 40)
        assertTrue(stylometry.remainingSignals.isNotEmpty())
    }

    @Test
    fun `corpus 9 citations and numerical results detects unsupported claims and computes word diff`() {
        val rewrittenWithUnsupportedClaim =
            "In a randomized cohort (n = 180), systolic pressure fell by 12.4 mmHg over 8 weeks (p = 0.004), as shown by Alvarez & Kim (2024) and replicated in [7, 8]."

        val cleanQa = TextQualityValidator.evaluateLocalQuality(
            original = citationAndDataCorpus,
            rewritten = rewrittenWithUnsupportedClaim,
            toolType = WritingToolType.HUMANIZER
        )
        assertTrue(cleanQa.passed)

        val qaWithHallucination = TextQualityValidator.evaluateLocalQuality(
            original = citationAndDataCorpus,
            rewritten = rewrittenWithUnsupportedClaim,
            toolType = WritingToolType.HUMANIZER,
            aiUnsupportedClaims = listOf("Added claim about FDA approval not present in source")
        )
        assertFalse(qaWithHallucination.passed)
        assertEquals(1, qaWithHallucination.unsupportedClaims.size)

        val diff = TextQualityValidator.computeWordDiff(
            "The old matrix stiffness was uniform across trials.",
            "The matrix stiffness remained uniform across experimental trials."
        )
        assertTrue(diff.any { it.operation == DiffOperation.REMOVED && it.text.contains("old") })
        assertTrue(diff.any { it.operation == DiffOperation.MODIFIED && it.text == "was" && it.replacementText == "remained" })
        assertTrue(diff.any { it.operation == DiffOperation.ADDED && it.text.contains("experimental") })
        assertTrue(diff.any { it.operation == DiffOperation.EQUAL && it.text.contains("stiffness") })
    }

    @Test
    fun `identical input and output yields zero percent changed and 100 percent semantic similarity`() {
        val sample =
            "Dr. Elena Rostova at Johns Hopkins University measured 14.2 mg/dL across 120 trials (Rostova et al., 2024)."
        val change = TextQualityValidator.computeTextChangeMetrics(sample, sample)
        assertEquals(0, change.textChangedPercent)
        assertEquals(0, change.addedTokens)
        assertEquals(0, change.removedTokens)
        assertEquals(0, change.modifiedTokens)

        val qa = TextQualityValidator.evaluateLocalQuality(
            original = sample,
            rewritten = sample,
            toolType = WritingToolType.PARAPHRASER
        )
        assertEquals(100, qa.semanticSimilarityScore)
        assertEquals(0, qa.textChangedPercent)
        assertTrue(qa.citationsPreserved)
        assertTrue(qa.numbersAndUnitsPreserved)
        assertTrue(qa.namesPreserved)
        assertTrue(qa.passed)
        assertTrue(qa.meaningDriftWarning == null)
    }

    @Test
    fun `unrelated output produces genuinely low similarity without fake floor and triggers drift warning`() {
        val unrelated = "Fresh sourdough bread bakes well at high oven steam during crisp autumn mornings."
        val qa = TextQualityValidator.evaluateLocalQuality(
            original = biomedicalCorpus,
            rewritten = unrelated,
            toolType = WritingToolType.HUMANIZER
        )
        assertTrue("Expected < 25% similarity for unrelated text, got ${qa.semanticSimilarityScore}", qa.semanticSimilarityScore < 25)
        assertFalse(qa.passed)
        assertTrue(qa.meaningDriftWarning != null)
        assertTrue(qa.textChangedPercent >= 80)
    }

    @Test
    fun `token levenshtein change percentage and proper name verification detect exact omissions`() {
        val orig = "Dr. Elena Rostova at Stanford Lab reduced error rates by 18.5% across 40 trials."
        val renamed = "An unnamed researcher reduced error rates by 18.5% across 40 trials."
        val qa = TextQualityValidator.evaluateLocalQuality(
            original = orig,
            rewritten = renamed,
            toolType = WritingToolType.HUMANIZER
        )
        assertFalse(qa.namesPreserved)
        assertFalse(qa.passed)
        assertTrue(qa.missingInformation.any { it.contains("Rostova") || it.contains("Stanford") })
        assertTrue(qa.meaningDriftWarning != null)

        // Exact token Levenshtein: 4 words, 1 substituted -> 25%
        val exactMetrics = TextQualityValidator.computeTextChangeMetrics(
            "alpha beta gamma delta",
            "alpha omega gamma delta"
        )
        assertEquals(25, exactMetrics.textChangedPercent)
        assertEquals(1, exactMetrics.modifiedTokens)
        assertEquals(0, exactMetrics.addedTokens)
        assertEquals(0, exactMetrics.removedTokens)
    }

    @Test
    fun `general writing benchmark measures authentic transformation and preserves meaning`() {
        val generalInput =
            "Remote engineering teams often struggle with fragmented documentation across multiple chat channels. Establishing a single searchable handbook reduces onboarding delays and helps new hires solve common setup problems independently."
        val generalRewrite =
            "Distributed software teams frequently run into scattered documentation spread across chat threads. Maintaining one searchable team handbook shortens onboarding time and lets new engineers resolve routine setup issues on their own."

        val qa = TextQualityValidator.evaluateLocalQuality(
            original = generalInput,
            rewritten = generalRewrite,
            toolType = WritingToolType.HUMANIZER
        )
        assertTrue(qa.textChangedPercent in 30..90)
        assertTrue(qa.semanticSimilarityScore >= 62)
        assertTrue(qa.passed)
        assertTrue(qa.meaningDriftWarning == null)
    }
}

