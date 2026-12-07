package com.sixstic.customui

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val darkTheme = isSystemInDarkTheme()
            val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else {
                if (darkTheme) darkColorScheme() else lightColorScheme()
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val prefs = remember { getModulePrefs(context) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showRestartDialog by remember { mutableStateOf(false) }

    val tabs = listOf(
        TabItem("Локскрин", Icons.Rounded.Lock, Icons.Outlined.Lock),
        TabItem("Статус-бар", Icons.Rounded.BatteryChargingFull, Icons.Outlined.BatteryChargingFull),
        TabItem("Док и UI", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard)
    )

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = "LineageOS Tweaks",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "by SIXSTICCCC",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = { showRestartDialog = true },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Перезапустить SystemUI"
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == index) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.title
                            )
                        },
                        label = { Text(item.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> LockscreenTab(prefs, context)
                1 -> StatusBarTab(prefs, context)
                2 -> DockAndExtrasTab(prefs, context)
            }
        }

        if (showRestartDialog) {
            AlertDialog(
                onDismissRequest = { showRestartDialog = false },
                icon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                title = { Text("Перезапуск SystemUI") },
                text = { Text("Перезагрузить системный интерфейс для применения изменений, требующих рестарта? (Потребуются Root-права)") },
                confirmButton = {
                    Button(
                        onClick = {
                            showRestartDialog = false
                            restartSystemUI(context)
                        }
                    ) {
                        Text("Перезапустить")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestartDialog = false }) {
                        Text("Отмена")
                    }
                }
            )
        }
    }
}

@Composable
fun LockscreenTab(prefs: SharedPreferences, context: Context) {
    var syncDate by remember { mutableStateOf(prefs.getBoolean(Prefs.KEY_LS_SYNC_DATE, true)) }
    var hideLock by remember { mutableStateOf(prefs.getBoolean(Prefs.KEY_LS_HIDE_LOCK, false)) }
    var alignment by remember { mutableIntStateOf(prefs.getInt(Prefs.KEY_LS_CLOCK_ALIGN, 0)) }

    fun saveAndNotify() {
        prefs.edit()
            .putBoolean(Prefs.KEY_LS_SYNC_DATE, syncDate)
            .putBoolean(Prefs.KEY_LS_HIDE_LOCK, hideLock)
            .putInt(Prefs.KEY_LS_CLOCK_ALIGN, alignment)
            .apply()
        notifySystemUI(context, prefs)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        SettingsCard(title = "Позиция часов и даты") {
            Text(
                text = "Выберите выравнивание элементов на экране блокировки",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val options = listOf("Слева", "По центру", "Справа")
                options.forEachIndexed { index, label ->
                    LockscreenAlignCard(
                        title = label,
                        alignIndex = index,
                        hideLockPreview = hideLock,
                        selected = alignment == index,
                        onClick = {
                            alignment = index
                            saveAndNotify()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        SettingsCard(title = "Элементы экрана блокировки") {
            SwitchPreferenceRow(
                title = "Синхронизация даты (SyncLockscreenDate)",
                subtitle = "Подгонять шрифт, толщину и цвет даты под главные часы",
                checked = syncDate,
                onCheckedChange = {
                    syncDate = it
                    saveAndNotify()
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            SwitchPreferenceRow(
                title = "Скрыть иконку замка (HideLockscreenLock)",
                subtitle = "Убирает нижний значок замка без смещения уведомлений",
                checked = hideLock,
                onCheckedChange = {
                    hideLock = it
                    saveAndNotify()
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun LockscreenAlignCard(
    title: String,
    alignIndex: Int,
    hideLockPreview: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    val horizontalAlign = when (alignIndex) {
        1 -> Alignment.CenterHorizontally
        2 -> Alignment.End
        else -> Alignment.Start
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Мини-превью экрана блокировки
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                ) {
                    // Часы и дата с выбранным выравниванием
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter),
                        horizontalAlignment = horizontalAlign,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "09:41",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Пн, 7 дек.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Индикатор замка снизу (реагирует на переключатель скрытия замка)
                    if (!hideLockPreview) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier
                                .size(13.dp)
                                .align(Alignment.BottomCenter),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Подпись и радио-кнопка
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                RadioButton(
                    selected = selected,
                    onClick = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun StatusBarTab(prefs: SharedPreferences, context: Context) {
    // false = Modern (стандартный AOSP), true = Legacy (часы по центру, Wi-Fi слева)
    var isLegacy by remember { mutableStateOf(prefs.getBoolean(Prefs.KEY_SB_IOS8_STYLE, false)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        SettingsCard(title = "Компоновка статус-бара") {
            Text(
                text = "Выберите стиль расположения часов и системных индикаторов",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusBarLayoutCard(
                    title = "Modern",
                    subtitle = "Стандартный AOSP",
                    isLegacyPreview = false,
                    selected = !isLegacy,
                    onClick = {
                        isLegacy = false
                        prefs.edit().putBoolean(Prefs.KEY_SB_IOS8_STYLE, false).apply()
                        notifySystemUI(context, prefs)
                    },
                    modifier = Modifier.weight(1f)
                )

                StatusBarLayoutCard(
                    title = "Legacy",
                    subtitle = "Часы по центру",
                    isLegacyPreview = true,
                    selected = isLegacy,
                    onClick = {
                        isLegacy = true
                        prefs.edit().putBoolean(Prefs.KEY_SB_IOS8_STYLE, true).apply()
                        notifySystemUI(context, prefs)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun StatusBarLayoutCard(
    title: String,
    subtitle: String,
    isLegacyPreview: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Визуальный скриншот-превью верхней части экрана
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Полоска статус-бара
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        if (!isLegacyPreview) {
                            // Modern: часы слева, иконки справа
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "9:41",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.SignalCellularAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.BatteryFull,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        } else {
                            // Legacy: Wi-Fi/сеть слева, часы строго по центру, батарея справа
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier.align(Alignment.CenterStart),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SignalCellularAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }

                                Text(
                                    text = "9:41",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )

                                Icon(
                                    imageVector = Icons.Rounded.BatteryFull,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(11.dp)
                                        .align(Alignment.CenterEnd)
                                )
                            }
                        }
                    }

                    // Имитация обоев / рабочего стола снизу превью
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        repeat(4) {
                            Surface(
                                modifier = Modifier.size(14.dp),
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            ) {}
                        }
                    }
                }
            }

            // Подпись и радио-кнопка выбора
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                RadioButton(
                    selected = selected,
                    onClick = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun DockAndExtrasTab(prefs: SharedPreferences, context: Context) {
    var iosDock by remember { mutableStateOf(prefs.getBoolean(Prefs.KEY_DOCK_IOS16, false)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        SettingsCard(title = "Рабочий стол и панель") {
            SwitchPreferenceRow(
                title = "Док-панель iOS 16 (iOSDock)",
                subtitle = "Скруглённая подложка дока в стиле iOS",
checked = iosDock,
onCheckedChange = {
iosDock = it
prefs.edit().putBoolean(Prefs.KEY_DOCK_IOS16, it).apply()
notifySystemUI(context, prefs)
}
)
}
ElevatedCard(
modifier = Modifier.fillMaxWidth(),
shape = RoundedCornerShape(24.dp),
colors = CardDefaults.elevatedCardColors(
containerColor = MaterialTheme.colorScheme.surfaceContainerLow
)
) {
Row(
modifier = Modifier
.fillMaxWidth()
.padding(20.dp),
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.spacedBy(16.dp)
) {
Icon(
imageVector = Icons.Rounded.MusicNote,
contentDescription = null,
tint = MaterialTheme.colorScheme.primary
)
Column(modifier = Modifier.weight(1f)) {
Text(
text = "Медиаплеер iOS 16",
style = MaterialTheme.typography.titleMedium
)
Text(
text = "Будет добавлен в следующих обновлениях после доработки",
style = MaterialTheme.typography.bodySmall,
color = MaterialTheme.colorScheme.onSurfaceVariant
)
}
}
}
}
}
@Composable
fun SettingsCard(
title: String,
content: @Composable ColumnScope.() -> Unit
) {
ElevatedCard(
modifier = Modifier.fillMaxWidth(),
shape = RoundedCornerShape(24.dp),
colors = CardDefaults.elevatedCardColors(
containerColor = MaterialTheme.colorScheme.surfaceContainer
)
) {
Column(
modifier = Modifier.padding(20.dp),
verticalArrangement = Arrangement.spacedBy(14.dp)
) {
Text(
text = title,
style = MaterialTheme.typography.titleMedium,
fontWeight = FontWeight.SemiBold,
color = MaterialTheme.colorScheme.primary
)
content()
}
}
}
@Composable
fun SwitchPreferenceRow(
title: String,
subtitle: String,
checked: Boolean,
onCheckedChange: (Boolean) -> Unit
) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Column(
modifier = Modifier
.weight(1f)
.padding(end = 12.dp)
) {
Text(
text = title,
style = MaterialTheme.typography.bodyLarge,
fontWeight = FontWeight.Medium
)
Spacer(modifier = Modifier.height(2.dp))
Text(
text = subtitle,
style = MaterialTheme.typography.bodySmall,
color = MaterialTheme.colorScheme.onSurfaceVariant
)
}
Switch(
checked = checked,
onCheckedChange = onCheckedChange
)
}
}
data class TabItem(
val title: String,
val selectedIcon: ImageVector,
val unselectedIcon: ImageVector
)
@Suppress("DEPRECATION")
fun getModulePrefs(context: Context): SharedPreferences {
return try {
context.getSharedPreferences(Prefs.PREFS_NAME, Context.MODE_WORLD_READABLE)
} catch (e: SecurityException) {
context.getSharedPreferences(Prefs.PREFS_NAME, Context.MODE_PRIVATE)
}
}
fun notifySystemUI(context: Context, prefs: SharedPreferences) {
val intent = Intent(Prefs.ACTION_SETTINGS_CHANGED).apply {
setPackage("com.android.systemui")
putExtra(Prefs.KEY_LS_SYNC_DATE, prefs.getBoolean(Prefs.KEY_LS_SYNC_DATE, true))
putExtra(Prefs.KEY_LS_HIDE_LOCK, prefs.getBoolean(Prefs.KEY_LS_HIDE_LOCK, false))
putExtra(Prefs.KEY_LS_CLOCK_ALIGN, prefs.getInt(Prefs.KEY_LS_CLOCK_ALIGN, 0))
putExtra(Prefs.KEY_SB_IOS8_STYLE, prefs.getBoolean(Prefs.KEY_SB_IOS8_STYLE, false))
putExtra(Prefs.KEY_DOCK_IOS16, prefs.getBoolean(Prefs.KEY_DOCK_IOS16, false))
}
context.sendBroadcast(intent)
}
fun restartSystemUI(context: Context) {
try {
Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
} catch (e: Exception) {
Toast.makeText(context, "Не удалось получить Root-доступ", Toast.LENGTH_SHORT).show()
}
}
