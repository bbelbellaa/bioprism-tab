package com.bioprism.tab.io

import com.bioprism.tab.model.*

object ProjectCsvIo {

    /**
     * Parses CSV or TSV (pasted directly from Excel, Google Sheets, or Prism).
     * Automatically detects delimiter (tab, semicolon, or comma) and European decimal commas when tab-separated.
     */
    fun parseColumnsFromDelimitedText(rawText: String): List<DataColumn> {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        val firstLine = lines.first()
        val delimiter = when {
            firstLine.contains('\t') -> '\t'
            firstLine.contains(';') -> ';'
            else -> ','
        }

        val grid = lines.map { line ->
            line.split(delimiter).map { it.trim().trim('"') }
        }
        val maxCols = grid.maxOfOrNull { it.size } ?: 0
        if (maxCols == 0) return emptyList()

        val firstRowIsHeader = grid.first().any { cell ->
            cell.isNotEmpty() && parseNumber(cell, delimiter != ',') == null
        }

        val headers = if (firstRowIsHeader) {
            (0 until maxCols).map { col ->
                grid.first().getOrNull(col)?.takeIf { it.isNotBlank() } ?: "Group ${col + 1}"
            }
        } else {
            (0 until maxCols).map { col -> "Group ${col + 1}" }
        }

        val dataRows = if (firstRowIsHeader) grid.drop(1) else grid
        return (0 until maxCols).map { colIdx ->
            val values = dataRows.map { row ->
                val cell = row.getOrNull(colIdx)?.trim().orEmpty()
                if (cell.isEmpty()) null else parseNumber(cell, delimiter != ',')
            }
            DataColumn(
                id = "col_${colIdx + 1}",
                name = headers[colIdx],
                values = values
            )
        }
    }

    private fun parseNumber(text: String, allowCommaDecimal: Boolean): Double? {
        val cleaned = if (allowCommaDecimal) text.replace(',', '.') else text
        return cleaned.toDoubleOrNull()
    }

    fun exportProjectToCsv(project: BioProject): String {
        val sb = StringBuilder()
        when (project.experimentType) {
            ExperimentType.SURVIVAL -> {
                sb.appendLine("Group,Time,EventOccurred(1=Event_0=Censored)")
                for (e in project.survivalEntries) {
                    val gName = project.survivalGroupNames.getOrElse(e.groupIndex) { "Group ${e.groupIndex + 1}" }
                    sb.appendLine("\"$gName\",${e.time},${if (e.eventOccurred) 1 else 0}")
                }
            }
            ExperimentType.CONTINGENCY -> {
                val c = project.contingency
                sb.appendLine(",\"${c.col1Label}\",\"${c.col2Label}\"")
                sb.appendLine("\"${c.row1Label}\",${c.a},${c.b}")
                sb.appendLine("\"${c.row2Label}\",${c.c},${c.d}")
            }
            else -> {
                sb.appendLine(project.columns.joinToString(",") { "\"${it.name}\"" })
                val maxRows = project.columns.maxOfOrNull { it.values.size } ?: 0
                for (r in 0 until maxRows) {
                    val rowStr = project.columns.joinToString(",") { col ->
                        col.values.getOrNull(r)?.toString() ?: ""
                    }
                    sb.appendLine(rowStr)
                }
            }
        }
        return sb.toString()
    }
}
