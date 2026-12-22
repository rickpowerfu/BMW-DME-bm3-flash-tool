package com.example

import com.example.protocol.InpaCatalog
import com.example.protocol.Tool32Catalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Tool32InpaUnitTest {

    @Test
    fun parseCommandLineHandlesNamedJobsAndRawUds() {
        val parsedDid = Tool32Catalog.parseCommandLine("read_did F4 42")
        assertNotNull(parsedDid)
        assertEquals("READ_DID", parsedDid!!.first.name)
        assertEquals("F4 42", parsedDid.second)

        val req = Tool32Catalog.buildRequest(parsedDid.first, parsedDid.second)
        assertEquals(0x22, req[0].toInt() and 0xFF)
        assertEquals(0xF4, req[1].toInt() and 0xFF)
        assertEquals(0x42, req[2].toInt() and 0xFF)

        val parsedRaw = Tool32Catalog.parseCommandLine("uds 10 03")
        assertNotNull(parsedRaw)
        assertEquals("RAW_UDS", parsedRaw!!.first.name)
        assertEquals(2, parsedRaw.first.udsTemplate.size)

        assertNull(Tool32Catalog.parseCommandLine("not_a_real_job"))
    }

    @Test
    fun simulateAllTool32JobsAcrossModulesReturnOkay() {
        for (mod in Tool32Catalog.modules) {
            val jobs = Tool32Catalog.jobsForModule(mod)
            for (job in jobs) {
                val req = Tool32Catalog.buildRequest(job, job.defaultArgument)
                val resp = Tool32Catalog.simulateResponse(job, mod, req)
                val result = Tool32Catalog.decodeResponse(1L, job, mod, job.defaultArgument, req, resp, 5L, true)
                assertFalse("Expected OKAY for ${mod.id}.${job.name}", result.isError)
                assertEquals("OKAY", result.jobStatus)
            }
        }
    }

    @Test
    fun decodeNegativeResponseSetsErrorState() {
        val mod = Tool32Catalog.modules.first { it.id == "DME" }
        val job = Tool32Catalog.jobs.first { it.name == "EGS_ADAPTION_RESET" }
        val req = Tool32Catalog.buildRequest(job, "")
        val nrc = byteArrayOf(0x7F, 0x31, 0x22)
        val decoded = Tool32Catalog.decodeResponse(2L, job, mod, "", req, nrc, 9L, false)
        assertTrue(decoded.isError)
        assertEquals("ERROR_ECU_NRC", decoded.jobStatus)
        assertTrue(decoded.fields.any { it.first == "NRC" && it.second.contains("0x22") })
    }

    @Test
    fun inpaSimulationProducesValidLiveAndUifData() {
        val snap = InpaCatalog.simulateLiveSnapshot(tick = 4L)
        assertTrue(snap.isSimulated)
        assertTrue(snap.analogs.size >= 10)
        assertTrue(snap.digitals.size >= 10)
        assertEquals(6, snap.roughRunningCyls.size)

        val dme = Tool32Catalog.modules.first { it.id == "DME" }
        val uif = InpaCatalog.simulateUifEntry(dme)
        assertEquals("OKAY", uif.status)
        assertEquals(1, uif.faultCount)
    }
}
