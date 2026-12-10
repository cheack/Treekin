package app.familygem.geni.log

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import timber.log.Timber

/** Logs the screens the user goes through: class names only, never extras, titles or content. */
class Breadcrumbs : Application.ActivityLifecycleCallbacks {

    private val fragments = object : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentResumed(manager: FragmentManager, fragment: Fragment) = screen(fragment.javaClass.simpleName, "resumed")
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        screen(activity.javaClass.simpleName, if (savedInstanceState == null) "created" else "recreated")
        if (activity is FragmentActivity) activity.supportFragmentManager.registerFragmentLifecycleCallbacks(fragments, true)
    }

    override fun onActivityResumed(activity: Activity) = screen(activity.javaClass.simpleName, "resumed")

    private fun screen(name: String, event: String) = Timber.tag("Screen").i("%s %s", name, event)

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
