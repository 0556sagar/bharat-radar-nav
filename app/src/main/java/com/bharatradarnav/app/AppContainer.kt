package com.bharatradarnav.app

import android.content.Context
import androidx.room.Room
import com.google.firebase.FirebaseApp
import com.bharatradarnav.data.local.RecentSearchStore
import com.bharatradarnav.data.local.ReportsDatabase
import com.bharatradarnav.data.remote.NetworkModule
import com.bharatradarnav.data.repository.DefaultNavigationRepository
import com.bharatradarnav.data.repository.LocalReportsRepository
import com.bharatradarnav.data.repository.FirebaseReportsRepository
import com.bharatradarnav.data.repository.NavigationRepository
import com.bharatradarnav.data.repository.OverpassRepository
import com.bharatradarnav.data.repository.ReportsRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val network = NetworkModule(appContext.cacheDir)

    private val database: ReportsDatabase = Room.databaseBuilder(
        appContext,
        ReportsDatabase::class.java,
        "bharat-radar-reports.db"
    ).build()

    val navigationRepository: NavigationRepository = DefaultNavigationRepository(
        osrm = network.osrm,
        photon = network.photon,
        nominatim = network.nominatim
    )

    val overpassRepository = OverpassRepository(network.overpassApis)
    private val localReportsRepository = LocalReportsRepository(database.roadReportDao())
    val reportsRepository: ReportsRepository =
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            FirebaseReportsRepository(localReportsRepository)
        } else {
            localReportsRepository
        }
    val recentSearchStore = RecentSearchStore(appContext)
}
