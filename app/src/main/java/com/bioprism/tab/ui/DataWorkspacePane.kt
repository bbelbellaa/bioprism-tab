package com.bioprism.tab.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bioprism.tab.io.ProjectCsvIo
import com.bioprism.tab.model.*

@Composable
fun DataWorkspacePane(
    project: BioProject,
    onProjectChange: (BioProject) -> Unit,
    onImportCsvClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var showTemplatesMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Data Table", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    project.experimentType.biologicalExamples,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                FilledTonalButton(onClick = { showTemplatesMenu = true }) {
                    Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lab Examples")
                }
                DropdownMenu(
                    expanded = showTemplatesMenu,
                    onDismissRequest = { showTemplatesMenu = false }
                ) {
                    SampleDatasets.allTemplates.forEach { sample ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(sample.projectName, fontWeight = FontWeight.SemiBold)
                                    Text(sample.experimentType.title, style = MaterialTheme.typography.labelSmall)
                                }
                            },
                            onClick = {
                                onProjectChange(sample)
                                showTemplatesMenu = false
                            }
                        )
                    }
                }
            }
        }

        // Experiment Type Selector Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExperimentType.entries.forEach { expType ->
                FilterChip(
                    selected = project.experimentType == expType,
                    onClick = {
                        if (project.experimentType != expType) {
                            val matchingSample = SampleDatasets.allTemplates.firstOrNull { it.experimentType == expType }
                            if (matchingSample != null) {
                                onProjectChange(matchingSample)
                            }
                        }
                    },
                    label = { Text(expType.shortLabel) }
                )
            }
        }

        // Toolbar: Import CSV, Paste from Excel/Sheets, Paired Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onImportCsvClick) {
                Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import CSV")
            }
            if (project.experimentType in listOf(ExperimentType.TWO_GROUP, ExperimentType.MULTI_GROUP, ExperimentType.XY_CURVE)) {
                OutlinedButton(onClick = { showPasteDialog = true }) {
                    Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste Table")
                }
            }
            if (project.experimentType == ExperimentType.TWO_GROUP) {
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Paired / Matched", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = project.isPaired,
                        onCheckedChange = { paired ->
                            val newGraph = if (paired) GraphType.BEFORE_AFTER else GraphType.BAR_WITH_DOTS
                            onProjectChange(
                                project.copy(
                                    isPaired = paired,
                                    selectedTest = StatTestChoice.AUTO_RECOMMENDED,
                                    graphConfig = project.graphConfig.copy(graphType = newGraph)
                                )
                            )
                        }
                    )
                }
            }
        }

        HorizontalDivider()

        // Specialized Editors by Experiment Type
        when (project.experimentType) {
            ExperimentType.CONTINGENCY -> ContingencyTableEditor(project, onProjectChange)
            ExperimentType.SURVIVAL -> SurvivalTableEditor(project, onProjectChange)
            else -> ColumnSpreadsheetEditor(project, onProjectChange)
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste from Excel, Google Sheets, or Prism") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste tab- or comma-separated columns (first row can be group headers):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = { pasteText = it },
                        placeholder = { Text("Control,Treated\n1.2,2.5\n1.0,2.8\n1.1,2.4") },
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = ProjectCsvIo.parseColumnsFromDelimitedText(pasteText)
                    if (parsed.isNotEmpty()) {
                        val inferredType = when {
                            project.experimentType == ExperimentType.XY_CURVE -> ExperimentType.XY_CURVE
                            parsed.size == 2 -> ExperimentType.TWO_GROUP
                            parsed.size >= 3 -> ExperimentType.MULTI_GROUP
                            else -> project.experimentType
                        }
                        onProjectChange(
                            project.copy(
                                experimentType = inferredType,
                                columns = parsed,
                                selectedTest = StatTestChoice.AUTO_RECOMMENDED
                            )
                        )
                    }
                    showPasteDialog = false
                }) { Text("Load Data") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ColumnSpreadsheetEditor(
    project: BioProject,
    onProjectChange: (BioProject) -> Unit
) {
    val cols = project.columns
    val rowCount = (cols.maxOfOrNull { it.values.size } ?: 5).coerceAtLeast(5)

    // Add Row / Add Group controls
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = {
                val updated = cols.map { it.copy(values = it.values + listOf(null)) }
                onProjectChange(project.copy(columns = updated))
            }
        ) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Add Row")
        }
        if (project.experimentType != ExperimentType.TWO_GROUP || cols.size < 2) {
            FilledTonalButton(
                onClick = {
                    val label = if (project.experimentType == ExperimentType.XY_CURVE) {
                        "Replicate ${cols.size}"
                    } else {
                        "Group ${cols.size + 1}"
                    }
                    val newCol = DataColumn("col_${cols.size + 1}_${System.currentTimeMillis()}", label, List(rowCount) { null })
                    onProjectChange(project.copy(columns = cols + newCol))
                }
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (project.experimentType == ExperimentType.XY_CURVE) "Add Y Replicate" else "Add Group")
            }
        }
    }

    // Horizontally scrollable Spreadsheet Grid (S-Pen & Touch friendly cell widths)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            // Column Header Row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("#", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                cols.forEachIndexed { colIdx, col ->
                    var headerText by remember(col.id, col.name) { mutableStateOf(col.name) }
                    Row(
                        modifier = Modifier
                            .width(136.dp)
                            .padding(horizontal = 3.dp, vertical = 4.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = headerText,
                            onValueChange = { updatedName ->
                                headerText = updatedName
                                val newCols = cols.toMutableList()
                                newCols[colIdx] = col.copy(name = updatedName)
                                onProjectChange(project.copy(columns = newCols))
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        if (cols.size > 2) {
                            IconButton(
                                onClick = {
                                    val newCols = cols.toMutableList().apply { removeAt(colIdx) }
                                    onProjectChange(project.copy(columns = newCols))
                                },
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove group", modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Numeric Rows
            for (r in 0 until rowCount) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.background(if (r % 2 == 0) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier.width(42.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${r + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    cols.forEachIndexed { colIdx, col ->
                        val cellVal = col.values.getOrNull(r)
                        var textVal by remember(col.id, r, cellVal) {
                            mutableStateOf(cellVal?.let { formatCell(it) } ?: "")
                        }
                        Box(
                            modifier = Modifier
                                .width(136.dp)
                                .padding(3.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            BasicTextField(
                                value = textVal,
                                onValueChange = { input ->
                                    textVal = input
                                    val parsed = input.trim().replace(',', '.').toDoubleOrNull()
                                    val newVals = col.values.toMutableList()
                                    while (newVals.size <= r) newVals.add(null)
                                    newVals[r] = parsed
                                    val newCols = cols.toMutableList()
                                    newCols[colIdx] = col.copy(values = newVals)
                                    onProjectChange(project.copy(columns = newCols))
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurvivalTableEditor(
    project: BioProject,
    onProjectChange: (BioProject) -> Unit
) {
    val g0 = project.survivalGroupNames.getOrElse(0) { "Control" }
    val g1 = project.survivalGroupNames.getOrElse(1) { "Treated" }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = g0,
            onValueChange = { onProjectChange(project.copy(survivalGroupNames = listOf(it, g1))) },
            label = { Text("Cohort 1 Name") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = g1,
            onValueChange = { onProjectChange(project.copy(survivalGroupNames = listOf(g0, it))) },
            label = { Text("Cohort 2 Name") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = {
            onProjectChange(project.copy(survivalEntries = project.survivalEntries + SurvivalEntry(0, 30.0, true)))
        }) { Text("+ Add $g0 Subject") }
        FilledTonalButton(onClick = {
            onProjectChange(project.copy(survivalEntries = project.survivalEntries + SurvivalEntry(1, 50.0, false)))
        }) { Text("+ Add $g1 Subject") }
    }

    Text(
        "Tip: 'Event' = death or endpoint reached (1); 'Censored' = still alive at end of study or removed early (0).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    project.survivalEntries.forEachIndexed { idx, entry ->
        var timeTxt by remember(idx, entry.time) { mutableStateOf(formatCell(entry.time)) }
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = entry.groupIndex == 0,
                    onClick = {
                        val updated = project.survivalEntries.toMutableList()
                        updated[idx] = entry.copy(groupIndex = if (entry.groupIndex == 0) 1 else 0)
                        onProjectChange(project.copy(survivalEntries = updated))
                    },
                    label = { Text(if (entry.groupIndex == 0) g0.take(12) else g1.take(12)) }
                )
                OutlinedTextField(
                    value = timeTxt,
                    onValueChange = { s ->
                        timeTxt = s
                        s.toDoubleOrNull()?.let { t ->
                            val updated = project.survivalEntries.toMutableList()
                            updated[idx] = entry.copy(time = t.coerceAtLeast(0.0))
                            onProjectChange(project.copy(survivalEntries = updated))
                        }
                    },
                    label = { Text("Time") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(105.dp)
                )
                FilterChip(
                    selected = entry.eventOccurred,
                    onClick = {
                        val updated = project.survivalEntries.toMutableList()
                        updated[idx] = entry.copy(eventOccurred = !entry.eventOccurred)
                        onProjectChange(project.copy(survivalEntries = updated))
                    },
                    label = { Text(if (entry.eventOccurred) "Event (1)" else "Censored (0)") }
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    val updated = project.survivalEntries.toMutableList().apply { removeAt(idx) }
                    onProjectChange(project.copy(survivalEntries = updated))
                }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete subject")
                }
            }
        }
    }
}

@Composable
private fun ContingencyTableEditor(
    project: BioProject,
    onProjectChange: (BioProject) -> Unit
) {
    val c = project.contingency
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("2x2 Contingency Counts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = c.col1Label,
                    onValueChange = { onProjectChange(project.copy(contingency = c.copy(col1Label = it))) },
                    label = { Text("Outcome 1 (Positive)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = c.col2Label,
                    onValueChange = { onProjectChange(project.copy(contingency = c.copy(col2Label = it))) },
                    label = { Text("Outcome 2 (Negative)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = c.row1Label,
                    onValueChange = { onProjectChange(project.copy(contingency = c.copy(row1Label = it))) },
                    label = { Text("Group 1") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
                IntCountField(c.col1Label, c.a, { onProjectChange(project.copy(contingency = c.copy(a = it))) }, Modifier.weight(1f))
                IntCountField(c.col2Label, c.b, { onProjectChange(project.copy(contingency = c.copy(b = it))) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = c.row2Label,
                    onValueChange = { onProjectChange(project.copy(contingency = c.copy(row2Label = it))) },
                    label = { Text("Group 2") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
                IntCountField(c.col1Label, c.c, { onProjectChange(project.copy(contingency = c.copy(c = it))) }, Modifier.weight(1f))
                IntCountField(c.col2Label, c.d, { onProjectChange(project.copy(contingency = c.copy(d = it))) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun IntCountField(label: String, value: Int, onChange: (Int) -> Unit, modifier: Modifier) {
    var txt by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = txt,
        onValueChange = { s ->
            txt = s
            s.toIntOrNull()?.let { onChange(it.coerceAtLeast(0)) }
        },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

private fun formatCell(v: Double): String =
    if (kotlin.math.abs(v - kotlin.math.round(v)) < 1e-9) v.toLong().toString() else v.toString()
