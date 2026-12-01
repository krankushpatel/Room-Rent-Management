package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentPaidGreen

/**
 * WhatsApp-style vibrant green indicator dot showing unseen / new activity
 * on tabs, sub-tabs, drawer entries, and quick-action cards.
 * Disappears automatically once the user visits that section.
 */
@Composable
fun UnseenGreenDot(
    modifier: Modifier = Modifier,
    size: Dp = 8.dp,
    ringColor: Color = AppTheme.colors.surfaceCard,
    showRing: Boolean = true,
    tag: String? = null
) {
    val baseModifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(RentPaidGreen, CircleShape)
        .let { m ->
            if (showRing) m.border(1.5.dp, ringColor, CircleShape) else m
        }
        .semantics { contentDescription = "New activity" }
        .let { m ->
            if (tag != null) m.testTag(tag) else m
        }

    Box(modifier = baseModifier)
}
