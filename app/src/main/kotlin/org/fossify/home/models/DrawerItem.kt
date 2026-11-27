package org.fossify.home.models

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import org.fossify.commons.extensions.normalizeString
import org.fossify.home.extensions.getDrawableForPackageName
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

sealed class DrawerItem {
    abstract val stableId: String
    abstract val title: String

    data class App(val launcher: AppLauncher) : DrawerItem() {
        override val stableId: String
            get() = "app:${launcher.getLauncherIdentifier()}"
        override val title: String
            get() = launcher.title
    }

    data class Folder(
        val id: String,
        override var title: String,
        val apps: MutableList<AppLauncher>
    ) : DrawerItem() {
        override val stableId: String
            get() = "folder:$id"
    }
}

object CustomDrawerOrderStore {
    private const val KEY_TYPE = "t"
    private const val KEY_PKG = "pkg"
    private const val KEY_ACT = "act"
    private const val KEY_ID = "id"
    private const val KEY_TITLE = "title"
    private const val KEY_APPS = "apps"
    private const val TYPE_APP = 0
    private const val TYPE_FOLDER = 1

    fun serializePages(pages: List<List<DrawerItem>>): String {
        val pagesArray = JSONArray()
        pages.forEach { page ->
            val pageArray = JSONArray()
            page.forEach { item ->
                when (item) {
                    is DrawerItem.App -> {
                        pageArray.put(
                            JSONObject().apply {
                                put(KEY_TYPE, TYPE_APP)
                                put(KEY_PKG, item.launcher.packageName)
                                put(KEY_ACT, item.launcher.activityName)
                            }
                        )
                    }

                    is DrawerItem.Folder -> {
                        if (item.apps.isNotEmpty()) {
                            val appsArray = JSONArray()
                            item.apps.forEach { app ->
                                appsArray.put(
                                    JSONObject().apply {
                                        put(KEY_PKG, app.packageName)
                                        put(KEY_ACT, app.activityName)
                                    }
                                )
                            }
                            pageArray.put(
                                JSONObject().apply {
                                    put(KEY_TYPE, TYPE_FOLDER)
                                    put(KEY_ID, item.id)
                                    put(KEY_TITLE, item.title)
                                    put(KEY_APPS, appsArray)
                                }
                            )
                        }
                    }
                }
            }
            pagesArray.put(pageArray)
        }
        return pagesArray.toString()
    }

    fun deserializeAndReconcile(
        jsonStr: String,
        allLaunchers: List<AppLauncher>,
        pageSize: Int,
        fallbackOrderedLaunchers: List<AppLauncher> = allLaunchers
    ): MutableList<MutableList<DrawerItem>> {
        val safePageSize = pageSize.coerceAtLeast(1)
        val byIdentifier = LinkedHashMap<String, AppLauncher>()
        val byPackage = LinkedHashMap<String, AppLauncher>()
        allLaunchers.forEach { launcher ->
            byIdentifier[launcher.getLauncherIdentifier()] = launcher
            if (!byPackage.containsKey(launcher.packageName)) {
                byPackage[launcher.packageName] = launcher
            }
        }

        val placedKeys = HashSet<String>()
        val pages = mutableListOf<MutableList<DrawerItem>>()

        if (jsonStr.isNotBlank()) {
            try {
                val pagesArray = JSONArray(jsonStr)
                for (p in 0 until pagesArray.length()) {
                    val pageArray = pagesArray.optJSONArray(p) ?: continue
                    val pageItems = mutableListOf<DrawerItem>()
                    for (i in 0 until pageArray.length()) {
                        val obj = pageArray.optJSONObject(i) ?: continue
                        when (obj.optInt(KEY_TYPE, TYPE_APP)) {
                            TYPE_APP -> {
                                val pkg = obj.optString(KEY_PKG)
                                val act = obj.optString(KEY_ACT)
                                val launcher = resolveLauncher(pkg, act, byIdentifier, byPackage, placedKeys)
                                if (launcher != null) {
                                    placedKeys.add(launcher.getLauncherIdentifier())
                                    pageItems.add(DrawerItem.App(launcher))
                                }
                            }

                            TYPE_FOLDER -> {
                                val id = obj.optString(KEY_ID).ifBlank { UUID.randomUUID().toString() }
                                val title = obj.optString(KEY_TITLE)
                                val appsArray = obj.optJSONArray(KEY_APPS) ?: continue
                                val folderApps = mutableListOf<AppLauncher>()
                                for (j in 0 until appsArray.length()) {
                                    val appObj = appsArray.optJSONObject(j) ?: continue
                                    val pkg = appObj.optString(KEY_PKG)
                                    val act = appObj.optString(KEY_ACT)
                                    val launcher = resolveLauncher(pkg, act, byIdentifier, byPackage, placedKeys)
                                    if (launcher != null) {
                                        placedKeys.add(launcher.getLauncherIdentifier())
                                        folderApps.add(launcher)
                                    }
                                }
                                if (folderApps.size == 1) {
                                    pageItems.add(DrawerItem.App(folderApps.first()))
                                } else if (folderApps.size > 1) {
                                    pageItems.add(DrawerItem.Folder(id = id, title = title, apps = folderApps))
                                }
                            }
                        }
                    }
                    pages.add(pageItems)
                }
            } catch (_: Exception) {
                pages.clear()
                placedKeys.clear()
            }
        }

        // Remove trailing empty pages beyond page 0
        while (pages.size > 1 && pages.last().isEmpty()) {
            pages.removeAt(pages.lastIndex)
        }

        val unplaced = if (pages.isEmpty() && placedKeys.isEmpty()) {
            fallbackOrderedLaunchers
        } else {
            allLaunchers.filter { !placedKeys.contains(it.getLauncherIdentifier()) }
                .sortedWith(
                    compareBy<AppLauncher> { it.title.normalizeString().lowercase(Locale.ROOT) }
                        .thenBy { it.packageName }
                )
        }

        if (pages.isEmpty()) {
            pages.add(mutableListOf())
        }

        unplaced.forEach { launcher ->
            if (placedKeys.add(launcher.getLauncherIdentifier())) {
                var targetPage = pages.last()
                if (targetPage.size >= safePageSize) {
                    targetPage = mutableListOf()
                    pages.add(targetPage)
                }
                targetPage.add(DrawerItem.App(launcher))
            }
        }

        return pages
    }

    fun compactPages(pages: List<List<DrawerItem>>, pageSize: Int): MutableList<MutableList<DrawerItem>> {
        val safePageSize = pageSize.coerceAtLeast(1)
        val flattened = pages.flatten().filter {
            when (it) {
                is DrawerItem.App -> true
                is DrawerItem.Folder -> it.apps.isNotEmpty()
            }
        }
        if (flattened.isEmpty()) {
            return mutableListOf(mutableListOf())
        }
        return flattened.chunked(safePageSize).map { it.toMutableList() }.toMutableList()
    }

    private fun resolveLauncher(
        pkg: String,
        act: String,
        byIdentifier: Map<String, AppLauncher>,
        byPackage: Map<String, AppLauncher>,
        placedKeys: Set<String>
    ): AppLauncher? {
        if (pkg.isEmpty()) return null
        val exact = byIdentifier["$pkg/$act"]
        if (exact != null && !placedKeys.contains(exact.getLauncherIdentifier())) {
            return exact
        }
        val fallback = byPackage[pkg]
        if (fallback != null && !placedKeys.contains(fallback.getLauncherIdentifier())) {
            return fallback
        }
        return null
    }

    fun createDrawerFolderDrawable(
        context: Context,
        apps: List<AppLauncher>,
        sizePx: Int,
        isDark: Boolean
    ): Drawable {
        val safeSize = sizePx.coerceAtLeast(96)
        val bitmap = createBitmap(safeSize, safeSize)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) Color.argb(120, 62, 64, 72) else Color.argb(175, 255, 255, 255)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) Color.argb(55, 255, 255, 255) else Color.argb(90, 210, 216, 230)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, safeSize * 0.018f)
        }

        val inset = borderPaint.strokeWidth / 2f
        val rect = RectF(inset, inset, safeSize - inset, safeSize - inset)
        val cornerRadius = safeSize * 0.28f
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

        val previewApps = apps.take(9)
        if (previewApps.isNotEmpty()) {
            val cols = if (previewApps.size <= 4) 2 else 3
            val rows = ceil(previewApps.size.toFloat() / cols).roundToInt()
            val innerPadding = safeSize * 0.14f
            val gap = safeSize * (if (cols == 2) 0.08f else 0.055f)
            val usableWidth = safeSize - innerPadding * 2f - gap * (cols - 1)
            val cellSize = usableWidth / cols
            val totalGridHeight = rows * cellSize + (rows - 1) * gap
            val startY = (safeSize - totalGridHeight) / 2f

            previewApps.forEachIndexed { index, app ->
                val col = index % cols
                val row = index / cols
                val left = (innerPadding + col * (cellSize + gap)).roundToInt()
                val top = (startY + row * (cellSize + gap)).roundToInt()
                val right = left + cellSize.roundToInt()
                val bottom = top + cellSize.roundToInt()

                val rawDrawable = app.drawable ?: context.getDrawableForPackageName(app.packageName)
                val drawable = rawDrawable?.constantState?.newDrawable()?.mutate() ?: rawDrawable
                drawable?.setBounds(left, top, min(right, safeSize), min(bottom, safeSize))
                drawable?.draw(canvas)
            }
        }

        return bitmap.toDrawable(context.resources)
    }
}
