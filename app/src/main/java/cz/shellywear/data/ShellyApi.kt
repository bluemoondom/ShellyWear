package cz.shellywear.data

import cz.shellywear.R
import android.content.Context
import cz.shellywear.net.ShellyHttp
import cz.shellywear.net.ShellyHttpException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Ovládání zařízení Shelly přes jejich lokální HTTP API.
 *
 * Gen1 (Plug S, Color Bulb, Vintage):
 *   /relay/0?turn=on|off, /status, /light/0?turn=…&mode=color|white&red=…&gain=…&temp=…&brightness=…
 * Gen2/Gen3 (Plus Plug S, Plug S Gen3 …):
 *   /rpc/Switch.Set?id=0&on=true, /rpc/Switch.GetStatus?id=0, /rpc/Shelly.GetStatus
 * BLU teploměr přes bránu (Gen2/Gen3 zařízení s Bluetooth):
 *   komponenty bthomesensor:<id> (hodnota) a BTHomeSensor.GetConfig (obj_id = co měří).
 */
class ShellyApi(private val http: ShellyHttp, context: Context) {
    private val res = context.applicationContext.resources


    /** Společné heslo pro zařízení s přihlášením (nebo null). */
    @Volatile
    var password: String? = null

    data class Probe(
        val ip: String,
        val gen: Int,
        val mac: String,
        val model: String,
        val name: String?,
        val auth: Boolean,
    )

    // ------------------------------------------------------------------ rozpoznání

    /** Zjistí, zda na dané IP běží Shelly (endpoint /shelly nepotřebuje heslo). */
    suspend fun probe(ip: String, quick: Boolean = false): Probe? {
        val j = try {
            http.get(ip, "/shelly", quick = quick)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        val gen = when {
            j.has("gen") -> j.optInt("gen", 2)
            j.has("type") -> 1
            else -> return null
        }
        val mac = (j.str("mac") ?: ip).lowercase()
        return if (gen == 1) {
            Probe(ip, 1, mac, j.str("type") ?: "Shelly", null, j.optBoolean("auth"))
        } else {
            Probe(ip, gen, mac, j.str("app") ?: j.str("model") ?: "Shelly", j.str("name"), j.optBoolean("auth_en"))
        }
    }

    /** Z rozpoznaného zařízení vytvoří položky pro aplikaci. */
    suspend fun identify(p: Probe): List<Device> =
        if (p.gen == 1) identifyGen1(p) else identifyGen2(p)

    private suspend fun identifyGen1(p: Probe): List<Device> {
        val settings = http.get(p.ip, "/settings", gen = 1, password = password)
        val type = p.model.uppercase()
        val name = settings.str("name") ?: "${gen1Label(type)} (.${p.ip.substringAfterLast('.')})"
        return when {
            type.startsWith("SHCB") ->
                listOf(Device("${p.mac}-light0", name, p.ip, 1, Kind.COLOR_BULB))

            type.startsWith("SHVIN") || type.startsWith("SHBDUO") || type.startsWith("SHDM") ->
                listOf(Device("${p.mac}-light0", name, p.ip, 1, Kind.DIMMER))

            else -> {
                val relays = settings.optJSONArray("relays")
                val count = relays?.length() ?: 0
                (0 until count).map { ch ->
                    val relayName = relays?.optJSONObject(ch)?.str("name")
                    val n = when {
                        count == 1 -> name
                        relayName != null -> relayName
                        else -> "$name ${ch + 1}"
                    }
                    Device("${p.mac}-relay$ch", n, p.ip, 1, Kind.SWITCH, channel = ch)
                }
            }
        }
    }

    private suspend fun identifyGen2(p: Probe): List<Device> {
        val st = rpc(p.ip, "Shelly.GetStatus")
        val cfg = rpc(p.ip, "Shelly.GetConfig")
        val devName = p.name
            ?: cfg.optJSONObject("sys")?.optJSONObject("device")?.str("name")
            ?: "${p.model} (.${p.ip.substringAfterLast('.')})"
        val out = mutableListOf<Device>()

        val switches = st.componentIds("switch")
        for (ch in switches) {
            val chName = cfg.optJSONObject("switch:$ch")?.str("name")
            val n = when {
                switches.size == 1 -> p.name ?: chName ?: devName
                chName != null -> chName
                else -> "$devName ${ch + 1}"
            }
            out += Device("${p.mac}-switch$ch", n, p.ip, p.gen, Kind.SWITCH, channel = ch)
        }

        val lights = st.componentIds("light")
        for (ch in lights) {
            val chName = cfg.optJSONObject("light:$ch")?.str("name")
            val n = if (lights.size == 1) devName else chName ?: "$devName ${ch + 1}"
            out += Device("${p.mac}-light$ch", n, p.ip, p.gen, Kind.DIMMER, channel = ch)
        }

        // Wi-Fi teploměr Plus H&T (najde se jen tehdy, když je zrovna vzhůru).
        if (st.has("temperature:0") && st.has("humidity:0") && switches.isEmpty() && lights.isEmpty()) {
            out += Device("${p.mac}-ht", devName, p.ip, p.gen, Kind.SENSOR, direct = true)
        }

        out += findBluSensors(p, st)
        return out
    }

    /** Najde Bluetooth teploměry (např. BLU H&T), pro které je toto zařízení bránou. */
    private suspend fun findBluSensors(p: Probe, st: JSONObject): List<Device> {
        val sensorIds = st.componentIds("bthomesensor")
        if (sensorIds.isEmpty()) return emptyList()

        val devByAddr = mutableMapOf<String, Pair<Int, String?>>()
        for (id in st.componentIds("bthomedevice")) {
            val c = runCatching { rpc(p.ip, "BTHomeDevice.GetConfig", mapOf("id" to "$id")) }.getOrNull() ?: continue
            val addr = c.str("addr")?.lowercase() ?: continue
            devByAddr[addr] = id to c.str("name")
        }

        class Acc(var temp: Int? = null, var hum: Int? = null, var name: String? = null)
        val byAddr = linkedMapOf<String, Acc>()
        for (id in sensorIds) {
            val c = runCatching { rpc(p.ip, "BTHomeSensor.GetConfig", mapOf("id" to "$id")) }.getOrNull() ?: continue
            val addr = c.str("addr")?.lowercase() ?: continue
            val acc = byAddr.getOrPut(addr) { Acc() }
            when (c.optInt("obj_id", -1)) {
                in OBJ_TEMPERATURE -> if (acc.temp == null) acc.temp = id
                in OBJ_HUMIDITY -> if (acc.hum == null) acc.hum = id
            }
            if (acc.name == null) acc.name = c.str("name")
        }

        var unnamed = 0
        return byAddr.filter { it.value.temp != null || it.value.hum != null }.map { (addr, acc) ->
            val dev = devByAddr[addr]
            val name = dev?.second ?: acc.name ?: run {
                unnamed++
                if (unnamed == 1) res.getString(R.string.default_sensor) else res.getString(R.string.default_sensor_n, unnamed)
            }
            Device(
                id = "${p.mac}-bth-${addr.replace(":", "")}",
                name = name,
                ip = p.ip,
                gen = p.gen,
                kind = Kind.SENSOR,
                tempComp = acc.temp,
                humComp = acc.hum,
                bthDevComp = dev?.first,
            )
        }
    }

    // ------------------------------------------------------------------ čtení stavu

    suspend fun readState(d: Device): DeviceState = when (d.kind) {
        Kind.SWITCH -> readSwitch(d)
        Kind.DIMMER, Kind.COLOR_BULB -> readLight(d)
        Kind.SENSOR -> readSensor(d)
    }

    private suspend fun readSwitch(d: Device): DeviceState.Plug =
        if (d.gen == 1) {
            val s = gen1(d, "/status")
            val relay = s.optJSONArray("relays")?.optJSONObject(d.channel)
            val power = s.optJSONArray("meters")?.optJSONObject(d.channel)?.doubleOrNull("power")
            DeviceState.Plug(relay?.optBoolean("ison") ?: false, power)
        } else {
            val s = rpc(d.ip, "Switch.GetStatus", mapOf("id" to "${d.channel}"))
            DeviceState.Plug(s.optBoolean("output"), s.doubleOrNull("apower"))
        }

    private suspend fun readLight(d: Device): DeviceState.Lamp =
        if (d.gen == 1) {
            parseGen1Light(gen1(d, "/light/${d.channel}"), d.kind)
        } else {
            val s = rpc(d.ip, "Light.GetStatus", mapOf("id" to "${d.channel}"))
            DeviceState.Lamp(
                on = s.optBoolean("output"),
                supportsColor = false,
                colorMode = false,
                brightness = s.optInt("brightness", 100),
                gain = 100, red = 255, green = 255, blue = 255, tempK = 4000,
            )
        }

    private fun parseGen1Light(j: JSONObject, kind: Kind) = DeviceState.Lamp(
        on = j.optBoolean("ison"),
        supportsColor = kind == Kind.COLOR_BULB,
        colorMode = kind == Kind.COLOR_BULB && j.optString("mode") == "color",
        brightness = j.optInt("brightness", 100),
        gain = j.optInt("gain", 100),
        red = j.optInt("red", 255),
        green = j.optInt("green", 255),
        blue = j.optInt("blue", 255),
        tempK = j.optInt("temp", 4000),
    )

    private suspend fun readSensor(d: Device): DeviceState.Climate {
        if (d.kvsPrefix != null) return readStoredClimate(d.ip, d.kvsPrefix)
        val st = rpc(d.ip, "Shelly.GetStatus")
        if (d.direct) {
            return DeviceState.Climate(
                tempC = st.optJSONObject("temperature:0")?.doubleOrNull("tC"),
                humidity = st.optJSONObject("humidity:0")?.doubleOrNull("rh"),
                battery = st.optJSONObject("devicepower:0")?.optJSONObject("battery")?.intOrNull("percent"),
                ageSec = 0,
            )
        }
        val now = st.optJSONObject("sys")?.longOrNull("unixtime")
        val t = d.tempComp?.let { st.optJSONObject("bthomesensor:$it") }
        val h = d.humComp?.let { st.optJSONObject("bthomesensor:$it") }
        val dev = d.bthDevComp?.let { st.optJSONObject("bthomedevice:$it") }
        val last = listOfNotNull(t?.doubleOrNull("last_updated_ts"), h?.doubleOrNull("last_updated_ts")).maxOrNull()
        val age = if (now != null && last != null) (now - last.toLong()).coerceAtLeast(0) else null
        return DeviceState.Climate(
            tempC = t?.doubleOrNull("value"),
            humidity = h?.doubleOrNull("value"),
            battery = dev?.intOrNull("battery"),
            ageSec = age,
        )
    }

    // ------------------------------------------------------------------ Plus H&T přes zásuvku

    /**
     * Wi-Fi teploměr Plus H&T většinu času spí a nedá se přečíst. Nastavíme mu proto
     * webhooky: při každé změně teploty/vlhkosti zapíše hodnoty do paměti (KVS)
     * zásuvky Gen2/Gen3, která je stále zapnutá. Hodinky pak čtou ze zásuvky.
     *
     * Teploměr musí být při volání vzhůru (krátký stisk tlačítka = 3 minuty).
     * Vrací prefix klíčů v KVS.
     */
    suspend fun linkHtToPlug(htIp: String, htMac: String, plug: Device): String {
        require(plug.gen >= 2) { "The plug must be Gen2 or Gen3" }
        // Prefix "domov_" zůstává kvůli teploměrům propojeným se starší verzí (dříve „Domov“).
        val prefix = "domov_" + htMac.takeLast(6)

        // 1) Je teploměr vzhůru? (zároveň si vezmeme aktuální hodnoty)
        val st = rpc(htIp, "Shelly.GetStatus")

        // 2) Smažeme webhooky, které jsme vytvořili dříve.
        val hooks = rpc(htIp, "Webhook.List").optJSONArray("hooks")
        if (hooks != null) {
            for (i in 0 until hooks.length()) {
                val h = hooks.optJSONObject(i) ?: continue
                val urls = h.optJSONArray("urls")?.toString().orEmpty()
                if (urls.contains("key=domov_")) {
                    rpc(htIp, "Webhook.Delete", mapOf("id" to "${h.optInt("id")}"))
                }
            }
        }

        // 3) Nové webhooky. Výraz ${...} vyhodnotí teploměr těsně před odesláním.
        val base = "http://${plug.ip}/rpc/KVS.Set?key=$prefix"
        val tEv = "${base}_t&value=\${ev.tC}"
        val tSt = "${base}_t&value=\${status[\"temperature:0\"].tC}"
        val hEv = "${base}_h&value=\${ev.rh}"
        val hSt = "${base}_h&value=\${status[\"humidity:0\"].rh}"
        val ts = "${base}_ts&value=\${status.sys.unixtime}"
        val bat = "${base}_b&value=\${status[\"devicepower:0\"].battery.percent}"

        createHook(htIp, "temperature.change", tEv, hSt)
        createHook(htIp, "humidity.change", hEv, tSt)
        createHook(htIp, "temperature.change", ts, bat)
        createHook(htIp, "humidity.change", ts, bat)

        // 4) Aktuální hodnoty zapíšeme hned, ať hodinky nemusí čekat na první změnu.
        st.optJSONObject("temperature:0")?.doubleOrNull("tC")?.let { kvsSet(plug.ip, "${prefix}_t", "$it") }
        st.optJSONObject("humidity:0")?.doubleOrNull("rh")?.let { kvsSet(plug.ip, "${prefix}_h", "$it") }
        st.optJSONObject("devicepower:0")?.optJSONObject("battery")?.intOrNull("percent")
            ?.let { kvsSet(plug.ip, "${prefix}_b", "$it") }
        val now = st.optJSONObject("sys")?.longOrNull("unixtime") ?: (System.currentTimeMillis() / 1000)
        kvsSet(plug.ip, "${prefix}_ts", "$now")

        return prefix
    }

    private suspend fun createHook(ip: String, event: String, vararg urls: String) {
        val params = JSONObject()
            .put("cid", 0)
            .put("enable", true)
            .put("event", event)
            .put("urls", JSONArray(urls.toList()))
        http.rpcPost(ip, "Webhook.Create", params, password)
    }

    private suspend fun kvsSet(ip: String, key: String, value: String) {
        rpc(ip, "KVS.Set", mapOf("key" to key, "value" to value))
    }

    private suspend fun readStoredClimate(plugIp: String, prefix: String): DeviceState.Climate {
        // První čtení necháme spadnout, pokud je zásuvka nedostupná.
        val t = kvsNumber(plugIp, "${prefix}_t")
        val h = kvsNumber(plugIp, "${prefix}_h")
        val b = kvsNumber(plugIp, "${prefix}_b")
        val ts = kvsNumber(plugIp, "${prefix}_ts")
        val now = System.currentTimeMillis() / 1000
        return DeviceState.Climate(
            tempC = t,
            humidity = h,
            battery = b?.toInt(),
            ageSec = ts?.let { (now - it.toLong()).coerceAtLeast(0) },
            fromStore = true,
        )
    }

    /** Hodnota z KVS jako číslo; chybějící klíč = null, nedostupná zásuvka = výjimka. */
    private suspend fun kvsNumber(ip: String, key: String): Double? = try {
        when (val v = rpc(ip, "KVS.Get", mapOf("key" to key)).opt("value")) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull()
            else -> null
        }
    } catch (e: ShellyHttpException) {
        if (e.code == 401) throw e
        null
    }

    // ------------------------------------------------------------------ příkazy

    suspend fun setSwitch(d: Device, on: Boolean) {
        if (d.gen == 1) gen1(d, "/relay/${d.channel}", mapOf("turn" to onOff(on)))
        else rpc(d.ip, "Switch.Set", mapOf("id" to "${d.channel}", "on" to "$on"))
    }

    suspend fun setLightOn(d: Device, on: Boolean) {
        if (d.gen == 1) gen1(d, "/light/${d.channel}", mapOf("turn" to onOff(on)))
        else rpc(d.ip, "Light.Set", mapOf("id" to "${d.channel}", "on" to "$on"))
    }

    /** Jas 1–100 %. U barevné žárovky v barevném režimu se nastavuje „gain“. */
    suspend fun setLevel(d: Device, level: Int, colorMode: Boolean) {
        val v = level.coerceIn(1, 100)
        if (d.gen == 1) {
            val key = if (colorMode) "gain" else "brightness"
            gen1(d, "/light/${d.channel}", mapOf("turn" to "on", key to "$v"))
        } else {
            rpc(d.ip, "Light.Set", mapOf("id" to "${d.channel}", "on" to "true", "brightness" to "$v"))
        }
    }

    suspend fun setColor(d: Device, r: Int, g: Int, b: Int, gain: Int): DeviceState.Lamp {
        val params = mapOf(
            "turn" to "on", "mode" to "color",
            "red" to "$r", "green" to "$g", "blue" to "$b", "white" to "0",
            "gain" to "${gain.coerceIn(1, 100)}",
        )
        return lightWithMode(d, "color", params)
    }

    suspend fun setWhite(d: Device, tempK: Int, brightness: Int): DeviceState.Lamp {
        val params = mapOf(
            "turn" to "on", "mode" to "white",
            "temp" to "${tempK.coerceIn(3000, 6500)}",
            "brightness" to "${brightness.coerceIn(1, 100)}",
        )
        return lightWithMode(d, "white", params)
    }

    /**
     * Některé verze firmwaru žárovek ignorují `mode` v /light/0 – v tom případě
     * přepneme režim přes /settings a příkaz zopakujeme.
     */
    private suspend fun lightWithMode(d: Device, mode: String, params: Map<String, String>): DeviceState.Lamp {
        var j = gen1(d, "/light/${d.channel}", params)
        if (j.optString("mode") != mode) {
            gen1(d, "/settings", mapOf("mode" to mode))
            j = gen1(d, "/light/${d.channel}", params)
        }
        return parseGen1Light(j, d.kind)
    }

    // ------------------------------------------------------------------ pomocné

    private suspend fun gen1(d: Device, path: String, params: Map<String, String> = emptyMap()) =
        http.get(d.ip, path, params, gen = 1, password = password)

    private suspend fun rpc(ip: String, method: String, params: Map<String, String> = emptyMap()) =
        http.get(ip, "/rpc/$method", params, gen = 2, password = password)

    private fun onOff(on: Boolean) = if (on) "on" else "off"

    private fun gen1Label(type: String) = when {
        type.startsWith("SHPLG-S") -> "Plug S"
        type.startsWith("SHPLG") -> "Plug"
        type.startsWith("SHCB") -> "Color Bulb"
        type.startsWith("SHVIN") -> "Vintage"
        type.startsWith("SHBDUO") -> "Duo"
        type.startsWith("SHDM") -> "Dimmer"
        else -> type
    }

    private companion object {
        // BTHome object ID: 0x45 (69) = teplota 0,1 °C, 0x02 = teplota 0,01 °C
        val OBJ_TEMPERATURE = setOf(69, 2)
        // 0x2E (46) = vlhkost v %, 0x03 = vlhkost 0,01 %
        val OBJ_HUMIDITY = setOf(46, 3)
    }
}
