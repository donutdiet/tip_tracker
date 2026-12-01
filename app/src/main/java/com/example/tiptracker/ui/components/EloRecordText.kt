package com.example.tiptracker.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.example.tiptracker.data.model.EloRecord

/** A record as "5W  2L  1D": wins in primary, losses in error, draws muted. */
@Composable
fun EloRecordText(record: EloRecord, style: TextStyle, modifier: Modifier = Modifier) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) { append("${record.wins}W") }
            append("  ")
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) { append("${record.losses}L") }
            append("  ")
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append("${record.draws}D") }
        },
        style = style,
        modifier = modifier
    )
}
