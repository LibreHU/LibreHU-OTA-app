package org.librehu.ota.install

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which KernelSU needs a metamodule before a module changes /system. */
class MetamoduleTest {
    @Test
    fun kernelSuNextNeedsOneSince3() {
        assertTrue(SystemInstall.usesMetamodules(official = false, next = "v3.0.0"))
        assertTrue(SystemInstall.usesMetamodules(official = false, next = "v3.4.2-414-g9a4d039b"))
        assertFalse(SystemInstall.usesMetamodules(official = false, next = "v1.1.1"))
    }

    @Test
    fun officialKernelSuNeedsOne() {
        assertTrue(SystemInstall.usesMetamodules(official = true, next = null))
    }

    @Test
    fun anotherManagerIsNotJudged() {
        assertFalse(SystemInstall.usesMetamodules(official = false, next = null))
        assertFalse(SystemInstall.usesMetamodules(official = false, next = ""))
    }
}
