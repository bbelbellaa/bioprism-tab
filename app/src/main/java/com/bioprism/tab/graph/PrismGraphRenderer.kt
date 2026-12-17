package com.bioprism.tab.graph

import android.graphics.*
import com.bioprism.tab.model.*
import com.bioprism.tab.stats.BioStatsEngine
import com.bioprism.tab.stats.FullAnalysisReport
import com.bioprism.tab.stats.MathSpecialFunctions
import kotlin.math.*

/**
 * Shared publication-grade GraphPad Prism style renderer on android.graphics.Canvas.
 * Used identically for:
 *   1) Live 120Hz tablet preview in Compose
 *   2) High-resolution 300 DPI PNG bitmap export
 *   3) Native Android PdfDocument publication reports
 */
object PrismGraphRenderer {

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        project: BioProject,
        report: FullAnalysisReport
    ) {
        val cfg = project.graphConfig
        val scale = (min(width, height) / 600f).coerceIn(0.6f, 4.0f) * cfg.fontScale

        val bgPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val padLeft = 105f * scale
        val padRight = 46f * scale
        val padTop = 76f * scale
        val padBottom = 96f * scale
        val plotRect = RectF(
            padLeft,
            padTop,
            (width - padRight).coerceAtLeast(padLeft + 100f),
            (height - padBottom).coerceAtLeast(padTop + 100f)
        )

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 22f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val axisLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            textSize = 16f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            textSize = 13f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val axisStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            strokeWidth = 2.4f * scale
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.SQUARE
        }
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5E7EB")
            strokeWidth = 1.2f * scale
            style = Paint.Style.STROKE
        }

        canvas.drawText(cfg.title, plotRect.centerX(), 38f * scale, titlePaint)

        when (project.experimentType) {
            ExperimentType.XY_CURVE -> drawXyCurvePlot(canvas, plotRect, project, report, scale, axisStrokePaint, gridPaint, tickPaint)
            ExperimentType.SURVIVAL -> drawSurvivalPlot(canvas, plotRect, project, report, scale, axisStrokePaint, gridPaint, tickPaint)
            ExperimentType.CONTINGENCY -> drawContingencyPlot(canvas, plotRect, project, report, scale, axisStrokePaint, gridPaint, tickPaint)
            else -> drawCategoricalPlot(canvas, plotRect, project, report, scale, axisStrokePaint, gridPaint, tickPaint)
        }

        canvas.drawText(cfg.xAxisLabel, plotRect.centerX(), height - 22f * scale, axisLabelPaint)
        canvas.save()
        canvas.rotate(-90f, 30f * scale, plotRect.centerY())
        canvas.drawText(cfg.yAxisLabel, 30f * scale, plotRect.centerY(), axisLabelPaint)
        canvas.restore()
    }

    private fun drawCategoricalPlot(
        canvas: Canvas,
        plot: RectF,
        project: BioProject,
        report: FullAnalysisReport,
        scale: Float,
        axisPaint: Paint,
        gridPaint: Paint,
        tickPaint: Paint
    ) {
        val cfg = project.graphConfig
        val cols = project.columns.filter { it.values.any { v -> v != null } }
        if (cols.isEmpty()) return

        val descs = cols.map { BioStatsEngine.computeDescriptives(it.name, it.values.filterNotNull()) }
        val allValues = cols.flatMap { it.values.filterNotNull() }
        if (allValues.isEmpty()) return

        val sigPairs = if (cfg.showSignificanceStars) {
            report.pairwiseComparisons.filter { it.adjustedP < project.alpha }.take(4)
        } else emptyList()

        val rawMin = allValues.min()
        val rawMax = max(
            allValues.max(),
            descs.maxOf { d ->
                when (cfg.errorBarType) {
                    ErrorBarType.SD -> d.mean + d.sd
                    ErrorBarType.SEM -> d.mean + d.sem
                    ErrorBarType.CI95 -> d.ci95High
                    ErrorBarType.IQR -> d.q3
                }
            }
        )
        val yMin = if (cfg.startYAtZero && rawMin >= 0.0) 0.0 else rawMin - (rawMax - rawMin).coerceAtLeast(1.0) * 0.12
        val extraHeadroom = 0.16 + sigPairs.size * 0.11
        val yMax = rawMax + (rawMax - yMin).coerceAtLeast(1.0) * extraHeadroom
        val yRange = (yMax - yMin).coerceAtLeast(1e-6)

        fun mapY(v: Double): Float = plot.bottom - (((v - yMin) / yRange).toFloat() * plot.height())

        drawNiceYTicks(canvas, plot, yMin, yMax, cfg.showGridLines, gridPaint, axisPaint, tickPaint, scale)

        val k = cols.size
        val slotWidth = plot.width() / k
        val barWidth = (slotWidth * 0.50f).coerceAtMost(96f * scale)
        val colors = cfg.palette.hexColors

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * scale
            strokeCap = Paint.Cap.ROUND
        }
        val dotFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val dotBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * scale
        }

        val groupCenters = FloatArray(k) { idx -> plot.left + slotWidth * (idx + 0.5f) }

        if (cfg.graphType == GraphType.BEFORE_AFTER && k >= 2) {
            val pairLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6B7280")
                strokeWidth = 1.8f * scale
                style = Paint.Style.STROKE
            }
            val nRows = min(cols[0].values.size, cols[1].values.size)
            for (r in 0 until nRows) {
                val a = cols[0].values[r]
                val b = cols[1].values[r]
                if (a != null && b != null) {
                    canvas.drawLine(groupCenters[0], mapY(a), groupCenters[1], mapY(b), pairLinePaint)
                }
            }
        }

        for (i in 0 until k) {
            val cx = groupCenters[i]
            val d = descs[i]
            val vals = cols[i].values.filterNotNull()
            val color = colors[i % colors.size]

            val (centerVal, errLow, errHigh) = when (cfg.errorBarType) {
                ErrorBarType.SD -> Triple(d.mean, d.mean - d.sd, d.mean + d.sd)
                ErrorBarType.SEM -> Triple(d.mean, d.mean - d.sem, d.mean + d.sem)
                ErrorBarType.CI95 -> Triple(d.mean, d.ci95Low, d.ci95High)
                ErrorBarType.IQR -> Triple(d.median, d.q1, d.q3)
            }

            when (cfg.graphType) {
                GraphType.BAR_WITH_DOTS -> {
                    val baseY = mapY(if (yMin <= 0.0 && yMax >= 0.0) 0.0 else yMin)
                    val topY = mapY(centerVal)
                    barPaint.style = Paint.Style.FILL
                    barPaint.color = withAlpha(color, 185)
                    val rect = RectF(cx - barWidth / 2f, min(topY, baseY), cx + barWidth / 2f, max(topY, baseY))
                    canvas.drawRect(rect, barPaint)
                    canvas.drawRect(rect, strokePaint)
                    drawErrorBar(canvas, cx, mapY(errLow), mapY(errHigh), barWidth * 0.34f, strokePaint)
                }

                GraphType.SCATTER_ERROR -> {
                    val midY = mapY(centerVal)
                    val meanPaint = Paint(strokePaint).apply { strokeWidth = 3.5f * scale; this.color = Color.parseColor("#111827") }
                    canvas.drawLine(cx - barWidth * 0.42f, midY, cx + barWidth * 0.42f, midY, meanPaint)
                    drawErrorBar(canvas, cx, mapY(errLow), mapY(errHigh), barWidth * 0.30f, strokePaint)
                }

                GraphType.BOX_WHISKER -> {
                    val q1Y = mapY(d.q1)
                    val q3Y = mapY(d.q3)
                    val medY = mapY(d.median)
                    val minY = mapY(d.min)
                    val maxY = mapY(d.max)
                    canvas.drawLine(cx, maxY, cx, q3Y, strokePaint)
                    canvas.drawLine(cx, q1Y, cx, minY, strokePaint)
                    canvas.drawLine(cx - barWidth * 0.25f, maxY, cx + barWidth * 0.25f, maxY, strokePaint)
                    canvas.drawLine(cx - barWidth * 0.25f, minY, cx + barWidth * 0.25f, minY, strokePaint)
                    barPaint.style = Paint.Style.FILL
                    barPaint.color = withAlpha(color, 170)
                    val boxRect = RectF(cx - barWidth / 2f, q3Y, cx + barWidth / 2f, q1Y)
                    canvas.drawRect(boxRect, barPaint)
                    canvas.drawRect(boxRect, strokePaint)
                    val medPaint = Paint(strokePaint).apply { strokeWidth = 3.2f * scale }
                    canvas.drawLine(cx - barWidth / 2f, medY, cx + barWidth / 2f, medY, medPaint)
                }

                GraphType.VIOLIN_DOTS -> {
                    drawViolinShape(canvas, cx, barWidth * 0.58f, vals, d.sd, ::mapY, color, strokePaint)
                    val iqrPaint = Paint(strokePaint).apply { strokeWidth = 4.0f * scale }
                    canvas.drawLine(cx, mapY(d.q3), cx, mapY(d.q1), iqrPaint)
                    dotFillPaint.color = Color.WHITE
                    canvas.drawCircle(cx, mapY(d.median), 4.5f * scale, dotFillPaint)
                    canvas.drawCircle(cx, mapY(d.median), 4.5f * scale, strokePaint)
                }

                else -> {}
            }

            if (cfg.showIndividualPoints || cfg.graphType == GraphType.SCATTER_ERROR || cfg.graphType == GraphType.BEFORE_AFTER) {
                val radius = cfg.pointRadiusDp * scale
                dotFillPaint.color = darkenColor(color, 0.78f)
                vals.forEachIndexed { ptIdx, v ->
                    val jitter = if (cfg.graphType == GraphType.BEFORE_AFTER) 0f else {
                        val pattern = ((ptIdx % 5) - 2) * 0.14f + (if (ptIdx % 2 == 0) 0.04f else -0.04f)
                        pattern * barWidth
                    }
                    val px = cx + jitter
                    val py = mapY(v)
                    canvas.drawCircle(px, py, radius, dotFillPaint)
                    canvas.drawCircle(px, py, radius, dotBorderPaint)
                }
            }

            tickPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(truncateLabel(cols[i].name, 16), cx, plot.bottom + 26f * scale, tickPaint)
            val nPaint = Paint(tickPaint).apply {
                textSize = 11f * scale
                this.color = Color.parseColor("#6B7280")
            }
            canvas.drawText("n=${d.n}", cx, plot.bottom + 44f * scale, nPaint)
        }

        if (cfg.showSignificanceStars && sigPairs.isNotEmpty()) {
            val bracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111827")
                strokeWidth = 1.8f * scale
                style = Paint.Style.STROKE
            }
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111827")
                textSize = 16f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val baseBracketY = mapY(rawMax) - 18f * scale
            val stepH = 26f * scale
            sigPairs.forEachIndexed { idx, pair ->
                if (pair.groupAIndex < k && pair.groupBIndex < k) {
                    val x1 = groupCenters[pair.groupAIndex]
                    val x2 = groupCenters[pair.groupBIndex]
                    val yB = (baseBracketY - idx * stepH).coerceAtLeast(plot.top + 14f * scale)
                    val tickDrop = 7f * scale
                    canvas.drawLine(x1, yB + tickDrop, x1, yB, bracketPaint)
                    canvas.drawLine(x1, yB, x2, yB, bracketPaint)
                    canvas.drawLine(x2, yB, x2, yB + tickDrop, bracketPaint)
                    canvas.drawText(pair.stars, (x1 + x2) / 2f, yB - 4f * scale, starPaint)
                }
            }
        }

        canvas.drawLine(plot.left, plot.top, plot.left, plot.bottom, axisPaint)
        canvas.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, axisPaint)
    }

    private fun drawXyCurvePlot(
        canvas: Canvas,
        plot: RectF,
        project: BioProject,
        report: FullAnalysisReport,
        scale: Float,
        axisPaint: Paint,
        gridPaint: Paint,
        tickPaint: Paint
    ) {
        val cfg = project.graphConfig
        if (project.columns.size < 2) return
        val xCol = project.columns[0]
        val yCols = project.columns.drop(1)

        val groupedByX = linkedMapOf<Double, MutableList<Double>>()
        for (r in xCol.values.indices) {
            val xv = xCol.values[r] ?: continue
            for (yc in yCols) {
                val yv = yc.values.getOrNull(r) ?: continue
                groupedByX.getOrPut(xv) { mutableListOf() }.add(yv)
            }
        }
        if (groupedByX.isEmpty()) return

        val allX = groupedByX.keys.toList()
        val allY = groupedByX.values.flatten()
        val xSpan = (allX.max() - allX.min()).coerceAtLeast(1.0)
        val xMin = allX.min() - xSpan * 0.08
        val xMax = allX.max() + xSpan * 0.08
        val yMin = if (cfg.startYAtZero && allY.min() >= 0.0) 0.0 else allY.min() - (allY.max() - allY.min()).coerceAtLeast(1.0) * 0.1
        val yMax = allY.max() + (allY.max() - yMin).coerceAtLeast(1.0) * 0.14

        fun mapX(x: Double): Float = plot.left + (((x - xMin) / (xMax - xMin)).toFloat() * plot.width())
        fun mapY(y: Double): Float = plot.bottom - (((y - yMin) / (yMax - yMin)).toFloat() * plot.height())

        drawNiceYTicks(canvas, plot, yMin, yMax, cfg.showGridLines, gridPaint, axisPaint, tickPaint, scale)
        drawNiceXTicks(canvas, plot, xMin, xMax, cfg.showGridLines, gridPaint, axisPaint, tickPaint, scale)

        val primaryColor = cfg.palette.hexColors[0]
        val accentColor = cfg.palette.hexColors[1]

        val is4Pl = report.appliedTest == StatTestChoice.FOUR_PL_DOSE_RESPONSE && report.fourPlFit != null
        val curvePts = if (is4Pl) report.fourPlFit!!.curvePoints else report.linearFit?.curvePoints.orEmpty()
        if (curvePts.size >= 2) {
            val path = Path()
            curvePts.forEachIndexed { idx, (cx, cy) ->
                val px = mapX(cx).coerceIn(plot.left, plot.right)
                val py = mapY(cy).coerceIn(plot.top, plot.bottom)
                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryColor
                strokeWidth = 3.2f * scale
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, curvePaint)
        }

        if (is4Pl && cfg.showIc50GuideLine) {
            val fit = report.fourPlFit!!
            val midY = (fit.top + fit.bottom) * 0.5
            if (fit.logEc50 in xMin..xMax) {
                val icX = mapX(fit.logEc50)
                val icY = mapY(midY)
                val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    strokeWidth = 2.0f * scale
                    style = Paint.Style.STROKE
                    pathEffect = DashPathEffect(floatArrayOf(10f * scale, 8f * scale), 0f)
                }
                canvas.drawLine(plot.left, icY, icX, icY, dashPaint)
                canvas.drawLine(icX, icY, icX, plot.bottom, dashPaint)
                val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    textSize = 13f * scale
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val tag = if (fit.isInhibition) "IC50" else "EC50"
                canvas.drawText(
                    "$tag = ${BioStatsEngine.formatScientific(fit.ec50)} (R²=${BioStatsEngine.fmt(fit.rSquared, 3)})",
                    (icX + 8f * scale).coerceAtMost(plot.right - 165f * scale),
                    (icY - 10f * scale).coerceAtLeast(plot.top + 20f * scale),
                    badgePaint
                )
            }
        }

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor; style = Paint.Style.FILL }
        val dotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.6f * scale }
        val errPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#111827"); strokeWidth = 1.8f * scale; style = Paint.Style.STROKE }

        for ((xv, yList) in groupedByX) {
            val px = mapX(xv)
            if (cfg.showIndividualPoints && yList.size > 1) {
                val smallDot = Paint(dotPaint).apply { color = withAlpha(primaryColor, 110) }
                for (yv in yList) {
                    canvas.drawCircle(px, mapY(yv), (cfg.pointRadiusDp * 0.65f) * scale, smallDot)
                }
            }
            val d = BioStatsEngine.computeDescriptives("", yList)
            if (yList.size >= 2 && d.sd > 0.0) {
                drawErrorBar(canvas, px, mapY(d.mean - d.sd), mapY(d.mean + d.sd), 6f * scale, errPaint)
            }
            canvas.drawCircle(px, mapY(d.mean), cfg.pointRadiusDp * scale, dotPaint)
            canvas.drawCircle(px, mapY(d.mean), cfg.pointRadiusDp * scale, dotStroke)
        }

        canvas.drawLine(plot.left, plot.top, plot.left, plot.bottom, axisPaint)
        canvas.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, axisPaint)
    }

    private fun drawSurvivalPlot(
        canvas: Canvas,
        plot: RectF,
        project: BioProject,
        report: FullAnalysisReport,
        scale: Float,
        axisPaint: Paint,
        gridPaint: Paint,
        tickPaint: Paint
    ) {
        val km = report.survivalResult ?: return
        val cfg = project.graphConfig
        val maxTime = (km.curves.flatten().maxOfOrNull { it.time } ?: 10.0).coerceAtLeast(1.0) * 1.06

        fun mapX(t: Double): Float = plot.left + ((t / maxTime).toFloat() * plot.width())
        fun mapY(pct: Double): Float = plot.bottom - ((pct / 100.0).toFloat() * plot.height())

        drawNiceYTicks(canvas, plot, 0.0, 100.0, cfg.showGridLines, gridPaint, axisPaint, tickPaint, scale)
        drawNiceXTicks(canvas, plot, 0.0, maxTime, cfg.showGridLines, gridPaint, axisPaint, tickPaint, scale)

        val medLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            strokeWidth = 1.5f * scale
            pathEffect = DashPathEffect(floatArrayOf(8f * scale, 8f * scale), 0f)
        }
        canvas.drawLine(plot.left, mapY(50.0), plot.right, mapY(50.0), medLinePaint)

        val colors = cfg.palette.hexColors
        km.curves.forEachIndexed { gIdx, pts ->
            val color = colors[gIdx % colors.size]
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                strokeWidth = 3.2f * scale
                style = Paint.Style.STROKE
            }
            val path = Path()
            var prevY = mapY(100.0)
            path.moveTo(mapX(0.0), prevY)

            for (pt in pts) {
                val curX = mapX(pt.time)
                val curY = mapY(pt.survivalPct)
                path.lineTo(curX, prevY)
                path.lineTo(curX, curY)
                if (pt.isCensored) {
                    val tick = 5.5f * scale
                    canvas.drawLine(curX, curY - tick, curX, curY + tick, linePaint)
                }
                prevY = curY
            }
            canvas.drawPath(path, linePaint)
        }

        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 13.5f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        km.groupNames.forEachIndexed { idx, name ->
            val ly = plot.top + (20f + idx * 22f) * scale
            val lx = plot.right - 190f * scale
            val swatchPaint = Paint().apply { color = colors[idx % colors.size]; strokeWidth = 4f * scale }
            canvas.drawLine(lx, ly - 4f * scale, lx + 20f * scale, ly - 4f * scale, swatchPaint)
            legendPaint.color = Color.parseColor("#111827")
            canvas.drawText(truncateLabel(name, 20), lx + 28f * scale, ly, legendPaint)
        }
        legendPaint.color = Color.parseColor("#0F4C5C")
        canvas.drawText(
            "Log-Rank ${MathSpecialFunctions.formatPValue(km.logRankP)} (${report.primaryStars})",
            plot.right - 190f * scale,
            plot.top + (24f + km.groupNames.size * 22f) * scale,
            legendPaint
        )

        canvas.drawLine(plot.left, plot.top, plot.left, plot.bottom, axisPaint)
        canvas.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, axisPaint)
    }

    private fun drawContingencyPlot(
        canvas: Canvas,
        plot: RectF,
        project: BioProject,
        report: FullAnalysisReport,
        scale: Float,
        axisPaint: Paint,
        gridPaint: Paint,
        tickPaint: Paint
    ) {
        val c = project.contingency
        val res = report.contingencyResult ?: return
        val cfg = project.graphConfig

        fun mapY(pct: Double): Float = plot.bottom - ((pct / 115.0).toFloat() * plot.height())

        drawNiceYTicks(canvas, plot, 0.0, 100.0, cfg.showGridLines, gridPaint, axisPaint, tickPaint, scale, customMax = 115.0)

        val colors = cfg.palette.hexColors
        val posColor = colors[0]
        val negColor = Color.parseColor("#D1D5DB")
        val barWidth = (plot.width() * 0.24f).coerceAtMost(110f * scale)
        val x1 = plot.left + plot.width() * 0.30f
        val x2 = plot.left + plot.width() * 0.70f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#111827"); style = Paint.Style.STROKE; strokeWidth = 2f * scale }

        listOf(Triple(x1, c.row1Label, res.row1RatePct), Triple(x2, c.row2Label, res.row2RatePct)).forEach { (cx, lbl, pct) ->
            val top100 = mapY(100.0)
            val splitY = mapY(pct)
            fillPaint.color = negColor
            canvas.drawRect(cx - barWidth / 2f, top100, cx + barWidth / 2f, splitY, fillPaint)
            fillPaint.color = posColor
            canvas.drawRect(cx - barWidth / 2f, splitY, cx + barWidth / 2f, plot.bottom, fillPaint)
            canvas.drawRect(cx - barWidth / 2f, top100, cx + barWidth / 2f, plot.bottom, strokePaint)

            tickPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(lbl, cx, plot.bottom + 26f * scale, tickPaint)
            val pctPaint = Paint(tickPaint).apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD }
            if (pct >= 12.0) {
                canvas.drawText("${BioStatsEngine.fmt(pct, 1)}%", cx, (splitY + plot.bottom) / 2f + 5f * scale, pctPaint)
            }
        }

        if (cfg.showSignificanceStars) {
            val yB = mapY(106.0)
            canvas.drawLine(x1, yB + 7f * scale, x1, yB, strokePaint)
            canvas.drawLine(x1, yB, x2, yB, strokePaint)
            canvas.drawLine(x2, yB, x2, yB + 7f * scale, strokePaint)
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111827")
                textSize = 15f * scale
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "${report.primaryStars} (Fisher ${MathSpecialFunctions.formatPValue(res.fisherExactP)})",
                (x1 + x2) / 2f,
                yB - 5f * scale,
                starPaint
            )
        }

        canvas.drawLine(plot.left, plot.top, plot.left, plot.bottom, axisPaint)
        canvas.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, axisPaint)
    }

    private fun drawViolinShape(
        canvas: Canvas,
        cx: Float,
        maxHalfWidth: Float,
        values: List<Double>,
        sd: Double,
        mapY: (Double) -> Float,
        color: Int,
        strokePaint: Paint
    ) {
        if (values.size < 3) return
        val bw = (1.06 * sd.coerceAtLeast(1e-4) * values.size.toDouble().pow(-0.2)).coerceAtLeast(1e-4)
        val minV = values.min() - bw * 1.2
        val maxV = values.max() + bw * 1.2
        val steps = 36
        val ys = DoubleArray(steps + 1) { i -> minV + (maxV - minV) * (i.toDouble() / steps) }
        val densities = DoubleArray(steps + 1) { i ->
            val y = ys[i]
            values.sumOf { v ->
                val u = (y - v) / bw
                exp(-0.5 * u * u)
            }
        }
        val maxD = densities.maxOrNull()?.coerceAtLeast(1e-9) ?: 1.0
        val path = Path()
        for (i in 0..steps) {
            val px = cx + ((densities[i] / maxD).toFloat() * maxHalfWidth)
            val py = mapY(ys[i])
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        for (i in steps downTo 0) {
            val px = cx - ((densities[i] / maxD).toFloat() * maxHalfWidth)
            val py = mapY(ys[i])
            path.lineTo(px, py)
        }
        path.close()
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = withAlpha(color, 130)
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, strokePaint)
    }

    private fun drawErrorBar(canvas: Canvas, cx: Float, yLow: Float, yHigh: Float, capHalfW: Float, paint: Paint) {
        canvas.drawLine(cx, yLow, cx, yHigh, paint)
        canvas.drawLine(cx - capHalfW, yLow, cx + capHalfW, yLow, paint)
        canvas.drawLine(cx - capHalfW, yHigh, cx + capHalfW, yHigh, paint)
    }

    private fun drawNiceYTicks(
        canvas: Canvas,
        plot: RectF,
        yMin: Double,
        yMax: Double,
        showGrid: Boolean,
        gridPaint: Paint,
        axisPaint: Paint,
        tickPaint: Paint,
        scale: Float,
        customMax: Double = yMax
    ) {
        val ticks = niceTicks(yMin, yMax, 5)
        val range = (customMax - yMin).coerceAtLeast(1e-6)
        tickPaint.textAlign = Paint.Align.RIGHT
        for (t in ticks) {
            if (t < yMin - 1e-6 || t > customMax + 1e-6) continue
            val py = plot.bottom - (((t - yMin) / range).toFloat() * plot.height())
            if (showGrid) canvas.drawLine(plot.left, py, plot.right, py, gridPaint)
            canvas.drawLine(plot.left - 6f * scale, py, plot.left, py, axisPaint)
            canvas.drawText(formatTick(t), plot.left - 11f * scale, py + 4.5f * scale, tickPaint)
        }
    }

    private fun drawNiceXTicks(
        canvas: Canvas,
        plot: RectF,
        xMin: Double,
        xMax: Double,
        showGrid: Boolean,
        gridPaint: Paint,
        axisPaint: Paint,
        tickPaint: Paint,
        scale: Float
    ) {
        val ticks = niceTicks(xMin, xMax, 5)
        val range = (xMax - xMin).coerceAtLeast(1e-6)
        tickPaint.textAlign = Paint.Align.CENTER
        for (t in ticks) {
            if (t < xMin - 1e-6 || t > xMax + 1e-6) continue
            val px = plot.left + (((t - xMin) / range).toFloat() * plot.width())
            if (showGrid) canvas.drawLine(px, plot.top, px, plot.bottom, gridPaint)
            canvas.drawLine(px, plot.bottom, px, plot.bottom + 6f * scale, axisPaint)
            canvas.drawText(formatTick(t), px, plot.bottom + 24f * scale, tickPaint)
        }
    }

    fun niceTicks(minVal: Double, maxVal: Double, targetCount: Int): List<Double> {
        val range = (maxVal - minVal).coerceAtLeast(1e-6)
        val roughStep = range / targetCount
        val mag = 10.0.pow(floor(log10(roughStep)))
        val norm = roughStep / mag
        val niceNorm = when {
            norm < 1.5 -> 1.0
            norm < 3.0 -> 2.0
            norm < 7.0 -> 5.0
            else -> 10.0
        }
        val step = niceNorm * mag
        val start = ceil(minVal / step) * step
        val out = mutableListOf<Double>()
        var cur = start
        var safety = 0
        while (cur <= maxVal + step * 0.01 && safety < 25) {
            out += if (abs(cur) < 1e-10) 0.0 else cur
            cur += step
            safety++
        }
        return out
    }

    fun formatTick(v: Double): String {
        return when {
            abs(v) >= 10000 || (abs(v) > 0 && abs(v) < 0.001) -> String.format("%.1e", v)
            abs(v - round(v)) < 1e-6 -> String.format("%.0f", v)
            abs(v) < 10 -> String.format("%.2f", v).trimEnd('0').trimEnd('.')
            else -> String.format("%.1f", v).trimEnd('0').trimEnd('.')
        }
    }

    private fun truncateLabel(s: String, maxChars: Int): String =
        if (s.length <= maxChars) s else s.take(maxChars - 1) + "…"

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun darkenColor(color: Int, factor: Float): Int =
        Color.rgb(
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        )
}
