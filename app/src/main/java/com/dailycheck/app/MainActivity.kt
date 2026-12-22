package com.dailycheck.app

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dailycheck.app.data.AppRepository
import com.dailycheck.app.data.AppState
import com.dailycheck.app.data.BackupCodec
import com.dailycheck.app.data.Frequency
import com.dailycheck.app.data.InitialData
import com.dailycheck.app.data.RewardItem
import com.dailycheck.app.data.ThemePreference
import com.dailycheck.app.logic.DailyCheckLogic
import com.dailycheck.app.notifications.ReminderScheduler
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { DailyCheckApp() }
    }
}

private enum class AppTab {
    TODAY, HISTORY, SETTINGS
}

private data class OpenResult(val opened: Boolean, val usedWebFallback: Boolean)

@Composable
private fun DailyCheckApp() {
    val context = LocalContext.current
    val repository = remember { AppRepository(context) }
    val appState by repository.state.collectAsState(initial = InitialData.create())
    LaunchedEffect(Unit) { repository.ensureInitialized() }
    val todayState = remember { mutableStateOf(LocalDate.now()) }
    val today = todayState.value
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableStateOf(AppTab.TODAY) }
    var editorVisible by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<RewardItem?>(null) }
    var deleteTarget by remember { mutableStateOf<RewardItem?>(null) }
    var pendingOpenedItemId by remember { mutableStateOf<String?>(null) }
    var suggestionItemId by remember { mutableStateOf<String?>(null) }
    var pausedAfterLaunch by remember { mutableStateOf(false) }
    var queueMode by remember { mutableStateOf(false) }
    var reminderEnablePending by remember { mutableStateOf(false) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    val backupCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val content = pendingExportJson
        pendingExportJson = null
        if (uri != null && content != null) {
            scope.launch {
                try {
                    val output = context.contentResolver.openOutputStream(uri)
                    if (output == null) {
                        snackbarHostState.showSnackbar("파일을 저장할 수 없어요.")
                    } else {
                        output.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                        snackbarHostState.showSnackbar("JSON 백업을 저장했어요.")
                    }
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("백업 파일 저장에 실패했어요.")
                }
            }
        }
    }
    val backupOpenLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                        val content = StringBuilder()
                        val buffer = CharArray(4096)
                        var count = reader.read(buffer)
                        while (count >= 0) {
                            require(content.length + count <= 2_000_000) { "백업 파일이 너무 큽니다." }
                            content.append(buffer, 0, count)
                            count = reader.read(buffer)
                        }
                        content.toString()
                    }
                    val imported = BackupCodec.importState(raw.orEmpty())
                    imported.onSuccess { restored ->
                        repository.replace(restored)
                        snackbarHostState.showSnackbar("백업을 복원했어요.")
                    }.onFailure {
                        snackbarHostState.showSnackbar("백업 파일이 올바르지 않거나 손상되었어요.")
                    }
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("백업 파일을 읽지 못했어요.")
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && reminderEnablePending) {
            scope.launch {
                val current = repository.current()
                val next = current.settings.copy(enabled = true)
                repository.updateReminder(next)
                ReminderScheduler.schedule(context, next.hour, next.minute)
                snackbarHostState.showSnackbar("매일 ${formatTime(next.hour, next.minute)}에 알림을 보낼게요.")
            }
        } else if (!granted) {
            scope.launch { snackbarHostState.showSnackbar("알림 권한이 없어 리마인더를 켜지 않았어요. 설정에서 권한을 허용할 수 있어요.") }
        }
        reminderEnablePending = false
    }

    fun openItem(item: RewardItem) {
        val result = launchRewardItem(context, item)
        if (result.opened) {
            pendingOpenedItemId = item.id
            if (result.usedWebFallback) {
                scope.launch { snackbarHostState.showSnackbar("설치된 앱을 찾지 못해 웹 주소로 열었어요.") }
            }
        } else {
            scope.launch { snackbarHostState.showSnackbar("열 주소가 없어요. 항목 설정에서 앱 패키지명이나 웹 주소를 입력해 주세요.") }
        }
    }

    fun openNextIncomplete() {
        val next = DailyCheckLogic.incompleteItems(appState, today).firstOrNull()
        if (next == null) {
            queueMode = false
            scope.launch { snackbarHostState.showSnackbar("오늘 챙길 출석을 모두 완료했어요!") }
        } else {
            openItem(next)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> if (pendingOpenedItemId != null) pausedAfterLaunch = true
                Lifecycle.Event.ON_RESUME -> {
                    todayState.value = LocalDate.now()
                    if (pausedAfterLaunch && pendingOpenedItemId != null) {
                        suggestionItemId = pendingOpenedItemId
                        pendingOpenedItemId = null
                    }
                    pausedAfterLaunch = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(appState.settings.enabled, appState.settings.hour, appState.settings.minute) {
        if (appState.settings.enabled) {
            ReminderScheduler.schedule(context, appState.settings.hour, appState.settings.minute)
        } else {
            ReminderScheduler.cancel(context)
        }
    }

    LaunchedEffect(suggestionItemId) {
        val openedId = suggestionItemId ?: return@LaunchedEffect
        val item = appState.items.firstOrNull { it.id == openedId }
        if (item == null) {
            suggestionItemId = null
            return@LaunchedEffect
        }
        val result = snackbarHostState.showSnackbar(
            message = "방금 연 ${item.name} 출석 완료로 체크할까요?",
            actionLabel = "출석 완료",
            withDismissAction = true,
            duration = SnackbarDuration.Indefinite
        )
        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
            repository.setCompletion(item.id, today, true)
            if (queueMode) {
                val latest = repository.current()
                val next = DailyCheckLogic.incompleteItems(latest, LocalDate.now()).firstOrNull()
                if (next != null) {
                    openItem(next)
                } else {
                    queueMode = false
                    snackbarHostState.showSnackbar("오늘 출석을 모두 완료했어요!")
                }
            }
        } else if (queueMode) {
            queueMode = false
        }
        suggestionItemId = null
    }

    val darkTheme = when (appState.settings.theme) {
        ThemePreference.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFF8AB4F8),
            secondary = Color(0xFF9CB9E9),
            background = Color(0xFF101318),
            surface = Color(0xFF181C23)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF2563EB),
            secondary = Color(0xFF4778C8),
            background = Color(0xFFF8FAFC),
            surface = Color.White
        )
    }

    SideEffect {
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(colorScheme = colors) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == AppTab.TODAY,
                        onClick = { selectedTab = AppTab.TODAY },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        label = { Text("오늘") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == AppTab.HISTORY,
                        onClick = { selectedTab = AppTab.HISTORY },
                        icon = { Icon(Icons.Default.History, contentDescription = null) },
                        label = { Text("기록") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == AppTab.SETTINGS,
                        onClick = { selectedTab = AppTab.SETTINGS },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("설정") }
                    )
                }
            }
        ) { padding ->
            when (selectedTab) {
                AppTab.TODAY -> TodayScreen(
                    state = appState,
                    today = today,
                    modifier = Modifier.padding(padding),
                    onOpen = ::openItem,
                    onToggle = { item, checked -> scope.launch { repository.setCompletion(item.id, today, checked) } },
                    onOpenNext = { queueMode = true; openNextIncomplete() },
                    onAdd = { editingItem = null; editorVisible = true },
                    onEdit = { editingItem = it; editorVisible = true }
                )
                AppTab.HISTORY -> HistoryScreen(appState, today, Modifier.padding(padding))
                AppTab.SETTINGS -> SettingsScreen(
                    state = appState,
                    modifier = Modifier.padding(padding),
                    onReminderToggle = { enable ->
                        if (enable && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                context, Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            reminderEnablePending = true
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            scope.launch {
                                val next = appState.settings.copy(enabled = enable)
                                repository.updateReminder(next)
                            }
                        }
                    },
                    onTimeClick = {
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                scope.launch { repository.updateReminder(appState.settings.copy(hour = hour, minute = minute)) }
                            },
                            appState.settings.hour,
                            appState.settings.minute,
                            true
                        ).show()
                    },
                    onThemeChange = { theme -> scope.launch { repository.updateReminder(appState.settings.copy(theme = theme)) } },
                    onAdd = { editingItem = null; editorVisible = true },
                    onEdit = { editingItem = it; editorVisible = true },
                    onToggleEnabled = { item, enabled -> scope.launch { repository.saveItem(item.copy(enabled = enabled)) } },
                    onDelete = { deleteTarget = it },
                    onExport = {
                        scope.launch {
                            pendingExportJson = BackupCodec.exportState(repository.current())
                            backupCreateLauncher.launch("dailycheck-backup-${LocalDate.now()}.json")
                        }
                    },
                    onImport = { backupOpenLauncher.launch(arrayOf("application/json", "text/*")) },
                    onRequestPermission = {
                        if (Build.VERSION.SDK_INT >= 33) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                )
            }
        }
    }

    if (editorVisible) {
        ItemEditorDialog(
            existing = editingItem,
            today = today,
            onDismiss = { editorVisible = false },
            onSave = { item ->
                scope.launch { repository.saveItem(item) }
                editorVisible = false
                scope.launch { snackbarHostState.showSnackbar("${item.name} 항목을 저장했어요.") }
            }
        )
    }

    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("항목을 삭제할까요?") },
            text = { Text("${item.name}과 이 항목의 출석 기록을 모두 삭제합니다.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repository.deleteItem(item.id) }
                    deleteTarget = null
                }) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("취소") } }
        )
    }
}


@Composable
private fun TodayScreen(
    state: AppState,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onOpen: (RewardItem) -> Unit,
    onToggle: (RewardItem, Boolean) -> Unit,
    onOpenNext: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (RewardItem) -> Unit
) {
    val active = state.items.filter { it.enabled }
    val completed = active.count { DailyCheckLogic.isCompleted(it, state.completions, today) }
    val progress = if (active.isEmpty()) 0f else completed.toFloat() / active.size
    val nearestExpiry = active.mapNotNull { item ->
        DailyCheckLogic.expiryInfo(item, state.completions, today)?.let { item to it }
    }.minByOrNull { it.second.daysLeft }
    val streak = DailyCheckLogic.overallStreak(state.items, state.completions, today)
    val animatedProgress by animateFloatAsState(progress, label = "today-progress")

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("데일리체크", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(today.format(DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text("오늘의 진행률", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("$completed", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                                Text(" / ${active.size} 완료", modifier = Modifier.padding(start = 5.dp, bottom = 5.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text("${(progress * 100).toInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    }
                    LinearProgressIndicator(
                        progress = animatedProgress,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text("연속 출석", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            Text("${streak}일", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("가장 임박한 소멸", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            if (nearestExpiry == null) {
                                Text("설정된 항목 없음", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(nearestExpiry.first.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Spacer(Modifier.width(7.dp))
                                    ExpiryBadge(nearestExpiry.second)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("오늘 챙길 것", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("앱을 열고 출석을 완료하면 체크해 주세요.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalButton(onClick = onOpenNext, enabled = active.any { !DailyCheckLogic.isCompleted(it, state.completions, today) }) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("남은 것 열기")
                }
            }
        }
        if (active.isEmpty()) {
            item { EmptyState(onAdd) }
        } else {
            items(active, key = RewardItem::id) { item ->
                val done = DailyCheckLogic.isCompleted(item, state.completions, today)
                RewardItemCard(
                    item = item,
                    done = done,
                    expiry = DailyCheckLogic.expiryInfo(item, state.completions, today),
                    onOpen = { onOpen(item) },
                    onToggle = { onToggle(item, it) },
                    onEdit = { onEdit(item) }
                )
            }
        }
        item {
            OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(7.dp))
                Text("항목 추가")
            }
        }
    }
}

@Composable
private fun RewardItemCard(
    item: RewardItem,
    done: Boolean,
    expiry: DailyCheckLogic.ExpiryInfo?,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = done, onCheckedChange = onToggle)
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (item.frequency == Frequency.DAILY) "매일" else "매주 · 주 1회",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                if (expiry != null) {
                    ExpiryBadge(expiry)
                    Spacer(Modifier.width(5.dp))
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "${item.name} 편집", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (expiry != null) {
                Text(
                    "마지막 기준일 이후 ${expiry.elapsedDays}일 경과 · 소멸 기준 ${item.expiryDays}일",
                    modifier = Modifier.padding(start = 44.dp),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (item.memo.isNotBlank()) {
                Text(item.memo, modifier = Modifier.padding(start = 44.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (done) {
                    Text(if (item.frequency == Frequency.DAILY) "오늘 완료했어요" else "이번 주 완료했어요", color = Color(0xFF16835D), fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically).padding(end = 10.dp))
                }
                FilledTonalButton(onClick = onOpen) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("열기")
                }
            }
        }
    }
}

@Composable
private fun ExpiryBadge(info: DailyCheckLogic.ExpiryInfo) {
    val (bg, fg) = when (info.risk) {
        DailyCheckLogic.ExpiryRisk.RED -> Color(0xFFFFE2E0) to Color(0xFFB42318)
        DailyCheckLogic.ExpiryRisk.ORANGE -> Color(0xFFFFEAD5) to Color(0xFFB54708)
        DailyCheckLogic.ExpiryRisk.NORMAL -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        DailyCheckLogic.ExpiryRisk.NONE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when {
        info.daysLeft < 0 -> "D+${-info.daysLeft}"
        info.daysLeft == 0 -> "D-Day"
        else -> "D-${info.daysLeft}"
    }
    Box(
        modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(bg).padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Text("아직 등록된 항목이 없어요", fontWeight = FontWeight.SemiBold)
            Text("매일 챙기는 출석과 혜택을 한곳에 모아 보세요.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Button(onClick = onAdd) { Text("첫 항목 추가") }
        }
    }
}

@Composable
private fun HistoryScreen(state: AppState, today: LocalDate, modifier: Modifier = Modifier) {
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val activeItems = state.items.filter { it.enabled }
    val streak = DailyCheckLogic.overallStreak(state.items, state.completions, today)
    val monthDays = month.lengthOfMonth()
    val firstOffset = month.atDay(1).dayOfWeek.value % 7
    val cells: List<Int?> = List(firstOffset) { null } + (1..monthDays).map { it }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("출석 기록", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("이어온 출석과 이번 달 활동을 확인해요.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("전체 연속 출석", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        Text("${streak}일", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    }
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Default.ArrowBackIosNew, contentDescription = "이전 달") }
                        Text(month.format(DateTimeFormatter.ofPattern("yyyy년 M월", Locale.KOREAN)), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Default.ArrowForwardIos, contentDescription = "다음 달") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        listOf("일", "월", "화", "수", "목", "금", "토").forEach { day ->
                            Text(day, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    cells.chunked(7).forEach { week ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            week.forEach { dayNumber ->
                                Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                                    if (dayNumber != null) {
                                        val date = month.atDay(dayNumber)
                                        val progress = DailyCheckLogic.monthProgress(state.items, state.completions, date)
                                        val isToday = date == today
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                dayNumber.toString(),
                                                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 13.sp
                                            )
                                            Box(
                                                Modifier.size(6.dp).clip(CircleShape).background(
                                                    when {
                                                        progress.isComplete -> Color(0xFF16A36A)
                                                        progress.hasActivity -> Color(0xFFF59E0B)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                        CalendarLegend(Color(0xFF16A36A), "매일 항목 완료")
                        CalendarLegend(Color(0xFFF59E0B), "일부 활동")
                    }
                }
            }
        }
        item {
            Text("항목별 연속 출석", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (activeItems.isEmpty()) {
            item { Text("활성화된 항목이 없어요.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(activeItems, key = { "streak-${it.id}" }) { item ->
                val itemStreak = DailyCheckLogic.itemStreak(item, state.completions, today)
                Card(
                    shape = RoundedCornerShape(15.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, fontWeight = FontWeight.SemiBold)
                            Text(if (item.frequency == Frequency.DAILY) "매일" else "매주", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                        Text("${itemStreak}${if (item.frequency == Frequency.DAILY) "일" else "주"}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsScreen(
    state: AppState,
    modifier: Modifier = Modifier,
    onReminderToggle: (Boolean) -> Unit,
    onTimeClick: () -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onAdd: () -> Unit,
    onEdit: (RewardItem) -> Unit,
    onToggleEnabled: (RewardItem, Boolean) -> Unit,
    onDelete: (RewardItem) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    val notificationGranted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("설정", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("알림, 화면 모드, 출석 항목과 백업을 관리해요.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
        item {
            SettingsCard(title = "매일 리마인더", icon = Icons.Default.NotificationsActive) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("미완료 항목이 있을 때만 알림", fontWeight = FontWeight.Medium)
                        Text("설정 시간 · ${formatTime(state.settings.hour, state.settings.minute)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Switch(checked = state.settings.enabled, onCheckedChange = onReminderToggle)
                }
                OutlinedButton(onClick = onTimeClick, modifier = Modifier.fillMaxWidth()) { Text("알림 시간 변경") }
                if (!notificationGranted) {
                    Text("Android 13 이상에서는 알림 권한이 필요해요.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    TextButton(onClick = onRequestPermission) { Text("알림 권한 허용") }
                }
            }
        }
        item {
            SettingsCard(title = "화면 모드", icon = Icons.Default.Settings) {
                ThemePreference.values().forEach { theme ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onThemeChange(theme) }.padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = state.settings.theme == theme, onClick = { onThemeChange(theme) })
                        Text(
                            when (theme) {
                                ThemePreference.SYSTEM -> "기기 설정에 따르기"
                                ThemePreference.LIGHT -> "라이트 모드"
                                ThemePreference.DARK -> "다크 모드"
                            }
                        )
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("출석 항목 관리", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("기본 프리셋을 수정하거나 비활성화할 수 있어요.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                IconButton(onClick = onAdd) { Icon(Icons.Default.Add, contentDescription = "항목 추가") }
            }
        }
        items(state.items, key = { "setting-${it.id}" }) { item ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold)
                        Text(if (item.enabled) "사용 중" else "비활성", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Switch(checked = item.enabled, onCheckedChange = { enabled -> onToggleEnabled(item, enabled) })
                    IconButton(onClick = { onEdit(item) }) { Icon(Icons.Default.Edit, contentDescription = "${item.name} 편집") }
                    IconButton(onClick = { onDelete(item) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "${item.name} 삭제") }
                }
            }
        }
        item {
            SettingsCard(title = "데이터 백업", icon = Icons.Default.CalendarMonth) {
                Text("출석 항목, 완료 기록, 알림 설정을 JSON 파일로 저장하거나 복원해요.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) { Text("JSON 내보내기") }
                    Button(onClick = onImport, modifier = Modifier.weight(1f)) { Text("가져오기") }
                }
            }
        }
        item {
            Text("데이터는 이 기기에만 저장되며 계정이나 API 키가 필요하지 않아요.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            content()
        }
    }
}

@Composable
private fun ItemEditorDialog(
    existing: RewardItem?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (RewardItem) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var packageName by remember(existing?.id) { mutableStateOf(existing?.packageName.orEmpty()) }
    var webUrl by remember(existing?.id) { mutableStateOf(existing?.webUrl.orEmpty()) }
    var frequency by remember(existing?.id) { mutableStateOf(existing?.frequency ?: Frequency.DAILY) }
    var expiryText by remember(existing?.id) { mutableStateOf((existing?.expiryDays ?: 0).toString()) }
    var memo by remember(existing?.id) { mutableStateOf(existing?.memo.orEmpty()) }
    var enabled by remember(existing?.id) { mutableStateOf(existing?.enabled ?: true) }
    var error by remember(existing?.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "항목 추가" else "항목 편집") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rememberScrollState().let { scroll ->
                    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(scroll).padding(end = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(name, { name = it; error = null }, label = { Text("이름") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(packageName, { packageName = it }, label = { Text("앱 패키지명 (선택)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(webUrl, { webUrl = it }, label = { Text("웹 URL (선택 · fallback)") }, singleLine = false, modifier = Modifier.fillMaxWidth())
                        Text("출석 주기", fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = frequency == Frequency.DAILY, onClick = { frequency = Frequency.DAILY })
                            Text("매일")
                            Spacer(Modifier.width(15.dp))
                            RadioButton(selected = frequency == Frequency.WEEKLY, onClick = { frequency = Frequency.WEEKLY })
                            Text("매주")
                        }
                        OutlinedTextField(
                            value = expiryText,
                            onValueChange = { expiryText = it.filter(Char::isDigit).take(4) },
                            label = { Text("재화 소멸 기준일 (일, 없으면 0)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(memo, { memo = it }, label = { Text("메모") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("오늘 체크리스트에 표시")
                            Switch(checked = enabled, onCheckedChange = { enabled = it })
                        }
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cleanName = name.trim()
                val cleanUrl = webUrl.trim()
                if (cleanName.isBlank()) {
                    error = "이름을 입력해 주세요."
                } else if (cleanUrl.isNotBlank() && !cleanUrl.startsWith("https://", ignoreCase = true) && !cleanUrl.startsWith("http://", ignoreCase = true)) {
                    error = "웹 URL은 http:// 또는 https://로 시작해야 해요."
                } else {
                    onSave(
                        RewardItem(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            name = cleanName,
                            packageName = packageName.trim().takeIf(String::isNotBlank),
                            webUrl = cleanUrl.takeIf(String::isNotBlank),
                            frequency = frequency,
                            expiryDays = expiryText.toIntOrNull()?.coerceIn(0, 3650) ?: 0,
                            memo = memo.trim(),
                            enabled = enabled,
                            createdOn = existing?.createdOn ?: today.toString()
                        )
                    )
                }
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

private fun launchRewardItem(context: android.content.Context, item: RewardItem): OpenResult {
    val packageName = item.packageName?.trim()?.takeIf(String::isNotBlank)
    if (packageName != null) {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                val sender = context.packageManager.getLaunchIntentSenderForPackage(packageName)
                context.startIntentSender(
                    sender,
                    null,
                    Intent.FLAG_ACTIVITY_NEW_TASK,
                    Intent.FLAG_ACTIVITY_NEW_TASK,
                    0
                )
                return OpenResult(opened = true, usedWebFallback = false)
            } catch (_: Exception) {
                // The package may be missing or may not expose a launcher activity.
            }
        }
        try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return OpenResult(opened = true, usedWebFallback = false)
            }
        } catch (_: Exception) {
            // Continue to the optional web fallback.
        }
    }
    val url = item.webUrl?.trim()?.takeIf(String::isNotBlank)
    if (url != null) {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            OpenResult(opened = true, usedWebFallback = packageName != null)
        } catch (_: Exception) {
            OpenResult(opened = false, usedWebFallback = false)
        }
    }
    return OpenResult(opened = false, usedWebFallback = false)
}

private fun formatTime(hour: Int, minute: Int): String = "%02d:%02d".format(Locale.KOREA, hour, minute)

