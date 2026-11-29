package com.kairos.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kairos.app.R
import com.kairos.app.data.calendar.BusyResult
import com.kairos.app.data.model.AppSettings
import com.kairos.app.data.model.SavedFilter
import com.kairos.app.data.model.Quadrant
import com.kairos.app.data.model.Task
import com.kairos.app.domain.ai.Classification
import com.kairos.app.domain.ai.EnhancedTask
import com.kairos.app.domain.focus.FocusSelector
import com.kairos.app.domain.planning.DayPlan
import com.kairos.app.ui.KairosViewModel
import com.kairos.app.ui.archive.ArchiveScreen
import com.kairos.app.ui.components.rememberMinuteClock
import com.kairos.app.ui.editor.TaskEditorScreen
import com.kairos.app.ui.focus.FocusScreen
import com.kairos.app.ui.guide.GuideScreen
import com.kairos.app.ui.labels.LabelsScreen
import com.kairos.app.ui.matrix.LocalNextBlocks
import com.kairos.app.ui.matrix.MatrixScreen
import com.kairos.app.ui.planning.PlanningScreen
import com.kairos.app.ui.pomodoro.PomodoroViewModel
import com.kairos.app.ui.pomodoro.PomodoroScreen
import com.kairos.app.ui.settings.SettingsScreen

private object Routes {
    const val MATRIX = "matrix"
    const val FOCUS = "focus"
    const val LABELS = "labels"
    const val SETTINGS = "settings"
    const val POMODORO = "pomodoro"
    const val ARCHIVE = "archive"
    const val GUIDE = "guide"
    const val PLANNING = "planning"
    const val EDITOR = "editor?taskId={taskId}&quadrant={quadrant}&title={title}"
}

@Composable
fun KairosNavHost(
    factory: ViewModelProvider.Factory,
    settings: AppSettings,
    aiEnabled: Boolean,
    geminiKey: String,
    openRouterKey: String,
    reformulateTask: suspend (title: String, note: String, subtasks: List<String>) -> Result<EnhancedTask>,
    suggestClassify: suspend (title: String, note: String) -> Result<Classification>,
    suggestSubtasks: suspend (title: String, note: String) -> Result<List<String>>,
    onSetAiProvider: (Int) -> Unit,
    onSetAiKey: (provider: Int, key: String) -> Unit,
    onTestAi: suspend (provider: Int) -> Result<Unit>,
    onSetAiModel: (provider: Int, model: String) -> Unit,
    onListAiModels: suspend (provider: Int) -> Result<List<String>>,
    onSetThemeMode: (Int) -> Unit,
    onSetLanguage: (Int) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetPalette: (Int) -> Unit,
    onSetCustomPalette: (doColor: String, schedule: String, delegate: String, eliminate: String) -> Unit,
    onSetUrgencyThreshold: (Int) -> Unit,
    onSetSwimLanes: (Boolean) -> Unit,
    onSetArchivePurgeDays: (Int) -> Unit,
    onSetShowGuide: (Boolean) -> Unit,
    onSetPomodoroStyle: (Boolean) -> Unit,
    onSetPomodoroDurations: (focus: Int, shortBreak: Int, longBreak: Int, cycles: Int) -> Unit,
    onSetRemindersEnabled: (Boolean) -> Unit,
    onSetReminderLead: (Int) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onSetQuadrantSort: (Int) -> Unit = {},
    onSetFocusDueWeight: (Int) -> Unit = {},
    onSetPlanningHours: (start: Int, end: Int) -> Unit = { _, _ -> },
    onSetCalendarEnabled: (Boolean) -> Unit = {},
    onSetIcalUrl: (String) -> Unit = {},
    onTestIcal: suspend (String) -> Result<Int> = { Result.failure(IllegalStateException()) },
    /** Créneaux occupés des agendas sur [from, to[ (time-blocking). */
    loadBusy: suspend (from: Long, to: Long) -> BusyResult = { _, _ -> BusyResult() },
    /** Signal (compteur) d'ouverture directe du Pomodoro depuis une notification ou un raccourci. */
    pomodoroLaunch: Int = 0,
    /** Raccourcis d'application : compteurs déclencheurs (nouvelle tâche / Focus). */
    newTaskLaunch: Int = 0,
    focusLaunch: Int = 0,
    /** Tâche à ouvrir depuis un rappel (id + compteur déclencheur). */
    openTaskId: Long = 0L,
    openTaskLaunch: Int = 0,
) {
    val viewModel: KairosViewModel = viewModel(factory = factory)
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val labels by viewModel.labels.collectAsStateWithLifecycle()
    val subtasks by viewModel.subtasks.collectAsStateWithLifecycle()
    val subtaskDues = remember(subtasks) { FocusSelector.subtaskDues(subtasks) }
    val timeBlocks by viewModel.timeBlocks.collectAsStateWithLifecycle()
    val subtaskProgress by viewModel.subtaskProgress.collectAsStateWithLifecycle()
    val savedFilters by viewModel.savedFilters.collectAsStateWithLifecycle()
    val attachments by viewModel.attachments.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val noAppMessage = stringResource(R.string.attachment_no_app)
    // ViewModel Pomodoro hissé : l'état alimente le bandeau de la matrice ET l'écran dédié.
    val pomodoroViewModel: PomodoroViewModel = viewModel(factory = factory)
    val pomodoroState by pomodoroViewModel.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()

    // Ouvre l'écran Pomodoro quand une notification/un raccourci le demande (chaque intent incrémente).
    LaunchedEffect(pomodoroLaunch) {
        if (pomodoroLaunch > 0) navController.navigate(Routes.POMODORO)
    }

    // Raccourci « Nouvelle tâche » : ouvre l'éditeur de création (quadrant Faire par défaut).
    LaunchedEffect(newTaskLaunch) {
        if (newTaskLaunch > 0) {
            navController.navigate("editor?taskId=0&quadrant=${Quadrant.DO.ordinal}&title=")
        }
    }

    // Raccourci « Focus » : ouvre l'écran « Et maintenant ? ».
    LaunchedEffect(focusLaunch) {
        if (focusLaunch > 0) navController.navigate(Routes.FOCUS)
    }

    // Ouvre l'éditeur d'une tâche depuis un rappel d'échéance.
    LaunchedEffect(openTaskLaunch) {
        if (openTaskLaunch > 0 && openTaskId > 0L) {
            navController.navigate("editor?taskId=$openTaskId")
        }
    }

    // L'éditeur est une **page** dédiée (route EDITOR) : nav = retour natif + pas de saccadement.
    fun openNew(quadrant: Quadrant, initialTitle: String = "") {
        navController.navigate("editor?taskId=0&quadrant=${quadrant.ordinal}&title=${Uri.encode(initialTitle)}")
    }

    fun openExisting(task: Task) {
        navController.navigate("editor?taskId=${task.id}")
    }

    NavHost(
        navController = navController,
        startDestination = Routes.MATRIX,
        // Transitions en fondu (pas de glissement) entre toutes les destinations.
        enterTransition = { fadeIn(tween(220)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { fadeOut(tween(180)) },
    ) {
        composable(Routes.MATRIX) {
            val clock = rememberMinuteClock()
            val nextBlocks = remember(timeBlocks, clock) { DayPlan.nextBlocks(timeBlocks, clock) }
            CompositionLocalProvider(LocalNextBlocks provides nextBlocks) { MatrixScreen(
                tasks = tasks,
                labels = labels,
                subtaskProgress = subtaskProgress,
                pomodoro = pomodoroState,
                urgencyThresholdHours = settings.urgencyThresholdHours,
                now = clock,
                swimLanes = settings.swimLanes,
                onQuickAdd = { title, q ->
                    viewModel.saveTask(Task(title = title, important = q.important, urgent = q.urgent))
                },
                onOpenEditor = { q, title -> openNew(q, title) },
                onOpenTask = { openExisting(it) },
                onComplete = { viewModel.setCompleted(it.id, true) },
                onMove = { task, quadrant, beforeId -> viewModel.moveTo(task.id, quadrant, beforeId) },
                onReorder = { task, beforeId -> viewModel.reorder(task.id, beforeId) },
                onRemove = { viewModel.removeTask(it.id) },
                onOpenFocus = { navController.navigate(Routes.FOCUS) },
                onOpenLabels = { navController.navigate(Routes.LABELS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenPomodoro = { navController.navigate(Routes.POMODORO) },
                onOpenArchive = { navController.navigate(Routes.ARCHIVE) },
                showGuide = settings.showGuide,
                onOpenGuide = { navController.navigate(Routes.GUIDE) },
                quadrantSort = settings.quadrantSort,
                onSetQuadrantSort = onSetQuadrantSort,
                savedFilters = savedFilters,
                onSaveFilter = { name, query, labelId ->
                    viewModel.saveFilter(SavedFilter(name = name, query = query, labelId = labelId))
                },
                onMoveMany = { ids, quadrant -> viewModel.moveMany(ids, quadrant) },
                onLabelMany = { ids, labelId -> viewModel.setLabelMany(ids, labelId) },
                onCompleteMany = { viewModel.completeMany(it) },
                onRemoveMany = { viewModel.removeMany(it) },
                onOpenPlanning = { navController.navigate(Routes.PLANNING) },
            ) }
        }
        composable(Routes.FOCUS) {
            FocusScreen(
                tasks = tasks,
                labels = labels,
                onBack = { navController.popBackStack() },
                onComplete = { viewModel.setCompleted(it.id, true) },
                onOpenTask = { openExisting(it) },
                focusDueWeight = settings.focusDueWeight,
                subtaskDues = subtaskDues,
            )
        }
        composable(Routes.PLANNING) {
            PlanningScreen(
                tasks = tasks,
                timeBlocks = timeBlocks,
                labels = labels,
                focusDueWeight = settings.focusDueWeight,
                subtaskDues = subtaskDues,
                startHour = settings.planningStartHour,
                endHour = settings.planningEndHour,
                calendarConfigured = settings.calendarEnabled || settings.icalUrl.isNotBlank(),
                loadBusy = loadBusy,
                onAddBlock = { task, start, minutes -> viewModel.addBlock(task.id, start, minutes) },
                onUpdateBlock = { viewModel.updateBlock(it) },
                onRemoveBlock = { viewModel.removeBlock(it.id) },
                onCompleteBlock = { viewModel.completeBlock(it.id) },
                onCompleteTask = { viewModel.setCompleted(it.id, true) },
                onStartFocus = { task, block ->
                    pomodoroViewModel.setLinkedTask(task.id)
                    // Le minuteur tient dans le bloc : jusqu'à sa fin s'il est en cours, sinon pour sa
                    // durée à partir de maintenant (bloc manqué ou lancé en avance). Une session déjà
                    // en cours continue, liée à cette tâche et cadrée par ce bloc.
                    val now = System.currentTimeMillis()
                    val endAt = if (now in block.start until block.end) block.end else now + block.minutes * 60_000L
                    pomodoroViewModel.startSessionUntil(endAt)
                    navController.navigate(Routes.POMODORO)
                },
                onOpenTask = { openExisting(it) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.LABELS) {
            LabelsScreen(
                labels = labels,
                onBack = { navController.popBackStack() },
                onSave = { viewModel.saveLabel(it) },
                onDelete = { viewModel.deleteLabel(it) },
                onTogglePin = { viewModel.setLabelPinned(it.id, !it.pinned) },
                onReorder = { viewModel.reorderLabels(it) },
                savedFilters = savedFilters,
                onDeleteFilter = { viewModel.deleteFilter(it) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                settings = settings,
                onSetThemeMode = onSetThemeMode,
                onSetLanguage = onSetLanguage,
                onSetDynamicColor = onSetDynamicColor,
                onSetPalette = onSetPalette,
                onSetCustomPalette = onSetCustomPalette,
                onSetUrgencyThreshold = onSetUrgencyThreshold,
                onSetSwimLanes = onSetSwimLanes,
                onSetArchivePurgeDays = onSetArchivePurgeDays,
                showGuide = settings.showGuide,
                onSetShowGuide = onSetShowGuide,
                onOpenGuide = { navController.navigate(Routes.GUIDE) },
                onSetPomodoroStyle = onSetPomodoroStyle,
                onSetPomodoroDurations = onSetPomodoroDurations,
                onSetRemindersEnabled = onSetRemindersEnabled,
                onSetReminderLead = onSetReminderLead,
                geminiKey = geminiKey,
                openRouterKey = openRouterKey,
                onSetAiProvider = onSetAiProvider,
                onSetAiKey = onSetAiKey,
                onTestAi = onTestAi,
                onSetAiModel = onSetAiModel,
                onListAiModels = onListAiModels,
                onExport = onExport,
                onImport = onImport,
                onBack = { navController.popBackStack() },
                onSetQuadrantSort = onSetQuadrantSort,
                onSetFocusDueWeight = onSetFocusDueWeight,
                onSetPlanningHours = onSetPlanningHours,
                onSetCalendarEnabled = onSetCalendarEnabled,
                onSetIcalUrl = onSetIcalUrl,
                onTestIcal = onTestIcal,
            )
        }
        composable(Routes.POMODORO) {
            PomodoroScreen(
                viewModel = pomodoroViewModel,
                tasks = tasks,
                liquid = settings.pomodoroLiquid,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.GUIDE) {
            GuideScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.ARCHIVE) {
            ArchiveScreen(
                tasks = tasks,
                labels = labels,
                onBack = { navController.popBackStack() },
                onRestore = { viewModel.restoreFromArchive(it.id) },
                onDelete = { viewModel.deleteTask(it.id) },
                onClearAll = { viewModel.clearArchive() },
            )
        }
        composable(
            route = Routes.EDITOR,
            arguments = listOf(
                navArgument("taskId") { type = NavType.LongType; defaultValue = 0L },
                navArgument("quadrant") { type = NavType.IntType; defaultValue = Quadrant.SCHEDULE.ordinal },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { backStackEntry ->
            val args = backStackEntry.arguments
            val taskId = args?.getLong("taskId") ?: 0L
            val quadrantOrdinal = args?.getInt("quadrant") ?: Quadrant.SCHEDULE.ordinal
            val initialTitle = args?.getString("title").orEmpty()
            // taskId = 0 → création (aucune tâche ne correspond).
            val editorTask = tasks.firstOrNull { it.id == taskId }
            val editorSubtasks = subtasks.filter { it.taskId == taskId }.sortedBy { it.position }
            val editorAttachments = attachments.filter { it.taskId == taskId }
            val editorNextBlock = DayPlan.nextBlocks(timeBlocks.filter { it.taskId == taskId }, System.currentTimeMillis())[taskId]
            TaskEditorScreen(
                nextBlock = editorNextBlock,
                onClearBlocks = { viewModel.clearBlocks(taskId) },
                task = editorTask,
                defaultQuadrant = Quadrant.entries.getOrElse(quadrantOrdinal) { Quadrant.SCHEDULE },
                labels = labels,
                urgencyThresholdHours = settings.urgencyThresholdHours,
                now = System.currentTimeMillis(),
                initialTitle = initialTitle,
                initialSubtasks = editorSubtasks,
                initialAttachments = editorAttachments,
                aiEnabled = aiEnabled,
                onReformulateTask = reformulateTask,
                onSuggestClassify = suggestClassify,
                onSuggestSubtasks = suggestSubtasks,
                onPickAttachment = { viewModel.importAttachment(it) },
                onOpenAttachment = { attachment ->
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(viewModel.attachmentUri(attachment), attachment.mimeType)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, noAppMessage, Toast.LENGTH_SHORT).show()
                    }
                },
                onBack = { navController.popBackStack() },
                onSave = { task, subs, promoted, files ->
                    viewModel.saveTask(task, subs, promoted, files)
                    navController.popBackStack()
                },
                // Depuis l'éditeur, « retirer » = archiver (réversible), pas de suppression dure.
                onDelete = { viewModel.removeTask(it.id); navController.popBackStack() },
            )
        }
    }
}
