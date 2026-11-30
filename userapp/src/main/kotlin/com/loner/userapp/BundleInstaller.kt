package com.loner.userapp

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The bot's files are packed and encrypted into the app at build time (assets/bot.bin) and unpacked
 * into the app's private storage on first start. This keeps casual users out of the files. It is
 * obfuscation, not real protection: anything shipped inside an app can be extracted by a determined person.
 */
object BundleInstaller {
    /** Folders that hold the user's own data and must survive an app update. */
    private val KEEP = setOf("session", "userdata", "data", "database")

    fun botDir(ctx: android.content.Context) = File(ctx.filesDir, "bot")

    fun ensure(ctx: android.content.Context): File {
        val id = BuildConfig.BUNDLE_ID
        if (id.isBlank() || BuildConfig.BUNDLE_KEY.isBlank()) throw IllegalStateException("This build does not contain the bot files.")
        val dir = botDir(ctx)
        val marker = File(dir, ".bundle-id")
        if (marker.exists() && marker.readText() == id && File(dir, "app-entry.js").exists()) return dir

        BotRuntime.log("Installing bot files, the first start takes a minute...")
        dir.mkdirs()
        dir.listFiles()?.filter { it.name !in KEEP }?.forEach { it.deleteRecursively() }
        val root = dir.canonicalPath + File.separator

        ctx.assets.open("bot.bin").use { raw ->
            val din = DataInputStream(BufferedInputStream(raw, 1 shl 16))
            val iv = ByteArray(16).also { din.readFully(it) }
            val key = BuildConfig.BUNDLE_KEY.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val cipher = Cipher.getInstance("AES/CTR/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) }
            ZipInputStream(BufferedInputStream(CipherInputStream(din, cipher), 1 shl 16)).use { zip ->
                val buf = ByteArray(1 shl 16)
                var count = 0
                while (true) {
                    val e = zip.nextEntry ?: break
                    val out = File(dir, e.name)
                    if (!out.canonicalPath.startsWith(root)) continue          // never write outside the bot folder
                    if (e.isDirectory) { out.mkdirs(); continue }
                    if (e.name.substringBefore('/') in KEEP && out.exists()) continue   // keep the user's own files
                    out.parentFile?.mkdirs()
                    out.outputStream().use { o -> while (true) { val n = zip.read(buf); if (n <= 0) break; o.write(buf, 0, n) } }
                    if (++count % 2000 == 0) BotRuntime.log("Unpacked $count files...")
                }
            }
        }
        if (!File(dir, "app-entry.js").exists()) throw IllegalStateException("The bot files could not be unpacked.")
        marker.writeText(id)
        BotRuntime.log("Bot files ready.")
        return dir
    }
}
