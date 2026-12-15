package vn.trolyxem.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kiểm tra phần nhận diện từ khóa nhiệm vụ (không cần Android, chạy trên JVM). */
class TaskDetectorTest {

    private val keywords = Config.DEFAULT_KEYWORDS.map { TaskDetector.normalize(it) }

    @Test
    fun normalize_removesVietnameseDiacritics_lowercases_collapsesSpaces() {
        assertEquals("xem 10 phut de nhan xu", TaskDetector.normalize("  Xem 10 PHÚT   để nhận Xu "))
    }

    @Test
    fun normalize_handlesLetterD() {
        assertEquals("dang do", TaskDetector.normalize("Đang đỏ"))
    }

    @Test
    fun match_textWithDiacritics_isFound() {
        val r = TaskDetector.match(listOf("Mua ngay", "Xem 10 phút để nhận xu"), keywords)
        assertTrue(r is DetectResult.Found)
        assertEquals("Xem 10 phút để nhận xu", (r as DetectResult.Found).matched)
    }

    @Test
    fun match_textWithoutDiacritics_isFound() {
        assertTrue(TaskDetector.match(listOf("xem 10 phut de nhan xu"), keywords) is DetectResult.Found)
    }

    @Test
    fun match_textSplitAcrossNodes_isFoundByJoinedText() {
        assertTrue(TaskDetector.match(listOf("Xem", "10 phút", "để nhận xu"), keywords) is DetectResult.Found)
    }

    @Test
    fun match_unrelatedText_isNotFound_withTextCount() {
        val r = TaskDetector.match(listOf("Mua ngay", "Giỏ hàng"), keywords)
        assertTrue(r is DetectResult.NotFound)
        assertEquals(2, (r as DetectResult.NotFound).textCount)
    }

    @Test
    fun match_emptyKeywords_isNotFound() {
        assertTrue(TaskDetector.match(listOf("Xem 10 phút để nhận xu"), emptyList()) is DetectResult.NotFound)
    }
}
