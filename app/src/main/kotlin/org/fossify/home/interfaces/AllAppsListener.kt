package org.fossify.home.interfaces

import android.graphics.Rect
import android.view.View
import org.fossify.home.models.AppLauncher
import org.fossify.home.models.DrawerItem

interface AllAppsListener {
    fun onAppLauncherLongPressed(
        x: Float,
        y: Float,
        appLauncher: AppLauncher,
        anchorRect: Rect? = null,
        pressedView: View? = null
    )

    fun onFolderLongPressed(
        x: Float,
        y: Float,
        folder: DrawerItem.Folder,
        anchorRect: Rect? = null,
        pressedView: View? = null
    ) {}

    fun isBounceActiveForView(view: View): Boolean = false

    fun isDraggingInDrawerActive(): Boolean = false
}
