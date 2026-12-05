package casa.mignon.beacon.print

import android.content.Context
import java.io.File
import java.security.SecureRandom

/**
 * Print jobs encoded once, when a "Print a file" step is made: kept in the app's own files
 * (filesDir/jobs/<id>.hbpl, never in Preferences: a page is hundreds of KB) and sent as they are.
 */
object Jobs {
    private fun dir(c: Context) = File(c.filesDir, "jobs").apply { mkdirs() }

    private fun valid(id: String) = id.matches(Regex("[0-9a-f]{8,32}"))

    fun save(c: Context, bytes: ByteArray): String {
        val id = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        File(dir(c), "$id.hbpl").writeBytes(bytes)
        return id
    }

    fun read(c: Context, id: String): ByteArray? = if (valid(id)) File(dir(c), "$id.hbpl").takeIf { it.isFile }?.readBytes() else null

    fun drop(c: Context, id: String) {
        if (valid(id)) File(dir(c), "$id.hbpl").delete()
    }

    /** Removes jobs no step points to any more (a step deleted while Beacon was closed). */
    fun keepOnly(c: Context, ids: Set<String>) {
        dir(c).listFiles()?.forEach { f -> if (f.name.removeSuffix(".hbpl") !in ids) f.delete() }
    }
}
