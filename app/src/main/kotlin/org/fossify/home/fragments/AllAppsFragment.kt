package org.fossify.home.fragments

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.LinearLayout
import org.fossify.commons.extensions.getAlertDialogBuilder
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat.Type
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.views.MyGridLayoutManager
import org.fossify.home.R
import org.fossify.home.activities.MainActivity
import org.fossify.home.activities.SettingsActivity
import org.fossify.home.adapters.AllAppsPagerAdapter
import org.fossify.home.adapters.LaunchersAdapter
import org.fossify.home.databinding.AllAppsFragmentBinding
import org.fossify.home.extensions.config
import org.fossify.home.extensions.launchApp
import org.fossify.home.extensions.setupDrawerBackground
import org.fossify.home.helpers.ITEM_TYPE_ICON
import org.fossify.home.helpers.REQUEST_SPEECH_RECOGNIZE
import org.fossify.home.interfaces.AllAppsListener
import org.fossify.home.models.AppLauncher
import org.fossify.home.models.HomeScreenGridItem
import org.fossify.home.views.AllAppsOverflowMenuPopup
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

class AllAppsFragment(
    context: Context,
    attributeSet: AttributeSet
) : MyFragment<AllAppsFragmentBinding>(context, attributeSet), AllAppsListener {

    private var touchDownX = 0f
    var touchDownY = -1
    var ignoreTouches = false

    private var launchers = emptyList<AppLauncher>()
    private var pagerAdapter: AllAppsPagerAdapter? = null
    private var searchAdapter: LaunchersAdapter? = null

    private var currentSortOrder = SORT_ALPHABETICAL

    companion object {
        const val SORT_ALPHABETICAL = 0
        const val SORT_REVERSE_ALPHABETICAL = 1
        const val SORT_MOST_USED = 2
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun setupFragment(activity: MainActivity) {
        this.activity = activity
        this.binding = AllAppsFragmentBinding.bind(this)

        setupSearchPillTheme()
        setupSearchPillWindowInsets()
        setupTopOverflowMenu()
        setupSearchPillListeners()
        setupViewPager()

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
            val layoutParams = view.layoutParams as? ViewGroup.MarginLayoutParams

            if (layoutParams != null) {
                val bottomMargin = baseBottomMargin + bottomInset
                if (layoutParams.bottomMargin != bottomMargin) {
                    layoutParams.bottomMargin = bottomMargin
                    view.layoutParams = layoutParams
                }
            }

            insets
        }

        ViewCompat.requestApplyInsets(searchPill)
    }

    private fun isDarkTheme(): Boolean {
        val uiModeDark =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val bgLuminance = try {
            ColorUtils.calculateLuminance(context.getProperBackgroundColor())
        } catch (e: Exception) {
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
            context.getString(R.string.sort_most_used)
        )

        try {
            act.getAlertDialogBuilder()
                .setTitle(R.string.sort_by)
                .setSingleChoiceItems(sortOptions, currentSortOrder) { dialog, which ->
                    currentSortOrder = which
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

    private fun sortAndRefreshLaunchers() {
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

        pagerAdapter?.items = launchers
        updatePageIndicators(binding.allAppsViewPager.currentItem)
        submitSearchList()
    }

    private fun cleanUpPages() {
        // Compacts and rearranges pages starting cleanly from page 0
        sortAndRefreshLaunchers()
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
        pagerAdapter = AllAppsPagerAdapter(act, this) { launcher ->
            act.launchApp(launcher.packageName, launcher.activityName)
            if (act.config.closeAppDrawer) {
                act.closeAppDrawer(delayed = true)
            }
            ignoreTouches = false
            touchDownY = -1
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

    @SuppressLint("NotifyDataSetChanged")
    fun onResume() {
        setupSearchPillTheme()
        val currentColumns = context.config.drawerColumnCount
        if (pagerAdapter?.columnCount != currentColumns) {
            pagerAdapter?.columnCount = currentColumns
            updatePageIndicators(binding.allAppsViewPager.currentItem)
        }

        val gridLayoutManager = binding.allAppsGrid.layoutManager as? MyGridLayoutManager
        if (gridLayoutManager != null && gridLayoutManager.spanCount != currentColumns) {
            gridLayoutManager.spanCount = currentColumns
            searchAdapter?.notifyDataSetChanged()
        }
    }

    fun onConfigurationChanged() {
        val currentColumns = context.config.drawerColumnCount
        pagerAdapter?.columnCount = currentColumns
        val gridLayoutManager = binding.allAppsGrid.layoutManager as? MyGridLayoutManager
        gridLayoutManager?.spanCount = currentColumns

        setupViews()
        pagerAdapter?.items = launchers
        updatePageIndicators(binding.allAppsViewPager.currentItem)
    }

    override fun onInterceptTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) {
            return super.onInterceptTouchEvent(event)
        }

        var shouldIntercept = false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = event.x
                touchDownY = event.y.toInt()
            }

            MotionEvent.ACTION_MOVE -> {
                if (ignoreTouches) {
                    if (abs(event.x - touchDownX) > 5 || abs(event.y - touchDownY) > 5) {
                        touchDownY = -1
                        return true
                    }
                }

                if (touchDownY != -1) {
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
            }
        }

        return shouldIntercept
    }

    fun gotLaunchers(appLaunchers: List<AppLauncher>) {
        launchers = appLaunchers.sortedWith(
            compareBy(
                { it.title.normalizeString().lowercase(Locale.ROOT) },
                { it.packageName }
            )
        )

        activity?.runOnUiThread {
            if (pagerAdapter == null) {
                setupViewPager()
            }
            pagerAdapter?.items = launchers
            updatePageIndicators(binding.allAppsViewPager.currentItem)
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

    override fun onAppLauncherLongPressed(x: Float, y: Float, appLauncher: AppLauncher) {
        val gridItem = HomeScreenGridItem(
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

        activity?.showHomeIconMenu(x, y, gridItem, true)
        ignoreTouches = true
    }

    fun onIconHidden(item: HomeScreenGridItem) {
        val itemToRemove = launchers.firstOrNull {
            it.getLauncherIdentifier() == item.getItemIdentifier()
        }

        if (itemToRemove != null) {
            launchers = launchers.toMutableList().apply {
                remove(itemToRemove)
            }
            pagerAdapter?.items = launchers
            updatePageIndicators(binding.allAppsViewPager.currentItem)
            submitSearchList()
        }
    }

    fun onBackPressed(): Boolean {
        val query = binding.searchPillInput.text?.toString() ?: ""
        if (query.isNotEmpty()) {
            binding.searchPillInput.text?.clear()
            activity?.hideKeyboard()
            return true
        }
        return false
    }
}
