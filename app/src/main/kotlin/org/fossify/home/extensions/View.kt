package org.fossify.home.extensions

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.RoundedCorner.POSITION_TOP_LEFT
import android.view.RoundedCorner.POSITION_TOP_RIGHT
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import org.fossify.commons.R
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.helpers.isSPlus

fun View.animateScale(
    from: Float,
    to: Float,
    duration: Long,
) = animate()
    .scaleX(to)
    .scaleY(to)
    .setDuration(duration)
    .setInterpolator(AccelerateDecelerateInterpolator())
    .withStartAction {
        scaleX = from
        scaleY = from
    }

fun View.setupDrawerBackground() {
    val baseColor = context.getProperBackgroundColor()
    val isDark = try {
        val uiModeDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        uiModeDark || ColorUtils.calculateLuminance(baseColor) < 0.5
    } catch (e: Exception) {
        false
    }

    // Translucent frosted acrylic scrim so the blurred wallpaper background shines through
    val frostedColor = if (isSPlus()) {
        if (isDark) {
            Color.argb(118, 16, 16, 20)
        } else {
            Color.argb(105, 245, 247, 252)
        }
    } else {
        if (isDark) {
            Color.argb(200, 20, 20, 23)
        } else {
            Color.argb(200, 248, 249, 252)
        }
    }

    val insets = rootWindowInsets
    if (isSPlus() && insets != null) {
        val topRightCorner = insets.getRoundedCorner(POSITION_TOP_RIGHT)?.radius ?: 0
        val topLeftCorner = insets.getRoundedCorner(POSITION_TOP_LEFT)?.radius ?: 0
        val radius = maxOf(topRightCorner, topLeftCorner, (24 * resources.displayMetrics.density).toInt()).toFloat()
        background = GradientDrawable().apply {
            cornerRadii = floatArrayOf(
                radius, radius,
                radius, radius,
                0f, 0f,
                0f, 0f
            )
            setColor(frostedColor)
        }
    } else {
        background = frostedColor.toDrawable()
    }
}