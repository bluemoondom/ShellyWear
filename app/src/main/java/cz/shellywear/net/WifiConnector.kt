package cz.shellywear.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address

sealed interface WifiState {
    data object Idle : WifiState
    data object Connecting : WifiState
    data class Connected(val network: Network) : WifiState
    data object Unavailable : WifiState
}

/**
 * Hodinky s Wear OS posílají data běžně přes Bluetooth do telefonu a odtud na internet.
 * K zařízením Shelly v domácí síti se ale dostaneme jen přímo přes Wi-Fi, proto si ji
 * výslovně vyžádáme a celý proces na ni navážeme. Po odchodu z aplikace ji uvolníme,
 * aby hodinky zbytečně nevybíjely baterii.
 */
class WifiConnector(context: Context) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)

    private val _state = MutableStateFlow<WifiState>(WifiState.Idle)
    val state: StateFlow<WifiState> = _state.asStateFlow()

    @Volatile
    private var callback: ConnectivityManager.NetworkCallback? = null

    @Synchronized
    fun acquire() {
        if (callback != null) return
        _state.value = WifiState.Connecting
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                cm.bindProcessToNetwork(network)
                _state.value = WifiState.Connected(network)
            }

            override fun onLost(network: Network) {
                cm.bindProcessToNetwork(null)
                _state.value = WifiState.Connecting
            }

            override fun onUnavailable() {
                callback = null
                _state.value = WifiState.Unavailable
            }
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        callback = cb
        try {
            cm.requestNetwork(request, cb, TIMEOUT_MS)
        } catch (e: RuntimeException) {
            callback = null
            _state.value = WifiState.Unavailable
        }
    }

    @Synchronized
    fun release() {
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null
        cm.bindProcessToNetwork(null)
        _state.value = WifiState.Idle
    }

    fun retry() {
        release()
        acquire()
    }

    /** IPv4 adresa hodinek v domácí Wi-Fi a délka prefixu sítě (např. 24). */
    fun localIpv4(): Pair<Inet4Address, Int>? {
        val network = (state.value as? WifiState.Connected)?.network ?: return null
        val lp = cm.getLinkProperties(network) ?: return null
        val la = lp.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
        return (la.address as Inet4Address) to la.prefixLength
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
    }
}
