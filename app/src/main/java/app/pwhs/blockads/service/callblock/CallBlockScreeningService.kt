package app.pwhs.blockads.service.callblock

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import androidx.annotation.RequiresApi
import app.pwhs.blockads.data.callblock.CallBlockDecision
import app.pwhs.blockads.data.callblock.CallBlockRepository
import app.pwhs.blockads.data.callblock.PhoneNumberNormalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import timber.log.Timber

/**
 * Rejects incoming calls that match the user's rules. Android binds it only
 * for the app that holds the call screening role (Android 10+), and only for
 * numbers that are not in the contacts.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class CallBlockScreeningService : CallScreeningService() {

    private val repository: CallBlockRepository by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(callDetails, CallScreeningResponses.allow())
            return
        }
        val number = visibleNumber(callDetails)
        scope.launch {
            // The call must always get an answer, so any failure lets it through.
            val decision = runCatching {
                repository.decide(number, ContactLookup.isContact(this@CallBlockScreeningService, number))
            }.onFailure { Timber.w(it, "Call screening failed, letting the call through") }.getOrNull()

            if (decision is CallBlockDecision.Block) {
                respondToCall(callDetails, CallScreeningResponses.block())
                runCatching { repository.recordBlocked(number, decision) }
                    .onFailure { Timber.w(it, "Could not log a blocked call") }
            } else {
                respondToCall(callDetails, CallScreeningResponses.allow())
            }
        }
    }

    private fun visibleNumber(details: Call.Details): String {
        if (details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED) return ""
        return PhoneNumberNormalizer.normalize(details.handle?.schemeSpecificPart)
    }
}
