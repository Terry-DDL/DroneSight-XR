package dev.dronesight.xr.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import dev.dronesight.xr.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
