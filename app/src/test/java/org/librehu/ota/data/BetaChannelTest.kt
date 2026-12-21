package org.librehu.ota.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beta channel of an app: the choice for all apps (quick setup, settings) with the one made on each app's page. */
class BetaChannelTest {
    @Test
    fun byDefaultEveryAppIsStable() {
        assertFalse(OtaSettings().isBeta("org.librehu.service"))
    }

    @Test
    fun oneByOne() {
        val s = OtaSettings(beta = setOf("org.librehu.service"))
        assertTrue(s.isBeta("org.librehu.service"))
        assertFalse(s.isBeta("org.librehu.launcher"))
    }

    @Test
    fun allAppsExceptThoseKeptOnStable() {
        val s = OtaSettings(betaAll = true, notBeta = setOf("org.librehu.launcher"), beta = setOf("org.librehu.fm"))
        assertTrue(s.isBeta("org.librehu.service"))
        assertTrue(s.isBeta("org.librehu.fm"))
        assertFalse(s.isBeta("org.librehu.launcher"))
    }
}
