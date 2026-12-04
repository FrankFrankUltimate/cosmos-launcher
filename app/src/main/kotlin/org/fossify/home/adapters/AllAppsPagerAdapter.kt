package org.fossify.home.adapters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.views.MyGridLayoutManager
import org.fossify.home.R
import org.fossify.home.activities.MainActivity
import org.fossify.home.extensions.config
import org.fossify.home.helpers.DisplayProfileHelper
import org.fossify.home.interfaces.AllAppsListener
import org.fossify.home.models.DrawerItem

class AllAppsPagerAdapter(
    private val activity: MainActivity,
    private val allAppsListener: AllAppsListener,
    private val onItemClick: (DrawerItem) -> Unit
) : RecyclerView.Adapter<AllAppsPagerAdapter.PageViewHolder>() {

    var pages: List<List<DrawerItem>> = listOf(emptyList())
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = if (value.isEmpty()) listOf(emptyList()) else value
            notifyDataSetChanged()
        }

    var columnCount: Int = activity.config.drawerColumnCount
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    var rowsCount: Int = DisplayProfileHelper.getDrawerRowCount(activity)
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    val pageSize: Int
        get() = (rowsCount * columnCount).coerceAtLeast(1)

    var hiddenStableId: String? = null
        set(value) {
            if (field != value) {
                field = value
                pageRecyclerViews.values.forEach { rv ->
                    (rv.adapter as? DrawerItemsAdapter)?.hiddenStableId = value
                }
            }
        }

    var highlightedTargetStableId: String? = null
        set(value) {
            if (field != value) {
                field = value
                pageRecyclerViews.values.forEach { rv ->
                    (rv.adapter as? DrawerItemsAdapter)?.highlightedTargetStableId = value
                }
            }
        }

    private val pageRecyclerViews = mutableMapOf<Int, RecyclerView>()

    fun getPageRecyclerView(pageIndex: Int): RecyclerView? = pageRecyclerViews[pageIndex]

    fun updatePageItemsInPlace(newPages: List<List<DrawerItem>>) {
        pages = newPages
    }

    fun updateSinglePageInPlace(pageIndex: Int, pageItems: List<DrawerItem>, commitCallback: (() -> Unit)? = null) {
        val rv = pageRecyclerViews[pageIndex]
        val adapter = rv?.adapter as? DrawerItemsAdapter
        if (adapter != null) {
            adapter.hiddenStableId = hiddenStableId
            adapter.highlightedTargetStableId = highlightedTargetStableId
            adapter.submitDrawerList(pageItems, commitCallback)
        } else {
            notifyItemChanged(pageIndex)
            commitCallback?.invoke()
        }
    }

    override fun getItemCount(): Int = pages.size.coerceAtLeast(1)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_drawer_page, parent, false
        )
        return PageViewHolder(view)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        pageRecyclerViews[position] = holder.pageGrid
        val pageItems = pages.getOrElse(position) { emptyList() }
        holder.bind(pageItems)
    }

    override fun onViewRecycled(holder: PageViewHolder) {
        super.onViewRecycled(holder)
        val keysToRemove = pageRecyclerViews.entries.filter { it.value === holder.pageGrid }.map { it.key }
        keysToRemove.forEach { pageRecyclerViews.remove(it) }
    }

    inner class PageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val pageGrid: RecyclerView = itemView.findViewById(R.id.page_grid)

        fun bind(pageItems: List<DrawerItem>) {
            var gridLayoutManager = pageGrid.layoutManager as? MyGridLayoutManager
            if (gridLayoutManager == null || gridLayoutManager.spanCount != columnCount) {
                gridLayoutManager = MyGridLayoutManager(activity, columnCount)
                pageGrid.layoutManager = gridLayoutManager
            }

            var adapter = pageGrid.adapter as? DrawerItemsAdapter
            if (adapter == null) {
                adapter = DrawerItemsAdapter(activity, allAppsListener, onItemClick)
                pageGrid.itemAnimator = null
                pageGrid.adapter = adapter
            }

            adapter.hiddenStableId = hiddenStableId
            adapter.highlightedTargetStableId = highlightedTargetStableId
            adapter.updateTextColor(activity.getProperTextColor())
            adapter.refreshLayoutMetrics()
            adapter.submitDrawerList(pageItems)
        }
    }
}
