package com.ayomancing.surfia.permissions

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.screens.onboarding.PermissionItem

/** The rows of the Perizinan screen, in display order. */
enum class SurfiaPermission { Accessibility, Notification, DeviceAdmin, MediaCapture }

/** What the Perizinan screen shows and does; built by [rememberSurfiaPermissions]. */
class SurfiaPermissionsState internal constructor(
    val items: List<PermissionItem>,
    /** The row whose system screen is open, highlighted until the user comes back. */
    val highlightedIndex: Int?,
    val onClick: (index: Int) -> Unit,
    /** The explanation shown before (or instead of) Settings → Accessibility; null when hidden. */
    val accessibilityGuide: AccessibilityGuide?,
    /** "Buka Pengaturan" on the guide: opens Settings → Accessibility with Surfia highlighted. */
    val onOpenAccessibilitySettings: () -> Unit,
    val onDismissGuide: () -> Unit,
)

/** What the Aksesibilitas guide says. */
enum class AccessibilityGuide {
    /** Surfia's service is installed: step-by-step text, then Settings. */
    Steps,
    /** This build has no accessibility service, so Surfia isn't listed in Settings at all. */
    Unavailable,
}

/**
 * Asks Android for the permissions listed on the Perizinan screen, each through the system's own
 * dialog or Settings page:
 * - **Aksesibilitas**: can't be granted from a dialog, and apps can't open their own service's
 *   page directly (that intent is a system API). So a guide explains the steps first, then opens
 *   Settings → Accessibility with Surfia's entry highlighted. If this build has no accessibility
 *   service, the guide says so instead of opening a list where Surfia isn't shown.
 * - **Notifikasi**: the POST_NOTIFICATIONS dialog on Android 13+; the app's notification settings
 *   on older versions or after the user has refused twice.
 * - **Perangkat Admin**: the system "Activate device admin" screen ([SurfiaDeviceAdminReceiver]).
 * - **Media Capture**: the system screen-capture consent dialog. Android grants this per session
 *   only, so it is shown as on until the app is closed.
 *
 * The real state is read again every time the screen resumes, so a toggle follows what the user
 * did in Settings. Tapping a granted row opens its Settings page, where it can be turned off.
 */
@Composable
fun rememberSurfiaPermissions(): SurfiaPermissionsState {
    val context = LocalContext.current
    val activity = LocalActivity.current

    // Not saved: it is read again from the system on every resume.
    var granted by remember { mutableStateOf(readGranted(context, mediaCapture = false)) }
    var mediaCapture by rememberSaveable { mutableStateOf(false) }
    val prefs = remember(context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var highlighted by rememberSaveable { mutableStateOf<Int?>(null) }
    var guide by rememberSaveable { mutableStateOf<AccessibilityGuide?>(null) }

    fun refresh() {
        granted = readGranted(context, mediaCapture)
    }

    LifecycleResumeEffect(mediaCapture) {
        refresh()
        highlighted = null
        onPauseOrDispose { }
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        prefs.edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply()
        highlighted = null
        refresh()
    }
    val adminLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        highlighted = null
        refresh()
    }
    val mediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        mediaCapture = result.resultCode == Activity.RESULT_OK
        highlighted = null
        granted = readGranted(context, mediaCapture)
    }

    val adminExplanation = stringResource(R.string.perizinan_device_admin_explanation)
    val titles = SurfiaPermission.entries.map { stringResource(it.titleRes) }

    /** Opens a Settings page; falls back to Surfia's app info page, then to a toast. */
    fun open(intent: Intent) {
        for (candidate in listOf(intent, appDetailsSettings(context))) {
            try {
                context.startActivity(candidate)
                return
            } catch (_: ActivityNotFoundException) {
                // Try the next one.
            }
        }
        Toast.makeText(context, R.string.perizinan_settings_missing, Toast.LENGTH_LONG).show()
        highlighted = null
    }

    val onClick: (Int) -> Unit = click@{ index ->
        val permission = SurfiaPermission.entries[index]
        val isGranted = granted[index]
        highlighted = index
        when (permission) {
            SurfiaPermission.Accessibility ->
                guide = if (surfiaAccessibilityService(context) != null) AccessibilityGuide.Steps else AccessibilityGuide.Unavailable
            SurfiaPermission.Notification ->
                if (!isGranted && canShowNotificationDialog(activity, prefs.getBoolean(KEY_NOTIFICATION_ASKED, false))) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    open(notificationSettings(context))
                }
            SurfiaPermission.DeviceAdmin ->
                if (isGranted) {
                    open(Intent(Settings.ACTION_SECURITY_SETTINGS))
                } else {
                    adminLauncher.launch(
                        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, SurfiaDeviceAdminReceiver.component(context))
                            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, adminExplanation),
                    )
                }
            SurfiaPermission.MediaCapture -> {
                val manager = context.getSystemService(MediaProjectionManager::class.java)
                if (manager == null) {
                    highlighted = null
                    return@click
                }
                mediaLauncher.launch(manager.createScreenCaptureIntent())
            }
        }
    }

    return SurfiaPermissionsState(
        items = titles.mapIndexed { i, title -> PermissionItem(title, granted[i]) },
        highlightedIndex = highlighted,
        onClick = onClick,
        accessibilityGuide = guide,
        onOpenAccessibilitySettings = {
            guide = null
            open(accessibilitySettings(surfiaAccessibilityService(context)))
        },
        onDismissGuide = {
            guide = null
            highlighted = null
        },
    )
}

/** Surfia's own accessibility service, if this build declares one. */
fun surfiaAccessibilityService(context: Context): ComponentName? =
    context.getSystemService(AccessibilityManager::class.java)
        ?.installedAccessibilityServiceList
        ?.map { it.resolveInfo.serviceInfo }
        ?.firstOrNull { it.packageName == context.packageName }
        ?.let { ComponentName(it.packageName, it.name) }

/**
 * Settings → Accessibility. With [service], the extras ask the Settings app to scroll to and
 * highlight that entry; Settings apps that don't support them just show the list.
 */
private fun accessibilitySettings(service: ComponentName?): Intent {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    if (service == null) return intent
    val key = service.flattenToString()
    return intent
        .putExtra(EXTRA_FRAGMENT_ARG_KEY, key)
        .putExtra(EXTRA_SHOW_FRAGMENT_ARGUMENTS, Bundle().apply { putString(EXTRA_FRAGMENT_ARG_KEY, key) })
}

// Extras understood by AOSP-based Settings apps to highlight one preference.
private const val EXTRA_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
private const val EXTRA_SHOW_FRAGMENT_ARGUMENTS = ":settings:show_fragment_args"

private const val PREFS = "surfia_permissions"
private const val KEY_NOTIFICATION_ASKED = "notification_asked"

/**
 * Whether the POST_NOTIFICATIONS dialog would still appear. Before the first request there's no
 * rationale yet, so [askedBefore] tells "never asked" apart from "refused for good" (after two
 * refusals Android stops showing the dialog and only Settings can turn notifications on).
 */
private fun canShowNotificationDialog(activity: Activity?, askedBefore: Boolean): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    if (!askedBefore) return true
    return activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
}

private val SurfiaPermission.titleRes: Int
    get() = when (this) {
        SurfiaPermission.Accessibility -> R.string.perizinan_accessibility
        SurfiaPermission.Notification -> R.string.perizinan_notification
        SurfiaPermission.DeviceAdmin -> R.string.perizinan_device_admin
        SurfiaPermission.MediaCapture -> R.string.perizinan_media_capture
    }

/** Granted flags in [SurfiaPermission] order. Media capture can't be queried, so it is passed in. */
private fun readGranted(context: Context, mediaCapture: Boolean): List<Boolean> =
    SurfiaPermission.entries.map {
        when (it) {
            SurfiaPermission.Accessibility -> isAccessibilityEnabled(context)
            SurfiaPermission.Notification -> areNotificationsAllowed(context)
            SurfiaPermission.DeviceAdmin -> isDeviceAdminActive(context)
            SurfiaPermission.MediaCapture -> mediaCapture
        }
    }

/** True when one of Surfia's accessibility services is switched on in Settings. */
fun isAccessibilityEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    return enabled.split(':').any { it.substringBefore('/') == context.packageName }
}

fun areNotificationsAllowed(context: Context): Boolean {
    val permissionOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return permissionOk && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

fun isDeviceAdminActive(context: Context): Boolean =
    context.getSystemService(DevicePolicyManager::class.java)
        ?.isAdminActive(SurfiaDeviceAdminReceiver.component(context)) == true

private fun notificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

private fun appDetailsSettings(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
