package com.example

import com.example.protocol.EdiabasCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EdiabasProtocolUnitTest {

    @Test
    fun decodeRpmAndVoltageResponses() {
        val rpmJob = EdiabasCatalog.jobs.first { it.jobName == "STATUS_LESEN_MOTORDREHZAHL" }
        val rpmResp = byteArrayOf(0x62, 0xF4.toByte(), 0x0C, 0x0A, 0xC8.toByte()) // 2760 / 4 = 690
        val rpmResult = EdiabasCatalog.decodeResponse(rpmJob, "MG1CS003", rpmResp, 12L, false)
        assertEquals("OKAY", rpmResult.jobStatus)
        assertFalse(rpmResult.isError)
        assertTrue(rpmResult.fields.any { it.first == "STAT_NMOT_WERT" && it.second.contains("690 rpm") })

        val voltJob = EdiabasCatalog.jobs.first { it.jobName == "STATUS_LESEN_BORDNETZ" }
        val voltResp = byteArrayOf(0x62, 0xF4.toByte(), 0x42, 0x33, 0x2C) // 13100 mV
        val voltResult = EdiabasCatalog.decodeResponse(voltJob, "MG1CS003", voltResp, 9L, false)
        assertTrue(voltResult.fields.any { it.first == "STAT_UBATT_WERT" && it.second.contains("13.10 V") })
    }

    @Test
    fun decodeNegativeResponseSetsErrorFlag() {
        val adaptJob = EdiabasCatalog.jobs.first { it.jobName == "STEUERN_RESET_ADAPTIONEN" }
        val nrcResp = byteArrayOf(0x7F, 0x31, 0x22) // conditionsNotCorrect
        val result = EdiabasCatalog.decodeResponse(adaptJob, "MEVD172G", nrcResp, 18L, false)
        assertTrue(result.isError)
        assertEquals("ERROR_ECU_NRC", result.jobStatus)
        assertTrue(result.fields.any { it.first == "NRC_CODE" && it.second == "0x22" })
    }

    @Test
    fun simulateAllJobsProduceValidOkayResponses() {
        for (job in EdiabasCatalog.jobs) {
            val bytes = EdiabasCatalog.simulateJobResponse(job)
            val decoded = EdiabasCatalog.decodeResponse(job, "MG1CS003", bytes, 5L, true)
            assertFalse("Job ${job.jobName} returned error", decoded.isError)
            assertEquals("OKAY", decoded.jobStatus)
        }
    }
}
