package org.librehu.ota.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An app without native code for the head unit's processor is not offered there (32-bit AC8227L). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class CatalogAbiTest {
    private val ac8227l = listOf("armeabi-v7a", "armeabi")
    private val ac8257 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")

    private val kernelSu = Catalog.BUILT_IN.first { it.id == "kernelsu-next" }

    @Test
    fun kernelSuNextIsFor64BitUnitsOnly() {
        assertFalse(kernelSu.runsOn(ac8227l))
        assertTrue(kernelSu.runsOn(ac8257))
    }

    @Test
    fun everyOtherAppRunsOnBothUnits() {
        val others = Catalog.BUILT_IN - kernelSu
        assertEquals(emptyList<String>(), others.filterNot { it.runsOn(ac8227l) && it.runsOn(ac8257) }.map { it.id })
    }

    /** The downloaded catalogue has no `abis` for KernelSU Next yet: the built-in entry's are used. */
    @Test
    fun downloadedCatalogueWithoutAbisKeepsTheBuiltInOnes() {
        val json =
            """{"apps":[
            {"id":"kernelsu-next","name":"KernelSU Next","repo":"KernelSU-Next/KernelSU-Next","package":"com.rifsxd.ksunext","tagged":true},
            {"id":"service","name":"LibreHU service","repo":"LibreHU/LibreHU-service","package":"org.librehu.service"}]}"""
        val apps = CatalogApp.parse(json)
        assertEquals(listOf("service"), apps.filter { it.runsOn(ac8227l) }.map { it.id })
        assertEquals(listOf("kernelsu-next", "service"), apps.filter { it.runsOn(ac8257) }.map { it.id })
    }

    @Test
    fun abisOfTheCatalogueAreReadAndWrittenBack() {
        val json = """{"apps":[{"id":"x","name":"X","repo":"a/b","package":"a.b","abis":["arm64-v8a"]}]}"""
        val app = CatalogApp.parse(json).single()
        assertEquals(listOf("arm64-v8a"), app.abis)
        assertEquals(listOf(app), CatalogApp.parse(Catalog.toJson(listOf(app))))
    }
}
