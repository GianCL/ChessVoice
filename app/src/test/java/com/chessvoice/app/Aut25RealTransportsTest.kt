package com.chessvoice.app

import android.Manifest
import android.os.Build
import com.chessvoice.app.core.sync.BluetoothPermissionHelper
import com.chessvoice.app.core.sync.LanWifiTransportAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut25RealTransportsTest {

    @Test
    fun bluetoothRequiredPermissionsRespectAndroid12Boundary() {
        assertTrue(BluetoothPermissionHelper.requiredPermissionsForSdk(Build.VERSION_CODES.R).isEmpty())
        val api31 = BluetoothPermissionHelper.requiredPermissionsForSdk(Build.VERSION_CODES.S)
        assertTrue(Manifest.permission.BLUETOOTH_CONNECT in api31)
        assertTrue(Manifest.permission.BLUETOOTH_SCAN in api31)
    }

    @Test
    fun lanHostPortParsingHandlesDefaultsAndRejectsEmpty() {
        assertEquals("192.168.1.42" to 48787, LanWifiTransportAdapter.parseHostPort("192.168.1.42", 48787))
        assertEquals("192.168.1.42" to 9090, LanWifiTransportAdapter.parseHostPort("192.168.1.42:9090", 48787))
        assertNull(LanWifiTransportAdapter.parseHostPort("   ", 48787))
    }
}
