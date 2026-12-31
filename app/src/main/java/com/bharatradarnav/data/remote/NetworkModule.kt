package com.bharatradarnav.data.remote

import com.google.gson.GsonBuilder
import okhttp3.Cache
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

class NetworkModule(cacheDirectory: File) {
    private val gson = GsonBuilder().create()
    private val cache = Cache(File(cacheDirectory, "http-cache"), 32L * 1024L * 1024L)
    private val httpClient = OkHttpClient.Builder()
        .cache(cache)
        .connectTimeout(20L, TimeUnit.SECONDS)
        .readTimeout(35L, TimeUnit.SECONDS)
        .writeTimeout(35L, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "BharatRadarNav/1.0 (Android; open-data navigation)")
                .build()
            chain.proceed(request)
        }
        .build()

    private fun <T> create(baseUrl: String, service: Class<T>): T =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(service)

    val osrm: OsrmApi = create("https://router.project-osrm.org/", OsrmApi::class.java)
    val photon: PhotonApi = create("https://photon.komoot.io/", PhotonApi::class.java)
    val nominatim: NominatimApi = create("https://nominatim.openstreetmap.org/", NominatimApi::class.java)
    // Public Overpass instances are community infrastructure and can be busy.
    // Keep interchangeable endpoints so the repository can fail over without an app update.
    val overpassApis: List<OverpassApi> = listOf(
        "https://overpass-api.de/",
        "https://overpass.kumi.systems/",
        "https://overpass.nchc.org.tw/"
    ).map { endpoint -> create(endpoint, OverpassApi::class.java) }
}
