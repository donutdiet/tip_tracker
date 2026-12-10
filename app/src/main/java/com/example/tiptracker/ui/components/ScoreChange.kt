package com.example.tiptracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import com.example.tiptracker.ui.theme.scoreChange
import com.example.tiptracker.utils.currentLocale
import com.example.tiptracker.utils.formatScore
import com.example.tiptracker.utils.formatScoreChange

/**
 * How an Elo score moved, right-aligned: the change in color ("+84", "−35", "±0") in
 * [changeStyle], and "before → after" under it.
 */
@Composable
fun ScoreChange(
    before: Int,
    after: Int,
    changeStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    val locale = currentLocale()
    val change = after - before
    Column(horizontalAlignment = Alignment.End, modifier = modifier) {
        Text(
            text = formatScoreChange(change, locale),
            style = changeStyle,
            color = MaterialTheme.colorScheme.scoreChange(change)
        )
        Text(
            text = "${formatScore(before, locale)} → ${formatScore(after, locale)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
