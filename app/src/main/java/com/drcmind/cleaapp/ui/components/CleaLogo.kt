package com.drcmind.cleaapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun CleaLogo(
    modifier: Modifier = Modifier,
    horizontal: Boolean = false,
    textColor: Color = MaterialTheme.colorScheme.primary,
    iconContainerColor: Color = MaterialTheme.colorScheme.primary,
    iconTint: Color = MaterialTheme.colorScheme.onPrimary
) {
    if (horizontal) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
        ) {
            LogoIcon(
                size = 32.dp,
                iconSize = 20.dp,
                containerColor = iconContainerColor,
                tint = iconTint
            )
            Spacer(modifier = Modifier.width(8.dp))
            LogoText(color = textColor, isCompact = true)
        }
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier
        ) {
            LogoIcon(
                size = 48.dp,
                iconSize = 32.dp,
                containerColor = iconContainerColor,
                tint = iconTint
            )
            Spacer(modifier = Modifier.height(8.dp))
            LogoText(color = textColor, isCompact = false)
        }
    }
}

@Composable
private fun LogoIcon(
    size: Dp,
    iconSize: Dp,
    containerColor: Color,
    tint: Color
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(MaterialTheme.shapes.medium)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Eco,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun LogoText(color: Color, isCompact: Boolean) {
    Text(
        text = "CLEA",
        style = if (isCompact) {
            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        } else {
            MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        },
        color = color
    )
}
