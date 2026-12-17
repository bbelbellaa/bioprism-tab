package com.bioprism.tab.model

object SampleDatasets {

    val qpcrTwoGroup: BioProject = BioProject(
        projectName = "qPCR Expression (2 Groups)",
        experimentType = ExperimentType.TWO_GROUP,
        isPaired = false,
        columns = listOf(
            DataColumn("g1", "Vehicle Control", listOf(1.02, 0.94, 1.15, 0.89, 1.08, 0.97, 1.11, 0.86)),
            DataColumn("g2", "Drug X (10 µM)", listOf(2.45, 2.81, 2.19, 3.04, 2.62, 2.38, 2.91, 2.55))
        ),
        graphConfig = GraphConfig(
            graphType = GraphType.BAR_WITH_DOTS,
            title = "Target mRNA Expression (qPCR)",
            xAxisLabel = "Treatment",
            yAxisLabel = "Relative Fold Change",
            errorBarType = ErrorBarType.SD,
            palette = ColorPalette.OKABE_ITO,
            startYAtZero = true
        )
    )

    val pairedPrePost: BioProject = BioProject(
        projectName = "Biomarker Before/After (Paired)",
        experimentType = ExperimentType.TWO_GROUP,
        isPaired = true,
        columns = listOf(
            DataColumn("g1", "Baseline (Day 0)", listOf(42.1, 38.5, 51.0, 46.2, 39.8, 48.7, 44.3)),
            DataColumn("g2", "Post-Dose (Day 28)", listOf(28.4, 24.9, 35.1, 31.0, 27.6, 33.2, 29.8))
        ),
        graphConfig = GraphConfig(
            graphType = GraphType.BEFORE_AFTER,
            title = "Serum Biomarker — Matched Subjects",
            xAxisLabel = "Timepoint",
            yAxisLabel = "Concentration (ng/mL)",
            errorBarType = ErrorBarType.SD,
            palette = ColorPalette.NATURE_JOURNAL,
            startYAtZero = false
        )
    )

    val anovaFourGroup: BioProject = BioProject(
        projectName = "In Vivo Dose Study (4-Group ANOVA)",
        experimentType = ExperimentType.MULTI_GROUP,
        isPaired = false,
        columns = listOf(
            DataColumn("g1", "Vehicle", listOf(118.4, 125.1, 112.8, 130.2, 121.5, 116.9)),
            DataColumn("g2", "Low (1 mg/kg)", listOf(109.2, 114.6, 102.3, 117.0, 106.8, 111.5)),
            DataColumn("g3", "Mid (5 mg/kg)", listOf(76.5, 82.1, 71.4, 85.0, 79.3, 74.8)),
            DataColumn("g4", "High (25 mg/kg)", listOf(42.3, 48.7, 39.5, 51.2, 44.8, 46.1))
        ),
        graphConfig = GraphConfig(
            graphType = GraphType.BAR_WITH_DOTS,
            title = "Plasma IL-6 Reduction Across Doses",
            xAxisLabel = "Dose Cohort",
            yAxisLabel = "IL-6 Concentration (pg/mL)",
            errorBarType = ErrorBarType.SD,
            palette = ColorPalette.OKABE_ITO,
            startYAtZero = true
        )
    )

    val doseResponseIc50: BioProject = BioProject(
        projectName = "Cell Viability IC50 (4PL Curve)",
        experimentType = ExperimentType.XY_CURVE,
        isPaired = false,
        columns = listOf(
            DataColumn("x", "Log10 [Drug, M]", listOf(-9.0, -8.0, -7.0, -6.5, -6.0, -5.5, -5.0, -4.0)),
            DataColumn("y1", "Replicate 1 (%)", listOf(99.2, 96.5, 84.1, 68.5, 47.2, 26.8, 14.5, 4.8)),
            DataColumn("y2", "Replicate 2 (%)", listOf(101.4, 94.8, 81.9, 64.0, 51.6, 30.1, 16.2, 6.1)),
            DataColumn("y3", "Replicate 3 (%)", listOf(97.8, 98.1, 86.4, 71.2, 49.0, 24.9, 13.8, 5.2))
        ),
        graphConfig = GraphConfig(
            graphType = GraphType.XY_CURVE_FIT,
            title = "Inhibitor Cytotoxicity Dose-Response (4PL)",
            xAxisLabel = "Log10 [Compound, M]",
            yAxisLabel = "Cell Viability (% of Control)",
            errorBarType = ErrorBarType.SD,
            palette = ColorPalette.NATURE_JOURNAL,
            startYAtZero = true,
            showIc50GuideLine = true
        )
    )

    val mouseSurvivalKm: BioProject = BioProject(
        projectName = "Mouse Survival (Kaplan-Meier)",
        experimentType = ExperimentType.SURVIVAL,
        columns = emptyList(),
        survivalGroupNames = listOf("Vehicle (n=10)", "AAV Therapy (n=10)"),
        survivalEntries = listOf(
            // Group 0: Vehicle
            SurvivalEntry(0, 14.0, true),
            SurvivalEntry(0, 18.0, true),
            SurvivalEntry(0, 21.0, true),
            SurvivalEntry(0, 24.0, true),
            SurvivalEntry(0, 27.0, true),
            SurvivalEntry(0, 30.0, true),
            SurvivalEntry(0, 33.0, true),
            SurvivalEntry(0, 36.0, false), // censored
            SurvivalEntry(0, 40.0, true),
            SurvivalEntry(0, 44.0, true),
            // Group 1: Gene Therapy
            SurvivalEntry(1, 28.0, true),
            SurvivalEntry(1, 39.0, true),
            SurvivalEntry(1, 46.0, false), // censored
            SurvivalEntry(1, 52.0, true),
            SurvivalEntry(1, 60.0, false),
            SurvivalEntry(1, 68.0, true),
            SurvivalEntry(1, 75.0, false),
            SurvivalEntry(1, 84.0, false),
            SurvivalEntry(1, 90.0, false),
            SurvivalEntry(1, 90.0, false)
        ),
        graphConfig = GraphConfig(
            graphType = GraphType.KAPLAN_MEIER,
            title = "Kaplan-Meier Survival Curve",
            xAxisLabel = "Days Post-Injection",
            yAxisLabel = "Survival Probability (%)",
            palette = ColorPalette.OKABE_ITO,
            startYAtZero = true
        )
    )

    val contingencyResponder: BioProject = BioProject(
        projectName = "Responder Rate (2x2 Contingency)",
        experimentType = ExperimentType.CONTINGENCY,
        columns = emptyList(),
        contingency = ContingencyTable2x2(
            row1Label = "Placebo",
            row2Label = "Treated",
            col1Label = "Responder",
            col2Label = "Non-Responder",
            a = 4,
            b = 16,
            c = 15,
            d = 5
        ),
        graphConfig = GraphConfig(
            graphType = GraphType.CONTINGENCY_STACKED,
            title = "Clinical / Phenotypic Responder Rate",
            xAxisLabel = "Cohort",
            yAxisLabel = "Percentage of Subjects (%)",
            palette = ColorPalette.OKABE_ITO,
            startYAtZero = true
        )
    )

    val allTemplates: List<BioProject> = listOf(
        qpcrTwoGroup,
        pairedPrePost,
        anovaFourGroup,
        doseResponseIc50,
        mouseSurvivalKm,
        contingencyResponder
    )
}
