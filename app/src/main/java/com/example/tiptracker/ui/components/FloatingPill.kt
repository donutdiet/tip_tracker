package com.example.tiptracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.tiptracker.ui.theme.floating

/**
 * A pill floating over a list at the bottom of a tab: an optional icon and a short label. Styled
 * like the white half of the Rankings tab's Quick match button (white, outlined and labeled in
 * the primary green), so the app's floating buttons read as one family.
 */
@Composable
fun FloatingPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    containerColor: Color = MaterialTheme.colorScheme.floating,
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(FLOATING_BUTTON_BORDER, MaterialTheme.colorScheme.primary),
        shadowElevation = FLOATING_BUTTON_ELEVATION,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = FLOATING_BUTTON_HEIGHT)
                .padding(horizontal = FLOATING_BUTTON_PADDING)
        ) {
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(FLOATING_BUTTON_ICON_SIZE)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

// Shared by every button floating over content (the Map pill, Quick match, the map screen's back
// button and status), so they look like one family
val FLOATING_BUTTON_HEIGHT = 44.dp
val FLOATING_BUTTON_ICON_SIZE = 18.dp
val FLOATING_BUTTON_PADDING = 20.dp
val FLOATING_BUTTON_ELEVATION = 6.dp
// The outline of the white floating buttons (the Map pill, Quick match's menu half)
val FLOATING_BUTTON_BORDER = 1.5.dp

// Room under a list so its last item can scroll clear of a floating pill: the pill's height
// and margin, with a little extra
val FLOATING_PILL_CLEARANCE = 80.dp
