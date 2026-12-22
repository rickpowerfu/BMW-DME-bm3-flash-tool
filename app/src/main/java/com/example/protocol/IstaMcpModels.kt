package com.example.protocol

import java.util.Locale

data class IstaBridgeConfig(
    val baseUrl: String = "http://100.64.0.10:8765",
    val apiToken: String = "",
    val appFilter: String = "ISTAGUI",
    val streamQuality: Int = 55,
    val streamIntervalMs: Int = 700,
    val streamScale: Float = 1.0f,
    val freshMs: Int = 2500
)

data class IstaStateSnapshot(
    val istaRunning: Boolean = false,
    val runAsAdminLayer: Boolean = false,
    val docAgeMs: Long? = null,
    val docHtml: String = "",
    val docText: String = "",
    val frameSource: String = "none",
    val frameBytes: ByteArray? = null,
    val isSimulated: Boolean = false,
    val fetchedAtMs: Long = 0L
) {
    val statusLine: String
        get() {
            val ista = when {
                !istaRunning -> "not running"
                runAsAdminLayer -> "running, likely ELEVATED (RUNASADMIN set)"
                else -> "running, non-elevated (input ready)"
            }
            val doc = docAgeMs?.let { String.format(Locale.US, "doc %.0fs old", it / 1000.0) } ?: "no doc html"
            return "ISTA $ista | $doc | frame: $frameSource"
        }
}

data class IstaDiagnoseReport(
    val desktopSession: Boolean? = null,
    val defenderExcluded: Boolean? = null,
    val schedulerOk: Boolean? = null,
    val onBattery: Boolean? = null,
    val pendingReboot: Boolean? = null,
    val pendingFiles: Boolean? = null,
    val istaRunning: Boolean = false,
    val istaIntegrity: String = "unknown",
    val docAgeMs: Long? = null,
    val liveStreamMs: Long? = null,
    val sessions: List<String> = emptyList(),
    val verdict: String = "",
    val blockers: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
    val isSimulated: Boolean = false,
    val checkedAtMs: Long = System.currentTimeMillis()
)

data class IstaControlItem(
    val controlType: String,
    val name: String,
    val automationId: String,
    val bounds: String,
    val enabled: Boolean
)

/**
 * Pure-Kotlin port of `_HtmlText` from `server_c8fd0861.py`:
 * drops `<script>`, `<style>`, `<head>`, `<title>`, turns block elements into newlines,
 * table cells into tabs, decodes common HTML entities, and collapses whitespace cleanly.
 */
object IstaHtmlParser {

    private val skipTags = setOf("script", "style", "head", "title")
    private val blockTags = setOf(
        "p", "div", "tr", "li", "h1", "h2", "h3", "h4", "h5", "h6",
        "table", "section", "article", "ul", "ol", "dl", "dt", "dd", "pre", "blockquote"
    )
    private val tagRegex = Regex("<(/?)([a-zA-Z0-9]+)([^>]*)>", RegexOption.DOT_MATCHES_ALL)

    fun toPlainText(markup: String): String {
        if (markup.isBlank()) return ""
        val out = StringBuilder(markup.length)
        var skipDepth = 0
        var lastIndex = 0

        for (match in tagRegex.findAll(markup)) {
            if (skipDepth == 0 && match.range.first > lastIndex) {
                out.append(decodeEntities(markup.substring(lastIndex, match.range.first)))
            }
            val isClosing = match.groupValues[1] == "/"
            val tag = match.groupValues[2].lowercase(Locale.US)
            if (tag in skipTags) {
                if (isClosing) {
                    if (skipDepth > 0) skipDepth--
                } else if (!match.groupValues[3].trimEnd().endsWith("/")) {
                    skipDepth++
                }
            } else if (skipDepth == 0) {
                when {
                    tag == "br" -> out.append('\n')
                    tag in blockTags -> out.append('\n')
                    !isClosing && (tag == "td" || tag == "th") -> out.append('\t')
                }
            }
            lastIndex = match.range.last + 1
        }
        if (skipDepth == 0 && lastIndex < markup.length) {
            out.append(decodeEntities(markup.substring(lastIndex)))
        }

        val normalizedLines = out.toString()
            .lines()
            .map { line -> line.replace(Regex("[ \\t]+"), " ").trim() }
            .joinToString("\n")
        return normalizedLines.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun decodeEntities(text: String): String {
        if (!text.contains('&')) return text
        return text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&deg;", "°")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace(Regex("&#(\\d+);")) { m ->
                m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
            }
            .replace(Regex("&#x([0-9a-fA-F]+);")) { m ->
                m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
            }
    }
}
