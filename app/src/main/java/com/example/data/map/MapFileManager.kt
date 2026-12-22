package com.example.data.map

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.CRC32

data class BinaryAnalysis(
    val fileSizeBytes: Long,
    val sha256: String,
    val crc32Hex: String,
    val checksum16Hex: String,
    val detectedFamily: String,
    val detectedSoftwareId: String,
    val detectedVin: String
)

data class HexRow(
    val offset: Long,
    val bytes: ByteArray
) {
    val hexColumns: String
        get() = bytes.joinToString(" ") { String.format("%02X", it.toInt() and 0xFF) }

    val ascii: String
        get() = buildString(bytes.size) {
            for (b in bytes) {
                val c = b.toInt() and 0xFF
                append(if (c in 32..126) c.toChar() else '.')
            }
        }
}

data class DiffDelta(
    val offset: Long,
    val baseByte: Int,
    val compareByte: Int
)

data class DiffResult(
    val baseSize: Long,
    val compareSize: Long,
    val totalChangedBytes: Long,
    val changedRegions: Int,
    val firstDeltas: List<DiffDelta>,
    val isIdentical: Boolean
)

/**
 * Handles zero-permission SAF import/export, internal map storage, real SHA-256 / CRC32 /
 * 16-bit additive checksum computation, BMW binary ASCII header scanning, paged hex reading,
 * and byte-level binary diffing.
 */
class MapFileManager(private val context: Context) {

    private val mapsDir: File
        get() = File(context.filesDir, "maps").apply { if (!exists()) mkdirs() }

    suspend fun importFromUri(uri: Uri): Pair<File, Pair<String, BinaryAnalysis>> =
        withContext(Dispatchers.IO) {
            val displayName = queryDisplayName(uri) ?: "imported_map_${System.currentTimeMillis()}.bin"
            val sanitized = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val destFile = File(mapsDir, "${System.currentTimeMillis()}_$sanitized")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Unable to open selected file stream")

            val analysis = analyzeFile(destFile)
            destFile to (displayName to analysis)
        }

    suspend fun saveBytes(fileName: String, bytes: ByteArray): Pair<File, BinaryAnalysis> =
        withContext(Dispatchers.IO) {
            val sanitized = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val destFile = File(mapsDir, "${System.currentTimeMillis()}_$sanitized")
            destFile.writeBytes(bytes)
            val analysis = analyzeFile(destFile)
            destFile to analysis
        }

    suspend fun exportToUri(filePath: String, targetUri: Uri) = withContext(Dispatchers.IO) {
        val src = File(filePath)
        require(src.exists()) { "Source .bin file is missing" }
        context.contentResolver.openOutputStream(targetUri)?.use { output ->
            FileInputStream(src).use { input ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to open destination file stream")
    }

    suspend fun exportTextToUri(text: String, targetUri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(targetUri)?.use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Unable to open destination stream")
    }

    suspend fun readFileBytes(filePath: String): ByteArray = withContext(Dispatchers.IO) {
        File(filePath).readBytes()
    }

    suspend fun deleteFile(filePath: String) = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(filePath)
            if (f.exists()) f.delete()
        }
    }

    suspend fun analyzeFile(file: File): BinaryAnalysis = withContext(Dispatchers.IO) {
        val md = MessageDigest.getInstance("SHA-256")
        val crc = CRC32()
        var sum16 = 0
        var totalBytes = 0L
        val headBuffer = ByteArray(minOf(file.length().toInt().coerceAtLeast(0), 16 * 1024))
        var headFilled = 0

        FileInputStream(file).use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
                crc.update(buf, 0, read)
                for (i in 0 until read) {
                    sum16 = (sum16 + (buf[i].toInt() and 0xFF)) and 0xFFFF
                }
                if (headFilled < headBuffer.size) {
                    val copy = minOf(read, headBuffer.size - headFilled)
                    System.arraycopy(buf, 0, headBuffer, headFilled, copy)
                    headFilled += copy
                }
                totalBytes += read
            }
        }

        val shaHex = md.digest().joinToString("") { String.format("%02x", it) }
        val crcHex = String.format("%08X", crc.value)
        val sum16Hex = String.format("%04X", sum16)
        val ascii = String(headBuffer, 0, headFilled, Charsets.US_ASCII)

        val family = detectBmwFamily(ascii)
        val swId = Regex("(SWFL|BTLD|HWEL|CAFD)_[0-9A-Fa-f_]{6,18}").find(ascii)?.value ?: "Unknown"
        val vin = Regex("[A-HJ-NPR-Z0-9]{17}").find(ascii)?.value ?: "—"

        BinaryAnalysis(
            fileSizeBytes = totalBytes,
            sha256 = shaHex,
            crc32Hex = crcHex,
            checksum16Hex = sum16Hex,
            detectedFamily = family,
            detectedSoftwareId = swId,
            detectedVin = vin
        )
    }

    suspend fun readHexPage(
        filePath: String,
        startOffset: Long,
        rowCount: Int = 64,
        bytesPerRow: Int = 8
    ): List<HexRow> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext emptyList()
        val length = file.length()
        val safeOffset = startOffset.coerceIn(0L, maxOf(0L, length - 1))
        val rows = mutableListOf<HexRow>()
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(safeOffset)
            var current = safeOffset
            repeat(rowCount) {
                if (current >= length) return@repeat
                val chunkLen = minOf(bytesPerRow.toLong(), length - current).toInt()
                val buf = ByteArray(chunkLen)
                val read = raf.read(buf)
                if (read <= 0) return@repeat
                rows.add(HexRow(current, if (read == chunkLen) buf else buf.copyOf(read)))
                current += read
            }
        }
        rows
    }

    suspend fun searchHexOrAscii(
        filePath: String,
        query: String
    ): Long? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists() || query.isBlank()) return@withContext null
        val bytes = file.readBytes()
        val pattern = if (query.matches(Regex("[0-9A-Fa-f\\s]{2,}"))) {
            val cleaned = query.replace(Regex("\\s+"), "")
            if (cleaned.length % 2 == 0) {
                ByteArray(cleaned.length / 2) { cleaned.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
            } else query.toByteArray(Charsets.US_ASCII)
        } else {
            query.toByteArray(Charsets.US_ASCII)
        }
        if (pattern.isEmpty() || pattern.size > bytes.size) return@withContext null
        for (i in 0..bytes.size - pattern.size) {
            var match = true
            for (j in pattern.indices) {
                if (bytes[i + j] != pattern[j]) {
                    match = false
                    break
                }
            }
            if (match) return@withContext i.toLong()
        }
        null
    }

    suspend fun diffFiles(basePath: String, comparePath: String): DiffResult =
        withContext(Dispatchers.IO) {
            val f1 = File(basePath)
            val f2 = File(comparePath)
            val b1 = if (f1.exists()) f1.readBytes() else ByteArray(0)
            val b2 = if (f2.exists()) f2.readBytes() else ByteArray(0)
            diffBytes(b1, b2)
        }

    fun diffBytes(b1: ByteArray, b2: ByteArray, maxDeltas: Int = 200): DiffResult {
        val maxLen = maxOf(b1.size, b2.size)
        var changed = 0L
        var regions = 0
        var inRegion = false
        val deltas = mutableListOf<DiffDelta>()

        for (i in 0 until maxLen) {
            val v1 = if (i < b1.size) b1[i].toInt() and 0xFF else -1
            val v2 = if (i < b2.size) b2[i].toInt() and 0xFF else -1
            if (v1 != v2) {
                changed++
                if (!inRegion) {
                    regions++
                    inRegion = true
                }
                if (deltas.size < maxDeltas) {
                    deltas.add(DiffDelta(i.toLong(), v1, v2))
                }
            } else {
                inRegion = false
            }
        }
        return DiffResult(
            baseSize = b1.size.toLong(),
            compareSize = b2.size.toLong(),
            totalChangedBytes = changed,
            changedRegions = regions,
            firstDeltas = deltas,
            isIdentical = changed == 0L
        )
    }

    private fun detectBmwFamily(ascii: String): String = when {
        ascii.contains("MG1CS003", ignoreCase = true) -> "Bosch MG1CS003"
        ascii.contains("MG1CS024", ignoreCase = true) -> "Bosch MG1CS024"
        ascii.contains("MG1CS201", ignoreCase = true) -> "Bosch MG1CS201"
        ascii.contains("MEVD172", ignoreCase = true) || ascii.contains("MEVD17.2", ignoreCase = true) -> "Bosch MEVD17.2.x"
        ascii.contains("MSD85", ignoreCase = true) -> "Siemens MSD85"
        ascii.contains("MSD80", ignoreCase = true) -> "Siemens MSD80"
        ascii.contains("MSS60", ignoreCase = true) -> "Siemens MSS60"
        ascii.contains("DDE7", ignoreCase = true) -> "Bosch DDE7"
        else -> "BMW DME (.bin)"
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }
}
