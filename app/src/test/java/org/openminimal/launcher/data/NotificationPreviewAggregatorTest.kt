package org.openminimal.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test

class NotificationPreviewAggregatorTest {

    private fun entry(
        pkg: String,
        key: String,
        time: Long,
        title: String = "Title $key",
        text: String = "Text $key",
        profile: Long? = null,
        summary: Boolean = false,
        ongoing: Boolean = false,
        clearable: Boolean = true,
    ) = NotificationSignal(pkg, key, isGroupSummary = summary, isOngoing = ongoing, isClearable = clearable, profileSerial = profile) to
        NotificationPreview(key, pkg, profile, title, text, time, isClearable = clearable)

    @After
    fun resetStore() {
        NotificationPreviewStore.setEnabled(false)
        NotificationPreviewStore.detach()
    }

    @Test
    fun groupsByAppAndProfileNewestFirstWithTheDotFilter() {
        val grouped = NotificationPreviewAggregator.group(
            listOf(
                entry("com.chat", "chat:summary", 50, summary = true),
                entry("com.chat", "chat:1", 10),
                entry("com.chat", "chat:2", 30),
                entry("com.chat", "chat:work", 40, profile = 11),
                entry("com.vpn", "vpn", 60, ongoing = true, clearable = false),
                entry("org.self", "self", 70),
                entry("com.blank", "blank", 80, title = " ", text = "\n"),
            ),
            excludedPackage = "org.self",
        )
        assertEquals(setOf("com.chat", "com.chat#11"), grouped.keys)
        assertEquals(listOf("chat:2", "chat:1"), grouped.getValue("com.chat").items.map { it.key })
        assertEquals(2, grouped.getValue("com.chat").total)
        assertEquals("chat:2", grouped.getValue("com.chat").newest.key)
        assertEquals(1, grouped.getValue("com.chat").more)
        assertEquals(listOf("chat:work"), grouped.getValue("com.chat#11").items.map { it.key })
    }

    @Test
    fun keepsOnlyTheNewestFewButCountsAll() {
        val entries = (1..7).map { entry("com.mail", "mail:$it", it.toLong()) }
        val app = NotificationPreviewAggregator.group(entries).getValue("com.mail")
        assertEquals(NotificationPreviewAggregator.MAX_PER_APP, app.items.size)
        assertEquals(listOf("mail:7", "mail:6", "mail:5"), app.items.map { it.key })
        assertEquals(7, app.total)
        assertEquals(6, app.more)
    }

    @Test
    fun aRepeatedKeyKeepsItsLastEntry() {
        val grouped = NotificationPreviewAggregator.group(
            listOf(entry("com.chat", "c", 1, text = "old"), entry("com.chat", "c", 2, text = "new")),
        )
        val app = grouped.getValue("com.chat")
        assertEquals(1, app.total)
        assertEquals("new", app.newest.text)
    }

    @Test
    fun withoutDropsOneNotificationAndTheAppWhenItWasTheLast() {
        val grouped = NotificationPreviewAggregator.group(
            listOf(entry("com.chat", "a", 1), entry("com.chat", "b", 2), entry("com.mail", "m", 3)),
        )
        val afterB = NotificationPreviewAggregator.without(grouped, "b")
        assertEquals(listOf("a"), afterB.getValue("com.chat").items.map { it.key })
        assertEquals(1, afterB.getValue("com.chat").total)
        val afterM = NotificationPreviewAggregator.without(grouped, "m")
        assertFalse("com.mail" in afterM)
        assertSame(grouped, NotificationPreviewAggregator.without(grouped, "missing"))
    }

    @Test
    fun cleanMakesOneShortLine() {
        assertEquals("", NotificationPreviewAggregator.clean(null))
        assertEquals("Hello there friend", NotificationPreviewAggregator.clean("  Hello\n there \t friend "))
        val long = "x".repeat(500)
        val cleaned = NotificationPreviewAggregator.clean(long)
        assertEquals(NotificationPreviewAggregator.MAX_CHARS, cleaned.length)
        assertTrue(cleaned.endsWith("…"))
        assertEquals("Text", NotificationPreviewAggregator.firstText(null, " \n ", "Text", "Other"))
        assertEquals("", NotificationPreviewAggregator.firstText(null, ""))
    }

    @Test
    fun ageUsesTheLargestWholeUnit() {
        val now = 10L * 24 * 60 * 60_000
        assertEquals(NotificationAge.Now, NotificationAge.of(now - 30_000, now))
        assertEquals(NotificationAge.Now, NotificationAge.of(now + 60_000, now))
        assertEquals(NotificationAge.Minutes(5), NotificationAge.of(now - 5 * 60_000 - 10_000, now))
        assertEquals(NotificationAge.Hours(3), NotificationAge.of(now - 3 * 60 * 60_000 - 59 * 60_000, now))
        assertEquals(NotificationAge.Days(2), NotificationAge.of(now - 2L * 24 * 60 * 60_000, now))
    }

    @Test
    fun storeHoldsNothingWhileOffAndClearsWhenTurnedOff() {
        val grouped = NotificationPreviewAggregator.group(listOf(entry("com.chat", "a", 1)))
        NotificationPreviewStore.setEnabled(false)
        NotificationPreviewStore.publish(grouped)
        assertTrue(NotificationPreviewStore.previews.value.isEmpty())

        NotificationPreviewStore.setEnabled(true)
        NotificationPreviewStore.publish(grouped)
        assertEquals(grouped, NotificationPreviewStore.previews.value)

        NotificationPreviewStore.setEnabled(false)
        assertTrue(NotificationPreviewStore.previews.value.isEmpty())
    }

    @Test
    fun dismissRemovesAtOnceAndCancelsThroughTheListener() {
        val cancelled = mutableListOf<String>()
        NotificationPreviewStore.setEnabled(true)
        NotificationPreviewStore.publish(NotificationPreviewAggregator.group(listOf(entry("com.chat", "a", 1))))
        // Without a connected listener nothing can be cancelled, so the preview stays.
        NotificationPreviewStore.dismiss("a")
        assertEquals(setOf("com.chat"), NotificationPreviewStore.previews.value.keys)

        NotificationPreviewStore.attach { cancelled += it }
        NotificationPreviewStore.dismiss("a")
        assertEquals(listOf("a"), cancelled)
        assertNull(NotificationPreviewStore.previews.value["com.chat"])
    }

    @Test
    fun dotFilterIsSharedWithCounts() {
        assertTrue(NotificationDotAggregator.counts(NotificationSignal("com.a", "k")))
        assertFalse(NotificationDotAggregator.counts(NotificationSignal("com.a", "k", isGroupSummary = true)))
        assertFalse(NotificationDotAggregator.counts(NotificationSignal("com.a", "k", isOngoing = true, isClearable = false)))
        assertTrue(NotificationDotAggregator.counts(NotificationSignal("com.a", "k", isOngoing = true, isClearable = true)))
        assertFalse(NotificationDotAggregator.counts(NotificationSignal("com.a", "k"), excludedPackage = "com.a"))
        assertFalse(NotificationDotAggregator.counts(NotificationSignal("", "k")))
    }
}
