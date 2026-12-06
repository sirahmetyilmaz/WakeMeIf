package com.wakemeif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {

    private val rule = Rule(
        id = 42,
        name = "Recruiters",
        packages = mutableSetOf(Store.GMAIL, Store.WA),
        keywords = "interview, görüşme",
        contacts = "+90 532 123 45 67",
        excludeKeywords = "newsletter",
        requireBoth = true,
        windowEnabled = true,
        windowStart = "23:00",
        windowEnd = "07:30",
        days = 0b0011111,
        minutes = 3,
        volume = 70,
        vibrate = false,
        ramp = true,
        snoozeMin = 0,
        soundUri = "content://media/internal/audio/media/12",
    )

    @Test
    fun `backup round trip keeps every rule field except id`() {
        val restored = Store.parseBackup(Store.backupJson(listOf(rule)))
        assertNotNull(restored)
        assertEquals(1, restored!!.size)
        val r = restored[0]
        assertNotEquals("ids are regenerated to avoid clashes", rule.id, r.id)
        assertEquals(rule.copy(id = r.id), r)
    }

    @Test
    fun `null sound uri survives the round trip`() {
        val r = Store.parseBackup(Store.backupJson(listOf(rule.copy(soundUri = null))))!![0]
        assertNull(r.soundUri)
    }

    @Test
    fun `imported rules get distinct ids`() {
        val restored = Store.parseBackup(Store.backupJson(listOf(rule, rule.copy(id = 43))))!!
        assertEquals(2, restored.map { it.id }.toSet().size)
    }

    @Test
    fun `foreign or broken files are rejected`() {
        assertNull(Store.parseBackup("not json"))
        assertNull(Store.parseBackup("""{"rules": []}"""))
        assertNull(Store.parseBackup("""{"format": "something-else", "rules": []}"""))
    }
}
