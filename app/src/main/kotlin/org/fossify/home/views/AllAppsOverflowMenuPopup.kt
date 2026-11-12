package org.fossify.home.views

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.helpers.FontHelper
import org.fossify.home.R

class AllAppsOverflowMenuPopup(
    private val activity: Activity,
    private val anchorView: View,
    private val onSortClicked: () -> Unit,
    private val onCleanUpClicked: () -> Unit,
    private val onSettingsClicked: () -> Unit
) : PopupWindow(activity) {

    private val rootLayout: View
    private val cardLayout: LinearLayout
    private val itemSort: TextView
    private val itemCleanUp: TextView
    private val itemSettings: TextView

    init {
        val inflater = LayoutInflater.from(activity)
        rootLayout = inflater.inflate(R.layout.popup_menu_drawer_overflow, null)
        contentView = rootLayout

        width = WindowManager.LayoutParams.WRAP_CONTENT
        height = WindowManager.LayoutParams.WRAP_CONTENT
        isFocusable = true
        isOutsideTouchable = true
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        cardLayout = rootLayout.findViewById(R.id.overflow_card)
        itemSort = rootLayout.findViewById(R.id.menu_item_sort)
        itemCleanUp = rootLayout.findViewById(R.id.menu_item_clean_up)
        itemSettings = rootLayout.findViewById(R.id.menu_item_settings)

        setupThemeAndContent()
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

        val bgColor = if (isDark) Color.parseColor("#1C1C1E") else Color.WHITE
        val textColor = if (isDark) Color.WHITE else Color.parseColor("#12172A")

        val cornerRadius = 26f * density
        cardLayout.background = GradientDrawable().apply {
            this.cornerRadius = cornerRadius
            setColor(bgColor)
        }
        cardLayout.clipToOutline = true

        val customTypeface = try {
            FontHelper.getTypeface(activity)
        } catch (e: Exception) {
            null
        }

        itemSort.setTextColor(textColor)
        if (customTypeface != null) itemSort.typeface = customTypeface
        itemSort.setOnClickListener {
            dismiss()
            onSortClicked()
        }

        itemCleanUp.setTextColor(textColor)
        if (customTypeface != null) itemCleanUp.typeface = customTypeface
        itemCleanUp.setOnClickListener {
            dismiss()
            onCleanUpClicked()
        }

        itemSettings.setTextColor(textColor)
        if (customTypeface != null) itemSettings.typeface = customTypeface
        itemSettings.setOnClickListener {
            dismiss()
            onSettingsClicked()
        }
    }

    fun show() {
        if (!anchorView.isAttachedToWindow || anchorView.windowToken == null) {
            return
        }

        val density = activity.resources.displayMetrics.density
        val screenWidth = activity.resources.displayMetrics.widthPixels
        val screenHeight = activity.resources.displayMetrics.heightPixels

        val location = IntArray(2)
        anchorView.getLocationInWindow(location)
        val anchorRight = location[0] + anchorView.width
        val anchorBottom = location[1] + anchorView.height

        val cardWidthPx = (210 * density).toInt()
        val cardParams = cardLayout.layoutParams ?: FrameLayout.LayoutParams(
            cardWidthPx,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        cardParams.width = cardWidthPx
        cardLayout.layoutParams = cardParams

        rootLayout.measure(
            View.MeasureSpec.makeMeasureSpec(screenWidth, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(screenHeight, View.MeasureSpec.AT_MOST)
        )

        val measuredWidth = rootLayout.measuredWidth.coerceAtLeast(cardWidthPx)
        val measuredHeight = rootLayout.measuredHeight

        val margin = (12 * density).toInt()
        val minX = margin
        val maxX = maxOf(minX, screenWidth - measuredWidth - margin)
        val targetX = anchorRight - measuredWidth
        val popupX = targetX.coerceIn(minX, maxX)
        val popupY = anchorBottom + (4 * density).toInt()

        cardLayout.pivotX = measuredWidth.toFloat()
        cardLayout.pivotY = 0f
        cardLayout.scaleX = 0.85f
        cardLayout.scaleY = 0.85f
        cardLayout.alpha = 0f

        try {
            showAtLocation(anchorView.rootView, Gravity.NO_GRAVITY, popupX, popupY)
        } catch (e: Exception) {
            try {
                showAsDropDown(anchorView, -(measuredWidth - anchorView.width), (4 * density).toInt(), Gravity.TOP or Gravity.START)
            } catch (_: Exception) {}
        }

        cardLayout.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(190L)
            .setInterpolator(DecelerateInterpolator(1.8f))
            .start()
    }
}
