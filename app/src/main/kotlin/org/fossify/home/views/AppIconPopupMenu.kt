package org.fossify.home.views

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.content.Context
import android.content.pm.LauncherApps
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Process
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat.Type
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.home.R
import org.fossify.home.extensions.canAppBeUninstalled
import org.fossify.home.helpers.ITEM_TYPE_FOLDER
import org.fossify.home.helpers.ITEM_TYPE_ICON
import org.fossify.home.helpers.ITEM_TYPE_WIDGET
import org.fossify.home.interfaces.ItemMenuListener
import org.fossify.home.models.HomeScreenGridItem
import kotlin.math.max
import kotlin.math.min

class AppIconPopupMenu(
    private val activity: Activity,
    private val anchorView: View,
    private val gridItem: HomeScreenGridItem,
    private val isOnAllAppsFragment: Boolean,
    private val listener: ItemMenuListener,
    private val onSelectClicked: (() -> Unit)? = null
) : PopupWindow(activity) {

    private val rootLayout: View
    private val popupCard: LinearLayout
    private val caretTop: CaretView
    private val caretBottom: CaretView
    private val titleView: TextView
    private val infoButton: ImageView
    private val divider: View
    private val actionsContainer: LinearLayout
    private val shortcutsDivider: View
    private val shortcutsContainer: LinearLayout

    init {
        val inflater = LayoutInflater.from(activity)
        rootLayout = inflater.inflate(R.layout.popup_menu_app_icon, null)
        contentView = rootLayout

        width = WindowManager.LayoutParams.WRAP_CONTENT
        height = WindowManager.LayoutParams.WRAP_CONTENT
        isFocusable = true
        isOutsideTouchable = true
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        popupCard = rootLayout.findViewById(R.id.popup_card)
        caretTop = rootLayout.findViewById(R.id.popup_caret_top)
        caretBottom = rootLayout.findViewById(R.id.popup_caret_bottom)
        titleView = rootLayout.findViewById(R.id.popup_title)
        infoButton = rootLayout.findViewById(R.id.popup_info_button)
        divider = rootLayout.findViewById(R.id.popup_divider)
        actionsContainer = rootLayout.findViewById(R.id.popup_actions_container)
        shortcutsDivider = rootLayout.findViewById(R.id.popup_shortcuts_divider)
        shortcutsContainer = rootLayout.findViewById(R.id.popup_shortcuts_container)

        setupThemeAndContent()
        setOnDismissListener {
            listener.onDismiss()
        }
    }

    private fun isDarkTheme(context: Context): Boolean {
        val uiModeDark =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val bgLuminance = try {
            ColorUtils.calculateLuminance(context.getProperBackgroundColor())
        } catch (e: Exception) {
            0.0
        }
        return uiModeDark || bgLuminance < 0.5
    }

    private fun setupThemeAndContent() {
        val density = activity.resources.displayMetrics.density
        val isDark = isDarkTheme(activity)

        // In dark mode switch around the white and black
        val bgColor = if (isDark) Color.parseColor("#1C1C1E") else Color.WHITE
        val textColor = if (isDark) Color.WHITE else Color.BLACK
        val dividerColor = if (isDark) Color.parseColor("#2C2C2E") else Color.parseColor("#E5E7EB")

        // Card background: 26dp rounded corner card with soft elevation
        val cornerRadius = 26f * density
        popupCard.background = GradientDrawable().apply {
            this.cornerRadius = cornerRadius
            setColor(bgColor)
        }
        popupCard.clipToOutline = true

        caretTop.caretColor = bgColor
        caretTop.isPointingDown = false

        caretBottom.caretColor = bgColor
        caretBottom.isPointingDown = true

        divider.setBackgroundColor(dividerColor)
        shortcutsDivider.setBackgroundColor(dividerColor)

        // Header Title
        titleView.text = if (gridItem.title.isNotEmpty()) {
            gridItem.title
        } else {
            try {
                activity.packageManager.getApplicationLabel(
                    activity.packageManager.getApplicationInfo(gridItem.packageName, 0)
                )
            } catch (e: Exception) {
                ""
            }
        }
        val customTypeface = org.fossify.commons.helpers.FontHelper.getTypeface(activity)
        titleView.typeface = customTypeface
        titleView.setTextColor(textColor)

        // Header Info Button
        if (gridItem.type == ITEM_TYPE_ICON) {
            infoButton.visibility = View.VISIBLE
            infoButton.imageTintList = ColorStateList.valueOf(textColor)
            infoButton.setOnClickListener {
                listener.onAnyClick()
                dismiss()
                listener.appInfo(gridItem)
            }
        } else {
            infoButton.visibility = View.GONE
            titleView.setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
        }

        // Actions
        populateActions(textColor)

        // Shortcuts
        populateShortcuts(textColor)
    }

    private fun populateActions(textColor: Int) {
        actionsContainer.removeAllViews()

        when (gridItem.type) {
            ITEM_TYPE_ICON -> {
                if (isOnAllAppsFragment) {
                    // All Apps Actions: Add to Home (pick up/add to home/drag into folder), Hide, Uninstall
                    addAction(R.drawable.ic_popup_select, R.string.add_to_home, textColor) {
                        onSelectClicked?.invoke()
                    }
                    addAction(R.drawable.ic_popup_hide, R.string.hide_icon, textColor) {
                        listener.hide(gridItem)
                    }
                    if (activity.canAppBeUninstalled(gridItem.packageName) && gridItem.packageName != activity.packageName) {
                        addAction(R.drawable.ic_popup_uninstall, R.string.uninstall, textColor) {
                            listener.uninstall(gridItem)
                        }
                    }
                } else {
                    // Home Screen Actions: Select, Remove, Uninstall
                    addAction(R.drawable.ic_popup_select, R.string.select, textColor) {
                        onSelectClicked?.invoke()
                    }
                    addAction(R.drawable.ic_popup_remove, R.string.remove, textColor) {
                        listener.remove(gridItem)
                    }
                    if (activity.canAppBeUninstalled(gridItem.packageName) && gridItem.packageName != activity.packageName) {
                        addAction(R.drawable.ic_popup_uninstall, R.string.uninstall, textColor) {
                            listener.uninstall(gridItem)
                        }
                    }
                }
            }
            ITEM_TYPE_FOLDER -> {
                addAction(R.drawable.ic_popup_rename, org.fossify.commons.R.string.rename, textColor) {
                    listener.rename(gridItem)
                }
                addAction(R.drawable.ic_popup_remove, R.string.remove, textColor) {
                    listener.remove(gridItem)
                }
            }
            ITEM_TYPE_WIDGET -> {
                addAction(R.drawable.ic_popup_resize, org.fossify.commons.R.string.resize, textColor) {
                    listener.resize(gridItem)
                }
                addAction(R.drawable.ic_popup_remove, R.string.remove, textColor) {
                    listener.remove(gridItem)
                }
            }
        }
    }

    private fun addAction(iconRes: Int, titleRes: Int, textColor: Int, onClick: () -> Unit) {
        val inflater = LayoutInflater.from(activity)
        val actionView = inflater.inflate(R.layout.item_popup_action, actionsContainer, false)
        val icon = actionView.findViewById<ImageView>(R.id.action_icon)
        val title = actionView.findViewById<TextView>(R.id.action_title)

        icon.setImageResource(iconRes)
        icon.imageTintList = ColorStateList.valueOf(textColor)

        title.setText(titleRes)
        title.setTextColor(textColor)
        title.typeface = org.fossify.commons.helpers.FontHelper.getTypeface(activity)

        actionView.setOnClickListener {
            listener.onAnyClick()
            dismiss()
            onClick()
        }
        actionsContainer.addView(actionView)
    }

    private fun populateShortcuts(textColor: Int) {
        if (gridItem.type != ITEM_TYPE_ICON) {
            shortcutsDivider.visibility = View.GONE
            shortcutsContainer.visibility = View.GONE
            return
        }

        val launcherApps = activity.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps ?: return
        val shortcuts = if (launcherApps.hasShortcutHostPermission()) {
            try {
                val query = LauncherApps.ShortcutQuery().setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                ).setPackage(gridItem.packageName)
                launcherApps.getShortcuts(query, Process.myUserHandle())
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }

        if (shortcuts.isNullOrEmpty()) {
            shortcutsDivider.visibility = View.GONE
            shortcutsContainer.visibility = View.GONE
            return
        }

        shortcutsDivider.visibility = View.VISIBLE
        shortcutsContainer.visibility = View.VISIBLE
        shortcutsContainer.removeAllViews()

        val iconSize = (22 * activity.resources.displayMetrics.density).toInt()
        val inflater = LayoutInflater.from(activity)

        shortcuts.take(4).forEach { shortcutInfo ->
            val shortcutView = inflater.inflate(R.layout.item_popup_shortcut, shortcutsContainer, false)
            val iconView = shortcutView.findViewById<ImageView>(R.id.shortcut_icon)
            val titleText = shortcutView.findViewById<TextView>(R.id.shortcut_title)

            val iconDrawable = launcherApps.getShortcutIconDrawable(
                shortcutInfo, activity.resources.displayMetrics.densityDpi
            )
            if (iconDrawable != null) {
                iconView.setImageDrawable(iconDrawable)
            } else {
                iconView.setImageDrawable(ColorDrawable(Color.TRANSPARENT))
            }

            titleText.text = shortcutInfo.shortLabel ?: shortcutInfo.longLabel ?: ""
            titleText.setTextColor(textColor)

            shortcutView.setOnClickListener {
                listener.onAnyClick()
                dismiss()
                val id = shortcutInfo.id
                val pkg = shortcutInfo.`package`
                val userHandle = Process.myUserHandle()
                try {
                    launcherApps.startShortcut(pkg, id, Rect(), null, userHandle)
                } catch (e: Exception) {
                    // ignored
                }
            }
            shortcutsContainer.addView(shortcutView)
        }
    }

    fun show() {
        val density = activity.resources.displayMetrics.density
        val screenWidth = activity.resources.displayMetrics.widthPixels
        val screenHeight = activity.resources.displayMetrics.heightPixels
        val insets = ViewCompat.getRootWindowInsets(anchorView)
        val systemBars = insets?.getInsets(Type.systemBars() or Type.displayCutout())
        val systemGestures = insets?.getInsets(Type.systemGestures())

        val location = IntArray(2)
        anchorView.getLocationOnScreen(location)
        val anchorCenterX = location[0].toFloat() + anchorView.width / 2f
        val anchorY = location[1].toFloat()

        val cardWidthDp = 275f
        val cardWidthPx = min((cardWidthDp * density).toInt(), screenWidth - (32 * density).toInt())
        popupCard.layoutParams.width = cardWidthPx

        rootLayout.measure(
            View.MeasureSpec.makeMeasureSpec(cardWidthPx + (16 * density).toInt(), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )

        val measuredWidth = rootLayout.measuredWidth
        val measuredHeight = rootLayout.measuredHeight

        // Center card horizontally over anchor icon
        val popupX = (anchorCenterX - measuredWidth / 2f).toInt()
            .coerceIn((12 * density).toInt(), screenWidth - measuredWidth - (12 * density).toInt())

        val caretWidth = (16 * density).toInt()
        val caretX = (anchorCenterX - popupX - caretWidth / 2f).toInt()
            .coerceIn((24 * density).toInt(), measuredWidth - (24 * density).toInt() - caretWidth)

        // Keep the popup inside the visible area and choose the side with more room.
        val edgeSpacing = (12 * density).toInt()
        val topBound = max(getStatusBarHeight(), systemBars?.top ?: 0) + edgeSpacing
        val bottomInset = max(systemBars?.bottom ?: 0, systemGestures?.bottom ?: 0)
        val bottomBound = screenHeight - bottomInset - edgeSpacing
        val gap = (4 * density).toInt()
        val spaceAbove = anchorY - topBound - gap
        val spaceBelow = bottomBound - anchorY - anchorView.height - gap
        val showAbove = spaceAbove >= measuredHeight || spaceAbove >= spaceBelow

        val popupY: Int
        if (showAbove) {
            // Position above icon, caret at bottom pointing down
            popupY = (anchorY - measuredHeight - gap).toInt().coerceAtLeast(topBound)
            caretTop.visibility = View.GONE
            caretBottom.visibility = View.VISIBLE
            (caretBottom.layoutParams as LinearLayout.LayoutParams).marginStart = caretX

            popupCard.pivotY = measuredHeight.toFloat()
        } else {
            // Position below icon, caret at top pointing up
            popupY = (anchorY + anchorView.height + gap).toInt()
                .coerceAtMost(bottomBound - measuredHeight)
            caretTop.visibility = View.VISIBLE
            caretBottom.visibility = View.GONE
            (caretTop.layoutParams as LinearLayout.LayoutParams).marginStart = caretX

            popupCard.pivotY = 0f
        }

        popupCard.pivotX = (caretX + caretWidth / 2f)
        popupCard.scaleX = 0.82f
        popupCard.scaleY = 0.82f
        popupCard.alpha = 0f

        showAtLocation(anchorView, Gravity.NO_GRAVITY, popupX, popupY)

        popupCard.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(190L)
            .setInterpolator(DecelerateInterpolator(1.8f))
            .start()
    }

    private fun getStatusBarHeight(): Int {
        val resId = activity.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) activity.resources.getDimensionPixelSize(resId) else 0
    }
}
