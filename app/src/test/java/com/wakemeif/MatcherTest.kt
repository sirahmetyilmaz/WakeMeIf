package com.wakemeif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MatcherTest {

    // ---- norm: Turkish characters and case ----

    @Test
    fun `norm ignores Turkish characters and case`() {
        assertEquals("gorusme", Matcher.norm("GÖRÜŞME"))
        assertEquals("gorusme", Matcher.norm("görüşme"))
        assertEquals("isik", Matcher.norm("IŞIK")) // Turkish "I" -> "ı" -> "i"
        assertEquals("cagri", Matcher.norm("Çağrı"))
    }

    @Test
    fun `splitList accepts comma semicolon and newline`() {
        assertEquals(listOf("a", "b c", "d", "e"), Matcher.splitList(" a , b c;d\n\ne ,"))
    }

    // ---- contact / phone number matching ----

    @Test
    fun `phone numbers match regardless of country code leading zero and spaces`() {
        val who = "+90 532 123 45 67"
        assertTrue(Matcher.contactMatches("0532 123 45 67", who))
        assertTrue(Matcher.contactMatches("905321234567", who))
        assertTrue(Matcher.contactMatches("5321234567", who))
        assertFalse(Matcher.contactMatches("0532 123 45 68", who))
    }

    @Test
    fun `short numbers are treated as names not phone numbers`() {
        assertFalse(Matcher.contactMatches("123456", "Ahmet"))
    }

    @Test
    fun `name match ignores message count in parentheses`() {
        assertTrue(Matcher.contactMatches("jane", "Jane Doe (3 messages)"))
        assertFalse(Matcher.contactMatches("messages", "Jane (3 messages)"))
        assertTrue(Matcher.contactMatches("ŞÜKRÜ", "sukru bey"))
    }

    // ---- time window and weekdays ----

    private fun at(dayOfWeek: Int, hour: Int, minute: Int = 0): Calendar =
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, dayOfWeek)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
        }

    @Test
    fun `parseTime validates input`() {
        assertEquals(9 * 60 + 30, Matcher.parseTime(" 09:30 "))
        assertNull(Matcher.parseTime("24:00"))
        assertNull(Matcher.parseTime("12:60"))
        assertNull(Matcher.parseTime("abc"))
    }

    @Test
    fun `window within the same day`() {
        val r = Rule(windowEnabled = true, windowStart = "09:00", windowEnd = "18:00")
        assertTrue(Matcher.inWindow(r, at(Calendar.MONDAY, 9)))
        assertTrue(Matcher.inWindow(r, at(Calendar.MONDAY, 17, 59)))
        assertFalse(Matcher.inWindow(r, at(Calendar.MONDAY, 18)))
        assertFalse(Matcher.inWindow(r, at(Calendar.MONDAY, 8, 59)))
    }

    @Test
    fun `window crossing midnight`() {
        val r = Rule(windowEnabled = true, windowStart = "22:00", windowEnd = "07:00")
        assertTrue(Matcher.inWindow(r, at(Calendar.MONDAY, 23)))
        assertTrue(Matcher.inWindow(r, at(Calendar.MONDAY, 3)))
        assertFalse(Matcher.inWindow(r, at(Calendar.MONDAY, 12)))
    }

    @Test
    fun `disabled days are skipped`() {
        val weekdays = 0b0011111 // Mon..Fri
        val r = Rule(days = weekdays)
        assertTrue(Matcher.inWindow(r, at(Calendar.MONDAY, 12)))
        assertTrue(Matcher.inWindow(r, at(Calendar.FRIDAY, 12)))
        assertFalse(Matcher.inWindow(r, at(Calendar.SATURDAY, 12)))
        assertFalse(Matcher.inWindow(r, at(Calendar.SUNDAY, 12)))
    }

    // ---- findNew: rule matching and de-duplication ----

    private val now = 1_800_000_000_000L
    private fun msg(sender: String, text: String, time: Long = now, chat: String = sender) =
        Matcher.Msg(sender, text, time, chat)

    /** In-memory stand-in for Store.markFired */
    private class FakeFired : (String) -> Boolean {
        val seen = mutableSetOf<String>()
        override fun invoke(fp: String) = seen.add(fp)
    }

    private fun find(msgs: List<Matcher.Msg>, r: Rule, fired: FakeFired = FakeFired()) =
        Matcher.findNew(msgs, r, "key", now, fired)

    @Test
    fun `keyword match ignores Turkish accents and case`() {
        val r = Rule(keywords = "gorusme, mülakat")
        val hit = find(listOf(msg("HR", "Yarın saat 10'da GÖRÜŞME yapalım")), r) // "Let's meet at 10 tomorrow"
        assertNotNull(hit)
        assertEquals("gorusme", hit!!.keyword)
        assertNull(hit.contact)
    }

    @Test
    fun `English keywords match case-insensitively`() {
        val r = Rule(keywords = "Interview, job offer")
        val hit = find(listOf(msg("Recruiter", "Can we schedule an INTERVIEW tomorrow?")), r)
        assertEquals("interview", hit?.keyword)
    }

    @Test
    fun `no keywords and no contacts never matches`() {
        assertNull(find(listOf(msg("Jane", "interview")), Rule()))
    }

    @Test
    fun `same message does not fire twice`() {
        val r = Rule(keywords = "urgent")
        val fired = FakeFired()
        val msgs = listOf(msg("Sam", "urgent, call me back"))
        assertNotNull(find(msgs, r, fired))
        assertNull(find(msgs, r, fired))
    }

    @Test
    fun `messages older than 30 minutes are ignored but unknown time is not`() {
        val r = Rule(keywords = "urgent")
        assertNull(find(listOf(msg("Sam", "urgent", time = now - 31 * 60_000L)), r))
        assertNotNull(find(listOf(msg("Sam", "urgent", time = 0L)), r))
    }

    @Test
    fun `requireBoth needs keyword and contact together`() {
        val r = Rule(keywords = "meeting", contacts = "Boss", requireBoth = true)
        assertNull(find(listOf(msg("Sam", "meeting now")), r))
        assertNull(find(listOf(msg("Boss", "hi")), r))
        assertNotNull(find(listOf(msg("Boss", "meeting now")), r))
    }

    @Test
    fun `either keyword or contact is enough by default`() {
        val r = Rule(keywords = "meeting", contacts = "Boss")
        assertEquals("Boss", find(listOf(msg("Boss", "hi")), r)?.contact)
        assertNotNull(find(listOf(msg("Sam", "meeting now")), r))
    }

    @Test
    fun `excluded keywords are optional and off when empty`() {
        val r = Rule(keywords = "interview", excludeKeywords = "")
        assertNotNull(find(listOf(msg("HR", "Interview tomorrow")), r))
    }

    @Test
    fun `excluded keywords win over keyword and contact matches`() {
        val r = Rule(keywords = "interview", contacts = "Recruiter", excludeKeywords = "newsletter, BÜLTEN")
        assertNull(find(listOf(msg("Recruiter", "Our interview tips newsletter")), r))
        assertNull(find(listOf(msg("Recruiter", "Haftalık bulten")), r)) // Turkish "weekly newsletter"
        assertNotNull(find(listOf(msg("Recruiter", "Interview at 10?")), r))
    }

    @Test
    fun `excluded message does not hide a newer matching one`() {
        val r = Rule(keywords = "interview", excludeKeywords = "newsletter")
        val hit = find(
            listOf(msg("A", "interview newsletter", time = now - 60_000L), msg("B", "interview at 3pm")),
            r,
        )
        assertEquals("B", hit?.sender)
    }

    @Test
    fun `group chat name is matched as contact`() {
        val r = Rule(contacts = "Work Group")
        assertNotNull(find(listOf(msg("Sam", "hello", chat = "WORK GROUP")), r))
    }

    @Test
    fun `hit describes the newest matching message`() {
        val r = Rule(keywords = "urgent")
        val hit = find(
            listOf(msg("Old", "urgent 1", time = now - 60_000L), msg("New", "urgent 2")),
            r,
        )!!
        assertEquals("New", hit.sender)
        assertEquals("urgent 2", hit.text)
    }
}
