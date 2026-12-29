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

    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "raw.githubusercontent.com"
    )
    private const val MAX_APK_BYTES = 200L * 1024 * 1024
    private const val MIN_APK_BYTES = 1024L * 1024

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
                if (ver.isNotEmpty() && apk.isNotEmpty() && isAllowedUrl(apk)) {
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
                            val url = a.optString("browser_download_url")
                            if (isAllowedUrl(url)) { apk = url; break }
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

    private fun isAllowedUrl(url: String): Boolean {
        return try {
            val uri = Uri.parse(url)
            if (uri.scheme?.lowercase() != "https") return false
            val host = uri.host?.lowercase() ?: return false
            host in ALLOWED_HOSTS
        } catch (_: Exception) { false }
    }

    fun downloadAndInstall(ctx: Context, apkUrl: String): Boolean {
        return try {
            if (!hasInstallPermission(ctx)) return false
            if (!isAllowedUrl(apkUrl)) return false

            val file = File(ctx.cacheDir, "update.apk")
            if (file.exists()) file.delete()

            var currentUrl = apkUrl
            var redirects = 0
            var connected = false
            while (redirects < 5 && !connected) {
                if (!isAllowedUrl(currentUrl)) return false
                val conn = URL(currentUrl).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.setRequestProperty("User-Agent", "Calcula")
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return false
                    currentUrl = if (loc.startsWith("http", ignoreCase = true)) loc else URL(URL(currentUrl), loc).toString()
                    redirects++
                    conn.disconnect()
                    continue
                }
                if (code !in 200..299) return false
                var total = 0L
                conn.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            total += n
                            if (total > MAX_APK_BYTES) { file.delete(); return false }
                            output.write(buf, 0, n)
                        }
                    }
                }
                conn.disconnect()
                if (total < MIN_APK_BYTES) { file.delete(); return false }
                connected = true
            }
            if (!connected || !file.exists()) return false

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