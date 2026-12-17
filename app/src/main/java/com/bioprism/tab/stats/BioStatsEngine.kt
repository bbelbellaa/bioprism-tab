package com.bioprism.tab.stats

import com.bioprism.tab.model.*
import kotlin.math.*

enum class CheckStatus { PASS, CAUTION, FAIL, INFO }

data class AssumptionCheckItem(
    val title: String,
    val status: CheckStatus,
    val plainExplanation: String,
    val technicalDetail: String
)

data class DescriptiveStats(
    val groupName: String,
    val n: Int,
    val mean: Double,
    val sd: Double,
    val sem: Double,
    val median: Double,
    val q1: Double,
    val q3: Double,
    val iqr: Double,
    val min: Double,
    val max: Double,
    val ci95Low: Double,
    val ci95High: Double,
    val cvPercent: Double,
    val normalityP: Double?,
    val isNormal: Boolean,
    val iqrOutliers: List<Double>
)

data class PairwiseResult(
    val groupAIndex: Int,
    val groupBIndex: Int,
    val groupAName: String,
    val groupBName: String,
    val diffOrStat: Double,
    val rawP: Double,
    val adjustedP: Double,
    val stars: String
)

data class LinearFitResult(
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val pearsonR: Double,
    val spearmanRho: Double,
    val pValue: Double,
    val nPoints: Int,
    val curvePoints: List<Pair<Double, Double>>
) {
    fun predictY(x: Double): Double = slope * x + intercept
    fun interpolateX(y: Double): Double = if (abs(slope) > 1e-12) (y - intercept) / slope else Double.NaN
}

data class FourPlFitResult(
    val bottom: Double,
    val top: Double,
    val logEc50: Double,
    val ec50: Double,
    val hillSlope: Double,
    val rSquared: Double,
    val sse: Double,
    val isInhibition: Boolean,
    val nPoints: Int,
    val curvePoints: List<Pair<Double, Double>>
) {
    fun predictY(x: Double): Double {
        val expo = ((logEc50 - x) * hillSlope).coerceIn(-40.0, 40.0)
        return bottom + (top - bottom) / (1.0 + 10.0.pow(expo))
    }

    fun interpolateXFromY(y: Double): Double {
        val low = min(bottom, top)
        val high = max(bottom, top)
        if (y <= low || y >= high || abs(hillSlope) < 1e-9) return Double.NaN
        val ratio = (top - bottom) / (y - bottom) - 1.0
        if (ratio <= 0.0) return Double.NaN
        return logEc50 - log10(ratio) / hillSlope
    }
}

data class SurvivalCurvePoint(
    val time: Double,
    val survivalPct: Double,
    val isCensored: Boolean,
    val atRisk: Int
)

data class SurvivalAnalysisResult(
    val groupNames: List<String>,
    val curves: List<List<SurvivalCurvePoint>>,
    val medianSurvival: List<Double?>,
    val logRankChi2: Double,
    val logRankP: Double,
    val hazardRatio: Double?
)

data class ContingencyResult(
    val fisherExactP: Double,
    val chiSquare: Double,
    val chiSquareP: Double,
    val oddsRatio: Double,
    val orCi95Low: Double,
    val orCi95High: Double,
    val relativeRisk: Double,
    val row1RatePct: Double,
    val row2RatePct: Double
)

data class FullAnalysisReport(
    val recommendedTest: StatTestChoice,
    val appliedTest: StatTestChoice,
    val recommendationReason: String,
    val assumptionChecks: List<AssumptionCheckItem>,
    val descriptives: List<DescriptiveStats>,
    val primaryStatName: String,
    val primaryStatValue: Double,
    val primaryPValue: Double,
    val primaryStars: String,
    val secondaryMetrics: List<Pair<String, String>>,
    val pairwiseComparisons: List<PairwiseResult>,
    val linearFit: LinearFitResult? = null,
    val fourPlFit: FourPlFitResult? = null,
    val survivalResult: SurvivalAnalysisResult? = null,
    val contingencyResult: ContingencyResult? = null,
    val plainEnglishVerdict: String,
    val biologicalTakeaway: String,
    val methodsParagraph: String
)

object BioStatsEngine {

    fun analyze(project: BioProject): FullAnalysisReport {
        return when (project.experimentType) {
            ExperimentType.TWO_GROUP -> analyzeTwoGroup(project)
            ExperimentType.MULTI_GROUP -> analyzeMultiGroup(project)
            ExperimentType.XY_CURVE -> analyzeXyCurve(project)
            ExperimentType.SURVIVAL -> analyzeSurvival(project)
            ExperimentType.CONTINGENCY -> analyzeContingency(project)
        }
    }

    // ------------------------------------------------------------------
    // DESCRIPTIVE STATISTICS & NORMALITY (Anderson-Darling + Stephens)
    // ------------------------------------------------------------------

    fun computeDescriptives(name: String, rawValues: List<Double>): DescriptiveStats {
        val sorted = rawValues.filter { !it.isNaN() && !it.isInfinite() }.sorted()
        val n = sorted.size
        if (n == 0) {
            return DescriptiveStats(name, 0, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, null, true, emptyList())
        }
        val mean = sorted.sum() / n
        val variance = if (n > 1) sorted.sumOf { (it - mean) * (it - mean) } / (n - 1) else 0.0
        val sd = sqrt(variance)
        val sem = if (n > 0) sd / sqrt(n.toDouble()) else Double.NaN
        val median = percentile(sorted, 50.0)
        val q1 = percentile(sorted, 25.0)
        val q3 = percentile(sorted, 75.0)
        val iqr = q3 - q1
        val tCrit = if (n > 1) MathSpecialFunctions.tCriticalUpper(0.025, (n - 1).toDouble()) else 0.0
        val ciLow = mean - tCrit * sem
        val ciHigh = mean + tCrit * sem
        val cv = if (abs(mean) > 1e-12) (sd / abs(mean)) * 100.0 else Double.NaN

        val normP = if (n >= 5) andersonDarlingNormalityP(sorted, mean, sd) else null
        val isNormal = normP == null || normP >= 0.05

        val lowerFence = q1 - 1.5 * iqr
        val upperFence = q3 + 1.5 * iqr
        val outliers = if (n >= 5 && iqr > 0.0) sorted.filter { it < lowerFence || it > upperFence } else emptyList()

        return DescriptiveStats(
            groupName = name,
            n = n,
            mean = mean,
            sd = sd,
            sem = sem,
            median = median,
            q1 = q1,
            q3 = q3,
            iqr = iqr,
            min = sorted.first(),
            max = sorted.last(),
            ci95Low = ciLow,
            ci95High = ciHigh,
            cvPercent = cv,
            normalityP = normP,
            isNormal = isNormal,
            iqrOutliers = outliers
        )
    }

    fun percentile(sorted: List<Double>, pct: Double): Double {
        if (sorted.isEmpty()) return Double.NaN
        if (sorted.size == 1) return sorted[0]
        val pos = (pct / 100.0) * (sorted.size - 1)
        val lower = floor(pos).toInt().coerceIn(0, sorted.lastIndex)
        val upper = ceil(pos).toInt().coerceIn(0, sorted.lastIndex)
        val frac = pos - lower
        return sorted[lower] + frac * (sorted[upper] - sorted[lower])
    }

    /** Anderson-Darling normality test with Stephens' (1986) finite-sample p-value. */
    fun andersonDarlingNormalityP(sorted: List<Double>, mean: Double, sd: Double): Double {
        val n = sorted.size
        if (n < 5 || sd <= 1e-15) return 1.0
        var sum = 0.0
        for (i in 0 until n) {
            val z1 = (sorted[i] - mean) / sd
            val z2 = (sorted[n - 1 - i] - mean) / sd
            val c1 = MathSpecialFunctions.normalCdf(z1).coerceIn(1e-15, 1.0 - 1e-15)
            val c2 = MathSpecialFunctions.normalCdf(z2).coerceIn(1e-15, 1.0 - 1e-15)
            sum += (2 * (i + 1) - 1) * (ln(c1) + ln(1.0 - c2))
        }
        val a2 = -n - sum / n
        val a2Star = a2 * (1.0 + 0.75 / n + 2.25 / (n * n))
        val p = when {
            a2Star >= 0.6 -> exp(1.2937 - 5.709 * a2Star + 0.0186 * a2Star * a2Star)
            a2Star >= 0.34 -> exp(0.9177 - 4.279 * a2Star - 1.38 * a2Star * a2Star)
            a2Star >= 0.2 -> 1.0 - exp(-8.318 + 42.796 * a2Star - 59.938 * a2Star * a2Star)
            else -> 1.0 - exp(-13.436 + 101.14 * a2Star - 223.73 * a2Star * a2Star)
        }
        return p.coerceIn(0.0, 1.0)
    }

    /** Brown-Forsythe (median-centered Levene) test for equal variances across 2+ groups. */
    fun brownForsytheVarianceP(groups: List<List<Double>>): Pair<Double, Double> {
        val valid = groups.filter { it.size >= 2 }
        if (valid.size < 2) return 0.0 to 1.0
        val zGroups = valid.map { g ->
            val med = percentile(g.sorted(), 50.0)
            g.map { abs(it - med) }
        }
        val anova = ordinaryAnovaRaw(zGroups)
        return anova.first to anova.second
    }

    // ------------------------------------------------------------------
    // 1. TWO-GROUP COMPARISON
    // ------------------------------------------------------------------

    private fun analyzeTwoGroup(project: BioProject): FullAnalysisReport {
        val cols = project.columns.take(2)
        if (cols.size < 2) return insufficientDataReport(project, "Please provide 2 groups with at least 2 numeric values each.")

        val g1Raw = cols[0].values.filterNotNull()
        val g2Raw = cols[1].values.filterNotNull()
        val desc1 = computeDescriptives(cols[0].name, g1Raw)
        val desc2 = computeDescriptives(cols[1].name, g2Raw)
        val descriptives = listOf(desc1, desc2)

        if (g1Raw.size < 2 || g2Raw.size < 2) {
            return insufficientDataReport(project, "Each group needs at least 2 numeric replicates to compute variability and p-values.")
        }

        // Build paired list if paired
        val pairedPairs = if (project.isPaired) {
            val maxLen = min(cols[0].values.size, cols[1].values.size)
            (0 until maxLen).mapNotNull { idx ->
                val a = cols[0].values[idx]
                val b = cols[1].values[idx]
                if (a != null && b != null) a to b else null
            }
        } else emptyList()

        // Assumption checks
        val checks = mutableListOf<AssumptionCheckItem>()
        val minN = min(g1Raw.size, g2Raw.size)
        val allNormal = desc1.isNormal && desc2.isNormal
        val anyOutliers = desc1.iqrOutliers.isNotEmpty() || desc2.iqrOutliers.isNotEmpty()

        if (minN < 5) {
            checks += AssumptionCheckItem(
                title = "Small Sample Size (N = $minN)",
                status = CheckStatus.CAUTION,
                plainExplanation = "With fewer than 5 replicates per group, normality tests have low power. Check individual dots on the graph for obvious skew or outliers.",
                technicalDetail = "N1 = ${g1Raw.size}, N2 = ${g2Raw.size}. Anderson-Darling requires N >= 5."
            )
        } else {
            checks += AssumptionCheckItem(
                title = "Normality (Bell-Curve Check)",
                status = if (allNormal) CheckStatus.PASS else CheckStatus.FAIL,
                plainExplanation = if (allNormal) {
                    "Both groups look reasonably bell-shaped — parametric tests (t-tests) are appropriate."
                } else {
                    "At least one group deviates from a normal bell curve — a nonparametric rank test (Mann-Whitney / Wilcoxon) is safer."
                },
                technicalDetail = "${desc1.groupName}: AD ${MathSpecialFunctions.formatPValue(desc1.normalityP ?: 1.0)} | ${desc2.groupName}: AD ${MathSpecialFunctions.formatPValue(desc2.normalityP ?: 1.0)}"
            )
        }

        val (varF, varP) = brownForsytheVarianceP(listOf(g1Raw, g2Raw))
        val equalVariances = varP >= 0.05
        if (!project.isPaired) {
            checks += AssumptionCheckItem(
                title = "Equal Spread (Variance Check)",
                status = if (equalVariances) CheckStatus.PASS else CheckStatus.CAUTION,
                plainExplanation = if (equalVariances) {
                    "Both groups have comparable spread (SD = ${fmt(desc1.sd)} vs ${fmt(desc2.sd)})."
                } else {
                    "Spread differs notably between groups — Welch's t-test handles unequal variances without losing reliability."
                },
                technicalDetail = "Brown-Forsythe F = ${fmt(varF)}, ${MathSpecialFunctions.formatPValue(varP)}"
            )
        } else {
            checks += AssumptionCheckItem(
                title = "Paired / Matched Design Active",
                status = CheckStatus.INFO,
                plainExplanation = "Each row links the same biological subject (e.g., before vs. after). Using a paired test removes between-subject baseline noise.",
                technicalDetail = "Matched pairs analyzed: ${pairedPairs.size}"
            )
        }

        if (anyOutliers) {
            val outText = buildString {
                if (desc1.iqrOutliers.isNotEmpty()) append("${desc1.groupName}: ${desc1.iqrOutliers.joinToString { fmt(it) }}. ")
                if (desc2.iqrOutliers.isNotEmpty()) append("${desc2.groupName}: ${desc2.iqrOutliers.joinToString { fmt(it) }}.")
            }
            checks += AssumptionCheckItem(
                title = "Potential Outliers Detected",
                status = CheckStatus.CAUTION,
                plainExplanation = "One or more points lie far outside the typical range (1.5x IQR). Verify they are not pipetting/entry errors, or consider a nonparametric test.",
                technicalDetail = outText
            )
        }

        // Smart Recommendation
        val (recommended, recReason) = when {
            project.isPaired && pairedPairs.size >= 3 -> {
                val diffs = pairedPairs.map { it.second - it.first }
                val diffDesc = computeDescriptives("Differences", diffs)
                if (diffDesc.isNormal && diffDesc.iqrOutliers.isEmpty()) {
                    StatTestChoice.PAIRED_T to "Data are paired/matched and the paired differences appear normally distributed → Paired t-test gives maximum statistical power."
                } else {
                    StatTestChoice.WILCOXON to "Data are paired/matched, but differences show skewness or outliers → Wilcoxon Signed-Rank test is safer."
                }
            }
            !allNormal || anyOutliers -> {
                StatTestChoice.MANN_WHITNEY to "Data show skewness or potential outliers → Mann-Whitney U test compares ranks reliably without assuming a normal distribution."
            }
            !equalVariances -> {
                StatTestChoice.WELCH_T to "Groups appear normal, but their spreads (SDs) differ → Welch's t-test is recommended because it does not require equal variances."
            }
            else -> {
                StatTestChoice.WELCH_T to "Groups look normal with similar spread. Modern biostatistics (and Prism) favors Welch's t-test as a safe default (or Student's t-test if equal variance is known)."
            }
        }

        val chosen = if (project.selectedTest == StatTestChoice.AUTO_RECOMMENDED ||
            project.selectedTest !in listOf(StatTestChoice.STUDENT_T, StatTestChoice.WELCH_T, StatTestChoice.PAIRED_T, StatTestChoice.MANN_WHITNEY, StatTestChoice.WILCOXON)
        ) recommended else project.selectedTest

        // Execute chosen test
        val meanDiff = desc2.mean - desc1.mean
        val pooledSd = sqrt(((g1Raw.size - 1) * desc1.sd * desc1.sd + (g2Raw.size - 1) * desc2.sd * desc2.sd) / (g1Raw.size + g2Raw.size - 2.0).coerceAtLeast(1.0))
        val cohensD = if (pooledSd > 1e-12) meanDiff / pooledSd else 0.0
        val foldChange = if (abs(desc1.mean) > 1e-12) desc2.mean / desc1.mean else Double.NaN

        var statName = "t"
        var statVal = 0.0
        var pVal = 1.0
        val secondary = mutableListOf<Pair<String, String>>()

        when (chosen) {
            StatTestChoice.STUDENT_T -> {
                val df = (g1Raw.size + g2Raw.size - 2).toDouble()
                val se = pooledSd * sqrt(1.0 / g1Raw.size + 1.0 / g2Raw.size)
                statVal = if (se > 1e-15) meanDiff / se else 0.0
                pVal = MathSpecialFunctions.tTwoTailedP(statVal, df)
                val tCrit = MathSpecialFunctions.tCriticalUpper(project.alpha / 2.0, df)
                secondary += "Degrees of Freedom (df)" to fmt(df, 1)
                secondary += "Difference of Means" to "${fmt(meanDiff)} (95% CI: ${fmt(meanDiff - tCrit * se)} to ${fmt(meanDiff + tCrit * se)})"
                secondary += "Effect Size (Cohen's d)" to "${fmt(cohensD)} (${interpretCohensD(cohensD)})"
                if (!foldChange.isNaN()) secondary += "Fold Change (${desc2.groupName}/${desc1.groupName})" to "${fmt(foldChange)}x"
            }
            StatTestChoice.WELCH_T -> {
                val v1 = desc1.sd * desc1.sd / g1Raw.size
                val v2 = desc2.sd * desc2.sd / g2Raw.size
                val se = sqrt(v1 + v2)
                val df = if (v1 + v2 > 1e-18) ((v1 + v2) * (v1 + v2)) / ((v1 * v1) / (g1Raw.size - 1) + (v2 * v2) / (g2Raw.size - 1)) else 1.0
                statName = "Welch's t"
                statVal = if (se > 1e-15) meanDiff / se else 0.0
                pVal = MathSpecialFunctions.tTwoTailedP(statVal, df)
                val tCrit = MathSpecialFunctions.tCriticalUpper(project.alpha / 2.0, df)
                secondary += "Welch df" to fmt(df, 2)
                secondary += "Difference of Means" to "${fmt(meanDiff)} (95% CI: ${fmt(meanDiff - tCrit * se)} to ${fmt(meanDiff + tCrit * se)})"
                secondary += "Effect Size (Cohen's d)" to "${fmt(cohensD)} (${interpretCohensD(cohensD)})"
                if (!foldChange.isNaN()) secondary += "Fold Change (${desc2.groupName}/${desc1.groupName})" to "${fmt(foldChange)}x"
            }
            StatTestChoice.PAIRED_T -> {
                val pairs = if (pairedPairs.isNotEmpty()) pairedPairs else g1Raw.zip(g2Raw)
                val diffs = pairs.map { it.second - it.first }
                val dDesc = computeDescriptives("Diff", diffs)
                val df = (diffs.size - 1).coerceAtLeast(1).toDouble()
                statName = "Paired t"
                statVal = if (dDesc.sem > 1e-15) dDesc.mean / dDesc.sem else 0.0
                pVal = MathSpecialFunctions.tTwoTailedP(statVal, df)
                secondary += "Matched Pairs (N)" to "${diffs.size}"
                secondary += "Mean Paired Change" to "${fmt(dDesc.mean)} ± ${fmt(dDesc.sd)} (SD)"
                secondary += "95% CI of Change" to "${fmt(dDesc.ci95Low)} to ${fmt(dDesc.ci95High)}"
            }
            StatTestChoice.MANN_WHITNEY -> {
                val (uStat, zStat, mwP) = mannWhitneyU(g1Raw, g2Raw)
                statName = "Mann-Whitney U"
                statVal = uStat
                pVal = mwP
                secondary += "Median Difference" to "${fmt(desc2.median - desc1.median)} (${fmt(desc1.median)} vs ${fmt(desc2.median)})"
                secondary += "Standardized Z" to fmt(zStat, 3)
                secondary += "Rank-Biserial Correlation" to fmt(1.0 - (2.0 * uStat) / (g1Raw.size * g2Raw.size), 3)
            }
            StatTestChoice.WILCOXON -> {
                val pairs = if (pairedPairs.isNotEmpty()) pairedPairs else g1Raw.zip(g2Raw)
                val (wStat, wP) = wilcoxonSignedRank(pairs)
                statName = "Wilcoxon W"
                statVal = wStat
                pVal = wP
                secondary += "Matched Pairs (N)" to "${pairs.size}"
                secondary += "Median Difference" to fmt(desc2.median - desc1.median)
            }
            else -> {}
        }

        val stars = MathSpecialFunctions.pToStars(pVal)
        val sig = pVal < project.alpha
        val direction = if (desc2.mean > desc1.mean) "higher" else "lower"
        val verdict = if (sig) {
            "Statistically Significant Difference ($stars, ${MathSpecialFunctions.formatPValue(pVal)})"
        } else {
            "No Statistically Significant Difference (ns, ${MathSpecialFunctions.formatPValue(pVal)})"
        }
        val takeaway = if (sig) {
            "${desc2.groupName} (mean ${fmt(desc2.mean)} ± ${fmt(desc2.sd)}) was significantly $direction than ${desc1.groupName} (mean ${fmt(desc1.mean)} ± ${fmt(desc1.sd)}) using ${chosen.label} (${MathSpecialFunctions.formatPValue(pVal)})."
        } else {
            "There is not enough evidence to conclude a difference between ${desc1.groupName} (mean ${fmt(desc1.mean)} ± ${fmt(desc1.sd)}) and ${desc2.groupName} (mean ${fmt(desc2.mean)} ± ${fmt(desc2.sd)}) using ${chosen.label} (${MathSpecialFunctions.formatPValue(pVal)})."
        }
        val methods = "Data are presented as ${project.graphConfig.errorBarType.label} (n = ${desc1.n}–${desc2.n} per group). " +
            "Normality was assessed via the Anderson-Darling test and variance homogeneity via the Brown-Forsythe test. " +
            "Group comparisons were performed using a two-tailed ${chosen.label} (α = ${project.alpha}). " +
            "Statistical significance was defined as p < ${project.alpha} (*p < 0.05, **p < 0.01, ***p < 0.001, ****p < 0.0001)."

        val pairwise = listOf(
            PairwiseResult(0, 1, desc1.groupName, desc2.groupName, meanDiff, pVal, pVal, stars)
        )

        return FullAnalysisReport(
            recommendedTest = recommended,
            appliedTest = chosen,
            recommendationReason = recReason,
            assumptionChecks = checks,
            descriptives = descriptives,
            primaryStatName = statName,
            primaryStatValue = statVal,
            primaryPValue = pVal,
            primaryStars = stars,
            secondaryMetrics = secondary,
            pairwiseComparisons = pairwise,
            plainEnglishVerdict = verdict,
            biologicalTakeaway = takeaway,
            methodsParagraph = methods
        )
    }

    // ------------------------------------------------------------------
    // 2. MULTI-GROUP (3+ GROUPS: ONE-WAY ANOVA / WELCH ANOVA / KRUSKAL-WALLIS)
    // ------------------------------------------------------------------

    private fun analyzeMultiGroup(project: BioProject): FullAnalysisReport {
        val validCols = project.columns.filter { it.values.filterNotNull().size >= 2 }
        if (validCols.size < 2) {
            return insufficientDataReport(project, "Please enter at least 2–3 groups with 2+ numeric replicates per group.")
        }
        val groupArrays = validCols.map { it.values.filterNotNull() }
        val descriptives = validCols.mapIndexed { idx, col -> computeDescriptives(col.name, groupArrays[idx]) }

        val allNormal = descriptives.all { it.isNormal }
        val anyOutliers = descriptives.any { it.iqrOutliers.isNotEmpty() }
        val (bfF, bfP) = brownForsytheVarianceP(groupArrays)
        val equalVars = bfP >= 0.05

        val checks = listOf(
            AssumptionCheckItem(
                title = "Normality Across ${validCols.size} Groups",
                status = if (allNormal) CheckStatus.PASS else CheckStatus.FAIL,
                plainExplanation = if (allNormal) "All groups are consistent with a normal bell-shaped distribution." else "At least one group appears skewed — Kruskal-Wallis nonparametric test is recommended.",
                technicalDetail = descriptives.joinToString(" | ") { "${it.groupName}: ${it.normalityP?.let { p -> MathSpecialFunctions.formatPValue(p) } ?: "N<5"}" }
            ),
            AssumptionCheckItem(
                title = "Equal Variance Across Groups",
                status = if (equalVars) CheckStatus.PASS else CheckStatus.CAUTION,
                plainExplanation = if (equalVars) "Group spreads are comparable — standard One-Way ANOVA is valid." else "Group spreads differ significantly — Welch's ANOVA is more accurate than ordinary ANOVA.",
                technicalDetail = "Brown-Forsythe F = ${fmt(bfF)}, ${MathSpecialFunctions.formatPValue(bfP)}"
            ),
            AssumptionCheckItem(
                title = "Multiple Comparisons Protection",
                status = CheckStatus.INFO,
                plainExplanation = "Comparing many pairs at once inflates false positives. BioPrism automatically adjusts all pairwise p-values using Holm-Šídák (parametric) or Holm-Dunn (nonparametric).",
                technicalDetail = "${validCols.size * (validCols.size - 1) / 2} pairwise comparisons corrected at family-wise α = ${project.alpha}"
            )
        )

        val (recommended, recReason) = when {
            !allNormal || anyOutliers -> StatTestChoice.KRUSKAL_WALLIS to "At least one group is non-normal or has outliers → Kruskal-Wallis test with Dunn's multiple comparisons is safest."
            !equalVars -> StatTestChoice.WELCH_ANOVA to "Groups appear normal, but group variances differ → Welch's One-Way ANOVA avoids false positives."
            else -> StatTestChoice.ONE_WAY_ANOVA to "All groups pass normality and equal-variance checks → Ordinary One-Way ANOVA with Holm-Šídák post-hoc pairwise comparisons."
        }

        val chosen = if (project.selectedTest == StatTestChoice.AUTO_RECOMMENDED ||
            project.selectedTest !in listOf(StatTestChoice.ONE_WAY_ANOVA, StatTestChoice.WELCH_ANOVA, StatTestChoice.KRUSKAL_WALLIS)
        ) recommended else project.selectedTest

        val k = groupArrays.size
        val totalN = groupArrays.sumOf { it.size }
        var statName = "F"
        var statVal = 0.0
        var pVal = 1.0
        val secondary = mutableListOf<Pair<String, String>>()
        val rawPairwise = mutableListOf<PairwiseResult>()

        when (chosen) {
            StatTestChoice.ONE_WAY_ANOVA -> {
                val (f, p, ssBetween, ssWithin) = ordinaryAnovaDetailed(groupArrays)
                val df1 = (k - 1).toDouble()
                val df2 = (totalN - k).toDouble()
                val msWithin = if (df2 > 0) ssWithin / df2 else 1e-12
                val etaSq = if (ssBetween + ssWithin > 0) ssBetween / (ssBetween + ssWithin) else 0.0
                statName = "ANOVA F(${df1.toInt()}, ${df2.toInt()})"
                statVal = f
                pVal = p
                secondary += "Effect Size (R² / η²)" to "${fmt(etaSq * 100.0, 1)}% of variance explained"
                secondary += "Total Observations (N)" to "$totalN across $k groups"
                // Post-hoc pairwise using pooled MS_within + Holm-Šídák correction
                for (i in 0 until k) {
                    for (j in i + 1 until k) {
                        val diff = descriptives[j].mean - descriptives[i].mean
                        val se = sqrt(msWithin * (1.0 / groupArrays[i].size + 1.0 / groupArrays[j].size))
                        val tPair = if (se > 1e-15) diff / se else 0.0
                        val rawP = MathSpecialFunctions.tTwoTailedP(tPair, df2)
                        rawPairwise += PairwiseResult(i, j, validCols[i].name, validCols[j].name, diff, rawP, rawP, "ns")
                    }
                }
            }
            StatTestChoice.WELCH_ANOVA -> {
                val (f, df1, df2, p) = welchAnova(groupArrays)
                statName = "Welch W(${fmt(df1, 1)}, ${fmt(df2, 1)})"
                statVal = f
                pVal = p
                secondary += "Total Observations (N)" to "$totalN across $k groups"
                // Games-Howell / Welch pairwise + Holm-Šídák
                for (i in 0 until k) {
                    for (j in i + 1 until k) {
                        val diff = descriptives[j].mean - descriptives[i].mean
                        val vi = descriptives[i].sd * descriptives[i].sd / groupArrays[i].size
                        val vj = descriptives[j].sd * descriptives[j].sd / groupArrays[j].size
                        val se = sqrt(vi + vj)
                        val dfPair = if (vi + vj > 1e-18) ((vi + vj) * (vi + vj)) / ((vi * vi) / (groupArrays[i].size - 1) + (vj * vj) / (groupArrays[j].size - 1)) else 1.0
                        val tPair = if (se > 1e-15) diff / se else 0.0
                        val rawP = MathSpecialFunctions.tTwoTailedP(tPair, dfPair)
                        rawPairwise += PairwiseResult(i, j, validCols[i].name, validCols[j].name, diff, rawP, rawP, "ns")
                    }
                }
            }
            StatTestChoice.KRUSKAL_WALLIS -> {
                val (hStat, kwP, meanRanks, tieFactor) = kruskalWallisDetailed(groupArrays)
                statName = "Kruskal-Wallis H"
                statVal = hStat
                pVal = kwP
                secondary += "Degrees of Freedom" to "${k - 1}"
                secondary += "Total Observations (N)" to "$totalN across $k groups"
                // Dunn's pairwise z-test + Holm correction
                val baseFactor = (totalN * (totalN + 1.0) / 12.0) * tieFactor
                for (i in 0 until k) {
                    for (j in i + 1 until k) {
                        val se = sqrt(baseFactor * (1.0 / groupArrays[i].size + 1.0 / groupArrays[j].size))
                        val z = if (se > 1e-15) abs(meanRanks[j] - meanRanks[i]) / se else 0.0
                        val rawP = MathSpecialFunctions.normalTwoTailedP(z)
                        rawPairwise += PairwiseResult(i, j, validCols[i].name, validCols[j].name, descriptives[j].median - descriptives[i].median, rawP, rawP, "ns")
                    }
                }
            }
            else -> {}
        }

        val adjustedPairwise = applyHolmSidak(rawPairwise)
        val sigPairs = adjustedPairwise.filter { it.adjustedP < project.alpha }
        val stars = MathSpecialFunctions.pToStars(pVal)
        val sig = pVal < project.alpha

        val verdict = if (sig) {
            "Overall Difference Detected ($stars, ${MathSpecialFunctions.formatPValue(pVal)})"
        } else {
            "No Significant Overall Difference Across Groups (ns, ${MathSpecialFunctions.formatPValue(pVal)})"
        }
        val takeaway = if (sig) {
            val pairSummary = if (sigPairs.isEmpty()) {
                "Overall test was significant, though individual pairwise differences did not survive strict multiple-comparison adjustment."
            } else {
                "Significant pairwise differences: " + sigPairs.joinToString("; ") { "${it.groupAName} vs ${it.groupBName} (${it.stars}, adj. ${MathSpecialFunctions.formatPValue(it.adjustedP)})" } + "."
            }
            "${chosen.label} detected a statistically significant difference among the $k groups (${MathSpecialFunctions.formatPValue(pVal)}). $pairSummary"
        } else {
            "No statistically significant difference was found across the $k groups using ${chosen.label} (${MathSpecialFunctions.formatPValue(pVal)})."
        }

        val postHocName = if (chosen == StatTestChoice.KRUSKAL_WALLIS) "Dunn's test with Holm-Šídák correction" else "Holm-Šídák multiple comparisons test"
        val methods = "Data are shown as ${project.graphConfig.errorBarType.label}. Multi-group comparisons across $k groups were analyzed using ${chosen.label}, followed by $postHocName (α = ${project.alpha})."

        return FullAnalysisReport(
            recommendedTest = recommended,
            appliedTest = chosen,
            recommendationReason = recReason,
            assumptionChecks = checks,
            descriptives = descriptives,
            primaryStatName = statName,
            primaryStatValue = statVal,
            primaryPValue = pVal,
            primaryStars = stars,
            secondaryMetrics = secondary,
            pairwiseComparisons = adjustedPairwise,
            plainEnglishVerdict = verdict,
            biologicalTakeaway = takeaway,
            methodsParagraph = methods
        )
    }

    // ------------------------------------------------------------------
    // 3. XY CURVE FITTING (LINEAR & 4PL SIGMOIDAL DOSE-RESPONSE)
    // ------------------------------------------------------------------

    private fun analyzeXyCurve(project: BioProject): FullAnalysisReport {
        if (project.columns.size < 2) {
            return insufficientDataReport(project, "XY tables need Column 1 = X values (e.g., Log[Conc]) and Column 2+ = Y response replicates.")
        }
        val xCol = project.columns[0]
        val yCols = project.columns.drop(1)

        val xs = mutableListOf<Double>()
        val ys = mutableListOf<Double>()
        for (rowIdx in xCol.values.indices) {
            val xVal = xCol.values[rowIdx] ?: continue
            for (yCol in yCols) {
                val yVal = yCol.values.getOrNull(rowIdx) ?: continue
                xs += xVal
                ys += yVal
            }
        }
        if (xs.size < 4) {
            return insufficientDataReport(project, "Provide at least 4 paired (X, Y) data points to fit a regression or dose-response curve.")
        }

        val linear = fitSimpleLinear(xs, ys)
        val fourPl = if (xs.distinct().size >= 4) fitFourPlLevenbergMarquardt(xs, ys) else null

        // Auto-recommend 4PL if it clearly beats linear fit or looks like dose-response
        val prefer4Pl = fourPl != null && (fourPl.rSquared > linear.rSquared + 0.04 || project.graphConfig.xAxisLabel.contains("log", ignoreCase = true) || project.graphConfig.title.contains("IC50", ignoreCase = true) || project.graphConfig.title.contains("EC50", ignoreCase = true))

        val recommended = if (prefer4Pl) StatTestChoice.FOUR_PL_DOSE_RESPONSE else StatTestChoice.LINEAR_REGRESSION
        val recReason = if (prefer4Pl) {
            "A 4-parameter sigmoidal curve fits your data much better (R² = ${fmt(fourPl!!.rSquared, 4)}) than a straight line (R² = ${fmt(linear.rSquared, 4)}), typical of biological dose-response / binding assays."
        } else {
            "Your X–Y relationship is well described by a linear model (R² = ${fmt(linear.rSquared, 4)}, Pearson r = ${fmt(linear.pearsonR, 3)})."
        }

        val chosen = when (project.selectedTest) {
            StatTestChoice.LINEAR_REGRESSION -> StatTestChoice.LINEAR_REGRESSION
            StatTestChoice.FOUR_PL_DOSE_RESPONSE -> if (fourPl != null) StatTestChoice.FOUR_PL_DOSE_RESPONSE else StatTestChoice.LINEAR_REGRESSION
            else -> recommended
        }

        val checks = listOf(
            AssumptionCheckItem(
                title = "Goodness of Fit Comparison",
                status = if ((if (chosen == StatTestChoice.FOUR_PL_DOSE_RESPONSE) fourPl?.rSquared ?: 0.0 else linear.rSquared) >= 0.90) CheckStatus.PASS else CheckStatus.CAUTION,
                plainExplanation = if (chosen == StatTestChoice.FOUR_PL_DOSE_RESPONSE) {
                    "4PL nonlinear regression explains ${fmt((fourPl?.rSquared ?: 0.0) * 100.0, 1)}% of the response variability (R² = ${fmt(fourPl?.rSquared ?: 0.0, 4)})."
                } else {
                    "Linear regression explains ${fmt(linear.rSquared * 100.0, 1)}% of the response variability (R² = ${fmt(linear.rSquared, 4)})."
                },
                technicalDetail = "Linear R² = ${fmt(linear.rSquared, 4)} | 4PL R² = ${fourPl?.let { fmt(it.rSquared, 4) } ?: "N/A"} | N = ${xs.size} points"
            ),
            AssumptionCheckItem(
                title = "Concentration Scale Tip",
                status = CheckStatus.INFO,
                plainExplanation = "For IC50 / EC50 curves, X should be Log10(Concentration) (e.g., -9 for 1 nM, -6 for 1 µM). BioPrism converts LogIC50 back to linear molar units automatically.",
                technicalDetail = "X range: ${fmt(xs.min())} to ${fmt(xs.max())}"
            )
        )

        val secondary = mutableListOf<Pair<String, String>>()
        val statName: String
        val statVal: Double
        val pVal: Double
        val verdict: String
        val takeaway: String
        val methods: String

        if (chosen == StatTestChoice.FOUR_PL_DOSE_RESPONSE && fourPl != null) {
            val potencyLabel = if (fourPl.isInhibition) "IC50" else "EC50"
            statName = "4PL R²"
            statVal = fourPl.rSquared
            pVal = linear.pValue
            secondary += "Log $potencyLabel" to fmt(fourPl.logEc50, 4)
            secondary += "$potencyLabel (10^Log)" to formatScientific(fourPl.ec50)
            secondary += "Top Plateau" to fmt(fourPl.top, 2)
            secondary += "Bottom Plateau" to fmt(fourPl.bottom, 2)
            secondary += "Hill Slope" to fmt(fourPl.hillSlope, 3)
            secondary += "Goodness of Fit (R²)" to fmt(fourPl.rSquared, 4)

            verdict = "$potencyLabel = ${formatScientific(fourPl.ec50)}  (R² = ${fmt(fourPl.rSquared, 4)})"
            takeaway = "The 4-parameter logistic fit yielded a Log $potencyLabel of ${fmt(fourPl.logEc50, 3)} ($potencyLabel = ${formatScientific(fourPl.ec50)}), with a Hill slope of ${fmt(fourPl.hillSlope, 2)} and plateau span from ${fmt(fourPl.bottom, 1)} to ${fmt(fourPl.top, 1)}."
            methods = "Dose-response data (n = ${xs.size} measurements across ${xs.distinct().size} concentrations) were fitted using a four-parameter logistic (4PL) nonlinear regression model via Levenberg-Marquardt least squares to determine $potencyLabel and Hill slope (R² = ${fmt(fourPl.rSquared, 4)})."
        } else {
            statName = "Pearson r"
            statVal = linear.pearsonR
            pVal = linear.pValue
            secondary += "Equation" to "Y = ${fmt(linear.slope, 4)}·X + ${fmt(linear.intercept, 4)}"
            secondary += "R² (Coeff. of Determination)" to fmt(linear.rSquared, 4)
            secondary += "Pearson r (Linear)" to fmt(linear.pearsonR, 4)
            secondary += "Spearman ρ (Rank)" to fmt(linear.spearmanRho, 4)
            secondary += "Slope ≠ 0 Test" to MathSpecialFunctions.formatPValue(linear.pValue)

            verdict = if (linear.pValue < project.alpha) {
                "Significant Linear Relationship (R² = ${fmt(linear.rSquared, 3)}, ${MathSpecialFunctions.formatPValue(linear.pValue)})"
            } else {
                "No Significant Linear Trend (R² = ${fmt(linear.rSquared, 3)}, ${MathSpecialFunctions.formatPValue(linear.pValue)})"
            }
            takeaway = "Linear regression gave Y = ${fmt(linear.slope, 3)}X + ${fmt(linear.intercept, 3)} with Pearson r = ${fmt(linear.pearsonR, 3)} and Spearman rank correlation ρ = ${fmt(linear.spearmanRho, 3)}."
            methods = "Linear regression and Pearson/Spearman correlation analyses were performed across n = ${xs.size} paired observations (R² = ${fmt(linear.rSquared, 4)}, ${MathSpecialFunctions.formatPValue(linear.pValue)})."
        }

        val descY = computeDescriptives("All Y Values", ys)
        return FullAnalysisReport(
            recommendedTest = recommended,
            appliedTest = chosen,
            recommendationReason = recReason,
            assumptionChecks = checks,
            descriptives = listOf(computeDescriptives(xCol.name, xs), descY),
            primaryStatName = statName,
            primaryStatValue = statVal,
            primaryPValue = pVal,
            primaryStars = MathSpecialFunctions.pToStars(pVal),
            secondaryMetrics = secondary,
            pairwiseComparisons = emptyList(),
            linearFit = linear,
            fourPlFit = fourPl,
            plainEnglishVerdict = verdict,
            biologicalTakeaway = takeaway,
            methodsParagraph = methods
        )
    }

    // ------------------------------------------------------------------
    // 4. SURVIVAL ANALYSIS (KAPLAN-MEIER & LOG-RANK MANTEL-COX)
    // ------------------------------------------------------------------

    private fun analyzeSurvival(project: BioProject): FullAnalysisReport {
        val entries = project.survivalEntries
        val names = project.survivalGroupNames
        if (entries.size < 4 || names.size < 2) {
            return insufficientDataReport(project, "Add at least 2 survival cohorts with event/censored times.")
        }

        val curves = mutableListOf<List<SurvivalCurvePoint>>()
        val medians = mutableListOf<Double?>()
        val descriptives = mutableListOf<DescriptiveStats>()

        for (g in 0 until 2) {
            val gEntries = entries.filter { it.groupIndex == g }.sortedBy { it.time }
            var atRisk = gEntries.size
            var surv = 1.0
            val pts = mutableListOf(SurvivalCurvePoint(0.0, 100.0, false, atRisk))
            var medianTime: Double? = null

            val uniqueTimes = gEntries.map { it.time }.distinct().sorted()
            for (t in uniqueTimes) {
                val atT = gEntries.filter { it.time == t }
                val events = atT.count { it.eventOccurred }
                val censored = atT.count { !it.eventOccurred }
                if (events > 0 && atRisk > 0) {
                    surv *= (1.0 - events.toDouble() / atRisk.toDouble())
                    pts += SurvivalCurvePoint(t, surv * 100.0, false, atRisk)
                    if (medianTime == null && surv <= 0.500001) {
                        medianTime = t
                    }
                }
                if (censored > 0) {
                    pts += SurvivalCurvePoint(t, surv * 100.0, true, atRisk)
                }
                atRisk -= atT.size
            }
            curves += pts
            medians += medianTime
            descriptives += computeDescriptives(names.getOrElse(g) { "Group ${g + 1}" }, gEntries.map { it.time })
        }

        // Log-Rank (Mantel-Cox) test between Group 0 and Group 1
        val eventTimes = entries.filter { it.eventOccurred }.map { it.time }.distinct().sorted()
        var o1 = 0.0
        var e1 = 0.0
        var o2 = 0.0
        var e2 = 0.0
        var varSum = 0.0

        for (t in eventTimes) {
            val n1 = entries.count { it.groupIndex == 0 && it.time >= t }
            val n2 = entries.count { it.groupIndex == 1 && it.time >= t }
            val d1 = entries.count { it.groupIndex == 0 && it.time == t && it.eventOccurred }
            val d2 = entries.count { it.groupIndex == 1 && it.time == t && it.eventOccurred }
            val nTot = (n1 + n2).toDouble()
            val dTot = (d1 + d2).toDouble()
            if (nTot <= 1.0 || dTot <= 0.0) continue
            val exp1 = n1 * dTot / nTot
            val exp2 = n2 * dTot / nTot
            o1 += d1
            o2 += d2
            e1 += exp1
            e2 += exp2
            val v = (n1.toDouble() * n2.toDouble() * dTot * (nTot - dTot)) / (nTot * nTot * (nTot - 1.0))
            varSum += v
        }

        val chi2 = if (varSum > 1e-12) ((o1 - e1) * (o1 - e1)) / varSum else 0.0
        val pVal = MathSpecialFunctions.chiSquareUpperP(chi2, 1.0)
        val hr = if (e1 > 0 && e2 > 0 && o1 > 0) (o2 / e2) / (o1 / e1) else null
        val stars = MathSpecialFunctions.pToStars(pVal)

        val kmResult = SurvivalAnalysisResult(names.take(2), curves, medians, chi2, pVal, hr)
        val med0Str = medians[0]?.let { "${fmt(it, 1)}" } ?: "Undefined (>50% alive)"
        val med1Str = medians[1]?.let { "${fmt(it, 1)}" } ?: "Undefined (>50% alive)"

        val secondary = listOf(
            "Median Survival (${names[0]})" to med0Str,
            "Median Survival (${names[1]})" to med1Str,
            "Log-Rank χ²" to fmt(chi2, 3),
            "Hazard Ratio (Mantel-Haenszel)" to (hr?.let { fmt(it, 3) } ?: "N/A")
        )

        val checks = listOf(
            AssumptionCheckItem(
                title = "Censored Observations Properly Handled",
                status = CheckStatus.PASS,
                plainExplanation = "Subjects still alive at study end (or lost to follow-up) are marked with '+' ticks and contribute to the survival estimate until their censoring time.",
                technicalDetail = "Total subjects: ${entries.size} | Events: ${entries.count { it.eventOccurred }} | Censored: ${entries.count { !it.eventOccurred }}"
            )
        )

        val sig = pVal < project.alpha
        val verdict = if (sig) "Significant Survival Difference ($stars, ${MathSpecialFunctions.formatPValue(pVal)})" else "No Significant Survival Difference (ns, ${MathSpecialFunctions.formatPValue(pVal)})"
        val takeaway = "Median survival was $med0Str for ${names[0]} vs. $med1Str for ${names[1]} (Log-Rank Mantel-Cox χ² = ${fmt(chi2, 2)}, ${MathSpecialFunctions.formatPValue(pVal)})."
        val methods = "Survival curves were estimated by the Kaplan-Meier method and compared between groups using the two-sided Log-Rank (Mantel-Cox) test (α = ${project.alpha})."

        return FullAnalysisReport(
            recommendedTest = StatTestChoice.LOG_RANK_SURVIVAL,
            appliedTest = StatTestChoice.LOG_RANK_SURVIVAL,
            recommendationReason = "Time-to-event data with censoring are analyzed using Kaplan-Meier survival curves and the Log-Rank (Mantel-Cox) test.",
            assumptionChecks = checks,
            descriptives = descriptives,
            primaryStatName = "Log-Rank χ²",
            primaryStatValue = chi2,
            primaryPValue = pVal,
            primaryStars = stars,
            secondaryMetrics = secondary,
            pairwiseComparisons = emptyList(),
            survivalResult = kmResult,
            plainEnglishVerdict = verdict,
            biologicalTakeaway = takeaway,
            methodsParagraph = methods
        )
    }

    // ------------------------------------------------------------------
    // 5. CONTINGENCY TABLE (2x2 FISHER'S EXACT & CHI-SQUARE)
    // ------------------------------------------------------------------

    private fun analyzeContingency(project: BioProject): FullAnalysisReport {
        val c = project.contingency
        val a = c.a.coerceAtLeast(0)
        val b = c.b.coerceAtLeast(0)
        val cc = c.c.coerceAtLeast(0)
        val d = c.d.coerceAtLeast(0)
        val n = a + b + cc + d
        if (n == 0) return insufficientDataReport(project, "Enter positive subject counts into the 2x2 table.")

        // Two-sided Fisher's exact test (sum of tables with prob <= observed prob)
        val r1 = a + b
        val r2 = cc + d
        val c1 = a + cc
        val pObs = MathSpecialFunctions.hypergeometricProb(a, b, cc, d)
        val minA = max(0, c1 - r2)
        val maxA = min(r1, c1)
        var fisherP = 0.0
        for (ai in minA..maxA) {
            val bi = r1 - ai
            val ci = c1 - ai
            val di = r2 - ci
            val prob = MathSpecialFunctions.hypergeometricProb(ai, bi, ci, di)
            if (prob <= pObs * (1.0 + 1e-12)) {
                fisherP += prob
            }
        }
        fisherP = fisherP.coerceIn(0.0, 1.0)

        // Pearson Chi-Square
        val c2 = b + d
        val denom = r1.toDouble() * r2.toDouble() * c1.toDouble() * c2.toDouble()
        val det = a.toDouble() * d.toDouble() - b.toDouble() * cc.toDouble()
        val chi2 = if (denom > 0.0) (n.toDouble() * det * det) / denom else 0.0
        val chi2P = MathSpecialFunctions.chiSquareUpperP(chi2, 1.0)

        // Odds Ratio & Woolf 95% CI (with Haldane-Anscombe 0.5 correction if any cell is 0)
        val aa = if (a == 0 || b == 0 || cc == 0 || d == 0) a + 0.5 else a.toDouble()
        val bb = if (a == 0 || b == 0 || cc == 0 || d == 0) b + 0.5 else b.toDouble()
        val ccc = if (a == 0 || b == 0 || cc == 0 || d == 0) cc + 0.5 else cc.toDouble()
        val dd = if (a == 0 || b == 0 || cc == 0 || d == 0) d + 0.5 else d.toDouble()
        // OR of Row 2 vs Row 1 positive rate: (c/d) / (a/b)
        val orVal = (ccc * bb) / (aa * dd)
        val seLogOr = sqrt(1.0 / aa + 1.0 / bb + 1.0 / ccc + 1.0 / dd)
        val orLow = exp(ln(orVal) - 1.96 * seLogOr)
        val orHigh = exp(ln(orVal) + 1.96 * seLogOr)

        val rate1 = if (r1 > 0) (a.toDouble() / r1) * 100.0 else 0.0
        val rate2 = if (r2 > 0) (cc.toDouble() / r2) * 100.0 else 0.0
        val rr = if (rate1 > 1e-9) rate2 / rate1 else Double.NaN

        val res = ContingencyResult(fisherP, chi2, chi2P, orVal, orLow, orHigh, rr, rate1, rate2)
        val stars = MathSpecialFunctions.pToStars(fisherP)

        val checks = listOf(
            AssumptionCheckItem(
                title = "Why Fisher's Exact Test?",
                status = CheckStatus.PASS,
                plainExplanation = "GraphPad Prism recommends Fisher's exact test for all 2x2 tables — it gives exact p-values even when cell counts are small (< 5), unlike Chi-square.",
                technicalDetail = "Total N = $n | Chi-square = ${fmt(chi2, 3)} (${MathSpecialFunctions.formatPValue(chi2P)})"
            )
        )

        val secondary = listOf(
            "${c.row1Label} (${c.col1Label} %)" to "${fmt(rate1, 1)}% ($a / $r1)",
            "${c.row2Label} (${c.col1Label} %)" to "${fmt(rate2, 1)}% ($cc / $r2)",
            "Odds Ratio (${c.row2Label} vs ${c.row1Label})" to "${fmt(orVal, 2)} (95% CI: ${fmt(orLow, 2)}–${fmt(orHigh, 2)})",
            "Relative Risk" to if (rr.isNaN()) "N/A" else "${fmt(rr, 2)}x",
            "Chi-Square (for reference)" to "χ² = ${fmt(chi2, 2)}, ${MathSpecialFunctions.formatPValue(chi2P)}"
        )

        val sig = fisherP < project.alpha
        val verdict = if (sig) "Significant Difference in Proportions ($stars, ${MathSpecialFunctions.formatPValue(fisherP)})" else "No Significant Difference in Proportions (ns, ${MathSpecialFunctions.formatPValue(fisherP)})"
        val takeaway = "${c.col1Label} rate was ${fmt(rate2, 1)}% in ${c.row2Label} vs. ${fmt(rate1, 1)}% in ${c.row1Label} (Odds Ratio = ${fmt(orVal, 2)}, Fisher's exact ${MathSpecialFunctions.formatPValue(fisherP)})."
        val methods = "Categorical proportions in the 2x2 contingency table (n = $n) were compared using a two-sided Fisher's exact test (α = ${project.alpha}), with Odds Ratios and 95% confidence intervals."

        return FullAnalysisReport(
            recommendedTest = StatTestChoice.FISHER_EXACT,
            appliedTest = StatTestChoice.FISHER_EXACT,
            recommendationReason = "Two-sided Fisher's exact test is the exact gold standard for 2x2 proportion tables in biology.",
            assumptionChecks = checks,
            descriptives = emptyList(),
            primaryStatName = "Odds Ratio",
            primaryStatValue = orVal,
            primaryPValue = fisherP,
            primaryStars = stars,
            secondaryMetrics = secondary,
            pairwiseComparisons = emptyList(),
            contingencyResult = res,
            plainEnglishVerdict = verdict,
            biologicalTakeaway = takeaway,
            methodsParagraph = methods
        )
    }

    // ------------------------------------------------------------------
    // CORE NUMERICAL ALGORITHMS
    // ------------------------------------------------------------------

    fun mannWhitneyU(x: List<Double>, y: List<Double>): Triple<Double, Double, Double> {
        val n1 = x.size
        val n2 = y.size
        val combined = x.map { it to 0 } + y.map { it to 1 }
        val ranked = assignAverageRanks(combined.map { it.first })
        var r1 = 0.0
        for (i in 0 until n1) r1 += ranked.first[i]
        val u1 = r1 - n1 * (n1 + 1.0) / 2.0
        val u2 = n1.toDouble() * n2.toDouble() - u1
        val u = min(u1, u2)
        val n = (n1 + n2).toDouble()
        val mu = n1 * n2 / 2.0
        val tieCorr = ranked.second
        val sigmaSq = (n1.toDouble() * n2.toDouble() / 12.0) * ((n + 1.0) - tieCorr / (n * (n - 1.0)))
        val sigma = sqrt(sigmaSq.coerceAtLeast(1e-12))
        // Continuity correction
        val z = (abs(u - mu) - 0.5).coerceAtLeast(0.0) / sigma
        val p = MathSpecialFunctions.normalTwoTailedP(z)
        return Triple(u, z, p)
    }

    fun wilcoxonSignedRank(pairs: List<Pair<Double, Double>>): Pair<Double, Double> {
        val nonZeroDiffs = pairs.map { it.second - it.first }.filter { abs(it) > 1e-12 }
        val n = nonZeroDiffs.size
        if (n < 2) return 0.0 to 1.0
        val absRanks = assignAverageRanks(nonZeroDiffs.map { abs(it) })
        var wPlus = 0.0
        var wMinus = 0.0
        for (i in nonZeroDiffs.indices) {
            if (nonZeroDiffs[i] > 0) wPlus += absRanks.first[i] else wMinus += absRanks.first[i]
        }
        val w = min(wPlus, wMinus)
        val mu = n * (n + 1.0) / 4.0
        val sigma = sqrt((n * (n + 1.0) * (2.0 * n + 1.0) - absRanks.second / 2.0) / 24.0).coerceAtLeast(1e-12)
        val z = (abs(w - mu) - 0.5).coerceAtLeast(0.0) / sigma
        return w to MathSpecialFunctions.normalTwoTailedP(z)
    }

    private fun assignAverageRanks(values: List<Double>): Pair<DoubleArray, Double> {
        val indexed = values.mapIndexed { idx, v -> idx to v }.sortedBy { it.second }
        val ranks = DoubleArray(values.size)
        var tieSum = 0.0
        var i = 0
        while (i < indexed.size) {
            var j = i
            while (j + 1 < indexed.size && abs(indexed[j + 1].second - indexed[i].second) <= 1e-12) {
                j++
            }
            val avgRank = (i + j + 2) / 2.0
            for (k in i..j) {
                ranks[indexed[k].first] = avgRank
            }
            val t = (j - i + 1).toDouble()
            if (t > 1.0) tieSum += (t * t * t - t)
            i = j + 1
        }
        return ranks to tieSum
    }

    private fun ordinaryAnovaRaw(groups: List<List<Double>>): Pair<Double, Double> {
        val res = ordinaryAnovaDetailed(groups)
        return res.first to res.second
    }

    private data class Quad(val first: Double, val second: Double, val third: Double, val fourth: Double)

    private fun ordinaryAnovaDetailed(groups: List<List<Double>>): Quad {
        val k = groups.size
        val nTotal = groups.sumOf { it.size }
        if (k < 2 || nTotal <= k) return Quad(0.0, 1.0, 0.0, 0.0)
        val grandMean = groups.flatten().sum() / nTotal
        var ssBetween = 0.0
        var ssWithin = 0.0
        for (g in groups) {
            val m = g.sum() / g.size
            ssBetween += g.size * (m - grandMean) * (m - grandMean)
            ssWithin += g.sumOf { (it - m) * (it - m) }
        }
        val df1 = (k - 1).toDouble()
        val df2 = (nTotal - k).toDouble()
        val msBetween = ssBetween / df1
        val msWithin = ssWithin / df2
        val f = if (msWithin > 1e-15) msBetween / msWithin else 0.0
        val p = MathSpecialFunctions.fUpperP(f, df1, df2)
        return Quad(f, p, ssBetween, ssWithin)
    }

    private fun welchAnova(groups: List<List<Double>>): Quad {
        val k = groups.size.toDouble()
        val weights = DoubleArray(groups.size)
        val means = DoubleArray(groups.size)
        val ns = IntArray(groups.size)
        for (i in groups.indices) {
            val g = groups[i]
            ns[i] = g.size
            means[i] = g.sum() / g.size
            val v = g.sumOf { (it - means[i]) * (it - means[i]) } / (g.size - 1).coerceAtLeast(1)
            weights[i] = g.size / v.coerceAtLeast(1e-12)
        }
        val sumW = weights.sum()
        val weightedMean = weights.indices.sumOf { weights[it] * means[it] } / sumW
        val num = weights.indices.sumOf { weights[it] * (means[it] - weightedMean) * (means[it] - weightedMean) } / (k - 1.0)
        val lambda = (3.0 * weights.indices.sumOf { ((1.0 - weights[it] / sumW).pow(2)) / (ns[it] - 1).coerceAtLeast(1) }) / (k * k - 1.0)
        val f = num / (1.0 + 2.0 * (k - 2.0) * lambda / 3.0)
        val df1 = k - 1.0
        val df2 = if (lambda > 1e-12) 1.0 / lambda else 1000.0
        val p = MathSpecialFunctions.fUpperP(f, df1, df2)
        return Quad(f, df1, df2, p)
    }

    private data class KwResult(val h: Double, val p: Double, val meanRanks: DoubleArray, val tieFactor: Double)

    private fun kruskalWallisDetailed(groups: List<List<Double>>): KwResult {
        val flat = groups.flatten()
        val n = flat.size.toDouble()
        val (ranks, tieSum) = assignAverageRanks(flat)
        val meanRanks = DoubleArray(groups.size)
        var offset = 0
        var sumR2OverN = 0.0
        for (i in groups.indices) {
            val sz = groups[i].size
            var rSum = 0.0
            for (j in 0 until sz) rSum += ranks[offset + j]
            meanRanks[i] = rSum / sz
            sumR2OverN += (rSum * rSum) / sz
            offset += sz
        }
        val hRaw = (12.0 / (n * (n + 1.0))) * sumR2OverN - 3.0 * (n + 1.0)
        val tieFactor = (1.0 - tieSum / (n * n * n - n)).coerceAtLeast(1e-6)
        val h = hRaw / tieFactor
        val p = MathSpecialFunctions.chiSquareUpperP(h, (groups.size - 1).toDouble())
        return KwResult(h, p, meanRanks, tieFactor)
    }

    private fun applyHolmSidak(comparisons: List<PairwiseResult>): List<PairwiseResult> {
        if (comparisons.isEmpty()) return emptyList()
        val m = comparisons.size
        val sortedIdx = comparisons.indices.sortedBy { comparisons[it].rawP }
        val adjusted = DoubleArray(m)
        var runningMax = 0.0
        for (rank in 0 until m) {
            val origIdx = sortedIdx[rank]
            val k = (m - rank).toDouble()
            val pAdj = (1.0 - (1.0 - comparisons[origIdx].rawP.coerceIn(0.0, 1.0)).pow(k)).coerceIn(0.0, 1.0)
            runningMax = max(runningMax, pAdj)
            adjusted[origIdx] = runningMax
        }
        return comparisons.mapIndexed { idx, item ->
            item.copy(adjustedP = adjusted[idx], stars = MathSpecialFunctions.pToStars(adjusted[idx]))
        }
    }

    fun fitSimpleLinear(xs: List<Double>, ys: List<Double>): LinearFitResult {
        val n = xs.size
        val mx = xs.sum() / n
        val my = ys.sum() / n
        var sxx = 0.0
        var syy = 0.0
        var sxy = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - mx
            val dy = ys[i] - my
            sxx += dx * dx
            syy += dy * dy
            sxy += dx * dy
        }
        val slope = if (sxx > 1e-15) sxy / sxx else 0.0
        val intercept = my - slope * mx
        val r = if (sxx > 1e-15 && syy > 1e-15) (sxy / sqrt(sxx * syy)).coerceIn(-1.0, 1.0) else 0.0
        val r2 = r * r
        val df = (n - 2).coerceAtLeast(1).toDouble()
        val tStat = if (abs(r) < 0.9999999) r * sqrt(df / (1.0 - r2)) else 1e6
        val pVal = MathSpecialFunctions.tTwoTailedP(tStat, df)

        // Spearman rank correlation
        val rx = assignAverageRanks(xs).first
        val ry = assignAverageRanks(ys).first
        val mrx = rx.average()
        val mry = ry.average()
        var srxx = 0.0; var sryy = 0.0; var srxy = 0.0
        for (i in 0 until n) {
            val dx = rx[i] - mrx; val dy = ry[i] - mry
            srxx += dx * dx; sryy += dy * dy; srxy += dx * dy
        }
        val rho = if (srxx > 1e-15 && sryy > 1e-15) (srxy / sqrt(srxx * sryy)).coerceIn(-1.0, 1.0) else 0.0

        val minX = xs.min()
        val maxX = xs.max()
        val pts = listOf(minX to (slope * minX + intercept), maxX to (slope * maxX + intercept))
        return LinearFitResult(slope, intercept, r2, r, rho, pVal, n, pts)
    }

    /**
     * 4-Parameter Logistic (4PL) Sigmoidal Nonlinear Regression via Levenberg-Marquardt.
     * Model: Y = Bottom + (Top - Bottom) / (1 + 10^((LogEC50 - X) * HillSlope))
     */
    fun fitFourPlLevenbergMarquardt(xs: List<Double>, ys: List<Double>): FourPlFitResult {
        val n = xs.size
        val minY = ys.min()
        val maxY = ys.max()
        val midY = (minY + maxY) / 2.0
        val sortedPairs = xs.zip(ys).sortedBy { it.first }
        val third = max(1, n / 3)
        val lowXMean = sortedPairs.take(third).map { it.second }.average()
        val highXMean = sortedPairs.takeLast(third).map { it.second }.average()
        val hillInit = if (highXMean < lowXMean) -1.0 else 1.0
        val ecInit = sortedPairs.minByOrNull { abs(it.second - midY) }?.first ?: xs.average()

        var params = doubleArrayOf(minY, maxY, ecInit, hillInit)

        fun evalY(x: Double, p: DoubleArray): Double {
            val expo = ((p[2] - x) * p[3]).coerceIn(-40.0, 40.0)
            return p[0] + (p[1] - p[0]) / (1.0 + 10.0.pow(expo))
        }

        fun sse(p: DoubleArray): Double {
            var s = 0.0
            for (i in 0 until n) {
                val r = ys[i] - evalY(xs[i], p)
                s += r * r
            }
            return s
        }

        var lam = 1e-2
        var curSse = sse(params)
        val ln10 = ln(10.0)

        for (iter in 0 until 150) {
            val jtj = Array(4) { DoubleArray(4) }
            val jtr = DoubleArray(4)
            for (i in 0 until n) {
                val x = xs[i]
                val b = params[0]; val t = params[1]; val ec = params[2]; val h = params[3]
                val expo = ((ec - x) * h).coerceIn(-40.0, 40.0)
                val pow10 = 10.0.pow(expo)
                val denom = 1.0 + pow10
                val pred = b + (t - b) / denom
                val res = ys[i] - pred

                val dB = 1.0 - 1.0 / denom
                val dT = 1.0 / denom
                val common = -(t - b) * pow10 * ln10 / (denom * denom)
                val dEc = common * h
                val dH = common * (ec - x)
                val jac = doubleArrayOf(dB, dT, dEc, dH)

                for (r in 0 until 4) {
                    jtr[r] += jac[r] * res
                    for (c in 0 until 4) {
                        jtj[r][c] += jac[r] * jac[c]
                    }
                }
            }
            val aMat = Array(4) { r ->
                DoubleArray(4) { c ->
                    jtj[r][c] + if (r == c) lam * max(1e-6, jtj[r][r]) else 0.0
                }
            }
            val step = solve4x4(aMat, jtr)
            if (step == null) {
                lam = min(1e8, lam * 10.0)
                continue
            }
            val cand = DoubleArray(4) { k -> params[k] + step[k] }
            cand[3] = cand[3].coerceIn(-10.0, 10.0)
            val candSse = sse(cand)
            if (candSse < curSse) {
                val imp = curSse - candSse
                params = cand
                curSse = candSse
                lam = max(1e-7, lam * 0.3)
                if (imp < 1e-10) break
            } else {
                lam = min(1e8, lam * 5.0)
            }
        }

        val yMean = ys.average()
        val sst = ys.sumOf { (it - yMean) * (it - yMean) }
        val r2 = if (sst > 1e-15) (1.0 - curSse / sst).coerceIn(0.0, 1.0) else 1.0
        val minX = xs.min()
        val maxX = xs.max()
        val span = (maxX - minX).coerceAtLeast(1e-6)
        val curvePts = (0..80).map { stepIdx ->
            val x = minX - span * 0.05 + (span * 1.10) * (stepIdx / 80.0)
            x to evalY(x, params)
        }
        return FourPlFitResult(
            bottom = params[0],
            top = params[1],
            logEc50 = params[2],
            ec50 = 10.0.pow(params[2]),
            hillSlope = params[3],
            rSquared = r2,
            sse = curSse,
            isInhibition = params[3] < 0.0,
            nPoints = n,
            curvePoints = curvePts
        )
    }

    private fun solve4x4(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val m = Array(4) { r -> DoubleArray(5) { c -> if (c < 4) a[r][c] else b[r] } }
        for (col in 0 until 4) {
            var piv = col
            for (r in col + 1 until 4) {
                if (abs(m[r][col]) > abs(m[piv][col])) piv = r
            }
            val tmp = m[col]; m[col] = m[piv]; m[piv] = tmp
            if (abs(m[col][col]) < 1e-18) return null
            for (r in col + 1 until 4) {
                val factor = m[r][col] / m[col][col]
                for (c in col until 5) m[r][c] -= factor * m[col][c]
            }
        }
        val x = DoubleArray(4)
        for (r in 3 downTo 0) {
            var s = m[r][4]
            for (c in r + 1 until 4) s -= m[r][c] * x[c]
            x[r] = s / m[r][r]
        }
        return x
    }

    private fun interpretCohensD(d: Double): String {
        val ad = abs(d)
        return when {
            ad < 0.2 -> "negligible effect"
            ad < 0.5 -> "small effect"
            ad < 0.8 -> "medium effect"
            else -> "large biological effect"
        }
    }

    private fun insufficientDataReport(project: BioProject, msg: String): FullAnalysisReport {
        return FullAnalysisReport(
            recommendedTest = StatTestChoice.AUTO_RECOMMENDED,
            appliedTest = StatTestChoice.AUTO_RECOMMENDED,
            recommendationReason = msg,
            assumptionChecks = listOf(AssumptionCheckItem("Data Needed", CheckStatus.CAUTION, msg, "")),
            descriptives = emptyList(),
            primaryStatName = "—",
            primaryStatValue = Double.NaN,
            primaryPValue = Double.NaN,
            primaryStars = "ns",
            secondaryMetrics = emptyList(),
            pairwiseComparisons = emptyList(),
            plainEnglishVerdict = "Add more data to run analysis",
            biologicalTakeaway = msg,
            methodsParagraph = ""
        )
    }

    fun fmt(v: Double, decimals: Int = 2): String {
        if (v.isNaN() || v.isInfinite()) return "N/A"
        return String.format("%.${decimals}f", v)
    }

    fun formatScientific(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "N/A"
        return when {
            abs(v) in 0.001..9999.0 -> String.format("%.4g", v)
            else -> String.format("%.3e", v)
        }
    }
}
