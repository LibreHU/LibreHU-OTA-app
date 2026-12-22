package org.librehu.ota.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random

/** [BootImage]: the header kept for LineageOS, and the write script run by a real shell on a file. */
class BootImageTest {
    @get:Rule
    val dir = TemporaryFolder()

    private val stock = "bootopt=64S3,32N2,64N2 buildvariant=user"

    private fun image(
        name: String,
        size: Int,
        cmdline: String = stock,
        footer: Boolean = true,
    ): File {
        val b = Random(name.hashCode()).nextBytes(size)
        "ANDROID!".toByteArray().copyInto(b)
        b.fill(0, 64, 576)
        cmdline.toByteArray().copyInto(b, 64)
        if (footer) "AVBf".toByteArray().copyInto(b, size - 64)
        return dir.newFile(name).apply { writeBytes(b) }
    }

    private fun cmdline(b: ByteArray) = String(b, 64, 512).substringBefore('\u0000')

    private fun ByteArray.sha() = MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

    @Test
    fun `option added, nothing else changed, file untouched`() {
        val f = image("a.img", 8192)
        val before = f.readBytes()
        val out = BootImage.withHeader(f, BootImage.permissiveHeader(f)!!).use { it.readBytes() }
        assertEquals("$stock ${BootImage.PERMISSIVE}", cmdline(out))
        assertEquals(before.size, out.size)
        assertArrayEquals(before.copyOfRange(0, 64), out.copyOfRange(0, 64))
        assertArrayEquals(before.copyOfRange(576, before.size), out.copyOfRange(576, out.size))
        assertArrayEquals(before, f.readBytes())
    }

    @Test
    fun `nothing to change`() {
        assertNull(BootImage.permissiveHeader(image("b.img", 8192, "$stock ${BootImage.PERMISSIVE}")))
        assertNull(BootImage.permissiveHeader(dir.newFile("c.img").apply { writeBytes(ByteArray(8192)) }))
        assertNull(BootImage.permissiveHeader(dir.newFile("d.img").apply { writeBytes(ByteArray(10)) }))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `command line too long`() {
        BootImage.permissiveHeader(image("e.img", 8192, "a".repeat(490)))
    }

    /** Exit code of the script writing [img] over [part]. */
    private fun write(
        img: File,
        part: File,
        sha: String = img.readBytes().sha(),
    ): Int {
        val script = BootImage.writeScript("/none/x ${part.path}", img.length(), sha, "${dir.root}/bk/old.img", BootImage.hasFooter(img))
        val blockdev = "blockdev() { [ \"\$1\" = --setrw ] || wc -c < \"\$2\"; }"
        val p = ProcessBuilder("sh", "-c", "$blockdev\n$script").redirectErrorStream(true).start()
        p.outputStream.use { o -> img.inputStream().use { it.copyTo(o) } }
        p.inputStream.readBytes()
        return p.waitFor()
    }

    @Test
    fun `larger partition gets the footer at its end`() {
        val img = image("new.img", 64 * 1024)
        val part = image("part.img", 256 * 1024)
        val old = part.readBytes()
        assertEquals(0, write(img, part))
        val now = part.readBytes()
        assertEquals(old.size, now.size)
        assertArrayEquals(img.readBytes(), now.copyOf(64 * 1024))
        assertArrayEquals(img.readBytes().takeLast(64).toByteArray(), now.takeLast(64).toByteArray())
        assertArrayEquals(old, File(dir.root, "bk/old.img").readBytes())
    }

    @Test
    fun `same size, too big, damaged, no footer`() {
        val img = image("n.img", 64 * 1024)
        val same = image("same.img", 64 * 1024)
        assertEquals(0, write(img, same))
        assertArrayEquals(img.readBytes(), same.readBytes())
        val small = image("small.img", 4096)
        val before = small.readBytes()
        assertEquals(4, write(img, small))
        assertArrayEquals(before, small.readBytes())
        assertEquals(6, write(img, image("p.img", 64 * 1024), sha = "0".repeat(64)))
        assertTrue(BootImage.hasFooter(img))
        assertFalse(BootImage.hasFooter(image("nofoot.img", 8192, footer = false)))
    }
}
