package cz.shellywear.ui

import cz.shellywear.R
import android.content.Context
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.shellywear.ShellyWearApp
import cz.shellywear.data.Device
import cz.shellywear.data.DeviceState
import cz.shellywear.data.Scanner
import cz.shellywear.net.ShellyHttpException
import cz.shellywear.net.WifiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ScanUi {
    data object Idle : ScanUi
    /** progress = null → zjišťuji podrobnosti o nalezených zařízeních */
    data class Running(val progress: Float?) : ScanUi
    data class Done(val message: String) : ScanUi
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val app: Application = app
    private val shellyApp = app as ShellyWearApp

    private fun str(id: Int, vararg args: Any): String = app.getString(id, *args)
    private val repo = shellyApp.repo
    private val api = shellyApp.api

    val wifi: StateFlow<WifiState> = shellyApp.wifi.state

    private val _devices = MutableStateFlow(repo.load())
    val devices: StateFlow<List<Device>> = _devices.asStateFlow()

    private val _states = MutableStateFlow<Map<String, DeviceState>>(emptyMap())
    val states: StateFlow<Map<String, DeviceState>> = _states.asStateFlow()

    private val _scan = MutableStateFlow<ScanUi>(ScanUi.Idle)
    val scan: StateFlow<ScanUi> = _scan.asStateFlow()

    /** Průběh propojování teploměru Plus H&T se zásuvkou. */
    private val _link = MutableStateFlow<ScanUi>(ScanUi.Idle)
    val link: StateFlow<ScanUi> = _link.asStateFlow()

    private val _hasPassword = MutableStateFlow(repo.password != null)
    val hasPassword: StateFlow<Boolean> = _hasPassword.asStateFlow()

    /** Rozpracované příkazy podle id zařízení (kvůli zpoždění/odfiltrování rychlých změn). */
    private val pending = HashMap<String, Job>()

    // ------------------------------------------------------------------ obnovování

    suspend fun pollLoop() {
        wifi.collectLatest { st ->
            if (st is WifiState.Connected) {
                while (true) {
                    refreshAllNow()
                    delay(POLL_MS)
                }
            }
        }
    }

    fun refreshNow() {
        viewModelScope.launch { refreshAllNow() }
    }

    fun refresh(d: Device) {
        viewModelScope.launch { refreshOne(d) }
    }

    fun refreshId(id: String) {
        _devices.value.firstOrNull { it.id == id }?.let { refresh(it) }
    }

    private suspend fun refreshAllNow() = coroutineScope {
        _devices.value.forEach { d -> launch { refreshOne(d) } }
    }

    private suspend fun refreshOne(d: Device) {
        val s = try {
            api.readState(d)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DeviceState.Offline(e.describe(app))
        }
        // Během rozpracovaného příkazu nepřepisujeme stav, který uživatel právě nastavil.
        if (pending[d.id]?.isActive == true) return
        put(d.id, s)
    }

    fun retryWifi() {
        shellyApp.wifi.retry()
    }

    // ------------------------------------------------------------------ zásuvky

    fun setSwitch(d: Device, on: Boolean) {
        val cur = _states.value[d.id] as? DeviceState.Plug
        put(d.id, DeviceState.Plug(on, cur?.powerW?.takeIf { on }))
        command(d) {
            api.setSwitch(d, on)
            delay(700) // zásuvka chvíli měří příkon
            api.readState(d)
        }
    }

    // ------------------------------------------------------------------ světla

    fun setLightOn(d: Device, on: Boolean) {
        (_states.value[d.id] as? DeviceState.Lamp)?.let { put(d.id, it.copy(on = on)) }
        command(d) {
            api.setLightOn(d, on)
            delay(400)
            api.readState(d)
        }
    }

    /** Relativní změna jasu (korunka hodinek, tlačítka +/−). */
    fun adjustLevel(d: Device, delta: Int) {
        val l = _states.value[d.id] as? DeviceState.Lamp ?: return
        if (!l.on && delta < 0) return
        setLevel(d, l.level + delta)
    }

    fun setLevel(d: Device, level: Int) {
        val l = _states.value[d.id] as? DeviceState.Lamp ?: return
        val v = level.coerceIn(1, 100)
        put(d.id, if (l.colorMode) l.copy(on = true, gain = v) else l.copy(on = true, brightness = v))
        val colorMode = l.colorMode
        command(d, debounceMs = 250) {
            api.setLevel(d, v, colorMode)
            null
        }
    }

    fun setHue(d: Device, hue: Float) {
        val l = _states.value[d.id] as? DeviceState.Lamp ?: return
        val rgb = hueToRgb(hue)
        val gain = (if (l.colorMode) l.gain else l.brightness).coerceIn(1, 100)
        put(d.id, l.copy(on = true, colorMode = true, red = rgb[0], green = rgb[1], blue = rgb[2], gain = gain))
        command(d, debounceMs = 300) { api.setColor(d, rgb[0], rgb[1], rgb[2], gain) }
    }

    fun setWhite(d: Device, tempK: Int) {
        val l = _states.value[d.id] as? DeviceState.Lamp ?: return
        val bri = (if (l.colorMode) l.gain else l.brightness).coerceIn(1, 100)
        put(d.id, l.copy(on = true, colorMode = false, tempK = tempK, brightness = bri))
        command(d) { api.setWhite(d, tempK, bri) }
    }

    // ------------------------------------------------------------------ nastavení

    fun startScan() {
        if (_scan.value is ScanUi.Running) return
        val local = shellyApp.wifi.localIpv4()
        if (local == null) {
            _scan.value = ScanUi.Done(str(R.string.not_on_wifi))
            return
        }
        viewModelScope.launch {
            _scan.value = ScanUi.Running(0f)
            val probes = Scanner(api).scan(local.first, local.second) { _scan.value = ScanUi.Running(it) }
            _scan.value = ScanUi.Running(null)

            var locked = 0
            val found = mutableListOf<Device>()
            for (p in probes) {
                try {
                    found += api.identify(p)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ShellyHttpException) {
                    if (e.code == 401) locked++
                } catch (e: Exception) {
                    // zařízení se nepodařilo přečíst – přeskočíme ho
                }
            }
            val added = merge(found)
            _scan.value = ScanUi.Done(buildString {
                append(str(R.string.scan_result, probes.size, added))
                if (locked > 0) append(" ").append(str(R.string.scan_locked, locked))
            })
            refreshAllNow()
        }
    }

    fun addByIp(text: String) {
        val ip = text.trim()
        if (!IP_RE.matches(ip)) {
            _scan.value = ScanUi.Done(str(R.string.invalid_ip, ip))
            return
        }
        viewModelScope.launch {
            _scan.value = ScanUi.Running(null)
            val p = api.probe(ip)
            if (p == null) {
                _scan.value = ScanUi.Done(str(R.string.no_shelly_at, ip))
                return@launch
            }
            val msg = try {
                val added = merge(api.identify(p))
                str(R.string.added_n, added)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                str(R.string.read_failed, e.describe(app))
            }
            _scan.value = ScanUi.Done(msg)
            refreshAllNow()
        }
    }

    fun setPassword(text: String) {
        val pw = text.takeIf { it.isNotBlank() }
        repo.password = pw
        api.password = pw
        _hasPassword.value = pw != null
        refreshNow()
    }

    fun resetLink() {
        if (_link.value !is ScanUi.Running) _link.value = ScanUi.Idle
    }

    /** Nastaví teploměru Plus H&T ukládání hodnot do vybrané zásuvky Gen2/Gen3. */
    fun linkHt(sensorId: String, plugId: String) {
        if (_link.value is ScanUi.Running) return
        val ht = device(sensorId) ?: return
        val plug = device(plugId) ?: return
        val htIp = ht.htIp ?: ht.ip
        viewModelScope.launch {
            _link.value = ScanUi.Running(null)
            _link.value = try {
                val prefix = api.linkHtToPlug(htIp, ht.mac, plug)
                val linked = ht.copy(
                    ip = plug.ip,
                    gen = plug.gen,
                    direct = false,
                    kvsPrefix = prefix,
                    htIp = htIp,
                    storeId = plug.id,
                )
                saveDevices(_devices.value.map { if (it.id == ht.id) linked else it })
                refreshOne(linked)
                ScanUi.Done(str(R.string.link_done, plug.name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val why = if (e is ShellyHttpException) e.describe(app) else str(R.string.ht_not_responding)
                ScanUi.Done(str(R.string.link_failed, why))
            }
        }
    }

    fun device(id: String): Device? = _devices.value.firstOrNull { it.id == id }

    fun rename(id: String, name: String) {
        val n = name.trim().takeIf { it.isNotEmpty() } ?: return
        saveDevices(_devices.value.map { if (it.id == id) it.copy(name = n) else it })
    }

    fun remove(id: String) {
        saveDevices(_devices.value.filterNot { it.id == id })
        _states.update { it - id }
    }

    // ------------------------------------------------------------------ interní

    /** Sloučí nalezená zařízení se seznamem; u známých aktualizuje IP, ponechá název. */
    private fun merge(found: List<Device>): Int {
        val current = LinkedHashMap<String, Device>()
        _devices.value.forEach { current[it.id] = it }
        var added = 0
        for (f in found) {
            val old = current[f.id]
            when {
                old == null -> {
                    current[f.id] = f
                    added++
                }
                // Propojený teploměr, který se zrovna probudil: jen aktualizujeme jeho IP.
                old.kvsPrefix != null && f.direct -> current[f.id] = old.copy(htIp = f.ip)
                else -> current[f.id] = f.copy(name = old.name)
            }
        }
        // Propojeným teploměrům aktualizujeme IP zásuvky, kdyby se změnila.
        for (dev in current.values.toList()) {
            val plug = dev.storeId?.let { current[it] } ?: continue
            if (plug.ip != dev.ip) current[dev.id] = dev.copy(ip = plug.ip)
        }
        saveDevices(current.values.toList())
        return added
    }

    private fun saveDevices(list: List<Device>) {
        val sorted = list.sortedWith(compareBy<Device>({ it.kind.order }, { it.name.lowercase() }))
        _devices.value = sorted
        repo.save(sorted)
    }

    private fun put(id: String, s: DeviceState) {
        _states.update { it + (id to s) }
    }

    private fun command(d: Device, debounceMs: Long = 0, block: suspend () -> DeviceState?) {
        pending[d.id]?.cancel()
        pending[d.id] = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            try {
                block()?.let { put(d.id, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val s = try {
                    api.readState(d)
                } catch (e2: CancellationException) {
                    throw e2
                } catch (e2: Exception) {
                    DeviceState.Offline(e.describe(app))
                }
                put(d.id, s)
            }
        }
    }

    private companion object {
        const val POLL_MS = 20_000L
        val IP_RE = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")
    }
}

/** Srozumitelný popis chyby v jazyce hodinek. */
fun Throwable.describe(ctx: Context): String = when (this) {
    is ShellyHttpException -> when (reason) {
        ShellyHttpException.Reason.PASSWORD_REQUIRED -> ctx.getString(R.string.err_password_required)
        ShellyHttpException.Reason.WRONG_PASSWORD -> ctx.getString(R.string.err_wrong_password)
        ShellyHttpException.Reason.DEVICE -> detail ?: ctx.getString(R.string.err_device, code)
    }
    is java.net.SocketTimeoutException -> ctx.getString(R.string.err_timeout)
    is java.net.ConnectException, is java.net.NoRouteToHostException -> ctx.getString(R.string.err_unreachable)
    is org.json.JSONException -> ctx.getString(R.string.err_invalid)
    else -> ctx.getString(R.string.err_unreachable)
}

fun hueToRgb(hue: Float): IntArray {
    val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
    return intArrayOf(
        android.graphics.Color.red(c),
        android.graphics.Color.green(c),
        android.graphics.Color.blue(c),
    )
}
