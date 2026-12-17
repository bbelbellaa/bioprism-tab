package com.bioprism.tab.graph

import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.bioprism.tab.model.*
import com.bioprism.tab.stats.BioStatsEngine
import com.bioprism.tab.stats.FullAnalysisReport
import com.bioprism.tab.stats.MathSpecialFunctions
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Exports publication-ready figures & statistical summaries:
 *  - High-Resolution PNG (2400 x 1800 px = 8x6 inch at 300 DPI)
 *  - True Vector SVG (editable in Adobe Illustrator, Affinity, Inkscape, PowerPoint)
 *  - Publication PDF Report (A4 with embedded Prism graph + tables + Methods paragraph)
 */
object ExportManager {

    fun exportPng300Dpi(
        outputStream: OutputStream,
        project: BioProject,
        report: FullAnalysisReport,
        widthPx: Int = 2400,
        heightPx: Int = 1800
    ) {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        PrismGraphRenderer.draw(canvas, widthPx.toFloat(), heightPx.toFloat(), project, report)
        bmp.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        bmp.recycle()
    }

    fun exportPdfReport(
        outputStream: OutputStream,
        project: BioProject,
        report: FullAnalysisReport
    ) {
        val doc = PdfDocument()
        val pageW = 1190
        val pageH = 1684
        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val bg = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, pageW.toFloat(), pageH.toFloat(), bg)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F4C5C")
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 20f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            textSize = 19f
        }

        var y = 70f
        canvas.drawText("BioPrism Tab — Statistical Analysis Report", 64f, y, headerPaint)
        y += 32f
        canvas.drawText("Project: ${project.projectName}  |  Design: ${project.experimentType.title}  |  Test: ${report.appliedTest.label}", 64f, y, subPaint)
        y += 24f

        val graphW = pageW - 128
        val graphH = 700
        canvas.save()
        canvas.translate(64f, y)
        PrismGraphRenderer.draw(canvas, graphW.toFloat(), graphH.toFloat(), project, report)
        canvas.restore()
        y += graphH + 36f

        val boxPaint = Paint().apply { color = Color.parseColor("#F0FDFA") }
        val borderPaint = Paint().apply { color = Color.parseColor("#0D9488"); style = Paint.Style.STROKE; strokeWidth = 2f }
        canvas.drawRect(64f, y, (pageW - 64).toFloat(), y + 125f, boxPaint)
        canvas.drawRect(64f, y, (pageW - 64).toFloat(), y + 125f, borderPaint)
        canvas.drawText(report.plainEnglishVerdict, 84f, y + 36f, sectionPaint)
        drawWrappedText(canvas, report.biologicalTakeaway, 84f, y + 68f, pageW - 168f, 24f, bodyPaint)
        y += 155f

        canvas.drawText("Statistical Summary", 64f, y, sectionPaint)
        y += 30f
        canvas.drawText(
            "${report.primaryStatName} = ${BioStatsEngine.fmt(report.primaryStatValue, 3)}   |   ${MathSpecialFunctions.formatPValue(report.primaryPValue)} (${report.primaryStars})",
            64f, y, bodyPaint
        )
        y += 28f
        for ((k, v) in report.secondaryMetrics.take(5)) {
            canvas.drawText("• $k: $v", 76f, y, bodyPaint)
            y += 25f
        }
        y += 14f

        if (report.descriptives.isNotEmpty()) {
            canvas.drawText("Group Descriptive Statistics", 64f, y, sectionPaint)
            y += 28f
            val mono = Paint(bodyPaint).apply { typeface = Typeface.MONOSPACE; textSize = 17f }
            canvas.drawText(String.format("%-18s %4s %10s %10s %10s %10s", "Group", "N", "Mean", "SD", "Median", "IQR"), 64f, y, mono)
            y += 24f
            for (d in report.descriptives.take(6)) {
                canvas.drawText(
                    String.format(
                        "%-18s %4d %10s %10s %10s %10s",
                        d.groupName.take(17),
                        d.n,
                        BioStatsEngine.fmt(d.mean, 2),
                        BioStatsEngine.fmt(d.sd, 2),
                        BioStatsEngine.fmt(d.median, 2),
                        BioStatsEngine.fmt(d.iqr, 2)
                    ),
                    64f, y, mono
                )
                y += 23f
            }
            y += 16f
        }

        if (report.methodsParagraph.isNotBlank()) {
            canvas.drawText("Publication Methods Text (Copy-Ready)", 64f, y, sectionPaint)
            y += 28f
            drawWrappedText(canvas, report.methodsParagraph, 64f, y, pageW - 128f, 24f, bodyPaint)
        }

        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }

    fun generateSvg(project: BioProject, report: FullAnalysisReport, width: Int = 900, height: Int = 640): String {
        val cfg = project.graphConfig
        val padL = 110.0; val padR = 50.0; val padT = 80.0; val padB = 100.0
        val plotW = width - padL - padR
        val plotH = height - padT - padB

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<svg xmlns="http://www.w3.org/2000/svg" width="$width" height="$height" viewBox="0 0 $width $height">""")
        sb.appendLine("""  <rect width="100%" height="100%" fill="#FFFFFF"/>""")
        sb.appendLine("""  <style>""")
        sb.appendLine("""    .title { font: bold 22px sans-serif; fill: #111827; text-anchor: middle; }""")
        sb.appendLine("""    .axis-label { font: bold 16px sans-serif; fill: #1F2937; text-anchor: middle; }""")
        sb.appendLine("""    .tick { font: 13px sans-serif; fill: #374151; }""")
        sb.appendLine("""    .star { font: bold 16px sans-serif; fill: #111827; text-anchor: middle; }""")
        sb.appendLine("""  </style>""")
        sb.appendLine("""  <text x="${padL + plotW / 2}" y="42" class="title">${escapeXml(cfg.title)}</text>""")

        val colors = cfg.palette.hexColors.map { String.format("#%06X", 0xFFFFFF and it) }

        if (project.experimentType == ExperimentType.XY_CURVE && project.columns.size >= 2) {
            val xCol = project.columns[0]
            val yCols = project.columns.drop(1)
            val pts = mutableListOf<Pair<Double, Double>>()
            for (r in xCol.values.indices) {
                val xv = xCol.values[r] ?: continue
                for (yc in yCols) {
                    val yv = yc.values.getOrNull(r) ?: continue
                    pts += xv to yv
                }
            }
            if (pts.isNotEmpty()) {
                val xMin = pts.minOf { it.first } - 0.5
                val xMax = pts.maxOf { it.first } + 0.5
                val yMin = if (cfg.startYAtZero && pts.minOf { it.second } >= 0.0) 0.0 else pts.minOf { it.second } * 0.9
                val yMax = pts.maxOf { it.second } * 1.15
                fun mx(x: Double) = padL + ((x - xMin) / (xMax - xMin).coerceAtLeast(1e-6)) * plotW
                fun my(y: Double) = (padT + plotH) - ((y - yMin) / (yMax - yMin).coerceAtLeast(1e-6)) * plotH

                val curve = if (report.appliedTest == StatTestChoice.FOUR_PL_DOSE_RESPONSE && report.fourPlFit != null) {
                    report.fourPlFit.curvePoints
                } else report.linearFit?.curvePoints.orEmpty()

                if (curve.size >= 2) {
                    val dAttr = curve.mapIndexed { i, (cx, cy) -> "${if (i == 0) "M" else "L"}${fmt1(mx(cx))},${fmt1(my(cy))}" }.joinToString(" ")
                    sb.appendLine("""  <path d="$dAttr" fill="none" stroke="${colors[0]}" stroke-width="3"/>""")
                }
                for ((xv, yv) in pts) {
                    sb.appendLine("""  <circle cx="${fmt1(mx(xv))}" cy="${fmt1(my(yv))}" r="5" fill="${colors[0]}" stroke="#FFFFFF" stroke-width="1.5"/>""")
                }
            }
        } else if (project.experimentType == ExperimentType.SURVIVAL && report.survivalResult != null) {
            val km = report.survivalResult
            val maxT = (km.curves.flatten().maxOfOrNull { it.time } ?: 10.0) * 1.06
            fun mx(t: Double) = padL + (t / maxT) * plotW
            fun my(pct: Double) = (padT + plotH) - (pct / 100.0) * plotH
            km.curves.forEachIndexed { idx, pts ->
                val c = colors[idx % colors.size]
                val d = StringBuilder("M${fmt1(mx(0.0))},${fmt1(my(100.0))}")
                var py = my(100.0)
                for (pt in pts) {
                    val cx = mx(pt.time); val cy = my(pt.survivalPct)
                    d.append(" L${fmt1(cx)},${fmt1(py)} L${fmt1(cx)},${fmt1(cy)}")
                    py = cy
                }
                sb.appendLine("""  <path d="$d" fill="none" stroke="$c" stroke-width="3"/>""")
            }
        } else {
            val cols = project.columns.filter { it.values.any { v -> v != null } }
            val descs = cols.map { BioStatsEngine.computeDescriptives(it.name, it.values.filterNotNull()) }
            val allVals = cols.flatMap { it.values.filterNotNull() }
            if (allVals.isNotEmpty()) {
                val rawMax = max(allVals.max(), descs.maxOf { it.mean + it.sd })
                val yMin = if (cfg.startYAtZero && allVals.min() >= 0.0) 0.0 else allVals.min() * 0.9
                val yMax = rawMax * 1.25
                fun my(y: Double) = (padT + plotH) - ((y - yMin) / (yMax - yMin).coerceAtLeast(1e-6)) * plotH

                val slotW = plotW / cols.size
                val barW = min(slotW * 0.5, 90.0)
                cols.forEachIndexed { i, col ->
                    val cx = padL + slotW * (i + 0.5)
                    val d = descs[i]
                    val c = colors[i % colors.size]
                    val topY = my(d.mean)
                    val baseY = my(0.0.coerceAtLeast(yMin))
                    sb.appendLine("""  <rect x="${fmt1(cx - barW / 2)}" y="${fmt1(min(topY, baseY))}" width="${fmt1(barW)}" height="${fmt1(abs(baseY - topY))}" fill="$c" fill-opacity="0.72" stroke="#111827" stroke-width="2"/>""")
                    val eLo = my(d.mean - d.sd); val eHi = my(d.mean + d.sd)
                    sb.appendLine("""  <line x1="${fmt1(cx)}" y1="${fmt1(eLo)}" x2="${fmt1(cx)}" y2="${fmt1(eHi)}" stroke="#111827" stroke-width="2"/>""")
                    sb.appendLine("""  <line x1="${fmt1(cx - 12)}" y1="${fmt1(eHi)}" x2="${fmt1(cx + 12)}" y2="${fmt1(eHi)}" stroke="#111827" stroke-width="2"/>""")
                    sb.appendLine("""  <line x1="${fmt1(cx - 12)}" y1="${fmt1(eLo)}" x2="${fmt1(cx + 12)}" y2="${fmt1(eLo)}" stroke="#111827" stroke-width="2"/>""")
                    col.values.filterNotNull().forEachIndexed { idx, v ->
                        val jit = ((idx % 5) - 2) * 0.14 * barW
                        sb.appendLine("""  <circle cx="${fmt1(cx + jit)}" cy="${fmt1(my(v))}" r="5" fill="$c" stroke="#FFFFFF" stroke-width="1.5"/>""")
                    }
                    sb.appendLine("""  <text x="${fmt1(cx)}" y="${padT + plotH + 26}" class="tick" text-anchor="middle">${escapeXml(col.name)}</text>""")
                }
            }
        }

        sb.appendLine("""  <line x1="$padL" y1="$padT" x2="$padL" y2="${padT + plotH}" stroke="#111827" stroke-width="2.5"/>""")
        sb.appendLine("""  <line x1="$padL" y1="${padT + plotH}" x2="${padL + plotW}" y2="${padT + plotH}" stroke="#111827" stroke-width="2.5"/>""")
        sb.appendLine("""  <text x="${padL + plotW / 2}" y="${height - 24}" class="axis-label">${escapeXml(cfg.xAxisLabel)}</text>""")
        sb.appendLine("""  <text x="32" y="${padT + plotH / 2}" class="axis-label" transform="rotate(-90 32 ${padT + plotH / 2})">${escapeXml(cfg.yAxisLabel)}</text>""")
        sb.appendLine("""</svg>""")
        return sb.toString()
    }

    private fun drawWrappedText(canvas: Canvas, text: String, x: Float, startY: Float, maxW: Float, lineHeight: Float, paint: Paint) {
        val words = text.split(" ")
        var line = ""
        var y = startY
        for (w in words) {
            val test = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(test) > maxW && line.isNotEmpty()) {
                canvas.drawText(line, x, y, paint)
                line = w
                y += lineHeight
            } else {
                line = test
            }
        }
        if (line.isNotEmpty()) canvas.drawText(line, x, y, paint)
    }

    private fun fmt1(v: Double): String = String.format("%.1f", v)

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
