package com.drcmind.cleaapp.ui.menstrual.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.domain.model.CalendarDay
import com.drcmind.cleaapp.domain.model.CalendarDayType
import com.drcmind.cleaapp.domain.model.CalendarMonth
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Calendrier menstruel accessible (#11).
 *
 * Principes :
 * - seuls les jours avec un flux réel sont marqués comme règles ;
 * - fertilité, ovulation et règles prévues ont chacune une **forme** distincte
 *   en plus de la couleur (cercle plein / cercle vide / carré / losange) ;
 * - chaque cellule expose une description TalkBack complète ;
 * - la sélection d'un jour affiche un détail textuel ;
 * - la navigation mensuelle est pilotée par l'appelant (ViewModel), donc
 *   sauvegardable, et reste utilisable avec une police agrandie.
 */
@Composable
fun MenstrualCalendar(
    month: String,
    days: List<CalendarDay>,
    selectedDate: String?,
    onMonthChange: (String) -> Unit,
    onDaySelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    today: String = CalendarMonth.today()
) {
    val daysByDate = remember(days) { days.associateBy { it.date } }
    val monthLabel = remember(month) { CalendarMonth.label(month) }
    val currentMonth = remember { CalendarMonth.current() }
    val weeks = remember(month) { buildMonthWeeks(month) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onMonthChange(CalendarMonth.shift(month, -1)) }) {
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = "Mois précédent",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = monthLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            IconButton(onClick = { onMonthChange(CalendarMonth.shift(month, 1)) }) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = "Mois suivant",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (month != currentMonth) {
            TextButton(
                onClick = { onMonthChange(currentMonth) },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Revenir à aujourd'hui")
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            // Une lettre suffit : l'en-tête reste lisible avec une police agrandie.
            listOf("L", "M", "M", "J", "V", "S", "D").forEachIndexed { index, day ->
                Text(
                    text = day,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            contentDescription = WEEKDAYS_FR[index]
                        },
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        weeks.forEach { weekCells ->
            Row(modifier = Modifier.fillMaxWidth()) {
                weekCells.forEach { cell ->
                    if (cell == null) {
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        DayItem(
                            day = cell.dayOfMonth,
                            date = cell.date,
                            state = daysByDate[cell.date],
                            isToday = cell.date == today,
                            isSelected = cell.date == selectedDate,
                            onClick = { onDaySelected(cell.date) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        CalendarLegend()
        Spacer(modifier = Modifier.height(12.dp))
        CalendarDayDetail(date = selectedDate, day = selectedDate?.let(daysByDate::get))
    }
}

@Composable
fun DayItem(
    day: Int,
    date: String,
    state: CalendarDay?,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = remember(date, state, isToday, isSelected) {
        buildDayDescription(date, state, isToday, isSelected)
    }
    val background = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        isToday -> MaterialTheme.colorScheme.surfaceVariant
        else -> Color.Transparent
    }
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.outline
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .minimumInteractiveComponentSize()
            .then(
                if (borderColor == Color.Transparent) {
                    Modifier
                } else {
                    Modifier.border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = CircleShape
                    )
                }
            )
            .clip(CircleShape)
            .background(background)
            .clickable(onClickLabel = "Sélectionner ce jour", onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                selected = isSelected
                onClick(label = "Sélectionner ce jour") {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = day.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected || state?.isActualPeriod == true) {
                    FontWeight.Bold
                } else {
                    FontWeight.Normal
                },
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                when {
                    state?.isActualPeriod == true -> ActualPeriodMarker(tag = "calendar-marker-period")
                    state?.isPredictedPeriod == true -> PredictedPeriodMarker(tag = "calendar-marker-predicted")
                }
                if (state?.isFertile == true && state?.isOvulation != true) {
                    FertileMarker(tag = "calendar-marker-fertile")
                }
                if (state?.isOvulation == true) {
                    OvulationMarker(tag = "calendar-marker-ovulation")
                }
            }
        }
    }
}

@Composable
fun CalendarLegend(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LegendItem(label = "Règles constatées") { ActualPeriodMarker() }
            LegendItem(label = "Règles prévues") { PredictedPeriodMarker() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LegendItem(label = "Fertile") { FertileMarker() }
            LegendItem(label = "Ovulation") { OvulationMarker() }
        }
    }
}

@Composable
private fun LegendItem(label: String, marker: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { }
    ) {
        marker()
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CalendarDayDetail(
    date: String?,
    day: CalendarDay?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (date == null) {
            Text(
                text = "Touchez un jour pour afficher son détail.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }

        Text(
            text = formatLongDate(date),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        val details = remember(day) { describeDay(day) }
        if (details.isEmpty()) {
            Text(
                text = "Aucune donnée enregistrée pour ce jour.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            details.forEach { detail ->
                Text(
                    text = "• ${detail.replaceFirstChar { it.titlecase(Locale.getDefault()) }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun ActualPeriodMarker(tag: String? = null) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(
        modifier = Modifier
            .size(7.dp)
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
    ) {
        drawCircle(color = color)
    }
}

@Composable
fun PredictedPeriodMarker(tag: String? = null) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(
        modifier = Modifier
            .size(7.dp)
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
    ) {
        drawCircle(
            color = color,
            radius = size.minDimension / 2 - 1.dp.toPx(),
            style = Stroke(width = 1.4.dp.toPx())
        )
    }
}

@Composable
fun FertileMarker(tag: String? = null) {
    val color = MaterialTheme.colorScheme.secondary
    Canvas(
        modifier = Modifier
            .size(7.dp)
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
    ) {
        drawRect(
            color = color,
            topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
            size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx())
        )
    }
}

@Composable
fun OvulationMarker(tag: String? = null) {
    val color = MaterialTheme.colorScheme.tertiary
    Canvas(
        modifier = Modifier
            .size(8.dp)
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
    ) {
        val path = Path().apply {
            moveTo(size.width / 2, 0f)
            lineTo(size.width, size.height / 2)
            lineTo(size.width / 2, size.height)
            lineTo(0f, size.height / 2)
            close()
        }
        drawPath(path = path, color = color)
    }
}

private fun buildDayDescription(
    date: String,
    state: CalendarDay?,
    isToday: Boolean,
    isSelected: Boolean
): String {
    val labels = describeDay(state)
    val prefix = formatLongDate(date)
    val parts = buildList {
        add(prefix)
        addAll(labels)
        if (isToday) add("aujourd'hui")
        if (isSelected) add("sélectionné")
    }
    return parts.joinToString(", ")
}

private fun describeDay(state: CalendarDay?): List<String> {
    if (state == null) return emptyList()
    return when (state.type) {
        CalendarDayType.ACTUAL_PERIOD -> buildList {
            add("règles constatées")
            flowLabel(state.flow)?.let(::add)
        }
        CalendarDayType.ACTUAL_LOGGED -> listOf("jour suivi, sans saignement")
        CalendarDayType.PREDICTED_PERIOD -> listOf("règles prévues, estimation")
        CalendarDayType.OVULATION -> listOf("ovulation prévue, estimation")
        CalendarDayType.FERTILE -> listOf("jour fertile, estimation")
        CalendarDayType.NEUTRAL -> emptyList()
    }
}

private fun flowLabel(flow: String?): String? = when (flow) {
    "SPOTTING" -> "flux très léger"
    "LIGHT" -> "flux léger"
    "MEDIUM" -> "flux moyen"
    "HEAVY" -> "flux abondant"
    else -> null
}

private fun formatLongDate(date: String): String {
    val locale = Locale.getDefault()
    val value = runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val parsed: Date = parser.parse(date) ?: return@runCatching date
        SimpleDateFormat("EEEE d MMMM yyyy", locale).format(parsed)
    }.getOrDefault(date)
    return value.replaceFirstChar { it.titlecase(locale) }
}

private data class CalendarCell(val dayOfMonth: Int, val date: String)

private fun buildMonthWeeks(month: String): List<List<CalendarCell?>> {
    val calendar = CalendarMonth.toCalendar(month)
    val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Calendar.DAY_OF_WEEK : dimanche = 1. La semaine commence le lundi.
    val firstDayOffset = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    val cells = mutableListOf<CalendarCell?>()
    repeat(firstDayOffset) { cells.add(null) }
    for (day in 1..daysInMonth) {
        calendar.set(Calendar.DAY_OF_MONTH, day)
        cells.add(CalendarCell(dayOfMonth = day, date = formatter.format(calendar.time)))
    }
    while (cells.size % 7 != 0) {
        cells.add(null)
    }
    return cells.chunked(7)
}

private val WEEKDAYS_FR = listOf(
    "Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche"
)
