package com.example

import com.example.protocol.IstaHtmlParser
import com.example.protocol.IstaStateSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IstaHtmlParserUnitTest {

    @Test
    fun parsesHtmlDroppingScriptAndStyleTags() {
        val html = """
            <html><head><title>Ignored</title><style>body{color:black}</style></head>
            <body>
              <h1>Fault Memory</h1>
              <p>Code: 120408 &mdash; Boost control</p>
              <table><tr><td>KL30</td><td>13.10 V</td></tr></table>
              <script>alert('skip')</script>
            </body></html>
        """.trimIndent()
        val text = IstaHtmlParser.toPlainText(html)
        assertTrue(text.contains("Fault Memory"))
        assertTrue(text.contains("120408 — Boost control"))
        assertTrue(text.contains("KL30"))
        assertTrue(text.contains("13.10 V"))
        assertFalse(text.contains("alert"))
        assertFalse(text.contains("color:black"))
        assertFalse(text.contains("Ignored"))
    }

    @Test
    fun formatsStatusLineForElevatedAndNormalStates() {
        val normal = IstaStateSnapshot(istaRunning = true, runAsAdminLayer = false, docAgeMs = 5000L, frameSource = "live.jpg")
        assertTrue(normal.statusLine.contains("non-elevated"))
        assertTrue(normal.statusLine.contains("5s old"))

        val elevated = IstaStateSnapshot(istaRunning = true, runAsAdminLayer = true, docAgeMs = null, frameSource = "none")
        assertTrue(elevated.statusLine.contains("ELEVATED"))
        assertTrue(elevated.statusLine.contains("no doc html"))
    }
}
