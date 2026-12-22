package app.pwhs.blockads.utils

import android.content.Context
import io.sentry.Sentry
import io.sentry.android.core.SentryAndroid
import timber.log.Timber
import java.io.File

object CrashReportingManager {

    /**
     * Crash reporting needs a DSN for TJ Shield's own Sentry project, set at build
     * time. Without one nothing can be sent, and the option is not offered.
     */
    val isAvailable: Boolean
        get() = app.pwhs.blockads.BuildConfig.SENTRY_DSN.isNotBlank()

    fun toggleSentry(context: Context, isEnabled: Boolean) {
        if (isEnabled) {
            enableSentry(context)
        } else {
            disableSentry(context)
        }
    }

    private fun enableSentry(context: Context) {
        if (!isAvailable) return
        if (!Sentry.isEnabled()) {
            SentryAndroid.init(context) { options ->
                options.dsn = app.pwhs.blockads.BuildConfig.SENTRY_DSN
                options.isEnableAutoSessionTracking = true
            }
            Timber.i("Sentry has been ENABLED by user opt-in.")
        }
    }

    private fun disableSentry(context: Context) {
        if (Sentry.isEnabled()) {
            Sentry.close()
            Timber.i("Sentry has been DISABLED by user.")

            // Clean up cached data
            try {
                val sentryCacheDir = File(context.cacheDir, "sentry")
                if (sentryCacheDir.exists()) {
                    sentryCacheDir.deleteRecursively()
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to clear Sentry cache")
            }
        }
    }
}
