package com.drcmind.cleaapp.ui.menstrual.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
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

/**
 * Clôture d'un cycle avec validation explicite (#32) : les durées invalides
 * ne sont plus remplacées silencieusement par 28 et 5.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompleteCycleDialog(
    startDate: String,
    derivedPeriodLength: Int = CycleInputValidator.MIN_PERIOD_LENGTH,
    onDismiss: () -> Unit,
    onConfirm: (endDate: String, cycleLength: Int, periodLength: Int) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    var endDate by remember { mutableStateOf(today) }
    var periodLength by remember { mutableStateOf(derivedPeriodLength.toString()) }
    var cycleLength by remember { mutableStateOf(
        (CycleInputValidator.deriveCycleLength(startDate, today) ?: 28).toString()
    ) }
    var endDateError by remember { mutableStateOf<String?>(null) }
    var cycleLengthError by remember { mutableStateOf<String?>(null) }
    var periodLengthError by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = CycleDateFormats.toUtcMillis(endDate),
        yearRange = CycleInputValidator.MIN_YEAR..Calendar.getInstance().get(Calendar.YEAR)
    )

    if (showPicker) {
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                Button(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        CycleDateFormats.fromUtcMillis(millis)?.let { selected ->
                            endDate = selected
                            endDateError = null
                        }
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Annuler") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    fun validateAll(): Triple<String, Int, Int>? {
        val validEnd = when (val result = CycleInputValidator.validateEndDate(endDate, startDate, today)) {
            is CycleInputResult.Invalid -> {
                endDateError = result.message
                return null
            }
            is CycleInputResult.Valid -> {
                endDateError = null
                result.value
            }
        }
        val derivedCycleLength = CycleInputValidator.deriveCycleLength(startDate, validEnd)
        if (derivedCycleLength == null) {
            endDateError = "La durée du cycle ne peut pas être calculée à partir de ces dates."
            return null
        }
        val validCycleLength = when (val result = CycleInputValidator.validateCycleLength(
            cycleLength,
            derivedCycleLength
        )) {
            is CycleInputResult.Invalid -> {
                cycleLengthError = result.message
                return null
            }
            is CycleInputResult.Valid -> {
                cycleLengthError = null
                result.value
            }
        }
        val validPeriodLength = when (val result = CycleInputValidator.validatePeriodLength(
            periodLength,
            derivedPeriodLength.coerceAtLeast(CycleInputValidator.MIN_PERIOD_LENGTH)
        )) {
            is CycleInputResult.Invalid -> {
                periodLengthError = result.message
                return null
            }
            is CycleInputResult.Valid -> {
                periodLengthError = null
                result.value
            }
        }
        return Triple(validEnd, validCycleLength, validPeriodLength)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clôturer le cycle", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Confirmez la date de fin et les durées de ce cycle. En cas de doute, laissez les valeurs calculées.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = endDate,
                    onValueChange = {
                        endDate = it
                        endDateError = null
                    },
                    label = { Text("Date de fin (AAAA-MM-JJ)") },
                    isError = endDateError != null,
                    supportingText = endDateError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = { showPicker = true }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Choisir une date")
                        }
                    }
                )
                OutlinedTextField(
                    value = periodLength,
                    onValueChange = {
                        periodLength = it
                        periodLengthError = null
                    },
                    label = { Text("Durée des règles (jours)") },
                    isError = periodLengthError != null,
                    supportingText = periodLengthError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cycleLength,
                    onValueChange = {
                        cycleLength = it
                        cycleLengthError = null
                    },
                    label = { Text("Durée totale du cycle (jours)") },
                    isError = cycleLengthError != null,
                    supportingText = cycleLengthError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                validateAll()?.let { (validEnd, validCycle, validPeriod) ->
                    onConfirm(validEnd, validCycle, validPeriod)
                }
            }) {
                Text("Valider et Calculer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
        shape = MaterialTheme.shapes.extraLarge
    )
}
