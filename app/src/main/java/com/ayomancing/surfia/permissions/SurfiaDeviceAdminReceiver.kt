package com.ayomancing.surfia.permissions

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context

/**
 * Device admin of Surfia ("Perangkat Admin" on the Perizinan screen). It declares no policies
 * (res/xml/device_admin.xml); while it is active, Surfia can't be uninstalled until the admin is
 * turned off again in Settings. The user activates it on the system's own consent screen.
 */
class SurfiaDeviceAdminReceiver : DeviceAdminReceiver() {
    companion object {
        fun component(context: Context) = ComponentName(context, SurfiaDeviceAdminReceiver::class.java)
    }
}
