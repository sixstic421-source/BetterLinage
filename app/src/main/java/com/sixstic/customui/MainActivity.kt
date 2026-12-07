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
    var offsetX by remember { mutableFloatStateOf(prefs.getFloat(Prefs.KEY_LS_OFFSET_X, 0f)) }
    var offsetY by remember { mutableFloatStateOf(prefs.getFloat(Prefs.KEY_LS_OFFSET_Y, 0f)) }

    fun saveAndNotify() {
        prefs.edit()
            .putBoolean(Prefs.KEY_LS_SYNC_DATE, syncDate)
            .putBoolean(Prefs.KEY_LS_HIDE_LOCK, hideLock)
            .putInt(Prefs.KEY_LS_CLOCK_ALIGN, alignment)
            .putFloat(Prefs.KEY_LS_OFFSET_X, offsetX)
            .putFloat(Prefs.KEY_LS_OFFSET_Y, offsetY)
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
                text = "Выравнивание",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val options = listOf("Слева", "По центру", "Справа")
                options.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = alignment == index,
                        onClick = {
                            alignment = index
                            saveAndNotify()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size)
                    ) {
                        Text(label)
                    }
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Сдвиг по горизонтали (X)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${offsetX.toInt()} dp",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = offsetX,
                    onValueChange = {
                        offsetX = it
                        saveAndNotify()
                    },
                    valueRange = -150f..150f
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Сдвиг по вертикали (Y)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${offsetY.toInt()} dp",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = offsetY,
                    onValueChange = {
                        offsetY = it
                        saveAndNotify()
                    },
                    valueRange = -200f..300f
                )
            }

            OutlinedButton(
                onClick = {
                    alignment = 0
                    offsetX = 0f
                    offsetY = 0f
                    saveAndNotify()
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Сбросить позицию")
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
fun StatusBarTab(prefs: SharedPreferences, context: Context) {
var ios8Style by remember { mutableStateOf(prefs.getBoolean(Prefs.KEY_SB_IOS8_STYLE, false)) }
Column(
modifier = Modifier
.fillMaxSize()
.padding(horizontal = 16.dp)
.verticalScroll(rememberScrollState()),
verticalArrangement = Arrangement.spacedBy(16.dp)
) {
Spacer(modifier = Modifier.height(4.dp))
SettingsCard(title = "Компоновка статус-бара") {
SwitchPreferenceRow(
title = "Стиль iPhone 8 (iPhone8StatusBar)",
subtitle = "Переносит часы в центр, а индикатор Wi-Fi в левую часть",
checked = ios8Style,
onCheckedChange = {
ios8Style = it
prefs.edit().putBoolean(Prefs.KEY_SB_IOS8_STYLE, it).apply()
notifySystemUI(context, prefs)
}
)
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
putExtra(Prefs.KEY_LS_OFFSET_X, prefs.getFloat(Prefs.KEY_LS_OFFSET_X, 0f))
putExtra(Prefs.KEY_LS_OFFSET_Y, prefs.getFloat(Prefs.KEY_LS_OFFSET_Y, 0f))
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
