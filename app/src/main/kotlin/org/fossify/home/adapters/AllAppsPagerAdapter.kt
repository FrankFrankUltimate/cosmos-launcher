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
import org.fossify.home.extensions.launchApp
import org.fossify.home.interfaces.AllAppsListener
import org.fossify.home.models.AppLauncher
import kotlin.math.ceil
import kotlin.math.min

class AllAppsPagerAdapter(
    private val activity: MainActivity,
    private val allAppsListener: AllAppsListener,
    private val onAppClick: (AppLauncher) -> Unit
) : RecyclerView.Adapter<AllAppsPagerAdapter.PageViewHolder>() {

    var items: List<AppLauncher> = emptyList()
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    var columnCount: Int = activity.config.drawerColumnCount
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    val rowsCount: Int = 5

    val pageSize: Int
        get() = (rowsCount * columnCount).coerceAtLeast(1)

    override fun getItemCount(): Int {
        if (items.isEmpty()) return 1
        return ceil(items.size.toFloat() / pageSize).toInt().coerceAtLeast(1)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_drawer_page, parent, false
        )
        return PageViewHolder(view)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        val start = position * pageSize
        val end = min(start + pageSize, items.size)
        val pageItems = if (start < items.size) {
            items.subList(start, end)
        } else {
            emptyList()
        }

        holder.bind(pageItems)
    }

    inner class PageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val pageGrid: RecyclerView = itemView.findViewById(R.id.page_grid)

        fun bind(pageItems: List<AppLauncher>) {
            var gridLayoutManager = pageGrid.layoutManager as? MyGridLayoutManager
            if (gridLayoutManager == null || gridLayoutManager.spanCount != columnCount) {
                gridLayoutManager = MyGridLayoutManager(activity, columnCount)
                pageGrid.layoutManager = gridLayoutManager
            }

            var adapter = pageGrid.adapter as? LaunchersAdapter
            if (adapter == null) {
                adapter = LaunchersAdapter(activity, allAppsListener) { launcher ->
                    if (launcher is AppLauncher) {
                        onAppClick(launcher)
                    }
                }
                pageGrid.itemAnimator = null
                pageGrid.adapter = adapter
            }

            adapter.updateTextColor(activity.getProperTextColor())
            adapter.submitList(pageItems.toMutableList())
        }
    }
}
