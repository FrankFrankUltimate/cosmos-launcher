package org.fossify.home

import android.app.Activity
import android.os.Bundle
import android.view.View
import org.fossify.commons.FossifyApp
import org.fossify.commons.activities.CustomizationActivity

class LauncherApp : FossifyApp() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                hideFossifyAppearancePromos(activity)
            }

            override fun onActivityStarted(activity: Activity) {
                hideFossifyAppearancePromos(activity)
            }

            override fun onActivityResumed(activity: Activity) {
                hideFossifyAppearancePromos(activity)
                val decorView = activity.window?.decorView ?: return
                if (activity is CustomizationActivity && decorView.getTag(R.id.customization_promo_hidden_tag) != true) {
                    decorView.setTag(R.id.customization_promo_hidden_tag, true)
                    decorView.viewTreeObserver.addOnGlobalLayoutListener {
                        hideFossifyAppearancePromos(activity)
                    }
                }
                decorView.post {
                    hideFossifyAppearancePromos(activity)
                }
            }

            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun hideFossifyAppearancePromos(activity: Activity) {
        if (activity is CustomizationActivity) {
            val promoViewIds = intArrayOf(
                org.fossify.commons.R.id.apply_to_all_divider,
                org.fossify.commons.R.id.settings_all_fossify_apps_label,
                org.fossify.commons.R.id.apply_to_all_holder
            )
            promoViewIds.forEach { viewId ->
                val view = activity.findViewById<View>(viewId)
                if (view != null && view.visibility != View.GONE) {
                    view.visibility = View.GONE
                }
            }
        }
    }
}
