package com.bioprism.tab

import com.bioprism.tab.model.*
import com.bioprism.tab.stats.BioStatsEngine
import com.bioprism.tab.stats.MathSpecialFunctions
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class BioStatsEngineTest {

    @Test
    fun specialFunctionsMatchKnownReferenceValues() {
        // Known SciPy reference values
        assertEquals(0.02328, MathSpecialFunctions.tTwoTailedP(2.54, 14.3), 1e-4)
        assertEquals(0.01583, MathSpecialFunctions.fUpperP(4.21, 3.0, 24.0), 1e-4)
        assertEquals(0.02016, MathSpecialFunctions.chiSquareUpperP(9.82, 3.0), 1e-4)
    }

    @Test
    fun qpcrTwoGroupWelchAndStudentSignificant() {
        val report = BioStatsEngine.analyze(SampleDatasets.qpcrTwoGroup)
        assertTrue("Expected highly significant p < 0.0001", report.primaryPValue < 0.0001)
        assertEquals("****", report.primaryStars)
    }

    @Test
    fun anovaFourGroupDetectsDoseResponseSignificance() {
        val report = BioStatsEngine.analyze(SampleDatasets.anovaFourGroup)
        assertTrue("Expected ANOVA p < 0.0001", report.primaryPValue < 0.0001)
        assertTrue("Expected 6 pairwise comparisons", report.pairwiseComparisons.size == 6)
        assertTrue(report.pairwiseComparisons.any { it.groupAName == "Vehicle" && it.groupBName.startsWith("High") && it.adjustedP < 0.0001 })
    }

    @Test
    fun fourPlDoseResponseFitsIc50Accurately() {
        val report = BioStatsEngine.analyze(SampleDatasets.doseResponseIc50)
        assertEquals(StatTestChoice.FOUR_PL_DOSE_RESPONSE, report.appliedTest)
        val fit = report.fourPlFit
        assertNotNull(fit)
        // True LogIC50 of sample dataset is around -6.0 (1 uM)
        assertTrue("Expected R2 > 0.98, got ${fit!!.rSquared}", fit.rSquared > 0.98)
        assertTrue("Expected LogIC50 near -6.0, got ${fit.logEc50}", abs(fit.logEc50 - (-6.0)) < 0.25)
    }

    @Test
    fun kaplanMeierLogRankDetectsSurvivalBenefit() {
        val report = BioStatsEngine.analyze(SampleDatasets.mouseSurvivalKm)
        assertNotNull(report.survivalResult)
        assertTrue("Expected survival benefit p < 0.01, got ${report.primaryPValue}", report.primaryPValue < 0.01)
    }

    @Test
    fun fisherExactTest2x2TableMatchesReference() {
        // Table: [[4, 16], [15, 5]] -> two-sided Fisher exact p = 0.001219
        val report = BioStatsEngine.analyze(SampleDatasets.contingencyResponder)
        val res = report.contingencyResult
        assertNotNull(res)
        assertEquals(0.00123, res!!.fisherExactP, 1e-4)
        assertEquals(12.0, res.oddsRatio, 1e-2)
    }
}
