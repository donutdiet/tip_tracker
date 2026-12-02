package com.example.tiptracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Material's slider with the app's [CustomThumb], taking a value. Material 3 1.5 only allows a
 * custom thumb on the [SliderState] overload, so this keeps a state in step with [value], as
 * Material's own value overload does.
 */
@Composable
fun AppSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val state = remember(valueRange) { SliderState(value, 0, valueRange) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        onValueChangeFinished = onValueChangeFinished,
        thumb = { CustomThumb(MaterialTheme.colorScheme.primary) }
    )
}

@Composable
fun CustomThumb(color: Color) {
    Box(
        modifier = Modifier
            .size(width = 4.dp, height = 24.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(color)
    )
}