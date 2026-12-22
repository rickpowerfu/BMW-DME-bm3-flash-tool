package com.example.data.local

import kotlinx.coroutines.flow.Flow

class BimmerRepository(private val database: AppDatabase) {
    private val mapDao = database.ecuMapDao()
    private val logDao = database.flashLogDao()
    private val profileDao = database.vehicleProfileDao()

    val maps: Flow<List<EcuMapEntity>> = mapDao.observeAll()
    val logs: Flow<List<FlashLogEntity>> = logDao.observeAll()
    val profiles: Flow<List<VehicleProfileEntity>> = profileDao.observeAll()

    suspend fun insertMap(entity: EcuMapEntity): Long = mapDao.insert(entity)

    suspend fun deleteMap(id: Long) = mapDao.deleteById(id)

    suspend fun updateMapMetadata(id: Long, name: String, notes: String) =
        mapDao.updateMetadata(id, name, notes)

    suspend fun hasStockBackupForVin(vin: String): Boolean {
        if (vin.isBlank() || vin == "—") return false
        return mapDao.countStockBackupsForVin(vin) > 0
    }

    suspend fun insertLog(entity: FlashLogEntity): Long = logDao.insert(entity)

    suspend fun clearLogs() = logDao.clearAll()

    suspend fun upsertProfile(profile: VehicleProfileEntity) = profileDao.upsert(profile)
}
