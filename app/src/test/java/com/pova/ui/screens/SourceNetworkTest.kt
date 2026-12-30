package com.pova.ui.screens

import android.app.Application
import android.net.Network
import android.net.NetworkCapabilities
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetwork

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SourceNetworkTest {
    private val wifi = ShadowNetwork.newInstance(1)
    private val phone = ShadowNetwork.newInstance(2)
    private val changes = mutableListOf<Boolean>()
    private val listener = SourceNetworkCallback { changes.add(it) }
    private fun connect(network: Network, transport: Int) {
        listener.onAvailable(network)
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addTransportType(transport)
        listener.onCapabilitiesChanged(network, caps)
    }
    @Test fun switchesBothWays() {
        connect(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        connect(phone, NetworkCapabilities.TRANSPORT_CELLULAR)
        connect(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        assertEquals(listOf(false, true, false), changes)
    }
    @Test fun previousNetworkCannotResetNewChoice() {
        connect(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        connect(phone, NetworkCapabilities.TRANSPORT_CELLULAR)
        listener.onLost(wifi)
        assertEquals(listOf(false, true), changes)
        listener.onLost(phone)
        assertEquals(listOf(false, true, false), changes)
    }
}
