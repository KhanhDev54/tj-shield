package app.pwhs.blockads.service.callblock

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build

/** The Android 10+ role that lets a non-dialer app screen incoming calls. */
open class CallScreeningRole(private val context: Context) {

    open val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            roleManager()?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true

    open fun isHeld(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            roleManager()?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true

    /** The system dialog that asks the user to grant the role, or null below Android 10. */
    open fun requestIntent(): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            roleManager()?.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        } else {
            null
        }

    open fun hasContactsPermission(): Boolean = ContactLookup.hasPermission(context)

    private fun roleManager(): RoleManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.getSystemService(RoleManager::class.java) else null
}
