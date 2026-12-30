package com.bharatradarnav.data.repository

import com.bharatradarnav.core.model.Coordinate
import com.bharatradarnav.core.model.RoadReport
import com.bharatradarnav.core.model.ReportType
import com.bharatradarnav.data.local.RoadReportDao
import com.bharatradarnav.data.local.RoadReportEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import java.util.UUID

interface ReportsRepository {
    fun observeActive(): Flow<List<RoadReport>>
    suspend fun create(type: ReportType, coordinate: Coordinate): RoadReport
    suspend fun stillThere(id: String)
    suspend fun cleared(id: String)
}

class LocalReportsRepository(private val dao: RoadReportDao) : ReportsRepository {
    override fun observeActive(): Flow<List<RoadReport>> = combine(
        dao.observeActive(),
        expiryTicker()
    ) { entities, _ ->
        val cutoff = System.currentTimeMillis() - REPORT_LIFETIME_MILLIS
        entities.asSequence()
            .filter { it.createdAt >= cutoff && it.active }
            .mapNotNull(::toModel)
            .toList()
    }

    private fun expiryTicker() = flow {
        while (true) {
            emit(Unit)
            delay(60_000L)
        }
    }

    override suspend fun create(type: ReportType, coordinate: Coordinate): RoadReport {
        val entity = RoadReportEntity(
            id = UUID.randomUUID().toString(),
            type = type.name,
            latitude = coordinate.latitude,
            longitude = coordinate.longitude,
            createdAt = System.currentTimeMillis()
        )
        dao.deleteExpired(entity.createdAt - REPORT_LIFETIME_MILLIS)
        dao.insert(entity)
        return toModel(entity)!!
    }

    override suspend fun stillThere(id: String) = dao.confirm(id)
    override suspend fun cleared(id: String) = dao.clear(id)

    private fun toModel(entity: RoadReportEntity): RoadReport? {
        val type = runCatching { ReportType.valueOf(entity.type) }.getOrNull() ?: return null
        return RoadReport(
            id = entity.id,
            type = type,
            coordinate = Coordinate(entity.latitude, entity.longitude),
            createdAt = entity.createdAt,
            confirmations = entity.confirmations,
            active = entity.active
        )
    }

    private companion object {
        const val REPORT_LIFETIME_MILLIS = 4 * 60 * 60 * 1000L
    }
}

/** Optional remote sync boundary. The app remains fully usable without a cloud provider. */
interface CrowdReportSync {
    suspend fun upload(report: RoadReport): SyncOutcome
}

sealed interface SyncOutcome {
    data object Uploaded : SyncOutcome
    data object NotConfigured : SyncOutcome
    data class Failed(val reason: String) : SyncOutcome
}

class NoRemoteCrowdReportSync : CrowdReportSync {
    override suspend fun upload(report: RoadReport): SyncOutcome = SyncOutcome.NotConfigured
}
