package app.pwhs.blockads.service.callblock

import android.os.Build
import android.telecom.CallScreeningService.CallResponse
import androidx.annotation.RequiresApi

@RequiresApi(Build.VERSION_CODES.Q)
internal object CallScreeningResponses {

    fun allow(): CallResponse = CallResponse.Builder().build()

    /** Rejected without ringing; it stays in the phone's call log so it can be checked later. */
    fun block(): CallResponse = CallResponse.Builder()
        .setDisallowCall(true)
        .setRejectCall(true)
        .setSkipCallLog(false)
        .setSkipNotification(true)
        .build()
}
