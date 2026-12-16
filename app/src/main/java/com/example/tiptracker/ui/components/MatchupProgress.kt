package com.example.tiptracker.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Progress in steps: a segment per step needed, filled for each done, like the matchup dialog's
 * progress. By default a log's matchups toward being ranked; screen readers hear "1 of 3
 * matchups", or the [unit] given. With [fill], the segments stretch to the width given.
 */
@Composable
fun MatchupProgress(
    done: Int,
    total: Int,
    modifier: Modifier = Modifier,
    unit: String = "matchups",
    fill: Boolean = false,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    val shown = done.coerceIn(0, total)
    Row(
        horizontalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$shown of $total $unit"
        }
    ) {
        repeat(total) { index ->
            Box(
                modifier = (if (fill) Modifier.weight(1f).height(SEGMENT_HEIGHT) else Modifier.size(width = SEGMENT_WIDTH, height = SEGMENT_HEIGHT))
                    .clip(RoundedCornerShape(SEGMENT_HEIGHT / 2))
                    .background(
                        if (index < shown) color
                        else trackColor
                    )
            )
        }
    }
}

private val SEGMENT_WIDTH = 18.dp
private val SEGMENT_HEIGHT = 6.dp
private val SEGMENT_GAP = 4.dp
