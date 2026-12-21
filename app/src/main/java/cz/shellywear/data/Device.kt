package cz.shellywear.data

import org.json.JSONObject

enum class Kind(val order: Int) {
    SENSOR(0),       // teploměr/vlhkoměr (BLU H&T přes bránu, nebo Plus H&T přímo)
    SWITCH(1),       // zásuvka / relé (Plug S, Plus Plug S, Plug S Gen3 …)
    DIMMER(2),       // stmívatelné bílé světlo (Vintage, Duo, Dimmer)
    COLOR_BULB(3),   // barevná žárovka (Color Bulb / Bulb RGBW / Duo RGBW)
}

/**
 * Jedna ovladatelná položka v aplikaci. Jedno fyzické Shelly může dát víc položek
 * (např. zásuvka, která je zároveň Bluetooth bránou pro teploměr).
 */
data class Device(
    val id: String,
    val name: String,
    val ip: String,
    val gen: Int,
    val kind: Kind,
    val channel: Int = 0,
    /** BLU senzor přes bránu: čísla komponent bthomesensor/bthomedevice na bráně. */
    val tempComp: Int? = null,
    val humComp: Int? = null,
    val bthDevComp: Int? = null,
    /** true = Wi-Fi teploměr Plus H&T čtený napřímo (většinou spí). */
    val direct: Boolean = false,
    /**
     * Plus H&T propojený se zásuvkou: teploměr při každé změně zapíše hodnoty do paměti
     * (KVS) zásuvky. [ip] je pak adresa zásuvky, [htIp] adresa teploměru,
     * [storeId] id zásuvky v aplikaci a [kvsPrefix] začátek názvů klíčů v KVS.
     */
    val kvsPrefix: String? = null,
    val htIp: String? = null,
    val storeId: String? = null,
) {
    /** MAC adresa fyzického zařízení (začátek id). */
    val mac: String get() = id.substringBefore('-')

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("ip", ip)
        put("gen", gen)
        put("kind", kind.name)
        put("channel", channel)
        tempComp?.let { put("tempComp", it) }
        humComp?.let { put("humComp", it) }
        bthDevComp?.let { put("bthDevComp", it) }
        put("direct", direct)
        kvsPrefix?.let { put("kvsPrefix", it) }
        htIp?.let { put("htIp", it) }
        storeId?.let { put("storeId", it) }
    }

    companion object {
        fun fromJson(j: JSONObject) = Device(
            id = j.getString("id"),
            name = j.getString("name"),
            ip = j.getString("ip"),
            gen = j.getInt("gen"),
            kind = Kind.valueOf(j.getString("kind")),
            channel = j.optInt("channel", 0),
            tempComp = j.intOrNull("tempComp"),
            humComp = j.intOrNull("humComp"),
            bthDevComp = j.intOrNull("bthDevComp"),
            direct = j.optBoolean("direct", false),
            kvsPrefix = j.str("kvsPrefix"),
            htIp = j.str("htIp"),
            storeId = j.str("storeId"),
        )
    }
}

sealed interface DeviceState {
    data object Unknown : DeviceState

    data class Offline(val reason: String) : DeviceState

    data class Plug(val on: Boolean, val powerW: Double?) : DeviceState

    data class Lamp(
        val on: Boolean,
        val supportsColor: Boolean,
        val colorMode: Boolean,
        /** Jas v bílém režimu / u stmívače, 0–100 %. */
        val brightness: Int,
        /** Jas v barevném režimu (u Shelly „gain“), 0–100 %. */
        val gain: Int,
        val red: Int,
        val green: Int,
        val blue: Int,
        val tempK: Int,
    ) : DeviceState {
        val level: Int get() = if (colorMode) gain else brightness
    }

    data class Climate(
        val tempC: Double?,
        val humidity: Double?,
        val battery: Int?,
        /** Stáří posledního měření v sekundách (pokud je známé). */
        val ageSec: Long?,
        /** true = hodnoty z paměti zásuvky (stáří = poslední změna, ne poslední měření). */
        val fromStore: Boolean = false,
    ) : DeviceState
}
