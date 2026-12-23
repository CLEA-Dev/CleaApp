package com.drcmind.cleaapp.ui.menstrual.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.data.model.FlowLevel
import com.drcmind.cleaapp.data.model.Mood
import com.drcmind.cleaapp.domain.model.Symptom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddLogBottomSheet(
    symptoms: List<Symptom>,
    onDismiss: () -> Unit,
    onSave: (date: String, flow: String, pain: Int, mood: String, selectedSymptoms: List<String>) -> Unit,
    initialDate: String? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Utilisation de SimpleDateFormat pour la compatibilité offline sans desugaring
    val selectedDate = remember(initialDate) {
        initialDate ?: SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    // Défaut neutre : ne jamais supposer un saignement moyen sans saisie explicite
    var selectedFlow by remember { mutableStateOf(FlowLevel.NONE) }
    var selectedMood by remember { mutableStateOf(Mood.NORMAL) }
    var painLevel by remember { mutableFloatStateOf(0f) }
    val selectedSymptomIds = remember { mutableStateListOf<String>() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Comment allez-vous ?",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer")
                }
            }

            SectionTitle("Flux menstruel")
            FlowSelector(selectedFlow = selectedFlow, onFlowSelected = { selectedFlow = it })

            SectionTitle("Votre humeur")
            MoodSelector(selectedMood = selectedMood, onMoodSelected = { selectedMood = it })

            val painInt = painLevel.toInt()
            val painQualifier = when (painInt) {
                0 -> "Aucune"
                in 1..3 -> "Légère"
                in 4..6 -> "Modérée"
                else -> "Forte"
            }
            SectionTitle("Douleur : $painInt/10 ($painQualifier)")
            Slider(
                value = painLevel,
                onValueChange = { painLevel = it },
                valueRange = 0f..10f,
                steps = 9,
                modifier = Modifier.semantics {
                    stateDescription = "$painInt sur 10, $painQualifier"
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                )
            )

            SectionTitle("Symptômes")
            SymptomGrid(
                symptoms = symptoms,
                selectedIds = selectedSymptomIds,
                onToggleSymptom = { id ->
                    if (selectedSymptomIds.contains(id)) selectedSymptomIds.remove(id)
                    else selectedSymptomIds.add(id)
                }
            )

            Button(
                onClick = {
                    onSave(
                        selectedDate,
                        selectedFlow.name,
                        painInt,
                        selectedMood.name,
                        selectedSymptomIds.toList()
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = CircleShape
            ) {
                Text("Enregistrer", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowSelector(selectedFlow: FlowLevel, onFlowSelected: (FlowLevel) -> Unit) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FlowLevel.entries.forEach { level ->
            val isSelected = level == selectedFlow
            FilterChip(
                selected = isSelected,
                onClick = { onFlowSelected(level) },
                label = { Text(level.toFrenchLabel()) },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                },
                shape = MaterialTheme.shapes.small
            )
        }
    }
}

@Composable
fun MoodSelector(selectedMood: Mood, onMoodSelected: (Mood) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Mood.entries.forEach { mood ->
            val isSelected = mood == selectedMood
            val emoji = when (mood) {
                Mood.VERY_BAD -> "😫"
                Mood.BAD -> "😔"
                Mood.NORMAL -> "😐"
                Mood.GOOD -> "🙂"
                Mood.VERY_GOOD -> "😊"
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent
                    )
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onMoodSelected(mood) }
                    )
                    .padding(vertical = 8.dp, horizontal = 2.dp)
            ) {
                Text(emoji, style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = mood.toFrenchLabel(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SymptomGrid(
    symptoms: List<Symptom>,
    selectedIds: List<String>,
    onToggleSymptom: (String) -> Unit
) {
    if (symptoms.isEmpty()) {
        Text(
            text = "Aucun symptôme disponible pour le moment.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        symptoms.forEach { symptom ->
            val isSelected = selectedIds.contains(symptom.id)
            FilterChip(
                selected = isSelected,
                onClick = { onToggleSymptom(symptom.id) },
                label = { Text(symptom.name) },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                },
                shape = MaterialTheme.shapes.small
            )
        }
    }
}

internal fun FlowLevel.toFrenchLabel(): String = when (this) {
    FlowLevel.NONE -> "Aucun"
    FlowLevel.SPOTTING -> "Spotting"
    FlowLevel.LIGHT -> "Léger"
    FlowLevel.MEDIUM -> "Moyen"
    FlowLevel.HEAVY -> "Abondant"
}

internal fun Mood.toFrenchLabel(): String = when (this) {
    Mood.VERY_BAD -> "Très bas"
    Mood.BAD -> "Bas"
    Mood.NORMAL -> "Neutre"
    Mood.GOOD -> "Bien"
    Mood.VERY_GOOD -> "Très bien"
}
