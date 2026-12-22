package com.example.protocol

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * HTTP/JSON client speaking directly to an ISTA-MCP garage laptop bridge exposing the tools
 * from `server_c8fd0861.py`. Zero extra third-party dependencies (`HttpURLConnection` + `org.json`).
 *
 * Also provides an explicit, clearly labeled Safety Simulation generator when running
 * dry-run previews without a reachable garage laptop.
 */
class IstaMcpClient {

    suspend fun readState(
        config: IstaBridgeConfig,
        withFrame: Boolean = true,
        simulated: Boolean = false
    ): IstaStateSnapshot = withContext(Dispatchers.IO) {
        if (simulated) return@withContext simulateState(withFrame)
        val payload = JSONObject()
            .put("with_frame", withFrame)
            .put("fresh_ms", config.freshMs)
        val obj = postJson(config, "/api/read_state", payload, timeoutMs = 20_000)
        val html = obj.optString("html", "")
        val b64 = obj.optString("frame_b64", "")
        val frameBytes = if (b64.isNotBlank()) runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() else null
        IstaStateSnapshot(
            istaRunning = obj.optBoolean("ista_running", false),
            runAsAdminLayer = obj.optBoolean("runasadmin_layer", false),
            docAgeMs = if (obj.has("html_ms") && !obj.isNull("html_ms")) obj.optLong("html_ms") else null,
            docHtml = html,
            docText = IstaHtmlParser.toPlainText(html),
            frameSource = obj.optString("frame_src", if (frameBytes != null) "live.jpg" else "none"),
            frameBytes = frameBytes,
            isSimulated = false,
            fetchedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun diagnose(
        config: IstaBridgeConfig,
        simulated: Boolean = false
    ): IstaDiagnoseReport = withContext(Dispatchers.IO) {
        if (simulated) return@withContext simulateDiagnose()
        val d = postJson(config, "/api/diagnose", JSONObject(), timeoutMs = 30_000)
        val sessionsArr = d.optJSONArray("sessions") ?: JSONArray()
        val sessions = List(sessionsArr.length()) { idx -> sessionsArr.optString(idx) }.filter { it.isNotBlank() }

        val blockers = mutableListOf<String>()
        val notes = mutableListOf<String>()
        val desktop = optBoolOrNull(d, "desktop_session")
        val defender = optBoolOrNull(d, "defender_excluded")
        val sched = optBoolOrNull(d, "scheduler_ok")
        val battery = optBoolOrNull(d, "on_battery")
        val reboot = optBoolOrNull(d, "pending_reboot")
        val istaRunning = d.optBoolean("ista_running", false)
        val integrity = d.optString("ista_integrity", "unknown")

        if (desktop == false) blockers.add("No desktop session logged in — /it capture tasks cannot reach a desktop.")
        if (defender == false) blockers.add("Defender exclusion for C:\\ista-mcp is missing — scripts may be quarantined.")
        if (battery == true && sched == false) {
            blockers.add("Laptop is ON BATTERY and Task Scheduler did not execute the probe.")
        } else if (sched == false) {
            blockers.add(
                if (reboot == true) "Task Scheduler wedged with pending reboot — reboot garage laptop."
                else "Task Scheduler is not executing tasks — reboot garage laptop."
            )
        }
        if (istaRunning && (integrity == "high" || integrity == "system")) {
            notes.add("ISTA is elevated; IstaInput (/rl HIGHEST) is used so clicks pass UIPI.")
        }
        if (!istaRunning) notes.add("ISTA (ISTAGUI.exe) is not running.")

        IstaDiagnoseReport(
            desktopSession = desktop,
            defenderExcluded = defender,
            schedulerOk = sched,
            onBattery = battery,
            pendingReboot = reboot,
            pendingFiles = optBoolOrNull(d, "pending_files"),
            istaRunning = istaRunning,
            istaIntegrity = integrity,
            docAgeMs = if (d.has("doc_age_ms") && !d.isNull("doc_age_ms")) d.optLong("doc_age_ms") else null,
            liveStreamMs = if (d.has("live_stream_ms") && !d.isNull("live_stream_ms")) d.optLong("live_stream_ms") else null,
            sessions = sessions,
            verdict = if (blockers.isEmpty()) "All capture/input prerequisites look good." else "Blockers found (${blockers.size}).",
            blockers = blockers,
            notes = notes,
            isSimulated = false
        )
    }

    suspend fun listSessions(
        config: IstaBridgeConfig,
        limit: Int = 10,
        simulated: Boolean = false
    ): List<String> = withContext(Dispatchers.IO) {
        if (simulated) {
            return@withContext listOf(
                "2026-12-21_124410_WBA8B7G59HK001234",
                "2026-12-19_191205_WBA8B7G59HK001234",
                "2026-12-14_103540_WBS8M9C58J5009876"
            )
        }
        val obj = postJson(config, "/api/sessions", JSONObject().put("limit", limit))
        val arr = obj.optJSONArray("sessions") ?: return@withContext emptyList()
        List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
    }

    suspend fun readLog(
        config: IstaBridgeConfig,
        path: String,
        contains: String,
        tail: Int,
        simulated: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        if (simulated) {
            return@withContext """
                2026-12-21 12:44:12.118 [INFO] [ISTAGUI] Vehicle identification complete: F30 340i (B58B30)
                2026-12-21 12:44:15.402 [INFO] [PsdzWebservice] ENET gateway linked: 169.254.1.1 (HSFZ 6801)
                2026-12-21 12:44:19.019 [WARN] [DME] Fault 120408: Charging pressure control — Switch-off as consequence
                2026-12-21 12:44:22.774 [INFO] [ABL] Rendered tempWebView.html: Test plan B1214_B58LDU
                2026-12-21 12:44:25.910 [INFO] [Power] Terminal 30 measured: 13.10 V (OK)
            """.trimIndent().let { sample ->
                if (contains.isBlank()) sample
                else sample.lines().filter { it.contains(contains, ignoreCase = true) }.joinToString("\n")
                    .ifBlank { "(no lines matching '$contains')" }
            }
        }
        val payload = JSONObject()
            .put("path", path)
            .put("contains", contains)
            .put("tail", tail)
        val obj = postJson(config, "/api/read_log", payload, timeoutMs = 30_000)
        obj.optString("text", "(empty or not found)")
    }

    suspend fun screenshot(
        config: IstaBridgeConfig,
        format: String = "jpg",
        simulated: Boolean = false
    ): ByteArray = withContext(Dispatchers.IO) {
        if (simulated) return@withContext generateSimulatedFrameBytes("ISTA+ One-Shot Capture ($format)")
        val obj = postJson(config, "/api/screenshot", JSONObject().put("fmt", format), timeoutMs = 25_000)
        val b64 = obj.optString("frame_b64", "")
        if (b64.isBlank()) throw IOException("Screenshot returned no image data")
        Base64.decode(b64, Base64.DEFAULT)
    }

    suspend fun startStream(
        config: IstaBridgeConfig,
        simulated: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        if (simulated) {
            return@withContext "SIM stream started (quality=${config.streamQuality}, interval=${config.streamIntervalMs}ms, scale=${config.streamScale})"
        }
        val payload = JSONObject()
            .put("quality", config.streamQuality)
            .put("interval_ms", config.streamIntervalMs)
            .put("scale", config.streamScale.toDouble())
            .put("max_seconds", 1800)
        val obj = postJson(config, "/api/stream/start", payload)
        obj.optString("message", "Stream started")
    }

    suspend fun latestFrame(
        config: IstaBridgeConfig,
        simulated: Boolean = false
    ): ByteArray = withContext(Dispatchers.IO) {
        if (simulated) return@withContext generateSimulatedFrameBytes("ISTA+ Live Stream • ${(System.currentTimeMillis() / 1000) % 1000}s")
        val obj = postJson(config, "/api/stream/latest", JSONObject(), timeoutMs = 12_000)
        val b64 = obj.optString("frame_b64", "")
        if (b64.isBlank()) throw IOException("No stream frame available")
        Base64.decode(b64, Base64.DEFAULT)
    }

    suspend fun stopStream(
        config: IstaBridgeConfig,
        simulated: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        if (simulated) return@withContext "SIM stream stopped."
        val obj = postJson(config, "/api/stream/stop", JSONObject())
        obj.optString("message", "Stream stopped.")
    }

    suspend fun listControls(
        config: IstaBridgeConfig,
        nameFilter: String = "",
        simulated: Boolean = false
    ): List<IstaControlItem> = withContext(Dispatchers.IO) {
        if (simulated) {
            val all = listOf(
                IstaControlItem("TabItem", "Vehicle management", "tab_vehicle", "12,56,160,36", true),
                IstaControlItem("TabItem", "Fault memory", "tab_faults", "178,56,130,36", true),
                IstaControlItem("Button", "Calculate test plan", "btn_calc_plan", "1140,860,180,40", true),
                IstaControlItem("Button", "Delete fault memory", "btn_delete_dtc", "940,860,180,40", true),
                IstaControlItem("TreeItem", "120408 Charging pressure control", "dtc_120408", "24,220,520,28", true),
                IstaControlItem("Button", "Display", "btn_display_doc", "1340,860,120,40", true),
                IstaControlItem("Edit", "Search text", "txt_search", "620,110,240,32", true)
            )
            return@withContext if (nameFilter.isBlank()) all
            else all.filter { it.name.contains(nameFilter, ignoreCase = true) }
        }
        val payload = JSONObject()
            .put("name_filter", nameFilter)
            .put("app", config.appFilter)
        val obj = postJson(config, "/api/controls", payload, timeoutMs = 25_000)
        val arr = obj.optJSONArray("controls")
        if (arr != null) {
            return@withContext List(arr.length()) { i ->
                val item = arr.optJSONObject(i) ?: JSONObject()
                IstaControlItem(
                    controlType = item.optString("type", "Control"),
                    name = item.optString("name", "(unnamed)"),
                    automationId = item.optString("id", ""),
                    bounds = item.optString("bounds", ""),
                    enabled = item.optBoolean("enabled", true)
                )
            }
        }
        // Fallback: parse raw CSV-like lines from uia.txt output
        val raw = obj.optString("raw", "")
        raw.lines().mapNotNull { line ->
            val parts = line.split(",").map { it.trim() }
            if (parts.size >= 3) {
                IstaControlItem(
                    controlType = parts[0],
                    name = parts[1],
                    automationId = parts[2],
                    bounds = parts.getOrElse(3) { "" },
                    enabled = !line.endsWith("false", ignoreCase = true)
                )
            } else null
        }
    }

    suspend fun clickControl(
        config: IstaBridgeConfig,
        name: String,
        simulated: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        if (simulated) return@withContext "SIM UIA Invoke OK: \"$name\" (${config.appFilter})"
        val payload = JSONObject()
            .put("name", name)
            .put("app", config.appFilter)
        val obj = postJson(config, "/api/click_control", payload, timeoutMs = 20_000)
        obj.optString("result", "sent: $name")
    }

    suspend fun setElevation(
        config: IstaBridgeConfig,
        mode: String,
        simulated: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        if (simulated) {
            return@withContext when (mode) {
                "off" -> "SIM: RUNASADMIN layer stripped — restart ISTA to apply (non-elevated)"
                "on" -> "SIM: RUNASADMIN layer restored for programming/coding"
                else -> "SIM: RUNASADMIN=false | ISTAGUI token=medium"
            }
        }
        val obj = postJson(config, "/api/elevation", JSONObject().put("mode", mode), timeoutMs = 20_000)
        obj.optString("result", "(no output)")
    }

    suspend fun sendInputVerb(
        config: IstaBridgeConfig,
        verb: String,
        arg: String,
        simulated: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        if (simulated) return@withContext "SIM input sent: $verb $arg"
        val payload = JSONObject().put("verb", verb).put("arg", arg)
        val obj = postJson(config, "/api/input", payload, timeoutMs = 15_000)
        obj.optString("result", "sent: $verb $arg")
    }

    private fun postJson(
        config: IstaBridgeConfig,
        path: String,
        body: JSONObject,
        timeoutMs: Int = 15_000
    ): JSONObject {
        val base = config.baseUrl.trim().trimEnd('/')
        if (base.isBlank()) throw IOException("Configure the ISTA-MCP bridge URL first")
        val url = URL("$base$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            if (config.apiToken.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${config.apiToken.trim()}")
            }
        }
        try {
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IOException("HTTP $code: ${responseText.take(180)}")
            }
            return if (responseText.trim().startsWith("{")) JSONObject(responseText)
            else JSONObject().put("result", responseText)
        } finally {
            conn.disconnect()
        }
    }

    private fun optBoolOrNull(obj: JSONObject, key: String): Boolean? =
        if (obj.has(key) && !obj.isNull(key)) obj.optBoolean(key) else null

    private fun simulateState(withFrame: Boolean): IstaStateSnapshot {
        val sampleHtml = """
            <html><head><title>ISTA Test Plan</title><style>.h{color:red}</style></head>
            <body>
            <h1>Test Plan — B1214_B58LDU: Charging Pressure Control</h1>
            <div><strong>Fault Code:</strong> 120408 — Charging pressure control: Switch-off as consequence</div>
            <p>A secondary boost control shutoff occurs when a primary plausibility or diverter valve deviation is detected by the DME (MG1CS003).</p>
            <h3>Recommended Diagnostic Steps</h3>
            <ul>
              <li>Verify boost pressure sensor before throttle and MAP sensor plausibility with ignition ON (KL15), engine OFF.</li>
              <li>Inspect charge pipe seals and electronic wastegate linkage for binding.</li>
              <li>Run DME ABL test module: Charge-air system leak check.</li>
            </ul>
            <table>
              <tr><th>Signal</th><th>Target (Idle)</th><th>Measured</th><th>Status</th></tr>
              <tr><td>Ambient pressure</td><td>101.3 kPa</td><td>101.2 kPa</td><td>OK</td></tr>
              <tr><td>Charge-air pressure</td><td>101.3 kPa</td><td>103.0 kPa</td><td>OK</td></tr>
              <tr><td>KL30 supply voltage</td><td>&ge; 12.5 V</td><td>13.10 V</td><td>OK</td></tr>
            </table>
            <script>console.log('ignored');</script>
            </body></html>
        """.trimIndent()
        return IstaStateSnapshot(
            istaRunning = true,
            runAsAdminLayer = false,
            docAgeMs = 4200L,
            docHtml = sampleHtml,
            docText = IstaHtmlParser.toPlainText(sampleHtml),
            frameSource = if (withFrame) "sim-live.jpg" else "skipped",
            frameBytes = if (withFrame) generateSimulatedFrameBytes("ISTA+ Garage Preview (SIM)") else null,
            isSimulated = true,
            fetchedAtMs = System.currentTimeMillis()
        )
    }

    private fun simulateDiagnose(): IstaDiagnoseReport {
        return IstaDiagnoseReport(
            desktopSession = true,
            defenderExcluded = true,
            schedulerOk = true,
            onBattery = false,
            pendingReboot = false,
            pendingFiles = false,
            istaRunning = true,
            istaIntegrity = "medium",
            docAgeMs = 4200L,
            liveStreamMs = 680L,
            sessions = listOf("2026-12-21_124410_WBA8B7G59HK001234", "2026-12-19_191205_WBA8B7G59HK001234"),
            verdict = "All capture/input prerequisites look good (Safety Simulation).",
            blockers = emptyList(),
            notes = listOf("Simulated garage laptop status — configure bridge URL for live SSH/MCP host."),
            isSimulated = true
        )
    }

    private fun generateSimulatedFrameBytes(label: String): ByteArray {
        val w = 640
        val h = 360
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#0F1520"))

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B263B") }
        canvas.drawRect(0f, 0f, w.toFloat(), 54f, headerPaint)

        val stripeBlue = Paint().apply { color = Color.parseColor("#2A8CFF") }
        val stripeRed = Paint().apply { color = Color.parseColor("#E63946") }
        canvas.drawRect(0f, 54f, w * 0.65f, 58f, stripeBlue)
        canvas.drawRect(w * 0.65f, 54f, w.toFloat(), 58f, stripeRed)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 22f
            isFakeBoldText = true
        }
        canvas.drawText(label, 22f, 35f, titlePaint)

        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 15f
        }
        canvas.drawText("VEHICLE: F30 LCI 340i • WBA8B7G59HK001234 • MG1CS003", 22f, 92f, bodyPaint)
        canvas.drawText("DME FAULT: 120408 Charging pressure control — Switch-off", 22f, 122f, bodyPaint)

        // Draw subtle mock trace graph representing an actuation test waveform
        val gridPaint = Paint().apply {
            color = Color.parseColor("#1F2A3D")
            strokeWidth = 1.5f
        }
        for (x in 24..616 step 59) canvas.drawLine(x.toFloat(), 150f, x.toFloat(), 320f, gridPaint)
        for (y in 150..320 step 34) canvas.drawLine(24f, y.toFloat(), 616f, y.toFloat(), gridPaint)

        val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22C55E")
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        val tShift = (System.currentTimeMillis() / 120L) % 60
        var px = 24f
        var py = 240f
        for (i in 0..59) {
            val nx = 24f + i * 10f
            val ny = 235f - (kotlin.math.sin((i + tShift) * 0.28) * 42.0).toFloat()
            if (i > 0) canvas.drawLine(px, py, nx, ny, wavePaint)
            px = nx; py = ny
        }

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            textSize = 13f
            isFakeBoldText = true
        }
        canvas.drawText("SAFETY SIMULATION FRAME — NO GARAGE LAPTOP CONNECTED", 22f, 344f, badgePaint)

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 75, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
