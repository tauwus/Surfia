package com.ayomancing.surfia.data

import android.content.Context
import androidx.core.content.edit
import com.ayomancing.surfia.data.model.DeviceRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** This device's role, stored in SharedPreferences as "parent" or "child:<childId>", and the intro flag. */
class SharedPrefsDeviceSession(context: Context) : DeviceSession {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _role = MutableStateFlow(decodeDeviceRole(prefs.getString(KEY_ROLE, null)))
    override val role: StateFlow<DeviceRole?> = _role.asStateFlow()

    override fun setRole(role: DeviceRole?) {
        prefs.edit {
            if (role == null) remove(KEY_ROLE) else putString(KEY_ROLE, encodeDeviceRole(role))
        }
        _role.value = role
    }

    override val onboardingDone: Boolean get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

    override fun completeOnboarding() {
        prefs.edit { putBoolean(KEY_ONBOARDING_DONE, true) }
    }

    private companion object {
        const val PREFS = "surfia_session"
        const val KEY_ROLE = "role"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
    }
}

private const val CHILD_PREFIX = "child:"

internal fun encodeDeviceRole(role: DeviceRole): String = when (role) {
    DeviceRole.Parent -> "parent"
    is DeviceRole.ChildDevice -> CHILD_PREFIX + role.childId
}

/** Null for a missing or unknown value. */
internal fun decodeDeviceRole(value: String?): DeviceRole? = when {
    value == "parent" -> DeviceRole.Parent
    value != null && value.startsWith(CHILD_PREFIX) && value.length > CHILD_PREFIX.length ->
        DeviceRole.ChildDevice(value.removePrefix(CHILD_PREFIX))
    else -> null
}
