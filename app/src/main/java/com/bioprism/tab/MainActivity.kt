package com.bioprism.tab

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bioprism.tab.graph.ExportManager
import com.bioprism.tab.io.ProjectCsvIo
import com.bioprism.tab.model.*
import com.bioprism.tab.stats.BioStatsEngine
import com.bioprism.tab.ui.*
import java.io.BufferedReader
import java.io.InputStreamReader

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val sizeClass = calculateWindowSizeClass(this)
            val isTabletExpanded = sizeClass.widthSizeClass >= WindowWidthSizeClass.Medium

            BioPrismTheme {
                BioPrismApp(isTabletExpanded = isTabletExpanded)
            }
        }
    }
}

@Composable
fun BioPrismTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) {
            darkColorScheme(primary = Color(0xFF5EEAD4), secondary = Color(0xFF38BDF8))
        } else {
            lightColorScheme(primary = Color(0xFF0F4C5C), secondary = Color(0xFF0D9488))
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private enum class WorkspaceTab(val label: String, val icon: ImageVector) {
    DATA("Data", Icons.Rounded.TableChart),
    WIZARD("Smart Guide", Icons.Rounded.AutoAwesome),
    RESULTS("Results", Icons.Rounded.Analytics),
    GRAPH("Graph & Export", Icons.Rounded.BarChart)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BioPrismApp(isTabletExpanded: Boolean) {
    val context = LocalContext.current
    var project by remember { mutableStateOf(SampleDatasets.anovaFourGroup) }
    var activeTab by remember { mutableStateOf(WorkspaceTab.DATA) }

    // Live-linked Prism analysis — updates instantly on every data edit!
    val report = remember(project) { BioStatsEngine.analyze(project) }

    // SAF Launchers for Import CSV & Export PNG / SVG / PDF / CSV
    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream)).readText()
                }.orEmpty()
                val cols = ProjectCsvIo.parseColumnsFromDelimitedText(text)
                if (cols.isNotEmpty()) {
                    val expType = when {
                        project.experimentType == ExperimentType.XY_CURVE -> ExperimentType.XY_CURVE
                        cols.size == 2 -> ExperimentType.TWO_GROUP
                        cols.size >= 3 -> ExperimentType.MULTI_GROUP
                        else -> project.experimentType
                    }
                    project = project.copy(
                        experimentType = expType,
                        columns = cols,
                        selectedTest = StatTestChoice.AUTO_RECOMMENDED
                    )
                    Toast.makeText(context, "Imported ${cols.size} columns from CSV", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { err ->
                Toast.makeText(context, "CSV import failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ExportManager.exportPng300Dpi(out, project, report)
                }
                Toast.makeText(context, "Saved 300 DPI PNG figure!", Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(context, "PNG export failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    val exportSvgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/svg+xml")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val svg = ExportManager.generateSvg(project, report)
                context.contentResolver.openOutputStream(uri)?.use { it.write(svg.toByteArray(Charsets.UTF_8)) }
                Toast.makeText(context, "Saved publication Vector SVG!", Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(context, "SVG export failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ExportManager.exportPdfReport(out, project, report)
                }
                Toast.makeText(context, "Saved PDF Summary Report!", Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(context, "PDF export failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ProjectCsvIo.exportProjectToCsv(project)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                Toast.makeText(context, "Exported data table as CSV!", Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(context, "CSV export failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    val safeFileBase = project.projectName.replace(Regex("[^A-Za-z0-9_\\-]"), "_")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("BioPrism Tab", fontWeight = FontWeight.Bold)
                        Text(
                            "${project.projectName}  •  100% Offline Biostatistics",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { exportPngLauncher.launch("${safeFileBase}_300dpi.png") },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Image, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save PNG")
                    }
                    Button(
                        onClick = { exportPdfLauncher.launch("${safeFileBase}_Report.pdf") },
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF Report")
                    }
                }
            )
        },
        bottomBar = {
            if (!isTabletExpanded) {
                NavigationBar {
                    WorkspaceTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Galaxy Tab S12+ Landscape Navigation Rail
            if (isTabletExpanded) {
                NavigationRail {
                    Spacer(Modifier.height(12.dp))
                    WorkspaceTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
                VerticalDivider()
            }

            // Main Adaptive Split-Pane Content
            if (isTabletExpanded) {
                val leftWeight = if (activeTab == WorkspaceTab.GRAPH) 0.40f else 0.50f
                val rightWeight = 1f - leftWeight

                Row(modifier = Modifier.fillMaxSize()) {
                    // Left Interactive Workspace Pane
                    Box(
                        modifier = Modifier
                            .weight(leftWeight)
                            .fillMaxHeight()
                    ) {
                        when (activeTab) {
                            WorkspaceTab.DATA -> DataWorkspacePane(
                                project = project,
                                onProjectChange = { project = it },
                                onImportCsvClick = { importCsvLauncher.launch(arrayOf("text/*", "text/csv", "application/octet-stream")) },
                                modifier = Modifier.fillMaxSize()
                            )
                            WorkspaceTab.WIZARD -> SmartWizardPane(
                                project = project,
                                report = report,
                                onProjectChange = { project = it },
                                modifier = Modifier.fillMaxSize()
                            )
                            WorkspaceTab.RESULTS -> ResultsReportPane(
                                project = project,
                                report = report,
                                modifier = Modifier.fillMaxSize()
                            )
                            WorkspaceTab.GRAPH -> GraphCustomizationPane(
                                project = project,
                                onProjectChange = { project = it },
                                onExportPngClick = { exportPngLauncher.launch("${safeFileBase}_300dpi.png") },
                                onExportSvgClick = { exportSvgLauncher.launch("${safeFileBase}.svg") },
                                onExportPdfClick = { exportPdfLauncher.launch("${safeFileBase}_Report.pdf") },
                                onExportCsvClick = { exportCsvLauncher.launch("${safeFileBase}.csv") },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    VerticalDivider()

                    // Persistent Right Live-Linked Prism Graph Canvas (Samsung Galaxy Tab S12+ Split View)
                    Column(
                        modifier = Modifier
                            .weight(rightWeight)
                            .fillMaxHeight()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LivePrismGraphCard(
                            project = project,
                            report = report,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        // Compact Plain-English Takeaway Bar beneath the live graph
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(report.plainEnglishVerdict, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                Text(report.biologicalTakeaway, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } else {
                // Compact / Split-Screen Multi-Window Layout
                when (activeTab) {
                    WorkspaceTab.DATA -> DataWorkspacePane(
                        project = project,
                        onProjectChange = { project = it },
                        onImportCsvClick = { importCsvLauncher.launch(arrayOf("text/*", "text/csv")) },
                        modifier = Modifier.fillMaxSize()
                    )
                    WorkspaceTab.WIZARD -> SmartWizardPane(project, report, { project = it }, Modifier.fillMaxSize())
                    WorkspaceTab.RESULTS -> ResultsReportPane(project, report, Modifier.fillMaxSize())
                    WorkspaceTab.GRAPH -> Column(modifier = Modifier.fillMaxSize()) {
                        LivePrismGraphCard(project, report, Modifier.fillMaxWidth().height(320.dp).padding(12.dp))
                        GraphCustomizationPane(
                            project = project,
                            onProjectChange = { project = it },
                            onExportPngClick = { exportPngLauncher.launch("${safeFileBase}_300dpi.png") },
                            onExportSvgClick = { exportSvgLauncher.launch("${safeFileBase}.svg") },
                            onExportPdfClick = { exportPdfLauncher.launch("${safeFileBase}_Report.pdf") },
                            onExportCsvClick = { exportCsvLauncher.launch("${safeFileBase}.csv") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
