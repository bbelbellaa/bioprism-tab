package com.bioprism.tab.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bioprism.tab.graph.PrismGraphRenderer
import com.bioprism.tab.model.*
import com.bioprism.tab.stats.FullAnalysisReport
import com.bioprism.tab.stats.MathSpecialFunctions

@Composable
fun LivePrismGraphCard(
    project: BioProject,
    report: FullAnalysisReport,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier,
        colors = CardDefaults.elevatedCardColors(containerColor = Color.White)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Prism Status Bar above graph
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${report.appliedTest.label}  •  ${MathSpecialFunctions.formatPValue(report.primaryPValue)} (${report.primaryStars})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Live Linked Preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(8.dp)
            ) {
                PrismGraphRenderer.draw(
                    canvas = drawContext.canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    project = project,
                    report = report
                )
            }
        }
    }
}

@Composable
fun GraphCustomizationPane(
    project: BioProject,
    onProjectChange: (BioProject) -> Unit,
    onExportPngClick: () -> Unit,
    onExportSvgClick: () -> Unit,
    onExportPdfClick: () -> Unit,
    onExportCsvClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cfg = project.graphConfig

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Graph Style & Publication Export", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        // Publication Export Buttons
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Export Publication Figures & Data", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = onExportPngClick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Image, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("300 DPI PNG")
                    }
                    Button(onClick = onExportSvgClick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Code, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Vector SVG")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(onClick = onExportPdfClick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF Report")
                    }
                    OutlinedButton(onClick = onExportCsvClick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export CSV")
                    }
                }
            }
        }

        // Graph Type Selector (for 2-group & multi-group)
        if (project.experimentType == ExperimentType.TWO_GROUP || project.experimentType == ExperimentType.MULTI_GROUP) {
            Text("Plot Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val types = listOf(
                GraphType.BAR_WITH_DOTS,
                GraphType.SCATTER_ERROR,
                GraphType.BOX_WHISKER,
                GraphType.VIOLIN_DOTS
            ) + if (project.experimentType == ExperimentType.TWO_GROUP) listOf(GraphType.BEFORE_AFTER) else emptyList()

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                types.forEach { gt ->
                    FilterChip(
                        selected = cfg.graphType == gt,
                        onClick = { onProjectChange(project.copy(graphConfig = cfg.copy(graphType = gt))) },
                        label = { Text(gt.label) }
                    )
                }
            }

            // Error Bar Type
            Text("Error Bars", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ErrorBarType.entries.forEach { eb ->
                    FilterChip(
                        selected = cfg.errorBarType == eb,
                        onClick = { onProjectChange(project.copy(graphConfig = cfg.copy(errorBarType = eb))) },
                        label = { Text(eb.label) }
                    )
                }
            }
            Text(cfg.errorBarType.explanation, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Color Palette Selector
        Text("Scientific Color Palette", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        ColorPalette.entries.forEach { pal ->
            val selected = cfg.palette == pal
            OutlinedCard(
                onClick = { onProjectChange(project.copy(graphConfig = cfg.copy(palette = pal))) },
                colors = CardDefaults.outlinedCardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(pal.label, style = MaterialTheme.typography.bodySmall, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        pal.hexColors.take(4).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(Color(hex), CircleShape)
                                    .border(1.dp, Color.Black.copy(alpha = 0.25f), CircleShape)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        // Title & Axis Labels
        Text("Titles & Labels", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = cfg.title,
            onValueChange = { onProjectChange(project.copy(graphConfig = cfg.copy(title = it))) },
            label = { Text("Graph Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = cfg.xAxisLabel,
                onValueChange = { onProjectChange(project.copy(graphConfig = cfg.copy(xAxisLabel = it))) },
                label = { Text("X-Axis Label") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = cfg.yAxisLabel,
                onValueChange = { onProjectChange(project.copy(graphConfig = cfg.copy(yAxisLabel = it))) },
                label = { Text("Y-Axis Label") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        // Visual Toggles
        ToggleOption("Show Individual Data Points", cfg.showIndividualPoints) {
            onProjectChange(project.copy(graphConfig = cfg.copy(showIndividualPoints = it)))
        }
        ToggleOption("Show Significance Brackets & Stars (*)", cfg.showSignificanceStars) {
            onProjectChange(project.copy(graphConfig = cfg.copy(showSignificanceStars = it)))
        }
        ToggleOption("Start Y-Axis at Zero", cfg.startYAtZero) {
            onProjectChange(project.copy(graphConfig = cfg.copy(startYAtZero = it)))
        }
        ToggleOption("Show Subtle Horizontal Gridlines", cfg.showGridLines) {
            onProjectChange(project.copy(graphConfig = cfg.copy(showGridLines = it)))
        }

        // Font & Dot Size Sliders
        Text("Label Scale (${String.format("%.1fx", cfg.fontScale)})", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = cfg.fontScale,
            onValueChange = { onProjectChange(project.copy(graphConfig = cfg.copy(fontScale = it))) },
            valueRange = 0.75f..1.4f
        )
        Text("Data Point Size (${String.format("%.1f", cfg.pointRadiusDp)})", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = cfg.pointRadiusDp,
            onValueChange = { onProjectChange(project.copy(graphConfig = cfg.copy(pointRadiusDp = it))) },
            valueRange = 3f..9f
        )
    }
}

@Composable
private fun ToggleOption(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
