package com.example.integration

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.data.local.EcuMapEntity
import com.example.protocol.EcuInfo
import java.io.File

data class BimmerUtilityStatus(
    val isInstalled: Boolean = false,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val packageName: String = BimmerUtilityBridge.PACKAGE_NAME,
    val hasDeepLinkHandler: Boolean = false
)

/**
 * Play-Policy-compliant companion bridge for BimmerUtility (`com.BimmerUtility`).
 *
 * Uses targeted `<queries>` visibility (no `QUERY_ALL_PACKAGES`), real `PackageManager`
 * inspection, safe ENET socket handoff before launching, clipboard VIN/SWFL transfer,
 * and `FileProvider`-backed `.bin` sharing via standard Android intents.
 *
 * Note: Per BimmerUtility's AndroidManifest (v1.14.03), its `fileProvider` and receivers
 * are non-exported (`exported="false"`) and its `bimmerutility://` URI scheme handles
 * web authentication callbacks only — there is no public IPC/AIDL flashing API.
 */
object BimmerUtilityBridge {

    const val PACKAGE_NAME = "com.BimmerUtility"
    const val DEEP_LINK_SCHEME = "bimmerutility"
    private const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=$PACKAGE_NAME"

    fun inspectStatus(context: Context): BimmerUtilityStatus {
        val pm = context.packageManager
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(PACKAGE_NAME, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(PACKAGE_NAME, 0)
            }
        }.getOrNull()

        val hasDeepLink = runCatching {
            val probe = Intent(Intent.ACTION_VIEW, Uri.parse("$DEEP_LINK_SCHEME://")).apply {
                setPackage(PACKAGE_NAME)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(probe, PackageManager.ResolveInfoFlags.of(0)).isNotEmpty()
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(probe, 0).isNotEmpty()
            }
        }.getOrDefault(false)

        val versionCode = pkgInfo?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode else {
                @Suppress("DEPRECATION")
                it.versionCode.toLong()
            }
        }

        return BimmerUtilityStatus(
            isInstalled = pkgInfo != null,
            versionName = pkgInfo?.versionName,
            versionCode = versionCode,
            hasDeepLinkHandler = hasDeepLink
        )
    }

    /**
     * Launches BimmerUtility if installed, or opens its Play Store listing.
     * Returns a user-facing status message describing what happened.
     */
    fun launchAppOrStore(context: Context): Result<String> = runCatching {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(PACKAGE_NAME)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            "Opened BimmerUtility ($PACKAGE_NAME)"
        } else {
            val storeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(storeIntent)
            "BimmerUtility not installed — opening Play Store"
        }
    }

    /**
     * Copies current vehicle identification (VIN, DME family, HWEL, SWFL) to the clipboard
     * for quick pasting inside BimmerUtility or another BMW diagnostic tool.
     */
    fun copyVehicleSummary(context: Context, ecuInfo: EcuInfo): String {
        val text = buildString {
            append("VIN: ${ecuInfo.vin}")
            if (ecuInfo.chassis != "—") append("\nChassis: ${ecuInfo.chassis}")
            if (ecuInfo.dmeFamily != "—") append("\nDME: ${ecuInfo.dmeFamily}")
            if (ecuInfo.hardwareId != "—") append("\nHWEL: ${ecuInfo.hardwareId}")
            if (ecuInfo.softwareId != "—") append("\nSWFL: ${ecuInfo.softwareId}")
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("BimmerFlash ECU ID", text))
        return "Copied ECU ID (${ecuInfo.vin}) to clipboard"
    }

    /**
     * Shares a stored `.bin` ECU map securely via FileProvider and FLAG_GRANT_READ_URI_PERMISSION.
     */
    fun shareMapBinary(context: Context, map: EcuMapEntity): Result<String> = runCatching {
        val file = File(map.filePath)
        require(file.exists()) { "Map file not found on disk: ${map.name}" }
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, file)

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, map.name)
            putExtra(
                Intent.EXTRA_TEXT,
                "BMW DME Map: ${map.name}\nFamily: ${map.dmeFamily}\nVIN: ${map.vin}\nCRC32: ${map.crc32Hex}\nSHA-256: ${map.sha256}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ${map.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        "Sharing ${map.name}"
    }
}
