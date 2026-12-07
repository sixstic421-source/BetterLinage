package com.sixstic.customui

object Prefs {
    const val PREFS_NAME = "sixstic_lineage_prefs"
    const val ACTION_SETTINGS_CHANGED = "com.sixstic.customui.SETTINGS_CHANGED"

    // 1. Lockscreen
    const val KEY_LS_SYNC_DATE = "ls_sync_date"
    const val KEY_LS_DATE_WEIGHT = "ls_date_weight"
    const val KEY_LS_HIDE_LOCK = "ls_hide_lock"
    const val KEY_LS_CLOCK_ALIGN = "ls_clock_align" // 0 - Left, 1 - Center, 2 - Right

    // 2. Status Bar
    const val KEY_SB_IOS8_STYLE = "sb_ios8_style"

    // 3. Dock & Extras
    const val KEY_DOCK_IOS16 = "dock_ios16"

    // 4. App Settings
    const val KEY_APP_LANG = "app_language" // "system", "ru", "en"
}
