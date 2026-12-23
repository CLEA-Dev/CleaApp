package com.drcmind.cleaapp.ui.menstrual

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.domain.model.CycleInputValidator
import com.drcmind.cleaapp.domain.model.PredictionSource
import com.drcmind.cleaapp.domain.model.getCurrentDay
import com.drcmind.cleaapp.domain.model.getPhaseDescription
import com.drcmind.cleaapp.domain.model.getPhaseName
import com.drcmind.cleaapp.domain.model.uncertaintyNote
import com.drcmind.cleaapp.ui.components.CleaLogo
import com.drcmind.cleaapp.ui.components.MedicalDisclaimerFooter
import com.drcmind.cleaapp.ui.components.SyncStatusBanner
import com.drcmind.cleaapp.ui.home.DailyMessageCard
import com.drcmind.cleaapp.ui.home.HomeShortcutCards
import com.drcmind.cleaapp.ui.home.HomeViewModel
import com.drcmind.cleaapp.ui.home.NextRuleCard
import com.drcmind.cleaapp.ui.menstrual.components.ActionSmallCard
import com.drcmind.cleaapp.ui.menstrual.components.AddLogBottomSheet
import com.drcmind.cleaapp.ui.menstrual.components.CompleteCycleDialog
import com.drcmind.cleaapp.ui.menstrual.components.CycleHistoryDialog
import com.drcmind.cleaapp.ui.menstrual.components.CycleStatusCard
import com.drcmind.cleaapp.ui.menstrual.components.MenstrualCalendar
import com.drcmind.cleaapp.ui.menstrual.components.PredictionBanner
import com.drcmind.cleaapp.ui.menstrual.components.StartCycleCard
import com.drcmind.cleaapp.ui.menstrual.components.StartCycleDialog
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenstrualDashboardScreen(
    viewModel: MenstrualViewModel = koinViewModel(),
    onNavigateToProfile: () -> Unit,
    homeViewModel: HomeViewModel = koinViewModel(),
    onNavigateToGuides: () -> Unit = {},
    onNavigateToPlanning: () -> Unit = {},
    onNavigateToAccount: () -> Unit = onNavigateToProfile
) {
    val state by viewModel.state.collectAsState()
    val homeState by homeViewModel.state.collectAsState()
    var showAddLogSheet by remember { mutableStateOf(false) }
    var showCompleteDialog by remember { mutableStateOf(false) }
    var showStartCycleDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }

    val dashboard = state.dashboard

    // Affichage des erreurs éventuelles
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHostState.showSnackbar(it)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    CleaLogo(horizontal = true)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                actions = {
                    IconButton(onClick = { viewModel.openHistory() }) {
                        Icon(Icons.Default.History, contentDescription = "Historique des cycles")
                    }
                    IconButton(onClick = onNavigateToAccount) {
                        state.user?.name?.let { name ->
                            Surface(
                                modifier = Modifier.size(34.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = name.trim().firstOrNull()?.uppercase() ?: "?",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        } ?: Icon(Icons.Default.Person, contentDescription = "Profil")
                    }
                }
            )
        },
        floatingActionButton = {
            val todayLogged = dashboard?.activeCycle?.cycleDays?.any { it.date == today } ?: false

            if (dashboard?.activeCycle != null && !todayLogged) {
                ExtendedFloatingActionButton(
                    onClick = { showAddLogSheet = true },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Noter ma journée") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {

            if (state.isLoading && dashboard == null) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                PullToRefreshBox(
                    isRefreshing = state.isLoading || homeState.isLoading,
                    onRefresh = {
                        viewModel.refreshAll()
                        homeViewModel.refreshDashboard()
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 340.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SyncStatusBanner(
                                info = state.syncInfo,
                                onRetry = viewModel::retrySync
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            state.user?.let { user ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Bonjour, ${user.name}\u00A0!",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Voici l'essentiel de votre suivi aujourd'hui.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            DailyMessageCard(
                                message = homeState.dashboard?.message,
                                isLoading = homeState.isLoading,
                                error = homeState.error,
                                fromCache = homeState.dashboard?.fromCache == true,
                                onRetry = homeViewModel::refreshDashboard
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            NextRuleCard(
                                info = homeState.dashboard?.nextPeriod,
                                isLoading = homeState.isLoading,
                                error = homeState.error,
                                fromCache = homeState.dashboard?.fromCache == true,
                                onRetry = homeViewModel::refreshDashboard
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            HomeShortcutCards(
                                onGuides = onNavigateToGuides,
                                onPlanning = onNavigateToPlanning,
                                onAccount = onNavigateToAccount
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "Mon Cycle",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        when {
                            dashboard == null && state.error != null -> {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer
                                        ),
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Impossible de charger votre cycle pour le moment.",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = state.error ?: "Vérifiez votre connexion puis réessayez.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Button(
                                                onClick = { viewModel.refreshAll() },
                                                shape = CircleShape
                                            ) {
                                                Text("Réessayer")
                                            }
                                        }
                                    }
                                }
                            }

                            dashboard?.activeCycle == null -> {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    StartCycleCard(onStart = { showStartCycleDialog = true })
                                }
                            }

                            else -> {
                                item {
                                    val activeCycle = requireNotNull(dashboard.activeCycle)
                                    val currentDay = activeCycle.getCurrentDay()
                                    val totalDays = dashboard.stats.averageCycleLength.takeIf { it > 0 }
                                        ?: activeCycle.cycleLength
                                        ?: 28
                                    val phase = dashboard.getPhaseName()
                                    val phaseDescription = dashboard.getPhaseDescription()

                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        CycleStatusCard(
                                            day = currentDay,
                                            totalDays = totalDays,
                                            phaseName = phase,
                                            description = phaseDescription
                                        )
                                        dashboard.predictions?.let { prediction ->
                                            PredictionBanner(
                                                text = "Prochaines règles prévues le ${prediction.predictedPeriodStart}",
                                                subText = "Fenêtre fertile du ${prediction.fertilityStart} au ${prediction.fertilityEnd}",
                                                confidence = prediction.confidence,
                                                note = prediction.uncertaintyNote(),
                                                isOffline = prediction.source != PredictionSource.REMOTE
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        MenstrualCalendar(
                                            month = state.calendarMonth,
                                            days = state.calendarDays,
                                            selectedDate = state.selectedCalendarDate,
                                            onMonthChange = { viewModel.showCalendarMonth(it) },
                                            onDaySelected = { viewModel.selectCalendarDay(it) }
                                        )
                                        if (state.isCalendarLoading) {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 8.dp),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        state.calendarError?.let { message ->
                                            Text(
                                                text = message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.padding(top = 8.dp)
                                            )
                                        }
                                    }
                                }

                                if (dashboard?.activeCycle != null) {
                                    FilledTonalButton(
                                        onClick = { showCompleteDialog = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ),
                                        shape = CircleShape
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                        Text("Terminer le cycle actuel")
                                    }
                                }
                            }
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ActionSmallCard(
                                    title = "Noter des symptômes",
                                    icon = Icons.Outlined.EditNote,
                                    onClick = {
                                        if (dashboard?.activeCycle != null) {
                                            showAddLogSheet = true
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Veuillez d'abord démarrer un cycle.")
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                ActionSmallCard(
                                    title = "Consulter les guides",
                                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                                    onClick = onNavigateToGuides,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            MedicalDisclaimerFooter(
                                modifier = Modifier.padding(bottom = 80.dp)
                            )
                        }
                    }
                }
            }

            if (state.isLoading && dashboard != null) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (showAddLogSheet) {
            AddLogBottomSheet(
                symptoms = state.symptoms,
                onDismiss = { showAddLogSheet = false },
                onSave = { date, flow, pain, mood, selectedSymptoms ->
                    dashboard?.activeCycle?.id?.let { cycleId ->
                        viewModel.addDailyLog(cycleId, date, flow, pain, mood, selectedSymptoms)
                    }
                    showAddLogSheet = false
                }
            )
        }

        if (showCompleteDialog) {
            dashboard?.activeCycle?.let { activeCycle ->
                CompleteCycleDialog(
                    startDate = activeCycle.startDate,
                    derivedPeriodLength = CycleInputValidator.derivePeriodLength(activeCycle.cycleDays),
                    onDismiss = { showCompleteDialog = false },
                    onConfirm = { endDate, cycleLen, periodLen ->
                        viewModel.completeCycle(activeCycle.id, endDate, cycleLen, periodLen)
                        showCompleteDialog = false
                    }
                )
            }
        }

        if (showStartCycleDialog) {
            StartCycleDialog(
                today = today,
                onDismiss = { showStartCycleDialog = false },
                onConfirm = { startDate, notes ->
                    viewModel.startNewCycle(startDate, notes)
                    showStartCycleDialog = false
                }
            )
        }

        if (state.history.isOpen) {
            CycleHistoryDialog(
                state = state.history,
                today = today,
                onClose = viewModel::closeHistory,
                onRefresh = viewModel::refreshHistory,
                onSelectCycle = viewModel::selectCycle,
                onCloseDetail = viewModel::closeCycleDetail,
                onSaveEdits = viewModel::updateCycleDetails,
                onDeleteCycle = viewModel::deleteCycle,
                onCompleteCycle = viewModel::completeCycle
            )
        }
    }
}
