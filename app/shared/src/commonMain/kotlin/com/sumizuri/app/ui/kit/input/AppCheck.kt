package com.sumizuri.app.ui.kit.input

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// A round check mark that only shows a state, for rows that are tapped as a whole.
@Composable
fun AppCheck(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (checked) colors.primary else Color.Transparent, label = "fill")
    val edge by animateColorAsState(if (checked) colors.primary else colors.outline, label = "edge")
    Box(
        modifier.size(22.dp).background(fill, RoundedCornerShape(7.dp)).border(1.5.dp, edge, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(checked, enter = scaleIn(), exit = scaleOut()) {
            Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = colors.onPrimary)
        }
    }
}

// A round dot that only shows which one of a few is chosen, for rows that are tapped as a whole.
@Composable
fun AppRadio(chosen: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val edge by animateColorAsState(if (chosen) colors.primary else colors.outline, label = "edge")
    Box(modifier.size(22.dp).border(1.5.dp, edge, CircleShape), contentAlignment = Alignment.Center) {
        AnimatedVisibility(chosen, enter = scaleIn(), exit = scaleOut()) {
            Box(Modifier.size(11.dp).background(colors.primary, CircleShape))
        }
    }
}
