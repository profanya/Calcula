package com.example.expressivecalculator

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object UpdateChecker {
    data class Release(val version: String, val apkUrl: String, val notes: String, val prerelease: Boolean)
    data class FetchResult(val ok: Boolean, val release: Release?, val message: String?)

    private const val RAW_BASE = "https://raw.githubusercontent.com/profanya/Calcula"
    private const val API = "https://api.github.com/repos/profanya/Calcula/releases"

    fun hasInstallPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    fun requestInstallPermission(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
            val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        }
    }

    fun compareVersions(a: String, b: String): Int {
        fun split(v: String): Pair<List<Int>, String?> {
            val parts = v.split('-', limit = 2)
            val nums = parts[0].split('.').mapNotNull { it.toIntOrNull() }
            return nums to parts.getOrNull(1)
        }
        val (na, sa) = split(a)
        val (nb, sb) = split(b)
        for (i in 0 until maxOf(na.size, nb.size)) {
            val x = na.getOrElse(i) { 0 }
            val y = nb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        if (sa == null && sb != null) return 1
        if (sa != null && sb == null) return -1
        if (sa != null && sb != null) return sa.compareTo(sb)
        return 0
    }

    fun isNewer(remote: String, local: String): Boolean = compareVersions(remote, local) > 0

    fun fetchLatest(includeBeta: Boolean): FetchResult {
        val branch = if (includeBeta) "beta" else "main"
        try {
            val conn = URL("$RAW_BASE/$branch/version.json").openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "Calcula")
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val obj = JSONObject(body)
                val ver = obj.optString("version").trim()
                val apk = obj.optString("apk")
                if (ver.isNotEmpty() && apk.isNotEmpty()) {
                    return FetchResult(true, Release(ver, apk, obj.optString("notes"), includeBeta), null)
                }
            }
        } catch (_: Exception) { }

        return try {
            val conn = URL(API).openConnection() as HttpURLConnection
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "Calcula")
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            val code = conn.responseCode
            if (code !in 200..299) return FetchResult(false, null, "HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            var best: Release? = null
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optBoolean("draft")) continue
                val pre = o.optBoolean("prerelease")
                if (pre && !includeBeta) continue
                val tag = o.optString("tag_name").trim().removePrefix("v").removePrefix("V")
                val assets = o.optJSONArray("assets")
                var apk: String? = null
                if (assets != null) {
                    for (j in 0 until assets.length()) {
                        val a = assets.getJSONObject(j)
                        val name = a.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apk = a.optString("browser_download_url")
                            break
                        }
                    }
                }
                if (apk == null || tag.isEmpty()) continue
                if (best == null || compareVersions(tag, best.version) > 0) {
                    best = Release(tag, apk, o.optString("body"), pre)
                }
            }
            FetchResult(true, best, null)
        } catch (e: Exception) {
            FetchResult(false, null, e.message)
        }
    }

    fun downloadAndInstall(ctx: Context, apkUrl: String): Boolean {
        return try {
            if (!hasInstallPermission(ctx)) return false
            val file = File(ctx.cacheDir, "update.apk")
            val conn = URL(apkUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }

            val installer = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            if (Build.VERSION.SDK_INT >= 34) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val intent = Intent(ctx, InstallResultReceiver::class.java)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pi = PendingIntent.getBroadcast(ctx, id, intent, flags)
                session.commit(pi.intentSender)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(confirm)
                }
                "Подтвердите установку"
            }
            PackageInstaller.STATUS_SUCCESS -> "Обновление установлено"
            else -> "Ошибка установки: " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: status.toString())
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}