package com.drcmind.cleaapp.ui.menstrual.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.domain.model.CycleInputResult
import com.drcmind.cleaapp.domain.model.CycleInputValidator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Saisie d'un cycle, avec choix de la date de début des dernières règles
 * (aujourd'hui ou une date antérieure) (#32).
 *
 * Les saisies invalides sont signalées explicitement : aucune valeur par
 * défaut silencieuse n'est substituée.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartCycleDialog(
    today: String,
    onDismiss: () -> Unit,
    onConfirm: (startDate: String, notes: String?) -> Unit
) {
    var startDate by remember { mutableStateOf(today) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = CycleDateFormats.toUtcMillis(startDate),
        yearRange = CycleInputValidator.MIN_YEAR..currentYear
    )

    if (showPicker) {
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                Button(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        CycleDateFormats.fromUtcMillis(millis)?.let { selected ->
                            startDate = selected
                            error = null
                        }
                    }
                    showPicker = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Annuler") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Démarrer un cycle", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Indiquez la date de début de vos dernières règles. Vous pouvez saisir une date antérieure à aujourd'hui.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = startDate,
                    onValueChange = {
                        startDate = it
                        error = null
                    },
                    label = { Text("Date de début (AAAA-MM-JJ)") },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = { showPicker = true }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Choisir une date")
                        }
                    }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (facultatif)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                when (val result = CycleInputValidator.validateStartDate(startDate, today)) {
                    is CycleInputResult.Invalid -> error = result.message
                    is CycleInputResult.Valid -> onConfirm(
                        result.value,
                        notes.trim().takeIf { it.isNotEmpty() }
                    )
                }
            }) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
        shape = MaterialTheme.shapes.extraLarge
    )
}

/** Conversions `yyyy-MM-dd` ↔ millis UTC pour le sélecteur de date. */
internal object CycleDateFormats {
    private const val PATTERN = "yyyy-MM-dd"
    private val UTC = TimeZone.getTimeZone("UTC")

    fun toUtcMillis(date: String): Long? = runCatching {
        SimpleDateFormat(PATTERN, Locale.US).apply { timeZone = UTC }.parse(date)?.time
    }.getOrNull()

    fun fromUtcMillis(millis: Long): String? = runCatching {
        SimpleDateFormat(PATTERN, Locale.US).apply { timeZone = UTC }.format(Date(millis))
    }.getOrNull()

    /** Affichage français `jj/mm/aaaa` pour l'historique. */
    fun toFrenchDisplay(date: String): String {
        val parsed = toUtcMillis(date) ?: return date
        return SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).apply { timeZone = UTC }.format(Date(parsed))
    }
}
