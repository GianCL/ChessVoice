package com.chessvoice.app

import com.chessvoice.app.core.sync.LanWifiTransportAdapter
import com.chessvoice.core.data.MatchTransportMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class Aut25RealTransportsTest {

    @Test
    fun bluetoothIsRemovedFromTwoPlayerTransports() {
        assertFalse(MatchTransportMode.entries.any { it.name.contains("BLUETOOTH", ignoreCase = true) })
        assertEquals(3, MatchTransportMode.entries.size)
    }

    @Test
    fun lanHostPortParsingHandlesDefaultsAndRejectsEmpty() {
        assertEquals("192.168.1.42" to 48787, LanWifiTransportAdapter.parseHostPort("192.168.1.42", 48787))
        assertEquals("192.168.1.42" to 9090, LanWifiTransportAdapter.parseHostPort("192.168.1.42:9090", 48787))
        assertNull(LanWifiTransportAdapter.parseHostPort("   ", 48787))
    }
}
