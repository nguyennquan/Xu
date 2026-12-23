package vn.trolyxem.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** Kiểm tra định dạng đồng hồ hiển thị. */
class TimeFormatTest {

    @Test
    fun mmss_dramaDuration_is60Minutes() {
        assertEquals("60:00", TimeFormat.mmss(Config.DRAMA_MS))
    }

    @Test
    fun mmss_roundsUpPartialSecond() {
        assertEquals("00:01", TimeFormat.mmss(1L))
        assertEquals("10:00", TimeFormat.mmss(Config.TASK_MS))
    }

    @Test
    fun mmss_negativeIsZero() {
        assertEquals("00:00", TimeFormat.mmss(-5L))
    }

    @Test
    fun hhmmss_formatsHoursMinutesSeconds() {
        assertEquals("01:05:09", TimeFormat.hhmmss((3600L + 5 * 60 + 9) * 1000L))
    }

    @Test
    fun hhmmss_negativeIsZero() {
        assertEquals("00:00:00", TimeFormat.hhmmss(-1L))
    }
}
