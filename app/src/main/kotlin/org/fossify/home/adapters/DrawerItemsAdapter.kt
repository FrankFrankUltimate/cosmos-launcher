package org.fossify.home.adapters

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.target.DrawableImageViewTarget
import com.bumptech.glide.request.transition.Transition
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getColoredDrawableWithColor
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.realScreenSize
import org.fossify.home.R
import org.fossify.home.activities.SimpleActivity
import org.fossify.home.databinding.ItemLauncherLabelBinding
import org.fossify.home.extensions.animateScale
import org.fossify.home.extensions.config
import org.fossify.home.helpers.DisplayProfileHelper
import org.fossify.home.interfaces.AllAppsListener
import org.fossify.home.models.CustomDrawerOrderStore
import org.fossify.home.models.DrawerItem
import kotlin.math.roundToInt

class DrawerItemsAdapter(
    val activity: SimpleActivity,
    val allAppsListener: AllAppsListener,
    val onItemClick: (DrawerItem) -> Unit
) : ListAdapter<DrawerItem, DrawerItemsAdapter.ViewHolder>(DrawerItemDiffCallback()) {

    private var textColor = activity.getProperTextColor()
    var iconPadding = 0
        private set
    private var iconBoxPx = 0

    var hiddenStableId: String? = null
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    var highlightedTargetStableId: String? = null
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    init {
        setHasStableIds(true)
        calculateIconWidth()
    }

    override fun getItemId(position: Int): Long {
        return getItem(position).stableId.hashCode().toLong()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemLauncherLabelBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding.root)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bindView(getItem(position))
    }

    override fun submitList(list: MutableList<DrawerItem>?) {
        calculateIconWidth()
        super.submitList(list)
    }

    fun submitDrawerList(list: List<DrawerItem>, commitCallback: (() -> Unit)? = null) {
        calculateIconWidth()
        super.submitList(list.toList(), commitCallback)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun refreshLayoutMetrics() {
        val prevBox = iconBoxPx
        val prevPadding = iconPadding
        calculateIconWidth()
        if (prevBox != iconBoxPx || prevPadding != iconPadding) {
            notifyDataSetChanged()
        }
    }

    private fun calculateIconWidth() {
        val metrics = DisplayProfileHelper.getDrawerIconMetrics(activity)
        iconBoxPx = metrics.iconBoxPx
        iconPadding = metrics.iconPaddingPx
    }

    private fun isDarkTheme(): Boolean {
        val uiModeDark =
            (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val bgLuminance = try {
            ColorUtils.calculateLuminance(activity.getProperBackgroundColor())
        } catch (_: Exception) {
            0.0
        }
        return uiModeDark || bgLuminance < 0.5
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateTextColor(newTextColor: Int) {
        if (newTextColor != textColor) {
            textColor = newTextColor
            notifyDataSetChanged()
        }
    }

    fun getItemAnchorRect(itemView: View): Rect {
        val binding = ItemLauncherLabelBinding.bind(itemView)
        val holderLocation = IntArray(2)
        itemView.getLocationOnScreen(holderLocation)
        val sX = if (itemView.scaleX != 0f) itemView.scaleX else 1f
        val sY = if (itemView.scaleY != 0f) itemView.scaleY else 1f
        val unscaledLeft = holderLocation[0] - (1f - sX) * itemView.width / 2f
        val unscaledTop = holderLocation[1] - (1f - sY) * itemView.height / 2f

        return Rect(
            (unscaledLeft + binding.launcherIcon.left + iconPadding).roundToInt(),
            (unscaledTop + binding.launcherIcon.top + iconPadding).roundToInt(),
            (unscaledLeft + binding.launcherIcon.right - iconPadding).roundToInt(),
            if (binding.launcherLabel.isVisible) {
                (unscaledTop + binding.launcherLabel.bottom).roundToInt()
            } else {
                (unscaledTop + binding.launcherIcon.bottom).roundToInt()
            }
        )
    }

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        @SuppressLint("ClickableViewAccessibility")
        fun bindView(item: DrawerItem): View {
            val binding = ItemLauncherLabelBinding.bind(itemView)
            val isHiddenDragSlot = item.stableId == hiddenStableId
            val isMergeTarget = item.stableId == highlightedTargetStableId && !isHiddenDragSlot

            itemView.tag = item.stableId
            itemView.visibility = if (isHiddenDragSlot) View.INVISIBLE else View.VISIBLE

            if (!allAppsListener.isBounceActiveForView(itemView)) {
                itemView.animate().cancel()
                val targetScale = if (isMergeTarget) 1.12f else 1f
                itemView.scaleX = targetScale
                itemView.scaleY = targetScale
                itemView.translationY = 0f
            }

            if (isMergeTarget) {
                val density = activity.resources.displayMetrics.density
                binding.launcherIcon.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 22f * density
                    setColor(Color.argb(95, 255, 255, 255))
                    setStroke((2.5f * density).toInt(), Color.argb(220, 255, 255, 255))
                }
            } else {
                binding.launcherIcon.background = null
            }

            val lp = binding.launcherIcon.layoutParams
            if (lp != null && iconBoxPx > 0 && (lp.width != iconBoxPx || lp.height != iconBoxPx)) {
                lp.width = iconBoxPx
                lp.height = iconBoxPx
                binding.launcherIcon.layoutParams = lp
            }

            val labelText = when (item) {
                is DrawerItem.App -> item.title
                is DrawerItem.Folder -> item.title.ifBlank { activity.getString(R.string.folder) }
            }
            binding.launcherLabel.text = labelText
            binding.launcherLabel.setTextColor(textColor)
            binding.launcherLabel.beVisibleIf(activity.config.showDrawerAppLabels)
            binding.launcherIcon.setPadding(iconPadding, iconPadding, iconPadding, 0)

            when (item) {
                is DrawerItem.App -> {
                    val launcher = item.launcher
                    if (launcher.drawable != null && binding.launcherIcon.tag == item.stableId) {
                        binding.launcherIcon.setImageDrawable(launcher.drawable)
                    } else {
                        Glide.with(activity).clear(binding.launcherIcon)
                        val placeholderDrawable = activity.resources.getColoredDrawableWithColor(
                            drawableId = R.drawable.placeholder_drawable,
                            color = launcher.thumbnailColor
                        )
                        Glide.with(activity)
                            .load(launcher.drawable)
                            .placeholder(placeholderDrawable)
                            .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                            .into(object : DrawableImageViewTarget(binding.launcherIcon) {
                                override fun onResourceReady(
                                    resource: Drawable,
                                    transition: Transition<in Drawable>?
                                ) {
                                    super.onResourceReady(resource, transition)
                                    binding.launcherIcon.tag = item.stableId
                                }
                            })
                    }
                }

                is DrawerItem.Folder -> {
                    Glide.with(activity).clear(binding.launcherIcon)
                    binding.launcherIcon.tag = null
                    val iconWidth = (iconBoxPx - iconPadding * 2).coerceAtLeast(64)
                    val folderDrawable = CustomDrawerOrderStore.createDrawerFolderDrawable(
                        context = activity,
                        apps = item.apps,
                        sizePx = iconWidth,
                        isDark = isDarkTheme()
                    )
                    binding.launcherIcon.setImageDrawable(folderDrawable)
                }
            }

            binding.launcherIcon.drawable?.alpha = LAUNCHER_ALPHA_NORMAL

            itemView.setOnClickListener { onItemClick(item) }
            itemView.setOnLongClickListener {
                val rect = getItemAnchorRect(itemView)
                when (item) {
                    is DrawerItem.App -> {
                        allAppsListener.onAppLauncherLongPressed(
                            x = rect.exactCenterX(),
                            y = rect.top.toFloat(),
                            appLauncher = item.launcher,
                            anchorRect = rect,
                            pressedView = itemView
                        )
                    }

                    is DrawerItem.Folder -> {
                        allAppsListener.onFolderLongPressed(
                            x = rect.exactCenterX(),
                            y = rect.top.toFloat(),
                            folder = item,
                            anchorRect = rect,
                            pressedView = itemView
                        )
                    }
                }
                true
            }

            itemView.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        binding.launcherIcon.drawable?.alpha = LAUNCHER_ALPHA_PRESSED
                        itemView.animateScale(
                            from = LAUNCHER_SCALE_NORMAL,
                            to = LAUNCHER_SCALE_PRESSED,
                            duration = LAUNCHER_SCALE_UP_DURATION
                        )
                    }

                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        binding.launcherIcon.drawable?.alpha = LAUNCHER_ALPHA_NORMAL
                        if (!allAppsListener.isBounceActiveForView(itemView) && !allAppsListener.isDraggingInDrawerActive()) {
                            itemView.animateScale(
                                from = LAUNCHER_SCALE_PRESSED,
                                to = LAUNCHER_SCALE_NORMAL,
                                duration = LAUNCHER_SCALE_DOWN_DURATION
                            )
                        }
                    }
                }
                false
            }

            return itemView
        }
    }

    companion object {
        private const val LAUNCHER_SCALE_NORMAL = 1f
        private const val LAUNCHER_SCALE_PRESSED = 1.15f
        private const val LAUNCHER_SCALE_UP_DURATION = 100L
        private const val LAUNCHER_SCALE_DOWN_DURATION = 50L
        private const val LAUNCHER_ALPHA_NORMAL = 255
        private const val LAUNCHER_ALPHA_PRESSED = 220
    }
}

private class DrawerItemDiffCallback : DiffUtil.ItemCallback<DrawerItem>() {
    override fun areItemsTheSame(oldItem: DrawerItem, newItem: DrawerItem): Boolean {
        return oldItem.stableId == newItem.stableId
    }

    override fun areContentsTheSame(oldItem: DrawerItem, newItem: DrawerItem): Boolean {
        return when {
            oldItem is DrawerItem.App && newItem is DrawerItem.App -> {
                oldItem.launcher.title == newItem.launcher.title &&
                    oldItem.launcher.order == newItem.launcher.order &&
                    oldItem.launcher.thumbnailColor == newItem.launcher.thumbnailColor &&
                    oldItem.launcher.drawable != null &&
                    newItem.launcher.drawable != null
            }

            oldItem is DrawerItem.Folder && newItem is DrawerItem.Folder -> {
                oldItem.title == newItem.title &&
                    oldItem.apps.size == newItem.apps.size &&
                    oldItem.apps.map { it.getLauncherIdentifier() } == newItem.apps.map { it.getLauncherIdentifier() }
            }

            else -> false
        }
    }
}
