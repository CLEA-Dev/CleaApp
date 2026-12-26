package com.drcmind.cleaapp.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Badges Material 3 (doc Compose « Badges ») : statut textuel ou comptage
 * superposé à une icône / un avatar.
 *
 * L'information n'est jamais portée par la couleur seule : le libellé et/ou le
 * nombre sont toujours lisibles et annoncés à TalkBack via une description.
 */

/** Badge de statut non interactif (confidentialité, phase, adhésion, etc.). */
@Composable
fun CleaStatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    textStyle: TextStyle = MaterialTheme.typography.labelSmall
) {
    Badge(
        modifier = modifier.semantics { contentDescription = text },
        containerColor = containerColor,
        contentColor = contentColor
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = text,
            style = textStyle,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Badge numérique superposé à n'importe quel composable (icône, avatar, bouton). */
@Composable
fun CleaCountBadge(
    count: Int,
    description: String,
    modifier: Modifier = Modifier,
    badgeContainerColor: Color = MaterialTheme.colorScheme.error,
    badgeContentColor: Color = MaterialTheme.colorScheme.onError,
    content: @Composable () -> Unit
) {
    BadgedBox(
        modifier = modifier,
        badge = {
            if (count > 0) {
                Badge(
                    containerColor = badgeContainerColor,
                    contentColor = badgeContentColor
                ) {
                    Text(
                        text = if (count > 99) "99+" else count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        Box(
            modifier = Modifier.semantics {
                contentDescription = if (count > 0) {
                    "$description : $count en attente"
                } else {
                    description
                }
            }
        ) {
            content()
        }
    }
}
