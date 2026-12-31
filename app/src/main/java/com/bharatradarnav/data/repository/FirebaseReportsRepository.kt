package com.bharatradarnav.data.repository

import com.bharatradarnav.core.model.Coordinate
import com.bharatradarnav.core.model.RoadReport
import com.bharatradarnav.core.model.ReportType
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Shared crowd reports backed by Firebase Realtime Database.
 * Room remains the offline-first source; Firebase is optional until a project is configured.
 */
class FirebaseReportsRepository(
    private val local: LocalReportsRepository,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val database: FirebaseDatabase = FirebaseDatabase.getInstance()
) : ReportsRepository {

    private val reportsRef = database.reference.child("reports")

    override fun observeActive(): Flow<List<RoadReport>> = combine(
        local.observeActive(),
        observeRemote()
    ) { localReports, remoteReports ->
        (localReports + remoteReports).associateBy { it.id }.values
            .filter { it.active && it.createdAt >= System.currentTimeMillis() - REPORT_LIFETIME_MILLIS }
            .sortedByDescending { it.createdAt }
    }

    private fun observeRemote(): Flow<List<RoadReport>> = callbackFlow {
        // Emit local-only data immediately while anonymous authentication is established.
        trySend(emptyList())
        try {
            // Database rules require authentication for reads as well as writes.
            requireUser()
        } catch (error: Exception) {
            close(error)
            return@callbackFlow
        }

        val query: Query = reportsRef.orderByChild("createdAt")
            .startAt((System.currentTimeMillis() - REPORT_LIFETIME_MILLIS).toDouble())
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val reports = snapshot.children.mapNotNull(::toReport)
                    .filter { it.active && it.createdAt >= System.currentTimeMillis() - REPORT_LIFETIME_MILLIS }
                trySend(reports)
            }

            override fun onCancelled(error: DatabaseError) {
                // Reconnect after temporary auth/network/rules failures; local reports remain visible.
                trySend(emptyList())
                close(error.toException())
            }
        }
        query.addValueEventListener(listener)
        awaitClose { query.removeEventListener(listener) }
    }.retryWhen { _, attempt ->
        // Retry with a capped delay so a temporary offline state can recover without a restart.
        delay(minOf(30_000L, 1_000L * (attempt + 1L)))
        true
    }

    override suspend fun create(type: ReportType, coordinate: Coordinate): RoadReport {
        val report = local.create(type, coordinate)
        runCatching {
            requireUser()
            // Only the road hazard itself is shared. No account, device, or contributor ID is stored in the report.
            reportsRef.child(report.id).setValue(
                mapOf(
                    "type" to report.type.name,
                    "latitude" to report.coordinate.latitude,
                    "longitude" to report.coordinate.longitude,
                    "createdAt" to report.createdAt
                )
            ).awaitResult()
        }
        return report
    }

    override suspend fun stillThere(id: String) {
        local.stillThere(id)
        // Confirmations remain local; cloud records contain only hazard data.
    }

    override suspend fun cleared(id: String) {
        local.cleared(id)
        // Cloud records are immutable and automatically hidden after four hours.
        // This avoids storing contributor IDs solely to support remote deletion.
    }

    private suspend fun requireUser(): String {
        auth.currentUser?.uid?.let { return it }
        return suspendCancellableCoroutine { continuation ->
            auth.signInAnonymously().addOnCompleteListener { task ->
                if (!continuation.isActive) return@addOnCompleteListener
                val uid = task.result?.user?.uid
                if (task.isSuccessful && uid != null) continuation.resume(uid)
                else continuation.resumeWithException(
                    task.exception ?: IllegalStateException("Anonymous Firebase sign-in failed")
                )
            }
        }
    }

    private fun toReport(snapshot: DataSnapshot): RoadReport? {
        val typeName = snapshot.child("type").getValue(String::class.java) ?: return null
        val type = runCatching { ReportType.valueOf(typeName) }.getOrNull() ?: return null
        val latitude = snapshot.child("latitude").getValue(Double::class.java) ?: return null
        val longitude = snapshot.child("longitude").getValue(Double::class.java) ?: return null
        val createdAt = snapshot.child("createdAt").getValue(Long::class.java) ?: return null
        val active = snapshot.child("active").getValue(Boolean::class.java) ?: true
        return RoadReport(
            id = snapshot.key ?: return null,
            type = type,
            coordinate = Coordinate(latitude, longitude),
            createdAt = createdAt,
            confirmations = 0,
            active = active
        )
    }

    private companion object {
        const val REPORT_LIFETIME_MILLIS = 4 * 60 * 60 * 1000L
    }
}

private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitResult(): T =
    suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (!continuation.isActive) return@addOnCompleteListener
            if (task.isSuccessful) continuation.resume(task.result)
            else continuation.resumeWithException(
                task.exception ?: IllegalStateException("Firebase request failed")
            )
        }
    }
