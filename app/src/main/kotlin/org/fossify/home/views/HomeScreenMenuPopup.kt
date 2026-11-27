package org.fossify.home.views

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.os.Build
import androidx.core.graphics.ColorUtils
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.realScreenSize
import org.fossify.home.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class HomeScreenMenuPopup(
    private val activity: Activity,
    private val anchorView: View,
    private val showSetAsDefault: Boolean,
    private val onWidgetsClicked: () -> Unit,
    private val onWallpapersClicked: () -> Unit,
    private val onSettingsClicked: () -> Unit,
    private val onSetAsDefaultClicked: () -> Unit
) : PopupWindow(activity) {

    private val rootLayout: View
    private val popupCard: LinearLayout
    private val caretTop: CaretView
    private val caretBottom: CaretView
    private val titleView: TextView
    private val infoButton: ImageView
    private val divider: View
    private val actionsContainer: LinearLayout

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
        val textColor = if (isDark) Color.WHITE else Color.BLACK
        val dividerColor = if (isDark) Color.parseColor("#2C2C2E") else Color.parseColor("#E5E7EB")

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

        titleView.setText(R.string.home_screen_settings)
        titleView.setTextColor(textColor)
        titleView.typeface = org.fossify.commons.helpers.FontHelper.getTypeface(activity)
        titleView.setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
        infoButton.visibility = View.GONE

        actionsContainer.removeAllViews()
        addAction(R.drawable.ic_popup_widgets, org.fossify.commons.R.string.widgets, textColor, onWidgetsClicked)
        addAction(R.drawable.ic_popup_wallpapers, org.fossify.commons.R.string.wallpapers, textColor, onWallpapersClicked)
        addAction(R.drawable.ic_popup_settings, R.string.launcher_settings, textColor, onSettingsClicked)
        if (showSetAsDefault) {
            addAction(R.drawable.ic_popup_default, org.fossify.commons.R.string.set_as_default, textColor, onSetAsDefaultClicked)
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
            dismiss()
            onClick()
        }
        actionsContainer.addView(actionView)
    }

    fun show() {
        val density = activity.resources.displayMetrics.density
        val realSize = activity.realScreenSize
        val screenWidth = realSize.x

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setIsLaidOutInScreen(true)
        }
        isClippingEnabled = false

        val location = IntArray(2)
        anchorView.getLocationOnScreen(location)
        val anchorCenterX = location[0].toFloat() + anchorView.width / 2f
        val anchorY = location[1].toFloat()

        val cardWidthDp = if (showSetAsDefault) 300f else 280f
        val cardWidthPx = min((cardWidthDp * density).roundToInt(), screenWidth - (24 * density).roundToInt())
        popupCard.layoutParams.width = cardWidthPx

        val rootPadLeft = rootLayout.paddingLeft
        val rootPadRight = rootLayout.paddingRight
        val rootPadTop = rootLayout.paddingTop
        val rootPadBottom = rootLayout.paddingBottom

        rootLayout.measure(
            View.MeasureSpec.makeMeasureSpec(cardWidthPx + rootPadLeft + rootPadRight, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )

        val measuredWidth = rootLayout.measuredWidth
        val measuredHeight = rootLayout.measuredHeight

        val edgeSpacing = (12 * density).roundToInt()
        val minPopupX = edgeSpacing - rootPadLeft
        val maxPopupX = max(minPopupX, screenWidth - edgeSpacing - measuredWidth + rootPadRight)
        val popupX = (anchorCenterX - measuredWidth / 2f).roundToInt().coerceIn(minPopupX, maxPopupX)

        val caretWidth = (16 * density).roundToInt()
        val caretHorizontalMargin = (20 * density).roundToInt()
        val maxCaretX = max(caretHorizontalMargin, cardWidthPx - caretHorizontalMargin - caretWidth)
        val caretX = (anchorCenterX - popupX - rootPadLeft - caretWidth / 2f).roundToInt()
            .coerceIn(caretHorizontalMargin, maxCaretX)

        val statusBarHeight = getStatusBarHeight()
        val gap = (6 * density).roundToInt()
        val visualHeight = measuredHeight - rootPadTop - rootPadBottom
        val spaceAbove = anchorY - (statusBarHeight + edgeSpacing) - gap

        val popupY: Int
        if (spaceAbove >= visualHeight) {
            popupY = (anchorY - gap - measuredHeight + rootPadBottom).roundToInt()
            caretTop.visibility = View.GONE
            caretBottom.visibility = View.VISIBLE
            (caretBottom.layoutParams as LinearLayout.LayoutParams).marginStart = caretX
            popupCard.pivotY = (measuredHeight - rootPadBottom).toFloat()
        } else {
            popupY = (anchorY + anchorView.height + gap - rootPadTop).roundToInt()
            caretTop.visibility = View.VISIBLE
            caretBottom.visibility = View.GONE
            (caretTop.layoutParams as LinearLayout.LayoutParams).marginStart = caretX
            popupCard.pivotY = rootPadTop.toFloat()
        }

        popupCard.pivotX = (caretX + caretWidth / 2f)
        popupCard.scaleX = 0.82f
        popupCard.scaleY = 0.82f
        popupCard.alpha = 0f

        showAtLocation(anchorView.rootView, Gravity.NO_GRAVITY, popupX, popupY)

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
