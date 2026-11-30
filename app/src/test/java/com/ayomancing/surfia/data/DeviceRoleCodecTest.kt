package com.ayomancing.surfia.data

import com.ayomancing.surfia.data.model.DeviceRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceRoleCodecTest {

    @Test
    fun encodesRoles() {
        assertEquals("parent", encodeDeviceRole(DeviceRole.Parent))
        assertEquals("child:budi", encodeDeviceRole(DeviceRole.ChildDevice("budi")))
    }

    @Test
    fun decodesWhatItEncodes() {
        listOf(DeviceRole.Parent, DeviceRole.ChildDevice("budi"), DeviceRole.ChildDevice("a:b")).forEach {
            assertEquals(it, decodeDeviceRole(encodeDeviceRole(it)))
        }
    }

    @Test
    fun unknownValuesDecodeToNull() {
        assertNull(decodeDeviceRole(null))
        assertNull(decodeDeviceRole(""))
        assertNull(decodeDeviceRole("child:"))
        assertNull(decodeDeviceRole("admin"))
    }
}
