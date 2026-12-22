package org.librehu.ota.ui.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LongTextTest {
    private val filler = "a b c d e f g h ".repeat(8).trim()

    @Test
    fun shortTextStaysWhole() = assertEquals("Short." to false, splitLong("Short."))

    @Test
    fun cutsAfterTheLastSentenceThatFits() {
        assertEquals("First sentence of the help. Second one." to true, splitLong("First sentence of the help. Second one. $filler."))
        // No space after a Chinese full stop.
        assertEquals("电台与声音一起发送并由调频芯片解码的数据内容说明。" to true, splitLong("电台与声音一起发送并由调频芯片解码的数据内容说明。" + "字".repeat(120)))
    }

    @Test
    fun cutsBeforeAColonWhenTheSentenceIsLong() {
        val head = "Data sent by the stations with the sound and decoded by the chip"
        assertEquals(head to true, splitLong("$head : $filler"))
    }

    @Test
    fun neverLongerThanTheLimit() {
        for (t in listOf(filler, "x".repeat(300), "Version 1.2.3 " + filler)) assertTrue(splitLong(t).first.length <= LONG_TEXT)
    }
}
