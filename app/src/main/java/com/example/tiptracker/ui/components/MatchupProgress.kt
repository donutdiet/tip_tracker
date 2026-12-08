package com.example.tiptracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
 * A log's matchups toward being ranked: a segment per matchup needed, filled for each done, like
 * the matchup dialog's progress. Screen readers hear "1 of 3 matchups".
 */
@Composable
fun MatchupProgress(done: Int, total: Int, modifier: Modifier = Modifier) {
    val shown = done.coerceIn(0, total)
    Row(
        horizontalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$shown of $total matchups"
        }
    ) {
        repeat(total) { index ->
            Box(
                modifier = Modifier
                    .size(width = SEGMENT_WIDTH, height = SEGMENT_HEIGHT)
                    .clip(RoundedCornerShape(SEGMENT_HEIGHT / 2))
                    .background(
                        if (index < shown) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
            )
        }
    }
}

private val SEGMENT_WIDTH = 18.dp
private val SEGMENT_HEIGHT = 6.dp
private val SEGMENT_GAP = 4.dp
