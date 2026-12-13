package com.drcmind.cleaapp.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.domain.model.SessionValidation

/**
 * Bandeau affiché sur l'accueil quand le jeton n'a pas pu être confirmé au
 * démarrage (#13). L'utilisatrice voit que l'app fonctionne sur des données
 * locales qui peuvent être anciennes, sans être déconnectée pour autant.
 */
@Composable
fun SessionFreshnessBanner(
    status: SessionValidation,
    modifier: Modifier = Modifier
) {
    val message = when (status) {
        SessionValidation.NETWORK_ERROR ->
            "Hors ligne : session non vérifiée. Les données affichées peuvent être anciennes."

        SessionValidation.SERVER_ERROR ->
            "Serveur indisponible : session non vérifiée. Les données affichées peuvent être anciennes."

        SessionValidation.VALID,
        SessionValidation.INVALID -> return
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
