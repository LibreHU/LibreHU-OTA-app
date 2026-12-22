package org.librehu.ota.data

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** [Configs.whole] run by a real shell: a cut file must not take the place of the good one. */
class WholeTest {
    @get:Rule
    val dir = TemporaryFolder()

    /** Exit code of the test on a file of [written] bytes when [size] bytes were sent. */
    private fun whole(
        written: Int,
        size: Long,
    ): Int {
        val f = File(dir.root, "a file").apply { writeBytes(ByteArray(written)) }
        val p = ProcessBuilder("sh", "-c", "t='${f.path}'; ${Configs.whole("\"\$t\"", size)}").redirectErrorStream(true).start()
        p.inputStream.readBytes()
        return p.waitFor()
    }

    @Test
    fun `whole file`() = assertEquals(0, whole(1000, 1000))

    @Test
    fun `cut file`() = assertEquals(1, whole(400, 1000))

    @Test
    fun `empty file`() = assertEquals(0, whole(0, 0))

    @Test
    fun `unknown size does not block`() = assertEquals(0, whole(400, -1))
}
