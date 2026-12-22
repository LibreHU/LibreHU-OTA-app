package org.librehu.ota.data

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import org.librehu.ota.install.Installer
import org.librehu.ota.R
import org.librehu.ota.install.Root
import org.librehu.ota.install.Space
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

data class ZipCategory(
    val id: String,
    val name: String,
    val description: String,
    /** Sections of the category, in display order. */
    val subcategories: List<ZipSubcategory> = emptyList(),
)

data class ZipSubcategory(
    val id: String,
    val name: String,
    val description: String,
)

/** A flashable zip of the LibreHU-flashablesZips repository (its index.json). */
data class FlashZip(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val warning: String,
    /** `ro.product.device` values it is made for; empty = any. */
    val devices: List<String>,
    val version: String,
    val url: String,
    val size: Long,
    val sha256: String,
    /** Image published alone, written straight to [partition] by root (TWRP itself, for instance). */
    val imageUrl: String,
    val imageSize: Long,
    val imageSha256: String,
    val partition: String,
    /** Id of the zip undoing this one. */
    val restore: String,
    /** Restore zip: shown from the zip it undoes only. */
    val hidden: Boolean,
    val upstream: String,
    val license: String,
    /** Section of its category (empty: after the known ones). */
    val subcategory: String = "",
    /** Zips shown on one card, each one a [variant] of it (empty: alone). */
    val group: String = "",
    val groupName: String = "",
    val groupDescription: String = "",
    val variant: String = "",
    /** Smaller first. */
    val order: Int = Int.MAX_VALUE,
    val screenshots: List<String> = emptyList(),
) {
    val compatible get() = devices.isEmpty() || Build.DEVICE in devices
}

data class ZipIndex(
    val categories: List<ZipCategory>,
    val zips: List<FlashZip>,
    val generated: Long,
)

/**
 * Flashable zips by category, from `index.json` of the `zips` release of LibreHU-flashablesZips: flashed by TWRP
 * (OpenRecoveryScript, then a reboot to recovery), or, for an image, written straight to its partition as root.
 * Blocking: call from a background thread.
 */
object Zips {
    const val INDEX_URL = "https://github.com/LibreHU/LibreHU-flashablesZips/releases/download/zips/index.json"
    private const val PREF_INDEX = "zips_index_cache"
    private const val BACKUP_DIR = "/sdcard/LibreHU/backup"
    private val SAFE_ID = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")

    fun indexUrl(context: Context) = OtaSettingsStore.value(context).zipsIndexUrl.ifBlank { INDEX_URL }

    /** Index from the network, else the last one received (offline). */
    fun load(context: Context): Result<ZipIndex> {
        val prefs = context.getSharedPreferences("ota", Context.MODE_PRIVATE)
        val fresh = runCatching { GitHub.get(indexUrl(context)) }
        fresh.getOrNull()?.let { json -> runCatching { parse(json) }.onSuccess { prefs.edit().putString(PREF_INDEX, json).apply() } }
        val json =
            fresh.getOrNull() ?: prefs.getString(PREF_INDEX, null) ?: return Result.failure(fresh.exceptionOrNull() ?: Exception("index"))
        return runCatching { parse(json) }
    }

    fun parse(json: String): ZipIndex {
        val o = JSONObject(json)
        val fr = Locale.getDefault().language == "fr"
        val cats =
            o.optJSONArray("categories").objects().map { c ->
                ZipCategory(
                    c.getString("id"),
                    (if (fr) c.optString("name_fr") else "").ifEmpty { c.optString("name", c.getString("id")) },
                    (if (fr) c.optString("description_fr") else "").ifEmpty { c.optString("description") },
                    c.optJSONArray("subcategories").objects().map { sc ->
                        ZipSubcategory(
                            sc.getString("id"),
                            (if (fr) sc.optString("name_fr") else "").ifEmpty { sc.optString("name", sc.getString("id")) },
                            (if (fr) sc.optString("description_fr") else "").ifEmpty { sc.optString("description") },
                        )
                    },
                )
            }
        val zips =
            // The id names files and goes into root commands: letters, digits, '.', '_' and '-' only.
            o.optJSONArray("zips").objects().filter { SAFE_ID.matches(it.optString("id")) }.map { z ->
                FlashZip(
                    id = z.getString("id"),
                    name = z.optString("name", z.getString("id")),
                    category = z.optString("category"),
                    description = z.optString("description"),
                    warning = z.optString("warning"),
                    devices = z.optJSONArray("devices").strings(),
                    version = z.optString("version"),
                    url = z.getString("url"),
                    size = z.optLong("size"),
                    sha256 = z.optString("sha256"),
                    imageUrl = z.optString("image_url"),
                    imageSize = z.optLong("image_size"),
                    imageSha256 = z.optString("image_sha256"),
                    partition = z.optString("partition"),
                    restore = z.optString("restore"),
                    hidden = z.optBoolean("hidden"),
                    upstream = z.optString("upstream"),
                    license = z.optString("license"),
                    subcategory = z.optString("subcategory"),
                    group = z.optString("group"),
                    groupName = z.optString("group_name"),
                    groupDescription = z.optString("group_description"),
                    variant = z.optString("variant"),
                    order = if (z.has("order")) z.optInt("order", Int.MAX_VALUE) else Int.MAX_VALUE,
                    screenshots = z.optJSONArray("screenshots").strings().filter { it.startsWith("https://") },
                )
            }
        return ZipIndex(cats, zips, o.optLong("generated"))
    }

    /** Downloads [z], checks it, and has TWRP flash it at the next start in recovery. */
    fun flash(
        context: Context,
        z: FlashZip,
    ): Configs.Outcome {
        if (!Root.isAvailable()) return Configs.Outcome.Failed("root")
        if (!z.compatible) return Configs.Outcome.Failed("device ${Build.DEVICE}")
        // The zip, then its copy for TWRP.
        Space.missingMb(context, z.size, z.size)?.let { return Configs.Outcome.Failed(context.getString(R.string.no_space, it)) }
        val file =
            try {
                Installer.download(context, z.url, "zip-${z.id}.zip") {}
            } catch (e: Exception) {
                return Configs.Outcome.Failed(e.message ?: e.javaClass.simpleName)
            }
        try {
            return flashFile(context, z, file)
        } finally {
            file.delete()
        }
    }

    /** [file] (downloaded, or from a USB key) checked against [z]'s SHA-256, then handed to TWRP. */
    fun flashFile(
        context: Context,
        z: FlashZip,
        file: File,
    ): Configs.Outcome {
        if (!Root.isAvailable()) return Configs.Outcome.Failed("root")
        if (!z.compatible) return Configs.Outcome.Failed("device ${Build.DEVICE}")
        // Nothing is flashed unchecked: an index entry without its SHA-256 is refused.
        if (z.sha256.isBlank() || !sha256(file).equals(z.sha256, ignoreCase = true)) return Configs.Outcome.Failed("SHA-256")
        val r = file.inputStream().use { Configs.flash(it, "${z.id}.zip", size = file.length()) }
        History.add(
            context,
            z.name,
            "${z.version} · TWRP",
            r is Configs.Outcome.Done,
            if (r is Configs.Outcome.Failed) r.reason else "OK",
        )
        return r
    }

    /**
     * Writes the image of [z] to its partition now (root, no recovery needed): device and size checked, the current
     * partition copied to /sdcard/LibreHU/backup first, the written blocks read back and compared.
     */
    fun writeImage(
        context: Context,
        z: FlashZip,
    ): Configs.Outcome {
        if (!Root.isAvailable()) return Configs.Outcome.Failed("root")
        if (!z.compatible) return Configs.Outcome.Failed("device ${Build.DEVICE}")
        if (z.imageUrl.isBlank() || !Regex("[a-z0-9_]+").matches(z.partition)) return Configs.Outcome.Failed("image")
        // The image, then the copy of the partition it replaces.
        Space.missingMb(context, z.imageSize, z.imageSize)?.let { return Configs.Outcome.Failed(context.getString(R.string.no_space, it)) }
        val file =
            try {
                Installer.download(context, z.imageUrl, "img-${z.id}.img") {}
            } catch (e: Exception) {
                return Configs.Outcome.Failed(e.message ?: e.javaClass.simpleName)
            }
        try {
            return writeImageFile(context, z, file)
        } finally {
            file.delete()
        }
    }

    /** [file] (downloaded, or from a USB key) checked against [z]'s image SHA-256, then written to its partition. */
    fun writeImageFile(
        context: Context,
        z: FlashZip,
        file: File,
    ): Configs.Outcome {
        if (!Root.isAvailable()) return Configs.Outcome.Failed("root")
        if (!z.compatible) return Configs.Outcome.Failed("device ${Build.DEVICE}")
        if (!Regex("[a-z0-9_]+").matches(z.partition)) return Configs.Outcome.Failed("image")
        if (z.imageSha256.isBlank() || !sha256(file).equals(z.imageSha256, ignoreCase = true)) return Configs.Outcome.Failed("SHA-256")
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(java.util.Date())
        // LineageOS of this unit needs its boot option, which the published kernel images do not have: [file] itself (it may
        // be on a USB key) is never changed, the option goes in the header sent to the partition.
        val header =
            try {
                if (z.partition == "boot" && lineagePermissive()) BootImage.permissiveHeader(file) else null
            } catch (e: Exception) {
                return Configs.Outcome.Failed(e.message ?: "image")
            }
        val open = { header?.let { BootImage.withHeader(file, it) } ?: file.inputStream() }
        val script =
            BootImage.writeScript(
                candidates = listOf("", "platform/*/", "platform/*/*/").joinToString(" ") { "/dev/block/${it}by-name/${z.partition}" },
                size = file.length(),
                sha256 = open().use { sha256(it) },
                backup = "$BACKUP_DIR/${z.partition}-$stamp.img",
                footer = BootImage.hasFooter(file),
            )
        val out = open().use { Root.run(script, it, timeoutS = 300) } ?: return Configs.Outcome.Failed("su")
        val r =
            when (out.exit) {
                0 -> Configs.Outcome.Done("/dev/block/by-name/${z.partition} ($BACKUP_DIR/${z.partition}-$stamp.img)")
                3 -> Configs.Outcome.Failed("partition ${z.partition}?")
                4 -> Configs.Outcome.Failed("size")
                5 -> Configs.Outcome.Failed("backup")
                6, 7 -> Configs.Outcome.Failed("verify: reflash $BACKUP_DIR/${z.partition}-$stamp.img")
                else -> Configs.Outcome.Failed(out.output.ifEmpty { "exit ${out.exit}" })
            }
        History.add(
            context,
            z.name,
            "${z.version} → ${z.partition}",
            r is Configs.Outcome.Done,
            if (r is Configs.Outcome.Failed) r.reason else "OK",
        )
        return r
    }

    /** LineageOS is running, or a kernel started with its boot option (same rule as the zips of the recovery). */
    private fun lineagePermissive(): Boolean =
        Root
            .run("getprop ro.lineage.version; grep -o ${BootImage.PERMISSIVE} /proc/cmdline")
            ?.output
            .orEmpty()
            .lineSequence()
            .map { it.trim() }
            .any { it == BootImage.PERMISSIVE || Regex("\\d+\\.\\d.*").matches(it) }

    fun sha256(f: File): String = f.inputStream().use { sha256(it) }

    private fun sha256(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(1 shl 16)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
}
