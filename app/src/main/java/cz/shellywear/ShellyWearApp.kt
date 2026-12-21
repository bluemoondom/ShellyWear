package cz.shellywear

import android.app.Application
import cz.shellywear.data.DeviceRepository
import cz.shellywear.data.ShellyApi
import cz.shellywear.net.ShellyHttp
import cz.shellywear.net.WifiConnector

class ShellyWearApp : Application() {
    lateinit var wifi: WifiConnector
        private set
    lateinit var repo: DeviceRepository
        private set
    lateinit var api: ShellyApi
        private set

    override fun onCreate() {
        super.onCreate()
        wifi = WifiConnector(this)
        repo = DeviceRepository(this)
        api = ShellyApi(ShellyHttp(), this).also { it.password = repo.password }
    }
}
