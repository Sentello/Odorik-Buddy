package com.odorik.odorikbuddy.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.odorik.odorikbuddy.BuildConfig
import java.security.MessageDigest

/**
 * Whether this install is the user's own build (forum APK) or someone else's, e.g. F-Droid,
 * which signs with its own key. Only own builds may point users to the forum for updates:
 * an F-Droid install cannot be updated with the forum APK (different signature).
 */
object BuildSource {

    /** SHA-256 of the certificate the forum APKs are signed with (CN=odorikbuddy). */
    internal const val OWN_CERT_SHA256 =
        "ba99d40f3a0892b31670d2410155c7e216811ef652388f3a6c1862dd2af6a0f3"

    @Volatile private var cached: Boolean? = null

    fun isOwnBuild(context: Context): Boolean {
        // Debug builds are signed with the debug key; count them as own so the update
        // notices can still be tested.
        if (BuildConfig.DEBUG) return true
        cached?.let { return it }
        val own = signingCertDigests(context).any { it == OWN_CERT_SHA256 }
        cached = own
        return own
    }

    internal fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Suppress("DEPRECATION")
    private fun signingCertDigests(context: Context): List<String> = try {
        val pm = context.packageManager
        val name = context.packageName
        val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            when {
                info == null -> null
                info.hasMultipleSigners() -> info.apkContentsSigners
                else -> info.signingCertificateHistory
            }
        } else {
            pm.getPackageInfo(name, PackageManager.GET_SIGNATURES).signatures
        }
        certs.orEmpty().map { sha256Hex(it.toByteArray()) }
    } catch (e: Exception) {
        emptyList()
    }
}
