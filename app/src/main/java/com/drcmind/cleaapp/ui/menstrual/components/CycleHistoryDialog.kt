package com.drcmind.cleaapp.ui.menstrual.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.drcmind.cleaapp.data.model.FlowLevel
import com.drcmind.cleaapp.data.model.Mood
import com.drcmind.cleaapp.domain.model.CycleHistoryState
import com.drcmind.cleaapp.domain.model.CycleInputResult
import com.drcmind.cleaapp.domain.model.CycleInputValidator
import com.drcmind.cleaapp.domain.model.MenstrualCycle
import com.drcmind.cleaapp.domain.model.SyncStatus
import com.drcmind.cleaapp.ui.menstrual.components.CycleDateFormats.toFrenchDisplay

/**
 * Historique consultable et éditable des cycles, y compris antérieurs (#32).
 *
 * Toutes les actions passent par le ViewModel puis le repository local-first :
 * elles restent visibles hors ligne et sont intégrées à l'outbox de synchro.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleHistoryDialog(
    state: CycleHistoryState,
    today: String,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    onSelectCycle: (String) -> Unit,
    onCloseDetail: () -> Unit,
    onSaveEdits: (
        id: String,
        startDate: String,
        endDate: String?,
        cycleLength: Int?,
        periodLength: Int?,
        notes: String?
    ) -> Unit,
    onDeleteCycle: (String) -> Unit,
    onCompleteCycle: (id: String, endDate: String, cycleLength: Int, periodLength: Int) -> Unit
) {
    var isEditing by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showCompleteDialog by remember { mutableStateOf(false) }
    val selected = state.selectedCycle

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                when {
                                    isEditing && selected != null -> "Modifier le cycle"
                                    selected != null -> "Détails du cycle"
                                    else -> "Historique des cycles"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = {
                                    when {
                                        isEditing -> isEditing = false
                                        selected != null -> onCloseDetail()
                                        else -> onClose()
                                    }
                                }
                            ) {
                                Icon(
                                    if (selected != null || isEditing) Icons.AutoMirrored.Filled.ArrowBack
                                    else Icons.Default.Close,
                                    contentDescription = if (selected != null || isEditing) "Retour" else "Fermer"
                                )
                            }
                        },
                        actions = {
                            if (selected == null) {
                                IconButton(onClick = onRefresh) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Actualiser l'historique")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = MaterialTheme.colorScheme.onPrimary,
                            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                            actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            ) { padding ->
                Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                    state.actionMessage?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    state.actionError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    if (state.isLoading || state.isDetailLoading) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    when {
                        isEditing && selected != null -> CycleEditForm(
                            cycle = selected,
                            today = today,
                            onCancel = { isEditing = false },
                            onSave = { start, end, cycleLen, periodLen, notes ->
                                onSaveEdits(selected.id, start, end, cycleLen, periodLen, notes)
                                isEditing = false
                            }
                        )

                        selected != null -> CycleDetailContent(
                            cycle = selected,
                            onEdit = { isEditing = true },
                            onDelete = { showDeleteConfirmation = true },
                            onComplete = { showCompleteDialog = true }
                        )

                        else -> CycleListContent(
                            state = state,
                            onSelectCycle = onSelectCycle,
                            onRefresh = onRefresh
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirmation && selected != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Supprimer ce cycle ?") },
            text = { Text("Le cycle et ses journées associées seront supprimés. Cette action est définitive.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmation = false
                        onDeleteCycle(selected.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) { Text("Annuler") }
            }
        )
    }

    if (showCompleteDialog && selected != null) {
        val derivedPeriodLength = CycleInputValidator.derivePeriodLength(selected.cycleDays)
        CompleteCycleDialog(
            startDate = selected.startDate,
            derivedPeriodLength = derivedPeriodLength,
            onDismiss = { showCompleteDialog = false },
            onConfirm = { endDate, cycleLen, periodLen ->
                onCompleteCycle(selected.id, endDate, cycleLen, periodLen)
                showCompleteDialog = false
            }
        )
    }
}

@Composable
private fun CycleListContent(
    state: CycleHistoryState,
    onSelectCycle: (String) -> Unit,
    onRefresh: () -> Unit
) {
    when {
        state.error != null -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = state.error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(onClick = onRefresh) { Text("Réessayer") }
            }
        }
        state.cycles.isEmpty() && !state.isLoading -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Aucun cycle enregistré", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Vos cycles passés apparaîtront ici dès que vous les aurez saisis.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.cycles, key = { it.id }) { cycle ->
                CycleHistoryItem(cycle = cycle, onClick = { onSelectCycle(cycle.id) })
            }
        }
    }
}

@Composable
private fun CycleHistoryItem(cycle: MenstrualCycle, onClick: () -> Unit) {
    val statusLabel = if (cycle.status.equals("ACTIVE", ignoreCase = true)) "En cours" else "Terminé"
    val endLabel = cycle.endDate?.let { " au ${toFrenchDisplay(it)}" } ?: " (en cours)"
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Du ${toFrenchDisplay(cycle.startDate)}$endLabel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(text = statusLabel)
            }
            val durations = buildList {
                cycle.cycleLength?.let { add("Cycle : $it j") }
                cycle.periodLength?.let { add("Règles : $it j") }
                add("${cycle.cycleDays.size} journée(s)")
            }
            Text(durations.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            cycle.notes?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
            SyncBadge(cycle.syncStatus.name)
        }
    }
}

@Composable
private fun StatusBadge(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SyncBadge(wireStatus: String) {
    val status = SyncStatus.fromWire(wireStatus)
    val label = when (status) {
        SyncStatus.SYNCED -> "Synchronisé"
        SyncStatus.PENDING -> "En attente de synchronisation"
        SyncStatus.FAILED -> "Échec de synchronisation"
    }
    val color = when (status) {
        SyncStatus.SYNCED -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        SyncStatus.PENDING -> MaterialTheme.colorScheme.tertiary
        SyncStatus.FAILED -> MaterialTheme.colorScheme.error
    }
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
}

@Composable
private fun CycleDetailContent(
    cycle: MenstrualCycle,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onComplete: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Début", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(8.dp))
                        Text(toFrenchDisplay(cycle.startDate), fontWeight = FontWeight.Bold)
                    }
                    cycle.endDate?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Fin", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(8.dp))
                            Text(toFrenchDisplay(it), fontWeight = FontWeight.Bold)
                        }
                    }
                    cycle.cycleLength?.let { Text("Durée du cycle : $it j") }
                    cycle.periodLength?.let { Text("Durée des règles : $it j") }
                    StatusBadge(if (cycle.status.equals("ACTIVE", ignoreCase = true)) "En cours" else "Terminé")
                    cycle.notes?.takeIf { it.isNotBlank() }?.let {
                        Text("Notes : $it", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                    SyncBadge(cycle.syncStatus.name)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Modifier")
                }
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Supprimer")
                }
            }
        }
        if (cycle.status.equals("ACTIVE", ignoreCase = true)) {
            item {
                Button(onClick = onComplete, modifier = Modifier.fillMaxWidth()) {
                    Text("Clôturer ce cycle")
                }
            }
        }
        item { HorizontalDivider() }
        item {
            Text("Journées enregistrées", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (cycle.cycleDays.isEmpty()) {
            item {
                Text(
                    "Aucune journée détaillée pour ce cycle.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(cycle.cycleDays, key = { it.id }) { day ->
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val flowFr = FlowLevel.entries.firstOrNull {
                        it.name.equals(day.flow, ignoreCase = true)
                    }?.toFrenchLabel() ?: day.flow
                    Text(
                        "${toFrenchDisplay(day.date)} · Flux : $flowFr",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    val details = buildList {
                        day.painLevel?.let { add("Douleur : $it/10") }
                        day.mood?.let { raw ->
                            val moodFr = Mood.entries.firstOrNull {
                                it.name.equals(raw, ignoreCase = true)
                            }?.toFrenchLabel() ?: raw.lowercase()
                            add("Humeur : $moodFr")
                        }
                        day.temperature?.let { add("Temp. : $it °C") }
                        day.weight?.let { add("Poids : $it kg") }
                    }
                    if (details.isNotEmpty()) {
                        Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                    day.notes?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CycleEditForm(
    cycle: MenstrualCycle,
    today: String,
    onCancel: () -> Unit,
    onSave: (
        startDate: String,
        endDate: String?,
        cycleLength: Int?,
        periodLength: Int?,
        notes: String?
    ) -> Unit
) {
    var startDate by remember(cycle.id) { mutableStateOf(cycle.startDate) }
    var endDate by remember(cycle.id) { mutableStateOf(cycle.endDate.orEmpty()) }
    var cycleLength by remember(cycle.id) { mutableStateOf(cycle.cycleLength?.toString().orEmpty()) }
    var periodLength by remember(cycle.id) { mutableStateOf(cycle.periodLength?.toString().orEmpty()) }
    var notes by remember(cycle.id) { mutableStateOf(cycle.notes.orEmpty()) }
    var error by remember(cycle.id) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Modifiez les informations du cycle. Laissez un champ vide pour conserver ou laisser la valeur non renseignée.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = startDate,
            onValueChange = { startDate = it; error = null },
            label = { Text("Date de début (AAAA-MM-JJ)") },
            isError = error != null,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = endDate,
            onValueChange = { endDate = it; error = null },
            label = { Text("Date de fin (facultatif)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = cycleLength,
            onValueChange = { cycleLength = it; error = null },
            label = { Text("Durée du cycle en jours (facultatif, 1-100)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = periodLength,
            onValueChange = { periodLength = it; error = null },
            label = { Text("Durée des règles en jours (facultatif, 1-30)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it; error = null },
            label = { Text("Notes") },
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val parsed = validateEditForm(startDate, endDate, cycleLength, periodLength, today)
                    when (parsed) {
                        is CycleInputResult.Invalid -> error = parsed.message
                        is CycleInputResult.Valid -> onSave(
                            parsed.value.startDate,
                            parsed.value.endDate,
                            parsed.value.cycleLength,
                            parsed.value.periodLength,
                            notes.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Enregistrer") }
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Annuler") }
        }
    }
}

private data class ValidatedCycleEdit(
    val startDate: String,
    val endDate: String?,
    val cycleLength: Int?,
    val periodLength: Int?
)

private fun validateEditForm(
    startDate: String,
    endDate: String,
    cycleLength: String,
    periodLength: String,
    today: String
): CycleInputResult<ValidatedCycleEdit> {
    val validStart = when (val result = CycleInputValidator.validateStartDate(startDate, today)) {
        is CycleInputResult.Invalid -> return result
        is CycleInputResult.Valid -> result.value
    }
    val validEnd = when {
        endDate.isBlank() -> null
        else -> when (val result = CycleInputValidator.validateEndDate(endDate, validStart, today)) {
            is CycleInputResult.Invalid -> return result
            is CycleInputResult.Valid -> result.value
        }
    }
    val validCycleLength = when {
        cycleLength.isBlank() -> null
        else -> {
            val raw = cycleLength.trim().toIntOrNull()
                ?: return CycleInputResult.Invalid("Saisissez un nombre entier pour la durée du cycle.")
            when (val result = CycleInputValidator.validateCycleLengthRange(raw)) {
                is CycleInputResult.Invalid -> return result
                is CycleInputResult.Valid -> result.value
            }
        }
    }
    val validPeriodLength = when {
        periodLength.isBlank() -> null
        else -> {
            val raw = periodLength.trim().toIntOrNull()
                ?: return CycleInputResult.Invalid("Saisissez un nombre entier pour la durée des règles.")
            when (val result = CycleInputValidator.validatePeriodLengthRange(raw)) {
                is CycleInputResult.Invalid -> return result
                is CycleInputResult.Valid -> result.value
            }
        }
    }
    return CycleInputResult.Valid(
        ValidatedCycleEdit(validStart, validEnd, validCycleLength, validPeriodLength)
    )
}
