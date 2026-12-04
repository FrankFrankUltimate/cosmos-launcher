package org.fossify.home.helpers

import android.content.Context
import android.content.res.Configuration
import org.fossify.commons.extensions.realScreenSize
import org.fossify.home.extensions.config
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class DeviceTier {
    PHONE,
    TABLET_8_INCH,
    TABLET_11_INCH
}

data class GridSpec(
    val tier: DeviceTier,
    val isLandscape: Boolean,
    val homeCols: Int,
    val homeRows: Int,
    val drawerCols: Int,
    val drawerRows: Int,
    val maxDockItems: Int
)

data class DrawerIconMetrics(
    val iconBoxPx: Int,
    val iconPaddingPx: Int
)

object DisplayProfileHelper {

    fun isLandscape(context: Context): Boolean {
        val screenSize = context.realScreenSize
        val configLandscape =
            context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val sizeLandscape = if (screenSize.x > 0 && screenSize.y > 0 && screenSize.x != screenSize.y) {
            screenSize.x > screenSize.y
        } else {
            configLandscape
        }
        return configLandscape || sizeLandscape
    }

    fun detectDeviceTier(context: Context): DeviceTier {
        val dm = context.resources.displayMetrics
        val density = dm.density.coerceAtLeast(1f)
        val screenSize = context.realScreenSize
        val widthPx = max(screenSize.x, dm.widthPixels).coerceAtLeast(1)
        val heightPx = max(screenSize.y, dm.heightPixels).coerceAtLeast(1)

        val minPx = min(widthPx, heightPx)
        val maxPx = max(widthPx, heightPx)
        val minDp = minPx / density
        val maxDp = maxPx / density

        val diagonalInches = if (dm.xdpi >= 72f && dm.ydpi >= 72f) {
            hypot((widthPx / dm.xdpi).toDouble(), (heightPx / dm.ydpi).toDouble())
        } else {
            0.0
        }

        val is11InchTablet =
            (minDp >= 780f && maxDp >= 1100f) || minDp >= 800f || diagonalInches >= 10.5
        if (is11InchTablet) {
            return DeviceTier.TABLET_11_INCH
        }

        val is8InchTablet = minDp >= 580f || diagonalInches >= 7.6
        if (is8InchTablet) {
            return DeviceTier.TABLET_8_INCH
        }

        return DeviceTier.PHONE
    }

    fun getMaxDockItems(context: Context): Int {
        return when (detectDeviceTier(context)) {
            DeviceTier.PHONE -> MAX_DOCK_ITEMS_PHONE
            DeviceTier.TABLET_8_INCH -> MAX_DOCK_ITEMS_TABLET_8
            DeviceTier.TABLET_11_INCH -> MAX_DOCK_ITEMS_TABLET_11
        }
    }

    fun getDrawerRowCount(context: Context): Int {
        return getDefaultGridSpec(context).drawerRows
    }

    fun getFolderColumnCount(context: Context): Int {
        return when (detectDeviceTier(context)) {
            DeviceTier.PHONE -> 3
            DeviceTier.TABLET_8_INCH, DeviceTier.TABLET_11_INCH -> 4
        }
    }

    fun getDefaultGridSpec(context: Context): GridSpec {
        val tier = detectDeviceTier(context)
        val landscape = isLandscape(context)
        return when (tier) {
            DeviceTier.PHONE -> {
                if (landscape) {
                    GridSpec(
                        tier = tier,
                        isLandscape = true,
                        homeCols = 6,
                        homeRows = 4,
                        drawerCols = 6,
                        drawerRows = 3,
                        maxDockItems = MAX_DOCK_ITEMS_PHONE
                    )
                } else {
                    GridSpec(
                        tier = tier,
                        isLandscape = false,
                        homeCols = 4,
                        homeRows = 6,
                        drawerCols = 4,
                        drawerRows = 5,
                        maxDockItems = MAX_DOCK_ITEMS_PHONE
                    )
                }
            }

            DeviceTier.TABLET_8_INCH -> {
                if (landscape) {
                    GridSpec(
                        tier = tier,
                        isLandscape = true,
                        homeCols = 8,
                        homeRows = 5,
                        drawerCols = 8,
                        drawerRows = 4,
                        maxDockItems = MAX_DOCK_ITEMS_TABLET_8
                    )
                } else {
                    GridSpec(
                        tier = tier,
                        isLandscape = false,
                        homeCols = 6,
                        homeRows = 7,
                        drawerCols = 6,
                        drawerRows = 6,
                        maxDockItems = MAX_DOCK_ITEMS_TABLET_8
                    )
                }
            }

            DeviceTier.TABLET_11_INCH -> {
                if (landscape) {
                    GridSpec(
                        tier = tier,
                        isLandscape = true,
                        homeCols = 10,
                        homeRows = 6,
                        drawerCols = 9,
                        drawerRows = 5,
                        maxDockItems = MAX_DOCK_ITEMS_TABLET_11
                    )
                } else {
                    GridSpec(
                        tier = tier,
                        isLandscape = false,
                        homeCols = 8,
                        homeRows = 8,
                        drawerCols = 7,
                        drawerRows = 6,
                        maxDockItems = MAX_DOCK_ITEMS_TABLET_11
                    )
                }
            }
        }
    }

    fun syncDisplayProfile(context: Context): GridSpec {
        val spec = getDefaultGridSpec(context)
        val config = context.config

        if (!config.wasDisplayProfileInit) {
            config.wasDisplayProfileInit = true
            config.initialBootLandscape = spec.isLandscape
            config.lastDeviceTier = spec.tier.name
            config.lastIsLandscape = spec.isLandscape
            if (!config.homeGridCustomized) {
                config.homeColumnCount = spec.homeCols
                config.homeRowCount = spec.homeRows
            }
            if (!config.drawerColsCustomized) {
                config.drawerColumnCount = spec.drawerCols
            }
        } else {
            val tierChanged = config.lastDeviceTier != spec.tier.name
            val orientationChanged = config.lastIsLandscape != spec.isLandscape
            if (tierChanged || orientationChanged) {
                config.lastDeviceTier = spec.tier.name
                config.lastIsLandscape = spec.isLandscape
                if (!config.homeGridCustomized) {
                    config.homeColumnCount = spec.homeCols
                    config.homeRowCount = spec.homeRows
                }
                if (!config.drawerColsCustomized) {
                    config.drawerColumnCount = spec.drawerCols
                }
            }
        }

        return spec
    }

    fun getDrawerIconMetrics(context: Context): DrawerIconMetrics {
        val dm = context.resources.displayMetrics
        val density = dm.density.coerceAtLeast(1f)
        val screenSize = context.realScreenSize
        val screenWidth = screenSize.x.coerceAtLeast(dm.widthPixels).coerceAtLeast(1)
        val screenHeight = screenSize.y.coerceAtLeast(dm.heightPixels).coerceAtLeast(1)

        val tier = detectDeviceTier(context)
        val horizontalChrome = when (tier) {
            DeviceTier.PHONE -> (16f * density).toInt()
            DeviceTier.TABLET_8_INCH -> (48f * density).toInt()
            DeviceTier.TABLET_11_INCH -> (72f * density).toInt()
        }
        val usableWidth = (screenWidth - horizontalChrome).coerceAtLeast(1)
        val colCount = context.config.drawerColumnCount.coerceAtLeast(1)
        val rowCount = getDrawerRowCount(context).coerceAtLeast(1)

        val cellWidth = usableWidth / colCount
        val availablePagerHeight = (screenHeight * 0.72f).toInt().coerceAtLeast(1)
        val maxRowHeight = availablePagerHeight / rowCount
        val labelAndPaddingReserve = if (context.config.showDrawerAppLabels) {
            (38f * density).toInt()
        } else {
            (14f * density).toInt()
        }
        val maxHeightForIcon = (maxRowHeight - labelAndPaddingReserve)
            .coerceAtLeast((42f * density).toInt())

        val capDp = when (tier) {
            DeviceTier.PHONE -> 72f
            DeviceTier.TABLET_8_INCH -> 76f
            DeviceTier.TABLET_11_INCH -> 80f
        }
        val iconBoxPx = min(
            min(cellWidth, maxHeightForIcon),
            (capDp * density).toInt()
        ).coerceAtLeast((38f * density).toInt())
        val iconPaddingPx = (iconBoxPx * 0.10f).toInt()

        return DrawerIconMetrics(iconBoxPx = iconBoxPx, iconPaddingPx = iconPaddingPx)
    }
}
