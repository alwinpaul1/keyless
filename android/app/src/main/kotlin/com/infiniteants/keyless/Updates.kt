package com.infiniteants.keyless

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.infiniteants.keyless.bubble.KeylessService

/**
 * Offers a newer version with Google Play's own update screen. An optional one is offered once and can be closed. A
 * required one, uploaded at priority 4 or more (see README.md), closes Keyless if it is turned down. The Play Store app
 * is what's asked, so nothing happens without it, without a connection, or in a copy that didn't come from Play.
 */
class Updates(private val activity: Activity) {
    enum class Offer { OPTIONAL, REQUIRED }

    private val manager = AppUpdateManagerFactory.create(activity)
    private val prefs = activity.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val current = activity.packageManager.getPackageInfo(activity.packageName, 0).longVersionCode.toInt()
    private var resumed = false
    private var checking = false
    private var failed = false
    private var showing: Offer? = null

    fun onResume() {
        resumed = true
        if (checking || failed || showing != null || activity.isFinishing) return
        checking = true
        manager.appUpdateInfo.addOnCompleteListener { task ->
            checking = false
            if (!task.isSuccessful || !resumed || KeylessService.running?.busy == true) return@addOnCompleteListener
            val info = task.result
            val offer = offer(
                info.updateAvailability(), info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE), info.updatePriority(),
                info.availableVersionCode(), current, prefs.getInt(OFFERED, 0),
            ) ?: return@addOnCompleteListener
            try {
                val options = AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                if (!manager.startUpdateFlowForResult(info, activity, options, REQUEST)) return@addOnCompleteListener
                showing = offer
                prefs.edit().putInt(OFFERED, info.availableVersionCode()).apply()
            } catch (e: Exception) {
                Log.w("Keyless", "cannot show the update", e)
            }
        }
    }

    fun onPause() {
        resumed = false
    }

    fun onResult(request: Int, result: Int) {
        if (request != REQUEST) return
        val offer = showing
        showing = null
        when (result) {
            Activity.RESULT_OK -> {}
            Activity.RESULT_CANCELED -> if (offer == Offer.REQUIRED) activity.finish()
            // Play couldn't do it. Nobody is locked out for that; the next opening asks again.
            else -> failed = true
        }
    }

    companion object {
        private const val REQUEST = 2
        private const val OFFERED = "offered"

        /**
         * What to do with Play's answer. [offered] is the last version shown. Just after an update, Play can still call
         * it under way, so only a version newer than the [current] one counts.
         */
        fun offer(availability: Int, allowed: Boolean, priority: Int, available: Int, current: Int, offered: Int): Offer? {
            val ready = availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ||
                availability == UpdateAvailability.UPDATE_AVAILABLE && allowed
            return when {
                !ready || available <= current -> null
                priority >= 4 -> Offer.REQUIRED
                available > offered -> Offer.OPTIONAL
                else -> null
            }
        }
    }
}
