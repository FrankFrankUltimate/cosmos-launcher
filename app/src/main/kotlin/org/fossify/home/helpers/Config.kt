package org.fossify.home.helpers

import android.content.Context
import org.fossify.commons.helpers.BaseConfig

class Config(context: Context) : BaseConfig(context) {
    companion object {
        fun newInstance(context: Context) = Config(context)
    }

    var wasHomeScreenInit: Boolean
        get() = prefs.getBoolean(WAS_HOME_SCREEN_INIT, false)
        set(wasHomeScreenInit) = prefs.edit().putBoolean(WAS_HOME_SCREEN_INIT, wasHomeScreenInit).apply()

    var homeColumnCount: Int
        get() = prefs.getInt(HOME_COLUMN_COUNT, DisplayProfileHelper.getDefaultGridSpec(context).homeCols)
        set(homeColumnCount) = prefs.edit().putInt(HOME_COLUMN_COUNT, homeColumnCount).apply()

    var homeRowCount: Int
        get() = prefs.getInt(HOME_ROW_COUNT, DisplayProfileHelper.getDefaultGridSpec(context).homeRows)
        set(homeRowCount) = prefs.edit().putInt(HOME_ROW_COUNT, homeRowCount).apply()

    var drawerColumnCount: Int
        get() = prefs.getInt(DRAWER_COLUMN_COUNT, DisplayProfileHelper.getDefaultGridSpec(context).drawerCols)
        set(drawerColumnCount) = prefs.edit().putInt(DRAWER_COLUMN_COUNT, drawerColumnCount).apply()

    var showSearchBar: Boolean
        get() = prefs.getBoolean(SHOW_SEARCH_BAR, true)
        set(showSearchBar) = prefs.edit().putBoolean(SHOW_SEARCH_BAR, showSearchBar).apply()

    var closeAppDrawer: Boolean
        get() = prefs.getBoolean(CLOSE_APP_DRAWER, false)
        set(closeAppDrawer) = prefs.edit().putBoolean(CLOSE_APP_DRAWER, closeAppDrawer).apply()

    var autoShowKeyboardInAppDrawer: Boolean
        get() = prefs.getBoolean(AUTO_SHOW_KEYBOARD_IN_APP_DRAWER, false)
        set(autoShowKeyboardInAppDrawer) = prefs.edit()
            .putBoolean(AUTO_SHOW_KEYBOARD_IN_APP_DRAWER, autoShowKeyboardInAppDrawer).apply()

    var showDrawerAppLabels: Boolean
        get() = prefs.getBoolean(SHOW_DRAWER_APP_LABELS, true)
        set(showDrawerAppLabels) = prefs.edit().putBoolean(SHOW_DRAWER_APP_LABELS, showDrawerAppLabels).apply()

    var showHomeAppLabels: Boolean
        get() = prefs.getBoolean(SHOW_HOME_APP_LABELS, true)
        set(showHomeAppLabels) = prefs.edit().putBoolean(SHOW_HOME_APP_LABELS, showHomeAppLabels).apply()

    var drawerSortOrder: Int
        get() = prefs.getInt(DRAWER_SORT_ORDER, 0)
        set(drawerSortOrder) = prefs.edit().putInt(DRAWER_SORT_ORDER, drawerSortOrder).apply()

    var drawerCustomOrder: String
        get() = prefs.getString(DRAWER_CUSTOM_ORDER, "") ?: ""
        set(drawerCustomOrder) = prefs.edit().putString(DRAWER_CUSTOM_ORDER, drawerCustomOrder).apply()

    var enableAutoRotate: Boolean
        get() = prefs.getBoolean(ENABLE_AUTO_ROTATE, false)
        set(enableAutoRotate) = prefs.edit().putBoolean(ENABLE_AUTO_ROTATE, enableAutoRotate).apply()

    var initialBootLandscape: Boolean
        get() = prefs.getBoolean(INITIAL_BOOT_LANDSCAPE, false)
        set(initialBootLandscape) = prefs.edit().putBoolean(INITIAL_BOOT_LANDSCAPE, initialBootLandscape).apply()

    var wasDisplayProfileInit: Boolean
        get() = prefs.getBoolean(WAS_DISPLAY_PROFILE_INIT, false)
        set(wasDisplayProfileInit) = prefs.edit().putBoolean(WAS_DISPLAY_PROFILE_INIT, wasDisplayProfileInit).apply()

    var lastDeviceTier: String
        get() = prefs.getString(LAST_DEVICE_TIER, "") ?: ""
        set(lastDeviceTier) = prefs.edit().putString(LAST_DEVICE_TIER, lastDeviceTier).apply()

    var lastIsLandscape: Boolean
        get() = prefs.getBoolean(LAST_IS_LANDSCAPE, false)
        set(lastIsLandscape) = prefs.edit().putBoolean(LAST_IS_LANDSCAPE, lastIsLandscape).apply()

    var homeGridCustomized: Boolean
        get() = prefs.getBoolean(HOME_GRID_CUSTOMIZED, false)
        set(homeGridCustomized) = prefs.edit().putBoolean(HOME_GRID_CUSTOMIZED, homeGridCustomized).apply()

    var drawerColsCustomized: Boolean
        get() = prefs.getBoolean(DRAWER_COLS_CUSTOMIZED, false)
        set(drawerColsCustomized) = prefs.edit().putBoolean(DRAWER_COLS_CUSTOMIZED, drawerColsCustomized).apply()
}
