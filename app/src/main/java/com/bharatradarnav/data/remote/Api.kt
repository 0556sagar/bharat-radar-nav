package com.bharatradarnav.data.remote

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path
import retrofit2.http.POST
import retrofit2.http.Query

interface OsrmApi {
    @GET("route/v1/driving/{coordinates}")
    suspend fun route(
        @Path(value = "coordinates", encoded = true) coordinates: String,
        @Query("overview") overview: String = "full",
        @Query("geometries") geometries: String = "geojson",
        @Query("steps") steps: Boolean = true,
        @Query("alternatives") alternatives: Boolean = false
    ): OsrmResponse
}

data class OsrmResponse(val code: String = "", val routes: List<OsrmRoute> = emptyList())
data class OsrmRoute(val distance: Double = 0.0, val duration: Double = 0.0, val geometry: OsrmGeometry? = null, val legs: List<OsrmLeg> = emptyList())
data class OsrmGeometry(val coordinates: List<List<Double>> = emptyList())
data class OsrmLeg(val steps: List<OsrmStep> = emptyList())
data class OsrmStep(
    val distance: Double = 0.0,
    val duration: Double = 0.0,
    val name: String = "",
    val maneuver: OsrmManeuver? = null
)
data class OsrmManeuver(
    val type: String = "",
    val modifier: String = "",
    val location: List<Double> = emptyList(),
    val exit: Int? = null
)

interface PhotonApi {
    @GET("api/")
    suspend fun search(
        @Query("q") query: String,
        @Query("limit") limit: Int = 8,
        @Query("lang") language: String = "en",
        @Query("lat") latitude: Double? = null,
        @Query("lon") longitude: Double? = null
    ): PhotonResponse
}

data class PhotonResponse(val features: List<PhotonFeature> = emptyList())
data class PhotonFeature(val geometry: PhotonGeometry? = null, val properties: PhotonProperties? = null)
data class PhotonGeometry(val coordinates: List<Double> = emptyList())
data class PhotonProperties(
    val name: String? = null,
    val street: String? = null,
    val housenumber: String? = null,
    val district: String? = null,
    val city: String? = null,
    val county: String? = null,
    val state: String? = null,
    val postcode: String? = null,
    val country: String? = null
)

interface NominatimApi {
    @Headers("User-Agent: BharatRadarNav/1.0 (Android navigation app)")
    @GET("reverse")
    suspend fun reverse(
        @Query("format") format: String = "jsonv2",
        @Query("lat") latitude: Double,
        @Query("lon") longitude: Double,
        @Query("zoom") zoom: Int = 18,
        @Query("addressdetails") addressDetails: Int = 1
    ): NominatimResponse
}

data class NominatimResponse(
    @SerializedName("display_name") val displayName: String? = null,
    val address: NominatimAddress? = null
)
data class NominatimAddress(
    val road: String? = null,
    val village: String? = null,
    val town: String? = null,
    val city: String? = null,
    val suburb: String? = null,
    val county: String? = null,
    val state: String? = null
)

interface OverpassApi {
    @FormUrlEncoded
    @POST("api/interpreter")
    suspend fun query(@Field("data") query: String): JsonObject
}
