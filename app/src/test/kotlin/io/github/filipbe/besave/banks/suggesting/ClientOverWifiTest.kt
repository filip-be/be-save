package io.github.filipbe.besave.banks.suggesting

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
class ClientOverWifiTest {
    @Test
    fun `sends requests only over Wi-Fi that costs nothing extra`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        fun isAllowed(transport: Int, isFree: Boolean): Boolean {
            val capabilities = ShadowNetworkCapabilities.newInstance()
            shadowOf(capabilities).addTransportType(transport)
            if (isFree) shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, capabilities)
            return clientOverWifi(context) != null
        }

        assertEquals(true, isAllowed(NetworkCapabilities.TRANSPORT_WIFI, isFree = true))
        assertEquals(false, isAllowed(NetworkCapabilities.TRANSPORT_WIFI, isFree = false))
        assertEquals(false, isAllowed(NetworkCapabilities.TRANSPORT_CELLULAR, isFree = true))
        shadowOf(connectivity).setDefaultNetworkActive(false)
        shadowOf(connectivity).setActiveNetworkInfo(null)
        assertEquals(null, clientOverWifi(context))
    }
}
