package org.fossify.home.fragments

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat.Type
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.performHapticFeedback
import org.fossify.commons.extensions.realScreenSize
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.showKeyboard
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.value
import org.fossify.commons.views.MyGridLayoutManager
import org.fossify.home.R
import org.fossify.home.activities.MainActivity
import org.fossify.home.activities.SettingsActivity
import org.fossify.home.adapters.AllAppsPagerAdapter
import org.fossify.home.adapters.LaunchersAdapter
import org.fossify.home.databinding.AllAppsFragmentBinding
import org.fossify.home.databinding.DialogRenameItemBinding
import org.fossify.home.extensions.config
import org.fossify.home.extensions.getDrawableForPackageName
import org.fossify.home.extensions.launchApp
import org.fossify.home.extensions.setupDrawerBackground
import org.fossify.home.helpers.DeviceTier
import org.fossify.home.helpers.DisplayProfileHelper
import org.fossify.home.helpers.ITEM_TYPE_FOLDER
import org.fossify.home.helpers.ITEM_TYPE_ICON
import org.fossify.home.helpers.REQUEST_SPEECH_RECOGNIZE
import org.fossify.home.interfaces.AllAppsListener
import org.fossify.home.models.AppLauncher
import org.fossify.home.models.CustomDrawerOrderStore
import org.fossify.home.models.DrawerItem
import org.fossify.home.models.HomeScreenGridItem
import org.fossify.home.views.AllAppsOverflowMenuPopup
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class AllAppsFragment(
    context: Context,
    attributeSet: AttributeSet
) : MyFragment<AllAppsFragmentBinding>(context, attributeSet), AllAppsListener {

    private var touchDownX = 0f
    private var downRawX = 0f
    private var downRawY = 0f
    var touchDownY = -1
    var ignoreTouches = false

    private var launchers = emptyList<AppLauncher>()
    private var customPages = mutableListOf<MutableList<DrawerItem>>()
    private var pagerAdapter: AllAppsPagerAdapter? = null
    private var searchAdapter: LaunchersAdapter? = null
    private var folderAdapter: LaunchersAdapter? = null

    private var activeBounceView: View? = null
    private var bouncePopAnimator: Animator? = null
    private var bounceLoopAnimator: ObjectAnimator? = null

    private var currentSortOrder = SORT_ALPHABETICAL

    // Long-press & Drawer Drag State
    private var longPressedDrawerItem: DrawerItem? = null
    private var longPressedFromOpenFolder: DrawerItem.Folder? = null
    private var longPressedMenuFolder: DrawerItem.Folder? = null
    private var isDraggingInDrawer = false
    private var isForwardedToHome = false
    private var draggedDrawerItem: DrawerItem? = null
    private var draggedPageIndex = 0
    private var highlightedTargetStableId: String? = null
    private var lastSwapAt = 0L
    private var pendingPageFlipDir = 0
    private var pendingPageFlipAt = 0L
    private var hoveredHomeZone = HOME_ZONE_NONE
    private var homeZoneEnteredAt = 0L
    private var topInsetPx = 0
    private var bottomInsetPx = 0

    // Open Folder Overlay State
    private var currentlyOpenFolder: DrawerItem.Folder? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val dragHoldRunnable = object : Runnable {
        override fun run() {
            if (!isDraggingInDrawer) return
            val now = SystemClock.uptimeMillis()
            if (hoveredHomeZone != HOME_ZONE_NONE && homeZoneEnteredAt > 0L && now - homeZoneEnteredAt >= HOME_REDIRECT_HOLD_MS) {
                triggerHomeScreenRedirectFromZone()
                return
            }
            if (pendingPageFlipDir != 0 && pendingPageFlipAt > 0L && now - pendingPageFlipAt >= EDGE_PAGE_FLIP_HOLD_MS) {
                performEdgePageFlip(pendingPageFlipDir)
                pendingPageFlipAt = now + 260L
            }
            mainHandler.postDelayed(this, 40L)
        }
    }

    private var lastDragRawX = 0f
    private var lastDragRawY = 0f

    companion object {
        const val SORT_ALPHABETICAL = 0
        const val SORT_REVERSE_ALPHABETICAL = 1
        const val SORT_MOST_USED = 2
        const val SORT_CUSTOM_ORDER = 3

        private const val HOME_ZONE_NONE = 0
        private const val HOME_ZONE_TOP = 1
        private const val HOME_ZONE_BOTTOM = 2

        private const val HOME_REDIRECT_HOLD_MS = 160L
        private const val EDGE_PAGE_FLIP_HOLD_MS = 460L
        private const val REORDER_SWAP_COOLDOWN_MS = 110L
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun setupFragment(activity: MainActivity) {
        this.activity = activity
        this.binding = AllAppsFragmentBinding.bind(this)
        currentSortOrder = context.config.drawerSortOrder

        setupSearchPillTheme()
        setupSearchPillWindowInsets()
        setupDropHomeZones()
        setupFolderOverlay()
        setupTopOverflowMenu()
        setupSearchPillListeners()
        setupViewPager()
        updateResponsiveLayout()

        binding.allAppsGrid.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                touchDownY = -1
            }
            return@setOnTouchListener false
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setupDrawerBackground()
    }

    private fun setupSearchPillWindowInsets() {
        val searchPill = binding.searchPillCard
        val initialLayoutParams = searchPill.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val baseBottomMargin = initialLayoutParams.bottomMargin

        ViewCompat.setOnApplyWindowInsetsListener(searchPill) { view, insets ->
            val systemBars = insets.getInsets(Type.systemBars() or Type.displayCutout())
            val gestures = insets.getInsets(Type.systemGestures())
            val navigationBars = insets.getInsetsIgnoringVisibility(Type.navigationBars())
            val bottomInset = max(systemBars.bottom, max(gestures.bottom, navigationBars.bottom))
            topInsetPx = systemBars.top
            bottomInsetPx = bottomInset

            val layoutParams = view.layoutParams as? ViewGroup.MarginLayoutParams
            if (layoutParams != null) {
                val bottomMargin = baseBottomMargin + bottomInset
                if (layoutParams.bottomMargin != bottomMargin) {
                    layoutParams.bottomMargin = bottomMargin
                    view.layoutParams = layoutParams
                }
            }

            updateDropHomeZonesInsets()
            insets
        }

        ViewCompat.requestApplyInsets(searchPill)
    }

    private fun setupDropHomeZones() {
        updateDropHomeZonesInsets()
        val darkIconColor = Color.parseColor("#111827")
        binding.drawerDropHomeTopIcon.setColorFilter(darkIconColor)
        binding.drawerDropHomeBottomIcon.setColorFilter(darkIconColor)
        applyHomeZoneBackground(binding.drawerDropHomeTop, isTop = true, isHovered = false)
        applyHomeZoneBackground(binding.drawerDropHomeBottom, isTop = false, isHovered = false)
    }

    private fun updateDropHomeZonesInsets() {
        val density = resources.displayMetrics.density
        val isLandscape = DisplayProfileHelper.isLandscape(context)
        val baseTopHeightDp = if (isLandscape) 54f else 72f
        val baseBottomHeightDp = if (isLandscape) 58f else 76f
        clipToPadding = false
        val effectiveTopInset = max(topInsetPx, paddingTop)
        binding.drawerDropHomeTop.setPadding(0, effectiveTopInset, 0, 0)
        val topParams = binding.drawerDropHomeTop.layoutParams as? LayoutParams
        if (topParams != null) {
            val targetHeight = (baseTopHeightDp * density).toInt() + effectiveTopInset
            if (topParams.topMargin != -effectiveTopInset || topParams.height != targetHeight) {
                topParams.topMargin = -effectiveTopInset
                topParams.height = targetHeight
                binding.drawerDropHomeTop.layoutParams = topParams
            }
        }

        val bottomZoneHeight = (baseBottomHeightDp * density).toInt() + bottomInsetPx
        binding.drawerDropHomeBottom.setPadding(0, 0, 0, bottomInsetPx)
        if (binding.drawerDropHomeBottom.layoutParams.height != bottomZoneHeight) {
            binding.drawerDropHomeBottom.layoutParams = binding.drawerDropHomeBottom.layoutParams.apply {
                height = bottomZoneHeight
            }
        }
    }

    private fun applyHomeZoneBackground(view: View, isTop: Boolean, isHovered: Boolean) {
        val density = resources.displayMetrics.density
        val radius = 24f * density
        val radii = if (isTop) {
            floatArrayOf(0f, 0f, 0f, 0f, radius, radius, radius, radius)
        } else {
            floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
        }

        // Translucent white shading, brightening clearly on hover
        val fillColor = if (isHovered) Color.argb(198, 255, 255, 255) else Color.argb(115, 255, 255, 255)
        val strokeColor = if (isHovered) Color.argb(245, 255, 255, 255) else Color.argb(150, 255, 255, 255)

        view.background = GradientDrawable().apply {
            cornerRadii = radii
            setColor(fillColor)
            setStroke((1.5f * density).toInt(), strokeColor)
        }
    }

    private fun isDarkTheme(): Boolean {
        val uiModeDark =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val bgLuminance = try {
            ColorUtils.calculateLuminance(context.getProperBackgroundColor())
        } catch (_: Exception) {
            0.0
        }
        return uiModeDark || bgLuminance < 0.5
    }

    private fun setupSearchPillTheme() {
        val isDark = isDarkTheme()
        val pillBgColor = if (isDark) Color.parseColor("#262628") else Color.WHITE
        val textColor = if (isDark) Color.WHITE else Color.parseColor("#141724")
        val hintColor = if (isDark) Color.parseColor("#8E8E93") else Color.parseColor("#80848F")
        val iconColor = if (isDark) Color.WHITE else Color.parseColor("#1B2238")
        val micColor = if (isDark) Color.parseColor("#A0A4B0") else Color.parseColor("#5A6275")

        binding.searchPillCard.setCardBackgroundColor(pillBgColor)
        binding.searchPillInput.setTextColor(textColor)
        binding.searchPillInput.setHintTextColor(hintColor)
        binding.searchPillIcon.setColorFilter(iconColor)
        binding.searchPillClear.setColorFilter(hintColor)
        binding.searchPillMic.setColorFilter(micColor)
        binding.allAppsOverflowMenu.setColorFilter(textColor)

        updateFolderCardTheme()
    }

    private fun updateFolderCardTheme() {
        val isDark = isDarkTheme()
        val cardBg = if (isDark) Color.parseColor("#242428") else Color.parseColor("#F5FFFFFF")
        val textColor = if (isDark) Color.WHITE else Color.parseColor("#141724")
        val hintColor = if (isDark) Color.parseColor("#8E8E93") else Color.parseColor("#80848F")
        binding.drawerFolderCard.setCardBackgroundColor(cardBg)
        binding.drawerFolderTitle.setTextColor(textColor)
        binding.drawerFolderTitle.setHintTextColor(hintColor)
        folderAdapter?.updateTextColor(textColor)
    }

    private fun setupFolderOverlay() {
        val act = activity ?: return
        val folderCols = DisplayProfileHelper.getFolderColumnCount(context)
        binding.drawerFolderGrid.layoutManager = MyGridLayoutManager(act, folderCols)
        binding.drawerFolderGrid.itemAnimator = null

        folderAdapter = LaunchersAdapter(act, this) { clicked ->
            val launcher = clicked as? AppLauncher ?: return@LaunchersAdapter
            closeFolderOverlay(saveTitle = true)
            act.launchApp(launcher.packageName, launcher.activityName)
            if (act.config.closeAppDrawer) {
                act.closeAppDrawer(delayed = true)
            }
            ignoreTouches = false
            touchDownY = -1
        }
        binding.drawerFolderGrid.adapter = folderAdapter

        binding.drawerFolderOverlay.setOnClickListener {
            closeFolderOverlay(saveTitle = true)
        }
        binding.drawerFolderCard.setOnClickListener {
            // Consume clicks inside the folder card
        }

        binding.drawerFolderTitle.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveOpenFolderTitle()
                binding.drawerFolderTitle.clearFocus()
                activity?.hideKeyboard()
                true
            } else {
                false
            }
        }
    }

    private fun openFolderOverlay(folder: DrawerItem.Folder, focusTitle: Boolean = false) {
        currentlyOpenFolder = folder
        updateFolderCardTheme()
        binding.drawerFolderTitle.setText(folder.title)
        folderAdapter?.submitList(folder.apps.toMutableList())

        binding.drawerFolderOverlay.alpha = 0f
        binding.drawerFolderOverlay.beVisible()
        binding.drawerFolderCard.scaleX = 0.88f
        binding.drawerFolderCard.scaleY = 0.88f

        binding.drawerFolderOverlay.animate()
            .alpha(1f)
            .setDuration(170L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        binding.drawerFolderCard.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(190L)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()

        if (focusTitle) {
            binding.drawerFolderTitle.post {
                binding.drawerFolderTitle.requestFocus()
                binding.drawerFolderTitle.selectAll()
                activity?.showKeyboard(binding.drawerFolderTitle)
            }
        }
    }

    fun closeFolderOverlay(saveTitle: Boolean = true, immediate: Boolean = false) {
        if (!binding.drawerFolderOverlay.isShown && currentlyOpenFolder == null) return
        if (saveTitle) {
            saveOpenFolderTitle()
        }
        activity?.hideKeyboard()
        binding.drawerFolderTitle.clearFocus()
        currentlyOpenFolder = null

        if (immediate) {
            binding.drawerFolderOverlay.animate().cancel()
            binding.drawerFolderCard.animate().cancel()
            binding.drawerFolderOverlay.beGone()
        } else {
            binding.drawerFolderCard.animate()
                .scaleX(0.9f)
                .scaleY(0.9f)
                .setDuration(130L)
                .start()
            binding.drawerFolderOverlay.animate()
                .alpha(0f)
                .setDuration(130L)
                .withEndAction {
                    binding.drawerFolderOverlay.beGone()
                }
                .start()
        }
    }

    private fun saveOpenFolderTitle() {
        val folder = currentlyOpenFolder ?: return
        val newTitle = binding.drawerFolderTitle.text?.toString()?.trim() ?: ""
        if (folder.title != newTitle) {
            folder.title = newTitle
            saveCustomOrderPages()
            refreshPagerFromCurrentData(keepCurrentPage = true)
        }
    }

    private fun setupTopOverflowMenu() {
        binding.allAppsOverflowMenu.setOnClickListener { anchor ->
            val act = activity ?: return@setOnClickListener
            try {
                AllAppsOverflowMenuPopup(
                    activity = act,
                    anchorView = anchor,
                    onSortClicked = { showSortDialog() },
                    onCleanUpClicked = { cleanUpPages() },
                    onSettingsClicked = {
                        try {
                            act.startActivity(Intent(act, SettingsActivity::class.java))
                        } catch (e: Exception) {
                            act.showErrorToast(e)
                        }
                    }
                ).show()
            } catch (e: Exception) {
                act.showErrorToast(e)
            }
        }
    }

    private fun showSortDialog() {
        val act = activity ?: return
        val sortOptions = arrayOf(
            context.getString(R.string.sort_alphabetical),
            context.getString(R.string.sort_reverse_alphabetical),
            context.getString(R.string.sort_most_used),
            context.getString(R.string.sort_custom_order)
        )

        try {
            act.getAlertDialogBuilder()
                .setTitle(R.string.sort_by)
                .setSingleChoiceItems(sortOptions, currentSortOrder.coerceIn(0, sortOptions.lastIndex)) { dialog, which ->
                    currentSortOrder = which
                    context.config.drawerSortOrder = which
                    if (which == SORT_CUSTOM_ORDER && context.config.drawerCustomOrder.isBlank()) {
                        initializeCustomPagesFromLaunchers()
                        saveCustomOrderPages()
                    }
                    sortAndRefreshLaunchers()
                    dialog.dismiss()
                }
                .setNegativeButton(org.fossify.commons.R.string.cancel, null)
                .create()
                .show()
        } catch (e: Exception) {
            act.showErrorToast(e)
        }
    }

    private fun getPageSize(): Int =
        pagerAdapter?.pageSize ?: (DisplayProfileHelper.getDrawerRowCount(context) * context.config.drawerColumnCount).coerceAtLeast(1)

    private fun initializeCustomPagesFromLaunchers() {
        val pageSize = getPageSize()
        val ordered = launchers.sortedWith(
            compareBy<AppLauncher> { it.title.normalizeString().lowercase(Locale.ROOT) }
                .thenBy { it.packageName }
        )
        customPages = if (ordered.isEmpty()) {
            mutableListOf(mutableListOf())
        } else {
            ordered.map { DrawerItem.App(it) as DrawerItem }.chunked(pageSize).map { it.toMutableList() }.toMutableList()
        }
    }

    private fun reconcileCustomPagesWithLaunchers() {
        val pageSize = getPageSize()
        val sortedFallback = launchers.sortedWith(
            compareBy<AppLauncher> { it.title.normalizeString().lowercase(Locale.ROOT) }
                .thenBy { it.packageName }
        )
        customPages = CustomDrawerOrderStore.deserializeAndReconcile(
            jsonStr = context.config.drawerCustomOrder,
            allLaunchers = launchers,
            pageSize = pageSize,
            fallbackOrderedLaunchers = sortedFallback
        )
        saveCustomOrderPages()
    }

    private fun saveCustomOrderPages() {
        if (currentSortOrder == SORT_CUSTOM_ORDER) {
            context.config.drawerCustomOrder = CustomDrawerOrderStore.serializePages(customPages)
        }
    }

    private fun sortAndRefreshLaunchers() {
        if (currentSortOrder == SORT_CUSTOM_ORDER) {
            reconcileCustomPagesWithLaunchers()
            refreshPagerFromCurrentData(keepCurrentPage = true)
            submitSearchList()
            return
        }

        launchers = when (currentSortOrder) {
            SORT_REVERSE_ALPHABETICAL -> launchers.sortedWith(
                compareByDescending<AppLauncher> { it.title.normalizeString().lowercase(Locale.ROOT) }
                    .thenBy { it.packageName }
            )
            SORT_MOST_USED -> launchers.sortedWith(
                compareByDescending<AppLauncher> { it.order }
                    .thenBy { it.title.normalizeString().lowercase(Locale.ROOT) }
            )
            else -> launchers.sortedWith(
                compareBy<AppLauncher> { it.title.normalizeString().lowercase(Locale.ROOT) }
                    .thenBy { it.packageName }
            )
        }

        refreshPagerFromCurrentData(keepCurrentPage = false)
        submitSearchList()
    }

    private fun refreshPagerFromCurrentData(keepCurrentPage: Boolean) {
        val adapter = pagerAdapter ?: return
        val prevPage = binding.allAppsViewPager.currentItem
        val pagesToShow: List<List<DrawerItem>> = if (currentSortOrder == SORT_CUSTOM_ORDER) {
            if (customPages.isEmpty()) listOf(emptyList()) else customPages.map { it.toList() }
        } else {
            val flat = launchers.map { DrawerItem.App(it) as DrawerItem }
            if (flat.isEmpty()) listOf(emptyList()) else flat.chunked(adapter.pageSize)
        }
        adapter.pages = pagesToShow
        val targetPage = if (keepCurrentPage) prevPage.coerceIn(0, (pagesToShow.size - 1).coerceAtLeast(0)) else 0
        if (binding.allAppsViewPager.currentItem != targetPage) {
            binding.allAppsViewPager.setCurrentItem(targetPage, false)
        }
        updatePageIndicators(binding.allAppsViewPager.currentItem)
    }

    private fun cleanUpPages() {
        if (currentSortOrder == SORT_CUSTOM_ORDER) {
            customPages = CustomDrawerOrderStore.compactPages(customPages, getPageSize())
            saveCustomOrderPages()
            refreshPagerFromCurrentData(keepCurrentPage = false)
        } else {
            sortAndRefreshLaunchers()
        }
        binding.allAppsViewPager.setCurrentItem(0, true)
        activity?.toast(R.string.pages_cleaned_up)
    }

    private fun setupSearchPillListeners() {
        binding.searchPillInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim() ?: ""
                binding.searchPillClear.beVisibleIf(query.isNotEmpty())
                if (query.isNotEmpty()) {
                    closeFolderOverlay(saveTitle = true, immediate = true)
                    binding.allAppsViewPager.beGone()
                    binding.allAppsPageIndicator.beGone()
                    binding.allAppsGrid.beVisible()
                } else {
                    binding.allAppsViewPager.beVisible()
                    binding.allAppsPageIndicator.beVisible()
                    binding.allAppsGrid.beGone()
                    binding.noResultsPlaceholder.beGone()
                }
                submitSearchList()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.searchPillClear.setOnClickListener {
            binding.searchPillInput.text?.clear()
            activity?.hideKeyboard()
        }

        binding.searchPillMic.setOnClickListener {
            startVoiceSearch()
        }

        binding.searchPillInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO) {
                if (searchAdapter?.launchFirstApp() == true) {
                    activity?.hideKeyboard()
                    return@setOnEditorActionListener true
                }
            }
            false
        }
    }

    fun setSearchQuery(query: String) {
        binding.searchPillInput.setText(query)
        binding.searchPillInput.setSelection(query.length)
    }

    private fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.search))
        }
        try {
            activity?.startActivityForResult(intent, REQUEST_SPEECH_RECOGNIZE)
        } catch (_: ActivityNotFoundException) {
            activity?.toast(org.fossify.commons.R.string.no_app_found)
        } catch (e: Exception) {
            activity?.showErrorToast(e)
        }
    }

    private fun setupViewPager() {
        val act = activity ?: return
        pagerAdapter = AllAppsPagerAdapter(act, this) { item ->
            when (item) {
                is DrawerItem.App -> {
                    val launcher = item.launcher
                    act.launchApp(launcher.packageName, launcher.activityName)
                    if (act.config.closeAppDrawer) {
                        act.closeAppDrawer(delayed = true)
                    }
                    ignoreTouches = false
                    touchDownY = -1
                }

                is DrawerItem.Folder -> {
                    openFolderOverlay(item)
                }
            }
        }
        binding.allAppsViewPager.adapter = pagerAdapter

        binding.allAppsViewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                updatePageIndicators(position)
            }
        })
    }

    private fun updatePageIndicators(currentPosition: Int) {
        val pageCount = pagerAdapter?.itemCount ?: 0
        binding.allAppsPageIndicator.removeAllViews()

        if (pageCount <= 1) {
            binding.allAppsPageIndicator.beGone()
            return
        }

        binding.allAppsPageIndicator.beVisible()
        val density = resources.displayMetrics.density
        val isDark = isDarkTheme()
        val activeColor = if (isDark) Color.WHITE else context.getProperPrimaryColor()
        val inactiveColor = if (isDark) Color.parseColor("#48FFFFFF") else Color.parseColor("#4D1A1D2E")

        for (i in 0 until pageCount) {
            val dot = View(context).apply {
                val isSelected = i == currentPosition
                val dotWidth = if (isSelected) (18 * density).toInt() else (7 * density).toInt()
                val dotHeight = (7 * density).toInt()
                val params = LinearLayout.LayoutParams(dotWidth, dotHeight).apply {
                    marginStart = (4 * density).toInt()
                    marginEnd = (4 * density).toInt()
                }
                layoutParams = params

                background = GradientDrawable().apply {
                    cornerRadius = 4f * density
                    setColor(if (isSelected) activeColor else inactiveColor)
                }

                setOnClickListener {
                    binding.allAppsViewPager.setCurrentItem(i, true)
                }
            }
            binding.allAppsPageIndicator.addView(dot)
        }
    }

    private fun updateResponsiveLayout(): Boolean {
        val density = resources.displayMetrics.density
        val dm = resources.displayMetrics
        val screenWidth = context.realScreenSize.x.coerceAtLeast(dm.widthPixels).coerceAtLeast(1)
        val tier = DisplayProfileHelper.detectDeviceTier(context)
        val isTablet = tier != DeviceTier.PHONE

        val pillLp = binding.searchPillCard.layoutParams as? LayoutParams
        if (pillLp != null) {
            val defaultMarginH = (24f * density).toInt()
            val maxPillWidth = (540f * density).toInt()
            val targetWidth = if (isTablet || screenWidth > maxPillWidth + defaultMarginH * 2) {
                min(screenWidth - defaultMarginH * 2, maxPillWidth)
            } else {
                ViewGroup.LayoutParams.MATCH_PARENT
            }
            pillLp.addRule(CENTER_HORIZONTAL)
            if (pillLp.width != targetWidth) {
                pillLp.width = targetWidth
                binding.searchPillCard.layoutParams = pillLp
            }
        }

        val folderCardLp = binding.drawerFolderCard.layoutParams
        if (folderCardLp != null) {
            val targetFolderWidth = if (isTablet) {
                min((screenWidth * 0.85f).toInt(), (440f * density).toInt())
            } else {
                min(
                    (screenWidth - (40f * density).toInt()).coerceAtLeast((240f * density).toInt()),
                    (320f * density).toInt()
                )
            }
            if (folderCardLp.width != targetFolderWidth) {
                folderCardLp.width = targetFolderWidth
                binding.drawerFolderCard.layoutParams = folderCardLp
            }
        }

        val folderCols = DisplayProfileHelper.getFolderColumnCount(context)
        val folderLm = binding.drawerFolderGrid.layoutManager as? MyGridLayoutManager
        if (folderLm != null && folderLm.spanCount != folderCols) {
            folderLm.spanCount = folderCols
        }
        folderAdapter?.refreshLayoutMetrics()

        val pagerHorizPad = when (tier) {
            DeviceTier.PHONE -> 0
            DeviceTier.TABLET_8_INCH -> (20f * density).toInt()
            DeviceTier.TABLET_11_INCH -> (32f * density).toInt()
        }
        if (binding.allAppsViewPager.paddingLeft != pagerHorizPad || binding.allAppsViewPager.paddingRight != pagerHorizPad) {
            binding.allAppsViewPager.setPadding(pagerHorizPad, 0, pagerHorizPad, 0)
        }
        if (binding.allAppsGrid.paddingLeft != pagerHorizPad || binding.allAppsGrid.paddingRight != pagerHorizPad) {
            binding.allAppsGrid.setPadding(
                pagerHorizPad,
                binding.allAppsGrid.paddingTop,
                pagerHorizPad,
                binding.allAppsGrid.paddingBottom
            )
        }

        updateDropHomeZonesInsets()

        val currentColumns = context.config.drawerColumnCount
        val currentRows = DisplayProfileHelper.getDrawerRowCount(context)
        var gridSpecChanged = false
        pagerAdapter?.let { adapter ->
            if (adapter.columnCount != currentColumns || adapter.rowsCount != currentRows) {
                adapter.columnCount = currentColumns
                adapter.rowsCount = currentRows
                gridSpecChanged = true
            }
        }

        val gridLayoutManager = binding.allAppsGrid.layoutManager as? MyGridLayoutManager
        if (gridLayoutManager != null && gridLayoutManager.spanCount != currentColumns) {
            gridLayoutManager.spanCount = currentColumns
        }
        searchAdapter?.refreshLayoutMetrics()
        return gridSpecChanged
    }

    @SuppressLint("NotifyDataSetChanged")
    fun onResume() {
        setupSearchPillTheme()
        currentSortOrder = context.config.drawerSortOrder
        val layoutChanged = updateResponsiveLayout()
        if (layoutChanged) {
            if (currentSortOrder == SORT_CUSTOM_ORDER && launchers.isNotEmpty()) {
                reconcileCustomPagesWithLaunchers()
            }
            refreshPagerFromCurrentData(keepCurrentPage = true)
        }
    }

    fun onConfigurationChanged() {
        val layoutChanged = updateResponsiveLayout()
        if (layoutChanged && currentSortOrder == SORT_CUSTOM_ORDER && launchers.isNotEmpty()) {
            reconcileCustomPagesWithLaunchers()
        }
        setupViews()
        refreshPagerFromCurrentData(keepCurrentPage = true)
    }

    override fun onInterceptTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) {
            return super.onInterceptTouchEvent(event)
        }

        var shouldIntercept = false
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.coerceAtLeast(8)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = event.x
                touchDownY = event.y.toInt()
                downRawX = event.rawX
                downRawY = event.rawY
                longPressedDrawerItem = null
                longPressedFromOpenFolder = null
                isDraggingInDrawer = false
                isForwardedToHome = false
            }

            MotionEvent.ACTION_MOVE -> {
                if (ignoreTouches) {
                    val movedDist = hypot(event.rawX - downRawX, event.rawY - downRawY)
                    val queryEmpty = (binding.searchPillInput.text?.toString()?.trim() ?: "").isEmpty()
                    val longItem = longPressedDrawerItem
                    if (movedDist > touchSlop) {
                        if (currentSortOrder == SORT_CUSTOM_ORDER && queryEmpty && longItem != null) {
                            touchDownY = -1
                            startDrawerDrag(longItem, event.rawX, event.rawY)
                            return true
                        } else if (abs(event.x - touchDownX) > 5 || abs(event.y - touchDownY) > 5) {
                            touchDownY = -1
                            return true
                        }
                    }
                }

                if (touchDownY != -1 && currentlyOpenFolder == null) {
                    val dy = event.y - touchDownY
                    val dx = event.x - touchDownX

                    // Pull down gesture: vertical pull downwards exceeds horizontal movement
                    if (dy > 25 && abs(dy) > abs(dx) * 1.3f) {
                        if (binding.searchPillInput.hasFocus()) {
                            activity?.hideKeyboard()
                        }
                        activity?.startHandlingTouches(touchDownY)
                        touchDownY = -1
                        shouldIntercept = true
                    }
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                touchDownY = -1
                if (!isDraggingInDrawer && !isForwardedToHome) {
                    longPressedDrawerItem = null
                    longPressedFromOpenFolder = null
                }
            }
        }

        return shouldIntercept
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) return super.onTouchEvent(event)

        if (isForwardedToHome) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    activity?.draggedFromDrawerMoved(event.rawX, event.rawY)
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    activity?.draggedFromDrawerStopped()
                    isForwardedToHome = false
                    ignoreTouches = false
                    touchDownY = -1
                    longPressedDrawerItem = null
                    longPressedFromOpenFolder = null
                }
            }
            return true
        }

        if (isDraggingInDrawer) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    handleDrawerDragMove(event.rawX, event.rawY)
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    finishDrawerDrag(
                        canceled = event.actionMasked == MotionEvent.ACTION_CANCEL,
                        rawX = event.rawX,
                        rawY = event.rawY
                    )
                }
            }
            return true
        }

        return super.onTouchEvent(event)
    }

    private fun startDrawerDrag(item: DrawerItem, rawX: Float, rawY: Float) {
        stopMenuIconBounce()
        activity?.dismissOpenPopupMenu()

        // If dragged from inside an open drawer folder, pop it out of the folder onto the current page
        val sourceFolder = longPressedFromOpenFolder
        if (sourceFolder != null && item is DrawerItem.App) {
            closeFolderOverlay(saveTitle = true, immediate = true)
            removeAppFromFolderIntoPage(sourceFolder, item.launcher, binding.allAppsViewPager.currentItem)
            longPressedFromOpenFolder = null
        }

        isDraggingInDrawer = true
        isForwardedToHome = false
        draggedDrawerItem = item
        draggedPageIndex = findPageIndexForItem(item.stableId).let {
            if (it >= 0) it else binding.allAppsViewPager.currentItem.coerceIn(0, (customPages.size - 1).coerceAtLeast(0))
        }
        highlightedTargetStableId = null
        hoveredHomeZone = HOME_ZONE_NONE
        homeZoneEnteredAt = 0L
        pendingPageFlipDir = 0
        pendingPageFlipAt = 0L
        lastDragRawX = rawX
        lastDragRawY = rawY

        binding.allAppsViewPager.isUserInputEnabled = false
        pagerAdapter?.hiddenStableId = item.stableId
        pagerAdapter?.highlightedTargetStableId = null

        val ghostDrawable = when (item) {
            is DrawerItem.App -> item.launcher.drawable ?: context.getDrawableForPackageName(item.launcher.packageName)
            is DrawerItem.Folder -> CustomDrawerOrderStore.createDrawerFolderDrawable(
                context = context,
                apps = item.apps,
                sizePx = (64 * resources.displayMetrics.density).toInt(),
                isDark = isDarkTheme()
            )
        }
        binding.drawerDragGhost.setImageDrawable(ghostDrawable)
        binding.drawerDragGhost.scaleX = 1.12f
        binding.drawerDragGhost.scaleY = 1.12f
        binding.drawerDragGhost.alpha = 0.96f
        binding.drawerDragGhost.beVisible()
        updateGhostPosition(rawX, rawY)

        if (item is DrawerItem.App) {
            showHomeDropZones()
        }

        performHapticFeedback()
        mainHandler.removeCallbacks(dragHoldRunnable)
        mainHandler.postDelayed(dragHoldRunnable, 40L)
    }

    private fun showHomeDropZones() {
        applyHomeZoneBackground(binding.drawerDropHomeTop, isTop = true, isHovered = false)
        applyHomeZoneBackground(binding.drawerDropHomeBottom, isTop = false, isHovered = false)

        listOf(binding.drawerDropHomeTop, binding.drawerDropHomeBottom).forEach { zone ->
            zone.animate().cancel()
            zone.alpha = 0f
            zone.beVisible()
            zone.animate().alpha(1f).setDuration(180L).start()
        }
    }

    private fun hideHomeDropZones() {
        listOf(binding.drawerDropHomeTop, binding.drawerDropHomeBottom).forEach { zone ->
            zone.animate().cancel()
            zone.animate()
                .alpha(0f)
                .setDuration(140L)
                .withEndAction { zone.beGone() }
                .start()
        }
    }

    private fun updateGhostPosition(rawX: Float, rawY: Float) {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val ghostW = if (binding.drawerDragGhost.width > 0) binding.drawerDragGhost.width else (64 * resources.displayMetrics.density).toInt()
        val ghostH = if (binding.drawerDragGhost.height > 0) binding.drawerDragGhost.height else (64 * resources.displayMetrics.density).toInt()
        binding.drawerDragGhost.translationX = rawX - loc[0] - ghostW / 2f
        binding.drawerDragGhost.translationY = rawY - loc[1] - ghostH * 0.62f
    }

    private fun getTopHomeZoneBottomScreenY(): Float {
        val topView = binding.drawerDropHomeTop
        val loc = IntArray(2)
        topView.getLocationOnScreen(loc)
        return if (topView.height > 0) {
            (loc[1] + topView.height).toFloat()
        } else {
            topInsetPx + 74f * resources.displayMetrics.density
        }
    }

    private fun getBottomHomeZoneTopScreenY(): Float {
        val bottomView = binding.drawerDropHomeBottom
        val loc = IntArray(2)
        bottomView.getLocationOnScreen(loc)
        return if (bottomView.height > 0) {
            loc[1].toFloat()
        } else {
            context.realScreenSize.y - (bottomInsetPx + 76f * resources.displayMetrics.density)
        }
    }

    private fun handleDrawerDragMove(rawX: Float, rawY: Float) {
        val dragged = draggedDrawerItem ?: return
        lastDragRawX = rawX
        lastDragRawY = rawY
        updateGhostPosition(rawX, rawY)

        if (dragged is DrawerItem.App) {
            val topBound = getTopHomeZoneBottomScreenY()
            val bottomBound = getBottomHomeZoneTopScreenY()
            val newZone = when {
                rawY <= topBound -> HOME_ZONE_TOP
                rawY >= bottomBound -> HOME_ZONE_BOTTOM
                else -> HOME_ZONE_NONE
            }

            if (newZone != hoveredHomeZone) {
                hoveredHomeZone = newZone
                applyHomeZoneBackground(binding.drawerDropHomeTop, isTop = true, isHovered = newZone == HOME_ZONE_TOP)
                applyHomeZoneBackground(binding.drawerDropHomeBottom, isTop = false, isHovered = newZone == HOME_ZONE_BOTTOM)

                if (newZone != HOME_ZONE_NONE) {
                    homeZoneEnteredAt = SystemClock.uptimeMillis()
                    performHapticFeedback()
                    setHighlightedMergeTarget(null)
                    pendingPageFlipDir = 0
                } else {
                    homeZoneEnteredAt = 0L
                }
            }

            if (newZone != HOME_ZONE_NONE) {
                return
            }
        }

        // Check left/right edge for ViewPager2 page flipping
        val density = resources.displayMetrics.density
        val edgeWidth = 34f * density
        val screenWidth = context.realScreenSize.x.toFloat()
        val currentPage = binding.allAppsViewPager.currentItem
        val canFlipRight = currentPage < customPages.lastIndex ||
            (customPages.getOrNull(currentPage)?.size ?: 0) > 1

        val edgeDir = when {
            rawX < edgeWidth && currentPage > 0 -> -1
            rawX > screenWidth - edgeWidth && canFlipRight -> 1
            else -> 0
        }

        if (edgeDir != 0) {
            if (edgeDir != pendingPageFlipDir) {
                pendingPageFlipDir = edgeDir
                pendingPageFlipAt = SystemClock.uptimeMillis()
            }
            setHighlightedMergeTarget(null)
            return
        } else {
            pendingPageFlipDir = 0
            pendingPageFlipAt = 0L
        }

        // Hit-test inside current page RecyclerView
        val pageRv = pagerAdapter?.getPageRecyclerView(draggedPageIndex) ?: return
        val rvLoc = IntArray(2)
        pageRv.getLocationOnScreen(rvLoc)
        val localX = rawX - rvLoc[0]
        val localY = rawY - rvLoc[1]

        val pageList = customPages.getOrNull(draggedPageIndex) ?: return
        val directChild = pageRv.findChildViewUnder(localX, localY)

        if (directChild != null) {
            val targetPos = pageRv.getChildAdapterPosition(directChild)
            val targetItem = pageList.getOrNull(targetPos)
            if (targetItem != null && targetItem.stableId != dragged.stableId) {
                val iconView = directChild.findViewById<View>(R.id.launcher_icon)
                val iconCenterX = if (iconView != null) {
                    directChild.left + iconView.left + iconView.width / 2f
                } else {
                    (directChild.left + directChild.right) / 2f
                }
                val iconCenterY = if (iconView != null) {
                    directChild.top + iconView.top + iconView.height / 2f
                } else {
                    (directChild.top + directChild.bottom) / 2f
                }
                val dist = hypot(localX - iconCenterX, localY - iconCenterY)
                val iconMinDim = if (iconView != null) min(iconView.width, iconView.height) else min(directChild.width, directChild.height)
                val mergeRadius = (iconMinDim * 0.30f).coerceAtLeast(18f * density)

                if (dragged is DrawerItem.App && dist <= mergeRadius) {
                    setHighlightedMergeTarget(targetItem.stableId)
                    return
                } else {
                    setHighlightedMergeTarget(null)
                    trySwapItemOnCurrentPage(dragged.stableId, targetPos)
                    return
                }
            }
        } else if (pageList.size > 1) {
            // Check if finger dragged below/beyond all existing icons on this page -> move to last slot
            val lastChild = pageRv.getChildAt(pageRv.childCount - 1)
            if (lastChild != null && (localY > lastChild.bottom || (localY >= lastChild.top && localX > lastChild.right))) {
                setHighlightedMergeTarget(null)
                val lastPos = (pageList.size - 1).coerceAtLeast(0)
                trySwapItemOnCurrentPage(dragged.stableId, lastPos)
                return
            }
        }

        setHighlightedMergeTarget(null)
    }

    private fun setHighlightedMergeTarget(stableId: String?) {
        if (highlightedTargetStableId != stableId) {
            highlightedTargetStableId = stableId
            pagerAdapter?.highlightedTargetStableId = stableId
            if (stableId != null) {
                performHapticFeedback()
            }
        }
    }

    private fun trySwapItemOnCurrentPage(draggedStableId: String, targetPos: Int) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSwapAt < REORDER_SWAP_COOLDOWN_MS) return

        val pageList = customPages.getOrNull(draggedPageIndex) ?: return
        val fromPos = pageList.indexOfFirst { it.stableId == draggedStableId }
        if (fromPos == -1 || fromPos == targetPos || targetPos !in pageList.indices) return

        val item = pageList.removeAt(fromPos)
        pageList.add(targetPos, item)
        lastSwapAt = now

        val snapshot = pageList.toList()
        pagerAdapter?.updateSinglePageInPlace(draggedPageIndex, snapshot)
        saveCustomOrderPages()
    }

    private fun performEdgePageFlip(dir: Int) {
        val dragged = draggedDrawerItem ?: return
        val fromPage = draggedPageIndex
        val toPage = fromPage + dir
        if (toPage < 0) return

        val pageSize = getPageSize()
        if (toPage >= customPages.size) {
            customPages.add(mutableListOf())
        }

        val sourceList = customPages.getOrNull(fromPage) ?: return
        val idx = sourceList.indexOfFirst { it.stableId == dragged.stableId }
        if (idx != -1) {
            sourceList.removeAt(idx)
        }

        val destList = customPages[toPage]
        if (dir > 0) {
            destList.add(0, dragged)
        } else {
            destList.add(dragged)
        }

        // Prevent destination page overflow by returning excess item into source page
        if (destList.size > pageSize) {
            val overflow = if (dir > 0) destList.removeAt(destList.lastIndex) else destList.removeAt(destList.lastIndex - 1)
            sourceList.add(overflow)
        }

        draggedPageIndex = toPage
        saveCustomOrderPages()
        pagerAdapter?.pages = customPages.map { it.toList() }
        binding.allAppsViewPager.setCurrentItem(toPage, true)
        updatePageIndicators(toPage)
        performHapticFeedback()
    }

    private fun triggerHomeScreenRedirectFromZone() {
        val dragged = draggedDrawerItem as? DrawerItem.App ?: return
        val launcher = dragged.launcher
        val rawX = lastDragRawX
        val rawY = lastDragRawY

        cleanupDrawerDragVisuals()
        saveCustomOrderPages()
        refreshPagerFromCurrentData(keepCurrentPage = true)

        isDraggingInDrawer = false
        isForwardedToHome = true
        draggedDrawerItem = null

        val gridItem = createHomeGridItem(launcher)
        activity?.redirectDrawerDragToHome(gridItem, rawX, rawY)
    }

    private fun finishDrawerDrag(canceled: Boolean, rawX: Float, rawY: Float) {
        mainHandler.removeCallbacks(dragHoldRunnable)
        val dragged = draggedDrawerItem
        val targetHighlightId = highlightedTargetStableId
        val wasInHomeZone = hoveredHomeZone != HOME_ZONE_NONE

        // If user released directly inside the top/bottom Home Screen translucent white zone
        if (!canceled && wasInHomeZone && dragged is DrawerItem.App) {
            val gridItem = createHomeGridItem(dragged.launcher)
            cleanupDrawerDragVisuals()
            saveCustomOrderPages()
            refreshPagerFromCurrentData(keepCurrentPage = true)
            isDraggingInDrawer = false
            isForwardedToHome = false
            ignoreTouches = false
            touchDownY = -1
            draggedDrawerItem = null
            longPressedDrawerItem = null
            activity?.redirectDrawerDragAndAutoPlaceOnHome(gridItem, rawX, rawY)
            return
        }

        // Check if dropping app onto a highlighted app/folder to create/join a folder
        if (!canceled && dragged is DrawerItem.App && targetHighlightId != null && targetHighlightId != dragged.stableId) {
            val pageList = customPages.getOrNull(draggedPageIndex)
            if (pageList != null) {
                val targetIndex = pageList.indexOfFirst { it.stableId == targetHighlightId }
                val targetItem = pageList.getOrNull(targetIndex)
                if (targetItem != null) {
                    val dragIdx = pageList.indexOfFirst { it.stableId == dragged.stableId }
                    if (dragIdx != -1) {
                        pageList.removeAt(dragIdx)
                    } else {
                        customPages.forEach { it.removeAll { d -> d.stableId == dragged.stableId } }
                    }

                    val updatedTargetIdx = pageList.indexOfFirst { it.stableId == targetHighlightId }
                    if (updatedTargetIdx != -1) {
                        when (val existing = pageList[updatedTargetIdx]) {
                            is DrawerItem.Folder -> {
                                if (existing.apps.none { it.getLauncherIdentifier() == dragged.launcher.getLauncherIdentifier() }) {
                                    existing.apps.add(dragged.launcher)
                                }
                            }

                            is DrawerItem.App -> {
                                val newFolder = DrawerItem.Folder(
                                    id = UUID.randomUUID().toString(),
                                    title = context.getString(R.string.folder),
                                    apps = mutableListOf(existing.launcher, dragged.launcher)
                                )
                                pageList[updatedTargetIdx] = newFolder
                            }
                        }
                        performHapticFeedback()
                    }
                }
            }
        }

        // Remove any trailing empty pages beyond page 0
        while (customPages.size > 1 && customPages.last().isEmpty()) {
            customPages.removeAt(customPages.lastIndex)
        }

        cleanupDrawerDragVisuals()
        saveCustomOrderPages()
        refreshPagerFromCurrentData(keepCurrentPage = true)

        isDraggingInDrawer = false
        isForwardedToHome = false
        ignoreTouches = false
        touchDownY = -1
        draggedDrawerItem = null
        longPressedDrawerItem = null
        longPressedFromOpenFolder = null
    }

    private fun cleanupDrawerDragVisuals() {
        mainHandler.removeCallbacks(dragHoldRunnable)
        binding.drawerDragGhost.beGone()
        binding.drawerDragGhost.setImageDrawable(null)
        hideHomeDropZones()
        hoveredHomeZone = HOME_ZONE_NONE
        homeZoneEnteredAt = 0L
        pendingPageFlipDir = 0
        pendingPageFlipAt = 0L
        highlightedTargetStableId = null
        pagerAdapter?.highlightedTargetStableId = null
        pagerAdapter?.hiddenStableId = null
        binding.allAppsViewPager.isUserInputEnabled = true
    }

    private fun removeAppFromFolderIntoPage(folder: DrawerItem.Folder, launcher: AppLauncher, targetPage: Int) {
        folder.apps.removeAll { it.getLauncherIdentifier() == launcher.getLauncherIdentifier() }
        val safePage = targetPage.coerceIn(0, (customPages.size - 1).coerceAtLeast(0))
        if (customPages.isEmpty()) {
            customPages.add(mutableListOf())
        }

        var folderPageIdx = -1
        var folderIdxInPage = -1
        customPages.forEachIndexed { pIdx, list ->
            val idx = list.indexOfFirst { it.stableId == folder.stableId }
            if (idx != -1) {
                folderPageIdx = pIdx
                folderIdxInPage = idx
            }
        }

        if (folderPageIdx != -1) {
            val fList = customPages[folderPageIdx]
            when (folder.apps.size) {
                0 -> fList.removeAt(folderIdxInPage)
                1 -> fList[folderIdxInPage] = DrawerItem.App(folder.apps.first())
            }
        }

        customPages[safePage].add(DrawerItem.App(launcher))
        saveCustomOrderPages()
        refreshPagerFromCurrentData(keepCurrentPage = true)
    }

    private fun findPageIndexForItem(stableId: String): Int {
        customPages.forEachIndexed { index, list ->
            if (list.any { it.stableId == stableId }) return index
        }
        return -1
    }

    fun gotLaunchers(appLaunchers: List<AppLauncher>) {
        launchers = appLaunchers.sortedWith(
            compareBy(
                { it.title.normalizeString().lowercase(Locale.ROOT) },
                { it.packageName }
            )
        )

        activity?.runOnUiThread {
            if (isDraggingInDrawer) return@runOnUiThread
            if (pagerAdapter == null) {
                setupViewPager()
            }
            updateResponsiveLayout()
            sortAndRefreshLaunchers()
            currentlyOpenFolder?.let { open ->
                val updated = customPages.flatten().filterIsInstance<DrawerItem.Folder>().firstOrNull { it.id == open.id }
                if (updated != null) {
                    currentlyOpenFolder = updated
                    folderAdapter?.submitList(updated.apps.toMutableList())
                } else {
                    closeFolderOverlay(saveTitle = false, immediate = true)
                }
            }
            setupSearchAdapter()
        }
    }

    private fun setupSearchAdapter() {
        val act = activity ?: return
        val gridLayoutManager = binding.allAppsGrid.layoutManager as? MyGridLayoutManager
        gridLayoutManager?.spanCount = context.config.drawerColumnCount

        if (searchAdapter == null) {
            searchAdapter = LaunchersAdapter(act, this) { launcher ->
                if (launcher is AppLauncher) {
                    act.launchApp(launcher.packageName, launcher.activityName)
                    if (act.config.closeAppDrawer) {
                        act.closeAppDrawer(delayed = true)
                    }
                    ignoreTouches = false
                    touchDownY = -1
                }
            }.apply {
                binding.allAppsGrid.itemAnimator = null
                binding.allAppsGrid.adapter = this
            }
        }

        searchAdapter?.updateTextColor(context.getProperTextColor())
        submitSearchList()
    }

    private fun submitSearchList() {
        val query = binding.searchPillInput.text?.toString()?.trim() ?: ""
        if (query.isEmpty()) {
            searchAdapter?.submitList(mutableListOf())
            binding.noResultsPlaceholder.beGone()
            return
        }

        val filtered = launchers.filter {
            it.title.normalizeString().contains(query.normalizeString(), ignoreCase = true)
        }

        searchAdapter?.submitList(filtered.toMutableList()) {
            binding.noResultsPlaceholder.beVisibleIf(filtered.isEmpty())
        }
    }

    fun setupViews() {
        setupDrawerBackground()
        setupSearchPillTheme()
        searchAdapter?.updateTextColor(context.getProperTextColor())
        pagerAdapter?.notifyDataSetChanged()
    }

    private fun createHomeGridItem(appLauncher: AppLauncher): HomeScreenGridItem {
        return HomeScreenGridItem(
            id = null,
            left = -1,
            top = -1,
            right = -1,
            bottom = -1,
            page = 0,
            packageName = appLauncher.packageName,
            activityName = appLauncher.activityName,
            title = appLauncher.title,
            type = ITEM_TYPE_ICON,
            className = "",
            widgetId = -1,
            shortcutId = "",
            icon = null,
            docked = false,
            parentId = null,
            drawable = appLauncher.drawable
        )
    }

    override fun onAppLauncherLongPressed(
        x: Float,
        y: Float,
        appLauncher: AppLauncher,
        anchorRect: Rect?,
        pressedView: View?
    ) {
        val gridItem = createHomeGridItem(appLauncher)
        longPressedDrawerItem = DrawerItem.App(appLauncher)
        longPressedMenuFolder = null

        val openFolder = currentlyOpenFolder
        val removeFromFolderAction: (() -> Unit)? = if (openFolder != null && openFolder.apps.any { it.getLauncherIdentifier() == appLauncher.getLauncherIdentifier() }) {
            longPressedFromOpenFolder = openFolder
            {
                closeFolderOverlay(saveTitle = true, immediate = true)
                removeAppFromFolderIntoPage(openFolder, appLauncher, binding.allAppsViewPager.currentItem)
            }
        } else {
            longPressedFromOpenFolder = null
            null
        }

        if (pressedView != null) {
            startMenuIconBounce(pressedView)
        }

        if (currentSortOrder == SORT_CUSTOM_ORDER) {
            binding.allAppsViewPager.isUserInputEnabled = false
        }

        activity?.showHomeIconMenu(
            x = x,
            y = y,
            gridItem = gridItem,
            isOnAllAppsFragment = true,
            anchorScreenRect = anchorRect,
            onRemoveFromFolderClicked = removeFromFolderAction
        )
        ignoreTouches = true
    }

    override fun onFolderLongPressed(
        x: Float,
        y: Float,
        folder: DrawerItem.Folder,
        anchorRect: Rect?,
        pressedView: View?
    ) {
        longPressedDrawerItem = folder
        longPressedFromOpenFolder = null
        longPressedMenuFolder = folder

        val folderGridItem = HomeScreenGridItem(
            id = null,
            left = -1,
            top = -1,
            right = -1,
            bottom = -1,
            page = 0,
            packageName = "",
            activityName = "",
            title = folder.title.ifBlank { context.getString(R.string.folder) },
            type = ITEM_TYPE_FOLDER,
            className = "",
            widgetId = -1,
            shortcutId = "",
            icon = null,
            docked = false,
            parentId = null,
            drawable = null
        )

        if (pressedView != null) {
            startMenuIconBounce(pressedView)
        }

        if (currentSortOrder == SORT_CUSTOM_ORDER) {
            binding.allAppsViewPager.isUserInputEnabled = false
        }

        activity?.showHomeIconMenu(x, y, folderGridItem, true, anchorRect)
        ignoreTouches = true
    }

    fun renameLongPressedFolder() {
        val folder = longPressedMenuFolder ?: currentlyOpenFolder ?: return
        val act = activity ?: return
        val dialogBinding = DialogRenameItemBinding.inflate(act.layoutInflater)
        dialogBinding.renameItemEdittext.setText(folder.title)

        act.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                act.setupDialogStuff(dialogBinding.root, this, org.fossify.commons.R.string.rename) { alertDialog ->
                    alertDialog.showKeyboard(dialogBinding.renameItemEdittext)
                    alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val newTitle = dialogBinding.renameItemEdittext.value
                        if (newTitle.isNotEmpty()) {
                            folder.title = newTitle
                            if (currentlyOpenFolder?.id == folder.id) {
                                binding.drawerFolderTitle.setText(newTitle)
                            }
                            saveCustomOrderPages()
                            refreshPagerFromCurrentData(keepCurrentPage = true)
                            alertDialog.dismiss()
                        } else {
                            act.toast(org.fossify.commons.R.string.value_cannot_be_empty)
                        }
                    }
                }
            }
    }

    fun ungroupLongPressedFolder() {
        val folder = longPressedMenuFolder ?: return
        longPressedMenuFolder = null
        if (currentlyOpenFolder?.id == folder.id) {
            closeFolderOverlay(saveTitle = false, immediate = true)
        }

        for (pIdx in customPages.indices) {
            val list = customPages[pIdx]
            val fIdx = list.indexOfFirst { it.stableId == folder.stableId }
            if (fIdx != -1) {
                list.removeAt(fIdx)
                val unwrapped = folder.apps.map { DrawerItem.App(it) }
                list.addAll(fIdx, unwrapped)
                break
            }
        }
        saveCustomOrderPages()
        refreshPagerFromCurrentData(keepCurrentPage = true)
    }

    override fun isBounceActiveForView(view: View): Boolean {
        return activeBounceView === view
    }

    override fun isDraggingInDrawerActive(): Boolean {
        return isDraggingInDrawer
    }

    private fun startMenuIconBounce(view: View) {
        stopMenuIconBounce()
        activeBounceView = view
        view.animate().cancel()

        val density = resources.displayMetrics.density
        val k0 = Keyframe.ofFloat(0f, view.scaleX.coerceAtLeast(1f))
        val k1 = Keyframe.ofFloat(0.24f, 0.89f)
        val k2 = Keyframe.ofFloat(0.55f, 1.12f)
        val k3 = Keyframe.ofFloat(0.78f, 0.97f)
        val k4 = Keyframe.ofFloat(1f, 1.04f)

        val ty0 = Keyframe.ofFloat(0f, 0f)
        val ty1 = Keyframe.ofFloat(0.24f, 2f * density)
        val ty2 = Keyframe.ofFloat(0.55f, -5f * density)
        val ty3 = Keyframe.ofFloat(0.78f, 1f * density)
        val ty4 = Keyframe.ofFloat(1f, -2f * density)

        val popAnim = ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofKeyframe(View.SCALE_X, k0, k1, k2, k3, k4),
            PropertyValuesHolder.ofKeyframe(View.SCALE_Y, k0, k1, k2, k3, k4),
            PropertyValuesHolder.ofKeyframe(View.TRANSLATION_Y, ty0, ty1, ty2, ty3, ty4)
        ).apply {
            duration = 380L
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (activeBounceView === view) {
                        val loop = ObjectAnimator.ofPropertyValuesHolder(
                            view,
                            PropertyValuesHolder.ofFloat(View.SCALE_X, 1.04f, 1.11f),
                            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.04f, 1.11f),
                            PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -2f * density, -6f * density)
                        ).apply {
                            duration = 820L
                            repeatMode = ValueAnimator.REVERSE
                            repeatCount = ValueAnimator.INFINITE
                            interpolator = AccelerateDecelerateInterpolator()
                        }
                        bounceLoopAnimator = loop
                        loop.start()
                    }
                }
            })
        }
        bouncePopAnimator = popAnim
        popAnim.start()
    }

    fun stopMenuIconBounce() {
        bouncePopAnimator?.cancel()
        bouncePopAnimator = null
        bounceLoopAnimator?.cancel()
        bounceLoopAnimator = null
        if (!isDraggingInDrawer) {
            binding.allAppsViewPager.isUserInputEnabled = true
        }

        val view = activeBounceView ?: return
        activeBounceView = null
        view.animate().cancel()
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(220L)
            .setInterpolator(OvershootInterpolator(1.6f))
            .start()
    }

    fun onIconHidden(item: HomeScreenGridItem) {
        val itemToRemove = launchers.firstOrNull {
            it.getLauncherIdentifier() == item.getItemIdentifier()
        }

        if (itemToRemove != null) {
            launchers = launchers.toMutableList().apply {
                remove(itemToRemove)
            }
            if (currentSortOrder == SORT_CUSTOM_ORDER) {
                reconcileCustomPagesWithLaunchers()
            }
            refreshPagerFromCurrentData(keepCurrentPage = true)
            submitSearchList()
        }
    }

    fun onBackPressed(): Boolean {
        if (binding.drawerFolderOverlay.isShown || currentlyOpenFolder != null) {
            closeFolderOverlay(saveTitle = true)
            return true
        }
        val query = binding.searchPillInput.text?.toString() ?: ""
        if (query.isNotEmpty()) {
            binding.searchPillInput.text?.clear()
            activity?.hideKeyboard()
            return true
        }
        return false
    }
}
