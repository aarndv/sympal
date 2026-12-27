package com.example.sympal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.sympal.Diary
import com.example.sympal.ui.theme.SymPalTeal
import com.example.sympal.ui.theme.SymPalTealSoft
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer

@Composable
fun SymptomTrendChartCard(diary: Diary, throughDate: String) {
    val loggedPoints = remember(diary.days, throughDate) {
        diary.days.filter { it.logDate <= throughDate }.takeLast(10)
    }
    val modelProducer = remember(diary.episode.id) { CartesianChartModelProducer() }

    LaunchedEffect(loggedPoints) {
        if (loggedPoints.size > 1) {
            modelProducer.runTransaction {
                lineSeries {
                    series(loggedPoints.map { it.symptomSeverity })
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Symptom trend", style = MaterialTheme.typography.titleMedium)
            val latest = loggedPoints.lastOrNull()
            Text(
                when {
                    latest == null -> "Your check-ins will appear here."
                    loggedPoints.size == 1 -> "Severity ${latest.symptomSeverity} of 5 on ${diaryDate(latest.logDate)}. A second check-in will start the chart."
                    else -> "Latest · ${diaryDate(latest.logDate, "MMM d")} · Severity ${latest.symptomSeverity} of 5"
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (loggedPoints.size > 1) {
                val labels = loggedPoints.map { diaryDate(it.logDate, "MMM d") }
                val description = loggedPoints.joinToString { "${diaryDate(it.logDate)}, severity ${it.symptomSeverity} of 5" }
                val bottomFormatter = remember(labels) {
                    CartesianValueFormatter { _, x, _ -> labels.getOrElse(x.toInt()) { " " }.ifEmpty { " " } }
                }
                val startFormatter = remember {
                    CartesianValueFormatter { _, y, _ -> y.toInt().toString() }
                }
                val rangeProvider = remember {
                    CartesianLayerRangeProvider.fixed(minY = 1.0, maxY = 5.0)
                }
                CartesianChartHost(
                    chart = rememberCartesianChart(
                        rememberLineCartesianLayer(
                            lineProvider = LineCartesianLayer.LineProvider.series(
                                LineCartesianLayer.rememberLine(
                                    fill = LineCartesianLayer.LineFill.single(fill(SymPalTeal)),
                                    areaFill = LineCartesianLayer.AreaFill.single(fill(SymPalTealSoft.copy(alpha = 0.55f)))
                                )
                            ),
                            rangeProvider = rangeProvider
                        ),
                        startAxis = VerticalAxis.rememberStart(
                            valueFormatter = startFormatter,
                            itemPlacer = remember { VerticalAxis.ItemPlacer.count({ 5 }) }
                        ),
                        bottomAxis = HorizontalAxis.rememberBottom(
                            valueFormatter = bottomFormatter
                        )
                    ),
                    modelProducer = modelProducer,
                    modifier = Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = description }
                )
            }
        }
    }
}
