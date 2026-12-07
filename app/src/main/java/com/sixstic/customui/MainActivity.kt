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
import java.util.Locale

data class AppStrings(
    val appSubtitle: String,
    val tabLockscreen: String,
    val tabStatusBar: String,
    val tabDesktop: String,
    val langMenuTitle: String,
    val langSystem: String,
    val langRussian: String,
    val langEnglish: String,
    val restartTitle: String,
    val restartDesc: String,
    val restartConfirm: String,
    val cancel: String,
    val rootError: String,
    val lsPositionCard: String,
    val lsPositionHint: String,
    val alignLeft: String,
    val alignCenter: String,
    val alignRight: String,
    val previewDate: String,
    val lsElementsCard: String,
    val syncDateTitle: String,
    val syncDateSub: String,
    val hideLockTitle: String,
    val hideLockSub: String,
    val sbLayoutCard: String,
    val sbLayoutHint: String,
    val sbModernTitle: String,
    val sbModernSub: String,
    val sbLegacyTitle: String,
    val sbLegacySub: String,
    val desktopCard: String,
    val iosDockTitle: String,
    val iosDockSub: String,
    val mediaPlayerTitle: String,
    val mediaPlayerSub: String
)

val RuStrings = AppStrings(
    appSubtitle = "by SIXSTICCCC",
    tabLockscreen = "Экран блокировки",
    tabStatusBar = "Строка состояния",
    tabDesktop = "Рабочий стол",
    langMenuTitle = "Язык интерфейса",
    langSystem = "Системный",
    langRussian = "Русский",
    langEnglish = "English",
    restartTitle = "Перезапуск интерфейса",
    restartDesc = "Перезагрузить системный интерфейс для применения изменений? Потребуются права суперпользователя (Root).",
    restartConfirm = "Перезапустить",
    cancel = "Отмена",
    rootError = "Не удалось получить Root-доступ",
    lsPositionCard = "Позиция часов и даты",
    lsPositionHint = "Выберите выравнивание элементов на экране блокировки",
    alignLeft = "Слева",
    alignCenter = "По центру",
    alignRight = "Справа",
    previewDate = "Пн, 7 дек.",
    lsElementsCard = "Элементы экрана блокировки",
    syncDateTitle = "Синхронизация даты",
    syncDateSub = "Подгонять шрифт, толщину и цвет даты под главные часы",
    hideLockTitle = "Скрыть значок замка",
    hideLockSub = "Убирает нижний значок блокировки без смещения уведомлений",
    sbLayoutCard = "Компоновка строки состояния",
    sbLayoutHint = "Выберите расположение часов и системных индикаторов",
    sbModernTitle = "Modern",
    sbModernSub = "Стандартный вид",
    sbLegacyTitle = "Legacy",
    sbLegacySub = "Часы по центру",
    desktopCard = "Рабочий стол и панель",
    iosDockTitle = "Нижняя панель в стиле iOS",
    iosDockSub = "Полупрозрачная скруглённая подложка панели избранного",
    mediaPlayerTitle = "Медиаплеер iOS 16",
    mediaPlayerSub = "Будет добавлен в следующих обновлениях после доработки"
)

val EnStrings = AppStrings(
    appSubtitle = "by SIXSTICCCC",
    tabLockscreen = "Lock Screen",
    tabStatusBar = "Status Bar",
    tabDesktop = "Home Screen",
    langMenuTitle = "App Language",
    langSystem = "System Default",
    langRussian = "Русский",
    langEnglish = "English",
    restartTitle = "Restart SystemUI",
    restartDesc = "Restart the system interface to apply changes? Root access is required.",
    restartConfirm = "Restart",
    cancel = "Cancel",
    rootError = "Failed to acquire Root access",
    lsPositionCard = "Clock & Date Position",
    lsPositionHint = "Choose alignment on the lock screen",
    alignLeft = "Left",
    alignCenter = "Center",
    alignRight = "Right",
    previewDate = "Mon, Dec 7",
    lsElementsCard = "Lock Screen Elements",
    syncDateTitle = "Sync Date Style",
    syncDateSub = "Match date font, weight and color with the main clock",
    hideLockTitle = "Hide Lock Icon",
    hideLockSub = "Hides the bottom lock icon without shifting notifications",
    sbLayoutCard = "Status Bar Layout",
    sbLayoutHint = "Choose clock and system indicators placement",
    sbModernTitle = "Modern",
    sbModernSub = "Standard AOSP",
    sbLegacyTitle = "Legacy",
    sbLegacySub = "Centered Clock",
    desktopCard = "Home Screen & Dock",
    iosDockTitle = "iOS Style Dock",
    iosDockSub = "Rounded translucent background for the bottom dock",
    mediaPlayerTitle = "iOS 16 Media Player",
    mediaPlayerSub = "Will be added in upcoming updates"
)

val LocalStrings = staticCompositionLocalOf { RuStrings }

fun resolveStrings(langCode: String): AppStrings = when (langCode) {
    "ru" -> RuStrings
    "en" -> EnStrings
    else -> if (Locale.getDefault().language == "ru") RuStrings else EnStrings
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val context = LocalContext.current
            val prefs = remember { getModulePrefs(context) }
            var langCode by remember { mutableStateOf(prefs.getString(Prefs.KEY_APP_LANG, "system") ?: "system") }
            val strings = remember(langCode) { resolveStrings(langCode) }
            val colorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)

            CompositionLocalProvider(LocalStrings provides strings) {
                MaterialTheme(colorScheme = colorScheme) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MainScreen(
                            prefs = prefs,
                            currentLang = langCode,
                            onLanguageChange = { newCode ->
                                langCode = newCode
                                prefs.edit().putString(Prefs.KEY_APP_LANG, newCode).apply()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    prefs: SharedPreferences,
    currentLang: String,
    onLanguageChange: (String) -> Unit
) {
    val context = LocalContext.current
    val s = LocalStrings.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var showRestartDialog by remember { mutableStateOf(false) }
    var showLangMenu by remember { mutableStateOf(false) }

    val tabs = listOf(
        TabItem(s.tabLockscreen, Icons.Rounded.Lock, Icons.Outlined.Lock),
        TabItem(s.tabStatusBar, Icons.Rounded.BatteryChargingFull, Icons.Outlined.BatteryChargingFull),
        TabItem(s.tabDesktop, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard)
    )

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = "BetterLinage",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = s.appSubtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    Box {
                        FilledTonalIconButton(
                            onClick = { showLangMenu = true },
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = s.langMenuTitle
                            )
                        }
                        DropdownMenu(
                            expanded = showLangMenu,
                            onDismissRequest = { showLangMenu = false }
                        ) {
                            listOf(
                                "system" to s.langSystem,
                                "ru" to s.langRussian,
                                "en" to s.langEnglish
                            ).forEach { (code, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        onLanguageChange(code)
                                        showLangMenu = false
                                    },
                                    trailingIcon = {
                                        if (currentLang == code) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }

                    FilledTonalIconButton(
                        onClick = { showRestartDialog = true },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = s.restartTitle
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
                        label = {
                            Text(
                                text = item.title,
                                maxLines = 1
                            )
                        }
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
                title = { Text(s.restartTitle) },
                text = { Text(s.restartDesc) },
                confirmButton = {
                    Button(
                        onClick = {
                            showRestartDialog = false
                            restartSystemUI(context, s.rootError)
                        }
                    ) {
                        Text(s.restartConfirm)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestartDialog = false }) {
                        Text(s.cancel)
                    }
                }
            )
        }
    }
}

@Composable
fun LockscreenTab(prefs: SharedPreferences, context: Context) {
    val s = LocalStrings.current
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

        SettingsCard(title = s.lsPositionCard) {
            Text(
                text = s.lsPositionHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val options = listOf(s.alignLeft, s.alignCenter, s.alignRight)
                options.forEachIndexed { index, label ->
                    LockscreenAlignCard(
                        title = label,
                        alignIndex = index,
                        previewDate = s.previewDate,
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

        SettingsCard(title = s.lsElementsCard) {
            SwitchPreferenceRow(
                title = s.syncDateTitle,
                subtitle = s.syncDateSub,
                checked = syncDate,
                onCheckedChange = {
                    syncDate = it
                    saveAndNotify()
                }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            SwitchPreferenceRow(
                title = s.hideLockTitle,
                subtitle = s.hideLockSub,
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
    previewDate: String,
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
    val boxAlignment = when (alignIndex) {
        1 -> Alignment.TopCenter
        2 -> Alignment.TopEnd
        else -> Alignment.TopStart
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    Column(
                        modifier = Modifier.align(boxAlignment),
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
                            text = previewDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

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

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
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
    val s = LocalStrings.current
    var isLegacy by remember { mutableStateOf(prefs.getBoolean(Prefs.KEY_SB_IOS8_STYLE, false)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        SettingsCard(title = s.sbLayoutCard) {
            Text(
                text = s.sbLayoutHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusBarLayoutCard(
                    title = s.sbModernTitle,
                    subtitle = s.sbModernSub,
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
                    title = s.sbLegacyTitle,
                    subtitle = s.sbLegacySub,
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
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        if (!isLegacyPreview) {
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
    val s = LocalStrings.current
    var iosDock by remember { mutableStateOf(prefs.getBoolean(Prefs.KEY_DOCK_IOS16, false)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        SettingsCard(title = s.desktopCard) {
            SwitchPreferenceRow(
                title = s.iosDockTitle,
                subtitle = s.iosDockSub,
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
                        text = s.mediaPlayerTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = s.mediaPlayerSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
fun restartSystemUI(context: Context, errorText: String) {
    try {
        Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
    } catch (e: Exception) {
        Toast.makeText(context, errorText, Toast.LENGTH_SHORT).show()
    }
}
