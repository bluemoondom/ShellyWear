package cz.shellywear.data

import android.content.Context
import org.json.JSONArray

/** Seznam zařízení a heslo se ukládají v hodinkách (SharedPreferences). */
class DeviceRepository(context: Context) {
    private val prefs = context.getSharedPreferences("domov", Context.MODE_PRIVATE)

    fun load(): List<Device> = runCatching {
        val arr = JSONArray(prefs.getString(KEY_DEVICES, "[]"))
        (0 until arr.length()).map { Device.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun save(devices: List<Device>) {
        val arr = JSONArray()
        devices.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_DEVICES, arr.toString()).apply()
    }

    var password: String?
        get() = prefs.getString(KEY_PASSWORD, null)
        set(value) {
            prefs.edit().putString(KEY_PASSWORD, value).apply()
        }

    private companion object {
        const val KEY_DEVICES = "devices"
        const val KEY_PASSWORD = "password"
    }
}
