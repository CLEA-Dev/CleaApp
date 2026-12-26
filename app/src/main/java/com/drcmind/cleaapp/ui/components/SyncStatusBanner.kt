package com.drcmind.cleaapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.domain.model.SyncUiInfo

/**
 * Bandeau de synchronisation hors-ligne (#6, phase 11 du document UI).
 *
 * Aucune information n'est portée par la couleur seule : l'état est toujours
 * écrit en clair et annoncé à TalkBack. Le fond utilise le rôle tertiaire
 * (corail) prévu par la palette officielle pour les alertes douces.
 */
@Composable
fun SyncStatusBanner(
    info: SyncUiInfo,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!info.hasWork && info.isOnline) return

    val title: String
    val detail: String?
    when {
        info.failedCount > 0 -> {
            title = if (info.failedCount == 1) {
                "1 modification n'a pas pu être synchronisée"
            } else {
                "${info.failedCount} modifications n'ont pas pu être synchronisées"
            }
            detail = info.lastError
        }
        !info.isOnline -> {
            title = "Mode hors-ligne actif"
            detail = "Vos saisies sont conservées sur cet appareil et seront envoyées au retour du réseau."
        }
        else -> {
            title = if (info.pendingCount == 1) {
                "1 modification en attente de synchronisation"
            } else {
                "${info.pendingCount} modifications en attente de synchronisation"
            }
            detail = "L'envoi reprendra automatiquement."
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sync_status_banner"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val badgeCount = if (info.failedCount > 0) info.failedCount else info.pendingCount
            val isFailed = info.failedCount > 0
            CleaCountBadge(
                count = badgeCount,
                description = if (isFailed) "Échec de synchronisation" else "Synchronisation en attente",
                badgeContainerColor = if (isFailed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.tertiary
                },
                badgeContentColor = if (isFailed) {
                    MaterialTheme.colorScheme.onError
                } else {
                    MaterialTheme.colorScheme.onTertiary
                }
            ) {
                Icon(
                    imageVector = if (isFailed) Icons.Default.SyncProblem else Icons.Default.CloudOff,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                detail?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            if (info.failedCount > 0) {
                TextButton(onClick = onRetry) {
                    Text("Réessayer", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
