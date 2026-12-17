package com.bioprism.tab.model

enum class ExperimentType(
    val title: String,
    val shortLabel: String,
    val biologicalExamples: String,
    val defaultGraphType: GraphType
) {
    TWO_GROUP(
        title = "Compare 2 Groups",
        shortLabel = "2 Groups",
        biologicalExamples = "Control vs. Treated, WT vs. Knockout, Before vs. After drug (qPCR, ELISA, Western blot)",
        defaultGraphType = GraphType.BAR_WITH_DOTS
    ),
    MULTI_GROUP(
        title = "Compare 3+ Groups",
        shortLabel = "3+ Groups",
        biologicalExamples = "Vehicle vs. Low/Mid/High doses, multiple cell lines or timepoints (One-Way ANOVA / Kruskal-Wallis)",
        defaultGraphType = GraphType.BAR_WITH_DOTS
    ),
    XY_CURVE(
        title = "XY Curve & Dose-Response",
        shortLabel = "XY / IC50",
        biologicalExamples = "Cell viability IC50/EC50 curves, ELISA/BCA standard curves, linear correlation",
        defaultGraphType = GraphType.XY_CURVE_FIT
    ),
    SURVIVAL(
        title = "Survival (Kaplan-Meier)",
        shortLabel = "Survival",
        biologicalExamples = "Animal survival studies, time-to-endpoint / tumor progression with censored subjects",
        defaultGraphType = GraphType.KAPLAN_MEIER
    ),
    CONTINGENCY(
        title = "Proportions (2x2 Table)",
        shortLabel = "2x2 Counts",
        biologicalExamples = "Responders vs. non-responders, positive vs. negative transduction, mutation frequency",
        defaultGraphType = GraphType.CONTINGENCY_STACKED
    )
}

enum class GraphType(val label: String) {
    BAR_WITH_DOTS("Bar + Data Points"),
    SCATTER_ERROR("Scatter + Error Bars"),
    BOX_WHISKER("Box & Whisker"),
    VIOLIN_DOTS("Violin + Points"),
    BEFORE_AFTER("Before-After (Paired)"),
    XY_CURVE_FIT("XY Scatter + Fit Curve"),
    KAPLAN_MEIER("Kaplan-Meier Survival"),
    CONTINGENCY_STACKED("100% Stacked Proportions")
}

enum class ErrorBarType(val label: String, val explanation: String) {
    SD("Mean ± SD", "Shows biological spread / variability between individual samples."),
    SEM("Mean ± SEM", "Shows precision of the estimated group mean (narrower as N grows)."),
    CI95("Mean ± 95% CI", "95% confidence range for the true population mean."),
    IQR("Median ± IQR", "Best paired with nonparametric tests (Mann-Whitney / Kruskal-Wallis).")
}

enum class ColorPalette(val label: String, val hexColors: List<Int>) {
    OKABE_ITO(
        "Colorblind-Safe (Okabe-Ito)",
        listOf(0xFF0072B2.toInt(), 0xFFD55E00.toInt(), 0xFF009E73.toInt(), 0xFFCC79A7.toInt(), 0xFFE69F00.toInt(), 0xFF56B4E9.toInt())
    ),
    NATURE_JOURNAL(
        "Nature / Science Journal",
        listOf(0xFF3B4992.toInt(), 0xFFEE0000.toInt(), 0xFF008B45.toInt(), 0xFF631879.toInt(), 0xFF008280.toInt(), 0xFFBB0021.toInt())
    ),
    VIRIDIS(
        "Viridis Scientific",
        listOf(0xFF440154.toInt(), 0xFF31688E.toInt(), 0xFF35B779.toInt(), 0xFFFDE725.toInt(), 0xFF21918C.toInt(), 0xFF5EC962.toInt())
    ),
    LAB_PASTEL(
        "Soft Lab Pastel",
        listOf(0xFF4C78A8.toInt(), 0xFFF58518.toInt(), 0xFF54A24B.toInt(), 0xFFE45756.toInt(), 0xFF72B7B2.toInt(), 0xFFB279A2.toInt())
    ),
    GRAYSCALE_PRINT(
        "Journal Grayscale",
        listOf(0xFF222222.toInt(), 0xFF666666.toInt(), 0xFF999999.toInt(), 0xFFCCCCCC.toInt(), 0xFF444444.toInt(), 0xFF888888.toInt())
    )
}

enum class StatTestChoice(val label: String, val plainSummary: String) {
    AUTO_RECOMMENDED("Auto (Smart Recommendation)", "Let BioPrism check normality, variance, and pairing to pick the safest test."),
    STUDENT_T("Unpaired Student's t-test", "Compares means of 2 normal groups with similar spread (equal variance)."),
    WELCH_T("Welch's t-test", "Safer default for 2 normal groups — does NOT assume equal spread."),
    PAIRED_T("Paired t-test", "Compares before/after or matched measurements from the same subjects."),
    MANN_WHITNEY("Mann-Whitney U test", "Nonparametric rank test for 2 unpaired groups (skewed data or outliers)."),
    WILCOXON("Wilcoxon Signed-Rank", "Nonparametric test for 2 paired/matched groups."),
    ONE_WAY_ANOVA("One-Way ANOVA (+ Tukey/Holm)", "Compares means across 3+ normal groups with similar variances."),
    WELCH_ANOVA("Welch's One-Way ANOVA", "Compares means across 3+ normal groups when variances differ."),
    KRUSKAL_WALLIS("Kruskal-Wallis (+ Dunn's)", "Nonparametric comparison of 3+ groups (skewed data or small N)."),
    LINEAR_REGRESSION("Linear Regression & Correlation", "Fits a straight line Y = mX + b with R², Pearson r, and Spearman rho."),
    FOUR_PL_DOSE_RESPONSE("4PL Sigmoidal Dose-Response (IC50/EC50)", "Fits classic Prism 4-parameter logistic curve for potency (IC50/EC50)."),
    LOG_RANK_SURVIVAL("Kaplan-Meier & Log-Rank", "Compares survival curves over time accounting for censored subjects."),
    FISHER_EXACT("Fisher's Exact & Chi-Square", "Tests whether proportions differ between 2 groups in a 2x2 table.")
}

data class DataColumn(
    val id: String,
    val name: String,
    val values: List<Double?>
)

data class SurvivalEntry(
    val groupIndex: Int, // 0 or 1 (or more)
    val time: Double,
    val eventOccurred: Boolean // true = death/endpoint (1), false = censored (0)
)

data class ContingencyTable2x2(
    val row1Label: String = "Control",
    val row2Label: String = "Treated",
    val col1Label: String = "Positive / Responder",
    val col2Label: String = "Negative / Non-Responder",
    val a: Int = 4,  // Row1, Col1
    val b: Int = 16, // Row1, Col2
    val c: Int = 15, // Row2, Col1
    val d: Int = 5   // Row2, Col2
)

data class GraphConfig(
    val graphType: GraphType = GraphType.BAR_WITH_DOTS,
    val title: String = "Relative Gene Expression",
    val xAxisLabel: String = "Experimental Group",
    val yAxisLabel: String = "Fold Change (2^-ΔΔCt)",
    val errorBarType: ErrorBarType = ErrorBarType.SD,
    val palette: ColorPalette = ColorPalette.OKABE_ITO,
    val showIndividualPoints: Boolean = true,
    val showSignificanceStars: Boolean = true,
    val showGridLines: Boolean = true,
    val startYAtZero: Boolean = true,
    val showIc50GuideLine: Boolean = true,
    val pointRadiusDp: Float = 5.5f,
    val fontScale: Float = 1.0f
)

data class BioProject(
    val projectName: String,
    val experimentType: ExperimentType,
    val isPaired: Boolean = false,
    val alpha: Double = 0.05,
    val selectedTest: StatTestChoice = StatTestChoice.AUTO_RECOMMENDED,
    // For TWO_GROUP, MULTI_GROUP: each column is a group.
    // For XY_CURVE: column 0 is X (e.g. Log10[Conc]), columns 1..k are Y replicates.
    val columns: List<DataColumn>,
    val survivalGroupNames: List<String> = listOf("Vehicle", "Gene Therapy"),
    val survivalEntries: List<SurvivalEntry> = emptyList(),
    val contingency: ContingencyTable2x2 = ContingencyTable2x2(),
    val graphConfig: GraphConfig
)
