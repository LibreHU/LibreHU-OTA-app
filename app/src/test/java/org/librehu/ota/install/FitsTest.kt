package org.librehu.ota.install

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** [SystemInstall.FITS] run by a real shell, with a `df` of our own. */
class FitsTest {
    @get:Rule
    val dir = TemporaryFolder()

    /** The folder replaced holds [oldKb], the new file is [newKb], `df` says [free] is available. */
    private fun fits(
        oldKb: Int,
        newKb: Int,
        free: String,
    ): Int {
        val old = File(dir.root, "old-$oldKb-$newKb").apply { mkdirs() }
        if (oldKb > 0) File(old, "app.apk").writeBytes(ByteArray(oldKb * 1024) { 1 })
        val new = File(dir.root, "new-$oldKb-$newKb").apply { writeBytes(ByteArray(newKb * 1024) { 1 }) }
        val df = "df() { echo 'Filesystem 1K-blocks Used Available Use% Mounted on'; echo '/dev/root 2000000 1 $free 99% /'; }"
        val p = ProcessBuilder("sh", "-c", "$df\n${SystemInstall.FITS}\nfits '$old' '$new' /").redirectErrorStream(true).start()
        p.inputStream.readBytes()
        return p.waitFor()
    }

    @Test
    fun `enough free space`() = assertEquals(0, fits(0, 1000, "5000"))

    @Test
    fun `fits only once the old copy is gone`() = assertEquals(0, fits(1000, 1000, "500"))

    @Test
    fun `too big is refused before anything is removed`() = assertEquals(1, fits(100, 5000, "500"))

    @Test
    fun `unknown free space does not block`() = assertEquals(0, fits(0, 1000, "?"))
}
