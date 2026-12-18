package app.pwhs.blockads.service.callblock

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import timber.log.Timber

internal object ContactLookup {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Android already skips screening for contacts; this second check covers
     * phones that do not. Without the permission it trusts the system.
     */
    fun isContact(context: Context, number: String): Boolean {
        if (number.isEmpty() || !hasPermission(context)) return false
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
                ?.use { it.moveToFirst() } ?: false
        }.onFailure { Timber.w(it, "Contact lookup failed") }.getOrDefault(false)
    }
}
