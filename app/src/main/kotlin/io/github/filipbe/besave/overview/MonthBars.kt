package io.github.filipbe.besave.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.transactions.formatPLN
import java.time.format.DateTimeFormatter

private val PLOT_HEIGHT = 120.dp

/** One bar per month with its total. Bars below the line are totals below zero, which come from Refunds. */
@Composable
fun MonthBars(months: List<MonthTotal>) {
    val highest = months.maxOf { it.total }.toFloat().coerceAtLeast(0f)
    val lowest = months.minOf { it.total }.toFloat().coerceAtMost(0f)
    val range = (highest - lowest).takeIf { it > 0 } ?: 1f
    fun heightOf(amount: Float) = PLOT_HEIGHT * (amount / range)

    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        months.forEach { (month, total) ->
            // Read aloud as one item: the amount and its month.
            Column(
                modifier = Modifier.width(IntrinsicSize.Max).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label(total.formatPLN())
                Box(Modifier.height(heightOf(highest)), Alignment.BottomCenter) {
                    Bar(heightOf(total.toFloat().coerceAtLeast(0f)), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                }
                HorizontalDivider()
                Box(Modifier.height(heightOf(-lowest)), Alignment.TopCenter) {
                    Bar(heightOf(-total.toFloat().coerceAtMost(0f)), RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                }
                Label(month.format(DateTimeFormatter.ofPattern("LLL yy")))
            }
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)

@Composable
private fun Bar(height: Dp, shape: Shape) =
    Box(Modifier.width(24.dp).height(height).background(MaterialTheme.colorScheme.primary, shape))
