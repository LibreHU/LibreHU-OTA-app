package org.librehu.ota.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogBetaTest {
    private val editions = listOf("librehu-service", "ivi", "main")

    private val launcher =
        CatalogApp(
            "launcher",
            "LibreHU Launcher",
            "LibreHU/LibreHU-Launcher-App",
            "org.librehu.launcher",
            branches = editions,
            betaBranches = editions.associateWith { "$it-beta" },
        )

    @Test
    fun eachEditionFollowsItsOwnBetaBranch() {
        assertEquals("librehu-service-beta", launcher.betaFor(Edition.LIBREHU_SERVICE))
        assertEquals("ivi-beta", launcher.betaFor(Edition.IVI))
        assertEquals("main-beta", launcher.betaFor(Edition.GENERIC))
    }

    @Test
    fun singleBranchAppKeepsItsBetaForEveryEdition() {
        val service = CatalogApp("service", "LibreHU service", "LibreHU/LibreHU-service", "org.librehu.service", beta = "main-beta")
        for (e in Edition.entries) assertEquals("main-beta", service.betaFor(e))
    }

    @Test
    fun editionMissingFromTheAppUsesTheBetaOfItsFirstBranch() {
        val viper =
            CatalogApp(
                "viper",
                "ViPER4Android LibreHU",
                "LibreHU/LibreHU-ViPER4Android-app",
                "com.llsl.viper4android",
                branches = listOf("librehu-service"),
                betaBranches = mapOf("librehu-service" to "librehu-service-beta"),
            )
        assertEquals("librehu-service-beta", viper.betaFor(Edition.IVI))
    }

    @Test
    fun noBetaGivesAnEmptyBranch() {
        val disc = CatalogApp("disc", "LibreHU Disc", "LibreHU/LibreHU-disc-app", "org.librehu.disc")
        assertEquals("", disc.betaFor(Edition.LIBREHU_SERVICE))
    }
}
