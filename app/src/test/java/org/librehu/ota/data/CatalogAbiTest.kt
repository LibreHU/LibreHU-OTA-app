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
    private val kernelSu32 = Catalog.BUILT_IN.first { it.id == "kernelsu-next-32" }

    @Test
    fun kernelSuNextIsFor64BitUnitsOnly() {
        assertFalse(kernelSu.runsOn(ac8227l))
        assertTrue(kernelSu.runsOn(ac8257))
    }

    /** The UJC201 can run 32-bit code, but its kernel only knows the official app. */
    @Test
    fun the32BitKernelSuNextIsForThe32BitUnitOnly() {
        assertTrue(kernelSu32.runsOn(ac8227l))
        assertFalse(kernelSu32.runsOn(ac8257))
    }

    @Test
    fun everyOtherAppRunsOnBothUnits() {
        val others = Catalog.BUILT_IN - kernelSu - kernelSu32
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

    /**
     * Older LibreHU Apps know no `abis` and tick every app of `apps` in their first setup: an app for some head units
     * only is listed apart, in `unit_apps`, which they do not read.
     */
    @Test
    fun appsForSomeUnitsAreListedApart() {
        val json =
            """{"apps":[{"id":"service","name":"S","repo":"LibreHU/LibreHU-service","package":"org.librehu.service"}],
            "unit_apps":[
            {"id":"kernelsu-next-32","name":"K","repo":"LibreHU/LibreHU-KernelSU-Next-App","package":"org.librehu.ksunext","abis":["armeabi-v7a"]},
            {"id":"bad","name":"B","repo":"a/b","package":"not a package","abis":["armeabi-v7a"]}]}"""
        val apps = CatalogApp.parse(json)
        assertEquals(listOf("service", "kernelsu-next-32"), apps.map { it.id })
        assertEquals(listOf("service"), apps.filter { it.runsOn(ac8257) }.map { it.id })
    }

    @Test
    fun abisOfTheCatalogueAreReadAndWrittenBack() {
        val json = """{"apps":[{"id":"x","name":"X","repo":"a/b","package":"a.b","abis":["arm64-v8a"]}]}"""
        val app = CatalogApp.parse(json).single()
        assertEquals(listOf("arm64-v8a"), app.abis)
        assertEquals(listOf(app), CatalogApp.parse(Catalog.toJson(listOf(app))))
    }
}
