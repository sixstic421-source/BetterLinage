package com.sixstic.customui

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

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
    val dockColorModeLabel: String,
    val dockModeDefault: String,
    val dockModeMonet: String,
    val dockModeCustom: String,
    val dockCustomHexLabel: String,
    val dockAlphaLabel: String,
    val dockPaddingVLabel: String,
    val dockRadiusLabel: String,
    val dockOffsetHLabel: String,
    val mediaPlayerTitle: String,
    val mediaPlayerSub: String
)

val RuStrings = AppStrings(
    appSubtitle = "by SIXSTICCCC",
    tabLockscreen = "Р­РєСЂР°РЅ Р±Р»РѕРєРёСЂРѕРІРєРё",
    tabStatusBar = "РЎС‚СЂРѕРєР° СЃРѕСЃС‚РѕСЏРЅРёСЏ",
    tabDesktop = "Р Р°Р±РѕС‡РёР№ СЃС‚РѕР»",
    langMenuTitle = "РЇР·С‹Рє РёРЅС‚РµСЂС„РµР№СЃР°",
    langSystem = "РЎРёСЃС‚РµРјРЅС‹Р№",
    langRussian = "Р СѓСЃСЃРєРёР№",
    langEnglish = "English",
    restartTitle = "РџРµСЂРµР·Р°РїСѓСЃРє РёРЅС‚РµСЂС„РµР№СЃР°",
    restartDesc = "РџРµСЂРµР·Р°РіСЂСѓР·РёС‚СЊ СЃРёСЃС‚РµРјРЅС‹Р№ РёРЅС‚РµСЂС„РµР№СЃ РґР»СЏ РїСЂРёРјРµРЅРµРЅРёСЏ РёР·РјРµРЅРµРЅРёР№? РџРѕС‚СЂРµР±СѓСЋС‚СЃСЏ РїСЂР°РІР° СЃСѓРїРµСЂРїРѕР»СЊР·РѕРІР°С‚РµР»СЏ (Root).",
    restartConfirm = "РџРµСЂРµР·Р°РїСѓСЃС‚РёС‚СЊ",
    cancel = "РћС‚РјРµРЅР°",
    rootError = "РќРµ СѓРґР°Р»РѕСЃСЊ РїРѕР»СѓС‡РёС‚СЊ Root-РґРѕСЃС‚СѓРї",
    lsPositionCard = "РџРѕР·РёС†РёСЏ С‡Р°СЃРѕРІ Рё РґР°С‚С‹",
    lsPositionHint = "Р’С‹Р±РµСЂРёС‚Рµ РІС‹СЂР°РІРЅРёРІР°РЅРёРµ СЌР»РµРјРµРЅС‚РѕРІ РЅР° СЌРєСЂР°РЅРµ Р±Р»РѕРєРёСЂРѕРІРєРё",
    alignLeft = "РЎР»РµРІР°",
    alignCenter = "РџРѕ С†РµРЅС‚СЂСѓ",
    alignRight = "РЎРїСЂР°РІР°",
    previewDate = "РџРЅ, 7 РґРµРє.",
    lsElementsCard = "Р­Р»РµРјРµРЅС‚С‹ СЌРєСЂР°РЅР° Р±Р»РѕРєРёСЂРѕРІРєРё",
    syncDateTitle = "РЎРёРЅС…СЂРѕРЅРёР·Р°С†РёСЏ РґР°С‚С‹",
    syncDateSub = "РџРѕРґРіРѕРЅСЏС‚СЊ С€СЂРёС„С‚, С‚РѕР»С‰РёРЅСѓ Рё С†РІРµС‚ РґР°С‚С‹ РїРѕРґ РіР»Р°РІРЅС‹Рµ С‡Р°СЃС‹",
    hideLockTitle = "РЎРєСЂС‹С‚СЊ Р·РЅР°С‡РѕРє Р·Р°РјРєР°",
    hideLockSub = "РЈР±РёСЂР°РµС‚ РЅРёР¶РЅРёР№ Р·РЅР°С‡РѕРє Р±Р»РѕРєРёСЂРѕРІРєРё Р±РµР· СЃРјРµС‰РµРЅРёСЏ СѓРІРµРґРѕРјР»РµРЅРёР№",
    sbLayoutCard = "РљРѕРјРїРѕРЅРѕРІРєР° СЃС‚СЂРѕРєРё СЃРѕСЃС‚РѕСЏРЅРёСЏ",
    sbLayoutHint = "Р’С‹Р±РµСЂРёС‚Рµ СЂР°СЃРїРѕР»РѕР¶РµРЅРёРµ С‡Р°СЃРѕРІ Рё СЃРёСЃС‚РµРјРЅС‹С… РёРЅРґРёРєР°С‚РѕСЂРѕРІ",
    sbModernTitle = "Modern",
    sbModernSub = "РЎС‚Р°РЅРґР°СЂС‚РЅС‹Р№ РІРёРґ",
    sbLegacyTitle = "Legacy",
    sbLegacySub = "Р§Р°СЃС‹ РїРѕ С†РµРЅС‚СЂСѓ",
    desktopCard = "Р Р°Р±РѕС‡РёР№ СЃС‚РѕР» Рё РїР°РЅРµР»СЊ",
    iosDockTitle = "РќРёР¶РЅСЏСЏ РїР°РЅРµР»СЊ РІ СЃС‚РёР»Рµ iOS",
    iosDockSub = "РЎРёРјРјРµС‚СЂРёС‡РЅР°СЏ РїРѕРґР»РѕР¶РєР° РІСЂРѕРІРµРЅСЊ СЃ РІРёРґР¶РµС‚РѕРј Google",
    dockColorModeLabel = "Р¦РІРµС‚ РїРѕРґР»РѕР¶РєРё",
    dockModeDefault = "РЎС‚Р°РЅРґР°СЂС‚",
    dockModeMonet = "Monet",
    dockModeCustom = "РЎРІРѕР№",
    dockCustomHexLabel = "HEX-РєРѕРґ С†РІРµС‚Р°",
    dockAlphaLabel = "РќРµРїСЂРѕР·СЂР°С‡РЅРѕСЃС‚СЊ",
    dockPaddingVLabel = "РћС‚СЃС‚СѓРї СЃРІРµСЂС…Сѓ Рё СЃРЅРёР·Сѓ",
    dockRadiusLabel = "РЎРєСЂСѓРіР»РµРЅРёРµ СѓРіР»РѕРІ",
    dockOffsetHLabel = "РљРѕСЂСЂРµРєС†РёСЏ С€РёСЂРёРЅС‹",
    mediaPlayerTitle = "РњРµРґРёР°РїР»РµРµСЂ iOS 16",
    mediaPlayerSub = "Р‘СѓРґРµС‚ РґРѕР±Р°РІР»РµРЅ РІ СЃР»РµРґСѓСЋС‰РёС… РѕР±РЅРѕРІР»РµРЅРёСЏС… РїРѕСЃР»Рµ РґРѕСЂР°Р±РѕС‚РєРё"
)

val EnStrings = AppStrings(
    appSubtitle = "by SIXSTICCCC",
    tabLockscreen = "Lock Screen",
    tabStatusBar = "Status Bar",
    tabDesktop = "Home Screen",
    langMenuTitle = "App Language",
    langSystem = "System Default",
    langRussian = "Р СѓСЃСЃРєРёР№",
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
    iosDockSub = "Symmetrical dock aligned with the Google widget",
    dockColorModeLabel = "Background Color",
    dockModeDefault = "Default",
    dockModeMonet = "Monet",
    dockModeCustom = "Custom",
    dockCustomHexLabel = "Custom HEX Color",
    dockAlphaLabel = "Opacity",
    dockPaddingVLabel = "Top & Bottom Padding",
    dockRadiusLabel = "Corner Radius",
    dockOffsetHLabel = "Width Adjustment",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DockAndExtrasTab(prefs: SharedPreferences, context: Context) {
    val s = LocalStrings.current
    val darkTheme = isSystemInDarkTheme()

    var iosDock by remember { mutableStateOf(prefs.getBoolean(Prefs.KEY_DOCK_IOS16, false)) }
    var colorMode by remember { mutableIntStateOf(prefs.getInt(Prefs.KEY_DOCK_COLOR_MODE, 1)) }
    var customHex by remember { mutableStateOf(prefs.getString(Prefs.KEY_DOCK_CUSTOM_COLOR, "#202124") ?: "#202124") }
    var dockAlpha by remember { mutableIntStateOf(prefs.getInt(Prefs.KEY_DOCK_ALPHA, 45)) }
    var dockPaddingV by remember { mutableIntStateOf(prefs.getInt(Prefs.KEY_DOCK_PADDING_V, 10)) }
    var dockRadius by remember { mutableIntStateOf(prefs.getInt(Prefs.KEY_DOCK_RADIUS, 28)) }
    var dockOffsetH by remember { mutableIntStateOf(prefs.getInt(Prefs.KEY_DOCK_OFFSET_H, 0)) }

    fun saveAndNotify() {
        prefs.edit()
            .putBoolean(Prefs.KEY_DOCK_IOS16, iosDock)
            .putInt(Prefs.KEY_DOCK_COLOR_MODE, colorMode)
            .putString(Prefs.KEY_DOCK_CUSTOM_COLOR, customHex)
            .putInt(Prefs.KEY_DOCK_ALPHA, dockAlpha)
            .putInt(Prefs.KEY_DOCK_PADDING_V, dockPaddingV)
            .putInt(Prefs.KEY_DOCK_RADIUS, dockRadius)
            .putInt(Prefs.KEY_DOCK_OFFSET_H, dockOffsetH)
            .apply()
        notifySystemUI(context, prefs)
    }

    val parsedCustomColor = remember(customHex) {
        try {
            val clean = if (customHex.startsWith("#")) customHex else "#$customHex"
            Color(android.graphics.Color.parseColor(clean))
        } catch (_: Exception) {
            Color(0xFF202124)
        }
    }

    val previewFillColor = when (colorMode) {
        1 -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = dockAlpha / 100f)
        2 -> parsedCustomColor.copy(alpha = dockAlpha / 100f)
        else -> (if (darkTheme) Color(0xFF1C1C1E) else Color.White).copy(alpha = dockAlpha / 100f)
    }

    val presets = listOf(
        "#1C1C1E", "#FFFFFF", "#2B2930", "#1E293B",
        "#3B0764", "#064E3B", "#7F1D1D", "#78350F"
    )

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
                    saveAndNotify()
                }
            )

            if (iosDock) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "G",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(dockRadius.coerceAtMost(28).dp))
                                .background(previewFillColor)
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(dockRadius.coerceAtMost(28).dp)
                                )
                                .padding(vertical = (dockPaddingV.coerceIn(4, 16)).dp, horizontal = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(4) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = s.dockColorModeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(s.dockModeDefault, s.dockModeMonet, s.dockModeCustom)
                    modes.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = colorMode == idx,
                            onClick = {
                                colorMode = idx
                                saveAndNotify()
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                if (colorMode == 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        presets.forEach { hex ->
                            val chipColor = Color(android.graphics.Color.parseColor(hex))
                            val isSelected = customHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(chipColor)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        customHex = hex
                                        saveAndNotify()
                                    }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customHex,
                        onValueChange = { input ->
                            if (input.length <= 9) {
                                customHex = input
                                saveAndNotify()
                            }
                        },
                        label = { Text(s.dockCustomHexLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(parsedCustomColor)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                        }
                    )
                }

                DockSliderRow(
                    title = s.dockAlphaLabel,
                    valueText = "$dockAlpha%",
                    value = dockAlpha.toFloat(),
                    range = 5f..100f,
                    onValueChange = {
                        dockAlpha = it.roundToInt()
                        saveAndNotify()
                    }
                )

                DockSliderRow(
                    title = s.dockPaddingVLabel,
                    valueText = "$dockPaddingV dp",
                    value = dockPaddingV.toFloat(),
                    range = 2f..20f,
                    onValueChange = {
                        dockPaddingV = it.roundToInt()
                        saveAndNotify()
                    }
                )

                DockSliderRow(
                    title = s.dockRadiusLabel,
                    valueText = "$dockRadius dp",
                    value = dockRadius.toFloat(),
                    range = 8f..40f,
                    onValueChange = {
                        dockRadius = it.roundToInt()
                        saveAndNotify()
                    }
                )

                val offsetPrefix = if (dockOffsetH > 0) "+" else ""
                DockSliderRow(
                    title = s.dockOffsetHLabel,
                    valueText = "$offsetPrefix$dockOffsetH dp",
                    value = dockOffsetH.toFloat(),
                    range = -16f..16f,
                    onValueChange = {
                        dockOffsetH = it.roundToInt()
                        saveAndNotify()
                    }
                )
            }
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

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun DockSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range
        )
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
    val targets = listOf(
        "com.android.systemui",
        "org.lineageos.trebuchet",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher"
    )
    for (pkg in targets) {
        val intent = Intent(Prefs.ACTION_SETTINGS_CHANGED).apply {
            setPackage(pkg)
            putExtra(Prefs.KEY_LS_SYNC_DATE, prefs.getBoolean(Prefs.KEY_LS_SYNC_DATE, true))
            putExtra(Prefs.KEY_LS_HIDE_LOCK, prefs.getBoolean(Prefs.KEY_LS_HIDE_LOCK, false))
            putExtra(Prefs.KEY_LS_CLOCK_ALIGN, prefs.getInt(Prefs.KEY_LS_CLOCK_ALIGN, 0))
            putExtra(Prefs.KEY_SB_IOS8_STYLE, prefs.getBoolean(Prefs.KEY_SB_IOS8_STYLE, false))
            putExtra(Prefs.KEY_DOCK_IOS16, prefs.getBoolean(Prefs.KEY_DOCK_IOS16, false))
            putExtra(Prefs.KEY_DOCK_COLOR_MODE, prefs.getInt(Prefs.KEY_DOCK_COLOR_MODE, 1))
            putExtra(Prefs.KEY_DOCK_CUSTOM_COLOR, prefs.getString(Prefs.KEY_DOCK_CUSTOM_COLOR, "#202124"))
            putExtra(Prefs.KEY_DOCK_ALPHA, prefs.getInt(Prefs.KEY_DOCK_ALPHA, 45))
            putExtra(Prefs.KEY_DOCK_PADDING_V, prefs.getInt(Prefs.KEY_DOCK_PADDING_V, 10))
            putExtra(Prefs.KEY_DOCK_RADIUS, prefs.getInt(Prefs.KEY_DOCK_RADIUS, 28))
            putExtra(Prefs.KEY_DOCK_OFFSET_H, prefs.getInt(Prefs.KEY_DOCK_OFFSET_H, 0))
        }
        context.sendBroadcast(intent)
    }
}

fun restartSystemUI(context: Context, errorText: String) {
    try {
        Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
    } catch (e: Exception) {
        Toast.makeText(context, errorText, Toast.LENGTH_SHORT).show()
    }
}

