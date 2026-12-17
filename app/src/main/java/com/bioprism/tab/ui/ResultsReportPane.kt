package com.bioprism.tab.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bioprism.tab.model.BioProject
import com.bioprism.tab.model.ExperimentType
import com.bioprism.tab.model.StatTestChoice
import com.bioprism.tab.stats.BioStatsEngine
import com.bioprism.tab.stats.FullAnalysisReport
import com.bioprism.tab.stats.MathSpecialFunctions
import kotlin.math.pow

@Composable
fun ResultsReportPane(
    project: BioProject,
    report: FullAnalysisReport,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var unknownYInput by remember { mutableStateOf("50") }
    var unknownXInput by remember { mutableStateOf("-6.0") }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Statistical Results & Plain-English Report", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        // Hero Verdict Banner
        val isSig = !report.primaryPValue.isNaN() && report.primaryPValue < project.alpha
        val bannerBg = if (isSig) Color(0xFFECFDF5) else Color(0xFFF3F4F6)
        val accent = if (isSig) Color(0xFF047857) else Color(0xFF4B5563)

        Card(
            colors = CardDefaults.cardColors(containerColor = bannerBg),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(report.appliedTest.label, style = MaterialTheme.typography.labelLarge, color = accent, fontWeight = FontWeight.Bold)
                    AssistChip(
                        onClick = {},
                        label = { Text("${MathSpecialFunctions.formatPValue(report.primaryPValue)}  (${report.primaryStars})", fontWeight = FontWeight.Bold) }
                    )
                }
                Text(report.plainEnglishVerdict, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                Text(report.biologicalTakeaway, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF1F2937))
            }
        }

        // Key Parameters & Metrics
        if (report.secondaryMetrics.isNotEmpty()) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Detailed Test Parameters", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(report.primaryStatName, style = MaterialTheme.typography.bodySmall)
                        Text(BioStatsEngine.fmt(report.primaryStatValue, 4), fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    report.secondaryMetrics.forEach { (k, v) ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(k, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(v, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }

        // Standard Curve / Dose-Response Unknown Interpolation Tool!
        if (project.experimentType == ExperimentType.XY_CURVE && (report.fourPlFit != null || report.linearFit != null)) {
            ElevatedCard(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Interpolate Unknowns from Fitted Curve", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Enter a measured Y signal (e.g., 50% viability or ELISA OD) to solve for unknown X, or enter X to predict Y.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val use4Pl = report.appliedTest == StatTestChoice.FOUR_PL_DOSE_RESPONSE && report.fourPlFit != null
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = unknownYInput,
                            onValueChange = { unknownYInput = it },
                            label = { Text("Known Y") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        val solvedX = unknownYInput.toDoubleOrNull()?.let { yVal ->
                            if (use4Pl) report.fourPlFit!!.interpolateXFromY(yVal) else report.linearFit!!.interpolateX(yVal)
                        } ?: Double.NaN
                        Column(modifier = Modifier.weight(1.3f)) {
                            Text("Interpolated X:", style = MaterialTheme.typography.labelSmall)
                            Text(
                                if (solvedX.isNaN()) "Out of curve range" else "${BioStatsEngine.fmt(solvedX, 4)} (10^X = ${BioStatsEngine.formatScientific(10.0.pow(solvedX))})",
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = unknownXInput,
                            onValueChange = { unknownXInput = it },
                            label = { Text("Known X") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        val predY = unknownXInput.toDoubleOrNull()?.let { xVal ->
                            if (use4Pl) report.fourPlFit!!.predictY(xVal) else report.linearFit!!.predictY(xVal)
                        } ?: Double.NaN
                        Column(modifier = Modifier.weight(1.3f)) {
                            Text("Predicted Y:", style = MaterialTheme.typography.labelSmall)
                            Text(
                                if (predY.isNaN()) "Invalid X" else BioStatsEngine.fmt(predY, 3),
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Pairwise Multiple Comparisons Table
        if (report.pairwiseComparisons.isNotEmpty()) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pairwise Comparisons (Adjusted for Multiple Testing)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    report.pairwiseComparisons.forEach { pair ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${pair.groupAName} vs. ${pair.groupBName}", fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Diff = ${BioStatsEngine.fmt(pair.diffOrStat, 2)} | Adj. ${MathSpecialFunctions.formatPValue(pair.adjustedP)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Badge(
                                containerColor = if (pair.adjustedP < project.alpha) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    pair.stars,
                                    color = if (pair.adjustedP < project.alpha) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Descriptive Statistics Table
        if (report.descriptives.isNotEmpty()) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Group Descriptive Statistics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    report.descriptives.forEach { d ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${d.groupName}  (n = ${d.n})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Mean ± SD: ${BioStatsEngine.fmt(d.mean)} ± ${BioStatsEngine.fmt(d.sd)}   |   SEM: ${BioStatsEngine.fmt(d.sem)}   |   95% CI: [${BioStatsEngine.fmt(d.ci95Low)}, ${BioStatsEngine.fmt(d.ci95High)}]",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                "Median: ${BioStatsEngine.fmt(d.median)} (IQR: ${BioStatsEngine.fmt(d.q1)}–${BioStatsEngine.fmt(d.q3)})   |   Range: ${BioStatsEngine.fmt(d.min)}–${BioStatsEngine.fmt(d.max)}   |   CV: ${BioStatsEngine.fmt(d.cvPercent, 1)}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Copy-Ready Publication Methods Paragraph
        if (report.methodsParagraph.isNotBlank()) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Copy-Ready Methods Paragraph (Paper / Thesis)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        FilledTonalButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(report.methodsParagraph))
                                Toast.makeText(context, "Methods text copied to clipboard!", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                    }
                    Text(report.methodsParagraph, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
