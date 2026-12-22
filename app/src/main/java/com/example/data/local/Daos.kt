package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EcuMapDao {
    @Query("SELECT * FROM ecu_maps ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<EcuMapEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: EcuMapEntity): Long

    @Query("DELETE FROM ecu_maps WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM ecu_maps WHERE vin = :vin AND isStockBackup = 1")
    suspend fun countStockBackupsForVin(vin: String): Int

    @Query("UPDATE ecu_maps SET name = :name, notes = :notes WHERE id = :id")
    suspend fun updateMetadata(id: Long, name: String, notes: String)
}

@Dao
interface FlashLogDao {
    @Query("SELECT * FROM flash_logs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<FlashLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FlashLogEntity): Long

    @Query("DELETE FROM flash_logs")
    suspend fun clearAll()
}

@Dao
interface VehicleProfileDao {
    @Query("SELECT * FROM vehicle_profiles ORDER BY lastConnectedAt DESC")
    fun observeAll(): Flow<List<VehicleProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: VehicleProfileEntity)
}
