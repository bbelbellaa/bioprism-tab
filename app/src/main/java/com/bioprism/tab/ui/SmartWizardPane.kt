package com.bioprism.tab.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bioprism.tab.model.*
import com.bioprism.tab.stats.CheckStatus
import com.bioprism.tab.stats.FullAnalysisReport

@Composable
fun SmartWizardPane(
    project: BioProject,
    report: FullAnalysisReport,
    onProjectChange: (BioProject) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Smart Statistics Assistant", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "Designed for biologists — BioPrism automatically checks your data assumptions and explains which test fits your experiment best.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Hero Recommendation Card
        ElevatedCard(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Recommended Test", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Text(report.recommendedTest.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(report.recommendationReason, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Traffic-Light Assumption Checks
        Text("Automatic Data Health Checks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        report.assumptionChecks.forEach { check ->
            val (icon, tint, bg) = when (check.status) {
                CheckStatus.PASS -> Triple(Icons.Rounded.CheckCircle, Color(0xFF15803D), Color(0xFFDCFCE7))
                CheckStatus.CAUTION -> Triple(Icons.Rounded.Warning, Color(0xFFB45309), Color(0xFFFEF3C7))
                CheckStatus.FAIL -> Triple(Icons.Rounded.ErrorOutline, Color(0xFFB91C1C), Color(0xFFFEE2E2))
                CheckStatus.INFO -> Triple(Icons.Rounded.Info, Color(0xFF0369A1), Color(0xFFE0F2FE))
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = bg),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 2.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(check.title, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                        Text(check.plainExplanation, style = MaterialTheme.typography.bodySmall, color = Color(0xFF1F2937))
                        if (check.technicalDetail.isNotBlank()) {
                            Text(check.technicalDetail, style = MaterialTheme.typography.labelSmall, color = Color(0xFF4B5563))
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        // Interactive Test Selector (Filtered to valid tests for this ExperimentType)
        Text("Choose or Override Statistical Test", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val availableTests = when (project.experimentType) {
            ExperimentType.TWO_GROUP -> listOf(
                StatTestChoice.AUTO_RECOMMENDED,
                StatTestChoice.WELCH_T,
                StatTestChoice.STUDENT_T,
                StatTestChoice.PAIRED_T,
                StatTestChoice.MANN_WHITNEY,
                StatTestChoice.WILCOXON
            )
            ExperimentType.MULTI_GROUP -> listOf(
                StatTestChoice.AUTO_RECOMMENDED,
                StatTestChoice.ONE_WAY_ANOVA,
                StatTestChoice.WELCH_ANOVA,
                StatTestChoice.KRUSKAL_WALLIS
            )
            ExperimentType.XY_CURVE -> listOf(
                StatTestChoice.AUTO_RECOMMENDED,
                StatTestChoice.FOUR_PL_DOSE_RESPONSE,
                StatTestChoice.LINEAR_REGRESSION
            )
            ExperimentType.SURVIVAL -> listOf(StatTestChoice.LOG_RANK_SURVIVAL)
            ExperimentType.CONTINGENCY -> listOf(StatTestChoice.FISHER_EXACT)
        }

        availableTests.forEach { testOption ->
            val selected = project.selectedTest == testOption
            OutlinedCard(
                onClick = {
                    val autoPaired = testOption == StatTestChoice.PAIRED_T || testOption == StatTestChoice.WILCOXON
                    onProjectChange(
                        project.copy(
                            selectedTest = testOption,
                            isPaired = if (project.experimentType == ExperimentType.TWO_GROUP && testOption != StatTestChoice.AUTO_RECOMMENDED) autoPaired else project.isPaired
                        )
                    )
                },
                colors = CardDefaults.outlinedCardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Column {
                        Text(
                            text = if (testOption == StatTestChoice.AUTO_RECOMMENDED) {
                                "${testOption.label} → ${report.recommendedTest.label}"
                            } else testOption.label,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(testOption.plainSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        HorizontalDivider()

        // Quick Biologist Mini-Glossary
        Text("Quick Biologist Cheat-Sheet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        GlossaryCard(
            "Parametric vs. Nonparametric?",
            "Parametric tests (t-test, ANOVA) compare means and assume data roughly follow a bell curve. Nonparametric tests (Mann-Whitney, Kruskal-Wallis) rank values from lowest to highest — safer when data are skewed, have outliers, or are fold-changes."
        )
        GlossaryCard(
            "SD vs. SEM Error Bars?",
            "SD shows real biological scatter among your animals or wells (preferred by Nature/Cell/Prism). SEM shrinks as you add replicates and reflects uncertainty in the mean, not individual variation."
        )
        GlossaryCard(
            "What does a P-value actually mean?",
            "If there were truly NO real difference between groups, p is the chance of seeing a difference this large by random luck alone. By convention, p < 0.05 (*) is called statistically significant — always check effect size (fold change / Cohen's d) too!"
        )
    }
}

@Composable
private fun GlossaryCard(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.HelpOutline, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            }
            Text(body, style = MaterialTheme.typography.bodySmall)
        }
    }
}
