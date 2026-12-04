package com.arfood.demo.ar

import android.app.Activity
import android.content.Context
import com.google.ar.core.ArCoreApk
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import kotlinx.coroutines.delay

/** Represents whether this device can run ARCore right now, needs an install, or must use 3D fallback. */
sealed interface ARCoreStatus {
    data object Checking : ARCoreStatus
    data object SupportedInstalled : ARCoreStatus
    data object NeedsInstall : ARCoreStatus
    data class Unsupported(val reason: String) : ARCoreStatus
}

/** Result of triggering the Google Play Services for AR install/update flow. */
sealed interface ARCoreInstallResult {
    data object Installed : ARCoreInstallResult
    data object InstallRequested : ARCoreInstallResult
    data object UserDeclined : ARCoreInstallResult
    data class Unsupported(val reason: String) : ARCoreInstallResult
    data class Failed(val reason: String) : ARCoreInstallResult
}

/**
 * Checks ARCore availability, waiting through transient `UNKNOWN_CHECKING` responses up to ~2.5s.
 */
suspend fun checkARCoreStatus(context: Context): ARCoreStatus {
    val apk = ArCoreApk.getInstance()
    repeat(12) {
        val availability = runCatching { apk.checkAvailability(context) }
            .getOrElse { err ->
                return ARCoreStatus.Unsupported(err.localizedMessage ?: "ARCore check failed.")
            }
        if (!availability.isTransient) {
            return when (availability) {
                ArCoreApk.Availability.SUPPORTED_INSTALLED -> ARCoreStatus.SupportedInstalled
                ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED,
                ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD -> ARCoreStatus.NeedsInstall
                ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE ->
                    ARCoreStatus.Unsupported("This device does not support ARCore.")
                else -> ARCoreStatus.Unsupported("AR is unavailable on this device ($availability).")
            }
        }
        delay(220L)
    }
    return ARCoreStatus.Unsupported("Timed out checking ARCore availability.")
}

/**
 * Requests installation or update of Google Play Services for AR.
 */
fun requestARCoreInstall(activity: Activity, userRequestedInstall: Boolean): ARCoreInstallResult {
    return try {
        when (ArCoreApk.getInstance().requestInstall(activity, userRequestedInstall)) {
            ArCoreApk.InstallStatus.INSTALLED -> ARCoreInstallResult.Installed
            ArCoreApk.InstallStatus.INSTALL_REQUESTED -> ARCoreInstallResult.InstallRequested
        }
    } catch (_: UnavailableUserDeclinedInstallationException) {
        ARCoreInstallResult.UserDeclined
    } catch (_: UnavailableDeviceNotCompatibleException) {
        ARCoreInstallResult.Unsupported("This device is not compatible with ARCore.")
    } catch (_: UnavailableArcoreNotInstalledException) {
        ARCoreInstallResult.Failed("Google Play Services for AR is not installed.")
    } catch (_: UnavailableApkTooOldException) {
        ARCoreInstallResult.Failed("Google Play Services for AR needs an update.")
    } catch (_: UnavailableSdkTooOldException) {
        ARCoreInstallResult.Unsupported("This app requires a newer ARCore SDK.")
    } catch (t: Throwable) {
        ARCoreInstallResult.Failed(t.localizedMessage ?: "Failed to install ARCore.")
    }
}

