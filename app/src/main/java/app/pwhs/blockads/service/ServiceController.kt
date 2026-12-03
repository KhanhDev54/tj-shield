package app.pwhs.blockads.service

import android.content.Context
import app.pwhs.blockads.data.datastore.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import timber.log.Timber

/**
 * Unified service controller that dispatches restart/stop requests
 * to the correct service based on the current routing mode.
 *
 * This avoids the need to check routing mode at every ViewModel callsite.
 */
object ServiceController {

    /**
     * Request a restart of whichever ad-blocking service is currently running.
     * If Root Proxy mode is active, restarts RootProxyService.
     * If VPN mode is active, restarts AdBlockVpnService.
     * Safe to call from any thread.
     */
    fun requestRestart(context: Context) {
        // Check both services — at least one might be running
        if (RootProxyService.isRunning) {
            RootProxyService.requestRestart(context)
        }
        if (AdBlockVpnService.isRunning) {
            AdBlockVpnService.requestRestart(context)
        }
    }

    /**
     * Start the VPN or Root Proxy depending on AppPreferences.
     */
    fun requestStart(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            val appPrefs = AppPreferences(context)
            val routingMode = appPrefs.routingMode.first()

            // Android refuses a service start while the app is in the background
            // (IllegalStateException, or ForegroundServiceStartNotAllowedException on 31+).
            // Uncaught here it would crash the whole process from a worker thread.
            try {
                if (routingMode == AppPreferences.ROUTING_MODE_ROOT) {
                    RootProxyService.start(context)
                } else {
                    AdBlockVpnService.start(context)
                }
            } catch (e: IllegalStateException) {
                Timber.w(e, "Service start refused")
            } catch (e: SecurityException) {
                Timber.w(e, "Service start refused")
            }
        }
    }

    /**
     * Stop whichever service is currently running.
     */
    fun requestStop(context: Context) =
        requestStop(context, AdBlockVpnService.state.value, RootProxyService.state.value)

    internal fun requestStop(context: Context, vpnState: VpnState, rootState: VpnState) {
        // A stop sent while the service is still starting (or restarting) must reach it,
        // otherwise the start finishes and protection comes on after the user turned it off.
        if (isActive(rootState)) {
            RootProxyService.stop(context)
        }
        if (isActive(vpnState)) {
            AdBlockVpnService.stop(context)
        }
    }

    /** Starting, running or restarting: a state a stop request has to reach. */
    internal fun isActive(state: VpnState): Boolean =
        state == VpnState.STARTING || state == VpnState.RUNNING || state == VpnState.RESTARTING
}
