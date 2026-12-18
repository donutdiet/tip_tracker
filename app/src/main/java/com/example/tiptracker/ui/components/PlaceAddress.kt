package com.example.tiptracker.ui.components

import com.example.tiptracker.ui.theme.PremiumOutlineWidth
import com.example.tiptracker.ui.theme.PremiumWash
import com.example.tiptracker.ui.theme.MedalGold
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import com.example.tiptracker.R
import com.example.tiptracker.data.repository.PlaceDetails
import com.example.tiptracker.ui.theme.PremiumGoldText

/**
 * A linked place's address. Looking it up is billed, so it's fetched only once the user taps
 * "Show address", then shown with the attributions Google requires. [failed] offers a retry.
 * [locked] (the free trial is used up) marks it Premium; [onShow] should then open the paywall.
 */
@Composable
fun PlaceAddress(
    details: PlaceDetails?,
    isLoading: Boolean,
    onShow: () -> Unit,
    modifier: Modifier = Modifier,
    failed: Boolean = false,
    locked: Boolean = false
) {
    val address = details?.address
    if (address == null) {
        val color = when {
            isLoading -> MaterialTheme.colorScheme.onSurfaceVariant
            locked -> PremiumGoldText
            else -> MaterialTheme.colorScheme.primary
        }
        val shape = if (locked) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .clip(shape)
                .then(
                    if (locked) {
                        Modifier
                            .background(PremiumWash)
                            .border(PremiumOutlineWidth, MedalGold, shape)
                    } else {
                        Modifier
                    }
                )
                .clickable(enabled = !isLoading, role = Role.Button, onClick = onShow)
                .padding(horizontal = if (locked) 10.dp else 0.dp, vertical = if (locked) 6.dp else 4.dp)
        ) {
            Icon(
                painter = painterResource(if (locked) R.drawable.lock else R.drawable.location),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = when {
                    isLoading -> "Loading address…"
                    locked -> "Show address · Premium"
                    failed -> "Couldn't load the address. Try again"
                    else -> "Show address"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = color
            )
        }
        return
    }

    val iconSize = 16.dp
    val iconGap = 4.dp
    // Lines under the address start where the address text does, not under the icon
    val textIndent = Modifier.padding(start = iconSize + iconGap)

    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.location),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(iconGap))
            Text(
                text = address,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        details.attributions.forEach {
            Text(
                // May contain HTML links
                text = AnnotatedString.fromHtml(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = textIndent
            )
        }
        GoogleMapsAttribution(modifier = textIndent)
    }
}
