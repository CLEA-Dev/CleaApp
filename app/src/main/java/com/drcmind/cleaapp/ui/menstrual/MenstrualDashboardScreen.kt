package com.drcmind.cleaapp.ui.menstrual

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.domain.model.getCurrentDay
import com.drcmind.cleaapp.domain.model.getPhaseName
import com.drcmind.cleaapp.ui.components.CleaCountBadge
import com.drcmind.cleaapp.ui.components.CleaLogo
import com.drcmind.cleaapp.ui.components.SyncStatusBanner
import com.drcmind.cleaapp.ui.home.DailyMessageCard
import com.drcmind.cleaapp.ui.home.HomeShortcutCards
import com.drcmind.cleaapp.ui.home.HomeViewModel
import com.drcmind.cleaapp.ui.home.NextRuleCard
import com.drcmind.cleaapp.ui.menstrual.components.ActionSmallCard
import com.drcmind.cleaapp.ui.menstrual.components.AddLogBottomSheet
import com.drcmind.cleaapp.ui.menstrual.components.CompleteCycleDialog
import com.drcmind.cleaapp.ui.menstrual.components.CycleStatusCard
import com.drcmind.cleaapp.ui.menstrual.components.MenstrualCalendar
import com.drcmind.cleaapp.ui.menstrual.components.StartCycleCard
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
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    
    val dashboard = state.dashboard

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text("CLEA",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                navigationIcon = {
                    CleaLogo(
                        horizontal = true,
                        modifier = Modifier.padding(start = 16.dp)
                    )
                },
                actions = {
                    val syncBadgeCount = state.syncInfo.pendingCount + state.syncInfo.failedCount
                    val syncBadgeFailed = state.syncInfo.failedCount > 0
                    IconButton(onClick = onNavigateToAccount) {
                        CleaCountBadge(
                            count = syncBadgeCount,
                            description = "Profil",
                            badgeContainerColor = if (syncBadgeFailed) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            },
                            badgeContentColor = if (syncBadgeFailed) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onTertiary
                            }
                        ) {
                            state.user?.name?.let { name ->
                                Surface(
                                    modifier = Modifier.size(32.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = name.take(1).uppercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            } ?: Icon(Icons.Default.Person, contentDescription = null)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
            val todayLogged = dashboard?.activeCycle?.cycleDays?.any { it.date == today } ?: false
            
            if (dashboard?.activeCycle != null && !todayLogged) {
                ExtendedFloatingActionButton(
                    onClick = { showAddLogSheet = true },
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
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.primary)
            } else {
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(48.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = user.name.take(1).uppercase(),
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Bonjour, ${user.name}\u00A0!",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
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
                        Text(text = "Mon Cycle", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }

                    when {
                        dashboard?.activeCycle == null && state.error != null && dashboard == null -> {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                                    shape = RoundedCornerShape(16.dp)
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
                                        Button(onClick = { viewModel.refreshAll() }) {
                                            Text("Réessayer")
                                        }
                                    }
                                }
                            }
                        }

                        dashboard?.activeCycle == null -> {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                StartCycleCard(onStart = { viewModel.startNewCycle() })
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

                                CycleStatusCard(
                                    day = currentDay,
                                    totalDays = totalDays,
                                    phaseName = phase,
                                    description = "Votre énergie est au sommet. Moment idéal pour briller et diriger."
                                )
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                                Button(
                                    onClick = { showCompleteDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Terminer le cycle actuel")
                                }
                            }
                        }
                    }

                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            ActionSmallCard(
                                title = "Symptômes",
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
                                title = "Guides",
                                onClick = onNavigateToGuides,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (state.isLoading && dashboard != null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter), color = MaterialTheme.colorScheme.primary)
            }
            
            // Affichage des erreurs éventuelles
            LaunchedEffect(state.error) {
                state.error?.let {
                    snackbarHostState.showSnackbar(it)
                }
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
            CompleteCycleDialog(
                onDismiss = { showCompleteDialog = false },
                onConfirm = { endDate, cycleLen, periodLen ->
                    dashboard?.activeCycle?.id?.let { id ->
                        viewModel.completeCycle(id, endDate, cycleLen, periodLen)
                    }
                    showCompleteDialog = false
                }
            )
        }
    }
}
