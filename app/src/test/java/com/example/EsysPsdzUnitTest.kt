package com.example

import com.example.protocol.EsysMappingConfig
import com.example.protocol.EsysXmlProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EsysPsdzUnitTest {

    @Test
    fun mappingEntriesGenerateValidXml() {
        val cfg = EsysMappingConfig(
            eeComponent = "DME-MEVD172G",
            btldKeyHex = "00001A90",
            ecuLabel = "DME2",
            smac = false,
            byteOrder = "MSB",
            cvnPosValue = "1"
        )
        assertEquals(
            """<entry smac="false" eeComponent="DME-MEVD172G" byteorder="MSB" key="00001a90">DME2</entry>""",
            cfg.componentEntryXml
        )
        assertEquals(
            """<entry key="BTLD-00001A90">1</entry>""",
            cfg.cvnPosEntryXml
        )
    }

    @Test
    fun insertMappingEntryAppendsAndDeduplicates() {
        val base = "<mapping>\n    <entry key=\"BTLD-00001A80\">1</entry>\n</mapping>"
        val newEntry = """<entry key="BTLD-00001A90">1</entry>"""
        val (patched, inserted) = EsysXmlProcessor.insertMappingEntry(base, newEntry, "BTLD-00001A90")
        assertTrue(inserted)
        assertTrue(patched.contains(newEntry))
        assertTrue(patched.trim().endsWith("</mapping>"))

        val (_, insertedAgain) = EsysXmlProcessor.insertMappingEntry(patched, newEntry, "BTLD-00001A90")
        assertFalse(insertedAgain)
    }

    @Test
    fun patchSvtIstSetsCafdBtldAndSwflToZeroOnlyOnDme2() {
        val result = EsysXmlProcessor.patchSvtIstXml(
            originalXml = EsysXmlProcessor.sampleSvtIstXml,
            targetClasses = setOf("CAFD", "BTLD", "SWFL"),
            targetDiagAddress = "12",
            targetVariantHint = "DME2"
        )
        assertNull(result.error)
        assertEquals("dme2-12", result.targetEcuUsed)
        assertEquals(4, result.changes.size)
        assertEquals(setOf("CAFD", "BTLD", "SWFL"), result.changes.map { it.processClass }.toSet())
        assertTrue(result.changes.all { it.newPatch == "000" })
        // HWEL on DME2 must stay 004 and EGS BTLD must stay 005
        assertTrue(result.modifiedXml.contains("<processClass>HWEL</processClass>"))
        assertTrue(result.modifiedXml.contains("<patchVersion>004</patchVersion>"))
        assertTrue(result.modifiedXml.contains("<patchVersion>005</patchVersion>"))
    }
}
