package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ecu_maps")
data class EcuMapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val sha256: String,
    val crc32Hex: String,
    val checksum16Hex: String,
    val dmeFamily: String,
    val vin: String,
    val softwareId: String,
    val isStockBackup: Boolean,
    val isSimulated: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "flash_logs")
data class FlashLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val operationType: String, // READ, WRITE, READ_DTC, CLEAR_DTC, RESET, IDENTIFY
    val mapName: String,
    val vin: String,
    val dmeFamily: String,
    val gatewayIp: String,
    val protocol: String,
    val durationMs: Long,
    val bytesTransferred: Long,
    val status: String, // SUCCESS, ABORTED, FAILED
    val isSimulated: Boolean = false,
    val summary: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vehicle_profiles")
data class VehicleProfileEntity(
    @PrimaryKey val vin: String,
    val chassis: String,
    val dmeFamily: String,
    val hardwareId: String,
    val softwareId: String,
    val lastGatewayIp: String,
    val lastConnectedAt: Long = System.currentTimeMillis()
)
