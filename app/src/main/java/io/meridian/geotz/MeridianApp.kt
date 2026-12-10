package io.meridian.geotz

import android.app.Application
import io.meridian.geotz.core.network.IpGeoRepository
import io.meridian.geotz.core.privilege.PrivilegeManager
import io.meridian.geotz.core.storage.MeridianStore
import io.meridian.geotz.ui.map.SlippyTileCache

class MeridianApp : Application() {

    lateinit var store: MeridianStore
        private set

    lateinit var ipGeoRepository: IpGeoRepository
        private set

    lateinit var privilegeManager: PrivilegeManager
        private set

    lateinit var tileCache: SlippyTileCache
        private set

    override fun onCreate() {
        super.onCreate()
        store = MeridianStore(this)
        ipGeoRepository = IpGeoRepository()
        privilegeManager = PrivilegeManager(this)
        tileCache = SlippyTileCache(this)
    }

    override fun onTerminate() {
        privilegeManager.release()
        super.onTerminate()
    }
}
